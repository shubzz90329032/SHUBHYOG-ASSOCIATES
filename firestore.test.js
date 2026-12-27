const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_001";
const ADMIN_EMAIL = "admin.shubhyogassociates@gmail.com";
const ALICE_UID = "emp_alice";
const BOB_UID = "emp_bob";
const MGR_UID = "emp_manager";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validUserPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    employeeCode: "SA-1001",
    fullName: "Alice Sharma",
    email: "alice@shubhyog.com",
    role: "EMPLOYEE",
    department: "Architecture",
    designation: "Site Engineer",
    phone: "+91 9876543210",
    address: "Pune, Maharashtra",
    emergencyContact: "Ravi Sharma - 9876543211",
    joinDate: "2026-01-15",
    monthlySalary: 65000,
    annualLeaveBalance: 18,
    sickLeaveBalance: 12,
    activeStatus: "ACTIVE",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validLeavePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    employeeName: "Alice Sharma",
    department: "Architecture",
    leaveType: "ANNUAL",
    startDate: "2026-12-28",
    endDate: "2026-12-30",
    daysCount: 3,
    reason: "Family vacation",
    status: "PENDING",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validPayslipPayload(userId, adminUid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    employeeName: "Alice Sharma",
    employeeCode: "SA-1001",
    department: "Architecture",
    designation: "Site Engineer",
    periodMonth: "December 2026",
    periodKey: "2026-12",
    basicPay: 39000,
    hra: 15600,
    allowances: 10400,
    deductions: 4500,
    netPay: 60500,
    daysPresent: 22,
    daysAbsent: 0,
    paymentStatus: "PAID",
    issuedBy: adminUid,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any HR collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").get());
  await assertFails(unauth.collection("attendance").get());
  await assertFails(unauth.collection("regularisation_requests").get());
  await assertFails(unauth.collection("leave_requests").get());
  await assertFails(unauth.collection("payslips").get());
  await assertFails(unauth.collection("notifications").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));
});

test("Employee cannot self-assign ADMIN role or spoof unverified admin email", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@shubhyog.com", email_verified: true }).firestore();
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID, { role: "ADMIN" })));

  const spoofDb = testEnv.authenticatedContext("spoof_1", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  await assertFails(spoofDb.collection("users").doc("spoof_1").set(validUserPayload("spoof_1", { role: "ADMIN", email: ADMIN_EMAIL })));
});

test("Employee registration, profile contact edit, and PII isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).update({
    phone: "+91 9000011111",
    updatedAt: new Date(Date.now() - 1000),
  }));

  // Employee cannot modify role, salary, or leave balances
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({
    role: "ADMIN",
    updatedAt: new Date(Date.now() - 1000),
  }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({
    monthlySalary: 999999,
    updatedAt: new Date(Date.now() - 1000),
  }));

  // Shadow field injection rejected
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({
    isVerified: true,
    updatedAt: new Date(Date.now() - 1000),
  }));

  // Cross-user PII read and list denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
});

test("Attendance clock-in, clock-out, query alignment, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const recId = `${ALICE_UID}_20261224`;

  await assertSucceeds(aliceDb.collection("attendance").doc(recId).set({
    userId: ALICE_UID,
    employeeName: "Alice Sharma",
    department: "Architecture",
    dateKey: "2026-12-24",
    status: "PRESENT",
    workLocation: "HEAD_OFFICE",
    clockInTime: now,
    clockInDisplay: "09:10 AM",
    hoursWorked: 0,
    createdAt: now,
    updatedAt: now,
  }));

  await assertSucceeds(aliceDb.collection("attendance").doc(recId).update({
    clockOutTime: new Date(Date.now() - 1000),
    clockOutDisplay: "06:15 PM",
    hoursWorked: 9.08,
    updatedAt: new Date(Date.now() - 1000),
  }));

  await assertSucceeds(aliceDb.collection("attendance").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("attendance").get());
  await assertFails(bobDb.collection("attendance").doc(recId).get());
});

