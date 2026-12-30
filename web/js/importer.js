// Unified All-in-One Data Importer & Template Exporter (Multi-tab XLSX / CSV)
// Features: Firm + Site + Month safety lock, blank-cell preservation, cross-site warnings, batch Firestore sync
import {
  ALL_FIRMS_ID, ALL_SITES, esc, num, fmtNum, todayIso, monthLabel,
  sitesForFirm, exportWorkbookXlsx, readSpreadsheetWorkbook, firmShort, normalizeFirmId,
  normalizeIsoDate, findSkillLevel, canonicalSiteName, generateNextEmpCodeForFirm
} from "./engines.js";

const EMP_HEADERS = [
  "Emp Code", "Full Name", "Firm", "Site", "Skill Level", "Designation", "Department",
  "Status", "Gender", "Date of Joining", "Date of Birth", "Father / Spouse Name",
  "Blood Group", "Mobile", "Emergency Contact", "Aadhaar Number", "PAN Number",
  "UAN Number", "ESIC Number", "Bank Name", "Bank Account Number", "IFSC Code",
  "Address", "Actual Daily Rate", "Actual OT Hourly Rate",
  "Compliance Daily Rate", "Compliance OT Hourly Rate",
  "PF Applicable", "ESIC Applicable", "PTRC Applicable", "MLWF Applicable", "Notes"
];

const ACTUAL_RATE_HEADERS = [
  "Emp Code", "Full Name", "Site", "Skill Level",
  "Actual Daily Rate", "Actual OT Hourly Rate", "Notes"
];

const COMP_RATE_HEADERS = [
  "Emp Code", "Full Name", "Site", "Skill Level",
  "Compliance Daily Rate", "Compliance OT Hourly Rate", "Notes"
];

const MANDAY_HEADERS = [
  "Emp Code", "Full Name", "Site", "Present Days", "OT Days", "OT Hours",
  "Actual Advance Deduction", "Actual Other Deduction",
  "Compliance Advance Deduction", "Compliance Other Deduction", "Remarks"
];

const ADV_HEADERS = [
  "Emp Code", "Full Name", "Site", "Date (YYYY-MM-DD)",
  "Type (ADVANCE/RECOVERY)", "Amount", "Payment Mode", "Note"
];

const BANK_HEADERS = [
  "Emp Code", "Full Name", "Site", "Bank Name", "Bank Account Number",
  "IFSC Code", "PAN Number", "UAN Number", "ESIC Number", "Aadhaar Number"
];

const normKey = (k) => String(k || "").toLowerCase().replace(/[^a-z0-9]/g, "");
const hasValue = (v) => v !== undefined && v !== null && String(v).trim() !== "";
const strVal = (v) => String(v ?? "").trim();

const parseBool = (v) => {
  const s = strVal(v).toLowerCase();
  if (["yes", "y", "true", "1", "applicable"].includes(s)) return true;
  if (["no", "n", "false", "0", "na", "n/a"].includes(s)) return false;
  return undefined;
};

const parseNum = (v) => {
  if (!hasValue(v)) return undefined;
  const cleaned = String(v).replace(/[₹,\s]/g, "");
  const n = Number(cleaned);
  return Number.isFinite(n) ? n : undefined;
};

const normalizeDate = (v) => normalizeIsoDate(strVal(v));

const rowGetter = (rawRow) => {
  const map = {};
  for (const [k, v] of Object.entries(rawRow || {})) {
    map[normKey(k)] = v;
  }
  return (...aliases) => {
    for (const a of aliases) {
      const val = map[normKey(a)];
      if (hasValue(val)) return val;
    }
    return "";
  };
};

const detectSheetKind = (sheetName, headers) => {
  const sn = normKey(sheetName);
  const hn = new Set((headers || []).map(normKey));
  if (sn.includes("compliance") && sn.includes("rate")) return "COMPLIANCE_RATES";
  if (sn.includes("comp") && sn.includes("rate")) return "COMPLIANCE_RATES";
  if (sn.includes("actual") && sn.includes("rate")) return "ACTUAL_RATES";
  if (sn.includes("rate")) {
    const hasComp = hn.has("compliancedailyrate") || hn.has("comprate");
    const hasActual = hn.has("actualdailyrate") || hn.has("actualrate");
    if (hasComp && !hasActual) return "COMPLIANCE_RATES";
    return "ACTUAL_RATES";
  }
  if (sn.includes("manday") || sn.includes("attendance") || sn.includes("ot")) return "MANDAYS";
  if (sn.includes("advance")) return "ADVANCES";
  if (sn.includes("bank") || sn.includes("neft")) return "BANK";
  if (sn.includes("employee") || sn.includes("detail") || sn.includes("roster")) return "EMPLOYEES";

  if (hn.has("presentdays") || hn.has("mandays") || hn.has("otdays")) return "MANDAYS";
  if (hn.has("amount") && (hn.has("type") || hn.has("typeadvancerecovery") || hn.has("paymentmode"))) return "ADVANCES";
  if (hn.has("compliancedailyrate") && !hn.has("actualdailyrate") && !hn.has("designation")) return "COMPLIANCE_RATES";
  if ((hn.has("actualdailyrate") || hn.has("skilllevel")) && !hn.has("designation") && !hn.has("dateofjoining")) return "ACTUAL_RATES";
  if (hn.has("bankaccountnumber") && !hn.has("actualdailyrate") && !hn.has("dateofjoining")) return "BANK";
  return "EMPLOYEES";
};

