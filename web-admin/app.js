import { initializeApp } from "https://www.gstatic.com/firebasejs/11.6.0/firebase-app.js";
import {
  getAuth,
  GoogleAuthProvider,
  onAuthStateChanged,
  signInWithPopup,
  signOut,
} from "https://www.gstatic.com/firebasejs/11.6.0/firebase-auth.js";
import {
  addDoc,
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  getFirestore,
  onSnapshot,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
  writeBatch,
} from "https://www.gstatic.com/firebasejs/11.6.0/firebase-firestore.js";

import {
  calculateHoursBetweenTimes,
  clearStoredFirebaseConfig,
  COMPANY_CONSTANTS,
  csvEscape,
  currentPeriodKey,
  currentPeriodLabel,
  DEFAULT_FIREBASE_META,
  formatCurrency,
  formatDistance,
  formatHours,
  loadStoredFirebaseConfig,
  parseCoordinatesInput,
  parseDisplayTimeToDate,
  parseFirebaseSnippet,
  saveStoredFirebaseConfig,
  todayDateKey,
} from "./config.js?v=20261227c";

// --- Safe DOM helper (prevents XSS — never interpolates untrusted data into innerHTML) ---
function el(tag, attrs = {}, ...children) {
  const node = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v == null || v === false) continue;
    if (k === "class") node.className = v;
    else if (k === "text") node.textContent = String(v);
    else if (k === "style" && typeof v === "string") node.setAttribute("style", v);
    else if (k.startsWith("on") && typeof v === "function") {
      node.addEventListener(k.slice(2).toLowerCase(), v);
    } else if (v === true) {
      node.setAttribute(k, "");
    } else {
      node.setAttribute(k, String(v));
    }
  }
  for (const child of children.flat()) {
    if (child == null || child === false) continue;
    node.appendChild(typeof child === "string" || typeof child === "number" ? document.createTextNode(String(child)) : child);
  }
  return node;
}

function clearNode(node) {
  while (node.firstChild) node.removeChild(node.firstChild);
}

function toast(message, type = "info") {
  const root = document.getElementById("toast-root");
  const item = el("div", { class: `toast ${type}`, text: message });
  root.appendChild(item);
  setTimeout(() => item.remove(), 4200);
}

function statusChip(label, tone = "slate") {
  return el("span", { class: `chip chip-${tone}`, text: label });
}

function leaveTone(status) {
  if (status === "APPROVED") return "emerald";
  if (status === "REJECTED") return "crimson";
  if (status === "PENDING") return "amber";
  return "slate";
}

function attendanceTone(status) {
  if (status === "PRESENT") return "emerald";
  if (status === "LATE" || status === "HALF_DAY") return "amber";
  return "crimson";
}

// --- Application State ---
const state = {
  fbConfig: loadStoredFirebaseConfig(),
  auth: null,
  db: null,
  user: null,
  profile: null,
  isAdmin: false,
  authChecking: true,
  authError: "",
  activeSection: "analytics",
  approvalTab: "leaves",
  searchTeam: "",
  searchAttendance: "",
  filterAttStatus: "ALL",
  employees: [],
  attendance: [],
  leaves: [],
  regularisations: [],
  resignations: [],
  holidays: [],
  payslips: [],
  documents: [],
  filterDocCategory: "ALL",
  officeConfig: null,
  unsubs: [],
};

const DOC_CATEGORIES = [
  { id: "SALARY_SLIP", label: "Salary Slip" },
  { id: "OFFER_LETTER", label: "Offer Letter" },
  { id: "APPOINTMENT_LETTER", label: "Appointment Letter" },
  { id: "ID_PROOF", label: "ID / KYC Proof" },
  { id: "POLICY", label: "Company Policy" },
  { id: "OTHER", label: "Other Document" },
];
const MAX_DOC_BYTES = 4 * 1024 * 1024;
const DOC_CHUNK_CHARS = 600000;
const ALLOWED_DOC_MIMES = new Set(["application/pdf", "image/jpeg", "image/png"]);
const ALL_EMPLOYEES_TARGET = "ALL_EMPLOYEES";

function docCategoryLabel(id) {
  return DOC_CATEGORIES.find((c) => c.id === id)?.label || "Other Document";
}

function formatBytes(bytes) {
  const n = Number(bytes || 0);
  if (n <= 0) return "0 B";
  if (n < 1024) return `${n} B`;
  if (n < 1024 * 1024) return `${Math.floor(n / 1024)} KB`;
  return `${(n / (1024 * 1024)).toFixed(1)} MB`;
}

function normalizeDocMime(file) {
  const raw = String(file?.type || "").toLowerCase();
  if (raw === "application/pdf") return "application/pdf";
  if (raw === "image/jpeg" || raw === "image/jpg") return "image/jpeg";
  if (raw === "image/png") return "image/png";
  const ext = String(file?.name || "").split(".").pop()?.toLowerCase() || "";
  if (ext === "pdf") return "application/pdf";
  if (ext === "jpg" || ext === "jpeg") return "image/jpeg";
  if (ext === "png") return "image/png";
  return null;
}

function sanitizeDocName(raw, mimeType) {
  const extFallback = mimeType === "application/pdf" ? ".pdf" : mimeType === "image/png" ? ".png" : ".jpg";
  const cleaned = String(raw || "document")
    .trim()
    .replace(/[^a-zA-Z0-9._\- ]/g, "_")
    .replace(/\s+/g, "_")
    .replace(/_+/g, "_")
    .replace(/^[_.]+|[_.]+$/g, "") || `document${extFallback}`;
  const lower = cleaned.toLowerCase();
  const validExt =
    (mimeType === "application/pdf" && lower.endsWith(".pdf")) ||
    (mimeType === "image/jpeg" && (lower.endsWith(".jpg") || lower.endsWith(".jpeg"))) ||
    (mimeType === "image/png" && lower.endsWith(".png"));
  const withExt = validExt ? cleaned : `${cleaned}${extFallback}`;
  return withExt.length <= 150 ? withExt : `${withExt.slice(0, 150 - extFallback.length)}${extFallback}`;
}

function arrayBufferToBase64(buffer) {
  const bytes = new Uint8Array(buffer);
  const chunkSize = 0x8000;
  let binary = "";
  for (let i = 0; i < bytes.length; i += chunkSize) {
    const slice = bytes.subarray(i, i + chunkSize);
    binary += String.fromCharCode.apply(null, slice);
  }
  return btoa(binary);
}

