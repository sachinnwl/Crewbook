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

export const BREAKUP_FIELDS = [
  ["basic", "compBasic", "BASIC"],
  ["da", "compDa", "DA"],
  ["hra", "compHra", "HRA"],
  ["teaCanteen", "compTeaCanteen", "TEA/CANTEEN"],
  ["conveyance", "compConveyance", "CONVEYANCE"],
  ["washing", "compWashing", "WASHING"],
  ["leaveWithWages", "compLeaveWithWages", "LEAVE W/ WAGES"]
];

export const emptyBreakup = () => ({
  basic: 0, da: 0, hra: 0, teaCanteen: 0, conveyance: 0, washing: 0, leaveWithWages: 0
});

export const normalizeBreakup = (raw) => {
  if (!raw || typeof raw !== "object") return emptyBreakup();
  const c = (v) => {
    const n = Number(v);
    return Number.isFinite(n) && n >= 0 ? Math.min(n, 500000) : 0;
  };
  const customAmounts = {};
  const rawCust = raw.customAmounts || raw.compCustomAmounts || {};
  if (rawCust && typeof rawCust === "object") {
    for (const [k, v] of Object.entries(rawCust)) {
      const n = c(v);
      if (k && n > 0) customAmounts[k] = n;
    }
  }
  return {
    basic: c(raw.basic ?? raw.compBasic),
    da: c(raw.da ?? raw.compDa),
    hra: c(raw.hra ?? raw.compHra),
    teaCanteen: c(raw.teaCanteen ?? raw.compTeaCanteen),
    conveyance: c(raw.conveyance ?? raw.compConveyance),
    washing: c(raw.washing ?? raw.compWashing),
    leaveWithWages: c(raw.leaveWithWages ?? raw.compLeaveWithWages),
    customAmounts
  };
};

export const breakupTotal = (bk) => {
  const b = normalizeBreakup(bk);
  const custSum = Object.values(b.customAmounts || {}).reduce((s, v) => s + (Number(v) || 0), 0);
  return Math.round((b.basic + b.da + b.hra + b.teaCanteen + b.conveyance + b.washing + b.leaveWithWages + custSum) * 100) / 100;
};

export const isBreakupConfigured = (bk) => breakupTotal(bk) > 0;

export const isWorkerOutOfSyncWithSkill = (emp, sk, empBreakup = null) => {
  if (!emp || !sk) return false;
  if (num(sk.actualDailyRate) > 0 && Math.abs(num(emp.actualDailyRate) - num(sk.actualDailyRate)) > 0.01) return true;
  if (num(sk.actualOtHourlyRate) > 0 && Math.abs(num(emp.actualOtHourlyRate) - num(sk.actualOtHourlyRate)) > 0.01) return true;
  if (num(sk.complianceDailyRate) > 0 && Math.abs(num(emp.complianceDailyRate) - num(sk.complianceDailyRate)) > 0.01) return true;
  if (num(sk.complianceOtHourlyRate) > 0 && Math.abs(num(emp.complianceOtHourlyRate) - num(sk.complianceOtHourlyRate)) > 0.01) return true;
  const skBk = normalizeBreakup(sk.complianceBreakup || sk);
  if (isBreakupConfigured(skBk)) {
    const eBk = normalizeBreakup(empBreakup);
    if (
      Math.abs(eBk.basic - skBk.basic) > 0.01 ||
      Math.abs(eBk.da - skBk.da) > 0.01 ||
      Math.abs(eBk.hra - skBk.hra) > 0.01 ||
      Math.abs(eBk.teaCanteen - skBk.teaCanteen) > 0.01 ||
      Math.abs(eBk.conveyance - skBk.conveyance) > 0.01 ||
      Math.abs(eBk.washing - skBk.washing) > 0.01 ||
      Math.abs(eBk.leaveWithWages - skBk.leaveWithWages) > 0.01
    ) {
      return true;
    }
    const allCustKeys = new Set([...Object.keys(skBk.customAmounts || {}), ...Object.keys(eBk.customAmounts || {})]);
    for (const k of allCustKeys) {
      if (Math.abs((eBk.customAmounts?.[k] || 0) - (skBk.customAmounts?.[k] || 0)) > 0.01) return true;
    }
  }
  return false;
};

export const proRateBreakup = (bk, days) => {
  const b = normalizeBreakup(bk);
  const d = Math.max(0, Number(days) || 0);
  const r = (v) => Math.round(v * d * 100) / 100;
  const customAmounts = {};
  for (const [k, v] of Object.entries(b.customAmounts || {})) {
    const rv = r(v);
    if (rv > 0) customAmounts[k] = rv;
  }
  return {
    basic: r(b.basic),
    da: r(b.da),
    hra: r(b.hra),
    teaCanteen: r(b.teaCanteen),
    conveyance: r(b.conveyance),
    washing: r(b.washing),
    leaveWithWages: r(b.leaveWithWages),
    customAmounts
  };
};

export const encodeBreakupTag = (bk) => {
  const b = normalizeBreakup(bk);
  if (breakupTotal(b) <= 0) return "";
  const f = (v) => {
    const x = Math.round(v * 100) / 100;
    return Number.isInteger(x) ? String(x) : String(x).replace(/0+$/, "").replace(/\.$/, "");
  };
  return `[CB:${f(b.basic)}|${f(b.da)}|${f(b.hra)}|${f(b.teaCanteen)}|${f(b.conveyance)}|${f(b.washing)}|${f(b.leaveWithWages)}]`;
};

export const parseBreakupTag = (remarks) => {
  if (!remarks) return null;
  const m = String(remarks).match(/\[CB:([0-9.|]+)\]/);
  if (!m) return null;
  const parts = m[1].split("|").map((p) => {
    const n = Number(p);
    return Number.isFinite(n) && n >= 0 ? n : 0;
  });
  if (parts.length < 7) return null;
  const bk = {
    basic: parts[0], da: parts[1], hra: parts[2], teaCanteen: parts[3],
    conveyance: parts[4], washing: parts[5], leaveWithWages: parts[6]
  };
  return isBreakupConfigured(bk) ? bk : null;
};

export const stripBreakupTag = (remarks) =>
  String(remarks || "").replace(/\s*\[CB:[0-9.|]+\]\s*/g, " ").replace(/\s{2,}/g, " ").trim();

export const appendBreakupTag = (baseRemarks, bk) => {
  const clean = stripBreakupTag(baseRemarks);
  const tag = encodeBreakupTag(bk);
  if (!tag) return clean;
  if (!clean) return tag;
  const maxBase = Math.max(0, 296 - tag.length - 1);
  return `${clean.slice(0, maxBase).trim()} ${tag}`.trim();
};

export const breakupSummaryText = (bk) => {
  const b = normalizeBreakup(bk);
  if (breakupTotal(b) <= 0) return "";
  const items = [];
  if (b.basic > 0) items.push(`B ₹${fmtNum(b.basic)}`);
  if (b.da > 0) items.push(`DA ₹${fmtNum(b.da)}`);
  if (b.hra > 0) items.push(`HRA ₹${fmtNum(b.hra)}`);
  if (b.teaCanteen > 0) items.push(`Tea ₹${fmtNum(b.teaCanteen)}`);
  if (b.conveyance > 0) items.push(`Conv ₹${fmtNum(b.conveyance)}`);
  if (b.washing > 0) items.push(`Wash ₹${fmtNum(b.washing)}`);
  if (b.leaveWithWages > 0) items.push(`LWW ₹${fmtNum(b.leaveWithWages)}`);
  return items.join(" • ");
};

export const resolveComplianceBreakupForSlip = (slip, fallbackBreakup = null) => {
  const fromTag = parseBreakupTag(slip?.remarks);
  if (fromTag) return fromTag;
  const days = Math.max(0, num(slip?.daysPresent));
  const daily = normalizeBreakup(fallbackBreakup);
  if (isBreakupConfigured(daily) && days > 0) return proRateBreakup(daily, days);
  const b = Math.max(0, num(slip?.basicSalary));
  const h = Math.max(0, num(slip?.hra));
  const c = Math.max(0, num(slip?.conveyanceAllowance));
  const o = Math.max(0, num(slip?.otherEarnings));
  return { basic: b, da: 0, hra: h, teaCanteen: 0, conveyance: c, washing: 0, leaveWithWages: o };
};