function buildSheetExportData(kind, crew, attMap, firmName, prefill) {
  const yesNo = (b) => b === false ? "No" : "Yes";
  if (kind === "EMPLOYEES") {
    const rows = [EMP_HEADERS];
    if (prefill) {
      for (const e of crew) {
        rows.push([
          e.empCode || "", e.fullName || "", e.firmName || firmName, e.siteLocation || "", e.skillLevelName || "",
          e.designation || "", e.department || "", e.employmentStatus || "ACTIVE",
          e.gender || "", normalizeIsoDate(e.dateOfJoining || ""), normalizeIsoDate(e.dateOfBirth || ""),
          e.fatherOrSpouseName || "", e.bloodGroup || "", e.mobileNumber || "",
          e.emergencyContact || "", e.aadhaarNumber || "", e.panNumber || "",
          e.uanNumber || "", e.esiNumber || "", e.bankName || "",
          e.bankAccountNumber || "", e.ifscCode || "", e.address || "",
          num(e.actualDailyRate) || "", num(e.actualOtHourlyRate) || "",
          num(e.complianceDailyRate) || "", num(e.complianceOtHourlyRate) || "",
          yesNo(e.pfApplicable), yesNo(e.esicApplicable),
          yesNo(e.ptrcApplicable), yesNo(e.mlwfApplicable), e.notes || ""
        ]);
      }
    }
    return { name: "Employee Details", rows, widths: EMP_HEADERS.map(() => 18) };
  }
  if (kind === "ACTUAL_RATES") {
    const rows = [ACTUAL_RATE_HEADERS];
    if (prefill) {
      for (const e of crew) {
        rows.push([
          e.empCode || "", e.fullName || "", e.siteLocation || "", e.skillLevelName || "",
          num(e.actualDailyRate) || "", num(e.actualOtHourlyRate) || "", ""
        ]);
      }
    }
    return { name: "Actual Rates", rows, widths: [12, 24, 16, 16, 18, 20, 22] };
  }
  if (kind === "COMPLIANCE_RATES") {
    const rows = [COMP_RATE_HEADERS];
    if (prefill) {
      for (const e of crew) {
        rows.push([
          e.empCode || "", e.fullName || "", e.siteLocation || "", e.skillLevelName || "",
          num(e.complianceDailyRate) || "", num(e.complianceOtHourlyRate) || "", ""
        ]);
      }
    }
    return { name: "Compliance Rates", rows, widths: [12, 24, 16, 16, 20, 22, 22] };
  }
  if (kind === "MANDAYS") {
    const rows = [MANDAY_HEADERS];
    if (prefill) {
      for (const e of crew) {
        const a = attMap[e.id] || {};
        rows.push([
          e.empCode || "", e.fullName || "", e.siteLocation || "",
          num(a.presentDays) || "", num(a.otDays) || "", num(a.otHours) || "",
          num(a.actualAdvance) || "", num(a.actualOtherDeduction) || "",
          num(a.complianceAdvance) || "", num(a.complianceOtherDeduction) || "", a.remarks || ""
        ]);
      }
    }
    return { name: "Mandays & OT", rows, widths: [12, 24, 16, 12, 10, 10, 16, 16, 18, 18, 22] };
  }
  if (kind === "ADVANCES") {
    const rows = [ADV_HEADERS];
    if (prefill) {
      for (const e of crew) {
        rows.push([e.empCode || "", e.fullName || "", e.siteLocation || "", todayIso(), "ADVANCE", "", "Cash", ""]);
      }
    }
    return { name: "Advances", rows, widths: [12, 24, 16, 15, 16, 12, 14, 24] };
  }
  // BANK
  const rows = [BANK_HEADERS];
  if (prefill) {
    for (const e of crew) {
      rows.push([
        e.empCode || "", e.fullName || "", e.siteLocation || "",
        e.bankName || "", e.bankAccountNumber || "", e.ifscCode || "",
        e.panNumber || "", e.uanNumber || "", e.esiNumber || "", e.aadhaarNumber || ""
      ]);
    }
  }
  return { name: "Bank Details", rows, widths: [12, 24, 16, 20, 22, 14, 14, 16, 16, 18] };
}

function buildMatcher(employees) {
  const byCode = new Map();
  const byUan = new Map();
  const byEsic = new Map();
  const byAadhaar = new Map();
  const byName = new Map();
  for (const e of employees) {
    const c = strVal(e.empCode).toUpperCase();
    if (c) byCode.set(c, e);
    const u = strVal(e.uanNumber).replace(/\D/g, "");
    if (u.length >= 10) byUan.set(u, e);
    const es = strVal(e.esiNumber).replace(/\D/g, "");
    if (es.length >= 8) byEsic.set(es, e);
    const aa = strVal(e.aadhaarNumber).replace(/\D/g, "");
    if (aa.length === 12) byAadhaar.set(aa, e);
    const nm = strVal(e.fullName).toLowerCase().replace(/\s+/g, " ");
    if (nm) byName.set(nm, e);
  }
  return (get) => {
    const code = strVal(get("Emp Code", "EmpCode", "Code")).toUpperCase();
    if (code && byCode.has(code)) return byCode.get(code);
    const uan = strVal(get("UAN Number", "UAN", "UAN No")).replace(/\D/g, "");
    if (uan && byUan.has(uan)) return byUan.get(uan);
    const esic = strVal(get("ESIC Number", "ESIC", "ESI Number", "ESIC IP", "IP Number")).replace(/\D/g, "");
    if (esic && byEsic.has(esic)) return byEsic.get(esic);
    const aa = strVal(get("Aadhaar Number", "Aadhaar", "Aadhar", "Aadhar No")).replace(/\D/g, "");
    if (aa && byAadhaar.has(aa)) return byAadhaar.get(aa);
    const nm = strVal(get("Full Name", "Name", "Employee Name", "Worker Name")).toLowerCase().replace(/\s+/g, " ");
    if (nm && byName.has(nm)) return byName.get(nm);
    return null;
  };
}

