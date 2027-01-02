// CrewBook v5.4 — Shared Pure Bridges, 4-Bucket Aging, WhatsApp+UPI Reminders & Trader Margins
// Mirrors app/src/main/java/com/example/util/GstBridgeAndAging.kt 1:1 with zero DOM dependencies.

import {
  round2,
  fmtInr,
  formatDisplayDate,
  buildUpiPaymentUri,
  duplicateAsDraft,
  computeDocumentTotals,
  inferStateCode
} from "./gst-engine.js";

export function exactDaysBetween(fromIso, toIso) {
  const toUtc = (iso) => {
    const p = String(iso || "").trim().slice(0, 10).split("-").map(Number);
    if (p.length !== 3 || !Number.isFinite(p[0]) || !Number.isFinite(p[1]) || !Number.isFinite(p[2])) return null;
    return Date.UTC(p[0], p[1] - 1, p[2]);
  };
  const a = toUtc(fromIso);
  const b = toUtc(toIso);
  if (a === null || b === null) return 0;
  return Math.round((b - a) / 86_400_000);
}

export const MANPOWER_SAC = "998519";

const FULL_MONTHS = [
  "January", "February", "March", "April", "May", "June",
  "July", "August", "September", "October", "November", "December"
];
const SHORT_MONTHS = [
  "Jan", "Feb", "Mar", "Apr", "May", "Jun",
  "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
];

const MONTH_YEAR_RE = /\b(January|February|March|April|May|June|July|August|September|October|November|December|Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)([\s\-/]+)([12]\d{3})\b/gi;

export function bumpMonthInText(text, stepMonths = 1) {
  const src = String(text ?? "");
  if (!src || !stepMonths) return src;
  return src.replace(MONTH_YEAR_RE, (full, rawMonth, sep, yrStr) => {
    const year = Number(yrStr);
    if (!Number.isFinite(year)) return full;
    const lower = rawMonth.toLowerCase();
    const fullIdx = FULL_MONTHS.findIndex((m) => m.toLowerCase() === lower);
    const shortIdx = fullIdx < 0
      ? SHORT_MONTHS.findIndex((m) => m.toLowerCase() === lower || (lower === "sept" && m === "Sep"))
      : -1;
    const idx = fullIdx >= 0 ? fullIdx : shortIdx;
    if (idx < 0) return full;
    const total = year * 12 + idx + stepMonths;
    const nextYear = Math.floor(total / 12);
    const nextMonthIdx = ((total % 12) + 12) % 12;
    const baseName = fullIdx >= 0 ? FULL_MONTHS[nextMonthIdx] : SHORT_MONTHS[nextMonthIdx];
    const styled = rawMonth === rawMonth.toUpperCase()
      ? baseName.toUpperCase()
      : rawMonth === rawMonth.toLowerCase()
        ? baseName.toLowerCase()
        : baseName;
    return `${styled}${sep}${nextYear}`;
  });
}

export function addDaysIso(isoDate, days) {
  const parts = String(isoDate || "").trim().slice(0, 10).split("-").map(Number);
  const y = parts[0] || 2026;
  const m = (parts[1] || 1) - 1;
  const d = parts[2] || 1;
  const dt = new Date(Date.UTC(y, m, d + Number(days || 0)));
  return dt.toISOString().slice(0, 10);
}

export function monthLabelFromKey(monthKey) {
  const p = String(monthKey || "").trim().split("-");
  if (p.length !== 2) return String(monthKey || "");
  const y = Number(p[0]);
  const m = Number(p[1]);
  if (!Number.isFinite(y) || m < 1 || m > 12) return String(monthKey || "");
  return `${SHORT_MONTHS[m - 1]} ${y}`;
}

export function cloneInvoiceForNextCycle(src, todayIso = new Date().toISOString().slice(0, 10), fallbackDueDays = 30) {
  const rawTerm = src?.issueDate && src?.dueDate ? exactDaysBetween(src.issueDate, src.dueDate) : fallbackDueDays;
  const termDays = rawTerm >= 1 && rawTerm <= 180 ? rawTerm : fallbackDueDays;
  const bumped = {
    ...src,
    workDetails: bumpMonthInText(src?.workDetails || "", 1),
    notes: bumpMonthInText(src?.notes || "", 1),
    lines: (src?.lines || []).map((l) => ({
      ...l,
      name: bumpMonthInText(l.name || "", 1),
      description: bumpMonthInText(l.description || "", 1)
    }))
  };
  const draft = duplicateAsDraft(bumped, todayIso);
  draft.dueDate = addDaysIso(todayIso, termDays);
  return computeDocumentTotals(draft);
}