export const CHANGELOG = [
  {
    versionName: "5.6", versionCode: 42, date: "02 Jan 2027",
    changes: [
      "Auto-Sync Parties & Services from Invoices: Existing and newly saved invoices automatically populate missing Parties and Service/Item catalog entries per firm with zero duplicates (plus 1-tap Sync from Invoices on both Android and Desktop).",
      "24th–23rd Service Cycle & System-Sound Reminders: Removed TDS deposit (auto-deducted by clients) and aligned the monthly calendar & Android high-priority sound alarms to 23rd cycle close, 1st & 3rd PF/ESIC consultant + CA GSTR-1 handoffs, 5th client payment follow-up, 7th salary payout, 11th GSTR-1, 15th EPF/ESIC, and 20th GSTR-3B.",
      "Daily Business Tasks & Billing UI Fixes: Added a synced Tasks & Sound Alerts hub (with Test Sound alert, Today/Upcoming/Done, repeating tasks, and smart alerts), fixed the Billing Hub hero gradient contrast behind 'Paid', and prevented clipping on empty-state buttons."
    ]
  },
  {
    versionName: "5.5", versionCode: 41, date: "02 Jan 2027",
    changes: [
      "Future-Proof GST & Statutory Rule Engine: Editable GST 2.0 slabs (0/5/18/40%, optional legacy 12%/28%, custom rates), configurable E-Way Bill threshold (₹50,000 default) & TDS Sec 194C rates (1%/2%), plus 1-tap state presets (MH, KA, GJ, TN, WB) and live What-If & 50% Wage Code preview — historical invoices and closed payroll remain locked.",
      "Consolidated 3-Firm Group P&L & Cash View: When viewing All Firms, see a read-only rollup across your Trading and Service Provider firms with billed FY, collections, overdue health dots, statutory liability, low-stock alerts, and 1-tap firm switching.",
      "1-Click CA Pack & Monthly Owner Calendar: Export GSTR-1 outward register + GSTR-3B & Purchase ITC reconciliation + EPF/ESIC/PT/MLWF totals in one CSV, and track India's statutory due dates (7th TDS, 11th GSTR-1, 15th EPF/ESIC, 20th GSTR-3B) with live countdowns."
    ]
  },
  {
    versionName: "5.4", versionCode: 40, date: "02 Jan 2027",
    changes: [
      "1-Tap Billing Bridges & Repeat Invoices: Convert any Salary Sheet (Bill Client), Client RA Bill (Tax Invoice), Quotation, or Delivery Challan straight into a pre-filled GST Tax Invoice (SAC 998519), and clone monthly invoices with fresh sequential numbers, preserved credit terms, and automatic month-name bumping.",
      "4-Bucket Aging & WhatsApp + UPI Reminders: Split receivables into 0–30, 31–60, 61–90, and 90+ day buckets with an Overdue Follow-Up Queue featuring 1-tap WhatsApp reminders embedded with firm UPI ID and clickable pay links.",
      "Owner Cockpit & Lean Workspace: Replaced stacked Home cards with one unified Owner Cockpit (Billed FY, Cashflow, Active Crew or Trader Low-Stock Alerts, Overdue Follow-Up), added Trader stock cost/sale/margin insights, and hid empty PPE/Safety tabs until activated."
    ]
  },
  {
    versionName: "5.3", versionCode: 39, date: "02 Jan 2027",
    changes: [
      "Unified Flagship Hubs (Android & Desktop): Merged overlapping modules into Billing Hub (Invoices & Books, RA Bills, Site Profit), Payroll Hub (Sheets, Slips, Advances, Bank Payout), Compliance Hub (Challan, CLRA, Vault & Calendar, Bonus & Gratuity), Site Ops Hub (Overview, PPE Log, HSE Safety), Skills & Rates Hub, and Import Center — zero clutter, zero broken links.",
      "One-Tap Navigation Upgrade: Streamlined the Desktop sidebar from 23 flat links to 10 crisp destinations across 4 sections and promoted Billing & Payroll to the Android bottom bar (Home | Billing | Crew | Payroll | More).",
      "Crisp Fintech Light Visual System: Harmonized Android Material 3 and Desktop CSS around Swipe & Zoho Books aesthetics — electric royal blue accents (#2563EB), pure white cards on cool alabaster (#F6F8FB), hairline borders (#E5EAF2), segmented pill hub tabs, and full dark mode parity."
    ]
  },
  {
    versionName: "5.2", versionCode: 38, date: "02 Jan 2027",
    changes: [
      "Refined Invoice Studio (Desktop & Android): Redesigned card-based split-view editor modeled after Free-GST-Billing-Software — Draft/Ready toggle, Goods/Services/Mixed pill, phone auto-lookup, Prices Include Tax, inline +Desc / +Disc, bill discount, Received now with Full button, XX/16 GST number counter, 7/15/30 day due presets, Print toggles, live zoom bar, and Customise popover (6 layouts × 8 palettes).",
      "Executive Invoice Preview Polish: Hairline grouped headers, rounded Total Due box, tabular numerals, optional DUE date & line discounts, and aligned bank details across both Desktop print/preview and Android PDF.",
      "PF Strictly on Compliance & Custom Wage Components: PF is now calculated strictly on Compliance Working by default (Actual sheets keep PF at ₹0), with per-firm PF & ESI component checklists across Basic, DA, HRA, Tea/Canteen, Conveyance, Washing, Leave with Wages, OT Pay, Other Pay, optional 50% Wage Floor Rule, and freely editable custom compliance components synced across Employee rates, Skill Levels, Salary Sheets & Slips.",
      "Multi-Firm UX & Strict Type Separation: Horizontally scrollable firm selectors across all Android modules for 3+ firms, Trader vs. Service Provider module filtering, and strict per-firm data isolation."
    ]
  },
  {
    versionName: "5.1", versionCode: 37, date: "02 Jan 2027",
    changes: [
      "Executive (Exact) Invoice Layout: Added as the new default across Android PDF and Desktop live preview/print to match your previous tax invoice format — dark grouped CGST/SGST header (shows 0% / ₹0.00), rounded Bill To & Place of Supply card, italic Rupees Only words, Total Due card, Bank Details with A/C Type & auto-derived PAN, Terms, and Authorized Signatory.",
      "Add Multiple Firms Manager: Create and manage 3+ firms directly from Firms & Settings or GST Billing (Trader vs. Service Provider, GSTIN→PAN auto-fill, bank A/C name/type, IFSC, UPI) with safe removal for custom firms.",
      "Strict Per-Firm Data Isolation: Every document, party, item/catalog, payment, stock movement, PO, purchase bill, and debit note is strictly scoped to its active firm with zero cross-firm leakage, plus a 1-tap Assign banner for any legacy unassigned records."
    ]
  },
  {
    versionName: "5.0", versionCode: 36, date: "01 Jan 2027",
    changes: [
      "Service Provider vs. Trader Firm Mode: Switch each firm independently between clean Service Provider (hides stock, POs, and debit note clutter) and Trader / Material Supply (unlocks full inventory, POs, purchase bills, debit notes, free qty, secondary units, and barcode/SKU lookup).",
      "5 Invoice Layouts × 8 Color Themes: Minimal, Classic, Modern, Boxed Grid, and Tally Style with 8 synced palettes across Android PDF and Desktop live split preview, plus Copy Stamps and CANCELLED watermarks.",
      "Complete Sharing & Billing Suite: WhatsApp share, Email share, A4 print/PDF, Copy Payment Summary (with UPI link), core 4 docs always available for every firm, Sales Orders, Proforma Invoices, Credit Notes (Good vs. Damaged), whole-bill discounts, round-off modes, and exact CGST/SGST/UTGST/IGST."
    ]
  },
  {
    versionName: "4.9", versionCode: 35, date: "01 Jan 2027",
    changes: [
      "Clean Invoices, Books & Stock: Streamlined billing to match Free-GST-Billing-Software — exact customizable numbering (e.g., INV/2026-27/0076), warm-stone Minimalist A4 invoice layout, Work Details bar, per-line descriptions, dd-Mon-yyyy dates, and auto-hidden zero tax/discount/HSN columns.",
      "Desktop Split Live-Preview Invoice Editor: Side-by-side form and real-time A4 preview updating on every keystroke with Save and Save & Print / PDF.",
      "Opening Bank & Cash Books + Non-Destructive Enrichment: Imports opening bank/cash balances, print settings, and numbering rules from backups; re-importing safely fills missing Work Details and line descriptions without duplicating bills."
    ]
  },
  {
    versionName: "4.8", versionCode: 34, date: "01 Jan 2027",
    changes: [
      "Accurate Skill Sync Status: Rate card cards now compare every assigned worker's actual/compliance rates and 7-part breakup against the card — showing a green Synced ✓ badge when up to date and only showing Sync N when N workers actually differ.",
      "Zero Scope Reset on Skill Sync & Assign: Syncing, assigning, customizing, or deleting skill cards strictly preserves the selected firm and site tab across live Firestore refreshes."
    ]
  },
  {
    versionName: "4.7", versionCode: 33, date: "01 Jan 2027",
    changes: [
      "Distinct Per-Firm / Per-Site Skill Rate Cards: Removed Shared Defaults reset so every firm and site keeps its own independent rate card across saves and Firestore refreshes.",
      "Smart Fuzzy Attendance Matching: Detects existing workers with titles, reversed order, missing middle names, or 1–2 char typos during Excel/CSV uploads.",
      "Strict Single-Basis OT Calculation: Auto-converts OT hours ↔ OT days strictly on one basis (hourly rate if assigned, daily rate otherwise) without double-counting.",
      "One-Click Free-GST-Billing Importer: Non-destructive import for freegstbill-backup-*.json with preview counts, HTML/whitespace cleanup, exact GST totals, and invoice counter continuation."
    ]
  },
  {
    versionName: "4.6", versionCode: 32, date: "31 Dec 2026",
    changes: [
      "Streamlined Google Sign-In & Dual-Key Firebase Sync (Android): Re-synced Firebase OAuth config with both registered signing certificates, prevented startup auto-sign-in races, and added automatic Credential Manager fallback.",
      "Actionable Sign-In Diagnostics: Shows clear Play Services / Firebase error details and a one-tap Copy SHA-1 fingerprint button when needed, plus build/key tag on the sign-in screen.",
      "GitHub Release SHA-1 Guard: Release notes now display APK SHA-1 and warn if it is missing from app/google-services.json."
    ]
  },
  {
    versionName: "4.5", versionCode: 31, date: "30 Dec 2026",
    changes: [
      "Offline Local Backup & Restore (Android): Save a complete JSON backup (firms, rate cards, crew, attendance, slips, advances, expenses, GST billing & optional KYC photos) to phone storage with zero permissions, even without signal.",
      "Signing-Key-Safe In-App Updater: Pre-checks SHA-256 signing certificate, free storage, and version code before launching Android's installer, with visible key fingerprint parity in Settings and GitHub Releases.",
      "CI Signing Safety: GitHub Actions now fails loudly if no keystore is available instead of silently generating random fallback keys."
    ]
  },
  {
    versionName: "4.4", versionCode: 30, date: "30 Dec 2026",
    changes: [
      "Calm 4-Second Live Sync Indicator: Steady crisp core dot with a slow 4s breathing halo across Android & Desktop (static amber offline, static crimson on error).",
      "Strict Per-Site Skill Levels & Rate Cards: Dedicated site tabs separating Site-Owned Custom Cards from muted Inherited Shared Defaults, 1-tap Customize, and Copy Rate Card from Site A → Site B.",
      "Zero-Duplication Navigation & Version Parity: Streamlined sidebar (27 → 23 links) with Importer tab deep-links, single Salary Sheets toggle entry, alert-only badges, and live version.json parity guard.",
      "GST Billing Pro Audit & Fixes: Per-firm GSTR-1 summary & CN/DC prefixes, focus-preserving invoice editor, 1-click Duplicate Invoice, GST-inclusive pricing, GSTIN validator, configurable service charge %, Transport/E-Way fields, UPI QR print PDF, Stock Valuation, and JSON Restore.",
      "Live Synced AI Business Briefing: Displays the latest Gemini Executive Briefing generated on CrewBook Android right on Desktop Home with 1-tap copy & share."
    ]
  },
  {
    versionName: "4.3", versionCode: 29, date: "29 Dec 2026",
    changes: [
      "Zero Raw Popups & Stacked In-App Modals: Replaced all 19 native browser confirm/prompt popups across Operations, Payroll, GST Billing, and Admin with styled, accessible in-app dialogs that stack cleanly above open editors.",
      "In-App Confirmations + Timed Undo: Destructive deletes now show impact-aware confirmations and a 6-second hover-pausable Undo toast with automatic GST stock re-deduction and linked payment balance restore.",
      "Live Global Offline & Sync Status Bar: Shows offline caching, live pending write sync count, brief Back Online confirmation, and 1-tap Retry across every screen.",
      "Expanded Cmd/Ctrl+K Quick Jump Palette: Search Quick Actions, Modules, Workers, Sites, GST Invoices, Parties, and Items from anywhere with full keyboard navigation.",
      "Crash-Proof Error Boundary & Reduced Motion: Global error/promise guard and inline view recovery card prevent blank screens, plus respects system reduced-motion preferences."
    ]
  },
  {
    versionName: "4.2", versionCode: 28, date: "29 Dec 2026",
    changes: [
      "Native GST Billing & Inventory Module (Android & Desktop): Create Tax Invoices (HSN/SAC + auto intra-state CGST/SGST vs inter-state IGST), Quotations, Bills of Supply, Credit Notes, and Delivery Challans with live cloud sync.",
      "One-Tap Salary Sheet Bridge & Formal A4 GST PDF: Pre-fill GST invoices straight from any CrewBook monthly Salary Sheet (HSN 998519 + Agency Service Charge), and print/share formal A4 PDFs with HSN/SAC summary, Indian Lakh/Crore amount in words, bank & UPI details.",
      "Customer/Vendor Ledgers & Payments: Track opening balances, chronological debit/credit account statements with running balance, WhatsApp payment reminders, partial/full payment receipts, and overdue aging buckets (0–30 / 31–60 / 60+ days).",
      "Item Catalog & Automatic Stock Tracking: Manage Goods & Services with HSN/SAC codes, GST slabs (0/5/12/18/28%), low-stock alerts, automatic stock deduction on Invoices/BOS/Challans, auto return on Credit Notes, and Stock In/Out movement log.",
      "Monthly GST Output Summary & Desktop Fix: Monthly Taxable/CGST/SGST/IGST totals + HSN/SAC breakup with CSV export, FY-sharded zero-breakage cloud sync + JSON backup, and fixes the v4.1 Desktop blank-page syntax issue."
    ]
  },
  {
    versionName: "4.1", versionCode: 27, date: "28 Dec 2026",
    changes: [
      "Crisp Emerald Fintech + Subtle Warmth Polish (Android & Desktop): Warmer porcelain light surfaces, deep obsidian-emerald dark mode, ambient hero glow, pulsing live sync dot, animated INR & KPI counters, and smooth screen/hover/press transitions.",
      "Executive Home Analytics & Quick Action Dock: Added 6-month Payroll Trend bar chart, animated Site Breakdown bars, KPI summary strip, color-coded Quick Action Dock, and polished empty states with direct action buttons.",
      "Organized Tools Hub vs. Settings (Android) & Global Status Bar (Desktop): Split Android More into Tools Hub (with live search & color-coded icon tiles) and Settings tabs; added live Global Status & Alert pill and icon-tagged ⌘K Quick Jump on Desktop.",
      "Skill-Driven HR Letters & Auto-Sync: Offer/Appointment, Re-appointment, and Promotion/Salary Hike letters feature a Firm/Site-scoped Skill Level dropdown auto-filling Designation + Wage Rate with Actual vs Compliance toggle and revision history.",
      "Smart Skill-to-Rate Drift Alerts & Bulk Upgrade: Detects workers drifted > ₹0.50 from their Skill Level card (plus missing-skill workers) with 1-tap Sync All, bulk Crew Skill + Designation upgrade with live rate impact, and Hiring Board skill auto-fill."
    ]
  },
  {
    versionName: "4.0", versionCode: 26, date: "28 Dec 2026",
    changes: [
      "Executive Fintech Design System (Crisp Slate & Emerald): Unified light & dark surfaces, hairline borders, Plus Jakarta Sans + JetBrains Mono tabular numerals, and Deep Slate-to-Emerald hero headers across Android & Desktop.",
      "Collapsible Desktop Sidebar & SVG Icon Rail: Collapse the sidebar to a clean 68px icon rail with hover tooltips (saved in localStorage) and crisp inline SVG navigation icons across every module.",
      "Command Palette Quick Jump (Ctrl+K / Cmd+K): Press Ctrl+K or Cmd+K anywhere on Desktop to jump instantaneously to any payroll module or open any worker profile by name, code, site, or mobile.",
      "High-Density Sticky Payroll Tables: Tighter executive row density, sticky column headers, emerald row hover states, and aligned tabular INR figures across sheets, slips, and registers.",
      "GitHub Releases In-App Updater: Android checks /releases/latest first with categorized markdown changelogs and private-repo asset support, automatically falling back to main/version.json if unavailable."
    ]
  },
  {
    versionName: "3.7", versionCode: 25, date: "26 Dec 2026",
    changes: [
      "Clean Dropdown Filters & Active Default: Converted cramped horizontal scrolling filter chips across Crew Directory, Salary Slips, Salary Sheets, Skill Levels, Advances, and RA Bills into compact dropdown menus. Crew Directory defaults to Active workers.",
      "Compliance 7-Part Rate Breakup & Mismatch Guard: Added BASIC, DA, HRA, TEA/CANTEEN ALLOWANCE, CONVEYANCE, WASHING ALLOWANCE, LEAVE WITH WAGES, and live auto-sum TOTAL inside Skill Levels and Employee forms (synced live Android ↔ Desktop via cb_skill_registry v3). Shows an inline warning and asks for confirmation before saving whenever TOTAL differs from the previously assigned Compliance rate.",
      "Strict Actual vs Compliance Sheet Separation: Actual Salary Sheets, Slips, Excel, and Print PDFs show strictly Mandays × Rate, OT Days/Hours × Rate, Gross, individual deductions (PF, ESIC, PT, MLWF, Advance, Other), Net Salary, and Bank/Account/IFSC details — zero Basic/DA/HRA breakup fields.",
      "Full Compliance Bifurcation: Compliance Salary Sheets, Slips, Excel, and Print PDFs bifurcate all 7 wage components, OT Pay, Gross, individual deductions, Total Deductions, and Final Net Payment, with EPFO PF wage base using Basic + DA when configured.",
      "Instant Offer / Appointment Letter & Experience Certificate Flow: Clicking Offer Letter (in New Joiners) or Experience Cert. (in Exits) auto-generates the formal PDF immediately when profile details are complete, or opens a pre-filled popup highlighting only missing fields (Wage Rate, Designation, Site, DOJ/Exit Date, Mobile) that saves back to the profile and finalizes the letter. Added New Joiners tab on Desktop Web and upgraded both templates with Ref No., boxed terms summary, 5 standard clauses, and dual signature blocks."
    ]
  },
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

export const STANDARD_WAGE_COMPONENTS = [
  ["basic", "Basic"],
  ["da", "DA"],
  ["hra", "HRA"],
  ["teaCanteen", "Tea / Canteen"],
  ["conveyance", "Conveyance"],
  ["washing", "Washing Allowance"],
  ["leaveWithWages", "Leave with Wages"],
  ["otPay", "OT Pay"],
  ["otherEarnings", "Other / Piece Pay"]
];
export const DEFAULT_PF_COMPONENTS = "basic,da";
export const DEFAULT_ESI_COMPONENTS = "basic,da,hra,teaCanteen,conveyance,washing,leaveWithWages,otPay,otherEarnings";

export function parseCustomComponents(raw) {
  const s = String(raw || "").trim();
  if (!s) return [];
  if (s.startsWith("[")) {
    try {
      const arr = JSON.parse(s);
      return Array.isArray(arr) ? arr.filter((c) => c && c.id && c.label).map((c) => ({
        id: String(c.id).trim(),
        label: String(c.label).trim(),
        includeInPf: Boolean(c.includeInPf),
        includeInEsi: c.includeInEsi !== false
      })) : [];
    } catch { return []; }
  }
  return s.split(";;").map((row) => {
    const p = row.split("||");
    if (p.length < 2 || !p[0].trim() || !p[1].trim()) return null;
    return {
      id: p[0].trim(),
      label: p[1].trim(),
      includeInPf: p[2] === "1" || p[2] === "true",
      includeInEsi: p[3] !== "0" && p[3] !== "false"
    };
  }).filter(Boolean);
}

export function serializeCustomComponents(list) {
  const clean = (list || []).filter((c) => c && String(c.id || "").trim() && String(c.label || "").trim());
  if (!clean.length) return "";
  return clean.map((c) => `${String(c.id).trim()}||${String(c.label).trim().replace(/\|\||;;/g, " ")}||${c.includeInPf ? "1" : "0"}||${c.includeInEsi !== false ? "1" : "0"}`).join(";;");
}

export function slugifyComponentId(label, existingIds = new Set()) {
  const base = String(label || "").trim().toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_+|_+$/g, "").slice(0, 24) || "custom";
  let id = base.startsWith("c_") ? base : `c_${base}`;
  let n = 2;
  while (existingIds.has(id)) { id = `${base.slice(0, 18)}_${n}`; n++; }
  return id;
}

