// CrewBook v5.5 — Shared Pure Rule, Group P&L, CA Pack, E-Way, TDS 194C, PO & Calendar Engine
// Mirrors app/src/main/java/com/example/util/CrewBookRuleEngine.kt 1:1 with zero DOM dependencies.

import { round2 } from "./gst-engine.js";
import { exactDaysBetween, overdueDocsWithDays } from "./v54-bridges.js";

export const DEFAULT_EWAY_THRESHOLD = 50000;
export const DEFAULT_TDS_194C_IND_PCT = 1;
export const DEFAULT_TDS_194C_CO_PCT = 2;

export const GST_2_0_DEFAULT_SLABS = [
  { rate: 0, label: "0% (Nil)", isLegacy: false, active: true },
  { rate: 5, label: "5% (Merit)", isLegacy: false, active: true },
  { rate: 12, label: "12% (Legacy)", isLegacy: true, active: false },
  { rate: 18, label: "18% (Standard)", isLegacy: false, active: true },
  { rate: 28, label: "28% (Legacy)", isLegacy: true, active: false },
  { rate: 40, label: "40% (Demerit)", isLegacy: false, active: true }
];

export const STATE_PRESETS = [
  {
    id: "preset_mh", effectiveFrom: "2026-04", label: "Maharashtra (MH)", statePreset: "MH",
    pfWageCap: 25000, pfEmpPct: 12, pfErPct: 12, esiWageCap: 21000, esiEmpPct: 0.75, esiErPct: 3.25,
    ptrcEnabled: true, ptrcSlabLow: 7500, ptrcSlabMid: 10000, ptrcSlabMidAmt: 175, ptrcSlabHighAmt: 200,
    ptrcFebAmount: 300, ptrcFemaleExemption: 25000,
    mlwfEnabled: true, mlwfMonthsCsv: "06,12", mlwfEmpAmount: 25, mlwfErAmount: 75,
    wageCode50Enabled: false, wageCodeFloorPct: 50
  },
  {
    id: "preset_ka", effectiveFrom: "2026-04", label: "Karnataka (KA)", statePreset: "KA",
    pfWageCap: 25000, pfEmpPct: 12, pfErPct: 12, esiWageCap: 21000, esiEmpPct: 0.75, esiErPct: 3.25,
    ptrcEnabled: true, ptrcSlabLow: 24999, ptrcSlabMid: 24999, ptrcSlabMidAmt: 0, ptrcSlabHighAmt: 200,
    ptrcFebAmount: 200, ptrcFemaleExemption: 0,
    mlwfEnabled: true, mlwfMonthsCsv: "12", mlwfEmpAmount: 20, mlwfErAmount: 40,
    wageCode50Enabled: false, wageCodeFloorPct: 50
  },
  {
    id: "preset_gj", effectiveFrom: "2026-04", label: "Gujarat (GJ)", statePreset: "GJ",
    pfWageCap: 25000, pfEmpPct: 12, pfErPct: 12, esiWageCap: 21000, esiEmpPct: 0.75, esiErPct: 3.25,
    ptrcEnabled: true, ptrcSlabLow: 12000, ptrcSlabMid: 12000, ptrcSlabMidAmt: 0, ptrcSlabHighAmt: 200,
    ptrcFebAmount: 200, ptrcFemaleExemption: 0,
    mlwfEnabled: true, mlwfMonthsCsv: "06,12", mlwfEmpAmount: 6, mlwfErAmount: 12,
    wageCode50Enabled: false, wageCodeFloorPct: 50
  },
  {
    id: "preset_tn", effectiveFrom: "2026-04", label: "Tamil Nadu (TN)", statePreset: "TN",
    pfWageCap: 25000, pfEmpPct: 12, pfErPct: 12, esiWageCap: 21000, esiEmpPct: 0.75, esiErPct: 3.25,
    ptrcEnabled: true, ptrcSlabLow: 21000, ptrcSlabMid: 30000, ptrcSlabMidAmt: 100, ptrcSlabHighAmt: 208,
    ptrcFebAmount: 208, ptrcFemaleExemption: 0,
    mlwfEnabled: true, mlwfMonthsCsv: "12", mlwfEmpAmount: 20, mlwfErAmount: 40,
    wageCode50Enabled: false, wageCodeFloorPct: 50
  },
  {
    id: "preset_wb", effectiveFrom: "2026-04", label: "West Bengal (WB)", statePreset: "WB",
    pfWageCap: 25000, pfEmpPct: 12, pfErPct: 12, esiWageCap: 21000, esiEmpPct: 0.75, esiErPct: 3.25,
    ptrcEnabled: true, ptrcSlabLow: 10000, ptrcSlabMid: 15000, ptrcSlabMidAmt: 110, ptrcSlabHighAmt: 200,
    ptrcFebAmount: 200, ptrcFemaleExemption: 0,
    mlwfEnabled: true, mlwfMonthsCsv: "06,12", mlwfEmpAmount: 3, mlwfErAmount: 15,
    wageCode50Enabled: false, wageCodeFloorPct: 50
  }
];

