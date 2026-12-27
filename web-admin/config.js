export const DEFAULT_FIREBASE_META = {
  projectId: "gen-lang-client-0866792612",
  authDomain: "gen-lang-client-0866792612.firebaseapp.com",
  databaseId: "ai-studio-android-shubhyog-df66736d-eda7-4804-a45c-83c7a30efde1",
  storageBucket: "gen-lang-client-0866792612.firebasestorage.app",
  messagingSenderId: "243126980295",
};

export const COMPANY_CONSTANTS = {
  adminEmail: "admin.shubhyogassociates@gmail.com",
  adminGroupRecipient: "ADMIN_GROUP",
  officeDocId: "office_location",
  defaultOfficeName: "Shubhyog Associates Head Office",
  defaultOfficeAddress: "JQ52+GQ Pimpri-Chinchwad, Maharashtra",
  defaultOfficeLatitude: 18.608812,
  defaultOfficeLongitude: 73.751938,
  defaultRadiusMeters: 200,
  shiftStartHour: 10,
  shiftStartMinute: 0,
  shiftEndHour: 19,
  shiftEndMinute: 0,
  shiftDurationHours: 9.0,
  shiftHoursLabel: "10:00 AM – 7:00 PM",
  weeklyOffLabel: "Every Monday",
  noticePeriodMonths: 1,
  maxLateDaysPerMonth: 4,
  teaBreak1Time: "11:00 AM",
  teaBreak2Time: "4:00 PM",
  teaBreakDurationMin: 15,
  lunchBreakTime: "1:30 PM",
  lunchBreakDurationMin: 30,
  regularisationCutoffLabel: "Before 1:00 PM on the last working day of every month",
  departments: [
    "Management",
    "Architecture",
    "Site Engineering",
    "Sales & Advisory",
    "Legal & Compliance",
    "Finance & Payroll",
    "Operations",
  ],
};

const STORAGE_KEY = "shubhyog_hr_web_firebase_config_v1";

export function loadStoredFirebaseConfig() {
  if (
    window.SHUBHYOG_FIREBASE_WEB_CONFIG &&
    window.SHUBHYOG_FIREBASE_WEB_CONFIG.apiKey &&
    window.SHUBHYOG_FIREBASE_WEB_CONFIG.projectId
  ) {
    return {
      ...DEFAULT_FIREBASE_META,
      ...window.SHUBHYOG_FIREBASE_WEB_CONFIG,
    };
  }
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    if (parsed && parsed.apiKey && parsed.projectId) {
      return { ...DEFAULT_FIREBASE_META, ...parsed };
    }
  } catch {
    return null;
  }
  return null;
}

export function saveStoredFirebaseConfig(cfg) {
  const merged = {
    ...DEFAULT_FIREBASE_META,
    apiKey: String(cfg.apiKey || "").trim(),
    authDomain: String(cfg.authDomain || DEFAULT_FIREBASE_META.authDomain).trim(),
    projectId: String(cfg.projectId || DEFAULT_FIREBASE_META.projectId).trim(),
    storageBucket: String(cfg.storageBucket || DEFAULT_FIREBASE_META.storageBucket).trim(),
    messagingSenderId: String(cfg.messagingSenderId || DEFAULT_FIREBASE_META.messagingSenderId).trim(),
    appId: String(cfg.appId || "").trim(),
    databaseId: String(cfg.databaseId || DEFAULT_FIREBASE_META.databaseId).trim(),
  };
  localStorage.setItem(STORAGE_KEY, JSON.stringify(merged));
  return merged;
}

export function clearStoredFirebaseConfig() {
  localStorage.removeItem(STORAGE_KEY);
}

/**
 * Accepts either valid JSON or the JavaScript snippet copied from Firebase Console.
 */
