// Pure JS mirror of CrewBook's Android calculation, intelligence, export & formatting engines

export const DEFAULT_FIRMS = [
  { id: "utility_eng", companyName: "Utility Engineering Services", shortCode: "UES", sitesCsv: "Everest, Birlanu" },
  { id: "vedant_eng", companyName: "Vedant Engineering Services", shortCode: "VES", sitesCsv: "" }
];
export const ALL_FIRMS_ID = "ALL";
export const ALL_SITES = "All Sites";

export const LEGACY_FIRM_MAP = {
  utility_engineering: "utility_eng",
  vedant_engineering: "vedant_eng"
};

export const normalizeFirmId = (rawId, firmName = "") => {
  const id = String(rawId || "").trim();
  if (!id) {
    const n = String(firmName || "").toLowerCase();
    if (n.includes("utility")) return "utility_eng";
    if (n.includes("vedant")) return "vedant_eng";
    return id;
  }
  if (LEGACY_FIRM_MAP[id]) return LEGACY_FIRM_MAP[id];
  if (id === "ALL_FIRMS") return ALL_FIRMS_ID;
  return id;
};

export const DEFAULT_SKILL_LEVELS = [
  { id: "unskilled", name: "Unskilled", shortCode: "USK", actualDailyRate: 0, actualOtHourlyRate: 0, complianceDailyRate: 0, complianceOtHourlyRate: 0, sortOrder: 1, notes: "Helper / general labour" },
  { id: "semi_skilled", name: "Semi-Skilled", shortCode: "SSK", actualDailyRate: 0, actualOtHourlyRate: 0, complianceDailyRate: 0, complianceOtHourlyRate: 0, sortOrder: 2, notes: "Assistant technician / loader" },
  { id: "skilled", name: "Skilled", shortCode: "SK", actualDailyRate: 0, actualOtHourlyRate: 0, complianceDailyRate: 0, complianceOtHourlyRate: 0, sortOrder: 3, notes: "Fitter / welder / electrician" },
  { id: "highly_skilled", name: "Highly Skilled", shortCode: "HSK", actualDailyRate: 0, actualOtHourlyRate: 0, complianceDailyRate: 0, complianceOtHourlyRate: 0, sortOrder: 4, notes: "Supervisor / senior operator" }
];

export const normSkillKey = (s) => String(s || "").toLowerCase().replace(/[^a-z0-9]/g, "");

export const isSkillFirmSpecific = (sk) => {
  const fid = String(sk?.firmId || "").trim();
  return Boolean(fid && fid !== ALL_FIRMS_ID);
};

export const isSkillSiteSpecific = (sk) => {
  const st = String(sk?.siteLocation || "").trim();
  return Boolean(st && st.toLowerCase() !== ALL_SITES.toLowerCase());
};

export const skillMatchesScope = (sk, firmId = "", siteLocation = "") => {
  if (!sk) return false;
  const f = String(firmId || "").trim();
  const s = String(siteLocation || "").trim();
  if (isSkillFirmSpecific(sk) && f && f !== ALL_FIRMS_ID && String(sk.firmId) !== f) return false;
  if (isSkillSiteSpecific(sk) && s && s.toLowerCase() !== ALL_SITES.toLowerCase()) {
    if (String(sk.siteLocation).trim().toLowerCase() !== s.toLowerCase()) return false;
  }
  return true;
};

export const skillScopeRank = (sk, firmId = "", siteLocation = "") => {
  if (!skillMatchesScope(sk, firmId, siteLocation)) return -1;
  const f = String(firmId || "").trim();
  const s = String(siteLocation || "").trim();
  const firmExact = isSkillFirmSpecific(sk) && f && f !== ALL_FIRMS_ID && String(sk.firmId) === f;
  const siteExact = isSkillSiteSpecific(sk) && s && s.toLowerCase() !== ALL_SITES.toLowerCase() &&
    String(sk.siteLocation).trim().toLowerCase() === s.toLowerCase();
  if (firmExact && siteExact) return 3;
  if (firmExact) return 2;
  if (siteExact) return 1;
  return 0;
};

export const skillScopeBadge = (sk, firms = []) => {
  const fid = isSkillFirmSpecific(sk) ? String(sk.firmId) : "";
  const f = fid ? (firms || []).find((x) => x.id === fid) : null;
  const firmLabel = fid ? (f?.shortCode || f?.companyName?.slice(0, 12) || fid) : "Shared";
  const siteLabel = isSkillSiteSpecific(sk) ? String(sk.siteLocation).trim() : "All Sites";
  return `${firmLabel} • ${siteLabel}`;
};

export const scopedPresetSkillId = (presetId, firmId = "", siteLocation = "") => {
  const cleanFirm = firmId && firmId !== ALL_FIRMS_ID ? String(firmId).toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_|_$/g, "") : "";
  const cleanSite = siteLocation && siteLocation.toLowerCase() !== ALL_SITES.toLowerCase()
    ? String(siteLocation).toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_|_$/g, "") : "";
  return [cleanFirm, cleanSite, presetId].filter(Boolean).join("_");
};

export const findSkillLevel = (skillLevels, query, firmId = "", siteLocation = "") => {
  const q = normSkillKey(query);
  if (!q || !Array.isArray(skillLevels)) return null;
  const candidates = skillLevels
    .filter((s) => normSkillKey(s.id) === q || normSkillKey(s.name) === q || (s.shortCode && normSkillKey(s.shortCode) === q))
    .map((s) => ({ s, rank: skillScopeRank(s, firmId, siteLocation) }))
    .filter((x) => x.rank >= 0)
    .sort((a, b) => b.rank - a.rank);
  return candidates.length ? candidates[0].s : null;
};

export const lastDayOfMonthIso = (year, month1Based) => {
  const d = new Date(year, month1Based, 0);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
};