export function resolveActiveGstSlabs(customSlabs = [], includeLegacy = false, alwaysIncludeRate = null) {
  const base = Array.isArray(customSlabs) && customSlabs.length
    ? customSlabs.map(Number).filter((n) => Number.isFinite(n) && n >= 0 && n <= 100)
    : [0, 5, ...(includeLegacy ? [12] : []), 18, ...(includeLegacy ? [28] : []), 40];
  if (alwaysIncludeRate !== null && Number.isFinite(Number(alwaysIncludeRate))) {
    base.push(Number(alwaysIncludeRate));
  }
  return [...new Set(base.map(round2))].sort((a, b) => a - b);
}

export function parseSlabsCsv(csv) {
  return [...new Set(
    String(csv || "")
      .split(/[,;\s]+/)
      .map((s) => s.trim())
      .filter(Boolean)
      .map(Number)
      .filter((n) => Number.isFinite(n) && n >= 0 && n <= 100)
      .map(round2)
  )].sort((a, b) => a - b);
}

export function resolveEffectiveStatutoryRule(versions = [], monthYear = "", fallback = STATE_PRESETS[0]) {
  if (!Array.isArray(versions) || !versions.length) return fallback;
  const target = String(monthYear || "").trim().slice(0, 7);
  const sorted = [...versions].sort((a, b) => String(a.effectiveFrom || "").localeCompare(String(b.effectiveFrom || "")));
  let hit = null;
  for (const v of sorted) {
    if (String(v.effectiveFrom || "").trim().slice(0, 7) <= target) hit = v;
  }
  return hit || sorted[0];
}

export function evaluateWageCode50Pct(gross, basicPlusDa, thresholdPct = 50) {
  const safeGross = Math.max(0, Number(gross) || 0);
  const safeBase = Math.max(0, Number(basicPlusDa) || 0);
  const floor = Math.min(100, Math.max(0, Number(thresholdPct) || 50));
  if (safeGross <= 0) {
    return { gross: 0, basicPlusDa: 0, ratioPct: 0, thresholdPct: floor, isBelowFloor: false, addBackAmount: 0, adjustedPfWageBase: 0 };
  }
  const ratioPct = round2((safeBase / safeGross) * 100);
  const reqBase = round2(safeGross * (floor / 100));
  const addBackAmount = Math.max(0, round2(reqBase - safeBase));
  return {
    gross: round2(safeGross),
    basicPlusDa: round2(safeBase),
    ratioPct,
    thresholdPct: floor,
    isBelowFloor: addBackAmount > 0.5,
    addBackAmount,
    adjustedPfWageBase: round2(safeBase + addBackAmount)
  };
}