export function computeStatutoryWageBases(cfg, earnedBreakup, earnedWagesFallback, otPay, otherEarnings, grossPay) {
  const customDefs = parseCustomComponents(cfg?.customComponentsJson);
  const pfSet = new Set(String(cfg?.pfComponentsCsv || DEFAULT_PF_COMPONENTS).split(",").map((x) => x.trim()).filter(Boolean));
  const esiSet = new Set(String(cfg?.esiComponentsCsv || DEFAULT_ESI_COMPONENTS).split(",").map((x) => x.trim()).filter(Boolean));
  if (!pfSet.size) { pfSet.add("basic"); pfSet.add("da"); }
  if (!esiSet.size) STANDARD_WAGE_COMPONENTS.forEach(([k]) => esiSet.add(k));

  const sumSelected = (sel, incFn) => {
    if (!earnedBreakup || !isBreakupConfigured(earnedBreakup)) {
      let s = Math.max(0, Number(earnedWagesFallback) || 0);
      if (sel.has("otPay")) s += Math.max(0, Number(otPay) || 0);
      if (sel.has("otherEarnings")) s += Math.max(0, Number(otherEarnings) || 0);
      return s;
    }
    let s = 0;
    ["basic", "da", "hra", "teaCanteen", "conveyance", "washing", "leaveWithWages"].forEach((k) => {
      if (sel.has(k)) s += Math.max(0, Number(earnedBreakup[k]) || 0);
    });
    const custAmt = earnedBreakup.customAmounts || {};
    customDefs.forEach((def) => {
      if (incFn(def) || sel.has(def.id)) s += Math.max(0, Number(custAmt[def.id]) || 0);
    });
    Object.entries(custAmt).forEach(([k, v]) => {
      if (!customDefs.some((d) => d.id === k) && sel.has(k)) s += Math.max(0, Number(v) || 0);
    });
    if (sel.has("otPay")) s += Math.max(0, Number(otPay) || 0);
    if (sel.has("otherEarnings")) s += Math.max(0, Number(otherEarnings) || 0);
    return Math.max(0, s);
  };

  let pfBase = sumSelected(pfSet, (d) => d.includeInPf);
  let esiBase = sumSelected(esiSet, (d) => d.includeInEsi);
  let fiftyApplied = false;
  if (cfg?.applyFiftyPctWageRule && grossPay > 0) {
    const floor = Math.round(grossPay * 0.5);
    if (pfBase < floor) { pfBase = floor; fiftyApplied = true; }
    if (esiBase < floor) { esiBase = floor; fiftyApplied = true; }
  }
  return { pfBase, esiBase, fiftyApplied };
}