export function buildTaxInvoiceFromRaBill(bill, firm, firmSettings = {}, parties = [], todayIso = new Date().toISOString().slice(0, 10), dueDays = 30) {
  const firmId = bill.firmId || firm?.id || "";
  const monthKey = String(bill.monthYear || bill.monthKey || "").trim();
  const clientName = String(bill.clientName || bill.siteLocation || "").trim();
  const matched = (parties || []).find((p) =>
    (!p.firmId || p.firmId === firmId) &&
    String(p.name || "").trim().toLowerCase() === clientName.toLowerCase()
  );
  const firmState = inferStateCode(firm?.gstNumber || "", firmSettings.stateCode || "27");
  const posState = matched?.stateCode || firmState;
  const monthLabel = monthLabelFromKey(monthKey);
  const grossPlusSc = round2(Number(bill.grossWorkValue || 0) + Number(bill.serviceChargeAmount || 0));
  const baseAmt = grossPlusSc > 0 ? grossPlusSc : round2(Number(bill.baseAmount || 0));
  const gstAmt = Number(bill.gstAmount || 0);
  const gstPct = baseAmt > 0 && gstAmt > 0 ? round2((gstAmt / baseAmt) * 100) : 18;
  const desc = [
    bill.billNumber ? `RA Bill ${bill.billNumber}` : "",
    bill.siteLocation ? `Site: ${bill.siteLocation}` : "",
    monthLabel ? `(${monthLabel})` : "",
    Number(bill.manpowerCount || 0) > 0 ? `${bill.manpowerCount} crew` : ""
  ].filter(Boolean).join(" · ");

  return computeDocumentTotals({
    id: "",
    docType: "TAX_INVOICE",
    firmId,
    firmName: firm?.companyName || bill.firmName || "",
    firmGstin: firm?.gstNumber || "",
    firmStateCode: firmState,
    partyId: matched?.id || "",
    partyName: matched?.name || clientName,
    partyGstin: matched?.gstin || "",
    partyStateCode: posState,
    partyPhone: matched?.phone || "",
    partyEmail: matched?.email || "",
    partyAddress: matched?.address || "",
    placeOfSupplyCode: posState,
    issueDate: todayIso,
    dueDate: bill.dueDate || addDaysIso(todayIso, dueDays),
    workDetails: `Manpower Supply — ${bill.siteLocation || clientName}${monthLabel ? ` (${monthLabel})` : ""}`,
    siteLocation: bill.siteLocation || "",
    lines: [{
      name: `MANPOWER SUPPLY CHARGES — ${String(bill.siteLocation || "CONTRACT SITE").toUpperCase()}`,
      description: desc,
      hsnSac: MANPOWER_SAC,
      quantity: 1,
      unit: "Month",
      rate: baseAmt,
      gstRate: Math.min(28, Math.max(0, gstPct))
    }],
    notes: `Ref: RA Bill ${bill.billNumber || ""}${monthKey ? ` · ${monthKey}` : ""}`.trim(),
    terms: firmSettings.defaultTerms || "",
    status: "DRAFT",
    invoiceSupplyType: "Services"
  });
}