test("Leave request workflow enforces employee PENDING->CANCELLED and admin APPROVED", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  await assertFails(aliceDb.collection("leave_requests").doc("lr_bad").set(validLeavePayload(ALICE_UID, { status: "APPROVED" })));
  await assertSucceeds(aliceDb.collection("leave_requests").doc("lr_1").set(validLeavePayload(ALICE_UID)));

  // Employee cannot approve their own leave
  await assertFails(aliceDb.collection("leave_requests").doc("lr_1").update({
    status: "APPROVED",
    updatedAt: new Date(Date.now() - 1000),
  }));

  // Admin can approve with comment
  await assertSucceeds(adminDb.collection("leave_requests").doc("lr_1").update({
    status: "APPROVED",
    managerComment: "Enjoy your break!",
    reviewedBy: ADMIN_UID,
    reviewedByName: "Shubhyog Admin",
    reviewedAt: new Date(Date.now() - 1000),
    updatedAt: new Date(Date.now() - 1000),
  }));

  // Employee cannot cancel an already APPROVED request (terminal state lock)
  await assertFails(aliceDb.collection("leave_requests").doc("lr_1").update({
    status: "CANCELLED",
    updatedAt: new Date(Date.now() - 500),
  }));
});

test("Payslips are strictly Admin-write and Employee read-only own", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  await assertFails(aliceDb.collection("payslips").doc("ps_1").set(validPayslipPayload(ALICE_UID, ALICE_UID)));
  await assertSucceeds(adminDb.collection("payslips").doc("ps_1").set(validPayslipPayload(ALICE_UID, ADMIN_UID)));

  await assertSucceeds(aliceDb.collection("payslips").doc("ps_1").get());
  await assertSucceeds(aliceDb.collection("payslips").where("userId", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("payslips").doc("ps_1").get());
  await assertFails(aliceDb.collection("payslips").doc("ps_1").update({ netPay: 999999, updatedAt: new Date(Date.now() - 1000) }));
});

test("Notifications allow scoped reads and readState-only updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(aliceDb.collection("notifications").doc("n_1").set({
    recipientUid: "ADMIN_GROUP",
    targetRole: "ADMIN",
    senderName: "Alice Sharma",
    title: "New Leave Request",
    message: "Alice requested 3 days annual leave.",
    category: "LEAVE",
    readState: "UNREAD",
    createdAt: now,
    updatedAt: now,
  }));

  await assertSucceeds(adminDb.collection("notifications").where("targetRole", "==", "ADMIN").get());
  await assertSucceeds(adminDb.collection("notifications").doc("n_1").update({
    readState: "READ",
    updatedAt: new Date(Date.now() - 1000),
  }));
  await assertFails(adminDb.collection("notifications").doc("n_1").update({
    message: "Tampered",
    updatedAt: new Date(Date.now() - 1000),
  }));
});