export function previewRuleImpact(sampleGross, sampleBasicPlusDa, oldRule, newRule) {
  const wc = evaluateWageCode50Pct(sampleGross, sampleBasicPlusDa, newRule.wageCodeFloorPct ?? 50);
  const oldWc = evaluateWageCode50Pct(sampleGross, sampleBasicPlusDa, oldRule.wageCodeFloorPct ?? 50);
  const oldBase = Math.min(oldRule.wageCode50Enabled ? oldWc.adjustedPfWageBase : sampleBasicPlusDa, oldRule.pfWageCap ?? 25000);
  const newBase = Math.min(newRule.wageCode50Enabled ? wc.adjustedPfWageBase : sampleBasicPlusDa, newRule.pfWageCap ?? 25000);
  const oldPfEmp = round2(oldBase * ((oldRule.pfEmpPct ?? 12) / 100));
  const newPfEmp = round2(newBase * ((newRule.pfEmpPct ?? 12) / 100));
  const oldEsiEmp = sampleGross <= (oldRule.esiWageCap ?? 21000) ? round2(sampleGross * ((oldRule.esiEmpPct ?? 0.75) / 100)) : 0;
  const newEsiEmp = sampleGross <= (newRule.esiWageCap ?? 21000) ? round2(sampleGross * ((newRule.esiEmpPct ?? 0.75) / 100)) : 0;
  const oldNet = round2(sampleGross - oldPfEmp - oldEsiEmp);
  const newNet = round2(sampleGross - newPfEmp - newEsiEmp);
  return { sampleGross: round2(sampleGross), oldPfEmp, newPfEmp, oldEsiEmp, newEsiEmp, oldNet, newNet, deltaNet: round2(newNet - oldNet), wageCodeCheck: wc };
}

export function computeEwayBillStatus(doc, isTraderFirm, thresholdInr = DEFAULT_EWAY_THRESHOLD) {
  const qualifies = doc?.docType === "TAX_INVOICE" || doc?.docType === "DELIVERY_CHALLAN";
  if (!isTraderFirm || !qualifies || doc?.status === "CANCELLED") {
    return { required: false, ready: true, label: "", value: Number(doc?.grandTotal || 0), threshold: thresholdInr };
  }
  const val = Number(doc?.grandTotal || 0);
  if (val < thresholdInr) {
    return { required: false, ready: true, label: "", value: round2(val), threshold: thresholdInr };
  }
  const hasTransport = Boolean(String(doc?.vehicleNumber || "").trim() || String(doc?.dispatchedThrough || "").trim() || String(doc?.deliveryNote || "").trim());
  return { required: true, ready: hasTransport, label: hasTransport ? "E-Way Ready" : "Needs E-Way / Vehicle #", value: round2(val), threshold: thresholdInr };
}

export function computeTds194c(baseAmount, isIndividualOrHuf, indRatePct = DEFAULT_TDS_194C_IND_PCT, coRatePct = DEFAULT_TDS_194C_CO_PCT) {
  const base = Math.max(0, round2(Number(baseAmount) || 0));
  const ratePct = isIndividualOrHuf ? Number(indRatePct) : Number(coRatePct);
  const tdsAmount = round2(base * (ratePct / 100));
  return { baseAmount: base, partyEntityType: isIndividualOrHuf ? "INDIVIDUAL_HUF" : "COMPANY_FIRM", ratePct, tdsAmount, netReceivable: round2(base - tdsAmount) };
}

const tracksPay = (dt) => dt === "TAX_INVOICE" || dt === "BILL_OF_SUPPLY";
const appliesTax = (dt) => dt === "TAX_INVOICE" || dt === "CREDIT_NOTE" || dt === "QUOTATION" || dt === "PROFORMA";