export const CHANGELOG = [
  {
    versionName: "3.6", versionCode: 24, date: "25 Dec 2026",
    changes: [
      "Firm & Site Scoped Skill Levels: Keep Skill Levels separate for each Firm and optional Site on both Android and Desktop, with Firm & Site dropdowns (+ Add New Site), scope badges, filtered pickers, and firm-scoped starter presets.",
      "Salary Slip Paid Preservation & Filters: Regenerating salary slips on Desktop now preserves existing PAID status, payment mode, and payment date. Added All / Actual / Compliance filters and slip delete confirmation.",
      "Restored Shortcuts & Bookmark Hub: Restored Statutory Challan shortcut in Android More → Billing & Compliance, and added a Desktop App, Bookmark & Launchers card inside Desktop Firms & Settings.",
      "Smarter Excel / CSV Importers: Blank Employee Codes auto-generate sequentially per firm during import, unrecognized Skill Level names show clear warnings instead of creating empty updates or orphan labels, and OT hours use each firm's configured shift hours.",
      "Reliability & Math Polish: Fixed Home & Site Command Actual-only slip totals, real month-end MH PTRC due dates, worker statutory toggles & exit fields in Desktop Edit modal, site-profit 'All Sites' guard, and error toasts across Desktop ops/admin forms."
    ]
  },
  {
    versionName: "3.5", versionCode: 23, date: "25 Dec 2026",
    changes: [
      "Skill Levels Fixed & Cloud Synced: Eliminated the Firestore permission-denied error when creating, editing, or assigning Skill Levels via a transparent cloud-sync fallback (hidden from firm lists). Editing any Skill Level rate automatically overwrites Actual & Compliance rates for all mapped workers.",
      "Smart Per-Firm Incremental Employee Codes: Adding a worker auto-detects and continues each firm's existing numbering series (prefix, separator, and zero-padding across active & inactive workers) and updates live when switching firms.",
      "Typo-Proof Site Dropdowns & Auto-Cleanup: Converted free-text site inputs to canonical Title Case dropdowns (+ Add New Site), automatically merged duplicate spellings (EVEREST / Everest / everest → Everest), and added Clean Site Typos & Verify in Firms & Settings.",
      "Hardcoded Crewbook Repo & Desktop Links: Pinned sachinnwl/Crewbook (main) and https://sachinnwl.github.io/Crewbook/ across the Android updater, PC Access Hub, bookmarks, and desktop launchers.",
      "Permanent Rate Carry-Forward & Payroll Math Hardening: Guarded payroll math against NaN, Infinity, negative rates, and stale OT hours carryover, and added a Mandays & OT Days-only banner across Salary Sheets."
    ]
  },
  {
    versionName: "3.4", versionCode: 22, date: "25 Dec 2026",
    changes: [
      "Worker Skill Levels & Rate Cards: Create, edit, and manage custom Skill Levels (with 1-tap presets: Unskilled, Semi-Skilled, Skilled, Highly Skilled), each with separate Actual and Compliance Daily/OT rates plus 1-tap Sync to assigned workers.",
      "Bulk Multi-Select Skill Assignment: Select multiple workers right inside the Crew list (or from Skill Levels) to assign a Skill Level and apply its Actual and/or Compliance rates in one tap.",
      "Registration Auto-Fill & Skill-Aware Rate Uploaders: Picking a Skill Level during registration/edit auto-fills Actual & Compliance rates (still manually editable). Both Bulk Rate Uploader and the new 6-tab All-in-One Importer now support Skill Level auto-fill while honoring custom rates.",
      "Separate Actual & Compliance Salary Sheets and Rate Uploaders: Clear side-by-side Actual Sheet (Direct Payout) and Compliance Sheet (PF/ESIC/Statutory) sharing the exact same synced Mandays & OT with separate Actual Rates & Compliance Rates uploaders and live net payout comparison.",
      "Cleaner URL Readiness: Made 404/install/bookmark redirects 100% repo-name-agnostic so renaming GitHub repo LABOUR- to crewbook works seamlessly with zero 404s."
    ]
  },
  {
    versionName: "3.3", versionCode: 21, date: "25 Dec 2026",
    changes: [
      "Zero-404 GitHub Pages & Installable Chrome Desktop App: Added root redirect, .nojekyll, 404 fallback, legacy /web/ redirect, Web App Manifest, Service Worker, and native Install / Bookmark button so Chrome can pin CrewBook Desktop directly to your desktop/taskbar.",
      "Zero-Python One-Click Launchers: Upgraded Open CrewBook PC (.bat / .command), added CrewBook Desktop.url and downloadable Chrome Bookmark file — opens directly in a clean Chrome app window.",
      "Desktop Usability & Deep Bug Fixes: Popup-blocked redirect sign-in fallback, preserved 4-digit match code on tab refresh, live spreadsheet edits in Salary Sheets without losing cell focus, flicker-free Bulk Advance & HR Letter selection, safe search cursor preservation, submit guards preventing duplicate workers, re-upload same Excel filename fix, and normalized Bonus/Gratuity/CLRA dates."
    ]
  },
  {
    versionName: "3.2", versionCode: 20, date: "25 Dec 2026",
    changes: [
      "Fixed Date of Birth & Date of Joining Format Bug: Resolved an issue where Indian dd-MM-yyyy dates (including OCR-scanned Aadhaar/PAN dates and Excel/CSV imports) could be misread as the wrong year (e.g. year 0019). All dates now strictly parse and save in canonical yyyy-MM-dd format and display cleanly as DD MMM YYYY across mobile and desktop."
    ]
  },
  {
    versionName: "3.1", versionCode: 19, date: "25 Dec 2026",
    changes: [
      "Fixed Duplicate Firms: Unified canonical firm IDs (utility_eng & vedant_eng) across Android & PC Web, with automatic one-time migration remapping any legacy records and deleting duplicate firm cards.",
      "Fixed Modal Close/Cancel & UI Glitches: All Close/Cancel buttons, drag-safe backdrop clicks, and Escape key now reliably close every modal; added missing fields in Edit Worker and preserved search focus across tables.",
      "All-in-One Data Importer: Export one unified 5-tab Excel workbook (Employee Details, Daily & OT Rates, Mandays & OT, Advances, Bank Details) or single-tab templates, re-select Firm + Site + Month safely on upload, skip blank cells, and batch-sync everything at once.",
      "Private On-Device OCR Auto-Scan: Scan Aadhaar, PAN, and Bank Passbook photos locally (ML Kit on Android, Tesseract.js in PC browser) with an editable confirmation pop-up for both new registrations and existing crew."
    ]
  },
  {
    versionName: "3.0", versionCode: 18, date: "25 Dec 2026",
    changes: [
      "Owner-Locked PC Access Security: Web Companion locked strictly to sachin.nwl@gmail.com with live Android Approve/Deny pop-up, 4-digit match code, and rotating SHA-256 6-digit pairing code.",
      "PC & Desktop Access Hub on Android: Master Allow PC Access switch, live 6-digit code with countdown, remote session Revoke list, and one-tap Copy/Share PC link.",
      "Zero-Command Launch & Auto-Publishing: Added GitHub Pages auto-publish workflow plus double-click Windows & Mac launchers inside web/."
    ]
  },
  {
    versionName: "2.9", versionCode: 17, date: "24 Dec 2026",
    changes: [
      "CrewBook Desktop Web Companion: Full browser mirror of every mobile module with live two-way Google Sign-In & Firestore sync across laptops and phones.",
      "Wide-Screen Android Layout: Side-by-side Action Inbox & Contract Sites Hub on tablets/desktops plus comfortable centered max-width reading layouts.",
      "Compact Scrollable Changelog: What's New in Settings now starts collapsed and opens inside a short 220dp scrollable window so lower settings stay immediately reachable."
    ]
  },
  {
    versionName: "2.8", versionCode: 16, date: "24 Dec 2026",
    changes: [
      "Registration Document Uploads: Attach Aadhaar, PAN, and Bank Passbook photos right during employee registration.",
      "Instant Search in Every Worker Picker: Live search across Log Advance, Bulk Advance, Slip Generator, PPE, Transfers, F&F, HR Letters, Bonus & Gratuity, and Salary Sheets.",
      "Tap Alerts to See Exact Workers: Every warning opens the exact affected worker list with one-tap jump to each profile.",
      "No Rate (X) Filter Chip: Pinpoint workers missing daily rates in one tap inside Salary Sheets."
    ]
  },
  {
    versionName: "2.7", versionCode: 15, date: "24 Dec 2026",
    changes: [
      "Worker Lifecycle & F&F Hub, Client RA Bills, CLRA Forms XIII/XVII/XXII/XXIII Audit Pack, HR Letters & Gate Passes, Bulk Advance, Compliance Calendar & HSE Register, Bonus & Gratuity Calculator."
    ]
  },
  {
    versionName: "2.6", versionCode: 14, date: "24 Dec 2026",
    changes: [
      "Redesigned Executive Home, 6-Step Monthly Payroll Flow, Smart Action Inbox, Site Command Center, Table/Cards Toggle & System/Light/Dark Theme."
    ]
  },
  {
    versionName: "2.5", versionCode: 13, date: "23 Dec 2026",
    changes: [
      "Site-wise Mandays & OT Days uploads, Rate Sheets, Bank NEFT payout & auto-load attendance in Slip Generator."
    ]
  }
];