test("Reporting manager assignment, regularisation workflow, and manager attendance/notification rules", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const mgrDb = testEnv.authenticatedContext(MGR_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const later = new Date(Date.now() - 1000);

  // Create Alice & Manager profiles
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));
  await assertSucceeds(mgrDb.collection("users").doc(MGR_UID).set(validUserPayload(MGR_UID, {
    fullName: "Priya Deshmukh",
    email: "priya@shubhyog.com",
    employeeCode: "SA-1002",
  })));

  // Employee cannot assign their own reporting manager
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({
    reportingManagerId: MGR_UID,
    reportingManagerName: "Priya Deshmukh",
    updatedAt: later,
  }));

  // HR Admin can assign reporting manager
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).update({
    reportingManagerId: MGR_UID,
    reportingManagerName: "Priya Deshmukh",
    updatedAt: later,
  }));

  // Alice submits regularisation request & notifies her reporting manager
  const regPayload = {
    userId: ALICE_UID,
    employeeName: "Alice Sharma",
    department: "Architecture",
    dateKey: "2026-12-24",
    requestedClockIn: "09:30 AM",
    requestedClockOut: "07:00 PM",
    workLocation: "HEAD_OFFICE",
    reason: "Missed login during morning site briefing",
    reportingManagerId: MGR_UID,
    reportingManagerName: "Priya Deshmukh",
    status: "PENDING",
    createdAt: now,
    updatedAt: now,
  };
  await assertSucceeds(aliceDb.collection("regularisation_requests").doc("reg_1").set(regPayload));
  await assertSucceeds(aliceDb.collection("notifications").doc("n_mgr").set({
    recipientUid: MGR_UID,
    targetRole: "USER",
    senderName: "Alice Sharma",
    title: "Regularisation Request",
    message: "Alice requested regularisation for 2026-12-24.",
    category: "ATTENDANCE",
    readState: "UNREAD",
    createdAt: now,
    updatedAt: now,
  }));

  // Bob (unrelated user) cannot read or approve Alice's regularisation request or notify Alice
  await assertFails(bobDb.collection("regularisation_requests").doc("reg_1").get());
  await assertFails(bobDb.collection("regularisation_requests").doc("reg_1").update({
    status: "APPROVED",
    updatedAt: later,
  }));
  await assertFails(bobDb.collection("notifications").doc("n_spam").set({
    recipientUid: ALICE_UID,
    targetRole: "USER",
    senderName: "Bob",
    title: "Spam",
    message: "Should fail",
    category: "ATTENDANCE",
    readState: "UNREAD",
    createdAt: now,
    updatedAt: now,
  }));

  // Reporting manager queries assigned requests, approves reg_1, creates attendance, and notifies Alice
  await assertSucceeds(mgrDb.collection("regularisation_requests").where("reportingManagerId", "==", MGR_UID).get());
  await assertSucceeds(mgrDb.collection("regularisation_requests").doc("reg_1").update({
    status: "APPROVED",
    managerComment: "Confirmed at site briefing",
    reviewedBy: MGR_UID,
    reviewedByName: "Priya Deshmukh",
    reviewedAt: later,
    updatedAt: later,
  }));
  await assertSucceeds(mgrDb.collection("attendance").doc(`${ALICE_UID}_20261224`).set({
    userId: ALICE_UID,
    employeeName: "Alice Sharma",
    department: "Architecture",
    dateKey: "2026-12-24",
    status: "PRESENT",
    workLocation: "HEAD_OFFICE",
    clockInTime: now,
    clockInDisplay: "09:30 AM",
    clockOutTime: later,
    clockOutDisplay: "07:00 PM",
    hoursWorked: 9.5,
    note: "Regularised by Priya Deshmukh",
    createdAt: now,
    updatedAt: later,
  }));
  await assertSucceeds(mgrDb.collection("notifications").doc("n_alice_ok").set({
    recipientUid: ALICE_UID,
    targetRole: "USER",
    senderName: "Priya Deshmukh",
    title: "Regularisation Approved",
    message: "Your attendance for 2026-12-24 was approved.",
    category: "ATTENDANCE",
    readState: "UNREAD",
    createdAt: later,
    updatedAt: later,
  }));

  // Alice cannot cancel after approval
  await assertFails(aliceDb.collection("regularisation_requests").doc("reg_1").update({
    status: "CANCELLED",
    updatedAt: new Date(Date.now() - 500),
  }));

  // Alice can cancel her own PENDING request
  await assertSucceeds(aliceDb.collection("regularisation_requests").doc("reg_2").set({
    ...regPayload,
    dateKey: "2026-12-23",
  }));
  await assertSucceeds(aliceDb.collection("regularisation_requests").doc("reg_2").update({
    status: "CANCELLED",
    updatedAt: later,
  }));
});