export function parseFirebaseSnippet(rawText) {
  const text = String(rawText || "").trim();
  if (!text) return null;

  try {
    const direct = JSON.parse(text);
    if (direct && direct.apiKey) return direct;
  } catch {
    // Fall through to regex extraction for JS object snippet
  }

  const pick = (key) => {
    const re = new RegExp(`["']?${key}["']?\\s*:\\s*["']([^"']+)["']`);
    const m = text.match(re);
    return m ? m[1].trim() : "";
  };

  const apiKey = pick("apiKey");
  if (!apiKey) return null;
  return {
    apiKey,
    authDomain: pick("authDomain") || DEFAULT_FIREBASE_META.authDomain,
    projectId: pick("projectId") || DEFAULT_FIREBASE_META.projectId,
    storageBucket: pick("storageBucket") || DEFAULT_FIREBASE_META.storageBucket,
    messagingSenderId: pick("messagingSenderId") || DEFAULT_FIREBASE_META.messagingSenderId,
    appId: pick("appId"),
    databaseId: pick("databaseId") || DEFAULT_FIREBASE_META.databaseId,
  };
}

export function parseCoordinatesInput(raw) {
  const trimmed = String(raw || "").trim();
  if (!trimmed) return null;
  const patterns = [
    /@(-?\d{1,3}\.\d+),\s*(-?\d{1,3}\.\d+)/,
    /[?&](?:q|ll|center)=(-?\d{1,3}\.\d+),\s*(-?\d{1,3}\.\d+)/,
    /(-?\d{1,3}(?:\.\d+)?)\s*,\s*(-?\d{1,3}(?:\.\d+)?)/,
  ];
  for (const re of patterns) {
    const m = trimmed.match(re);
    if (!m) continue;
    const lat = Number(m[1]);
    const lng = Number(m[2]);
    if (
      Number.isFinite(lat) &&
      Number.isFinite(lng) &&
      lat >= -90 &&
      lat <= 90 &&
      lng >= -180 &&
      lng <= 180 &&
      !(lat === 0 && lng === 0)
    ) {
      return { lat, lng };
    }
  }
  return null;
}

export function formatCurrency(amount) {
  const n = Number(amount || 0);
  return new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 0,
  }).format(n);
}

export function formatHours(hours) {
  const totalMins = Math.round(Number(hours || 0) * 60);
  const h = Math.floor(totalMins / 60);
  const m = totalMins % 60;
  return `${h}h ${m}m`;
}

export function formatDistance(meters) {
  const safe = Math.max(0, Number(meters || 0));
  return safe < 1000 ? `${Math.round(safe)} m` : `${(safe / 1000).toFixed(2)} km`;
}

export function todayDateKey() {
  const d = new Date();
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, "0");
  const day = String(d.getDate()).padStart(2, "0");
  return `${y}-${m}-${day}`;
}

export function currentPeriodKey() {
  return todayDateKey().slice(0, 7);
}

export function currentPeriodLabel(periodKey = currentPeriodKey()) {
  const [y, m] = periodKey.split("-").map(Number);
  if (!y || !m) return periodKey;
  return new Date(y, m - 1, 1).toLocaleDateString("en-US", { month: "long", year: "numeric" });
}

export function parseDisplayTimeToDate(dateKey, displayTime) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(String(dateKey || ""))) return null;
  const clean = String(displayTime || "").trim().toUpperCase();
  const m12 = clean.match(/^(\d{1,2}):(\d{2})\s*(AM|PM)$/);
  const m24 = clean.match(/^(\d{1,2}):(\d{2})$/);
  let hours = 0;
  let mins = 0;
  if (m12) {
    hours = Number(m12[1]);
    mins = Number(m12[2]);
    if (hours < 1 || hours > 12 || mins > 59) return null;
    if (m12[3] === "PM" && hours !== 12) hours += 12;
    if (m12[3] === "AM" && hours === 12) hours = 0;
  } else if (m24) {
    hours = Number(m24[1]);
    mins = Number(m24[2]);
    if (hours > 23 || mins > 59) return null;
  } else {
    return null;
  }
  const [y, mo, d] = dateKey.split("-").map(Number);
  return new Date(y, mo - 1, d, hours, mins, 0, 0);
}

export function calculateHoursBetweenTimes(dateKey, clockInDisplay, clockOutDisplay) {
  if (!clockOutDisplay) return 0;
  const inDate = parseDisplayTimeToDate(dateKey, clockInDisplay);
  const outDate = parseDisplayTimeToDate(dateKey, clockOutDisplay);
  if (!inDate || !outDate) return 0;
  const diff = outDate.getTime() - inDate.getTime();
  if (diff <= 0) return 0;
  return Math.round(Math.min(24, diff / 3_600_000) * 100) / 100;
}

export function csvEscape(value) {
  const s = String(value ?? "");
  return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
}