export const esc = (s) => String(s ?? "")
  .replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;")
  .replace(/"/g, "&quot;").replace(/'/g, "&#39;");

export const num = (v, fallback = 0) => {
  const n = Number(v);
  return Number.isFinite(n) ? n : fallback;
};

export const fmtNum = (v, decimals = 2) => {
  const n = num(v);
  return Number.isInteger(n) ? String(n) : n.toFixed(decimals).replace(/\.?0+$/, "");
};

export const formatInr = (v) => {
  const n = Math.round(num(v));
  const neg = n < 0;
  const s = Math.abs(n).toLocaleString("en-IN");
  return `${neg ? "-" : ""}₹${s}`;
};

export const shortInr = (v) => {
  const n = num(v);
  if (Math.abs(n) >= 100000) return `₹${(n / 100000).toFixed(1)}L`;
  if (Math.abs(n) >= 1000) return `₹${Math.round(n / 1000)}k`;
  return formatInr(n);
};

export const todayIso = () => new Date().toISOString().slice(0, 10);

export const normalizeIsoDate = (raw) => {
  const s = String(raw ?? "").trim();
  if (!s) return "";
  // Excel serial number (e.g. 32368 -> 1988-08-13)
  if (/^\d{4,5}(?:\.0+)?$/.test(s)) {
    const serial = Math.floor(Number(s));
    if (serial >= 1000 && serial <= 80000) {
      const dt = new Date(Date.UTC(1899, 11, 30) + serial * 86400000);
      const y = dt.getUTCFullYear();
      if (y >= 1900 && y <= 2100) return dt.toISOString().slice(0, 10);
    }
  }
  const validYmd = (y, m, d) => {
    if (y < 1900 || y > 2100 || m < 1 || m > 12 || d < 1 || d > 31) return "";
    const dt = new Date(Date.UTC(y, m - 1, d));
    if (dt.getUTCFullYear() !== y || dt.getUTCMonth() !== m - 1 || dt.getUTCDate() !== d) return "";
    return `${String(y).padStart(4, "0")}-${String(m).padStart(2, "0")}-${String(d).padStart(2, "0")}`;
  };
  const ymd = s.match(/^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})(?:[T\s].*)?$/);
  if (ymd) {
    const out = validYmd(Number(ymd[1]), Number(ymd[2]), Number(ymd[3]));
    if (out) return out;
  }
  const dmy = s.match(/^(\d{1,2})[-/.](\d{1,2})[-/.](\d{2,4})$/);
  if (dmy) {
    const p1 = Number(dmy[1]), p2 = Number(dmy[2]);
    const y = dmy[3].length === 2 ? (Number(dmy[3]) > 30 ? 1900 + Number(dmy[3]) : 2000 + Number(dmy[3])) : Number(dmy[3]);
    const d = p1 <= 12 && p2 > 12 ? p2 : p1;
    const m = p1 <= 12 && p2 > 12 ? p1 : p2;
    const out = validYmd(y, m, d);
    if (out) return out;
  }
  const months = { jan: 1, feb: 2, mar: 3, apr: 4, may: 5, jun: 6, jul: 7, aug: 8, sep: 9, oct: 10, nov: 11, dec: 12 };
  const tm = s.match(/^(\d{1,2})[\s\-/.]([A-Za-z]{3,9})[\s\-/.](\d{4})$/);
  if (tm) {
    const out = validYmd(Number(tm[3]), months[tm[2].slice(0, 3).toLowerCase()] || 0, Number(tm[1]));
    if (out) return out;
  }
  const mdyText = s.match(/^([A-Za-z]{3,9})\s+(\d{1,2}),?\s+(\d{4})$/);
  if (mdyText) {
    const out = validYmd(Number(mdyText[3]), months[mdyText[1].slice(0, 3).toLowerCase()] || 0, Number(mdyText[2]));
    if (out) return out;
  }
  return s;
};

export const formatDisplayDate = (raw) => {
  const iso = normalizeIsoDate(raw);
  if (!/^\d{4}-\d{2}-\d{2}$/.test(iso)) return raw || "—";
  const [y, m, d] = iso.split("-").map(Number);
  const dt = new Date(Date.UTC(y, m - 1, d));
  return dt.toLocaleDateString("en-IN", { day: "2-digit", month: "short", year: "numeric", timeZone: "UTC" });
};