export function computeGroupPnlRollup({ firms = [], docs = [], payments = [], slips = [], items = [], employees = [], settingsByFirm = {}, todayIso = new Date().toISOString().slice(0, 10) }) {
  const rows = firms.map((f) => {
    const fs = settingsByFirm[f.id] || {};
    const isTrader = String(fs.firmType || fs.businessType || f.firmType || "SERVICE_PROVIDER").toUpperCase() === "TRADER";
    const fDocs = docs.filter((d) => d.firmId === f.id && d.status !== "DRAFT" && d.status !== "CANCELLED");
    const billedFy = round2(fDocs.filter((d) => tracksPay(d.docType)).reduce((a, d) => a + Number(d.grandTotal || 0), 0));
    const collected = round2(payments.filter((p) => p.firmId === f.id && p.direction === "RECEIPT_IN").reduce((a, p) => a + Number(p.amount || 0), 0));
    const overdueRows = overdueDocsWithDays(fDocs, todayIso);
    const overdueAmount = round2(overdueRows.reduce((a, r) => a + r.balanceDue, 0));
    const fSlips = slips.filter((s) => s.firmId === f.id);
    const actual = fSlips.filter((s) => (s.sheetType || "ACTUAL").toUpperCase() === "ACTUAL");
    const payrollOut = round2((actual.length ? actual : fSlips).reduce((a, s) => a + Number(s.netPay || 0), 0));
    const comp = fSlips.filter((s) => String(s.sheetType || "").toUpperCase() === "COMPLIANCE");
    const statutoryLiability = round2(comp.reduce((a, s) => a + Number(s.pfDeduction || 0) + Number(s.employerPf || 0) + Number(s.esiDeduction || 0) + Number(s.employerEsic || 0) + Number(s.ptrcDeduction || 0) + Number(s.mlwfDeduction || 0) + Number(s.employerMlwf || 0), 0));
    const lowStockCount = isTrader ? items.filter((it) => it.firmId === f.id && it.type === "GOODS" && Number(it.currentStock || 0) <= Number(it.lowStockThreshold ?? 5)).length : 0;
    const activeCrewCount = employees.filter((e) => e.firmId === f.id && String(e.employmentStatus || "ACTIVE").toUpperCase() !== "INACTIVE").length;
    const health = overdueRows.some((r) => r.overdueDays > 30) || (isTrader && lowStockCount >= 3)
      ? "ROSE"
      : (overdueRows.length > 0 || (isTrader && lowStockCount > 0) ? "AMBER" : "GREEN");
    return { firmId: f.id, firmName: f.companyName, isTrader, billedFy, collected, overdueAmount, overdueCount: overdueRows.length, payrollOut, statutoryLiability, netCashPosition: round2(collected - payrollOut), lowStockCount, activeCrewCount, health };
  });
  return {
    rows,
    totalBilledFy: round2(rows.reduce((a, r) => a + r.billedFy, 0)),
    totalCollected: round2(rows.reduce((a, r) => a + r.collected, 0)),
    totalOverdue: round2(rows.reduce((a, r) => a + r.overdueAmount, 0)),
    totalPayrollOut: round2(rows.reduce((a, r) => a + r.payrollOut, 0)),
    totalStatutory: round2(rows.reduce((a, r) => a + r.statutoryLiability, 0)),
    totalNetCash: round2(rows.reduce((a, r) => a + r.netCashPosition, 0))
  };
}