export function buildTaxInvoiceFromSalarySheet({
  firm,
  firmSettings = {},
  site = "",
  monthKey = "",
  workerCount = 0,
  totalMandays = 0,
  wagesTotal = 0,
  statutoryTotal = 0,
  serviceChargePct = 0,
  gstRatePct = 18,
  clientParty = null,
  todayIso = new Date().toISOString().slice(0, 10),
  isCompliance = true,
  dueDays = 30
}) {
  const firmState = inferStateCode(firm?.gstNumber || "", firmSettings.stateCode || "27");
  const posState = clientParty?.stateCode || firmState;
  const monthLabel = monthLabelFromKey(monthKey);
  const siteClean = site || "All Sites";
  const baseTotal = round2(Math.max(0, Number(wagesTotal || 0) + Number(statutoryTotal || 0)));
  const summaryParts = [
    workerCount > 0 ? `${workerCount} workers` : "",
    totalMandays > 0 ? `${round2(totalMandays)} mandays` : "",
    isCompliance ? "Compliance sheet attached" : "Actual wage summary attached"
  ].filter(Boolean).join(" · ");

  const lines = [{
    name: `MANPOWER SUPPLY FOR ${siteClean.toUpperCase()} — ${monthLabel.toUpperCase()}`,
    description: summaryParts,
    hsnSac: MANPOWER_SAC,
    quantity: 1,
    unit: "Month",
    rate: baseTotal,
    gstRate: Math.min(28, Math.max(0, Number(gstRatePct || 0)))
  }];
  if (Number(serviceChargePct) > 0 && baseTotal > 0) {
    lines.push({
      name: `CONTRACTOR SERVICE CHARGES (${serviceChargePct}%)`,
      description: `On manpower billing base of ₹${baseTotal}`,
      hsnSac: MANPOWER_SAC,
      quantity: 1,
      unit: "Lot",
      rate: round2(baseTotal * (Number(serviceChargePct) / 100)),
      gstRate: Math.min(28, Math.max(0, Number(gstRatePct || 0)))
    });
  }
  return computeDocumentTotals({
    id: "",
    docType: "TAX_INVOICE",
    firmId: firm?.id || "",
    firmName: firm?.companyName || "",
    firmGstin: firm?.gstNumber || "",
    firmStateCode: firmState,
    partyId: clientParty?.id || "",
    partyName: clientParty?.name || siteClean,
    partyGstin: clientParty?.gstin || "",
    partyStateCode: posState,
    partyPhone: clientParty?.phone || "",
    partyEmail: clientParty?.email || "",
    partyAddress: clientParty?.address || "",
    placeOfSupplyCode: posState,
    issueDate: todayIso,
    dueDate: addDaysIso(todayIso, dueDays),
    workDetails: `Manpower Supply — ${siteClean} (${monthLabel})`,
    siteLocation: siteClean,
    lines,
    notes: `Bill summary, attendance sheet & payroll register attached (${monthLabel}).`,
    terms: firmSettings.defaultTerms || "",
    status: "DRAFT",
    invoiceSupplyType: "Services"
  });
}

const tracksPayment = (docType) => docType === "TAX_INVOICE" || docType === "BILL_OF_SUPPLY";

export function bucketKeyForDays(daysPastDue) {
  if (daysPastDue <= 30) return "0_30";
  if (daysPastDue <= 60) return "31_60";
  if (daysPastDue <= 90) return "61_90";
  return "90_plus";
}

export function compute4BucketAging(docs = [], todayIso = new Date().toISOString().slice(0, 10)) {
  let b0 = 0, b31 = 0, b61 = 0, b90 = 0;
  for (const d of docs) {
    if (d.status === "DRAFT" || d.status === "CANCELLED") continue;
    if (!tracksPayment(d.docType)) continue;
    const due = Math.max(0, round2(Number(d.grandTotal || 0) - Number(d.paidAmount || 0)));
    if (due <= 0.5) continue;
    const age = Math.max(0, exactDaysBetween(d.dueDate || d.issueDate || todayIso, todayIso));
    if (age <= 30) b0 += due;
    else if (age <= 60) b31 += due;
    else if (age <= 90) b61 += due;
    else b90 += due;
  }
  return {
    bucket0To30: round2(b0),
    bucket31To60: round2(b31),
    bucket61To90: round2(b61),
    bucket90Plus: round2(b90),
    total: round2(b0 + b31 + b61 + b90)
  };
}

export function overdueDocsWithDays(docs = [], todayIso = new Date().toISOString().slice(0, 10)) {
  const rows = [];
  for (const d of docs) {
    if (d.status === "DRAFT" || d.status === "CANCELLED") continue;
    if (!tracksPayment(d.docType)) continue;
    const bal = round2(Number(d.grandTotal || 0) - Number(d.paidAmount || 0));
    if (bal <= 0.5) continue;
    const refDate = d.dueDate || d.issueDate;
    if (!refDate) continue;
    const overdueDays = exactDaysBetween(refDate, todayIso);
    if (overdueDays <= 0) continue;
    rows.push({
      doc: d,
      overdueDays,
      balanceDue: bal,
      bucketKey: bucketKeyForDays(overdueDays)
    });
  }
  return rows.sort((a, b) => (b.overdueDays - a.overdueDays) || (b.balanceDue - a.balanceDue));
}