test("Office geofence settings RBAC and optional attendance GPS coordinates", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@shubhyog.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 2000);

  const validOffice = {
    officeName: "Shubhyog Associates Head Office",
    officeAddress: "Example Road, Pune",
    latitude: 18.52043,
    longitude: 73.85674,
    radiusMeters: 200,
    enforceGeofence: true,
    updatedBy: ADMIN_UID,
    updatedAt: now,
  };

  // Unauthenticated cannot read or write office location
  await assertFails(unauthDb.collection("company_settings").doc("office_location").get());
  await assertFails(unauthDb.collection("company_settings").doc("office_location").set(validOffice));

  // Employee cannot configure or modify office geofence
  await assertFails(aliceDb.collection("company_settings").doc("office_location").set({
    ...validOffice,
    updatedBy: ALICE_UID,
  }));

  // Admin rejects invalid radius (< 25m or > 5000m) and invalid coordinates
  await assertFails(adminDb.collection("company_settings").doc("office_location").set({
    ...validOffice,
    radiusMeters: 10,
  }));
  await assertFails(adminDb.collection("company_settings").doc("office_location").set({
    ...validOffice,
    latitude: 120,
  }));

  // Admin can save valid 200m office geofence; signed-in employee can read it
  await assertSucceeds(adminDb.collection("company_settings").doc("office_location").set(validOffice));
  await assertSucceeds(aliceDb.collection("company_settings").doc("office_location").get());
  await assertFails(aliceDb.collection("company_settings").doc("office_location").update({
    enforceGeofence: false,
    updatedAt: now,
  }));

  // Employee attendance with verified GPS fields succeeds; out-of-range coordinates fail
  await assertSucceeds(aliceDb.collection("attendance").doc(`${ALICE_UID}_20261226`).set({
    userId: ALICE_UID,
    employeeName: "Alice Sharma",
    department: "Architecture",
    dateKey: "2026-12-26",
    status: "PRESENT",
    workLocation: "HEAD_OFFICE",
    clockInTime: now,
    clockInDisplay: "10:00 AM",
    hoursWorked: 0,
    checkInLatitude: 18.5209,
    checkInLongitude: 73.8569,
    distanceFromOfficeMeters: 54.8,
    createdAt: now,
    updatedAt: now,
  }));
  await assertFails(aliceDb.collection("attendance").doc(`${ALICE_UID}_20261227`).set({
    userId: ALICE_UID,
    employeeName: "Alice Sharma",
    department: "Architecture",
    dateKey: "2026-12-27",
    status: "PRESENT",
    workLocation: "HEAD_OFFICE",
    clockInTime: now,
    clockInDisplay: "10:00 AM",
    hoursWorked: 0,
    checkInLatitude: 95.0,
    checkInLongitude: 73.8569,
    distanceFromOfficeMeters: 54.8,
    createdAt: now,
    updatedAt: now,
  }));
});