export const currentMonthKey = () => {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}`;
};

export const monthLabel = (key) => {
  if (!key || !key.includes("-")) return key || "";
  const [y, m] = key.split("-").map(Number);
  const dt = new Date(y, (m || 1) - 1, 1);
  return dt.toLocaleDateString("en-IN", { month: "short", year: "numeric" });
};

export const shiftMonth = (key, delta) => {
  const [y, m] = (key || currentMonthKey()).split("-").map(Number);
  const dt = new Date(y, (m || 1) - 1 + delta, 1);
  return `${dt.getFullYear()}-${String(dt.getMonth() + 1).padStart(2, "0")}`;
};

export const firmShort = (firm) => {
  if (!firm) return "FIRM";
  if (firm.shortCode) return firm.shortCode.toUpperCase();
  return (firm.companyName || "FIRM").split(/\s+/).map((w) => w[0]).join("").slice(0, 3).toUpperCase();
};

const SHORT_UPPER_SITE_WORDS = new Set(["II", "IV", "VI", "HQ", "IT", "PC", "AC"]);
export const canonicalSiteName = (raw) => {
  const collapsed = String(raw || "").trim().replace(/\s+/g, " ");
  if (!collapsed) return "";
  return collapsed.split(" ").map((word) => {
    const upper = word.toUpperCase();
    if (word.length <= 2 && /^[A-Za-z]+$/.test(word) && SHORT_UPPER_SITE_WORDS.has(upper)) return upper;
    return word.charAt(0).toUpperCase() + word.slice(1).toLowerCase();
  }).join(" ");
};

export const generateNextEmpCodeForFirm = (allEmployees, firmId, firmShortCode = "", firmName = "") => {
  const cleanFirmId = String(firmId || "").trim();
  const firmEmps = (allEmployees || []).filter((emp) => {
    if (cleanFirmId && cleanFirmId !== ALL_FIRMS_ID) {
      return emp.firmId === cleanFirmId ||
        (!emp.firmId && firmName && String(emp.firmName || "").toLowerCase() === String(firmName).toLowerCase());
    }
    return true;
  });
  const used = new Set(firmEmps.map((e) => String(e.empCode || "").trim().toUpperCase()).filter(Boolean));
  const parsed = [];
  for (const emp of firmEmps) {
    const m = String(emp.empCode || "").trim().match(/^(.*?)(\d+)$/);
    if (!m) continue;
    const prefix = m[1];
    const digits = m[2];
    const number = parseInt(digits, 10);
    if (!Number.isFinite(number)) continue;
    parsed.push({ prefix, padWidth: digits.length, number });
  }
  const fallbackPrefix = String(firmShortCode || "").trim().toUpperCase() ||
    (cleanFirmId === "utility_eng" ? "UES" : cleanFirmId === "vedant_eng" ? "VES" : "CB");
  if (!parsed.length) {
    let n = 1;
    while (used.has(`${fallbackPrefix}-${String(n).padStart(3, "0")}`)) n++;
    return `${fallbackPrefix}-${String(n).padStart(3, "0")}`;
  }
  const groups = new Map();
  for (const p of parsed) {
    const key = p.prefix.toUpperCase();
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key).push(p);
  }
  const dominant = [...groups.values()].sort((a, b) => {
    if (b.length !== a.length) return b.length - a.length;
    return Math.max(...b.map((x) => x.number)) - Math.max(...a.map((x) => x.number));
  })[0];
  const samplePrefix = dominant[0].prefix;
  const maxPad = Math.max(...dominant.map((x) => x.padWidth));
  const hasLeadingZero = dominant.some((x) => x.padWidth >= 2 && x.number < Math.pow(10, x.padWidth - 1));
  const effectivePad = hasLeadingZero ? Math.min(6, Math.max(2, maxPad)) : (maxPad >= 3 ? maxPad : 0);
  let nextNum = Math.max(...dominant.map((x) => x.number)) + 1;
  const fmt = (n) => samplePrefix + (effectivePad > 0 ? String(n).padStart(effectivePad, "0") : String(n));
  while (used.has(fmt(nextNum).toUpperCase())) nextNum++;
  return fmt(nextNum);
};

export const sitesForFirm = (firm, employees = []) => {
  const byLower = new Map();
  const add = (raw) => {
    const c = canonicalSiteName(raw);
    if (c && !byLower.has(c.toLowerCase())) byLower.set(c.toLowerCase(), c);
  };
  if (firm?.id === "utility_eng") { add("Everest"); add("Birlanu"); }
  String(firm?.sitesCsv || "").split(",").forEach(add);
  employees.filter((e) => !firm || e.firmId === firm.id).forEach((e) => add(e.siteLocation));
  return [...byLower.values()].sort((a, b) => a.localeCompare(b));
};

export const allSitesList = (firms, employees) => {
  const byLower = new Map();
  const add = (raw) => {
    const c = canonicalSiteName(raw);
    if (c && !byLower.has(c.toLowerCase())) byLower.set(c.toLowerCase(), c);
  };
  firms.forEach((f) => sitesForFirm(f, employees).forEach(add));
  employees.forEach((e) => add(e.siteLocation));
  return [...byLower.values()].sort((a, b) => a.localeCompare(b));
};

export const matchesEmployeeQuery = (emp, rawQuery) => {
  const q = String(rawQuery || "").trim().toLowerCase();
  if (!q) return true;
  return [
    emp.fullName, emp.empCode, emp.siteLocation, emp.designation,
    emp.mobileNumber, emp.firmName, emp.uanNumber, emp.esiNumber, emp.aadhaarNumber
  ].some((f) => String(f || "").toLowerCase().includes(q));
};

export const maskAadhaar = (val) => {
  const d = String(val || "").replace(/\D/g, "");
  return d.length >= 4 ? `XXXX-XXXX-${d.slice(-4)}` : "";
};

export const dailyRateFor = (emp, sheetType) =>
  sheetType === "COMPLIANCE" ? num(emp.complianceDailyRate) : num(emp.actualDailyRate);

export const otHourlyRateFor = (emp, sheetType) =>
  sheetType === "COMPLIANCE" ? num(emp.complianceOtHourlyRate) : num(emp.actualOtHourlyRate);

export const defaultDeductionConfig = (firmId, sheetType) => ({
  id: `${firmId}_${sheetType}`,
  firmId,
  sheetType,
  pfEnabled: sheetType === "COMPLIANCE",
  pfPercent: 12,
  pfEmployerPercent: 12,
  pfWageCap: 25000,
  esicEnabled: sheetType === "COMPLIANCE",
  esicPercent: 0.75,
  esicEmployerPercent: 3.25,
  esicWageCap: 21000,
  esicDailyExemptWage: 176,
  ptrcEnabled: sheetType === "COMPLIANCE",
  ptrcMode: "SLAB_MH",
  ptrcFixedAmount: 200,
  ptrcSlabLow: 7500,
  ptrcSlabMid: 10000,
  ptrcSlabMidAmt: 175,
  ptrcSlabHighAmt: 200,
  ptrcFebAmount: 300,
  ptrcFemaleExemption: 25000,
  mlwfEnabled: sheetType === "COMPLIANCE",
  mlwfEmployeeAmount: 25,
  mlwfEmployerAmount: 75,
  hoursPerDay: 8,
  otMultiplier: 1,
  serviceChargePercent: 8
});

export function isMlwfMonth(monthYear) {
  const m = Number((monthYear || "").split("-")[1]);
  return m === 6 || m === 12;
}

export function advanceBalancesByEmployee(advances) {
  const map = {};
  for (const a of advances || []) {
    if (!a.employeeId) continue;
    const amt = num(a.amount);
    map[a.employeeId] = (map[a.employeeId] || 0) + (a.type === "RECOVERY" ? -amt : amt);
  }
  return map;
}

export function calculateRow(emp, att, cfg, sheetType, monthYear, pendingAdvanceBalance = 0) {
  const isComp = sheetType === "COMPLIANCE";
  const hoursPerDay = Math.max(1, Math.min(24, num(cfg.hoursPerDay, 8)));
  const dailyRate = Math.max(0, dailyRateFor(emp, sheetType));
  const otRate = Math.max(0, otHourlyRateFor(emp, sheetType) || (dailyRate / hoursPerDay) * Math.max(0.1, num(cfg.otMultiplier, 1)));
  const presentDays = Math.max(0, Math.min(31, num(att?.presentDays)));
  const rawOtDays = Math.max(0, Math.min(31, num(att?.otDays)));
  const rawOtHours = Math.max(0, Math.min(500, num(att?.otHours)));
  // Avoid stale otHours carryover when OT Days is explicitly saved as 0 or updated
  const hasExplicitOtDays = att?.otDays !== undefined && att?.otDays !== null && String(att.otDays).trim() !== "";
  const otDays = hasExplicitOtDays ? rawOtDays : (rawOtHours / hoursPerDay);
  const otHours = rawOtDays > 0
    ? rawOtDays * hoursPerDay
    : (hasExplicitOtDays && rawOtDays === 0 && att?.otHours === 0 ? 0 : rawOtHours);
  const pieceEarnings = Math.max(0, num(att?.pieceUnits)) * Math.max(0, num(att?.pieceRate));
  const basicWages = presentDays * dailyRate;
  const otPay = otHours * otRate;
  const grossEarnings = Math.max(0, basicWages + otPay + pieceEarnings);

  // PF (with 2026 wage cap ₹25,000)
  const pfPct = isComp
    ? (emp.compPfPctOverride !== undefined && emp.compPfPctOverride !== "" && num(emp.compPfPctOverride) >= 0 ? num(emp.compPfPctOverride) : num(cfg.pfPercent, 12))
    : (emp.actualPfPctOverride !== undefined && emp.actualPfPctOverride !== "" && num(emp.actualPfPctOverride) >= 0 ? num(emp.actualPfPctOverride) : num(cfg.pfPercent, 12));
  const pfApplicable = cfg.pfEnabled && emp.pfApplicable !== false && basicWages > 0;
  const pfBase = pfApplicable ? Math.min(basicWages, num(cfg.pfWageCap, 25000)) : 0;
  const pfEmp = Math.round(pfBase * (pfPct / 100));
  const pfEr = pfApplicable ? Math.round(pfBase * (num(cfg.pfEmployerPercent, 12) / 100)) : 0;

  // ESIC (≤₹21k cap, ≤₹176/day employee exempt)
  const esicEligible = cfg.esicEnabled && emp.esicApplicable !== false && grossEarnings > 0 && grossEarnings <= num(cfg.esicWageCap, 21000);
  const empEsicExempt = dailyRate > 0 && dailyRate <= num(cfg.esicDailyExemptWage, 176);
  const esicEmp = esicEligible && !empEsicExempt ? Math.ceil(grossEarnings * (num(cfg.esicPercent, 0.75) / 100)) : 0;
  const esicEr = esicEligible ? Math.ceil(grossEarnings * (num(cfg.esicEmployerPercent, 3.25) / 100)) : 0;

  // Maharashtra PTRC
  let ptrc = 0;
  if (cfg.ptrcEnabled && emp.ptrcApplicable !== false && grossEarnings > 0) {
    const isFemale = String(emp.gender || "").toUpperCase().startsWith("F");
    const isFeb = Number((monthYear || "").split("-")[1]) === 2;
    if (cfg.ptrcMode === "FIXED") {
      ptrc = num(cfg.ptrcFixedAmount, 200);
    } else if (isFemale && grossEarnings <= num(cfg.ptrcFemaleExemption, 25000)) {
      ptrc = 0;
    } else if (grossEarnings <= num(cfg.ptrcSlabLow, 7500)) {
      ptrc = 0;
    } else if (grossEarnings <= num(cfg.ptrcSlabMid, 10000)) {
      ptrc = isFemale ? 0 : num(cfg.ptrcSlabMidAmt, 175);
    } else {
      ptrc = isFeb ? num(cfg.ptrcFebAmount, 300) : num(cfg.ptrcSlabHighAmt, 200);
    }
  }

  // MLWF (June & December)
  const mlwfOn = cfg.mlwfEnabled && emp.mlwfApplicable !== false && isMlwfMonth(monthYear) && grossEarnings > 0;
  const mlwfEmp = mlwfOn ? num(cfg.mlwfEmployeeAmount, 25) : 0;
  const mlwfEr = mlwfOn ? num(cfg.mlwfEmployerAmount, 75) : 0;

  const advanceDeduction = num(isComp ? att?.complianceAdvance : att?.actualAdvance);
  const otherDeduction = num(isComp ? att?.complianceOtherDeduction : att?.actualOtherDeduction);
  const carryForward = num(att?.advanceCarryForward);
  const totalDeductions = pfEmp + esicEmp + ptrc + mlwfEmp + advanceDeduction + otherDeduction;
  const netPay = grossEarnings - totalDeductions;

  return {
    employee: emp, attendance: att, dailyRate, otRate, presentDays, otDays, otHours,
    basicWages, otPay, pieceEarnings, grossEarnings, pfEmp, pfEr, esicEmp, esicEr,
    ptrc, mlwfEmp, mlwfEr, advanceDeduction, otherDeduction, carryForward,
    pendingAdvanceBalance, totalDeductions, netPay
  };
}

export function validateBankForPayout(accountNumber, ifsc, netPay) {
  const acct = String(accountNumber || "").replace(/\s+/g, "");
  const code = String(ifsc || "").trim().toUpperCase();
  if (num(netPay) <= 0) return "Net pay is ₹0 or negative";
  if (acct.length < 9 || acct.length > 18 || !/^\d+$/.test(acct)) return "Missing or invalid account number";
  if (!/^[A-Z]{4}0[A-Z0-9]{6}$/.test(code)) return `Invalid IFSC (${code || "blank"})`;
  return null;
}

export function computeCloseSteps(state, firmId, siteLocation, monthYear, sheetType = "ACTUAL") {
  const crew = state.employees.filter((e) =>
    e.employmentStatus !== "INACTIVE" &&
    (firmId === ALL_FIRMS_ID || e.firmId === firmId) &&
    (siteLocation === ALL_SITES || String(e.siteLocation || "").toLowerCase() === siteLocation.toLowerCase())
  );
  const total = crew.length;
  const ids = new Set(crew.map((e) => e.id));
  const attMap = Object.fromEntries(state.attendance_entries.filter((a) => a.monthYear === monthYear && ids.has(a.employeeId)).map((a) => [a.employeeId, a]));
  const ratesDone = crew.filter((e) => dailyRateFor(e, sheetType) > 0).length;
  const daysDone = crew.filter((e) => num(attMap[e.id]?.presentDays) > 0).length;
  const otDone = crew.filter((e) => num(attMap[e.id]?.otDays) > 0 || num(attMap[e.id]?.otHours) > 0).length;
  const slips = state.salary_slips.filter((s) =>
    s.monthYear === monthYear && s.sheetType === sheetType &&
    (firmId === ALL_FIRMS_ID || s.firmId === firmId) &&
    (siteLocation === ALL_SITES || String(s.siteLocation || "").toLowerCase() === siteLocation.toLowerCase())
  );
  const slipEmpIds = new Set(slips.map((s) => s.employeeId));
  const slipsDone = [...slipEmpIds].filter((id) => ids.has(id)).length;
  const paidDone = slips.filter((s) => s.paymentStatus === "PAID").length;
  const pct = (a, b) => (b > 0 ? Math.min(1, a / b) : 0);

  return [
    { key: "RATES", title: "Rates", route: "rates", progress: pct(ratesDone, total), metric: `${ratesDone}/${total}` },
    { key: "MANDAYS", title: "Mandays", route: "uploads", progress: pct(daysDone, total), metric: `${daysDone}/${total}` },
    { key: "OT", title: "OT Days", route: "uploads", progress: otDone > 0 ? 1 : (daysDone > 0 ? 0.5 : 0), metric: otDone > 0 ? `${otDone} wkr` : "None" },
    { key: "SHEET", title: "Sheet", route: "sheets", progress: pct(daysDone, total), metric: `${daysDone}/${total}` },
    { key: "SLIPS", title: "Slips", route: "slips", progress: pct(slipsDone, total), metric: `${slipsDone}/${total}` },
    { key: "NEFT", title: "NEFT", route: "bank", progress: pct(paidDone, slips.length), metric: `${paidDone}/${slips.length}` }
  ];
}

export function detectAllAlerts(state, firmId, siteLocation, monthYear, sheetType = "ACTUAL") {
  const alerts = [];
  const inFirm = (id) => firmId === ALL_FIRMS_ID || !firmId || id === firmId;
  const inSite = (s) => siteLocation === ALL_SITES || String(s || "").trim().toLowerCase() === siteLocation.trim().toLowerCase();
  const activeCrew = state.employees.filter((e) => e.employmentStatus !== "INACTIVE" && inFirm(e.firmId) && inSite(e.siteLocation));
  const empById = Object.fromEntries(state.employees.map((e) => [e.id, e]));
  const ids = new Set(activeCrew.map((e) => e.id));
  const attMap = Object.fromEntries(state.attendance_entries.filter((a) => a.monthYear === monthYear && ids.has(a.employeeId)).map((a) => [a.employeeId, a]));
  const advBal = advanceBalancesByEmployee(state.advances);
  const toAw = (e, reason) => ({ employeeId: e.id, fullName: e.fullName, empCode: e.empCode || "", siteLocation: e.siteLocation || "", firmName: e.firmName || "", reason });

  // 1. Zero rates
  const zeroRates = activeCrew.filter((e) => dailyRateFor(e, sheetType) <= 0);
  if (zeroRates.length) alerts.push({
    id: "zero_rates", severity: "CRITICAL", route: "rates", actionLabel: "Sync Rates",
    title: `${zeroRates.length} crew missing ${sheetType === "COMPLIANCE" ? "Compliance" : "Actual"} daily rate`,
    subtitle: "Set rates before generating salary slips",
    affectedWorkers: zeroRates.map((e) => toAw(e, "Missing daily rate"))
  });

  // 2. Missing mandays
  const missingDays = activeCrew.filter((e) => num(attMap[e.id]?.presentDays) <= 0);
  if (missingDays.length && activeCrew.length) alerts.push({
    id: "missing_days", severity: missingDays.length === activeCrew.length ? "WARNING" : "CRITICAL",
    route: "sheets", actionLabel: "Enter Days",
    title: `${missingDays.length} of ${activeCrew.length} crew missing mandays`,
    subtitle: `${monthLabel(monthYear)} attendance incomplete`,
    affectedWorkers: missingDays.map((e) => toAw(e, `0 days logged for ${monthLabel(monthYear)}`))
  });

  // 3. Bank / IFSC blocked pending slips
  const pendingSlips = state.salary_slips.filter((s) => s.monthYear === monthYear && s.paymentStatus === "PENDING" && inFirm(s.firmId) && inSite(s.siteLocation));
  const bankIssues = pendingSlips.map((s) => {
    const e = empById[s.employeeId] || { id: s.employeeId, fullName: s.employeeName, empCode: s.empCode, siteLocation: s.siteLocation, firmName: s.firmName };
    const reason = validateBankForPayout(e.bankAccountNumber, e.ifscCode, s.netPay);
    return reason ? toAw(e, reason) : null;
  }).filter(Boolean);
  if (bankIssues.length) alerts.push({
    id: "bank_issues", severity: "CRITICAL", route: "bank", actionLabel: "Fix Bank",
    title: `${bankIssues.length} pending slips blocked for NEFT`,
    subtitle: "Missing or invalid account number / IFSC",
    affectedWorkers: bankIssues
  });

  // 4. Overdue RA Bills
  const today = todayIso();
  const overdueBills = state.client_ra_bills.filter((b) => inFirm(b.firmId) && b.status !== "PAID" && b.dueDate && b.dueDate < today && num(b.receivedAmount) < num(b.netReceivable));
  if (overdueBills.length) alerts.push({
    id: "ra_overdue", severity: "CRITICAL", route: "ra_bills", actionLabel: "RA Bills",
    title: `${overdueBills.length} client RA bill${overdueBills.length === 1 ? "" : "s"} overdue`,
    subtitle: `${shortInr(overdueBills.reduce((a, b) => a + (num(b.netReceivable) - num(b.receivedAmount)), 0))} pending collection`,
    affectedWorkers: []
  });

  // 5. Major HSE Incidents
  const openInc = state.site_incidents.filter((i) => inFirm(i.firmId) && i.status !== "CLOSED" && ["MAJOR", "CRITICAL"].includes(i.severity));
  if (openInc.length) alerts.push({
    id: "incidents", severity: "CRITICAL", route: "incidents", actionLabel: "HSE Log",
    title: `${openInc.length} major safety incident${openInc.length === 1 ? "" : "s"} open`,
    subtitle: "Review corrective action & ESIC/WC claim",
    affectedWorkers: []
  });

  // 6. OT Spikes
  const otSpikes = activeCrew.filter((e) => {
    const a = attMap[e.id];
    return a && (num(a.otDays) > 10 || num(a.otHours) > 80 || (num(a.presentDays) > 0 && num(a.otDays) > num(a.presentDays)));
  });
  if (otSpikes.length) alerts.push({
    id: "ot_spikes", severity: "WARNING", route: "sheets", actionLabel: "Review OT",
    title: `Unusual OT spike for ${otSpikes.length} worker${otSpikes.length === 1 ? "" : "s"}`,
    subtitle: "OT exceeds 10 days or present days",
    affectedWorkers: otSpikes.map((e) => toAw(e, `OT: ${fmtNum(attMap[e.id]?.otDays)}d / ${fmtNum(attMap[e.id]?.otHours)}h`))
  });

  // 7. High Advances
  const highAdv = activeCrew.filter((e) => {
    const bal = advBal[e.id] || 0;
    const rate = dailyRateFor(e, sheetType);
    const days = num(attMap[e.id]?.presentDays) || 26;
    return bal > 0 && rate > 0 && bal > rate * days * 0.5;
  });
  if (highAdv.length) alerts.push({
    id: "high_adv", severity: "WARNING", route: "advances", actionLabel: "Advances",
    title: `${highAdv.length} crew have high advance (>50% wage)`,
    subtitle: "Verify recovery before monthly payout",
    affectedWorkers: highAdv.map((e) => toAw(e, `Advance balance: ${formatInr(advBal[e.id])}`))
  });

  // 8. EPFO/ESIC Exits pending
  const portalPending = state.employees.filter((e) =>
    inFirm(e.firmId) && (e.employmentStatus === "INACTIVE" || e.dateOfExit) &&
    ((e.uanNumber && !e.epfoExitMarked) || (e.esiNumber && !e.esicExitMarked))
  );
  if (portalPending.length) alerts.push({
    id: "portal_exits", severity: "WARNING", route: "lifecycle", actionLabel: "Lifecycle",
    title: `${portalPending.length} EPFO/ESIC exit${portalPending.length === 1 ? "" : "s"} pending`,
    subtitle: "Mark Date of Exit on EPFO/ESIC portals",
    affectedWorkers: portalPending.map((e) => toAw(e, [e.uanNumber && !e.epfoExitMarked ? "EPFO pending" : "", e.esiNumber && !e.esicExitMarked ? "ESIC pending" : ""].filter(Boolean).join(" • ")))
  });

  // 9. Pending F&F
  const openFnf = state.exit_settlements.filter((f) => inFirm(f.firmId) && f.settlementStatus === "PENDING");
  if (openFnf.length) alerts.push({
    id: "open_fnf", severity: "WARNING", route: "lifecycle", actionLabel: "Settle F&F",
    title: `${openFnf.length} F&F settlement${openFnf.length === 1 ? "" : "s"} pending`,
    subtitle: "Review advance & PPE deductions before payout",
    affectedWorkers: openFnf.map((f) => toAw(empById[f.employeeId] || { id: f.employeeId, fullName: f.employeeName, empCode: f.empCode, siteLocation: f.siteLocation }, `Net F&F ${formatInr(f.netSettlement)}`))
  });

  // 10. Compliance expiring within 30 days
  const limit = new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10);
  const expDocs = state.compliance_records.filter((r) => inFirm(r.firmId) && r.status !== "FILED" && r.expiryDate && r.expiryDate <= limit);
  if (expDocs.length) alerts.push({
    id: "compliance_exp", severity: "WARNING", route: "compliance", actionLabel: "Renew",
    title: `${expDocs.length} licence/WC polic${expDocs.length === 1 ? "y" : "ies"} expiring`,
    subtitle: "Due within 30 days or expired",
    affectedWorkers: []
  });

  // 11. Unpaid slips info
  if (pendingSlips.length) alerts.push({
    id: "unpaid_slips", severity: "INFO", route: "slips", actionLabel: "Open Slips",
    title: `${pendingSlips.length} unpaid slips (${formatInr(pendingSlips.reduce((a, s) => a + num(s.netPay), 0))})`,
    subtitle: "Ready to mark paid or release via NEFT",
    affectedWorkers: pendingSlips.map((s) => toAw(empById[s.employeeId] || { id: s.employeeId, fullName: s.employeeName, empCode: s.empCode, siteLocation: s.siteLocation }, `Unpaid: ${formatInr(s.netPay)}`))
  });

  const rank = { CRITICAL: 0, WARNING: 1, INFO: 2 };
  return alerts.sort((a, b) => rank[a.severity] - rank[b.severity]);
}

export function buildSiteHubRows(state, firms, selectedFirmId, monthYear) {
  const rows = [];
  const advBal = advanceBalancesByEmployee(state.advances);
  for (const firm of firms.filter((f) => selectedFirmId === ALL_FIRMS_ID || f.id === selectedFirmId)) {
    for (const site of sitesForFirm(firm, state.employees)) {
      const crew = state.employees.filter((e) => e.employmentStatus !== "INACTIVE" && e.firmId === firm.id && String(e.siteLocation || "").toLowerCase() === site.toLowerCase());
      if (!crew.length) continue;
      const ids = new Set(crew.map((e) => e.id));
      const attMap = Object.fromEntries(state.attendance_entries.filter((a) => a.monthYear === monthYear && ids.has(a.employeeId)).map((a) => [a.employeeId, a]));
      const filled = crew.filter((e) => num(attMap[e.id]?.presentDays) > 0).length;
      const cfg = state.deduction_configs.find((c) => c.firmId === firm.id && c.sheetType === "ACTUAL") || defaultDeductionConfig(firm.id, "ACTUAL");
      const netEst = crew.reduce((sum, e) => sum + (num(attMap[e.id]?.presentDays) > 0 ? calculateRow(e, attMap[e.id], cfg, "ACTUAL", monthYear, advBal[e.id] || 0).netPay : 0), 0);
      const alerts = detectAllAlerts(state, firm.id, site, monthYear, "ACTUAL");
      rows.push({
        firmId: firm.id, firmShort: firmShort(firm), siteLocation: site,
        activeCrew: crew.length, mandaysFilled: filled,
        progress: filled / crew.length, estimatedNet: netEst,
        criticalCount: alerts.filter((a) => a.severity === "CRITICAL").length
      });
    }
  }
  return rows.sort((a, b) => b.criticalCount - a.criticalCount || b.activeCrew - a.activeCrew);
}

export function exportXlsx(filename, sheetName, rowsAoa) {
  if (!window.XLSX) { exportCsv(filename.replace(/\.xlsx$/i, ".csv"), rowsAoa); return; }
  const wb = window.XLSX.utils.book_new();
  const ws = window.XLSX.utils.aoa_to_sheet(rowsAoa);
  window.XLSX.utils.book_append_sheet(wb, ws, sheetName.slice(0, 31));
  window.XLSX.writeFile(wb, filename);
}

export function exportWorkbookXlsx(filename, sheets) {
  if (!window.XLSX) {
    if (sheets.length) exportCsv(filename.replace(/\.xlsx$/i, ".csv"), sheets[0].rows);
    return;
  }
  const wb = window.XLSX.utils.book_new();
  for (const s of sheets) {
    const ws = window.XLSX.utils.aoa_to_sheet(s.rows);
    if (s.widths && s.widths.length) ws["!cols"] = s.widths.map((wch) => ({ wch }));
    window.XLSX.utils.book_append_sheet(wb, ws, String(s.name || "Sheet").slice(0, 31));
  }
  window.XLSX.writeFile(wb, filename);
}

export function exportCsv(filename, rowsAoa) {
  const csv = rowsAoa.map((r) => r.map((v) => `"${String(v ?? "").replace(/"/g, '""')}"`).join(",")).join("\n");
  const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 2000);
}