export function computeGstrSummaryAndItc(salesDocs = [], purchaseBills = [], monthKey = "") {
  const mPrefix = String(monthKey || "").trim().slice(0, 7);
  const filteredSales = salesDocs.filter((d) =>
    d.status !== "DRAFT" && d.status !== "CANCELLED" && (!mPrefix || String(d.issueDate || "").startsWith(mPrefix))
  );
  let b2bCount = 0, b2cCount = 0, creditNoteCount = 0;
  let outwardTaxable = 0, outputCgst = 0, outputSgst = 0, outputUtgst = 0, outputIgst = 0;
  const slabBreakdown = {};
  for (const d of filteredSales) {
    const sign = d.docType === "CREDIT_NOTE" ? -1 : 1;
    if (d.docType === "CREDIT_NOTE") creditNoteCount++;
    else if (d.docType === "TAX_INVOICE" && String(d.partyGstin || "").trim()) b2bCount++;
    else if (d.docType === "TAX_INVOICE") b2cCount++;
    if (d.docType !== "TAX_INVOICE" && d.docType !== "CREDIT_NOTE") continue;
    outwardTaxable += sign * Number(d.taxableTotal || 0);
    outputCgst += sign * Number(d.cgstTotal || 0);
    outputSgst += sign * Number(d.sgstTotal || 0);
    outputUtgst += sign * Number(d.utgstTotal || 0);
    outputIgst += sign * Number(d.igstTotal || 0);
    for (const l of (d.lines || [])) {
      const k = String(round2(Number(l.gstRate || 0)));
      const lineTaxable = Number(l.taxableValue ?? l.taxableAmount ?? (Number(l.quantity || 0) * Number(l.rate || 0)));
      slabBreakdown[k] = round2((slabBreakdown[k] || 0) + sign * lineTaxable);
    }
  }
  const fp = purchaseBills.filter((p) => !mPrefix || String(p.billDate || "").startsWith(mPrefix));
  const itcCgst = round2(fp.reduce((a, p) => a + Number(p.cgstTotal || 0), 0));
  const itcSgst = round2(fp.reduce((a, p) => a + Number(p.sgstTotal || 0), 0));
  const itcIgst = round2(fp.reduce((a, p) => a + Number(p.igstTotal || 0), 0));
  const totalOutputTax = round2(outputCgst + outputSgst + outputUtgst + outputIgst);
  const totalItc = round2(itcCgst + itcSgst + itcIgst);
  const diff = round2(totalOutputTax - totalItc);
  return {
    b2bCount, b2cCount, creditNoteCount,
    outwardTaxable: round2(outwardTaxable),
    outputCgst: round2(outputCgst), outputSgst: round2(outputSgst), outputUtgst: round2(outputUtgst), outputIgst: round2(outputIgst),
    totalOutputTax, itcCgst, itcSgst, itcIgst, totalItc,
    netTaxPayable: Math.max(0, diff),
    creditCarryForward: diff < 0 ? Math.abs(diff) : 0,
    slabBreakdown
  };
}

export function buildCaPackCsv({ firmName = "", monthKey = "", salesDocs = [], purchaseBills = [], slips = [] }) {
  const q = (s) => `"${String(s ?? "").replace(/"/g, '""')}"`;
  const mPrefix = String(monthKey || "").trim().slice(0, 7);
  const gstr = computeGstrSummaryAndItc(salesDocs, purchaseBills, mPrefix);
  const pDocs = salesDocs.filter((d) => d.status !== "DRAFT" && d.status !== "CANCELLED" && (!mPrefix || String(d.issueDate || "").startsWith(mPrefix)));
  const pSlips = slips.filter((s) => !mPrefix || s.monthYear === mPrefix);
  const pf = round2(pSlips.reduce((a, s) => a + Number(s.pfDeduction || 0) + Number(s.employerPf || 0), 0));
  const esi = round2(pSlips.reduce((a, s) => a + Number(s.esiDeduction || 0) + Number(s.employerEsic || 0), 0));
  const pt = round2(pSlips.reduce((a, s) => a + Number(s.ptrcDeduction || 0), 0));
  const mlwf = round2(pSlips.reduce((a, s) => a + Number(s.mlwfDeduction || 0) + Number(s.employerMlwf || 0), 0));
  return [
    `CREWBOOK CA PACK,${q(firmName)},${q(monthKey || "ALL")}`,
    "",
    "GSTR-3B & ITC SUMMARY",
    "Metric,Amount (INR)",
    `B2B Invoices,${gstr.b2bCount}`,
    `B2C Invoices,${gstr.b2cCount}`,
    `Credit Notes,${gstr.creditNoteCount}`,
    `Outward Taxable,${gstr.outwardTaxable}`,
    `Output CGST,${gstr.outputCgst}`,
    `Output SGST,${gstr.outputSgst}`,
    `Output IGST,${gstr.outputIgst}`,
    `Total Output GST,${gstr.totalOutputTax}`,
    `Purchase ITC Claimable,${gstr.totalItc}`,
    `Net GST Payable,${gstr.netTaxPayable}`,
    `ITC Carry Forward,${gstr.creditCarryForward}`,
    "",
    "GSTR-1 OUTWARD REGISTER",
    "Date,Doc No,Type,Party,GSTIN,Taxable,CGST,SGST,IGST,Grand Total,Status",
    ...pDocs.map((d) => [q(d.issueDate), q(d.docNumber), q(d.docType), q(d.partyName), q(d.partyGstin), round2(d.taxableTotal), round2(d.cgstTotal), round2(d.sgstTotal), round2(d.igstTotal), round2(d.grandTotal), q(d.status)].join(",")),
    "",
    "STATUTORY PAYROLL SUMMARY",
    "Head,Total Amount (INR)",
    `EPF (Emp + Er),${pf}`,
    `ESIC (Emp + Er),${esi}`,
    `PTRC,${pt}`,
    `MLWF (Emp + Er),${mlwf}`,
    `Grand Statutory Liability,${round2(pf + esi + pt + mlwf)}`
  ].join("\n");
}