test("Employee documents RBAC, company-wide sharing, chunks, and MIME/size validation", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@shubhyog.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@shubhyog.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 2000);

  const validDoc = (overrides = {}) => ({
    userId: ALICE_UID,
    employeeName: "Alice Sharma",
    category: "OFFER_LETTER",
    title: "Offer Letter 2026",
    fileName: "offer_letter.pdf",
    mimeType: "application/pdf",
    sizeBytes: 12000,
    chunkCount: 1,
    uploadedBy: ADMIN_UID,
    uploadedByName: "Shubhyog Admin",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  });

  // Unauthenticated denied
  await assertFails(unauthDb.collection("employee_documents").get());

  // Employee cannot upload documents
  await assertFails(aliceDb.collection("employee_documents").doc("doc_emp").set(validDoc({ uploadedBy: ALICE_UID })));

  // Reject disallowed MIME type and oversized file
  await assertFails(adminDb.collection("employee_documents").doc("doc_exe").set(validDoc({ mimeType: "application/x-msdownload", fileName: "bad.exe" })));
  await assertFails(adminDb.collection("employee_documents").doc("doc_big").set(validDoc({ sizeBytes: 5 * 1024 * 1024 })));

  // Admin uploads personal document for Alice + chunk_0
  await assertSucceeds(adminDb.collection("employee_documents").doc("doc_alice").set(validDoc()));
  await assertSucceeds(adminDb.collection("employee_documents").doc("doc_alice").collection("chunks").doc("chunk_0").set({
    index: 0,
    data: "JVBERi0xLjQK",
  }));

  // Admin uploads company-wide policy + chunk_0
  await assertSucceeds(adminDb.collection("employee_documents").doc("doc_all").set(validDoc({
    userId: "ALL_EMPLOYEES",
    employeeName: "All Employees",
    category: "POLICY",
    title: "HR Handbook 2026",
  })));
  await assertSucceeds(adminDb.collection("employee_documents").doc("doc_all").collection("chunks").doc("chunk_0").set({
    index: 0,
    data: "JVBERi0xLjQK",
  }));

  // Alice can read & list own + ALL_EMPLOYEES docs and chunks
  await assertSucceeds(aliceDb.collection("employee_documents").doc("doc_alice").get());
  await assertSucceeds(aliceDb.collection("employee_documents").doc("doc_alice").collection("chunks").get());
  await assertSucceeds(aliceDb.collection("employee_documents").where("userId", "in", [ALICE_UID, "ALL_EMPLOYEES"]).get());

  // Bob cannot read Alice's personal doc or its chunks, but CAN read ALL_EMPLOYEES doc
  await assertFails(bobDb.collection("employee_documents").doc("doc_alice").get());
  await assertFails(bobDb.collection("employee_documents").doc("doc_alice").collection("chunks").get());
  await assertSucceeds(bobDb.collection("employee_documents").doc("doc_all").get());
  await assertSucceeds(bobDb.collection("employee_documents").doc("doc_all").collection("chunks").get());

  // Immutable update denied, employee delete denied, admin delete succeeds
  await assertFails(adminDb.collection("employee_documents").doc("doc_alice").update({ title: "Tampered", updatedAt: now }));
  await assertFails(aliceDb.collection("employee_documents").doc("doc_alice").delete());
  await assertSucceeds(adminDb.collection("employee_documents").doc("doc_alice").collection("chunks").doc("chunk_0").delete());
  await assertSucceeds(adminDb.collection("employee_documents").doc("doc_alice").delete());
});