export const defaultDeductionConfig = (firmId, sheetType) => ({
  id: `${firmId}_${sheetType}`,
  firmId,
  sheetType,
  pfEnabled: sheetType === "COMPLIANCE",
  pfPercent: 12,
  pfEmployerPercent: 12,
  pfWageCap: 25000,
  pfStrictComplianceOnly: true,
  pfComponentsCsv: DEFAULT_PF_COMPONENTS,
  esicEnabled: sheetType === "COMPLIANCE",
  esicPercent: 0.75,
  esicEmployerPercent: 3.25,
  esicWageCap: 21000,
  esicDailyExemptWage: 176,
  esiComponentsCsv: DEFAULT_ESI_COMPONENTS,
  applyFiftyPctWageRule: false,
  customComponentsJson: "",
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

export function calculateRow(emp, att, cfg, sheetType, monthYear, pendingAdvanceBalance = 0, complianceBreakup = null) {
  const isComp = sheetType === "COMPLIANCE";
  const hoursPerDay = Math.max(1, Math.min(24, num(cfg.hoursPerDay, 8)));
  const dailyBk = isComp ? normalizeBreakup(complianceBreakup) : emptyBreakup();
  const hasBk = isComp && isBreakupConfigured(dailyBk);
  const baseDailyRate = Math.max(0, dailyRateFor(emp, sheetType));
  const dailyRate = hasBk ? breakupTotal(dailyBk) : baseDailyRate;
  const configuredOtHourly = Math.max(0, otHourlyRateFor(emp, sheetType));
  const hasHourlyOtRate = configuredOtHourly > 0;
  const otRate = hasHourlyOtRate
    ? configuredOtHourly
    : (dailyRate / hoursPerDay) * Math.max(0.1, num(cfg.otMultiplier, 1));
  const presentDays = Math.max(0, Math.min(31, num(att?.presentDays)));
  const rawOtDays = Math.max(0, Math.min(31, num(att?.otDays)));
  const rawOtHours = Math.max(0, Math.min(500, num(att?.otHours)));
  const otMult = Math.max(0.1, num(cfg.otMultiplier, 1));

  // Strict single-basis OT resolution (NEVER count both OT days and OT hours together):
  // - If OT hourly rate is assigned -> calculate strictly on OT Hours (auto-converting OT Days if hours absent).
  // - Otherwise -> calculate strictly on OT Days (auto-converting OT Hours if days absent).
  let otDays = 0;
  let otHours = 0;
  let otPay = 0;
  if (hasHourlyOtRate) {
    otHours = rawOtHours > 0 ? rawOtHours : (rawOtDays > 0 ? Math.round(rawOtDays * hoursPerDay * 100) / 100 : 0);
    otDays = rawOtDays > 0 ? rawOtDays : Math.round((otHours / hoursPerDay) * 1000) / 1000;
    otPay = otHours > 0 ? Math.round(otHours * configuredOtHourly) : 0;
  } else {
    otDays = rawOtDays > 0 ? rawOtDays : (rawOtHours > 0 ? Math.min(31, rawOtHours / hoursPerDay) : 0);
    otHours = rawOtHours > 0 ? rawOtHours : Math.round(otDays * hoursPerDay * 100) / 100;
    otPay = otDays > 0 ? Math.round(otDays * dailyRate * otMult) : 0;
  }
  const pieceEarnings = Math.max(0, num(att?.pieceUnits)) * Math.max(0, num(att?.pieceRate));
  const complianceBreakupEarned = hasBk ? proRateBreakup(dailyBk, presentDays) : null;
  const basicWages = hasBk ? breakupTotal(complianceBreakupEarned) : presentDays * dailyRate;
  const grossEarnings = Math.max(0, basicWages + otPay + pieceEarnings);

  // Configurable PF & ESIC wage bases (strictly on Compliance for PF when pfStrictComplianceOnly !== false)
  const bases = computeStatutoryWageBases(cfg, isComp ? complianceBreakupEarned : null, basicWages, otPay, pieceEarnings, grossEarnings);
  const pfAllowedOnSheet = !(cfg.pfStrictComplianceOnly !== false && !isComp);
  const pfPct = isComp
    ? (emp.compPfPctOverride !== undefined && emp.compPfPctOverride !== "" && num(emp.compPfPctOverride) >= 0 ? num(emp.compPfPctOverride) : num(cfg.pfPercent, 12))
    : (emp.actualPfPctOverride !== undefined && emp.actualPfPctOverride !== "" && num(emp.actualPfPctOverride) >= 0 ? num(emp.actualPfPctOverride) : num(cfg.pfPercent, 12));
  const pfWageSource = bases.pfBase;
  const pfApplicable = pfAllowedOnSheet && cfg.pfEnabled && emp.pfApplicable !== false && pfWageSource > 0;
  const pfBase = pfApplicable ? Math.min(pfWageSource, num(cfg.pfWageCap, 25000)) : 0;
  const pfEmp = Math.round(pfBase * (pfPct / 100));
  const pfEr = pfApplicable ? Math.round(pfBase * (num(cfg.pfEmployerPercent, 12) / 100)) : 0;

  // ESIC (≤₹21k cap, ≤₹176/day employee exempt)
  const esicWageSource = bases.esiBase;
  const esicEligible = cfg.esicEnabled && emp.esicApplicable !== false && esicWageSource > 0 && grossEarnings <= num(cfg.esicWageCap, 21000);
  const empEsicExempt = dailyRate > 0 && dailyRate <= num(cfg.esicDailyExemptWage, 176);
  const esicEmp = esicEligible && !empEsicExempt ? Math.ceil(esicWageSource * (num(cfg.esicPercent, 0.75) / 100)) : 0;
  const esicEr = esicEligible ? Math.ceil(esicWageSource * (num(cfg.esicEmployerPercent, 3.25) / 100)) : 0;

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
    pendingAdvanceBalance, totalDeductions, netPay,
    complianceBreakupDaily: hasBk ? dailyBk : null,
    complianceBreakupEarned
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

  // 10b. Skill-to-Rate drift (active workers whose saved rate differs from assigned Skill Level card)
  const skillDrifts = detectSkillRateDrifts(activeCrew, state.skill_levels || [], firmId, siteLocation);
  if (skillDrifts.length) alerts.push({
    id: "skill_drift", severity: "WARNING", route: "skills", actionLabel: "Sync Skills",
    title: `${skillDrifts.length} crew rate${skillDrifts.length === 1 ? "" : "s"} differ from Skill Card`,
    subtitle: "Review or 1-tap sync to current Skill Level rates",
    syncChanges: skillDrifts.map((d) => ({ id: d.employee.id, data: d.patch })),
    affectedWorkers: skillDrifts.map((d) => toAw(d.employee, d.reason))
  });

  // 10c. Active workers without assigned Skill Level
  const unSkilled = activeCrew.filter((e) => !e.skillLevelId && !String(e.skillLevelName || "").trim());
  if (unSkilled.length && (state.skill_levels || []).length) alerts.push({
    id: "missing_skill", severity: "INFO", route: "crew", actionLabel: "Assign Skill",
    title: `${unSkilled.length} active crew without Skill Level`,
    subtitle: "Assign skills to auto-fill letters & sync rates",
    affectedWorkers: unSkilled.map((e) => toAw(e, e.designation ? `Trade: ${e.designation}` : "No skill assigned"))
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

export function computeRateDelta(oldRate, newRate) {
  const prev = Math.max(0, num(oldRate));
  const next = Math.max(0, num(newRate));
  if (next <= 0) return { diff: 0, pct: 0, label: "", kind: "same" };
  if (prev <= 0) return { diff: next, pct: 100, label: `New ₹${fmtNum(next)}/d`, kind: "new" };
  const diff = next - prev;
  if (Math.abs(diff) < 0.01) return { diff: 0, pct: 0, label: "No change", kind: "same" };
  const pct = (diff / prev) * 100;
  const sign = diff > 0 ? "+" : "-";
  return {
    diff,
    pct,
    label: `${sign}₹${fmtNum(Math.abs(diff))}/d (${sign}${Math.abs(pct).toFixed(1)}%)`,
    kind: diff > 0 ? "hike" : "cut"
  };
}

export function resolveEffectiveDesignation(emp) {
  return String(emp?.designation || "").trim() || String(emp?.skillLevelName || "").trim();
}

export function detectSkillRateDrifts(employees, skillLevels, firmId = ALL_FIRMS_ID, siteLocation = ALL_SITES) {
  if (!Array.isArray(employees) || !Array.isArray(skillLevels) || !skillLevels.length) return [];
  const inFirm = (id) => firmId === ALL_FIRMS_ID || !firmId || id === firmId;
  const inSite = (s) => siteLocation === ALL_SITES || String(s || "").trim().toLowerCase() === String(siteLocation || "").trim().toLowerCase();
  const byId = new Map(skillLevels.map((s) => [s.id, s]));
  const out = [];
  for (const emp of employees) {
    if (!emp || emp.employmentStatus === "INACTIVE") continue;
    if (!inFirm(emp.firmId) || !inSite(emp.siteLocation)) continue;
    const sk = emp.skillLevelId ? byId.get(emp.skillLevelId) : findSkillLevel(skillLevels, emp.skillLevelName, emp.firmId, emp.siteLocation);
    if (!sk) continue;
    const reasons = [];
    const patch = {};
    const curA = num(emp.actualDailyRate);
    const tgtA = num(sk.actualDailyRate);
    if (tgtA > 0 && Math.abs(curA - tgtA) > 0.5) {
      reasons.push(`Actual ₹${fmtNum(curA)} → ₹${fmtNum(tgtA)}`);
      patch.actualDailyRate = tgtA;
      if (num(sk.actualOtHourlyRate) > 0) patch.actualOtHourlyRate = num(sk.actualOtHourlyRate);
    }
    const curC = num(emp.complianceDailyRate);
    const tgtC = num(sk.complianceDailyRate);
    if (tgtC > 0 && Math.abs(curC - tgtC) > 0.5) {
      reasons.push(`Comp ₹${fmtNum(curC)} → ₹${fmtNum(tgtC)}`);
      patch.complianceDailyRate = tgtC;
      if (num(sk.complianceOtHourlyRate) > 0) patch.complianceOtHourlyRate = num(sk.complianceOtHourlyRate);
    }
    if (reasons.length) {
      patch.skillLevelId = sk.id;
      patch.skillLevelName = sk.name;
      out.push({ employee: emp, skill: sk, patch, reason: `${sk.name}: ${reasons.join(" • ")}` });
    }
  }
  return out;
}

export function formatRevisionLogEntry({ mode, effectiveDate, oldSkill, newSkill, oldRate, newRate, rateBasis, refNo }) {
  const verb = mode === "PROMOTION" ? "Promoted/Hike" : mode === "REAPPOINTMENT" ? "Re-appointed" : "Appointed";
  const d = formatDisplayDate(effectiveDate || todayIso());
  const fromLbl = `${oldSkill || "—"} (₹${fmtNum(num(oldRate))}/d)`;
  const toLbl = `${newSkill || "—"} (₹${fmtNum(num(newRate))}/d ${rateBasis === "COMPLIANCE" ? "Comp" : "Actual"})`;
  return `[${d}] ${verb}: ${fromLbl} → ${toLbl}${refNo ? ` • Ref ${refNo}` : ""}`;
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
      <circle class="ring-progress" cx="${size / 2}" cy="${size / 2}" r="${r}" fill="none" stroke="${color}" stroke-width="${stroke}" stroke-linecap="round" stroke-dasharray="${c}" stroke-dashoffset="${offset}"/>
    </svg>
    <span class="ring-label" style="color:${textColor};font-size:${size >= 68 ? 14 : 10}px">${esc(txt)}</span>
  </div>`;
}

export function lastSixMonthKeys(anchorMonthKey) {
  const m = /^(\d{4})-(\d{2})$/.exec(String(anchorMonthKey || ""));
  const d = m ? new Date(Date.UTC(Number(m[1]), Number(m[2]) - 1, 1)) : new Date();
  d.setUTCDate(1);
  d.setUTCMonth(d.getUTCMonth() - 5);
  const out = [];
  for (let i = 0; i < 6; i++) {
    out.push(`${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, "0")}`);
    d.setUTCMonth(d.getUTCMonth() + 1);
  }
  return out;
}

export function validateLetterReadiness(emp, type = "OFFER") {
  const mode = String(type || "OFFER").toUpperCase();
  const missing = [];
  const digits = String(emp?.mobileNumber || "").replace(/\D/g, "");
  if (!String(emp?.fullName || "").trim()) missing.push({ key: "fullName", label: "Full Name" });
  if (!String(emp?.empCode || "").trim()) missing.push({ key: "empCode", label: "Employee Code" });
  if (!resolveEffectiveDesignation(emp)) missing.push({ key: "designation", label: "Designation / Skill" });
  if (!String(emp?.siteLocation || "").trim()) missing.push({ key: "siteLocation", label: "Contract Site" });
  if (!String(emp?.dateOfJoining || "").trim()) missing.push({ key: "dateOfJoining", label: "Date of Joining" });
  if (digits.length < 10) missing.push({ key: "mobileNumber", label: "Mobile Number" });
  if (["OFFER", "REAPPOINTMENT", "PROMOTION"].includes(mode)) {
    if (num(emp?.actualDailyRate) <= 0 && num(emp?.complianceDailyRate) <= 0) {
      missing.push({ key: "actualDailyRate", label: "Daily Wage Rate" });
    }
  } else if (mode === "EXPERIENCE") {
    if (!String(emp?.dateOfExit || "").trim()) missing.push({ key: "dateOfExit", label: "Date of Exit" });
  }
  return { ready: missing.length === 0, missing, missingCount: missing.length };
}

export function buildHrLetterRef(type, firm, emp) {
  const mode = String(type || "OFFER").toUpperCase();
  const firmCode = String(firm?.shortCode || "CB").replace(/[^a-zA-Z0-9]/g, "").toUpperCase() || "CB";
  const docCode = mode === "EXPERIENCE" ? "EXP"
    : mode === "GATE_PASS" ? "GPR"
      : mode === "REAPPOINTMENT" ? "REAPT"
        : mode === "PROMOTION" ? "PRM"
          : "APT";
  const yyyymm = todayIso().replace(/-/g, "").slice(0, 6);
  const empTok = emp?.empCode
    ? String(emp.empCode).replace(/[^a-zA-Z0-9]+/g, "_").replace(/^_|_$/g, "").slice(0, 10).toUpperCase() || "GEN"
    : "BATCH";
  return `${firmCode}/${docCode}/${yyyymm}/${empTok}`;
}

export function buildHrLetterHtml(type, firm, employees, opts = {}) {
  const mode = String(type || "OFFER").toUpperCase();
  const list = Array.isArray(employees) ? employees.filter(Boolean) : [];
  if (!list.length) return "";
  const firmName = String(firm?.companyName || list[0]?.firmName || "Manpower Contracting Firm").trim();
  const firmAddr = String(firm?.address || "Registered Office — Industrial Manpower Services").trim();
  const regLine = [
    firm?.gstNumber ? `GST: ${esc(firm.gstNumber)}` : "",
    firm?.panNumber ? `PAN: ${esc(firm.panNumber)}` : "",
    firm?.phone ? `Ph: ${esc(firm.phone)}` : "",
    firm?.email ? esc(firm.email) : ""
  ].filter(Boolean).join(" • ");
  const clientName = String(opts.clientCompanyName || "").trim();
  const customRemarks = String(opts.customRemarks || "").trim();
  const validUntil = String(opts.validUntil || "").trim();
  const dailyRateNote = String(opts.dailyRateNote || "").trim();
  const siteOverride = String(opts.siteName || "").trim();
  const issueDate = formatDisplayDate(todayIso());

  const headerHtml = (titleBadge, empForRef) => `
    <div style="background:#16324f;color:#fff;padding:18px 22px;border-bottom:4px solid #d97706;border-radius:4px 4px 0 0">
      <div style="font-size:18px;font-weight:800;letter-spacing:.3px">${esc(firmName.toUpperCase())}</div>
      <div style="font-size:11px;color:#dbeafe;margin-top:3px">${esc(firmAddr)}</div>
      ${regLine ? `<div style="font-size:10.5px;color:#bfdbfe;margin-top:3px">${regLine}</div>` : ""}
    </div>
    <div style="display:flex;justify-content:space-between;align-items:flex-end;padding:12px 0 8px;border-bottom:1px solid #cbd5e1;margin-bottom:16px">
      <div style="font-size:12px;font-weight:800;color:#16324f;letter-spacing:.4px">${esc(titleBadge.toUpperCase())}</div>
      <div style="text-align:right;font-size:10.5px;color:#475569">
        <div>Ref: <b>${esc(buildHrLetterRef(mode, firm, empForRef))}</b></div>
        <div>Date: ${esc(issueDate)}</div>
      </div>
    </div>`;

  const footerHtml = (showAcceptance = false, empName = "") => `
    <div style="margin-top:36px;padding-top:14px;border-top:1px solid #cbd5e1;display:flex;justify-content:space-between;gap:24px">
      <div>
        <div style="font-size:11px;font-weight:700;color:#16324f">For ${esc(firmName)}</div>
        <div style="margin-top:34px;border-top:1px solid #94a3b8;width:200px;padding-top:4px;font-size:10.5px;color:#475569">Authorised Signatory / Manager</div>
      </div>
      ${showAcceptance ? `<div style="text-align:right">
        <div style="font-size:11px;font-weight:700;color:#16324f">Accepted &amp; Agreed By</div>
        <div style="margin-top:34px;border-top:1px solid #94a3b8;width:200px;padding-top:4px;font-size:10.5px;color:#475569;margin-left:auto">${esc(empName || "Employee Signature & Date")}</div>
      </div>` : ""}
    </div>
    <div style="margin-top:14px;font-size:9.5px;color:#64748b">Generated via CrewBook • Official computer-generated HR record</div>`;

  const summaryTable = (rows) => `
    <table style="width:100%;border-collapse:collapse;background:#f8fafc;border:1px solid #cbd5e1;margin:14px 0">
      <tbody>${rows.map(([k, v]) => `<tr>
        <td style="padding:7px 12px;border-bottom:1px solid #e2e8f0;font-size:11px;font-weight:700;color:#475569;width:34%">${esc(k)}</td>
        <td style="padding:7px 12px;border-bottom:1px solid #e2e8f0;font-size:11.5px;color:#0f172a">${esc(v)}</td>
      </tr>`).join("")}</tbody>
    </table>`;

  if (mode === "GATE_PASS") {
    const effSite = siteOverride || list[0]?.siteLocation || "Contract Site";
    return `<div class="print-sheet" style="font-family:Arial,sans-serif;color:#0f172a;padding:12px">
      ${headerHtml("Plant Gate Pass Request", list.length === 1 ? list[0] : null)}
      <div style="font-size:12px;line-height:1.5;margin-bottom:10px">
        <div><b>To, The Safety / HR &amp; Security Department</b></div>
        <div>${esc(clientName || effSite)} — Plant Gate Office</div>
      </div>
      <div style="font-size:12px;font-weight:700;color:#16324f;margin-bottom:10px">Subject: Request for Plant Gate Pass Entry Authorization (${list.length} Worker${list.length === 1 ? "" : "s"})</div>
      <p style="font-size:11.5px;line-height:1.55">Dear Sir/Madam, kindly issue/renew plant entry gate passes for the below deployed personnel of <b>${esc(firmName)}</b> at <b>${esc(effSite)}</b> site${validUntil ? ` valid up to <b>${esc(formatDisplayDate(validUntil))}</b>` : ""}.</p>
      <table style="width:100%;border-collapse:collapse;margin-top:12px;font-size:10.5px">
        <thead><tr style="background:#f1f5f9">
          <th style="border:1px solid #cbd5e1;padding:6px;text-align:left">Sr</th>
          <th style="border:1px solid #cbd5e1;padding:6px;text-align:left">Emp Code</th>
          <th style="border:1px solid #cbd5e1;padding:6px;text-align:left">Worker Name</th>
          <th style="border:1px solid #cbd5e1;padding:6px;text-align:left">Trade</th>
          <th style="border:1px solid #cbd5e1;padding:6px;text-align:left">Aadhaar (Last 4)</th>
          <th style="border:1px solid #cbd5e1;padding:6px;text-align:left">ESIC IP</th>
        </tr></thead>
        <tbody>${list.map((emp, idx) => `<tr>
          <td style="border:1px solid #cbd5e1;padding:6px">${idx + 1}</td>
          <td style="border:1px solid #cbd5e1;padding:6px">${esc(emp.empCode || "—")}</td>
          <td style="border:1px solid #cbd5e1;padding:6px"><b>${esc(emp.fullName)}</b></td>
          <td style="border:1px solid #cbd5e1;padding:6px">${esc(emp.designation || "Worker")}</td>
          <td style="border:1px solid #cbd5e1;padding:6px">${esc(maskAadhaar(emp.aadhaarNumber || "").slice(-9) || "—")}</td>
          <td style="border:1px solid #cbd5e1;padding:6px">${esc(emp.esiNumber || "—")}</td>
        </tr>`).join("")}</tbody>
      </table>
      ${footerHtml(false)}
    </div>`;
  }

  return list.map((emp, i) => {
    const empName = String(emp.fullName || "Employee Name").trim();
    const code = String(emp.empCode || "—").trim();
    const role = resolveEffectiveDesignation(emp) || "Site Technician / Worker";
    const effSite = siteOverride || String(emp.siteLocation || "Contract Site").trim();
    const deployLabel = clientName ? `${effSite} (${clientName})` : effSite;
    const doj = formatDisplayDate(emp.dateOfJoining || todayIso());
    const pageBreak = i < list.length - 1 ? "page-break-after:always;" : "";

    if (mode === "EXPERIENCE") {
      const doe = formatDisplayDate(emp.dateOfExit || todayIso());
      const rows = [
        ["Employee Name", empName],
        ["Employee Code", code],
        ["Designation / Trade", role],
        ["Site / Client", deployLabel],
        ["Date of Joining", doj],
        ["Date of Relieving", doe],
        ...(emp.mobileNumber ? [["Contact Mobile", emp.mobileNumber]] : []),
        ...(emp.exitReason ? [["Reason for Exit", emp.exitReason]] : [])
      ];
      const conduct = customRemarks || "During his/her tenure with us, we found him/her to be punctual, hardworking, and sincere in discharging assigned duties. He/She has been relieved from his/her responsibilities upon completion of all site and exit formalities, and dues stand settled as per company records.";
      return `<div class="print-sheet" style="font-family:Arial,sans-serif;color:#0f172a;padding:12px;${pageBreak}">
        ${headerHtml("Relieving & Experience Certificate", emp)}
        <h3 style="text-align:center;color:#16324f;font-size:14px;letter-spacing:.5px;margin:18px 0">TO WHOMSOEVER IT MAY CONCERN</h3>
        <p style="font-size:12px;line-height:1.65">This is to certify that Mr./Ms. <b>${esc(empName)}</b> (Employee Code: <b>${esc(code)}</b>) was employed with <b>${esc(firmName)}</b> as <b>${esc(role)}</b> and was deployed at our <b>${esc(deployLabel)}</b> client site from <b>${esc(doj)}</b> to <b>${esc(doe)}</b>.</p>
        ${summaryTable(rows)}
        <p style="font-size:12px;line-height:1.65">${esc(conduct)}</p>
        <p style="font-size:12px;line-height:1.65">We thank <b>${esc(empName)}</b> for his/her contributions and wish him/her every success in all future endeavors.</p>
        ${footerHtml(false)}
      </div>`;
    }

    const rateBasis = String(opts.rateBasis || "ACTUAL").toUpperCase() === "COMPLIANCE" ? "COMPLIANCE" : "ACTUAL";
    const basisRate = rateBasis === "COMPLIANCE"
      ? (num(emp.complianceDailyRate) > 0 ? num(emp.complianceDailyRate) : num(emp.actualDailyRate))
      : (num(emp.actualDailyRate) > 0 ? num(emp.actualDailyRate) : num(emp.complianceDailyRate));
    const rateLabelSuffix = rateBasis === "COMPLIANCE" ? " (Compliance)" : "";
    const rateText = dailyRateNote || (
      basisRate > 0 ? `${formatInr(basisRate)} per day${rateLabelSuffix}` : "As per agreed contract rate card"
    );
    const effectiveIso = normalizeIsoDate(opts.effectiveDate || "") || normalizeIsoDate(emp.dateOfJoining || "") || todayIso();
    const effectiveDisp = formatDisplayDate(effectiveIso);
    const statutory = [
      emp.pfApplicable !== false ? "EPF" : "",
      emp.esicApplicable !== false ? "ESIC" : "",
      emp.ptrcApplicable !== false ? "PT (PTRC)" : "",
      emp.mlwfApplicable !== false ? "MLWF" : ""
    ].filter(Boolean).join(", ") || "As applicable by law";

    const isPromotion = mode === "PROMOTION";
    const isReappoint = mode === "REAPPOINTMENT";
    const prevRate = num(opts.prevDailyRate);
    const prevRole = String(opts.prevDesignation || opts.prevSkillName || "").trim();
    const delta = prevRate > 0 ? computeRateDelta(prevRate, basisRate) : null;

    const docTitle = isPromotion
      ? "Promotion & Salary Revision Letter"
      : isReappoint
        ? "Re-appointment Letter"
        : "Offer & Appointment Letter";

    const rows = [
      ...(isPromotion && prevRole ? [["Previous Role / Skill", prevRole]] : []),
      [isPromotion ? "Revised Designation / Skill" : "Designation / Trade", role],
      ["Place of Deployment", deployLabel],
      [isPromotion ? "Effective Date" : isReappoint ? "Re-appointment Date" : "Date of Joining", isPromotion || isReappoint ? effectiveDisp : doj],
      ...(isPromotion && prevRate > 0 ? [["Previous Daily Rate", `${formatInr(prevRate)} per day`]] : []),
      [isPromotion ? "Revised Daily Wage Rate" : "Daily Wage Rate", rateText],
      ...(isPromotion && delta && delta.kind !== "same" ? [["Revision Change", delta.label]] : []),
      ["Working Hours / OT", "8 hrs/day standard shift; OT paid as per approved site sheet"],
      ["Statutory Coverage", statutory]
    ];

    const introHtml = isPromotion
      ? `Dear <b>${esc(empName)}</b>,<br/>In recognition of your dedication, skills, and site performance, <b>${esc(firmName)}</b> is pleased to revise your engagement${prevRole ? ` from <b>${esc(prevRole)}</b>` : ""} to <b>${esc(role)}</b> at <b>${esc(deployLabel)}</b>, effective from <b>${esc(effectiveDisp)}</b>.`
      : isReappoint
        ? `Dear <b>${esc(empName)}</b>,<br/>We are pleased to confirm your re-appointment as <b>${esc(role)}</b> with <b>${esc(firmName)}</b> on a contractual deployment basis at <b>${esc(deployLabel)}</b>, effective from <b>${esc(effectiveDisp)}</b>.`
        : `Dear <b>${esc(empName)}</b>,<br/>We are pleased to offer you appointment as <b>${esc(role)}</b> with <b>${esc(firmName)}</b> on a contractual deployment basis at <b>${esc(deployLabel)}</b>, effective from <b>${esc(doj)}</b>.`;

    const terms = isPromotion
      ? [
        "<b>1. Effective Revision:</b> The revised designation/skill grade and daily wage rate stated above supersede all prior rate letters from the effective date onward.",
        "<b>2. Continuity of Service:</b> All other existing terms of your engagement, including site discipline, attendance rules, and statutory coverage, remain unchanged.",
        "<b>3. Attendance &amp; Payroll:</b> Revised wages apply to verified mandays and approved overtime submitted by the site supervisor via bank transfer / approved payroll mode.",
        "<b>4. Safety &amp; Responsibility:</b> You are expected to uphold plant HSE standards, wear issued PPE, and perform responsibilities aligned with your upgraded skill grade.",
        ...(customRemarks ? [`<b>5. Additional Remarks:</b> ${esc(customRemarks)}`] : [])
      ]
      : [
        "<b>1. Deployment &amp; Duration:</b> Your appointment is project-based and co-terminus with our work order/agreement at the client site. Management may transfer you to another site or client location based on operational requirements.",
        "<b>2. Attendance &amp; Payment:</b> Wages are calculated on verified mandays and approved overtime hours/days submitted by the site supervisor and disbursed via bank transfer / approved payroll mode.",
        "<b>3. Document Verification:</b> This appointment is subject to verification of original Aadhaar, PAN, Bank Passbook, and any statutory/skill certificates required by client gate security.",
        "<b>4. Safety, PPE &amp; Conduct:</b> You must wear all issued PPE (helmet, safety shoes, reflective jacket, etc.) at all times, follow plant HSE rules, and maintain discipline and punctual attendance.",
        "<b>5. Notice &amp; Exit Formalities:</b> Either party may end this engagement with 7 days' notice (or immediate termination for serious misconduct/safety breach). Issued PPE, ID badges, and gate passes must be returned upon exit for Full &amp; Final settlement.",
        ...(customRemarks ? [`<b>6. Additional Terms:</b> ${esc(customRemarks)}`] : [])
      ];

    return `<div class="print-sheet" style="font-family:Arial,sans-serif;color:#0f172a;padding:12px;${pageBreak}">
      ${headerHtml(docTitle, emp)}
      <div style="font-size:11.5px;line-height:1.5;margin-bottom:12px">
        <div>To,</div>
        <div style="font-weight:700;color:#16324f">${esc(empName)} (Emp Code: ${esc(code)})</div>
        ${emp.mobileNumber ? `<div>Mobile: ${esc(emp.mobileNumber)}</div>` : ""}
        ${emp.address ? `<div>Address: ${esc(emp.address)}</div>` : ""}
      </div>
      <div style="font-size:12px;font-weight:700;color:#16324f;margin-bottom:10px">Subject: ${esc(docTitle)} — ${esc(role)}</div>
      <p style="font-size:11.5px;line-height:1.55">${introHtml}</p>
      ${summaryTable(rows)}
      <div style="font-size:11px;font-weight:800;color:#16324f;letter-spacing:.3px;margin:12px 0 6px">${isPromotion ? "TERMS OF REVISION" : "STANDARD TERMS &amp; CONDITIONS OF APPOINTMENT"}</div>
      <div style="font-size:10.8px;line-height:1.5">${terms.map((t) => `<p style="margin:5px 0">${t}</p>`).join("")}</div>
      <p style="font-size:11.2px;margin-top:10px">Please sign the duplicate copy of this letter as token of your acceptance of the above terms.</p>
      ${footerHtml(true, empName)}
    </div>`;
  }).join("");
}

const NAME_TITLES = new Set([
  "MR", "MRS", "MS", "MISS", "SHRI", "SHREE", "SMT", "SRI", "DR", "MD", "MOHD", "MUHAMMAD", "LATE", "KU", "KUM", "ER"
]);

export function normalizePersonName(raw) {
  const cleaned = String(raw || "")
    .replace(/\u00A0/g, " ")
    .toUpperCase()
    .replace(/[^A-Z0-9\s]/g, " ")
    .replace(/\s+/g, " ")
    .trim();
  if (!cleaned) return "";
  const tokens = cleaned.split(" ").filter(Boolean);
  let i = 0;
  while (i < tokens.length && NAME_TITLES.has(tokens[i])) i++;
  const stripped = tokens.slice(i);
  return (stripped.length ? stripped : tokens).join(" ");
}

function sortedTokenKey(norm) {
  return String(norm || "").split(" ").filter(Boolean).sort().join(" ");
}

export function damerauLevenshtein(a, b) {
  const s = String(a || "");
  const t = String(b || "");
  const n = s.length;
  const m = t.length;
  if (n === 0) return m;
  if (m === 0) return n;
  const d = Array.from({ length: n + 1 }, () => new Array(m + 1).fill(0));
  for (let i = 0; i <= n; i++) d[i][0] = i;
  for (let j = 0; j <= m; j++) d[0][j] = j;
  for (let i = 1; i <= n; i++) {
    for (let j = 1; j <= m; j++) {
      const cost = s[i - 1] === t[j - 1] ? 0 : 1;
      let v = Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost);
      if (i > 1 && j > 1 && s[i - 1] === t[j - 2] && s[i - 2] === t[j - 1]) {
        v = Math.min(v, d[i - 2][j - 2] + 1);
      }
      d[i][j] = v;
    }
  }
  return d[n][m];
}

export function nameSimilarity(a, b) {
  if (!a || !b) return 0;
  if (a === b) return 1;
  const maxLen = Math.max(a.length, b.length);
  return Math.max(0, Math.min(1, 1 - damerauLevenshtein(a, b) / maxLen));
}

export function matchEmployeeFuzzy({ empCode = "", uanNumber = "", esiNumber = "", aadhaarNumber = "", fullName = "" }, candidates = []) {
  if (!Array.isArray(candidates) || !candidates.length) return null;

  const code = String(empCode || "").trim().toUpperCase();
  if (code) {
    const hits = candidates.filter((e) => String(e.empCode || "").trim().toUpperCase() === code);
    if (hits.length === 1) return { employee: hits[0], kind: "EXACT_ID", badge: "Matched", isFuzzy: false, score: 1, note: "" };
  }
  const uan = String(uanNumber || "").replace(/\D/g, "");
  if (uan.length >= 10) {
    const hits = candidates.filter((e) => String(e.uanNumber || "").replace(/\D/g, "") === uan);
    if (hits.length === 1) return { employee: hits[0], kind: "EXACT_ID", badge: "Matched", isFuzzy: false, score: 1, note: "" };
  }
  const esi = String(esiNumber || "").replace(/\D/g, "");
  if (esi.length >= 8) {
    const hits = candidates.filter((e) => String(e.esiNumber || "").replace(/\D/g, "") === esi);
    if (hits.length === 1) return { employee: hits[0], kind: "EXACT_ID", badge: "Matched", isFuzzy: false, score: 1, note: "" };
  }
  const aadhaar = String(aadhaarNumber || "").replace(/\D/g, "");
  if (aadhaar.length === 12) {
    const hits = candidates.filter((e) => String(e.aadhaarNumber || "").replace(/\D/g, "") === aadhaar);
    if (hits.length === 1) return { employee: hits[0], kind: "EXACT_ID", badge: "Matched", isFuzzy: false, score: 1, note: "" };
  }

  const queryNorm = normalizePersonName(fullName);
  if (!queryNorm) return null;
  const queryCompact = queryNorm.replace(/\s+/g, "");
  const queryTokens = queryNorm.split(" ").filter(Boolean);
  const querySorted = sortedTokenKey(queryNorm);

  const exactHits = candidates.filter((e) => normalizePersonName(e.fullName).replace(/\s+/g, "") === queryCompact);
  if (exactHits.length === 1) return { employee: exactHits[0], kind: "EXACT_NAME", badge: "Matched", isFuzzy: false, score: 1, note: "" };
  if (exactHits.length > 1) return { employee: exactHits[0], kind: "EXACT_NAME", badge: "Matched", isFuzzy: false, score: 0.99, note: "Duplicate name in list" };

  if (queryTokens.length >= 2) {
    const revHits = candidates.filter((e) => sortedTokenKey(normalizePersonName(e.fullName)) === querySorted);
    if (revHits.length === 1) {
      return { employee: revHits[0], kind: "REVERSED_NAME", badge: "Matched (order)", isFuzzy: true, score: 0.96, note: `~order matched "${String(fullName).trim()}"` };
    }
    const subHits = candidates.filter((e) => {
      const empTokens = normalizePersonName(e.fullName).split(" ").filter(Boolean);
      if (empTokens.length < 2) return false;
      const shorter = queryTokens.length <= empTokens.length ? queryTokens : empTokens;
      const longer = queryTokens.length <= empTokens.length ? empTokens : queryTokens;
      return shorter[0] === longer[0] && shorter.every((st) => longer.some((lt) => lt === st || (st.length === 1 && lt.startsWith(st))));
    });
    if (subHits.length === 1) {
      return { employee: subHits[0], kind: "TOKEN_SUBSET", badge: "Matched (partial)", isFuzzy: true, score: 0.90, note: `~matched "${String(fullName).trim()}"` };
    }
  }

  const scored = [];
  for (const e of candidates) {
    const candNorm = normalizePersonName(e.fullName);
    if (!candNorm) continue;
    const candCompact = candNorm.replace(/\s+/g, "");
    const candSorted = sortedTokenKey(candNorm).replace(/\s+/g, "");
    const qSortedCompact = querySorted.replace(/\s+/g, "");
    const sim = Math.max(nameSimilarity(queryCompact, candCompact), nameSimilarity(qSortedCompact, candSorted));
    const dist = Math.min(damerauLevenshtein(queryCompact, candCompact), damerauLevenshtein(qSortedCompact, candSorted));
    const minLen = Math.min(queryCompact.length, candCompact.length);
    const maxDist = minLen <= 4 ? 1 : minLen <= 8 ? 2 : 3;
    if (dist <= maxDist && sim >= 0.76) scored.push({ employee: e, score: sim });
  }
  scored.sort((a, b) => b.score - a.score);
  const best = scored[0];
  if (!best) return null;
  const runnerUp = scored[1];
  if (runnerUp && (best.score - runnerUp.score) < 0.06 && best.score < 0.92) return null;
  return {
    employee: best.employee,
    kind: "FUZZY_TYPO",
    badge: "Typo match",
    isFuzzy: true,
    score: best.score,
    note: `~typo matched "${String(fullName).trim()}" (${Math.round(best.score * 100)}%)`
  };
}