export function computePoUtilization(po, docs = [], raBills = [], todayIso = new Date().toISOString().slice(0, 10)) {
  const normPo = String(po.poNumber || "").trim().toLowerCase();
  const normClient = String(po.clientName || "").trim().toLowerCase();
  const docSum = docs.filter((d) =>
    d.firmId === po.firmId && d.status !== "DRAFT" && d.status !== "CANCELLED" && tracksPay(d.docType) &&
    ((normPo && String(d.poNumber || "").trim().toLowerCase() === normPo) ||
      (po.partyId && d.partyId === po.partyId) ||
      (normClient && String(d.partyName || "").trim().toLowerCase() === normClient))
  ).reduce((a, d) => a + Number(d.grandTotal || 0), 0);
  const raSum = raBills.filter((b) =>
    b.firmId === po.firmId && normClient && String(b.siteLocation || "").trim().toLowerCase() === normClient
  ).reduce((a, b) => a + Number(b.grossWorkValue || 0) + Number(b.serviceChargeAmount || 0) + Number(b.gstAmount || 0), 0);
  const consumedAmount = round2(Math.max(docSum, raSum));
  const val = Number(po.contractValue || 0);
  const utilizationPct = val > 0 ? round2((consumedAmount / val) * 100) : 0;
  const daysToExpiry = po.endDate ? exactDaysBetween(todayIso, po.endDate) : 999;
  const alertLevel = daysToExpiry < 0 ? "EXPIRED" : (daysToExpiry <= 7 || utilizationPct >= 100 ? "CRITICAL" : (daysToExpiry <= 30 || utilizationPct >= 85 ? "WARN" : "OK"));
  return { po, consumedAmount, utilizationPct, daysToExpiry, alertLevel };
}