test("Resignation requests enforce 1-month notice period rule, privacy, withdraw, and HR review", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@shubhyog.com", email_verified: true }).firestore();
  const mgrDb = testEnv.authenticatedContext(MGR_UID, { email: "priya@shubhyog.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@shubhyog.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 3000);
  const later = new Date(Date.now() - 1000);

  const validResignation = (overrides = {}) => ({
    userId: ALICE_UID,
    employeeName: "Alice Sharma",
    employeeCode: "SA-1001",
    department: "Architecture",
    designation: "Site Engineer",
    resignationDate: "2026-12-27",
    minLastWorkingDay: "2027-01-27",
    proposedLastWorkingDay: "2027-01-31",
    reason: "Moving to another city for family reasons",
    handoverNotes: "Complete site blueprints handover",
    reportingManagerId: MGR_UID,
    reportingManagerName: "Priya Deshmukh",
    status: "PENDING",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  });

  // Unauthenticated denied
  await assertFails(unauthDb.collection("resignation_requests").get());

  // 1-month notice period violations rejected
  await assertFails(aliceDb.collection("resignation_requests").doc("res_short").set(
    validResignation({ proposedLastWorkingDay: "2027-01-15" })
  ));
  await assertFails(aliceDb.collection("resignation_requests").doc("res_same_day").set(
    validResignation({ minLastWorkingDay: "2026-12-27", proposedLastWorkingDay: "2026-12-27" })
  ));

  // Self-approval on create rejected
  await assertFails(aliceDb.collection("resignation_requests").doc("res_auto").set(
    validResignation({ status: "APPROVED" })
  ));

  // Valid resignation submission succeeds
  await assertSucceeds(aliceDb.collection("resignation_requests").doc("res_1").set(validResignation()));

  // Bob (unrelated employee) cannot read or modify Alice's resignation
  await assertFails(bobDb.collection("resignation_requests").doc("res_1").get());
  await assertFails(bobDb.collection("resignation_requests").doc("res_1").update({
    status: "WITHDRAWN",
    updatedAt: later,
  }));

  // Reporting manager can read Alice's resignation
  await assertSucceeds(mgrDb.collection("resignation_requests").doc("res_1").get());
  await assertSucceeds(mgrDb.collection("resignation_requests").where("reportingManagerId", "==", MGR_UID).get());

  // Employee cannot approve their own resignation
  await assertFails(aliceDb.collection("resignation_requests").doc("res_1").update({
    status: "APPROVED",
    updatedAt: later,
  }));

  // Admin cannot set confirmed LWD earlier than min 1-month notice date
  await assertFails(adminDb.collection("resignation_requests").doc("res_1").update({
    status: "APPROVED",
    approvedLastWorkingDay: "2027-01-10",
    reviewedBy: ADMIN_UID,
    reviewedByName: "Shubhyog Admin",
    reviewedAt: later,
    updatedAt: later,
  }));

  // Admin accepts with valid confirmed LWD >= minLastWorkingDay
  await assertSucceeds(adminDb.collection("resignation_requests").doc("res_1").update({
    status: "APPROVED",
    approvedLastWorkingDay: "2027-01-27",
    managerComment: "Accepted with 1-month mandatory notice period.",
    reviewedBy: ADMIN_UID,
    reviewedByName: "Shubhyog Admin",
    reviewedAt: later,
    updatedAt: later,
  }));

  // Employee cannot withdraw an already accepted resignation
  await assertFails(aliceDb.collection("resignation_requests").doc("res_1").update({
    status: "WITHDRAWN",
    updatedAt: new Date(Date.now() - 500),
  }));

  // Employee CAN withdraw a PENDING resignation
  await assertSucceeds(aliceDb.collection("resignation_requests").doc("res_2").set(validResignation()));
  await assertSucceeds(aliceDb.collection("resignation_requests").doc("res_2").update({
    status: "WITHDRAWN",
    updatedAt: later,
  }));
});

test("Company and festival holidays are signed-in read-only and strictly Admin write", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@shubhyog.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 2000);
  const later = new Date(Date.now() - 1000);

  const diwali = {
    name: "Diwali",
    dateKey: "2027-10-29",
    type: "FESTIVAL",
    description: "Office closed for Diwali celebrations",
    createdBy: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
  };

  // Unauthenticated denied
  await assertFails(unauthDb.collection("holidays").get());
  await assertFails(unauthDb.collection("holidays").doc("hol_1").set(diwali));

  // Employee cannot add holidays
  await assertFails(aliceDb.collection("holidays").doc("hol_emp").set({ ...diwali, createdBy: ALICE_UID }));

  // Invalid date format & invalid type rejected
  await assertFails(adminDb.collection("holidays").doc("hol_bad_date").set({ ...diwali, dateKey: "29-10-2027" }));
  await assertFails(adminDb.collection("holidays").doc("hol_bad_type").set({ ...diwali, type: "UNKNOWN" }));

  // Admin creates holiday; signed-in employees can read and list
  await assertSucceeds(adminDb.collection("holidays").doc("hol_1").set(diwali));
  await assertSucceeds(aliceDb.collection("holidays").doc("hol_1").get());
  await assertSucceeds(aliceDb.collection("holidays").get());

  // Employee cannot edit or delete holidays
  await assertFails(aliceDb.collection("holidays").doc("hol_1").update({ name: "Fake", updatedAt: later }));
  await assertFails(aliceDb.collection("holidays").doc("hol_1").delete());

  // Admin can update and delete holiday
  await assertSucceeds(adminDb.collection("holidays").doc("hol_1").update({
    name: "Diwali (Laxmi Pujan)",
    dateKey: "2027-10-30",
    updatedAt: later,
  }));
  await assertSucceeds(adminDb.collection("holidays").doc("hol_1").delete());
});