export function downloadTextFile(filename, content, mime = "text/plain;charset=utf-8;") {
  const blob = new Blob([content], { type: mime });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 2000);
}

export async function copyText(text) {
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(text);
      return true;
    }
  } catch { /* fall through */ }
  try {
    const ta = document.createElement("textarea");
    ta.value = text;
    ta.style.position = "fixed";
    ta.style.opacity = "0";
    document.body.appendChild(ta);
    ta.select();
    const ok = document.execCommand("copy");
    ta.remove();
    return ok;
  } catch {
    return false;
  }
}

const parseCsvText = (text) => {
  const lines = String(text || "").split(/\r?\n/).filter((l) => l.trim());
  if (!lines.length) return { headers: [], rows: [] };
  const parseLine = (line) => {
    const out = []; let cur = ""; let q = false;
    for (let i = 0; i < line.length; i++) {
      const ch = line[i];
      if (ch === '"' && line[i + 1] === '"' && q) { cur += '"'; i++; }
      else if (ch === '"') q = !q;
      else if (ch === "," && !q) { out.push(cur.trim()); cur = ""; }
      else cur += ch;
    }
    out.push(cur.trim());
    return out;
  };
  const headers = parseLine(lines[0]);
  const rows = lines.slice(1).map((line) => {
    const vals = parseLine(line);
    const obj = {};
    headers.forEach((h, i) => { obj[h] = vals[i] ?? ""; });
    return obj;
  });
  return { headers, rows };
};