function base64ToUint8Array(base64) {
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

function clearListeners() {
  state.unsubs.forEach((fn) => {
    try { fn(); } catch { /* ignore */ }
  });
  state.unsubs = [];
}

function currentOfficeConfig() {
  if (state.officeConfig && state.officeConfig.latitude && state.officeConfig.longitude) {
    return state.officeConfig;
  }
  return {
    officeName: COMPANY_CONSTANTS.defaultOfficeName,
    officeAddress: COMPANY_CONSTANTS.defaultOfficeAddress,
    latitude: COMPANY_CONSTANTS.defaultOfficeLatitude,
    longitude: COMPANY_CONSTANTS.defaultOfficeLongitude,
    radiusMeters: COMPANY_CONSTANTS.defaultRadiusMeters,
    enforceGeofence: true,
  };
}

// --- Firebase Bootstrap ---
function initFirebase(cfg) {
  clearListeners();
  try {
    const app = initializeApp(cfg, "shubhyog-admin-" + Date.now());
    state.auth = getAuth(app);
    state.db = getFirestore(app, cfg.databaseId || DEFAULT_FIREBASE_META.databaseId);
    state.authChecking = true;
    state.authError = "";
    render();

    onAuthStateChanged(state.auth, async (user) => {
      clearListeners();
      state.user = user;
      state.profile = null;
      state.isAdmin = false;
      state.authError = "";

      if (!user) {
        state.authChecking = false;
        render();
        return;
      }

      try {
        const isBootstrappedAdmin =
          String(user.email || "").toLowerCase() === COMPANY_CONSTANTS.adminEmail.toLowerCase() &&
          user.emailVerified;

        let isAdmin = isBootstrappedAdmin;
        if (!isAdmin) {
          const marker = await getDoc(doc(state.db, "admins", user.uid));
          isAdmin = marker.exists();
        }

        const profileSnap = await getDoc(doc(state.db, "users", user.uid));
        if (profileSnap.exists()) {
          state.profile = { id: profileSnap.id, ...profileSnap.data() };
          if (state.profile.role === "ADMIN" && isAdmin) {
            state.isAdmin = true;
          }
        }
        state.isAdmin = isAdmin;

        if (isAdmin && !profileSnap.exists()) {
          const nowTs = serverTimestamp();
          const base = {
            userId: user.uid,
            employeeCode: "SA-ADMIN",
            fullName: user.displayName || "HR Administrator",
            email: user.email || COMPANY_CONSTANTS.adminEmail,
            role: "ADMIN",
            department: "Management",
            designation: "HR Administrator",
            phone: "",
            address: "",
            emergencyContact: "",
            joinDate: todayDateKey(),
            monthlySalary: 0,
            annualLeaveBalance: 18,
            sickLeaveBalance: 12,
            activeStatus: "ACTIVE",
            createdAt: nowTs,
            updatedAt: nowTs,
          };
          await setDoc(doc(state.db, "users", user.uid), base);
          state.profile = { id: user.uid, ...base };
        }

        if (state.isAdmin) {
          startAdminListeners();
        }
      } catch (err) {
        state.authError = err?.message || "Could not verify HR Admin permissions.";
      }

      state.authChecking = false;
      render();
    });
  } catch (err) {
    state.authChecking = false;
    state.authError = err?.message || "Invalid Firebase Web configuration.";
    render();
  }
}

function startAdminListeners() {
  clearListeners();
  const db = state.db;

  const listen = (colName, assign) => {
    const unsub = onSnapshot(
      collection(db, colName),
      (snap) => {
        assign(snap.docs.map((d) => ({ id: d.id, ...d.data() })));
        render();
      },
      (err) => {
        toast(`Sync error (${colName}): ${err.message}`, "error");
      }
    );
    state.unsubs.push(unsub);
  };

  listen("users", (rows) => {
    state.employees = rows.sort((a, b) => String(a.fullName || "").localeCompare(String(b.fullName || "")));
  });
  listen("attendance", (rows) => {
    state.attendance = rows.sort((a, b) => String(b.dateKey || "").localeCompare(String(a.dateKey || "")));
  });
  listen("leave_requests", (rows) => {
    state.leaves = rows.sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
  });
  listen("regularisation_requests", (rows) => {
    state.regularisations = rows.sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
  });
  listen("resignation_requests", (rows) => {
    state.resignations = rows.sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
  });
  listen("holidays", (rows) => {
    state.holidays = rows.sort((a, b) => String(a.dateKey || "").localeCompare(String(b.dateKey || "")));
  });
  listen("payslips", (rows) => {
    state.payslips = rows.sort((a, b) => String(b.periodKey || "").localeCompare(String(a.periodKey || "")));
  });
  listen("employee_documents", (rows) => {
    state.documents = rows.sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
  });

  const officeUnsub = onSnapshot(
    doc(db, "company_settings", COMPANY_CONSTANTS.officeDocId),
    (snap) => {
      state.officeConfig = snap.exists() ? { id: snap.id, ...snap.data() } : null;
      render();
    }
  );
  state.unsubs.push(officeUnsub);
}

// --- Modal Infrastructure ---
function closeModal() {
  clearNode(document.getElementById("modal-root"));
}

function openModal(title, bodyNodes, footerButtons = []) {
  const root = document.getElementById("modal-root");
  clearNode(root);
  const backdrop = el(
    "div",
    {
      class: "modal-backdrop",
      onClick: (e) => { if (e.target === backdrop) closeModal(); },
    },
    el(
      "div",
      { class: "modal-panel" },
      el(
        "div",
        { class: "modal-head no-print" },
        el("h3", { text: title }),
        el("button", { class: "btn btn-outline btn-sm", text: "Close", onClick: closeModal })
      ),
      ...bodyNodes,
      footerButtons.length
        ? el("div", { class: "modal-foot no-print" }, ...footerButtons)
        : null
    )
  );
  root.appendChild(backdrop);
}

// --- Admin Firestore Actions ---
async function notifyUser(recipientUid, title, message, category) {
  await addDoc(collection(state.db, "notifications"), {
    recipientUid,
    targetRole: "USER",
    senderName: state.profile?.fullName || "HR Admin",
    title: String(title).slice(0, 120),
    message: String(message).slice(0, 500),
    category,
    readState: "UNREAD",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

async function reviewLeave(req, decision, comment) {
  try {
    const batch = writeBatch(state.db);
    const updates = {
      status: decision,
      reviewedBy: state.user.uid,
      reviewedByName: state.profile?.fullName || "HR Admin",
      reviewedAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (comment && comment.trim()) updates.managerComment = comment.trim().slice(0, 500);
    batch.update(doc(state.db, "leave_requests", req.id), updates);

    if (decision === "APPROVED" && req.leaveType !== "UNPAID") {
      const emp = state.employees.find((e) => e.id === req.userId || e.userId === req.userId);
      if (emp) {
        const field = req.leaveType === "SICK" ? "sickLeaveBalance" : "annualLeaveBalance";
        const current = Number(emp[field] || 0);
        const nextBal = Math.max(0, current - Number(req.daysCount || 1));
        batch.update(doc(state.db, "users", emp.id), {
          [field]: nextBal,
          updatedAt: serverTimestamp(),
        });
      }
    }
    await batch.commit();
    await notifyUser(
      req.userId,
      decision === "APPROVED" ? "Leave Approved" : "Leave Declined",
      `Your ${req.leaveType} leave (${req.startDate} to ${req.endDate}) was ${decision.toLowerCase()}.`,
      "LEAVE"
    );
    toast(`Leave request ${decision.toLowerCase()}.`, "success");
    closeModal();
  } catch (err) {
    toast(err?.message || "Failed to update leave request.", "error");
  }
}

async function reviewRegularisation(req, decision, comment) {
  try {
    const updates = {
      status: decision,
      reviewedBy: state.user.uid,
      reviewedByName: state.profile?.fullName || "HR Admin",
      reviewedAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (comment && comment.trim()) updates.managerComment = comment.trim().slice(0, 500);
    await updateDoc(doc(state.db, "regularisation_requests", req.id), updates);

    if (decision === "APPROVED") {
      const dateCompact = String(req.dateKey || "").replace(/-/g, "");
      const attId = `${req.userId}_${dateCompact}`;
      const parsedIn = parseDisplayTimeToDate(req.dateKey, req.requestedClockIn);
      const safeNowMs = Date.now() - 1000;
      const clockInVal = parsedIn && parsedIn.getTime() <= safeNowMs ? Timestamp.fromDate(parsedIn) : serverTimestamp();
      const parsedOut = req.requestedClockOut ? parseDisplayTimeToDate(req.dateKey, req.requestedClockOut) : null;
      const clockOutVal = parsedOut && parsedOut.getTime() <= safeNowMs ? Timestamp.fromDate(parsedOut) : null;
      const hours = req.requestedClockOut
        ? calculateHoursBetweenTimes(req.dateKey, req.requestedClockIn, req.requestedClockOut)
        : 0;

      const attRef = doc(state.db, "attendance", attId);
      const existing = await getDoc(attRef);
      const noteText = `Regularised by ${state.profile?.fullName || "HR Admin"}: ${req.reason || ""}`.slice(0, 300);

      if (existing.exists()) {
        const patch = {
          status: "PRESENT",
          workLocation: req.workLocation || "HEAD_OFFICE",
          clockInTime: clockInVal,
          clockInDisplay: String(req.requestedClockIn).slice(0, 30),
          hoursWorked: hours,
          note: noteText,
          updatedAt: serverTimestamp(),
        };
        if (clockOutVal) {
          patch.clockOutTime = clockOutVal;
          patch.clockOutDisplay = String(req.requestedClockOut).slice(0, 30);
        }
        await updateDoc(attRef, patch);
      } else {
        const createData = {
          userId: req.userId,
          employeeName: req.employeeName || "Employee",
          department: req.department || "Operations",
          dateKey: req.dateKey,
          status: "PRESENT",
          workLocation: req.workLocation || "HEAD_OFFICE",
          clockInTime: clockInVal,
          clockInDisplay: String(req.requestedClockIn).slice(0, 30),
          hoursWorked: hours,
          note: noteText,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        };
        if (clockOutVal) {
          createData.clockOutTime = clockOutVal;
          createData.clockOutDisplay = String(req.requestedClockOut).slice(0, 30);
        }
        await setDoc(attRef, createData);
      }
    }

    await notifyUser(
      req.userId,
      decision === "APPROVED" ? "Regularisation Approved" : "Regularisation Declined",
      `Your attendance regularisation for ${req.dateKey} was ${decision.toLowerCase()}.`,
      "ATTENDANCE"
    );
    toast(`Regularisation ${decision.toLowerCase()}.`, "success");
    closeModal();
  } catch (err) {
    toast(err?.message || "Failed to review regularisation.", "error");
  }
}

function noticeDaysBetween(fromKey, toKey) {
  const parse = (k) => {
    const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(k || ""));
    if (!m) return null;
    return Date.UTC(Number(m[1]), Number(m[2]) - 1, Number(m[3]));
  };
  const a = parse(fromKey);
  const b = parse(toKey);
  if (a === null || b === null) return 0;
  return Math.round((b - a) / (24 * 60 * 60 * 1000));
}

function isValidDateKey(val) {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(val || "").trim());
  if (!m) return false;
  const d = new Date(Date.UTC(Number(m[1]), Number(m[2]) - 1, Number(m[3])));
  return d.getUTCFullYear() === Number(m[1]) && d.getUTCMonth() === Number(m[2]) - 1 && d.getUTCDate() === Number(m[3]);
}

async function reviewResignation(req, decision, approvedLwd, comment) {
  try {
    const updates = {
      status: decision,
      reviewedBy: state.user.uid,
      reviewedByName: state.profile?.fullName || "HR Admin",
      reviewedAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (decision === "APPROVED") {
      const cleanLwd = String(approvedLwd || req.proposedLastWorkingDay || "").trim();
      if (!isValidDateKey(cleanLwd)) {
        toast("Enter a valid Last Working Day in YYYY-MM-DD format.", "error");
        return;
      }
      if (cleanLwd < req.minLastWorkingDay) {
        toast(`1-month notice period rule: Last Working Day must be on or after ${req.minLastWorkingDay}.`, "error");
        return;
      }
      updates.approvedLastWorkingDay = cleanLwd;
    }
    if (comment && comment.trim()) updates.managerComment = comment.trim().slice(0, 500);

    await updateDoc(doc(state.db, "resignation_requests", req.id), updates);
    await notifyUser(
      req.userId,
      decision === "APPROVED" ? "Resignation Accepted" : "Resignation Declined",
      decision === "APPROVED"
        ? `Your resignation was accepted. Confirmed last working day: ${updates.approvedLastWorkingDay} (1-month notice period).`
        : `Your resignation request submitted on ${req.resignationDate} was declined.${updates.managerComment ? ` Note: ${updates.managerComment}` : ""}`,
      "SYSTEM"
    );
    toast(decision === "APPROVED" ? "Resignation accepted — employee is now serving notice." : "Resignation declined.", "success");
    closeModal();
  } catch (err) {
    toast(err?.message || "Failed to update resignation request.", "error");
  }
}

async function saveEmployee(existingEmp, formData) {
  try {
    const email = formData.email.trim().toLowerCase();
    if (!formData.fullName.trim() || !email.includes("@")) {
      toast("Full name and valid email are required.", "error");
      return;
    }

    const isNew = !existingEmp;
    const empId = isNew ? `pre_${Date.now()}_${Math.random().toString(36).slice(2, 6)}` : existingEmp.id;
    const mgr = formData.reportingManagerId
      ? state.employees.find((e) => e.id === formData.reportingManagerId || e.userId === formData.reportingManagerId)
      : null;

    const data = {
      employeeCode: formData.employeeCode.trim().toUpperCase().slice(0, 32) || "SA-NEW",
      fullName: formData.fullName.trim().slice(0, 100),
      email: email.slice(0, 150),
      role: formData.role === "ADMIN" ? "ADMIN" : "EMPLOYEE",
      department: formData.department.trim().slice(0, 80) || "Operations",
      designation: formData.designation.trim().slice(0, 80) || "Associate",
      phone: formData.phone.trim().slice(0, 30),
      address: formData.address.trim().slice(0, 300),
      emergencyContact: formData.emergencyContact.trim().slice(0, 120),
      joinDate: formData.joinDate.trim().slice(0, 20) || todayDateKey(),
      monthlySalary: Math.max(0, Number(formData.monthlySalary) || 0),
      annualLeaveBalance: Math.max(0, Math.min(365, Math.round(Number(formData.annualLeaveBalance) || 0))),
      sickLeaveBalance: Math.max(0, Math.min(365, Math.round(Number(formData.sickLeaveBalance) || 0))),
      activeStatus: formData.activeStatus === "INACTIVE" ? "INACTIVE" : "ACTIVE",
      updatedAt: serverTimestamp(),
    };
    if (mgr) {
      data.reportingManagerId = mgr.userId || mgr.id;
      data.reportingManagerName = String(mgr.fullName || "").slice(0, 100);
    }

    if (isNew) {
      data.userId = empId;
      data.createdAt = serverTimestamp();
      await setDoc(doc(state.db, "users", empId), data);
      toast(`Added ${data.fullName} to team directory.`, "success");
    } else {
      const batch = writeBatch(state.db);
      const docRef = doc(state.db, "users", empId);
      batch.update(docRef, {
        ...data,
        reportingManagerId: mgr ? mgr.userId || mgr.id : "",
        reportingManagerName: mgr ? String(mgr.fullName || "").slice(0, 100) : "",
      });
      if (!String(existingEmp.userId || existingEmp.id).startsWith("pre_")) {
        const markerRef = doc(state.db, "admins", existingEmp.userId || existingEmp.id);
        if (data.role === "ADMIN") {
          batch.set(markerRef, {
            userId: existingEmp.userId || existingEmp.id,
            grantedBy: state.user.uid,
            createdAt: serverTimestamp(),
          });
        } else if ((existingEmp.userId || existingEmp.id) !== state.user.uid) {
          batch.delete(markerRef);
        }
      }
      await batch.commit();
      toast(`Updated ${data.fullName}.`, "success");
    }
    closeModal();
  } catch (err) {
    toast(err?.message || "Failed to save employee.", "error");
  }
}

async function mergePreAddedEmployee(preAdded, realUser) {
  try {
    const batch = writeBatch(state.db);
    const mergedData = {
      employeeCode: preAdded.employeeCode || realUser.employeeCode || "SA-NEW",
      fullName: preAdded.fullName || realUser.fullName,
      role: preAdded.role === "ADMIN" ? "ADMIN" : realUser.role || "EMPLOYEE",
      department: preAdded.department || realUser.department,
      designation: preAdded.designation || realUser.designation,
      phone: preAdded.phone || realUser.phone || "",
      address: preAdded.address || realUser.address || "",
      emergencyContact: preAdded.emergencyContact || realUser.emergencyContact || "",
      joinDate: preAdded.joinDate || realUser.joinDate || todayDateKey(),
      monthlySalary: Number(preAdded.monthlySalary || realUser.monthlySalary || 0),
      annualLeaveBalance: Math.round(Number(preAdded.annualLeaveBalance ?? realUser.annualLeaveBalance ?? 18)),
      sickLeaveBalance: Math.round(Number(preAdded.sickLeaveBalance ?? realUser.sickLeaveBalance ?? 12)),
      activeStatus: preAdded.activeStatus || "ACTIVE",
      reportingManagerId: preAdded.reportingManagerId || realUser.reportingManagerId || "",
      reportingManagerName: preAdded.reportingManagerName || realUser.reportingManagerName || "",
      updatedAt: serverTimestamp(),
    };
    batch.update(doc(state.db, "users", realUser.id), mergedData);
    // Re-point direct reports whose manager was this pre-added placeholder
    for (const emp of state.employees) {
      if (emp.id !== preAdded.id && emp.reportingManagerId === (preAdded.userId || preAdded.id)) {
        batch.update(doc(state.db, "users", emp.id), {
          reportingManagerId: realUser.userId || realUser.id,
          reportingManagerName: mergedData.fullName,
          updatedAt: serverTimestamp(),
        });
      }
    }
    if (mergedData.role === "ADMIN") {
      batch.set(doc(state.db, "admins", realUser.userId || realUser.id), {
        userId: realUser.userId || realUser.id,
        grantedBy: state.user.uid,
        createdAt: serverTimestamp(),
      });
    }
    batch.delete(doc(state.db, "users", preAdded.id));
    await batch.commit();
    toast(`Merged into ${realUser.fullName}'s signed-in account.`, "success");
    closeModal();
  } catch (err) {
    toast(err?.message || "Failed to merge accounts.", "error");
  }
}

async function deleteEmployeeDoc(emp) {
  try {
    await deleteDoc(doc(state.db, "users", emp.id));
    toast(`Deleted ${emp.fullName}.`, "success");
  } catch (err) {
    toast(err?.message || "Failed to delete employee.", "error");
  }
}

async function savePayslip(emp, formData) {
  try {
    const basic = Math.max(0, Number(formData.basicPay) || 0);
    const hra = Math.max(0, Number(formData.hra) || 0);
    const allow = Math.max(0, Number(formData.allowances) || 0);
    const ded = Math.max(0, Number(formData.deductions) || 0);
    const net = Math.max(0, basic + hra + allow - ded);
    const periodKey = formData.periodKey || currentPeriodKey();
    const docId = `${emp.userId || emp.id}_${periodKey.replace("-", "")}`;

    const payload = {
      userId: emp.userId || emp.id,
      employeeName: String(emp.fullName || "Employee").slice(0, 100),
      employeeCode: String(emp.employeeCode || "SA-000").slice(0, 32),
      department: String(emp.department || "Operations").slice(0, 80),
      designation: String(emp.designation || "Associate").slice(0, 80),
      periodMonth: currentPeriodLabel(periodKey),
      periodKey,
      basicPay: basic,
      hra,
      allowances: allow,
      deductions: ded,
      netPay: net,
      daysPresent: Math.max(0, Math.min(31, Math.round(Number(formData.daysPresent) || 0))),
      daysAbsent: Math.max(0, Math.min(31, Math.round(Number(formData.daysAbsent) || 0))),
      paymentStatus: formData.paymentStatus === "PROCESSING" ? "PROCESSING" : "PAID",
      issuedBy: state.user.uid,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (formData.notes && formData.notes.trim()) payload.notes = formData.notes.trim().slice(0, 500);

    await setDoc(doc(state.db, "payslips", docId), payload);
    if (!String(emp.userId || emp.id).startsWith("pre_")) {
      await notifyUser(
        emp.userId || emp.id,
        `Payslip Published — ${payload.periodMonth}`,
        `Net pay: ${formatCurrency(net)} (${payload.paymentStatus}).`,
        "PAYSLIP"
      );
    }
    toast(`Payslip published for ${emp.fullName}.`, "success");
    closeModal();
  } catch (err) {
    toast(err?.message || "Failed to publish payslip.", "error");
  }
}

async function saveOfficeSettings(formData) {
  try {
    const lat = Number(formData.latitude);
    const lng = Number(formData.longitude);
    const rad = Number(formData.radiusMeters);
    if (!formData.officeName.trim()) {
      toast("Office name is required.", "error");
      return;
    }
    if (!Number.isFinite(lat) || !Number.isFinite(lng) || lat < -90 || lat > 90 || lng < -180 || lng > 180 || (lat === 0 && lng === 0)) {
      toast("Enter valid latitude and longitude.", "error");
      return;
    }
    if (!Number.isFinite(rad) || rad < 25 || rad > 5000) {
      toast("Radius must be between 25 and 5000 meters.", "error");
      return;
    }
    await setDoc(doc(state.db, "company_settings", COMPANY_CONSTANTS.officeDocId), {
      officeName: formData.officeName.trim().slice(0, 120),
      officeAddress: formData.officeAddress.trim().slice(0, 300),
      latitude: lat,
      longitude: lng,
      radiusMeters: rad,
      enforceGeofence: Boolean(formData.enforceGeofence),
      updatedBy: state.user.uid,
      updatedAt: serverTimestamp(),
    });
    toast(`Office geofence saved (${Math.round(rad)} m).`, "success");
  } catch (err) {
    toast(err?.message || "Failed to save office geofence.", "error");
  }
}

function exportHrCsv() {
  const lines = [];
  lines.push("Shubhyog Associates HR Analytics Export");
  lines.push(`Generated,${todayDateKey()}`);
  lines.push(`Office Hours,${COMPANY_CONSTANTS.shiftHoursLabel} (Weekly Off: ${COMPANY_CONSTANTS.weeklyOffLabel})`);
  lines.push("");
  lines.push("EmployeeCode,Name,Email,Role,Department,Designation,Manager,Salary,AnnualLeave,SickLeave,Status");
  for (const e of state.employees) {
    lines.push(
      [
        e.employeeCode,
        e.fullName,
        e.email,
        e.role,
        e.department,
        e.designation,
        e.reportingManagerName || "HR Admin",
        e.monthlySalary || 0,
        e.annualLeaveBalance ?? 0,
        e.sickLeaveBalance ?? 0,
        e.activeStatus,
      ].map(csvEscape).join(",")
    );
  }
  lines.push("");
  lines.push("Date,Employee,Department,Status,Mode,ClockIn,ClockOut,Hours,DistanceFromOfficeMeters,Note");
  for (const a of state.attendance) {
    lines.push(
      [
        a.dateKey,
        a.employeeName,
        a.department,
        a.status,
        a.workLocation,
        a.clockInDisplay,
        a.clockOutDisplay || "",
        a.hoursWorked ?? 0,
        a.distanceFromOfficeMeters ?? "",
        a.note || "",
      ].map(csvEscape).join(",")
    );
  }
  const blob = new Blob([lines.join("\n")], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = el("a", { href: url, download: `Shubhyog_HR_Report_${todayDateKey()}.csv` });
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
  toast("HR CSV report downloaded.", "success");
}

// --- Modal Views ---
function openEmployeeModal(existing = null) {
  const f = {
    fullName: existing?.fullName || "",
    email: existing?.email || "",
    employeeCode: existing?.employeeCode || `SA-${100 + state.employees.length + 1}`,
    role: existing?.role || "EMPLOYEE",
    department: existing?.department || COMPANY_CONSTANTS.departments[0],
    designation: existing?.designation || "Associate",
    phone: existing?.phone || "",
    address: existing?.address || "",
    emergencyContact: existing?.emergencyContact || "",
    joinDate: existing?.joinDate || todayDateKey(),
    monthlySalary: existing?.monthlySalary ?? 0,
    annualLeaveBalance: existing?.annualLeaveBalance ?? 18,
    sickLeaveBalance: existing?.sickLeaveBalance ?? 12,
    activeStatus: existing?.activeStatus || "ACTIVE",
    reportingManagerId: existing?.reportingManagerId || "",
  };

  const inp = (key, label, type = "text", span2 = false) =>
    el(
      "div",
      { class: span2 ? "field form-span-2" : "field" },
      el("label", { text: label }),
      el("input", {
        type,
        value: f[key],
        onInput: (e) => { f[key] = e.target.value; },
      })
    );

  const deptSel = el(
    "div",
    { class: "field" },
    el("label", { text: "Department" }),
    el(
      "select",
      { onChange: (e) => { f.department = e.target.value; } },
      ...COMPANY_CONSTANTS.departments.map((d) =>
        el("option", { value: d, text: d, selected: d === f.department })
      )
    )
  );

  const roleSel = el(
    "div",
    { class: "field" },
    el("label", { text: "Role" }),
    el(
      "select",
      { onChange: (e) => { f.role = e.target.value; } },
      el("option", { value: "EMPLOYEE", text: "Employee", selected: f.role === "EMPLOYEE" }),
      el("option", { value: "ADMIN", text: "HR Admin", selected: f.role === "ADMIN" })
    )
  );

  const statusSel = el(
    "div",
    { class: "field" },
    el("label", { text: "Status" }),
    el(
      "select",
      { onChange: (e) => { f.activeStatus = e.target.value; } },
      el("option", { value: "ACTIVE", text: "Active", selected: f.activeStatus === "ACTIVE" }),
      el("option", { value: "INACTIVE", text: "Inactive", selected: f.activeStatus === "INACTIVE" })
    )
  );

  const mgrOptions = state.employees.filter((e) => !existing || e.id !== existing.id);
  const mgrSel = el(
    "div",
    { class: "field form-span-2" },
    el("label", { text: "Reporting Manager (Approves Attendance Regularisation)" }),
    el(
      "select",
      { onChange: (e) => { f.reportingManagerId = e.target.value; } },
      el("option", { value: "", text: "HR Admin (Default)", selected: !f.reportingManagerId }),
      ...mgrOptions.map((m) => {
        const val = m.userId || m.id;
        return el("option", {
          value: val,
          text: `${m.fullName} • ${m.designation} (${m.department})`,
          selected: val === f.reportingManagerId,
        });
      })
    )
  );

  openModal(
    existing ? `Edit Employee — ${existing.fullName}` : "Add New Employee",
    [
      el(
        "div",
        { class: "form-grid" },
        inp("fullName", "Full Name"),
        inp("email", "Work Email", "email"),
        inp("employeeCode", "Employee Code"),
        inp("designation", "Designation"),
        deptSel,
        roleSel,
        inp("phone", "Phone"),
        inp("joinDate", "Joining Date (YYYY-MM-DD)"),
        inp("monthlySalary", "Monthly Gross Salary (₹)", "number"),
        statusSel,
        inp("annualLeaveBalance", "Annual/Casual Leave Days", "number"),
        inp("sickLeaveBalance", "Sick Leave Days", "number"),
        mgrSel,
        inp("emergencyContact", "Emergency Contact", "text", true),
        inp("address", "Residential Address", "text", true)
      ),
    ],
    [
      el("button", { class: "btn btn-outline", text: "Cancel", onClick: closeModal }),
      el("button", { class: "btn btn-primary", text: existing ? "Save Changes" : "Add Employee", onClick: () => saveEmployee(existing, f) }),
    ]
  );
}

function openMergeModal(preAdded) {
  const realUsers = state.employees.filter((e) => !String(e.userId || e.id).startsWith("pre_"));
  let selectedId = realUsers[0]?.id || "";
  if (!realUsers.length) {
    toast("No signed-in Google accounts available to link yet.", "error");
    return;
  }
  openModal(
    `Link Pre-Added Profile — ${preAdded.fullName}`,
    [
      el("p", {
        class: "card-subtitle",
        text: "Select the signed-in Google account to copy salary, code, balances, and reporting manager into:",
      }),
      el(
        "div",
        { class: "field", style: "margin-top:12px" },
        el("label", { text: "Target Signed-In Account" }),
        el(
          "select",
          { onChange: (e) => { selectedId = e.target.value; } },
          ...realUsers.map((u) =>
            el("option", { value: u.id, text: `${u.fullName} (${u.email})` })
          )
        )
      ),
    ],
    [
      el("button", { class: "btn btn-outline", text: "Cancel", onClick: closeModal }),
      el("button", {
        class: "btn btn-bronze",
        text: "Merge & Link",
        onClick: () => {
          const target = realUsers.find((u) => u.id === selectedId);
          if (target) mergePreAddedEmployee(preAdded, target);
        },
      }),
    ]
  );
}

function calculateMonthlyPayrollSync(periodKey, emp, allHolidays, allAttendance) {
  if (!/^\d{4}-\d{2}$/.test(String(periodKey || "")) || !emp) return null;
  const year = Number(periodKey.slice(0, 4));
  const monthIdx = Number(periodKey.slice(5, 7)) - 1;
  if (monthIdx < 0 || monthIdx > 11) return null;

  const totalDays = new Date(Date.UTC(year, monthIdx + 1, 0)).getUTCDate();
  const prefix = `${periodKey}-`;
  const today = todayDateKey();

  const paidByDate = new Map();
  for (const h of allHolidays || []) {
    if (!String(h.dateKey || "").startsWith(prefix)) continue;
    if (h.type === "RESTRICTED") continue;
    if (!paidByDate.has(h.dateKey)) paidByDate.set(h.dateKey, h);
  }

  let mondayOffs = 0;
  let scheduledWorking = 0;
  let elapsedWorking = 0;
  const paidHolidays = [];

  for (let day = 1; day <= totalDays; day++) {
    const dt = new Date(Date.UTC(year, monthIdx, day));
    const dKey = `${periodKey}-${String(day).padStart(2, "0")}`;
    const isMonday = dt.getUTCDay() === 1;
    const hol = paidByDate.get(dKey);
    if (isMonday) {
      mondayOffs++;
    } else if (hol) {
      paidHolidays.push(hol);
    } else {
      scheduledWorking++;
      if (dKey <= today) elapsedWorking++;
    }
  }

  const safeWorkingDays = Math.max(1, scheduledWorking);
  const uid = emp.userId || emp.id;
  const userRecs = (allAttendance || []).filter(
    (a) => a.userId === uid && String(a.dateKey || "").startsWith(prefix)
  );
  const presentSet = new Set(userRecs.filter((a) => a.status !== "ABSENT").map((a) => a.dateKey));
  const lateSet = new Set(userRecs.filter((a) => a.status === "LATE").map((a) => a.dateKey));
  const presentDays = presentSet.size;
  const lateDays = lateSet.size;

  const absentDays = periodKey > today.slice(0, 7) ? 0 : Math.max(0, elapsedWorking - presentDays);
  const gross = Math.max(0, Number(emp.monthlySalary || 0));
  const suggestedLop = gross > 0 && absentDays > 0 ? Math.round(gross * (absentDays / safeWorkingDays)) : 0;
  const holidayNote = paidHolidays.length
    ? `Paid holidays (${paidHolidays.length}): ${paidHolidays.map((h) => h.name).join(", ")} • ${safeWorkingDays} working days`
    : "";

  return {
    periodKey,
    totalDays,
    mondayOffs,
    paidHolidays,
    scheduledWorkingDays: safeWorkingDays,
    elapsedWorkingDays: elapsedWorking,
    presentDays,
    lateDays,
    absentDays,
    suggestedLop,
    exceedsLateLimit: lateDays > COMPANY_CONSTANTS.maxLateDaysPerMonth,
    holidayNote,
  };
}

function openPublishPayslipModal(preselectedEmp = null) {
  const emp = preselectedEmp || state.employees[0];
  if (!emp) {
    toast("Add an employee first before publishing a payslip.", "error");
    return;
  }
  const initPeriod = currentPeriodKey();
  const initGross = Number(emp.monthlySalary || 0);
  const initSync = calculateMonthlyPayrollSync(initPeriod, emp, state.holidays, state.attendance);

  const f = {
    empId: emp.id,
    periodKey: initPeriod,
    basicPay: Math.round(initGross * 0.6),
    hra: Math.round(initGross * 0.24),
    allowances: Math.round(initGross * 0.16),
    deductions: initSync ? initSync.suggestedLop : 0,
    daysPresent: initSync ? Math.min(31, initSync.presentDays + initSync.paidHolidays.length) : 0,
    daysAbsent: initSync ? Math.min(31, initSync.absentDays) : 0,
    paymentStatus: "PAID",
    notes: initSync ? initSync.holidayNote : "",
  };

  const netDisplay = el("strong", { text: formatCurrency(f.basicPay + f.hra + f.allowances - f.deductions) });
  const inputs = {};
  const syncBox = el("div", { class: "info-box", style: "margin-bottom:12px;font-size:13px;line-height:1.45" });

  const refreshNet = () => {
    netDisplay.textContent = formatCurrency(
      Math.max(0, Number(f.basicPay || 0) + Number(f.hra || 0) + Number(f.allowances || 0) - Number(f.deductions || 0))
    );
  };

  const renderSyncBanner = (applyValues = false) => {
    clearNode(syncBox);
    const targetEmp = state.employees.find((e) => e.id === f.empId) || emp;
    const s = calculateMonthlyPayrollSync(f.periodKey, targetEmp, state.holidays, state.attendance);
    if (!s) {
      syncBox.appendChild(el("span", { text: "Enter a valid pay month (YYYY-MM) to sync holidays & attendance." }));
      return;
    }
    if (applyValues) {
      const gross = Number(targetEmp.monthlySalary || 0);
      f.basicPay = Math.round(gross * 0.6);
      f.hra = Math.round(gross * 0.24);
      f.allowances = Math.round(gross * 0.16);
      f.deductions = s.suggestedLop;
      f.daysPresent = Math.min(31, s.presentDays + s.paidHolidays.length);
      f.daysAbsent = Math.min(31, s.absentDays);
      f.notes = s.holidayNote;
      for (const k of ["basicPay", "hra", "allowances", "deductions", "daysPresent", "daysAbsent", "notes"]) {
        if (inputs[k]) inputs[k].value = f[k];
      }
      refreshNet();
    }
    syncBox.appendChild(el("strong", { text: `Synced Holidays & Attendance (${s.periodKey})` }));
    syncBox.appendChild(
      el("div", {
        style: "color:#475569;margin-top:4px",
        text: `Working days: ${s.scheduledWorkingDays} • Monday offs: ${s.mondayOffs} • Paid holidays: ${s.paidHolidays.length}`,
      })
    );
    if (s.paidHolidays.length) {
      syncBox.appendChild(
        el("div", {
          style: "color:#1b6b4c;font-weight:600;margin-top:2px",
          text: `Paid: ${s.paidHolidays.map((h) => `${h.name} (${h.dateKey.slice(-2)})`).join(", ")}`,
        })
      );
    }
    syncBox.appendChild(
      el("div", {
        style: "color:#475569;margin-top:2px",
        text: `Present: ${s.presentDays} • Late: ${s.lateDays}/${COMPANY_CONSTANTS.maxLateDaysPerMonth} • Absent (excl. holidays): ${s.absentDays}`,
      })
    );
    if (s.exceedsLateLimit) {
      syncBox.appendChild(
        el("div", {
          style: "color:#b42318;font-weight:600;margin-top:2px",
          text: `Warning: Exceeds ${COMPANY_CONSTANTS.maxLateDaysPerMonth} late arrivals/month policy.`,
        })
      );
    }
    if (s.suggestedLop > 0) {
      syncBox.appendChild(
        el("div", {
          style: "color:#9c6637;font-weight:600;margin-top:2px",
          text: `Suggested LOP deduction: ${formatCurrency(s.suggestedLop)}`,
        })
      );
    }
    syncBox.appendChild(
      el("div", { style: "margin-top:8px" },
        el("button", {
          type: "button",
          class: "btn btn-outline btn-sm",
          text: "Apply Synced Days & Holidays",
          onClick: () => renderSyncBanner(true),
        })
      )
    );
  };

  const numField = (key, label) => {
    const inp = el("input", {
      type: "number",
      value: f[key],
      onInput: (e) => { f[key] = Number(e.target.value || 0); refreshNet(); },
    });
    inputs[key] = inp;
    return el("div", { class: "field" }, el("label", { text: label }), inp);
  };

  const notesInput = el("input", {
    type: "text",
    value: f.notes,
    onInput: (e) => { f.notes = e.target.value; },
  });
  inputs.notes = notesInput;

  renderSyncBanner(false);

  openModal(
    "Publish Monthly Payslip",
    [
      syncBox,
      el(
        "div",
        { class: "form-grid" },
        el(
          "div",
          { class: "field form-span-2" },
          el("label", { text: "Employee" }),
          el(
            "select",
            {
              onChange: (e) => {
                f.empId = e.target.value;
                renderSyncBanner(true);
              },
            },
            ...state.employees.map((u) =>
              el("option", { value: u.id, text: `${u.fullName} (${u.employeeCode})`, selected: u.id === f.empId })
            )
          )
        ),
        el(
          "div",
          { class: "field" },
          el("label", { text: "Pay Month (YYYY-MM)" }),
          el("input", {
            type: "text",
            value: f.periodKey,
            onInput: (e) => {
              f.periodKey = e.target.value.trim();
              renderSyncBanner(/^\d{4}-\d{2}$/.test(f.periodKey));
            },
          })
        ),
        el(
          "div",
          { class: "field" },
          el("label", { text: "Payment Status" }),
          el(
            "select",
            { onChange: (e) => { f.paymentStatus = e.target.value; } },
            el("option", { value: "PAID", text: "Paid", selected: true }),
            el("option", { value: "PROCESSING", text: "Processing" })
          )
        ),
        numField("basicPay", "Basic Pay (₹)"),
        numField("hra", "HRA (₹)"),
        numField("allowances", "Allowances (₹)"),
        numField("deductions", "Deductions (₹)"),
        numField("daysPresent", "Paid Days (Present + Holidays)"),
        numField("daysAbsent", "Absent Days"),
        el(
          "div",
          { class: "field form-span-2" },
          el("label", { text: "Remarks (Includes Paid Holidays)" }),
          notesInput
        )
      ),
      el("div", { class: "info-box", style: "margin-top:12px;display:flex;justify-content:space-between;" }, "Net Payable:", netDisplay),
    ],
    [
      el("button", { class: "btn btn-outline", text: "Cancel", onClick: closeModal }),
      el("button", {
        class: "btn btn-bronze",
        text: "Publish Payslip",
        onClick: () => {
          const target = state.employees.find((e) => e.id === f.empId);
          if (target) savePayslip(target, f);
        },
      }),
    ]
  );
}

function openPayslipPrintModal(slip) {
  const row = (label, value) =>
    el("div", { style: "display:flex;justify-content:space-between;padding:6px 0;border-bottom:1px solid #eee;" },
      el("span", { style: "color:#5a6375", text: label }),
      el("strong", { text: value })
    );
  openModal(
    `Payslip — ${slip.periodMonth}`,
    [
      el(
        "div",
        { class: "payslip-sheet print-target" },
        el(
          "div",
          { class: "payslip-banner" },
          el("h2", { text: "SHUBHYOG ASSOCIATES" }),
          el("p", { text: `REAL ESTATE DEVELOPMENT • OFFICIAL SALARY SLIP • ${slip.periodMonth}` })
        ),
        el(
          "div",
          { class: "payslip-body" },
          row("Employee", `${slip.employeeName} (${slip.employeeCode})`),
          row("Department / Role", `${slip.department} • ${slip.designation}`),
          row("Days Present / Absent", `${slip.daysPresent} present • ${slip.daysAbsent} absent`),
          row("Basic Pay", formatCurrency(slip.basicPay)),
          row("HRA", formatCurrency(slip.hra)),
          row("Allowances", formatCurrency(slip.allowances)),
          row("Deductions", `- ${formatCurrency(slip.deductions)}`),
          el("div", { class: "payslip-net" }, el("span", { text: "NET PAYABLE" }), el("span", { text: formatCurrency(slip.netPay) })),
          slip.notes ? el("p", { class: "card-subtitle", text: `Remarks: ${slip.notes}` }) : null
        )
      ),
    ],
    [
      el("button", { class: "btn btn-outline", text: "Close", onClick: closeModal }),
      el("button", { class: "btn btn-primary", text: "Print / Save PDF", onClick: () => window.print() }),
    ]
  );
}

async function uploadEmployeeDocument(f) {
  const title = String(f.title || "").trim().slice(0, 120);
  if (!title) {
    toast("Please enter a document title.", "error");
    return;
  }
  const file = f.file;
  if (!file) {
    toast("Please choose a PDF, JPG, or PNG file.", "error");
    return;
  }
  const mimeType = normalizeDocMime(file);
  if (!mimeType || !ALLOWED_DOC_MIMES.has(mimeType)) {
    toast("Only PDF, JPG, and PNG files are allowed.", "error");
    return;
  }
  if (file.size <= 0 || file.size > MAX_DOC_BYTES) {
    toast(`File must be between 1 byte and 4 MB (selected: ${formatBytes(file.size)}).`, "error");
    return;
  }

  const targetUserId = f.targetUserId || ALL_EMPLOYEES_TARGET;
  const targetEmp = state.employees.find((e) => (e.userId || e.id) === targetUserId);
  const targetName =
    targetUserId === ALL_EMPLOYEES_TARGET
      ? "All Employees"
      : String(targetEmp?.fullName || targetEmp?.email || "Employee").slice(0, 100);
  const fileName = sanitizeDocName(file.name, mimeType);

  try {
    toast("Uploading document…", "info");
    const buffer = await file.arrayBuffer();
    const base64 = arrayBufferToBase64(buffer);
    const chunks = [];
    for (let i = 0; i < base64.length; i += DOC_CHUNK_CHARS) {
      chunks.push(base64.slice(i, i + DOC_CHUNK_CHARS));
    }
    if (chunks.length < 1 || chunks.length > 10) {
      toast("File exceeds supported chunk limit.", "error");
      return;
    }

    const docRef = doc(collection(state.db, "employee_documents"));
    const payload = {
      userId: targetUserId,
      employeeName: targetName,
      category: f.category || "SALARY_SLIP",
      title,
      fileName,
      mimeType,
      sizeBytes: file.size,
      chunkCount: chunks.length,
      uploadedBy: state.user.uid,
      uploadedByName: String(state.profile?.fullName || "HR Admin").slice(0, 100),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    const cleanNotes = String(f.notes || "").trim().slice(0, 300);
    if (cleanNotes) payload.notes = cleanNotes;

    await setDoc(docRef, payload);

    for (let i = 0; i < chunks.length; i++) {
      await setDoc(doc(state.db, "employee_documents", docRef.id, "chunks", `chunk_${i}`), {
        index: i,
        data: chunks[i],
      });
    }

    if (targetUserId !== ALL_EMPLOYEES_TARGET && !String(targetUserId).startsWith("pre_")) {
      const catLabel = docCategoryLabel(payload.category);
      await notifyUser(
        targetUserId,
        `New Document: ${catLabel}`,
        `"${title}" has been uploaded and is ready to download in your app.`,
        payload.category === "SALARY_SLIP" ? "PAYSLIP" : "SYSTEM"
      );
    }

    closeModal();
    toast(`Uploaded "${title}" for ${targetName}`, "success");
  } catch (err) {
    toast(`Upload failed: ${err?.message || "Unknown error"}`, "error");
  }
}

async function downloadEmployeeDocument(item) {
  try {
    toast(`Preparing "${item.title}"…`, "info");
    const snap = await getDocs(collection(state.db, "employee_documents", item.id, "chunks"));
    const parts = snap.docs
      .map((d) => ({ index: Number(d.data().index), data: String(d.data().data || "") }))
      .filter((p) => Number.isFinite(p.index) && p.data.length > 0)
      .sort((a, b) => a.index - b.index);
    if (!parts.length) {
      toast("Document content is unavailable.", "error");
      return;
    }
    const bytes = base64ToUint8Array(parts.map((p) => p.data).join(""));
    const blob = new Blob([bytes], { type: item.mimeType || "application/octet-stream" });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = sanitizeDocName(item.fileName || item.title, item.mimeType || "application/pdf");
    document.body.appendChild(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 5000);
    toast(`Downloaded "${item.title}"`, "success");
  } catch (err) {
    toast(`Download failed: ${err?.message || "Unknown error"}`, "error");
  }
}

async function deleteEmployeeDocument(item) {
  if (!window.confirm(`Permanently delete "${item.title}" (${item.employeeName})? Employees will no longer be able to download it.`)) {
    return;
  }
  try {
    const snap = await getDocs(collection(state.db, "employee_documents", item.id, "chunks"));
    const batch = writeBatch(state.db);
    snap.docs.forEach((d) => batch.delete(d.ref));
    batch.delete(doc(state.db, "employee_documents", item.id));
    await batch.commit();
    toast(`Deleted "${item.title}"`, "success");
  } catch (err) {
    toast(`Delete failed: ${err?.message || "Unknown error"}`, "error");
  }
}

function openUploadDocumentModal() {
  const f = {
    targetUserId: ALL_EMPLOYEES_TARGET,
    category: "SALARY_SLIP",
    title: "",
    notes: "",
    file: null,
  };
  const titleInput = el("input", {
    type: "text",
    placeholder: "e.g., Dec 2026 Salary Slip or Offer Letter",
    onInput: (e) => { f.title = e.target.value; },
  });
  const fileMeta = el("span", {
    class: "field-hint",
    text: "Accepted formats: PDF, JPG, or PNG • Maximum size: 4 MB",
  });

  openModal(
    "Upload Employee Document",
    [
      el(
        "div",
        { class: "form-grid" },
        el(
          "div",
          { class: "field form-span-2" },
          el("label", { text: "Recipient" }),
          el(
            "select",
            { onChange: (e) => { f.targetUserId = e.target.value; } },
            el("option", { value: ALL_EMPLOYEES_TARGET, text: "All Employees (Company-Wide)" }),
            ...state.employees.map((emp) => {
              const uid = emp.userId || emp.id;
              return el("option", { value: uid, text: `${emp.fullName || emp.email} (${emp.employeeCode || "Staff"})` });
            })
          )
        ),
        el(
          "div",
          { class: "field form-span-2" },
          el("label", { text: "Document Type" }),
          el(
            "select",
            { onChange: (e) => { f.category = e.target.value; } },
            ...DOC_CATEGORIES.map((c) => el("option", { value: c.id, text: c.label, selected: c.id === f.category }))
          )
        ),
        el("div", { class: "field form-span-2" }, el("label", { text: "Document Title *" }), titleInput),
        el(
          "div",
          { class: "field form-span-2" },
          el("label", { text: "Notes (Optional)" }),
          el("input", {
            type: "text",
            placeholder: "Brief note shown to the employee",
            onInput: (e) => { f.notes = e.target.value; },
          })
        ),
        el(
          "div",
          { class: "field form-span-2" },
          el("label", { text: "Select File *" }),
          el("input", {
            type: "file",
            accept: "application/pdf,image/jpeg,image/png",
            onChange: (e) => {
              const file = e.target.files?.[0] || null;
              f.file = file;
              if (!file) {
                fileMeta.textContent = "Accepted formats: PDF, JPG, or PNG • Maximum size: 4 MB";
                return;
              }
              fileMeta.textContent = `Selected: ${file.name} (${formatBytes(file.size)})`;
              if (!f.title.trim()) {
                f.title = file.name.replace(/\.[^.]+$/, "").replace(/_/g, " ").trim().slice(0, 120);
                titleInput.value = f.title;
              }
            },
          }),
          fileMeta
        )
      ),
    ],
    [
      el("button", { class: "btn btn-outline", text: "Cancel", onClick: closeModal }),
      el("button", { class: "btn btn-bronze", text: "Upload Document", onClick: () => uploadEmployeeDocument(f) }),
    ]
  );
}

function openDecisionModal(type, req, decision) {
  let comment = "";
  openModal(
    `${decision === "APPROVED" ? "Approve" : "Decline"} ${type === "leave" ? "Leave" : "Regularisation"} Request`,
    [
      el("p", {
        class: "card-subtitle",
        text: `${req.employeeName} • ${type === "leave" ? `${req.startDate} to ${req.endDate}` : `${req.dateKey} (${req.requestedClockIn})`}`,
      }),
      el(
        "div",
        { class: "field", style: "margin-top:12px" },
        el("label", { text: "Manager Comment (Optional)" }),
        el("textarea", {
          rows: 3,
          placeholder: "Add a short note for the employee…",
          onInput: (e) => { comment = e.target.value; },
        })
      ),
    ],
    [
      el("button", { class: "btn btn-outline", text: "Cancel", onClick: closeModal }),
      el("button", {
        class: decision === "APPROVED" ? "btn btn-emerald" : "btn btn-danger",
        text: decision === "APPROVED" ? "Confirm Approve" : "Confirm Decline",
        onClick: () => (type === "leave" ? reviewLeave(req, decision, comment) : reviewRegularisation(req, decision, comment)),
      }),
    ]
  );
}

function openResignationDecisionModal(req, decision) {
  let approvedLwd = req.approvedLastWorkingDay || req.proposedLastWorkingDay || req.minLastWorkingDay;
  let comment = "";
  const isApprove = decision === "APPROVED";

  openModal(
    isApprove ? "Accept Resignation (1-Month Notice)" : "Decline Resignation Request",
    [
      el("p", {
        class: "card-subtitle",
        text: `${req.employeeName} (${req.employeeCode || "Staff"}) • Submitted ${req.resignationDate} • Min 1-Month LWD: ${req.minLastWorkingDay}`,
      }),
      isApprove
        ? el(
            "div",
            { class: "field", style: "margin-top:12px" },
            el("label", { text: "Confirmed Last Working Day *" }),
            el("input", {
              type: "date",
              value: approvedLwd,
              min: req.minLastWorkingDay,
              onInput: (e) => { approvedLwd = e.target.value; },
              onChange: (e) => { approvedLwd = e.target.value; },
            }),
            el("span", {
              class: "field-hint",
              text: `Must be on or after ${req.minLastWorkingDay} to comply with the mandatory 1-month notice period policy. Employee stays ACTIVE until exit.`,
            })
          )
        : null,
      el(
        "div",
        { class: "field", style: "margin-top:12px" },
        el("label", { text: "HR Comment (Optional)" }),
        el("textarea", {
          rows: 3,
          placeholder: isApprove ? "Add exit handover instructions or note…" : "Add reason for declining…",
          onInput: (e) => { comment = e.target.value; },
        })
      ),
    ],
    [
      el("button", { class: "btn btn-outline", text: "Cancel", onClick: closeModal }),
      el("button", {
        class: isApprove ? "btn btn-emerald" : "btn btn-danger",
        text: isApprove ? "Confirm Accept" : "Confirm Decline",
        onClick: () => reviewResignation(req, decision, approvedLwd, comment),
      }),
    ]
  );
}

// --- Screen Renderers ---
function renderSetupScreen() {
  let snippetText = "";
  const errBox = el("div", { class: "error-box", style: "display:none;margin-top:12px" });

  return el(
    "div",
    { class: "auth-shell" },
    el(
      "div",
      { class: "auth-card" },
      el(
        "div",
        { class: "auth-logo-wrap" },
        el("img", { src: "./shubhyog_logo.jpg", alt: "Shubhyog Associates Logo", class: "auth-logo" }),
        el("span", { class: "badge-eyebrow", text: "One-Time Laptop Setup" }),
        el("h1", { text: "Connect Firebase Web" }),
        el("p", {
          text: `Paste your Firebase Web App config for project ${DEFAULT_FIREBASE_META.projectId} to enable laptop Google Sign-In.`,
        })
      ),
      el(
        "div",
        { class: "field" },
        el("label", { text: "Firebase Web Config (JSON or JS snippet)" }),
        el("textarea", {
          rows: 6,
          placeholder: '{\n  "apiKey": "...",\n  "authDomain": "gen-lang-client-0866792612.firebaseapp.com",\n  "projectId": "gen-lang-client-0866792612",\n  "appId": "..."\n}',
          onInput: (e) => { snippetText = e.target.value; },
        }),
        el("span", {
          class: "field-hint",
          text: "Find this in Firebase Console → Project Settings → Your Apps → Add Web App (</>). Stored only in your browser.",
        })
      ),
      errBox,
      el("div", { style: "margin-top:16px" },
        el("button", {
          class: "btn btn-bronze btn-full",
          text: "Save & Connect Admin Portal",
          onClick: () => {
            const parsed = parseFirebaseSnippet(snippetText);
            if (!parsed || !parsed.apiKey) {
              errBox.style.display = "block";
              errBox.textContent = "Could not find apiKey in the snippet. Copy the full firebaseConfig object from Firebase Console.";
              return;
            }
            state.fbConfig = saveStoredFirebaseConfig(parsed);
            initFirebase(state.fbConfig);
          },
        })
      )
    )
  );
}

function renderSignInScreen() {
  return el(
    "div",
    { class: "auth-shell" },
    el(
      "div",
      { class: "auth-card" },
      el(
        "div",
        { class: "auth-logo-wrap" },
        el("img", { src: "./shubhyog_logo.jpg", alt: "Shubhyog Associates Logo", class: "auth-logo" }),
        el("span", { class: "badge-eyebrow", text: "Shubhyog Associates • Web Admin" }),
        el("h1", { text: "HR Admin Portal" }),
        el("p", {
          text: "Sign in with your authorized HR Admin Google account to manage employees, approvals, payroll, and the 200 m office circle.",
        })
      ),
      state.authError ? el("div", { class: "error-box", style: "margin-bottom:14px", text: state.authError }) : null,
      el("button", {
        class: "btn btn-primary btn-full",
        text: state.authChecking ? "Checking session…" : "Sign in with Google",
        disabled: state.authChecking,
        onClick: async () => {
          try {
            const provider = new GoogleAuthProvider();
            provider.setCustomParameters({ prompt: "select_account" });
            await signInWithPopup(state.auth, provider);
          } catch (err) {
            state.authError = err?.message || "Google Sign-In failed. Add your website domain under Firebase Auth → Authorized Domains.";
            render();
          }
        },
      }),
      el(
        "div",
        { style: "margin-top:16px;text-align:center" },
        el("button", {
          class: "btn btn-outline btn-sm",
          text: "Change Firebase Config",
          onClick: () => {
            clearStoredFirebaseConfig();
            state.fbConfig = null;
            render();
          },
        })
      )
    )
  );
}

function renderAccessDenied() {
  return el(
    "div",
    { class: "auth-shell" },
    el(
      "div",
      { class: "auth-card" },
      el(
        "div",
        { class: "auth-logo-wrap" },
        el("img", { src: "./shubhyog_logo.jpg", alt: "Shubhyog Associates Logo", class: "auth-logo" }),
        el("span", { class: "badge-eyebrow", text: "Access Restricted" }),
        el("h1", { text: "HR Admin Only" }),
        el("p", {
          text: `You are signed in as ${state.user?.email || "an employee"}. This laptop portal is restricted to HR Administrators (${COMPANY_CONSTANTS.adminEmail}). Employees should use the Shubhyog HR Android app.`,
        })
      ),
      el("button", {
        class: "btn btn-primary btn-full",
        text: "Sign Out & Switch Account",
        onClick: () => signOut(state.auth),
      })
    )
  );
}

function renderAnalytics() {
  const today = todayDateKey();
  const activeEmps = state.employees.filter((e) => e.activeStatus === "ACTIVE");
  const todayRecs = state.attendance.filter((a) => a.dateKey === today);
  const presentToday = todayRecs.filter((a) => a.status !== "ABSENT").length;
  const lateToday = todayRecs.filter((a) => a.status === "LATE").length;
  const pendingLeaves = state.leaves.filter((l) => l.status === "PENDING").length;
  const pendingRegs = state.regularisations.filter((r) => r.status === "PENDING").length;
  const pendingResigns = state.resignations.filter((r) => r.status === "PENDING").length;
  const completed = state.attendance.filter((a) => Number(a.hoursWorked || 0) > 0);
  const avgHrs = completed.length
    ? (completed.reduce((acc, a) => acc + Number(a.hoursWorked || 0), 0) / completed.length).toFixed(1)
    : "0.0";

  // 7-day bar chart
  const days = [];
  for (let i = 6; i >= 0; i--) {
    const d = new Date();
    d.setDate(d.getDate() - i);
    const key = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
    const label = d.toLocaleDateString("en-US", { weekday: "short" });
    const count = state.attendance.filter((a) => a.dateKey === key && a.status !== "ABSENT").length;
    days.push({ label, count });
  }
  const maxCount = Math.max(1, ...days.map((d) => d.count));

  // Department headcount
  const deptMap = new Map();
  for (const e of activeEmps) {
    const k = e.department || "General";
    deptMap.set(k, (deptMap.get(k) || 0) + 1);
  }
  const depts = [...deptMap.entries()].sort((a, b) => b[1] - a[1]);
  const maxDept = Math.max(1, ...depts.map((d) => d[1]));
  const office = currentOfficeConfig();

  return [
    el(
      "div",
      { class: "kpi-grid" },
      el("div", { class: "card" }, el("div", { class: "kpi-label", text: "Active Staff" }), el("div", { class: "kpi-value", text: activeEmps.length }), el("div", { class: "kpi-meta", text: `${state.employees.length} total records` })),
      el("div", { class: "card" }, el("div", { class: "kpi-label", text: "Present Today" }), el("div", { class: "kpi-value", text: presentToday }), el("div", { class: "kpi-meta", text: `${lateToday} late arrivals` })),
      el("div", { class: "card" }, el("div", { class: "kpi-label", text: "Avg Shift" }), el("div", { class: "kpi-value", text: `${avgHrs}h` }), el("div", { class: "kpi-meta", text: `Official: ${COMPANY_CONSTANTS.shiftHoursLabel}` })),
      el("div", { class: "card" }, el("div", { class: "kpi-label", text: "Pending Approvals" }), el("div", { class: "kpi-value", text: pendingLeaves + pendingRegs + pendingResigns }), el("div", { class: "kpi-meta", text: `${pendingLeaves} leaves • ${pendingRegs} reg • ${pendingResigns} resign` }))
    ),
    el(
      "div",
      { class: "grid-2" },
      el(
        "div",
        { class: "card" },
        el("div", { class: "card-header" }, el("div", {}, el("h3", { text: "7-Day Attendance Trend" }), el("span", { class: "card-subtitle", text: "Daily check-ins synced live from mobile app" }))),
        el(
          "div",
          { class: "bar-chart" },
          ...days.map((d) =>
            el(
              "div",
              { class: "bar-col" },
              el("span", { class: "bar-count", text: d.count }),
              el("div", { class: "bar-fill", style: `height:${Math.max(6, Math.round((d.count / maxCount) * 120))}px` }),
              el("span", { class: "bar-label", text: d.label })
            )
          )
        )
      ),
      el(
        "div",
        { class: "card" },
        el("div", { class: "card-header" }, el("div", {}, el("h3", { text: "Department Headcount" }), el("span", { class: "card-subtitle", text: "Active employees by team" }))),
        depts.length
          ? el(
              "div",
              { class: "dept-list" },
              ...depts.map(([name, count]) =>
                el(
                  "div",
                  { class: "dept-row" },
                  el("div", { class: "dept-row-head" }, el("span", { text: name }), el("strong", { text: count })),
                  el("div", { class: "dept-track" }, el("div", { class: "dept-fill", style: `width:${Math.round((count / maxDept) * 100)}%` }))
                )
              )
            )
          : el("div", { class: "empty-state" }, el("h4", { text: "No active employees yet" }), el("p", { text: "Go to Team to add employees." }))
      )
    ),
    el(
      "div",
      { class: "card", style: "display:flex;align-items:center;justify-content:space-between;gap:16px;flex-wrap:wrap" },
      el(
        "div",
        {},
        el("h3", { style: "margin:0 0 4px;font-size:16px;color:#14213d", text: `${office.officeName} (${Math.round(office.radiusMeters)} m circle)` }),
        el("span", { class: "card-subtitle", text: `${office.officeAddress} • ${Number(office.latitude).toFixed(6)}, ${Number(office.longitude).toFixed(6)} • ${office.enforceGeofence ? "Enforced" : "Paused"}` })
      ),
      el("button", { class: "btn btn-outline", text: "Edit Office Geofence", onClick: () => { state.activeSection = "geofence"; render(); } })
    ),
    el(
      "div",
      { class: "card", style: "display:flex;align-items:center;justify-content:space-between;gap:16px;flex-wrap:wrap" },
      el(
        "div",
        {},
        el("h3", { style: "margin:0 0 4px;font-size:16px;color:#14213d", text: "Holidays & Official HR Policies" }),
        el("span", {
          class: "card-subtitle",
          text: `${state.holidays.filter((h) => h.dateKey >= today).length} upcoming festival/company holidays • 1-month notice • Max 4 late/month • Tea & lunch breaks • Regularisation before 1:00 PM`,
        })
      ),
      el(
        "div",
        { style: "display:flex;gap:10px;flex-wrap:wrap" },
        el("button", { class: "btn btn-bronze", text: "Manage Holidays", onClick: () => { state.activeSection = "holidays"; render(); } }),
        el("button", { class: "btn btn-outline", text: "View HR Policies", onClick: () => { state.activeSection = "policies"; render(); } })
      )
    ),
  ];
}

function renderApprovals() {
  const pendingLeaves = state.leaves.filter((l) => l.status === "PENDING").length;
  const pendingRegs = state.regularisations.filter((r) => r.status === "PENDING").length;
  const pendingResigns = state.resignations.filter((r) => r.status === "PENDING").length;
  const today = todayDateKey();

  const listNode = el("div", { class: "request-list" });
  if (state.approvalTab === "leaves") {
    if (!state.leaves.length) {
      listNode.appendChild(el("div", { class: "card empty-state" }, el("h4", { text: "No leave requests yet" }), el("p", { text: "Requests submitted by employees appear here live." })));
    } else {
      for (const req of state.leaves) {
        listNode.appendChild(
          el(
            "div",
            { class: "request-card" },
            el(
              "div",
              { class: "request-head" },
              el("div", {}, el("strong", { text: `${req.employeeName} — ${req.leaveType} Leave` }), el("div", { class: "request-meta", text: `${req.department} • ${req.startDate} to ${req.endDate} (${req.daysCount} day${req.daysCount === 1 ? "" : "s"})` })),
              statusChip(req.status, leaveTone(req.status))
            ),
            el("div", { text: req.reason || "No reason provided." }),
            req.managerComment ? el("div", { class: "request-meta", text: `Comment: ${req.managerComment}` }) : null,
            req.status === "PENDING"
              ? el(
                  "div",
                  { class: "td-actions" },
                  el("button", { class: "btn btn-emerald btn-sm", text: "Approve", onClick: () => openDecisionModal("leave", req, "APPROVED") }),
                  el("button", { class: "btn btn-danger btn-sm", text: "Decline", onClick: () => openDecisionModal("leave", req, "REJECTED") })
                )
              : null
          )
        );
      }
    }
  } else if (state.approvalTab === "reg") {
    if (!state.regularisations.length) {
      listNode.appendChild(el("div", { class: "card empty-state" }, el("h4", { text: "No regularisation requests yet" }), el("p", { text: "Missed-login and site-visit requests appear here live." })));
    } else {
      for (const req of state.regularisations) {
        listNode.appendChild(
          el(
            "div",
            { class: "request-card" },
            el(
              "div",
              { class: "request-head" },
              el(
                "div",
                {},
                el("strong", { text: `${req.employeeName} — ${req.dateKey}` }),
                el("div", { class: "request-meta", text: `${req.department} • In: ${req.requestedClockIn}${req.requestedClockOut ? ` • Out: ${req.requestedClockOut}` : ""} • Manager: ${req.reportingManagerName || "HR Admin"}` })
              ),
              statusChip(req.status, leaveTone(req.status))
            ),
            el("div", { text: req.reason || "No reason provided." }),
            req.managerComment ? el("div", { class: "request-meta", text: `Comment: ${req.managerComment}` }) : null,
            req.status === "PENDING"
              ? el(
                  "div",
                  { class: "td-actions" },
                  el("button", { class: "btn btn-emerald btn-sm", text: "Approve & Mark Present", onClick: () => openDecisionModal("reg", req, "APPROVED") }),
                  el("button", { class: "btn btn-danger btn-sm", text: "Decline", onClick: () => openDecisionModal("reg", req, "REJECTED") })
                )
              : null
          )
        );
      }
    }
  } else {
    if (!state.resignations.length) {
      listNode.appendChild(
        el(
          "div",
          { class: "card empty-state" },
          el("h4", { text: "No resignation requests yet" }),
          el("p", { text: "Resignations submitted by employees (with mandatory 1-month notice period) appear here live." })
        )
      );
    } else {
      for (const req of state.resignations) {
        const effectiveLwd = req.approvedLastWorkingDay || req.proposedLastWorkingDay;
        const remainingDays = Math.max(0, noticeDaysBetween(today, effectiveLwd));
        const statusLabel = req.status === "APPROVED" ? "ACCEPTED (SERVING NOTICE)" : req.status;
        listNode.appendChild(
          el(
            "div",
            { class: "request-card" },
            el(
              "div",
              { class: "request-head" },
              el(
                "div",
                {},
                el("strong", { text: `${req.employeeName} (${req.employeeCode || "Staff"}) — ${req.department}` }),
                el("div", {
                  class: "request-meta",
                  text: `Submitted: ${req.resignationDate} • Min 1-Month LWD: ${req.minLastWorkingDay} • ${req.approvedLastWorkingDay ? "Confirmed" : "Proposed"} LWD: ${effectiveLwd}${(req.status === "PENDING" || req.status === "APPROVED") ? ` (${remainingDays} day${remainingDays === 1 ? "" : "s"} left)` : ""}`,
                })
              ),
              statusChip(statusLabel, leaveTone(req.status))
            ),
            el("div", { text: `Reason: ${req.reason || "No reason provided."}` }),
            req.handoverNotes ? el("div", { class: "request-meta", text: `Handover Notes: ${req.handoverNotes}` }) : null,
            req.managerComment ? el("div", { class: "request-meta", text: `HR Comment: ${req.managerComment}` }) : null,
            req.status === "PENDING"
              ? el(
                  "div",
                  { class: "td-actions" },
                  el("button", { class: "btn btn-emerald btn-sm", text: "Accept & Confirm LWD", onClick: () => openResignationDecisionModal(req, "APPROVED") }),
                  el("button", { class: "btn btn-danger btn-sm", text: "Decline", onClick: () => openResignationDecisionModal(req, "REJECTED") })
                )
              : null
          )
        );
      }
    }
  }

  return [
    el(
      "div",
      { class: "tab-bar" },
      el("button", { class: `tab-btn ${state.approvalTab === "leaves" ? "active" : ""}`, text: `Leave Requests (${pendingLeaves} pending)`, onClick: () => { state.approvalTab = "leaves"; render(); } }),
      el("button", { class: `tab-btn ${state.approvalTab === "reg" ? "active" : ""}`, text: `Regularisation (${pendingRegs} pending)`, onClick: () => { state.approvalTab = "reg"; render(); } }),
      el("button", { class: `tab-btn ${state.approvalTab === "resign" ? "active" : ""}`, text: `Resignations (${pendingResigns} pending)`, onClick: () => { state.approvalTab = "resign"; render(); } })
    ),
    listNode,
  ];
}

function renderAttendance() {
  const q = state.searchAttendance.trim().toLowerCase();
  const rows = state.attendance.filter((a) => {
    if (state.filterAttStatus !== "ALL" && a.status !== state.filterAttStatus) return false;
    if (!q) return true;
    return `${a.employeeName} ${a.department} ${a.dateKey} ${a.note || ""}`.toLowerCase().includes(q);
  });

  return [
    el(
      "div",
      { class: "card" },
      el(
        "div",
        { class: "table-toolbar" },
        el("input", {
          id: "att-search-input",
          type: "search",
          value: state.searchAttendance,
          placeholder: "Search employee, department, date…",
          style: "max-width:300px;padding:8px 12px;border:1px solid var(--border);border-radius:10px;",
          onInput: (e) => { state.searchAttendance = e.target.value; render(); },
        }),
        el(
          "select",
          {
            style: "padding:8px 12px;border:1px solid var(--border);border-radius:10px;",
            onChange: (e) => { state.filterAttStatus = e.target.value; render(); },
          },
          ...["ALL", "PRESENT", "LATE", "HALF_DAY", "ABSENT"].map((st) =>
            el("option", { value: st, text: st === "ALL" ? "All Statuses" : st, selected: st === state.filterAttStatus })
          )
        )
      ),
      rows.length
        ? el(
            "div",
            { class: "table-wrap" },
            el(
              "table",
              {},
              el("thead", {}, el("tr", {}, el("th", { text: "Date" }), el("th", { text: "Employee" }), el("th", { text: "Department" }), el("th", { text: "In" }), el("th", { text: "Out" }), el("th", { text: "Hours" }), el("th", { text: "GPS Check" }), el("th", { text: "Status" }))),
              el(
                "tbody",
                {},
                ...rows.map((a) =>
                  el(
                    "tr",
                    {},
                    el("td", { text: a.dateKey }),
                    el("td", {}, el("strong", { text: a.employeeName })),
                    el("td", { text: a.department }),
                    el("td", { text: a.clockInDisplay }),
                    el("td", { text: a.clockOutDisplay || "Active" }),
                    el("td", { text: Number(a.hoursWorked || 0) > 0 ? formatHours(a.hoursWorked) : "—" }),
                    el("td", { text: a.distanceFromOfficeMeters != null ? `${formatDistance(a.distanceFromOfficeMeters)}` : "—" }),
                    el("td", {}, statusChip(a.status, attendanceTone(a.status)))
                  )
                )
              )
            )
          )
        : el("div", { class: "empty-state" }, el("h4", { text: "No matching attendance records" }), el("p", { text: "Employee clock-ins appear here in real time." }))
    ),
  ];
}

function renderTeam() {
  const q = state.searchTeam.trim().toLowerCase();
  const rows = state.employees.filter((e) => {
    if (!q) return true;
    return `${e.fullName} ${e.email} ${e.employeeCode} ${e.department} ${e.designation}`.toLowerCase().includes(q);
  });

  return [
    el(
      "div",
      { class: "card" },
      el(
        "div",
        { class: "table-toolbar" },
        el("input", {
          id: "team-search-input",
          type: "search",
          value: state.searchTeam,
          placeholder: "Search employee name, code, email…",
          style: "max-width:300px;padding:8px 12px;border:1px solid var(--border);border-radius:10px;",
          onInput: (e) => { state.searchTeam = e.target.value; render(); },
        }),
        el("button", { class: "btn btn-bronze", text: "+ Add Employee", onClick: () => openEmployeeModal(null) })
      ),
      rows.length
        ? el(
            "div",
            { class: "table-wrap" },
            el(
              "table",
              {},
              el("thead", {}, el("tr", {}, el("th", { text: "Employee" }), el("th", { text: "Role" }), el("th", { text: "Department" }), el("th", { text: "Reporting Manager" }), el("th", { text: "Salary" }), el("th", { text: "Leaves" }), el("th", { text: "Status" }), el("th", { text: "Actions" }))),
              el(
                "tbody",
                {},
                ...rows.map((e) => {
                  const isPre = String(e.userId || e.id).startsWith("pre_");
                  return el(
                    "tr",
                    {},
                    el("td", {}, el("strong", { text: e.fullName }), el("div", { class: "request-meta", text: `${e.employeeCode} • ${e.email}` })),
                    el("td", {}, statusChip(e.role === "ADMIN" ? "HR ADMIN" : "EMPLOYEE", e.role === "ADMIN" ? "bronze" : "navy")),
                    el("td", {}, el("div", { text: e.department }), el("div", { class: "request-meta", text: e.designation })),
                    el("td", { text: e.reportingManagerName || "HR Admin" }),
                    el("td", { text: formatCurrency(e.monthlySalary) }),
                    el("td", { text: `${e.annualLeaveBalance ?? 0}A / ${e.sickLeaveBalance ?? 0}S` }),
                    el("td", {}, statusChip(isPre ? "PRE-ADDED" : e.activeStatus, isPre ? "amber" : e.activeStatus === "ACTIVE" ? "emerald" : "slate")),
                    el(
                      "td",
                      {},
                      el(
                        "div",
                        { class: "td-actions" },
                        el("button", { class: "btn btn-outline btn-sm", text: "Edit", onClick: () => openEmployeeModal(e) }),
                        isPre ? el("button", { class: "btn btn-bronze btn-sm", text: "Link", onClick: () => openMergeModal(e) }) : null,
                        isPre ? el("button", { class: "btn btn-danger btn-sm", text: "Delete", onClick: () => { if (confirm(`Delete pre-added profile for ${e.fullName}?`)) deleteEmployeeDoc(e); } }) : null
                      )
                    )
                  );
                })
              )
            )
          )
        : el("div", { class: "empty-state" }, el("h4", { text: "No employees found" }), el("p", { text: "Click + Add Employee to create your first team record." }))
    ),
  ];
}

function renderPayroll() {
  return [
    el(
      "div",
      { class: "card" },
      el(
        "div",
        { class: "table-toolbar" },
        el("div", {}, el("h3", { style: "margin:0;color:#14213d", text: "Monthly Payroll & Payslips" }), el("span", { class: "card-subtitle", text: "Published slips are instantly visible in each employee's Android app." })),
        el("button", { class: "btn btn-bronze", text: "+ Publish Payslip", onClick: () => openPublishPayslipModal(null) })
      ),
      state.payslips.length
        ? el(
            "div",
            { class: "table-wrap" },
            el(
              "table",
              {},
              el("thead", {}, el("tr", {}, el("th", { text: "Period" }), el("th", { text: "Employee" }), el("th", { text: "Department" }), el("th", { text: "Days" }), el("th", { text: "Net Pay" }), el("th", { text: "Status" }), el("th", { text: "PDF" }))),
              el(
                "tbody",
                {},
                ...state.payslips.map((p) =>
                  el(
                    "tr",
                    {},
                    el("td", { text: p.periodMonth }),
                    el("td", {}, el("strong", { text: p.employeeName }), el("div", { class: "request-meta", text: p.employeeCode })),
                    el("td", { text: p.department }),
                    el("td", { text: `${p.daysPresent}P / ${p.daysAbsent}A` }),
                    el("td", {}, el("strong", { text: formatCurrency(p.netPay) })),
                    el("td", {}, statusChip(p.paymentStatus, p.paymentStatus === "PAID" ? "emerald" : "amber")),
                    el("td", {}, el("button", { class: "btn btn-outline btn-sm", text: "View / Print", onClick: () => openPayslipPrintModal(p) }))
                  )
                )
              )
            )
          )
        : el("div", { class: "empty-state" }, el("h4", { text: "No payslips published yet" }), el("p", { text: "Click + Publish Payslip to issue the first salary slip." }))
    ),
  ];
}

function renderDocuments() {
  const filtered = state.filterDocCategory === "ALL"
    ? state.documents
    : state.documents.filter((d) => d.category === state.filterDocCategory);

  return [
    el(
      "div",
      { class: "card" },
      el(
        "div",
        { class: "card-header" },
        el(
          "div",
          {},
          el("h3", { text: `Employee Documents (${filtered.length})` }),
          el("span", { class: "card-subtitle", text: "Upload salary slips, offer letters, appointment letters, ID proofs, or policies (PDF / JPG / PNG, max 4 MB)." })
        ),
        el("button", { class: "btn btn-bronze btn-sm", text: "+ Upload Document", onClick: openUploadDocumentModal })
      ),
      el(
        "div",
        { class: "toolbar" },
        el(
          "select",
          {
            style: "max-width:260px",
            onChange: (e) => { state.filterDocCategory = e.target.value; render(); },
          },
          el("option", { value: "ALL", text: `All Categories (${state.documents.length})`, selected: state.filterDocCategory === "ALL" }),
          ...DOC_CATEGORIES.map((c) => {
            const count = state.documents.filter((d) => d.category === c.id).length;
            return el("option", { value: c.id, text: `${c.label} (${count})`, selected: state.filterDocCategory === c.id });
          })
        )
      ),
      filtered.length
        ? el(
            "div",
            { class: "table-wrap" },
            el(
              "table",
              {},
              el(
                "thead",
                {},
                el(
                  "tr",
                  {},
                  el("th", { text: "Document" }),
                  el("th", { text: "Category" }),
                  el("th", { text: "Recipient" }),
                  el("th", { text: "Size" }),
                  el("th", { text: "Actions" })
                )
              ),
              el(
                "tbody",
                {},
                ...filtered.map((item) =>
                  el(
                    "tr",
                    {},
                    el(
                      "td",
                      {},
                      el("strong", { text: item.title }),
                      el("div", { class: "request-meta", text: item.fileName }),
                      item.notes ? el("div", { class: "request-meta", text: item.notes }) : null
                    ),
                    el("td", {}, statusChip(docCategoryLabel(item.category), item.category === "SALARY_SLIP" ? "emerald" : "slate")),
                    el("td", {}, item.userId === ALL_EMPLOYEES_TARGET ? statusChip("All Employees", "amber") : el("span", { text: item.employeeName || "Employee" })),
                    el("td", { text: formatBytes(item.sizeBytes) }),
                    el(
                      "td",
                      {},
                      el(
                        "div",
                        { class: "btn-row" },
                        el("button", { class: "btn btn-outline btn-sm", text: "Download", onClick: () => downloadEmployeeDocument(item) }),
                        el("button", { class: "btn btn-danger btn-sm", text: "Delete", onClick: () => deleteEmployeeDocument(item) })
                      )
                    )
                  )
                )
              )
            )
          )
        : el(
            "div",
            { class: "empty-state" },
            el("h4", { text: "No documents uploaded yet" }),
            el("p", { text: "Click + Upload Document to share salary slips, offer letters, or policies with your team." })
          )
    ),
  ];
}

function renderGeofence() {
  const cfg = currentOfficeConfig();
  const f = {
    officeName: cfg.officeName,
    officeAddress: cfg.officeAddress,
    latitude: String(cfg.latitude),
    longitude: String(cfg.longitude),
    radiusMeters: String(Math.round(cfg.radiusMeters || 200)),
    enforceGeofence: Boolean(cfg.enforceGeofence),
  };

  const latInput = el("input", { type: "text", value: f.latitude, onInput: (e) => { f.latitude = e.target.value; } });
  const lngInput = el("input", { type: "text", value: f.longitude, onInput: (e) => { f.longitude = e.target.value; } });

  return [
    el(
      "div",
      { class: "card", style: "max-width:720px" },
      el("div", { class: "card-header" }, el("div", {}, el("h3", { text: "Office Attendance Circle (200 m Geofence)" }), el("span", { class: "card-subtitle", text: "Changes sync instantly to every employee's Android app." }))),
      el(
        "div",
        { class: "form-grid" },
        el("div", { class: "field form-span-2" }, el("label", { text: "Office Name" }), el("input", { type: "text", value: f.officeName, onInput: (e) => { f.officeName = e.target.value; } })),
        el(
          "div",
          { class: "field form-span-2" },
          el("label", { text: "Office Address or Google Maps Link" }),
          el("input", {
            type: "text",
            value: f.officeAddress,
            onInput: (e) => {
              f.officeAddress = e.target.value;
              const parsed = parseCoordinatesInput(e.target.value);
              if (parsed) {
                f.latitude = parsed.lat.toFixed(6);
                f.longitude = parsed.lng.toFixed(6);
                latInput.value = f.latitude;
                lngInput.value = f.longitude;
              }
            },
          }),
          el("span", { class: "field-hint", text: "Tip: Paste a Google Maps link or 'lat, lng' to auto-fill coordinates below." })
        ),
        el("div", { class: "field" }, el("label", { text: "Latitude" }), latInput),
        el("div", { class: "field" }, el("label", { text: "Longitude" }), lngInput),
        el("div", { class: "field" }, el("label", { text: "Allowed Radius (meters)" }), el("input", { type: "number", value: f.radiusMeters, onInput: (e) => { f.radiusMeters = e.target.value; } })),
        el(
          "div",
          { class: "field" },
          el("label", { text: "Enforcement Status" }),
          el(
            "select",
            { onChange: (e) => { f.enforceGeofence = e.target.value === "true"; } },
            el("option", { value: "true", text: "Enforced (Block Outside Circle)", selected: f.enforceGeofence }),
            el("option", { value: "false", text: "Paused (Allow Anywhere)", selected: !f.enforceGeofence })
          )
        )
      ),
      el(
        "div",
        { style: "display:flex;gap:10px;margin-top:18px;flex-wrap:wrap" },
        el("button", { class: "btn btn-bronze", text: "Save Office Geofence", onClick: () => saveOfficeSettings(f) }),
        el("a", {
          class: "btn btn-outline",
          href: `https://www.google.com/maps?q=${encodeURIComponent(f.latitude + "," + f.longitude)}`,
          target: "_blank",
          rel: "noopener noreferrer",
          style: "text-decoration:none",
          text: "Open Pin in Google Maps",
        })
      )
    ),
  ];
}

const HOLIDAY_TYPES = [
  { id: "FESTIVAL", label: "Festival" },
  { id: "NATIONAL", label: "National" },
  { id: "COMPANY", label: "Company" },
  { id: "RESTRICTED", label: "Optional / Restricted" },
];

function holidayTypeLabel(type) {
  return HOLIDAY_TYPES.find((t) => t.id === type)?.label || "Festival";
}

function holidayTypeTone(type) {
  if (type === "FESTIVAL") return "amber";
  if (type === "NATIONAL") return "navy";
  if (type === "COMPANY") return "emerald";
  return "slate";
}

async function saveHoliday(existing, formData) {
  try {
    const cleanName = String(formData.name || "").trim().slice(0, 80);
    const cleanDate = String(formData.dateKey || "").trim();
    const cleanDesc = String(formData.description || "").trim().slice(0, 300);
    const cleanType = HOLIDAY_TYPES.some((t) => t.id === formData.type) ? formData.type : "FESTIVAL";
    if (cleanName.length < 2) {
      toast("Holiday name must be at least 2 characters.", "error");
      return;
    }
    if (!isValidDateKey(cleanDate)) {
      toast("Please choose a valid holiday date.", "error");
      return;
    }
    if (!existing) {
      await addDoc(collection(state.db, "holidays"), {
        name: cleanName,
        dateKey: cleanDate,
        type: cleanType,
        ...(cleanDesc ? { description: cleanDesc } : {}),
        createdBy: state.user.uid,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
      toast(`Published holiday "${cleanName}".`, "success");
    } else {
      await updateDoc(doc(state.db, "holidays", existing.id), {
        name: cleanName,
        dateKey: cleanDate,
        type: cleanType,
        description: cleanDesc,
        updatedAt: serverTimestamp(),
      });
      toast(`Updated holiday "${cleanName}".`, "success");
    }
    closeModal();
  } catch (err) {
    toast(err?.message || "Failed to save holiday.", "error");
  }
}

async function deleteHolidayItem(holiday) {
  if (!window.confirm(`Remove "${holiday.name}" (${holiday.dateKey}) from the company holiday calendar?`)) {
    return;
  }
  try {
    await deleteDoc(doc(state.db, "holidays", holiday.id));
    toast(`Removed holiday "${holiday.name}".`, "success");
  } catch (err) {
    toast(err?.message || "Failed to delete holiday.", "error");
  }
}

function openHolidayModal(existing = null) {
  const f = {
    name: existing?.name || "",
    dateKey: existing?.dateKey || todayDateKey(),
    type: existing?.type || "FESTIVAL",
    description: existing?.description || "",
  };
  openModal(
    existing ? "Edit Festival / Holiday" : "Add Festival / Holiday",
    [
      el(
        "div",
        { class: "form-grid" },
        el(
          "div",
          { class: "field form-span-2" },
          el("label", { text: "Festival / Holiday Name *" }),
          el("input", {
            type: "text",
            value: f.name,
            placeholder: "e.g., Diwali, Gudi Padwa, Holi",
            onInput: (e) => { f.name = e.target.value; },
          })
        ),
        el(
          "div",
          { class: "field" },
          el("label", { text: "Date *" }),
          el("input", {
            type: "date",
            value: f.dateKey,
            onInput: (e) => { f.dateKey = e.target.value; },
            onChange: (e) => { f.dateKey = e.target.value; },
          })
        ),
        el(
          "div",
          { class: "field" },
          el("label", { text: "Holiday Type" }),
          el(
            "select",
            { onChange: (e) => { f.type = e.target.value; } },
            ...HOLIDAY_TYPES.map((t) => el("option", { value: t.id, text: t.label, selected: t.id === f.type }))
          )
        ),
        el(
          "div",
          { class: "field form-span-2" },
          el("label", { text: "Note / Greeting (Optional)" }),
          el("input", {
            type: "text",
            value: f.description,
            placeholder: "e.g., Office closed on account of Diwali",
            onInput: (e) => { f.description = e.target.value; },
          })
        )
      ),
    ],
    [
      el("button", { class: "btn btn-outline", text: "Cancel", onClick: closeModal }),
      el("button", {
        class: "btn btn-bronze",
        text: existing ? "Save Changes" : "Publish Holiday",
        onClick: () => saveHoliday(existing, f),
      }),
    ]
  );
}

function renderHolidays() {
  const today = todayDateKey();
  const upcoming = state.holidays.filter((h) => h.dateKey >= today);
  const past = state.holidays.filter((h) => h.dateKey < today).sort((a, b) => String(b.dateKey).localeCompare(String(a.dateKey)));

  const buildRow = (h, isPast) =>
    el(
      "div",
      { class: "request-card", style: isPast ? "opacity:0.72" : "" },
      el(
        "div",
        { class: "request-head" },
        el(
          "div",
          {},
          el("strong", { text: h.name }),
          el("div", { class: "request-meta", text: `${h.dateKey}${h.dateKey === today ? " • TODAY" : ""} • Weekly Off: ${COMPANY_CONSTANTS.weeklyOffLabel}` })
        ),
        statusChip(holidayTypeLabel(h.type).toUpperCase(), holidayTypeTone(h.type))
      ),
      h.description ? el("div", { text: h.description }) : null,
      el(
        "div",
        { class: "td-actions" },
        el("button", { class: "btn btn-outline btn-sm", text: "Edit", onClick: () => openHolidayModal(h) }),
        el("button", { class: "btn btn-danger btn-sm", text: "Delete", onClick: () => deleteHolidayItem(h) })
      )
    );

  return [
    el(
      "div",
      { class: "card", style: "display:flex;align-items:center;justify-content:space-between;gap:12px;flex-wrap:wrap" },
      el(
        "div",
        {},
        el("h3", { style: "margin:0 0 4px;font-size:16px;color:#14213d", text: "Festival & Company Holidays" }),
        el("span", { class: "card-subtitle", text: `${upcoming.length} upcoming holiday${upcoming.length === 1 ? "" : "s"} • Changes sync live to all employees' Android apps` })
      ),
      el("button", { class: "btn btn-bronze", text: "+ Add Holiday", onClick: () => openHolidayModal(null) })
    ),
    state.holidays.length === 0
      ? el(
          "div",
          { class: "card empty-state" },
          el("h4", { text: "No holidays added yet" }),
          el("p", { text: "Click \"+ Add Holiday\" to publish festival dates like Diwali, Gudi Padwa, or Holi." })
        )
      : el(
          "div",
          { class: "request-list" },
          ...(upcoming.length ? [el("h4", { style: "margin:8px 0 4px;color:#14213d", text: `Upcoming (${upcoming.length})` }), ...upcoming.map((h) => buildRow(h, false))] : []),
          ...(past.length ? [el("h4", { style: "margin:14px 0 4px;color:#64748b", text: `Past (${past.length})` }), ...past.map((h) => buildRow(h, true))] : [])
        ),
  ];
}

function renderPolicies() {
  const policyCard = (title, badge, tone, bullets) =>
    el(
      "div",
      { class: "card" },
      el(
        "div",
        { class: "request-head", style: "margin-bottom:10px" },
        el("h3", { style: "margin:0;font-size:16px;color:#14213d", text: title }),
        statusChip(badge, tone)
      ),
      el(
        "ul",
        { style: "margin:0;padding-left:18px;display:flex;flex-direction:column;gap:6px;color:#334155;font-size:14px" },
        ...bullets.map((b) => el("li", { text: b }))
      )
    );

  return [
    policyCard(
      "Late Coming Policy",
      `MAX ${COMPANY_CONSTANTS.maxLateDaysPerMonth} / MONTH`,
      "amber",
      [
        `Official reporting time is 10:00 AM sharp (${COMPANY_CONSTANTS.shiftHoursLabel}).`,
        "Any clock-in after 10:00 AM is recorded as a Late Arrival.",
        `Employees are allowed no more than ${COMPANY_CONSTANTS.maxLateDaysPerMonth} late arrivals per calendar month.`,
        `Exceeding ${COMPANY_CONSTANTS.maxLateDaysPerMonth} late comings in a month may result in a half-day or leave deduction as per HR policy.`,
      ]
    ),
    policyCard(
      "Daily Break Policy",
      "60 MINS TOTAL",
      "emerald",
      [
        `1st Tea Break: ${COMPANY_CONSTANTS.teaBreakDurationMin} minutes at ${COMPANY_CONSTANTS.teaBreak1Time}.`,
        `Lunch Break: ${COMPANY_CONSTANTS.lunchBreakDurationMin} minutes at ${COMPANY_CONSTANTS.lunchBreakTime}.`,
        `2nd Tea Break: ${COMPANY_CONSTANTS.teaBreakDurationMin} minutes at ${COMPANY_CONSTANTS.teaBreak2Time}.`,
      ]
    ),
    policyCard(
      "Attendance Regularisation Deadline",
      "BEFORE 1:00 PM",
      "navy",
      [
        `Attendance regularisation requests must be submitted ${COMPANY_CONSTANTS.regularisationCutoffLabel.toLowerCase()}.`,
        "Requests are approved by the assigned Reporting Manager or HR Admin.",
        "Late submissions after 1:00 PM on the last working day may be excluded from the current payroll cycle.",
      ]
    ),
    policyCard(
      "Resignation & Notice Period Policy",
      `${COMPANY_CONSTANTS.noticePeriodMonths} MONTH MANDATORY`,
      "crimson",
      [
        `A mandatory ${COMPANY_CONSTANTS.noticePeriodMonths} calendar month notice period applies to all resignations.`,
        "Employees cannot select a last working day earlier than 1 month from submission (enforced in app & database rules).",
        "Employees remain active during their notice period to mark attendance and complete handover.",
      ]
    ),
    policyCard(
      "Office Hours & Weekly Off",
      "9 HRS SHIFT",
      "slate",
      [
        `Working hours: ${COMPANY_CONSTANTS.shiftHoursLabel}.`,
        `Weekly off: ${COMPANY_CONSTANTS.weeklyOffLabel}.`,
        `Geofence circle: ${COMPANY_CONSTANTS.defaultRadiusMeters} m at ${COMPANY_CONSTANTS.defaultOfficeAddress}.`,
      ]
    ),
  ];
}

// --- Master Render ---
function render() {
  const prevActive = document.activeElement;
  const focusId = prevActive && prevActive.id ? prevActive.id : null;
  const selStart = prevActive && typeof prevActive.selectionStart === "number" ? prevActive.selectionStart : null;
  const selEnd = prevActive && typeof prevActive.selectionEnd === "number" ? prevActive.selectionEnd : null;

  const root = document.getElementById("app");
  clearNode(root);

  if (!state.fbConfig) {
    root.appendChild(renderSetupScreen());
    return;
  }
  if (!state.user) {
    root.appendChild(renderSignInScreen());
    return;
  }
  if (state.authChecking) {
    root.appendChild(el("div", { class: "auth-shell" }, el("div", { class: "auth-card", style: "text-align:center" }, el("h2", { text: "Syncing Shubhyog Admin…" }))));
    return;
  }
  if (!state.isAdmin) {
    root.appendChild(renderAccessDenied());
    return;
  }

  const pendingApprovals =
    state.leaves.filter((l) => l.status === "PENDING").length +
    state.regularisations.filter((r) => r.status === "PENDING").length +
    state.resignations.filter((r) => r.status === "PENDING").length;

  const navItems = [
    { id: "analytics", label: "Analytics" },
    { id: "approvals", label: "Approvals", badge: pendingApprovals },
    { id: "attendance", label: "Attendance Logs" },
    { id: "team", label: "Team Directory" },
    { id: "payroll", label: "Payroll & Slips" },
    { id: "documents", label: "Documents", badge: 0 },
    { id: "holidays", label: "Holidays" },
    { id: "policies", label: "HR Policies" },
    { id: "geofence", label: "Office 200 m Circle" },
  ];

  const sectionMeta = {
    analytics: ["HR Analytics", `Live overview • Shift ${COMPANY_CONSTANTS.shiftHoursLabel} • Off: ${COMPANY_CONSTANTS.weeklyOffLabel}`],
    approvals: ["Approvals Queue", "Approve or decline leave, regularisation, and resignation requests (1-month notice rule)"],
    attendance: ["Attendance Logs", "Complete company check-in history with GPS distance verification"],
    team: ["Team Directory", "Add employees, edit salaries, assign reporting managers, or link signed-in accounts"],
    payroll: ["Payroll & Payslips", "Publish monthly salary slips and print official PDFs"],
    documents: ["Employee Documents", "Upload salary slips, offer letters, appointment letters & policies for staff download"],
    holidays: ["Festival & Holidays", "Add, edit, or remove festival and company holidays anytime — syncs live to staff apps"],
    policies: ["Official HR Policies", "1-month notice • Max 4 late/month • Tea & lunch breaks • Regularisation deadline"],
    geofence: ["Office Geofence", "Configure the exact pin and 200 m attendance circle"],
  };

  let bodyNodes = [];
  if (state.activeSection === "analytics") bodyNodes = renderAnalytics();
  else if (state.activeSection === "approvals") bodyNodes = renderApprovals();
  else if (state.activeSection === "attendance") bodyNodes = renderAttendance();
  else if (state.activeSection === "team") bodyNodes = renderTeam();
  else if (state.activeSection === "payroll") bodyNodes = renderPayroll();
  else if (state.activeSection === "documents") bodyNodes = renderDocuments();
  else if (state.activeSection === "holidays") bodyNodes = renderHolidays();
  else if (state.activeSection === "policies") bodyNodes = renderPolicies();
  else if (state.activeSection === "geofence") bodyNodes = renderGeofence();

  root.appendChild(
    el(
      "div",
      { class: "workspace" },
      el(
        "aside",
        { class: "sidebar no-print" },
        el(
          "div",
          { class: "sidebar-brand" },
          el("img", { src: "./shubhyog_logo.jpg", alt: "Shubhyog Associates" }),
          el("div", {}, el("div", { class: "sidebar-brand-title", text: "Shubhyog HR" }), el("div", { class: "sidebar-brand-sub", text: "Web Admin Portal" }))
        ),
        el(
          "nav",
          { class: "nav-list" },
          ...navItems.map((item) =>
            el(
              "button",
              {
                class: `nav-item ${state.activeSection === item.id ? "active" : ""}`,
                onClick: () => { state.activeSection = item.id; render(); },
              },
              el("span", { text: item.label }),
              item.badge > 0 ? el("span", { class: "nav-badge", text: item.badge }) : null
            )
          )
        ),
        el(
          "div",
          { class: "sidebar-footer" },
          el(
            "div",
            { class: "sidebar-user" },
            el("div", { class: "sidebar-user-name", text: state.profile?.fullName || "HR Admin" }),
            el("div", { class: "sidebar-user-email", text: state.user.email || "" })
          ),
          el("button", { class: "btn btn-ghost-light btn-sm", text: "Sign Out", onClick: () => signOut(state.auth) })
        )
      ),
      el(
        "div",
        { class: "main-area" },
        el(
          "header",
          { class: "topbar no-print" },
          el(
            "div",
            { class: "topbar-title" },
            el("h2", { text: sectionMeta[state.activeSection][0] }),
            el("span", { text: sectionMeta[state.activeSection][1] })
          ),
          el(
            "div",
            { class: "topbar-actions" },
            el("span", { class: "sync-pill" }, el("span", { class: "sync-dot" }), "Live Sync"),
            el("button", { class: "btn btn-outline btn-sm", text: "Export CSV", onClick: exportHrCsv }),
            el("button", { class: "btn btn-bronze btn-sm", text: "+ Add Employee", onClick: () => openEmployeeModal(null) })
          )
        ),
        el("main", { class: "content" }, ...bodyNodes)
      )
    )
  );

  if (focusId) {
    const nextEl = document.getElementById(focusId);
    if (nextEl) {
      nextEl.focus();
      if (selStart !== null && selEnd !== null && typeof nextEl.setSelectionRange === "function") {
        try { nextEl.setSelectionRange(selStart, selEnd); } catch { /* ignore */ }
      }
    }
  }
}

// --- Boot ---
if (state.fbConfig) {
  initFirebase(state.fbConfig);
} else {
  render();
}