export function renderAllInOneImporter(el, ctx, initialTab = "") {
  const firms = ctx.firms();
  const focusTab = String(initialTab || "").toUpperCase();
  let expFirmId = ctx.firmId === ALL_FIRMS_ID ? firms[0].id : ctx.firmId;
  let expSite = ctx.site;
  let expPrefill = true;

  let impFirmId = ctx.firmId === ALL_FIRMS_ID ? firms[0].id : ctx.firmId;
  let impSiteMode = ctx.site === ALL_SITES ? "__ROW__" : ctx.site;
  let impMonth = ctx.month;
  let confirmSafety = false;
  let parsedPlan = []; // array of tab groups { kind, name, items[] }
  let uploadedFileName = "";
  let importing = false;

  const getCrewFor = (fid, st) => ctx.state.employees
    .filter((e) => e.employmentStatus !== "INACTIVE" && e.firmId === fid && (st === ALL_SITES || String(e.siteLocation || "").trim().toLowerCase() === String(st).trim().toLowerCase()))
    .sort((a, b) => String(a.siteLocation || "").localeCompare(String(b.siteLocation || "")) || String(a.fullName || "").localeCompare(String(b.fullName || "")));

  const analyzeFile = async (file) => {
    uploadedFileName = file.name;
    const sheets = await readSpreadsheetWorkbook(file);
    const targetFirm = firms.find((f) => f.id === impFirmId) || firms[0];
    const matchEmp = buildMatcher(ctx.state.employees);
    const plan = [];

    for (const sheet of sheets) {
      if (!sheet.rows.length) continue;
      const kind = detectSheetKind(sheet.name, sheet.headers);
      const items = [];

      for (let i = 0; i < sheet.rows.length; i++) {
        const raw = sheet.rows[i];
        const get = rowGetter(raw);
        const emp = matchEmp(get);
        const rowName = strVal(get("Full Name", "Name", "Employee Name", "Worker Name"));
        const rowCode = strVal(get("Emp Code", "EmpCode", "Code"));
        const rowSite = strVal(get("Site", "Site Location", "Contract Site"));
        if (!emp && !rowName && !rowCode) continue; // skip completely blank row

        const crossFirm = emp && emp.firmId !== targetFirm.id;
        const lockedSite = impSiteMode !== "__ROW__" ? impSiteMode : "";
        const crossSite = emp && lockedSite && String(emp.siteLocation || "").trim().toLowerCase() !== lockedSite.trim().toLowerCase();

        if (kind === "EMPLOYEES" || kind === "ACTUAL_RATES" || kind === "COMPLIANCE_RATES" || kind === "BANK") {
          const patch = {};
          const skillLevels = ctx.state.skill_levels || [];
          const setStr = (field, ...aliases) => {
            const v = strVal(get(...aliases));
            if (v) patch[field] = v;
          };
          const setNum = (field, ...aliases) => {
            const v = parseNum(get(...aliases));
            if (v !== undefined) patch[field] = v;
          };
          const setBool = (field, ...aliases) => {
            const v = parseBool(get(...aliases));
            if (v !== undefined) patch[field] = v;
          };

          const rawSkill = strVal(get("Skill Level", "Skill", "Skill Tier", "Category", "Grade"));
          const siteForSkill = canonicalSiteName(lockedSite || rowSite || emp?.siteLocation || "");
          const matchedSkill = rawSkill ? findSkillLevel(skillLevels, rawSkill, targetFirm.id, siteForSkill) : null;
          let skillWarn = "";
          if (kind === "EMPLOYEES" || kind === "ACTUAL_RATES" || kind === "COMPLIANCE_RATES") {
            if (matchedSkill) {
              patch.skillLevelId = matchedSkill.id;
              patch.skillLevelName = matchedSkill.name;
            } else if (rawSkill) {
              skillWarn = `⚠ Unknown skill "${rawSkill}" ignored`;
            }
          }

          if (kind === "EMPLOYEES") {
            setStr("empCode", "Emp Code", "EmpCode", "Code");
            setStr("fullName", "Full Name", "Name", "Employee Name");
            setStr("designation", "Designation", "Role", "Trade");
            setStr("department", "Department", "Dept");
            const st = strVal(get("Status", "Employment Status")).toUpperCase();
            if (["ACTIVE", "ON_LEAVE", "INACTIVE"].includes(st)) patch.employmentStatus = st;
            setStr("gender", "Gender", "Sex");
            const doj = normalizeDate(get("Date of Joining", "DOJ", "Joining Date"));
            if (doj) patch.dateOfJoining = doj;
            const dob = normalizeDate(get("Date of Birth", "DOB", "Birth Date"));
            if (dob) patch.dateOfBirth = dob;
            setStr("fatherOrSpouseName", "Father / Spouse Name", "Father Name", "Spouse Name", "Father/Spouse");
            setStr("bloodGroup", "Blood Group");
            setStr("mobileNumber", "Mobile", "Mobile Number", "Phone");
            setStr("emergencyContact", "Emergency Contact", "Emergency Phone");
            setStr("address", "Address");
            setStr("notes", "Notes", "Remarks");
            setBool("pfApplicable", "PF Applicable", "PF");
            setBool("esicApplicable", "ESIC Applicable", "ESIC Eligible");
            setBool("ptrcApplicable", "PTRC Applicable", "PT Applicable");
            setBool("mlwfApplicable", "MLWF Applicable", "MLWF");
          }

          if (kind === "EMPLOYEES" || kind === "BANK") {
            setStr("aadhaarNumber", "Aadhaar Number", "Aadhaar", "Aadhar", "Aadhar No");
            const pan = strVal(get("PAN Number", "PAN", "PAN No")).toUpperCase();
            if (pan) patch.panNumber = pan;
            setStr("uanNumber", "UAN Number", "UAN", "UAN No", "PF UAN");
            setStr("esiNumber", "ESIC Number", "ESIC", "ESI Number", "ESIC IP", "IP Number");
            setStr("bankName", "Bank Name", "Bank");
            setStr("bankAccountNumber", "Bank Account Number", "Account Number", "Account No", "Bank Account");
            const ifsc = strVal(get("IFSC Code", "IFSC")).toUpperCase();
            if (ifsc) patch.ifscCode = ifsc;
          }

          if (kind === "EMPLOYEES" || kind === "ACTUAL_RATES") {
            setNum("actualDailyRate", "Actual Daily Rate", "ActualDailyRate", "Actual Rate", "Daily Rate");
            setNum("actualOtHourlyRate", "Actual OT Hourly Rate", "ActualOtHourlyRate", "Actual OT Rate", "OT Hourly Rate");
            // Auto-fill blank Actual rates from matched Skill Level while honoring explicit custom rates
            if (matchedSkill) {
              if (patch.actualDailyRate === undefined && num(matchedSkill.actualDailyRate) > 0) patch.actualDailyRate = num(matchedSkill.actualDailyRate);
              if (patch.actualOtHourlyRate === undefined && num(matchedSkill.actualOtHourlyRate) > 0) patch.actualOtHourlyRate = num(matchedSkill.actualOtHourlyRate);
            }
          }

          if (kind === "EMPLOYEES" || kind === "COMPLIANCE_RATES" || kind === "ACTUAL_RATES") {
            if (kind === "EMPLOYEES" || kind === "COMPLIANCE_RATES" || parseNum(get("Compliance Daily Rate", "ComplianceDailyRate", "Comp Rate")) !== undefined) {
              setNum("complianceDailyRate", "Compliance Daily Rate", "ComplianceDailyRate", "Comp Rate", "Daily Rate");
            }
            if (kind === "EMPLOYEES" || kind === "COMPLIANCE_RATES" || parseNum(get("Compliance OT Hourly Rate", "ComplianceOtHourlyRate", "Comp OT Rate")) !== undefined) {
              setNum("complianceOtHourlyRate", "Compliance OT Hourly Rate", "ComplianceOtHourlyRate", "Comp OT Rate", "OT Hourly Rate");
            }
            // Auto-fill blank Compliance rates from matched Skill Level when importing Employees or Compliance Rates
            if ((kind === "EMPLOYEES" || kind === "COMPLIANCE_RATES") && matchedSkill) {
              if (patch.complianceDailyRate === undefined && num(matchedSkill.complianceDailyRate) > 0) patch.complianceDailyRate = num(matchedSkill.complianceDailyRate);
              if (patch.complianceOtHourlyRate === undefined && num(matchedSkill.complianceOtHourlyRate) > 0) patch.complianceOtHourlyRate = num(matchedSkill.complianceOtHourlyRate);
            }
          }

          if (emp) {
            // Strictly skip unchanged values (numeric, boolean, string) and blank cells
            const boolFields = new Set(["pfApplicable", "esicApplicable", "ptrcApplicable", "mlwfApplicable"]);
            const numFields = new Set(["actualDailyRate", "actualOtHourlyRate", "complianceDailyRate", "complianceOtHourlyRate"]);
            const diff = {};
            for (const [k, v] of Object.entries(patch)) {
              const cur = emp[k];
              if (numFields.has(k)) {
                if (Math.abs(num(cur) - num(v)) > 0.001) diff[k] = v;
              } else if (boolFields.has(k)) {
                const curBool = cur !== false;
                if (Boolean(v) !== curBool) diff[k] = Boolean(v);
              } else if (k === "siteLocation") {
                const cv = canonicalSiteName(cur || "");
                const nv = canonicalSiteName(v || "");
                if (cv !== nv) diff[k] = nv;
              } else if (String(cur ?? "").trim() !== String(v ?? "").trim()) {
                diff[k] = v;
              }
            }
            const fieldCount = Object.keys(diff).length;
            const detailBase = fieldCount > 0
              ? Object.keys(diff).slice(0, 5).join(", ") + (fieldCount > 5 ? ` +${fieldCount - 5} more` : "")
              : "No changes (blank or identical)";
            items.push({
              selected: fieldCount > 0 && !crossFirm && !crossSite,
              status: crossFirm ? "CROSS_FIRM" : crossSite ? "CROSS_SITE" : fieldCount > 0 ? "UPDATE" : "SKIP",
              label: emp.fullName,
              sub: `${emp.empCode || "—"} • ${emp.siteLocation || "—"}`,
              detail: skillWarn ? `${detailBase} • ${skillWarn}` : detailBase,
              collection: "employees",
              docId: emp.id,
              payload: diff,
              emp
            });
          } else if (kind === "EMPLOYEES" && rowName) {
            const siteVal = canonicalSiteName(lockedSite || rowSite || "");
            if (!patch.empCode) {
              const virtualList = [...ctx.state.employees, ...plan.flatMap((p) => p.items.filter((x) => x.status === "NEW" && x.collection === "employees" && x.payload).map((x) => x.payload)), ...items.filter((x) => x.status === "NEW" && x.payload).map((x) => x.payload)];
              patch.empCode = generateNextEmpCodeForFirm(virtualList, targetFirm.id, targetFirm.shortCode, targetFirm.companyName);
            }
            const newDetail = `New worker in ${firmShort(targetFirm)} (${Object.keys(patch).length} filled fields)`;
            items.push({
              selected: true,
              status: "NEW",
              label: rowName,
              sub: `${patch.empCode || "New Code"} • ${siteVal || "No Site"}`,
              detail: skillWarn ? `${newDetail} • ${skillWarn}` : newDetail,
              collection: "employees",
              docId: `emp_${Date.now()}_${i}`,
              payload: {
                firmId: targetFirm.id,
                firmName: targetFirm.companyName,
                siteLocation: siteVal,
                employmentStatus: patch.employmentStatus || "ACTIVE",
                pfApplicable: patch.pfApplicable !== false,
                esicApplicable: patch.esicApplicable !== false,
                ptrcApplicable: patch.ptrcApplicable !== false,
                mlwfApplicable: patch.mlwfApplicable !== false,
                ...patch
              }
            });
          } else {
            items.push({
              selected: false,
              status: "SKIP",
              label: rowName || rowCode || `Row ${i + 2}`,
              sub: rowSite || "Unmatched",
              detail: "No matching worker found (upload Employee Details first)",
              collection: "employees",
              docId: null,
              payload: null
            });
          }
        } else if (kind === "MANDAYS") {
          if (!emp) {
            items.push({ selected: false, status: "SKIP", label: rowName || rowCode || `Row ${i + 2}`, sub: rowSite || "Unmatched", detail: "Worker not found in directory", collection: "attendance_entries", docId: null, payload: null });
            continue;
          }
          const firmCfg = (ctx.state.deduction_configs || []).find((c) => c.firmId === emp.firmId && num(c.hoursPerDay) > 0)
            || (ctx.state.deduction_configs || []).find((c) => num(c.hoursPerDay) > 0);
          const hoursPerDay = Math.min(24, Math.max(1, num(firmCfg?.hoursPerDay, 8)));
          const patch = {
            firmId: normalizeFirmId(emp.firmId, emp.firmName),
            firmName: emp.firmName || targetFirm.companyName,
            siteLocation: canonicalSiteName(emp.siteLocation || lockedSite || rowSite),
            employeeId: emp.id,
            employeeName: emp.fullName,
            empCode: emp.empCode || "",
            monthYear: impMonth
          };
          let changed = 0;
          const pd = parseNum(get("Present Days", "PresentDays", "Mandays", "Days"));
          if (pd !== undefined) { patch.presentDays = Math.min(31, Math.max(0, pd)); changed++; }
          const od = parseNum(get("OT Days", "OtDays", "OT"));
          if (od !== undefined) { patch.otDays = Math.min(31, Math.max(0, od)); changed++; }
          const oh = parseNum(get("OT Hours", "OtHours"));
          if (oh !== undefined) { patch.otHours = Math.max(0, oh); changed++; }
          else if (od !== undefined) { patch.otHours = Math.round(patch.otDays * hoursPerDay * 100) / 100; }
          const aAdv = parseNum(get("Actual Advance Deduction", "ActualAdvance", "Advance"));
          if (aAdv !== undefined) { patch.actualAdvance = Math.max(0, aAdv); changed++; }
          const aOth = parseNum(get("Actual Other Deduction", "ActualOtherDeduction"));
          if (aOth !== undefined) { patch.actualOtherDeduction = Math.max(0, aOth); changed++; }
          const cAdv = parseNum(get("Compliance Advance Deduction", "ComplianceAdvance"));
          if (cAdv !== undefined) { patch.complianceAdvance = Math.max(0, cAdv); changed++; }
          const cOth = parseNum(get("Compliance Other Deduction", "ComplianceOtherDeduction"));
          if (cOth !== undefined) { patch.complianceOtherDeduction = Math.max(0, cOth); changed++; }
          const rem = strVal(get("Remarks", "Note", "Notes"));
          if (rem) { patch.remarks = rem; changed++; }

          items.push({
            selected: changed > 0 && !crossFirm && !crossSite,
            status: crossFirm ? "CROSS_FIRM" : crossSite ? "CROSS_SITE" : changed > 0 ? "UPDATE" : "SKIP",
            label: emp.fullName,
            sub: `${emp.empCode || "—"} • ${emp.siteLocation || "—"} • ${impMonth}`,
            detail: changed > 0
              ? `Days: ${patch.presentDays ?? "—"} • OT: ${patch.otDays ?? "—"}d / ${patch.otHours ?? "—"}h`
              : "All attendance columns blank",
            collection: "attendance_entries",
            docId: `${impMonth}_${emp.id}`,
            payload: patch
          });
        } else if (kind === "ADVANCES") {
          const amt = parseNum(get("Amount", "Advance Amount", "Amt"));
          if (!emp || !amt || amt <= 0) {
            items.push({ selected: false, status: "SKIP", label: rowName || rowCode || `Row ${i + 2}`, sub: rowSite || "", detail: !emp ? "Worker not found" : "Blank or ₹0 amount — skipped", collection: "advances", docId: null, payload: null });
            continue;
          }
          const dt = normalizeDate(get("Date (YYYY-MM-DD)", "Date", "Entry Date")) || todayIso();
          const advMonth = /^\d{4}-\d{2}/.test(dt) ? dt.slice(0, 7) : impMonth;
          const typRaw = strVal(get("Type (ADVANCE/RECOVERY)", "Type")).toUpperCase();
          const typ = typRaw.includes("REC") ? "RECOVERY" : "ADVANCE";
          const mode = strVal(get("Payment Mode", "Mode")) || "Cash";
          const note = strVal(get("Note", "Remarks")) || "Bulk Import";
          items.push({
            selected: !crossFirm && !crossSite,
            status: crossFirm ? "CROSS_FIRM" : crossSite ? "CROSS_SITE" : "NEW",
            label: emp.fullName,
            sub: `${emp.siteLocation || "—"} • ${dt}`,
            detail: `${typ} ₹${Math.round(amt)} via ${mode}${note ? ` • ${note}` : ""}`,
            collection: "advances",
            docId: `adv_${Date.now()}_${i}`,
            payload: {
              employeeId: emp.id, employeeName: emp.fullName,
              firmId: normalizeFirmId(emp.firmId, emp.firmName),
              siteLocation: canonicalSiteName(emp.siteLocation || lockedSite || rowSite),
              monthYear: advMonth, entryDate: dt,
              type: typ, amount: amt, paymentMode: mode, sourceSlipId: "", note
            }
          });
        }
      }

      if (items.length) plan.push({ kind, name: sheet.name, items });
    }

    parsedPlan = plan;
    confirmSafety = false;
    draw();
  };

  const draw = () => {
    const expFirm = firms.find((f) => f.id === expFirmId) || firms[0];
    const expSites = sitesForFirm(expFirm, ctx.state.employees);
    const impFirm = firms.find((f) => f.id === impFirmId) || firms[0];
    const impSites = sitesForFirm(impFirm, ctx.state.employees);
    const expCrew = getCrewFor(expFirmId, expSite);
    const totalSelected = parsedPlan.reduce((s, g) => s + g.items.filter((x) => x.selected).length, 0);
    const warnCount = parsedPlan.reduce((s, g) => s + g.items.filter((x) => x.status === "CROSS_SITE" || x.status === "CROSS_FIRM").length, 0);

    el.innerHTML = `
      <div class="hero-card">
        <div>
          <div class="small" style="opacity:.82">CENTRAL DATA HUB • ZERO ACCIDENTAL OVERWRITES</div>
          <div style="font-size:24px;font-weight:800;margin-top:4px">All-in-One Data Importer</div>
          <div class="small" style="opacity:.86;margin-top:4px">Export one 6-tab Excel workbook (Employee Details, Actual Rates, Compliance Rates, Mandays &amp; OT, Advances, Bank Details). Blank rates auto-fill from each worker's Skill Level; custom rates are always honored.</div>
        </div>
        <div class="pill ok" style="background:rgba(255,255,255,0.16);color:#fff">Skill-aware • Skips blanks</div>
      </div>

      <div class="grid-2">
        <div class="card">
          <div class="card-header"><h3 class="card-title">1. Export Template Workbook</h3><span class="pill info">${expCrew.length} crew</span></div>
          <div class="form-grid" style="margin-bottom:12px">
            <div class="field"><label>Firm</label><select id="imp-exp-firm">${firms.map((f) => `<option value="${esc(f.id)}" ${f.id === expFirmId ? "selected" : ""}>${esc(f.companyName)}</option>`).join("")}</select></div>
            <div class="field"><label>Site</label><select id="imp-exp-site"><option value="${ALL_SITES}">All Sites</option>${expSites.map((s) => `<option value="${esc(s)}" ${s === expSite ? "selected" : ""}>${esc(s)}</option>`).join("")}</select></div>
          </div>
          <div class="row" style="margin-bottom:12px">
            <button type="button" class="chip ${expPrefill ? "active" : ""}" id="exp-mode-prefill">Pre-filled with Current Crew</button>
            <button type="button" class="chip ${!expPrefill ? "active" : ""}" id="exp-mode-blank">Blank Template</button>
          </div>
          <button type="button" class="btn btn-primary btn-lg" id="btn-export-all">Export All-in-One Excel (6 Tabs)</button>
          <div class="small muted" style="margin:12px 0 6px;font-weight:600">${focusTab ? `Quick focus: ${esc(focusTab.replace("_", " "))} — or download any tab:` : "Or download a single tab:"}</div>
          <div class="row">
            ${[["EMPLOYEES", "Employees"], ["ACTUAL_RATES", "Actual Rates"], ["COMPLIANCE_RATES", "Comp. Rates"], ["MANDAYS", "Mandays & OT"], ["ADVANCES", "Advances"], ["BANK", "Bank Details"]].map(([k, l]) =>
              `<button type="button" class="btn btn-sm ${focusTab === k ? "btn-primary" : ""}" data-exp-single="${k}">${l}</button>`
            ).join("")}
          </div>
        </div>

        <div class="card">
          <div class="card-header"><h3 class="card-title">2. Safety-Locked Upload</h3><span class="pill warn">Re-confirm scope</span></div>
          <div class="form-grid" style="margin-bottom:12px">
            <div class="field"><label>Target Firm *</label><select id="imp-target-firm">${firms.map((f) => `<option value="${esc(f.id)}" ${f.id === impFirmId ? "selected" : ""}>${esc(f.companyName)}</option>`).join("")}</select></div>
            <div class="field"><label>Target Site *</label><select id="imp-target-site"><option value="__ROW__" ${impSiteMode === "__ROW__" ? "selected" : ""}>Use each row's Site</option>${impSites.map((s) => `<option value="${esc(s)}" ${s === impSiteMode ? "selected" : ""}>Lock to: ${esc(s)}</option>`).join("")}</select></div>
            <div class="field full"><label>Target Month (for Mandays &amp; OT)</label><input id="imp-target-month" type="month" class="input mono" value="${esc(impMonth)}" /></div>
          </div>
          <label class="btn btn-primary btn-lg" style="margin:0;cursor:pointer">
            Upload Excel (.xlsx / .xls) or CSV
            <input id="imp-file-input" type="file" accept=".xlsx,.xls,.csv" hidden />
          </label>
          <div class="small muted" style="margin-top:8px">
            ${uploadedFileName ? `Loaded: <strong class="mono">${esc(uploadedFileName)}</strong>` : "Supports multi-tab workbooks or any single CSV file. Matches by Emp Code → UAN → ESIC → Aadhaar → Name."}
          </div>
        </div>
      </div>

      ${parsedPlan.length ? `
        <div class="card">
          <div class="row-between" style="margin-bottom:10px">
            <div>
              <h3 class="card-title">3. Review Changes (${totalSelected} selected to sync)</h3>
              <div class="small muted">Target: <strong>${esc(impFirm.companyName)}</strong> • <strong>${impSiteMode === "__ROW__" ? "Row Sites" : impSiteMode}</strong> • <strong>${esc(monthLabel(impMonth))}</strong>${warnCount ? ` • <span style="color:var(--danger)">${warnCount} cross-firm/site warning(s) unchecked</span>` : ""}</div>
            </div>
            <button type="button" class="btn btn-sm" id="imp-clear">Clear Preview</button>
          </div>
          <label class="row small" style="padding:10px 12px;background:var(--warn-soft);border-radius:10px;margin-bottom:12px;color:var(--text)">
            <input type="checkbox" id="imp-safety-chk" ${confirmSafety ? "checked" : ""} />
            <span>I confirm this file belongs to <strong>${esc(impFirm.companyName)}</strong> (${esc(impSiteMode === "__ROW__" ? "All / Row Sites" : impSiteMode)}) for <strong>${esc(monthLabel(impMonth))}</strong>.</span>
          </label>
          ${parsedPlan.map((grp, gi) => {
            const selCnt = grp.items.filter((x) => x.selected).length;
            return `<div style="margin-bottom:16px">
              <div class="row-between" style="margin-bottom:6px">
                <div class="bold">${esc(grp.name)} <span class="pill info">${esc(grp.kind)}</span> <span class="small muted">${selCnt}/${grp.items.length} selected</span></div>
                <div class="row">
                  <button type="button" class="btn btn-sm" data-sel-all="${gi}">Select Valid</button>
                  <button type="button" class="btn btn-sm" data-sel-none="${gi}">Unselect All</button>
                </div>
              </div>
              <div class="table-wrap" style="max-height:280px;overflow-y:auto">
                <table>
                  <thead><tr><th style="width:36px"></th><th>Worker</th><th>Status</th><th>Changes / Detail</th></tr></thead>
                  <tbody>
                    ${grp.items.map((it, ii) => {
                      const cls = it.status === "NEW" ? "ok" : it.status === "UPDATE" ? "info" : (it.status === "CROSS_SITE" || it.status === "CROSS_FIRM") ? "err" : "";
                      const disabled = !it.docId || it.status === "SKIP" ? "disabled" : "";
                      return `<tr>
                        <td><input type="checkbox" data-pg="${gi}" data-pi="${ii}" ${it.selected ? "checked" : ""} ${disabled} /></td>
                        <td><div class="bold">${esc(it.label)}</div><div class="small muted mono">${esc(it.sub)}</div></td>
                        <td><span class="pill ${cls}">${esc(it.status.replace("_", " "))}</span></td>
                        <td class="small">${esc(it.detail)}</td>
                      </tr>`;
                    }).join("")}
                  </tbody>
                </table>
              </div>
            </div>`;
          }).join("")}
          <div class="row" style="justify-content:flex-end">
            <button type="button" class="btn btn-primary" id="imp-apply-all" ${(!confirmSafety || !totalSelected || importing) ? "disabled" : ""}>
              ${importing ? "Syncing…" : `Apply & Sync All Selected (${totalSelected})`}
            </button>
          </div>
        </div>
      ` : ""}
    `;

    el.querySelector("#imp-exp-firm").onchange = (e) => { expFirmId = e.target.value; expSite = ALL_SITES; draw(); };
    el.querySelector("#imp-exp-site").onchange = (e) => { expSite = e.target.value; draw(); };
    el.querySelector("#exp-mode-prefill").onclick = () => { expPrefill = true; draw(); };
    el.querySelector("#exp-mode-blank").onclick = () => { expPrefill = false; draw(); };

    const doExport = (kinds) => {
      const attMap = Object.fromEntries(ctx.state.attendance_entries.filter((a) => a.monthYear === impMonth).map((a) => [a.employeeId, a]));
      const sheets = kinds.map((k) => buildSheetExportData(k, expCrew, attMap, expFirm.companyName, expPrefill));
      const tag = expPrefill ? "Prefilled" : "Blank";
      const safeSite = expSite === ALL_SITES ? "AllSites" : expSite.replace(/\W+/g, "_");
      const name = kinds.length > 1
        ? `CrewBook_All_In_One_${firmShort(expFirm)}_${safeSite}_${impMonth}_${tag}.xlsx`
        : `CrewBook_${kinds[0]}_${firmShort(expFirm)}_${safeSite}_${impMonth}_${tag}.xlsx`;
      exportWorkbookXlsx(name, sheets);
      ctx.toast(`Exported ${name}`, "ok");
    };
    el.querySelector("#btn-export-all").onclick = () => doExport(["EMPLOYEES", "ACTUAL_RATES", "COMPLIANCE_RATES", "MANDAYS", "ADVANCES", "BANK"]);
    el.querySelectorAll("[data-exp-single]").forEach((b) => { b.onclick = () => doExport([b.dataset.expSingle]); });

    el.querySelector("#imp-target-firm").onchange = (e) => { impFirmId = e.target.value; impSiteMode = "__ROW__"; parsedPlan = []; draw(); };
    el.querySelector("#imp-target-site").onchange = (e) => { impSiteMode = e.target.value; parsedPlan = []; draw(); };
    el.querySelector("#imp-target-month").onchange = (e) => { if (e.target.value) { impMonth = e.target.value; parsedPlan = []; draw(); } };
    el.querySelector("#imp-file-input").onchange = async (e) => {
      const f = e.target.files?.[0];
      if (!f) return;
      try {
        await analyzeFile(f);
        ctx.toast(`Preview ready for ${f.name}`, "ok");
      } catch (err) {
        ctx.toast(`Could not read file: ${err.message}`, "err");
      } finally {
        e.target.value = "";
      }
    };

    const clearBtn = el.querySelector("#imp-clear");
    if (clearBtn) clearBtn.onclick = () => { parsedPlan = []; uploadedFileName = ""; confirmSafety = false; draw(); };
    const safeChk = el.querySelector("#imp-safety-chk");
    if (safeChk) safeChk.onchange = () => { confirmSafety = safeChk.checked; draw(); };
    el.querySelectorAll("[data-sel-all]").forEach((b) => {
      b.onclick = () => {
        parsedPlan[Number(b.dataset.selAll)].items.forEach((it) => { if (it.docId && (it.status === "NEW" || it.status === "UPDATE")) it.selected = true; });
        draw();
      };
    });
    el.querySelectorAll("[data-sel-none]").forEach((b) => {
      b.onclick = () => { parsedPlan[Number(b.dataset.selNone)].items.forEach((it) => { it.selected = false; }); draw(); };
    });
    el.querySelectorAll("[data-pg]").forEach((chk) => {
      chk.onchange = () => {
        parsedPlan[Number(chk.dataset.pg)].items[Number(chk.dataset.pi)].selected = chk.checked;
        draw();
      };
    });
    const applyBtn = el.querySelector("#imp-apply-all");
    if (applyBtn) applyBtn.onclick = async () => {
      if (!confirmSafety || importing) return;
      importing = true;
      draw();
      try {
        const byCol = {};
        for (const grp of parsedPlan) {
          for (const it of grp.items) {
            if (!it.selected || !it.docId || !it.payload) continue;
            if (!byCol[it.collection]) byCol[it.collection] = new Map();
            const prev = byCol[it.collection].get(it.docId) || {};
            byCol[it.collection].set(it.docId, { ...prev, ...it.payload });
          }
        }
        let total = 0;
        for (const [col, map] of Object.entries(byCol)) {
          const items = [...map.entries()].map(([id, data]) => ({ id, data }));
          if (items.length) {
            await ctx.batchSave(col, items);
            total += items.length;
          }
        }
        ctx.toast(`Synced ${total} record${total === 1 ? "" : "s"} to CrewBook!`, "ok");
        parsedPlan = [];
        uploadedFileName = "";
        confirmSafety = false;
      } catch (err) {
        ctx.toast(`Import error: ${err.message}`, "err");
      } finally {
        importing = false;
        draw();
      }
    };
  };

  draw();
}