export async function readSpreadsheetWorkbook(file) {
  const buf = await file.arrayBuffer();
  const isCsv = file.name.toLowerCase().endsWith(".csv");
  if (window.XLSX && !isCsv) {
    const wb = window.XLSX.read(buf, { type: "array", raw: false, dateNF: "yyyy-mm-dd" });
    return wb.SheetNames.map((name) => {
      const ws = wb.Sheets[name];
      const aoa = window.XLSX.utils.sheet_to_json(ws, { header: 1, defval: "" });
      const headers = (aoa[0] || []).map((h) => String(h ?? "").trim());
      const rows = window.XLSX.utils.sheet_to_json(ws, { defval: "", raw: false });
      return { name, headers, rows };
    });
  }
  const text = new TextDecoder().decode(buf);
  const parsed = parseCsvText(text);
  return [{ name: file.name.replace(/\.[^.]+$/, ""), headers: parsed.headers, rows: parsed.rows }];
}

export async function readSpreadsheetFile(file) {
  const sheets = await readSpreadsheetWorkbook(file);
  return sheets[0]?.rows || [];
}

export async function compressImageToBase64(file, maxWidth = 900, quality = 0.72) {
  const dataUrl = await new Promise((res, rej) => {
    const r = new FileReader();
    r.onload = () => res(r.result);
    r.onerror = rej;
    r.readAsDataURL(file);
  });
  const img = await new Promise((res, rej) => {
    const im = new Image();
    im.onload = () => res(im);
    im.onerror = rej;
    im.src = dataUrl;
  });
  const scale = Math.min(1, maxWidth / img.width);
  const canvas = document.createElement("canvas");
  canvas.width = Math.round(img.width * scale);
  canvas.height = Math.round(img.height * scale);
  canvas.getContext("2d").drawImage(img, 0, 0, canvas.width, canvas.height);
  const out = canvas.toDataURL("image/jpeg", quality);
  return out.replace(/^data:image\/\w+;base64,/, "");
}

export function progressRingSvg(progress, size = 44, stroke = 4, color = "var(--primary)", label = null, textColor = "var(--text)") {
  const p = Math.max(0, Math.min(1, num(progress)));
  const r = (size - stroke) / 2;
  const c = 2 * Math.PI * r;
  const offset = c * (1 - p);
  const txt = label !== null ? label : `${Math.round(p * 100)}%`;
  return `<div class="ring" style="width:${size}px;height:${size}px">
    <svg width="${size}" height="${size}">
      <circle cx="${size / 2}" cy="${size / 2}" r="${r}" fill="none" stroke="rgba(148,163,184,0.28)" stroke-width="${stroke}"/>
      <circle cx="${size / 2}" cy="${size / 2}" r="${r}" fill="none" stroke="${color}" stroke-width="${stroke}" stroke-linecap="round" stroke-dasharray="${c}" stroke-dashoffset="${offset}"/>
    </svg>
    <span class="ring-label" style="color:${textColor};font-size:${size >= 68 ? 14 : 10}px">${esc(txt)}</span>
  </div>`;
}