export function computeBillingCycleWindow(monthKey, startDay = 24, endDay = 23) {
  const [yRaw, mRaw] = String(monthKey || "").split("-").map(Number);
  const y = yRaw || 2026;
  const m = mRaw || 12;
  const prevY = m === 1 ? y - 1 : y;
  const prevM = m === 1 ? 12 : m - 1;
  const months = ["", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
  const s = Math.min(28, Math.max(1, Number(startDay) || 24));
  const e = Math.min(28, Math.max(1, Number(endDay) || 23));
  const startIso = `${prevY}-${String(prevM).padStart(2, "0")}-${String(s).padStart(2, "0")}`;
  const endIso = `${y}-${String(m).padStart(2, "0")}-${String(e).padStart(2, "0")}`;
  return { monthKey: String(monthKey || "").slice(0, 7), startIso, endIso, label: `${s} ${months[prevM]} – ${e} ${months[m]}` };
}

export function buildMonthlyOwnerCalendar(monthKey, completedKeys = new Set(), todayIso = new Date().toISOString().slice(0, 10)) {
  const [yRaw, mRaw] = String(monthKey || "").split("-").map(Number);
  const y = yRaw || 2026;
  const m = mRaw || 12;
  const dueY = m === 12 ? y + 1 : y;
  const dueM = m === 12 ? 1 : m + 1;
  const defs = [
    ["cycle_close_23", "Close 24th–23rd cycle & draft bills", y, m, 23, "billing_hub"],
    ["sal_prep_1", "Salary sheet · Send to PF/ESIC & CA (GSTR-1)", dueY, dueM, 1, "payroll_hub"],
    ["consultant_ca_3", "Final reminder: PF/ESIC & CA GSTR-1 handoff", dueY, dueM, 3, "payroll_hub"],
    ["client_pay_5", "Confirm client payment received (before 5th)", dueY, dueM, 5, "billing_hub"],
    ["salary_pay_7", "Disburse employee salaries (7th payout)", dueY, dueM, 7, "payroll_hub"],
    ["gstr1_11", "GSTR-1 Outward Return", dueY, dueM, 11, "billing_hub"],
    ["epf_15", "EPF Monthly ECR & Challan", dueY, dueM, 15, "compliance_hub"],
    ["esi_15", "ESIC Monthly Contribution", dueY, dueM, 15, "compliance_hub"],
    ["gstr3b_20", "GSTR-3B & ITC Filing", dueY, dueM, 20, "billing_hub"]
  ];
  return defs.map(([key, title, yy, mm, dayOfMonth, routeHint]) => {
    const dueDateIso = `${yy}-${String(mm).padStart(2, "0")}-${String(dayOfMonth).padStart(2, "0")}`;
    const daysLeft = exactDaysBetween(todayIso, dueDateIso);
    const done = completedKeys instanceof Set ? completedKeys.has(key) : Boolean(completedKeys?.[key]);
    const status = done ? "DONE" : (daysLeft < 0 ? "OVERDUE" : (daysLeft <= 3 ? "DUE_SOON" : "UPCOMING"));
    return { key, title, dueDateIso, dayOfMonth, daysLeft, status, routeHint };
  });
}

export function reconcilePartiesAndItemsFromDocs(docs = [], existingParties = [], existingItems = [], settingsByFirm = {}, nowMs = Date.now(), targetFirmId = "") {
  const partyKeys = new Set(existingParties.map((p) => `${p.firmId}|${String(p.name || "").trim().toLowerCase()}`));
  const itemKeys = new Set(existingItems.map((i) => `${i.firmId}|${String(i.name || "").trim().toLowerCase()}`));
  const newParties = [];
  const newItems = [];
  const scoped = docs
    .filter((d) => d.firmId && (!targetFirmId || d.firmId === targetFirmId) && d.status !== "CANCELLED")
    .sort((a, b) => Number(b.updatedAtMs || 0) - Number(a.updatedAtMs || 0));

  for (const d of scoped) {
    const fs = settingsByFirm[d.firmId] || {};
    const isTrader = String(fs.firmType || fs.businessType || "SERVICE_PROVIDER").toUpperCase() === "TRADER";
    const pName = String(d.partyName || "").trim();
    if (pName) {
      const pKey = `${d.firmId}|${pName.toLowerCase()}`;
      if (!partyKeys.has(pKey)) {
        partyKeys.add(pKey);
        const gstin = String(d.partyGstin || "").trim().toUpperCase();
        const inferredState = /^\d{2}/.test(gstin) ? gstin.slice(0, 2) : String(d.placeOfSupplyCode || d.firmStateCode || "27").padStart(2, "0");
        newParties.push({
          id: d.partyId || `pty_auto_${Math.random().toString(36).slice(2, 10)}`,
          firmId: d.firmId,
          type: "CUSTOMER",
          name: pName,
          gstin,
          stateCode: inferredState,
          phone: String(d.partyPhone || "").trim(),
          email: String(d.partyEmail || "").trim(),
          address: String(d.partyAddress || "").trim(),
          shippingAddress: String(d.shippingAddress || "").trim(),
          creditDays: 30,
          openingBalance: 0,
          openingIsDebit: true,
          updatedAtMs: nowMs
        });
      }
    }
    for (const l of (d.lines || [])) {
      const lName = String(l.name || "").trim();
      if (!lName || l.isDeliveryCharge) continue;
      const iKey = `${d.firmId}|${lName.toLowerCase()}`;
      if (!itemKeys.has(iKey)) {
        itemKeys.add(iKey);
        const type = !isTrader ? "SERVICE" : (l.itemType || "GOODS");
        newItems.push({
          id: l.itemId || `itm_auto_${Math.random().toString(36).slice(2, 10)}`,
          firmId: d.firmId,
          type,
          name: lName,
          hsnSac: String(l.hsnSac || "").trim() || (type === "SERVICE" ? "998519" : ""),
          unit: String(l.unit || "").trim() || (type === "SERVICE" ? "Service" : "Nos"),
          salePrice: round2(Number(l.rate || 0)),
          purchasePrice: 0,
          gstRate: round2(Number(l.gstRate || 0)),
          currentStock: 0,
          lowStockThreshold: 5,
          description: String(l.description || "").trim(),
          updatedAtMs: nowMs
        });
      }
    }
  }
  return {
    newParties,
    newItems,
    mergedParties: [...existingParties, ...newParties],
    mergedItems: [...existingItems, ...newItems],
    hasChanges: newParties.length > 0 || newItems.length > 0
  };
}

export function computeNextTaskDueDate(currentDueIso, repeatMode) {
  const [y0, m0, d0] = String(currentDueIso || "").trim().split("-").map(Number);
  if (!y0 || !m0 || !d0) return currentDueIso;
  const dim = (yy, mm) => ([1, 3, 5, 7, 8, 10, 12].includes(mm) ? 31 : (mm === 2 ? ((yy % 4 === 0 && yy % 100 !== 0) || yy % 400 === 0 ? 29 : 28) : 30));
  const addDays = (yy, mm, dd, n) => {
    let y = yy, m = mm, d = dd + n;
    while (d > dim(y, m)) { d -= dim(y, m); m++; if (m > 12) { m = 1; y++; } }
    return `${y}-${String(m).padStart(2, "0")}-${String(d).padStart(2, "0")}`;
  };
  const rm = String(repeatMode || "").toUpperCase();
  if (rm === "DAILY") return addDays(y0, m0, d0, 1);
  if (rm === "WEEKLY") return addDays(y0, m0, d0, 7);
  if (rm === "MONTHLY_DAY") {
    const ny = m0 === 12 ? y0 + 1 : y0;
    const nm = m0 === 12 ? 1 : m0 + 1;
    return `${ny}-${String(nm).padStart(2, "0")}-${String(Math.min(d0, dim(ny, nm))).padStart(2, "0")}`;
  }
  return currentDueIso;
}

export function findDuplicateDocNumber(existingDocs = [], firmId = "", docNumber = "", excludeDocId = "") {
  const clean = String(docNumber || "").trim().toLowerCase();
  if (!clean) return false;
  return existingDocs.some((d) =>
    d.firmId === firmId && d.id !== excludeDocId && d.status !== "CANCELLED" &&
    String(d.docNumber || "").trim().toLowerCase() === clean
  );
}

export function checkGstinPosMismatch(partyGstin, placeOfSupplyCode) {
  const g = String(partyGstin || "").trim().toUpperCase();
  const pos = String(placeOfSupplyCode || "").trim().padStart(2, "0");
  if (!/^\d{2}/.test(g)) return null;
  const gState = g.slice(0, 2);
  return gState !== pos ? `GSTIN starts with state ${gState}, but Place of Supply is ${pos}.` : null;
}

export function computeBankCashSplit(payments = [], firmId = "") {
  let bankIn = 0, cashIn = 0, bankOut = 0, cashOut = 0;
  for (const p of payments) {
    if (firmId && p.firmId !== firmId) continue;
    const isCash = String(p.mode || "").trim().toUpperCase() === "CASH";
    const amt = Number(p.amount || 0);
    if (p.direction === "RECEIPT_IN") { if (isCash) cashIn += amt; else bankIn += amt; }
    else { if (isCash) cashOut += amt; else bankOut += amt; }
  }
  return { bankIn: round2(bankIn), cashIn: round2(cashIn), bankOut: round2(bankOut), cashOut: round2(cashOut), netBank: round2(bankIn - bankOut), netCash: round2(cashIn - cashOut) };
}