export function buildWhatsAppOverdueMessage(doc, firmName, upiId = "", todayIso = new Date().toISOString().slice(0, 10)) {
  const refDate = doc.dueDate || doc.issueDate || todayIso;
  const overdueDays = Math.max(0, exactDaysBetween(refDate, todayIso));
  const bal = Math.max(0, round2(Number(doc.grandTotal || 0) - Number(doc.paidAmount || 0)));
  const amt = fmtInr(bal);
  const upiClean = String(upiId || "").trim();
  const upiLink = upiClean.includes("@") ? buildUpiPaymentUri(upiClean, firmName, bal, doc.docNumber || "") : "";
  const lines = [
    `Hello ${doc.partyName || "Sir/Madam"},`,
    "",
    overdueDays > 0
      ? `Friendly payment reminder from *${firmName}*: Invoice *${doc.docNumber || doc.docType}* for *${amt}* is overdue by *${overdueDays} day${overdueDays === 1 ? "" : "s"}* (Due: ${formatDisplayDate(refDate)}).`
      : `Friendly payment reminder from *${firmName}*: Invoice *${doc.docNumber || doc.docType}* has a pending balance of *${amt}*.`
  ];
  if (upiClean.includes("@")) {
    lines.push("", `Pay via UPI: *${upiClean}*`);
    if (upiLink) lines.push(upiLink);
  }
  lines.push("", "Please share payment confirmation once done. Thank you!");
  return lines.join("\n");
}

export function buildPartyWhatsAppReminderMessage(partyName, balanceDue, firmName, upiId = "", overdueDays = 0) {
  const amt = fmtInr(Math.max(0, Number(balanceDue || 0)));
  const upiClean = String(upiId || "").trim();
  const upiLink = upiClean.includes("@") ? buildUpiPaymentUri(upiClean, firmName, balanceDue, "Balance") : "";
  const overdueNote = overdueDays > 0 ? ` (oldest overdue: ${overdueDays} days)` : "";
  const lines = [
    `Hello ${partyName || "Sir/Madam"},`,
    "",
    `Friendly payment reminder from *${firmName}*: your total outstanding balance is *${amt}*${overdueNote}.`
  ];
  if (upiClean.includes("@")) {
    lines.push("", `Pay via UPI: *${upiClean}*`);
    if (upiLink) lines.push(upiLink);
  }
  lines.push("", "Please share payment confirmation once settled. Thank you!");
  return lines.join("\n");
}

export function buildWhatsAppDeepLink(phone, message) {
  const digits = String(phone || "").replace(/\D/g, "");
  const encoded = encodeURIComponent(String(message || ""));
  if (digits.length === 10) return `https://wa.me/91${digits}?text=${encoded}`;
  if (digits.length >= 11) return `https://wa.me/${digits}?text=${encoded}`;
  return `https://wa.me/?text=${encoded}`;
}

export function computeItemMargin(item) {
  const buy = Number(item?.purchasePrice || 0);
  const sell = Number(item?.salePrice || 0);
  if (buy <= 0 || sell <= 0) return { unitMargin: 0, marginPct: 0, isNegative: false, hasCost: false };
  const margin = round2(sell - buy);
  const pct = round2((margin / sell) * 100);
  return { unitMargin: margin, marginPct: pct, isNegative: margin < -0.009, hasCost: true };
}

export function computeCatalogMarginSummary(items = []) {
  let goodsCount = 0, pricedCount = 0, pctSum = 0, totalCost = 0, totalRetail = 0, lowCount = 0, negCount = 0;
  for (const it of items) {
    if (it.type !== "GOODS") continue;
    goodsCount++;
    const qty = Math.max(0, Number(it.currentStock || 0));
    const costUnit = Number(it.purchasePrice || 0) > 0 ? Number(it.purchasePrice) : Number(it.salePrice || 0);
    totalCost += qty * costUnit;
    totalRetail += qty * Math.max(0, Number(it.salePrice || 0));
    const th = Number(it.lowStockThreshold ?? 5);
    if (Number(it.currentStock || 0) <= th) lowCount++;
    const m = computeItemMargin(it);
    if (m.hasCost) {
      pricedCount++;
      pctSum += m.marginPct;
      if (m.isNegative) negCount++;
    }
  }
  const costR = round2(totalCost);
  const retailR = round2(totalRetail);
  return {
    goodsCount,
    pricedCount,
    avgMarginPct: pricedCount > 0 ? round2(pctSum / pricedCount) : 0,
    totalCostValue: costR,
    totalRetailValue: retailR,
    totalPotentialProfit: round2(retailR - costR),
    lowStockCount: lowCount,
    negativeMarginCount: negCount
  };
}

export function shouldShowOptionalModule(recordCount, explicitlyEnabled = false) {
  return Number(recordCount || 0) > 0 || Boolean(explicitlyEnabled);
}
