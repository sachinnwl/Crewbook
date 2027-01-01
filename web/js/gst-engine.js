// CrewBook v4.4 — Pure GST Tax, Indian Numbering, Stock Ledger & Print Engine
// Field schema matches Android GstBillingModels.kt / GstTaxEngine.kt 1:1 for live cloud sync.

export const GST_DOC_ID_SETTINGS = "cb_gst_settings";
export const GST_DOC_ID_PARTIES = "cb_gst_parties";
export const GST_DOC_ID_ITEMS = "cb_gst_items";
export const GST_DOC_ID_PAYMENTS = "cb_gst_payments";
export const GST_DOC_ID_STOCK_LOG = "cb_gst_stock_log";
export const GST_DOC_PREFIX_DOCS = "cb_gst_docs_";
export const GST_INTERNAL_PREFIX = "cb_gst_";
export const GST_MAX_SHARD_BYTES = 950000;

export const GST_DOC_TYPES = [
  { id: "TAX_INVOICE", label: "Tax Invoice", shortLabel: "Invoice", prefix: "INV", appliesGst: true, stockOut: true, stockReturn: false, affectsRec: true },
  { id: "QUOTATION", label: "Quotation / Estimate", shortLabel: "Quote", prefix: "QT", appliesGst: true, stockOut: false, stockReturn: false, affectsRec: false },
  { id: "BILL_OF_SUPPLY", label: "Bill of Supply", shortLabel: "BOS", prefix: "BOS", appliesGst: false, stockOut: true, stockReturn: false, affectsRec: true },
  { id: "CREDIT_NOTE", label: "Credit Note", shortLabel: "CN", prefix: "CN", appliesGst: true, stockOut: false, stockReturn: true, affectsRec: true },
  { id: "DELIVERY_CHALLAN", label: "Delivery Challan", shortLabel: "DC", prefix: "DC", appliesGst: false, stockOut: true, stockReturn: false, affectsRec: false }
];

export const GST_DOC_TYPE_MAP = Object.fromEntries(GST_DOC_TYPES.map((t) => [t.id, t]));

export const INDIAN_STATES = [
  ["27", "Maharashtra"], ["24", "Gujarat"], ["07", "Delhi"], ["29", "Karnataka"],
  ["33", "Tamil Nadu"], ["36", "Telangana"], ["09", "Uttar Pradesh"], ["08", "Rajasthan"],
  ["23", "Madhya Pradesh"], ["19", "West Bengal"], ["06", "Haryana"], ["03", "Punjab"],
  ["32", "Kerala"], ["37", "Andhra Pradesh"], ["10", "Bihar"], ["21", "Odisha"],
  ["22", "Chhattisgarh"], ["20", "Jharkhand"], ["18", "Assam"], ["05", "Uttarakhand"],
  ["02", "Himachal Pradesh"], ["30", "Goa"], ["01", "Jammu & Kashmir"], ["04", "Chandigarh"],
  ["34", "Puducherry"], ["11", "Sikkim"], ["12", "Arunachal Pradesh"], ["13", "Nagaland"],
  ["14", "Manipur"], ["15", "Mizoram"], ["16", "Tripura"], ["17", "Meghalaya"],
  ["26", "Dadra & Nagar Haveli and Daman & Diu"], ["31", "Lakshadweep"],
  ["35", "Andaman & Nicobar Islands"], ["38", "Ladakh"]
];

export const GST_SLABS = [0, 5, 12, 18, 28];
export const COMMON_UNITS = ["Nos", "Pcs", "Kg", "Mtr", "Box", "Hrs", "Days", "Month", "Lot", "Service"];

export function isGstInternalDocId(id) {
  return String(id || "").startsWith(GST_INTERNAL_PREFIX);
}

export function round2(v) {
  const n = Number(v);
  if (!Number.isFinite(n)) return 0;
  return Math.round(n * 100) / 100;
}

export function fmtInr(v) {
  const n = Number(v) || 0;
  return "₹" + n.toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

export function fmtPlain(v) {
  const n = Number(v) || 0;
  return n.toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

export function escHtml(s) {
  return String(s ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

export function stateNameForCode(code) {
  const norm = String(code || "27").trim().padStart(2, "0");
  const hit = INDIAN_STATES.find(([c]) => c === norm);
  return hit ? hit[1] : "Maharashtra";
}

export function stateLabelForCode(code) {
  const norm = String(code || "27").trim().padStart(2, "0");
  return `${norm} - ${stateNameForCode(norm)}`;
}

export function financialYearKey(isoDate) {
  const parts = String(isoDate || new Date().toISOString().slice(0, 10)).slice(0, 10).split("-");
  const yr = parseInt(parts[0], 10) || 2026;
  const mo = parseInt(parts[1], 10) || 4;
  const startYr = mo >= 4 ? yr : yr - 1;
  const endShort = String((startYr + 1) % 100).padStart(2, "0");
  return `${startYr}-${endShort}`;
}

export function shardDocIdForFy(fyKey) {
  const clean = String(fyKey || "2026-27").replace(/-/g, "_").replace(/[^0-9_]/g, "");
  return `${GST_DOC_PREFIX_DOCS}${clean || "2026_27"}`;
}

export function inferStateCode(gstin, fallback = "27") {
  const t = String(gstin || "").trim().toUpperCase();
  if (/^\d{2}/.test(t)) return t.slice(0, 2);
  return String(fallback || "27").trim().padStart(2, "0").slice(0, 2) || "27";
}

const GSTIN_REGEX = /^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$/;

export function validateGstin(gstin) {
  const clean = String(gstin || "").trim().toUpperCase();
  if (!clean) return { valid: true, message: "", stateCode: "" };
  if (clean.length !== 15) {
    return { valid: false, message: `GSTIN must be 15 characters (${clean.length}/15)`, stateCode: clean.slice(0, 2).match(/^\d{2}$/) ? clean.slice(0, 2) : "" };
  }
  if (!GSTIN_REGEX.test(clean)) {
    return { valid: false, message: "Invalid GSTIN format (e.g. 27ABCDE1234F1Z5)", stateCode: clean.slice(0, 2).match(/^\d{2}$/) ? clean.slice(0, 2) : "" };
  }
  const st = clean.slice(0, 2);
  const validState = INDIAN_STATES.some(([c]) => c === st);
  if (!validState) {
    return { valid: false, message: `Unknown state code "${st}"`, stateCode: "" };
  }
  return { valid: true, message: `Valid · ${stateLabelForCode(st)}`, stateCode: st };
}

export function buildUpiPaymentUri(upiId, firmName, amount, docNumber) {
  const pa = String(upiId || "").trim();
  if (!pa || !pa.includes("@")) return "";
  const pn = encodeURIComponent(String(firmName || "CrewBook").slice(0, 40));
  const am = round2(Math.max(0, Number(amount) || 0));
  const tn = encodeURIComponent(String(docNumber ? `Inv ${docNumber}` : "Invoice Payment").slice(0, 40));
  const amtPart = am > 0 ? `&am=${am.toFixed(2)}` : "";
  return `upi://pay?pa=${encodeURIComponent(pa)}&pn=${pn}${amtPart}&tn=${tn}&cu=INR`;
}

export function buildUpiQrSvg(uri) {
  if (!uri) return "";
  try {
    const qrFn = typeof window !== "undefined" ? window.qrcode : null;
    if (typeof qrFn !== "function") return "";
    const qr = qrFn(0, "M");
    qr.addData(uri);
    qr.make();
    return qr.createSvgTag(2, 2);
  } catch {
    return "";
  }
}

export function computeStockValuation(items) {
  let totalValue = 0;
  let goodsCount = 0;
  let lowStockCount = 0;
  for (const it of items || []) {
    if (it.type !== "GOODS") continue;
    goodsCount++;
    const qty = Math.max(0, Number(it.currentStock) || 0);
    const unitCost = Number(it.purchasePrice) > 0 ? Number(it.purchasePrice) : Number(it.salePrice) || 0;
    totalValue += qty * unitCost;
    if (Number(it.currentStock) <= Number(it.lowStockThreshold || 5)) lowStockCount++;
  }
  return { totalValue: round2(totalValue), goodsCount, lowStockCount };
}

export function duplicateAsDraft(doc, todayIso = new Date().toISOString().slice(0, 10)) {
  const dueIso = new Date(new Date(todayIso + "T00:00:00Z").getTime() + 30 * 86400000).toISOString().slice(0, 10);
  return {
    ...doc,
    id: "",
    docNumber: "",
    issueDate: todayIso,
    dueDate: dueIso,
    paidAmount: 0,
    status: "DRAFT",
    linkedDocId: "",
    linkedDocNumber: "",
    lines: (doc.lines || []).map((l) => ({ ...l }))
  };
}

export function defaultFirmSettings(firmId, gstNumber = "") {
  return {
    firmId,
    stateCode: inferStateCode(gstNumber, "27"),
    invoicePrefix: "INV",
    quotationPrefix: "QT",
    bosPrefix: "BOS",
    creditNotePrefix: "CN",
    challanPrefix: "DC",
    bankName: "",
    bankAccountNumber: "",
    bankIfsc: "",
    upiId: "",
    terms: "1. Payment due within credit period.\n2. Subject to local jurisdiction.\n3. Interest @ 18% p.a. may apply on overdue invoices.",
    countersByFy: {}
  };
}

export function getFirmSettings(settings, firmId, gstNumber = "") {
  return settings?.byFirm?.[firmId] || defaultFirmSettings(firmId, gstNumber);
}

export function computeLine(line, docType, interState, isTaxInclusive = false) {
  const meta = GST_DOC_TYPE_MAP[docType] || GST_DOC_TYPES[0];
  const qty = Number.isFinite(Number(line.quantity)) && Number(line.quantity) >= 0 ? Number(line.quantity) : 0;
  const rate = Number.isFinite(Number(line.rate)) && Number(line.rate) >= 0 ? Number(line.rate) : 0;
  const discPct = Math.max(0, Math.min(100, Number(line.discountPct) || 0));
  const gstRate = meta.appliesGst ? Math.max(0, Math.min(28, Number(line.gstRate) || 0)) : 0;

  const gross = round2(qty * rate);
  const discAmt = round2(gross * (discPct / 100));
  const netEntered = round2(Math.max(0, gross - discAmt));
  const taxable = (isTaxInclusive && meta.appliesGst && gstRate > 0)
    ? round2(netEntered / (1 + gstRate / 100))
    : netEntered;

  let cgstRate = 0, sgstRate = 0, igstRate = 0;
  let cgstAmount = 0, sgstAmount = 0, igstAmount = 0;

  if (meta.appliesGst && gstRate > 0) {
    if (interState) {
      igstRate = gstRate;
      igstAmount = isTaxInclusive ? round2(netEntered - taxable) : round2(taxable * gstRate / 100);
    } else {
      const half = round2(gstRate / 2);
      cgstRate = half;
      sgstRate = half;
      if (isTaxInclusive) {
        const totalTax = round2(netEntered - taxable);
        cgstAmount = round2(totalTax / 2);
        sgstAmount = round2(totalTax - cgstAmount);
      } else {
        cgstAmount = round2(taxable * half / 100);
        sgstAmount = round2(taxable * half / 100);
      }
    }
  }

  return {
    itemId: line.itemId || "",
    name: String(line.name || ""),
    itemType: line.itemType === "GOODS" ? "GOODS" : "SERVICE",
    hsnSac: String(line.hsnSac || ""),
    quantity: qty,
    unit: String(line.unit || "Nos"),
    rate,
    discountPct: discPct,
    gstRate,
    grossAmount: gross,
    discountAmount: discAmt,
    taxableValue: taxable,
    cgstRate,
    cgstAmount,
    sgstRate,
    sgstAmount,
    igstRate,
    igstAmount,
    lineTotal: round2(taxable + cgstAmount + sgstAmount + igstAmount)
  };
}

export function computeDocumentTotals(doc) {
  const sellerState = inferStateCode(doc.firmGstin, doc.firmStateCode || "27");
  const posState = String(doc.placeOfSupplyCode || sellerState).trim().padStart(2, "0");
  const interState = sellerState !== posState;
  const inclusive = Boolean(doc.isTaxInclusive);
  const lines = (doc.lines || []).map((l) => computeLine(l, doc.docType, interState, inclusive));

  const subtotal = round2(lines.reduce((s, l) => s + l.grossAmount, 0));
  const discountTotal = round2(lines.reduce((s, l) => s + l.discountAmount, 0));
  const taxableTotal = round2(lines.reduce((s, l) => s + l.taxableValue, 0));
  const cgstTotal = round2(lines.reduce((s, l) => s + l.cgstAmount, 0));
  const sgstTotal = round2(lines.reduce((s, l) => s + l.sgstAmount, 0));
  const igstTotal = round2(lines.reduce((s, l) => s + l.igstAmount, 0));

  const rawGrand = round2(taxableTotal + cgstTotal + sgstTotal + igstTotal);
  const grandTotal = Math.round(rawGrand);
  const roundOff = round2(grandTotal - rawGrand);
  const fyKey = doc.fyKey || financialYearKey(doc.issueDate);

  return {
    ...doc,
    fyKey,
    firmStateCode: sellerState,
    placeOfSupplyCode: posState,
    isInterState: interState,
    isTaxInclusive: inclusive,
    lines,
    subtotal,
    discountTotal,
    taxableTotal,
    cgstTotal,
    sgstTotal,
    igstTotal,
    roundOff,
    grandTotal,
    paidAmount: round2(doc.paidAmount || 0),
    amountInWords: amountInWordsInr(grandTotal)
  };
}

export function resolveDocStatus(doc, todayIso = new Date().toISOString().slice(0, 10)) {
  if (doc.status === "CONVERTED" || doc.status === "CANCELLED" || doc.status === "DRAFT") return doc.status;
  if (doc.docType === "QUOTATION" || doc.docType === "DELIVERY_CHALLAN" || doc.docType === "CREDIT_NOTE") return doc.status;
  const paid = round2(doc.paidAmount || 0);
  const total = round2(doc.grandTotal || 0);
  if (total > 0 && paid >= total - 0.5) return "PAID";
  if (paid > 0.01) return "PARTIAL";
  if (doc.dueDate && doc.dueDate < todayIso) return "OVERDUE";
  return "SENT";
}

export function nextDocNumber(firmSettings, shortCode, docType, fyKey) {
  const fs = firmSettings || defaultFirmSettings("");
  const countersByFy = { ...(fs.countersByFy || {}) };
  const fyMap = { ...(countersByFy[fyKey] || {}) };
  const nextSeq = (Number(fyMap[docType]) || 0) + 1;
  fyMap[docType] = nextSeq;
  countersByFy[fyKey] = fyMap;

  const meta = GST_DOC_TYPE_MAP[docType] || GST_DOC_TYPES[0];
  const prefix = String(
    docType === "TAX_INVOICE" ? fs.invoicePrefix
      : docType === "QUOTATION" ? fs.quotationPrefix
      : docType === "BILL_OF_SUPPLY" ? fs.bosPrefix
      : docType === "CREDIT_NOTE" ? fs.creditNotePrefix
      : fs.challanPrefix || meta.prefix
  ).trim().toUpperCase() || meta.prefix;
  const code = String(shortCode || "CB").trim().toUpperCase().replace(/[^A-Z0-9]/g, "") || "CB";
  const number = `${prefix}/${code}/${fyKey}/${String(nextSeq).padStart(3, "0")}`;
  return { number, firmSettings: { ...fs, countersByFy } };
}

function stockEffectMap(doc) {
  if (!doc || doc.status === "DRAFT" || doc.status === "CANCELLED") return {};
  const meta = GST_DOC_TYPE_MAP[doc.docType];
  if (!meta) return {};
  const sign = meta.stockOut ? -1 : meta.stockReturn ? 1 : 0;
  if (!sign) return {};
  const map = {};
  for (const l of doc.lines || []) {
    if (l.itemId && l.itemType === "GOODS" && Number(l.quantity) > 0) {
      map[l.itemId] = round2((map[l.itemId] || 0) + sign * Number(l.quantity));
    }
  }
  return map;
}

export function computeStockDeltas(prevDoc, nextDoc) {
  const p = stockEffectMap(prevDoc);
  const n = stockEffectMap(nextDoc);
  const ids = new Set([...Object.keys(p), ...Object.keys(n)]);
  const out = {};
  for (const id of ids) {
    const d = round2((n[id] || 0) - (p[id] || 0));
    if (Math.abs(d) > 0.0001) out[id] = d;
  }
  return out;
}

const ONES = ["", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"];
const TENS = ["", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"];

function twoDigitWords(n) {
  if (n < 20) return ONES[n];
  return n % 10 === 0 ? TENS[Math.floor(n / 10)] : `${TENS[Math.floor(n / 10)]} ${ONES[n % 10]}`;
}

function threeDigitWords(n) {
  const h = Math.floor(n / 100);
  const rem = n % 100;
  const parts = [];
  if (h > 0) parts.push(`${ONES[h]} Hundred`);
  if (rem > 0) parts.push(twoDigitWords(rem));
  return parts.join(" ");
}

function numToIndianWords(num) {
  let n = Math.floor(Math.abs(num));
  const parts = [];
  const crores = Math.floor(n / 10000000);
  if (crores > 0) { parts.push(`${numToIndianWords(crores)} Crore`); n %= 10000000; }
  const lakhs = Math.floor(n / 100000);
  if (lakhs > 0) { parts.push(`${twoDigitWords(lakhs)} Lakh`); n %= 100000; }
  const thousands = Math.floor(n / 1000);
  if (thousands > 0) { parts.push(`${twoDigitWords(thousands)} Thousand`); n %= 1000; }
  if (n > 0) parts.push(threeDigitWords(n));
  return parts.join(" ").trim();
}

export function amountInWordsInr(amount) {
  const n = Number(amount);
  if (!Number.isFinite(n) || n <= 0) return "Rupees Zero Only";
  const rounded = round2(Math.abs(n));
  const rupees = Math.floor(rounded);
  const paise = Math.round((rounded - rupees) * 100);
  const sign = n < 0 ? "Minus " : "";
  const rw = rupees === 0 ? "Zero" : numToIndianWords(rupees);
  return paise > 0
    ? `${sign}Rupees ${rw} and ${numToIndianWords(paise)} Paise Only`
    : `${sign}Rupees ${rw} Only`;
}

export function buildHsnSummary(docs) {
  const active = (docs || []).filter(
    (d) => d.status !== "DRAFT" && d.status !== "CANCELLED" &&
      (d.docType === "TAX_INVOICE" || d.docType === "CREDIT_NOTE" || d.docType === "BILL_OF_SUPPLY")
  );
  const map = new Map();
  for (const d of active) {
    const sign = d.docType === "CREDIT_NOTE" ? -1 : 1;
    for (const l of d.lines || []) {
      const hsn = String(l.hsnSac || "9985").trim() || "9985";
      const rate = Number(l.gstRate) || 0;
      const key = `${hsn}|${rate}`;
      const row = map.get(key) || { hsnSac: hsn, gstRate: rate, totalQty: 0, taxableValue: 0, cgstAmount: 0, sgstAmount: 0, igstAmount: 0, totalTax: 0 };
      row.totalQty = round2(row.totalQty + sign * (Number(l.quantity) || 0));
      row.taxableValue = round2(row.taxableValue + sign * (Number(l.taxableValue) || 0));
      row.cgstAmount = round2(row.cgstAmount + sign * (Number(l.cgstAmount) || 0));
      row.sgstAmount = round2(row.sgstAmount + sign * (Number(l.sgstAmount) || 0));
      row.igstAmount = round2(row.igstAmount + sign * (Number(l.igstAmount) || 0));
      row.totalTax = round2(row.cgstAmount + row.sgstAmount + row.igstAmount);
      map.set(key, row);
    }
  }
  return [...map.values()].sort((a, b) => a.hsnSac.localeCompare(b.hsnSac));
}

export function buildMonthlySummary(docs, monthYear, firmId = "") {
  const filtered = (docs || []).filter(
    (d) => String(d.issueDate || "").startsWith(monthYear) &&
      (!firmId || d.firmId === firmId) &&
      d.status !== "DRAFT" && d.status !== "CANCELLED" &&
      (d.docType === "TAX_INVOICE" || d.docType === "CREDIT_NOTE" || d.docType === "BILL_OF_SUPPLY")
  );
  let invoiceCount = 0, creditNoteCount = 0, taxableTotal = 0, cgstTotal = 0, sgstTotal = 0, igstTotal = 0, grandTotal = 0;
  for (const d of filtered) {
    const sign = d.docType === "CREDIT_NOTE" ? -1 : 1;
    if (d.docType === "CREDIT_NOTE") creditNoteCount++; else invoiceCount++;
    taxableTotal += sign * (Number(d.taxableTotal) || 0);
    cgstTotal += sign * (Number(d.cgstTotal) || 0);
    sgstTotal += sign * (Number(d.sgstTotal) || 0);
    igstTotal += sign * (Number(d.igstTotal) || 0);
    grandTotal += sign * (Number(d.grandTotal) || 0);
  }
  return {
    monthYear,
    invoiceCount,
    creditNoteCount,
    taxableTotal: round2(taxableTotal),
    cgstTotal: round2(cgstTotal),
    sgstTotal: round2(sgstTotal),
    igstTotal: round2(igstTotal),
    totalTax: round2(cgstTotal + sgstTotal + igstTotal),
    grandTotal: round2(grandTotal),
    hsnRows: buildHsnSummary(filtered)
  };
}

export function computePartyLedger(party, allDocs, allPayments) {
  const rows = [];
  if (Number(party.openingBalance) > 0.001) {
    rows.push({
      date: "0000-01-01",
      order: 0,
      refNumber: "OPENING",
      description: "Opening Balance",
      debit: party.openingIsDebit !== false ? round2(party.openingBalance) : 0,
      credit: party.openingIsDebit === false ? round2(party.openingBalance) : 0,
      isPayment: false
    });
  }
  for (const d of allDocs || []) {
    const meta = GST_DOC_TYPE_MAP[d.docType];
    if (d.partyId !== party.id || !meta?.affectsRec || d.status === "DRAFT" || d.status === "CANCELLED") continue;
    const isCn = d.docType === "CREDIT_NOTE";
    rows.push({
      date: d.issueDate || "",
      order: 1,
      refNumber: d.docNumber || "DOC",
      description: `${meta.label}${d.siteLocation ? ` · ${d.siteLocation}` : ""}`,
      debit: isCn ? 0 : round2(d.grandTotal),
      credit: isCn ? round2(d.grandTotal) : 0,
      isPayment: false
    });
  }
  for (const p of allPayments || []) {
    if (p.partyId !== party.id) continue;
    const isIn = p.direction === "RECEIPT_IN";
    rows.push({
      date: p.paymentDate || "",
      order: 2,
      refNumber: p.referenceNo || p.mode || "PAY",
      description: `${isIn ? "Receipt In" : "Payment Out"} (${p.mode || "Bank"})${p.docNumber ? ` · ${p.docNumber}` : ""}`,
      debit: isIn ? 0 : round2(p.amount),
      credit: isIn ? round2(p.amount) : 0,
      isPayment: true
    });
  }
  rows.sort((a, b) => a.date.localeCompare(b.date) || a.order - b.order || a.refNumber.localeCompare(b.refNumber));
  let running = 0, totalBilled = 0, totalCredits = 0;
  const entries = rows.map((r) => {
    running = round2(running + r.debit - r.credit);
    totalBilled += r.debit;
    totalCredits += r.credit;
    return { ...r, date: r.date === "0000-01-01" ? "Opening" : r.date, runningBalance: running };
  });
  return {
    party,
    entries,
    totalBilled: round2(totalBilled),
    totalCreditsAndPayments: round2(totalCredits),
    closingBalance: running
  };
}

export function computeGstKpis(gstState) {
  const today = new Date().toISOString().slice(0, 10);
  const fy = financialYearKey(today);
  const billed = (gstState.documents || []).filter(
    (d) => d.status !== "DRAFT" && d.status !== "CANCELLED" && (d.docType === "TAX_INVOICE" || d.docType === "BILL_OF_SUPPLY")
  );
  const fyDocs = billed.filter((d) => (d.fyKey || financialYearKey(d.issueDate)) === fy);
  const cnFy = (gstState.documents || [])
    .filter((d) => d.status !== "DRAFT" && d.status !== "CANCELLED" && d.docType === "CREDIT_NOTE" && (d.fyKey || financialYearKey(d.issueDate)) === fy)
    .reduce((s, d) => s + (Number(d.grandTotal) || 0), 0);
  const totalBilledFy = round2(Math.max(0, fyDocs.reduce((s, d) => s + (Number(d.grandTotal) || 0), 0) - cnFy));
  const totalCollectedFy = round2(fyDocs.reduce((s, d) => s + (Number(d.paidAmount) || 0), 0));
  const outstanding = round2(billed.reduce((s, d) => s + Math.max(0, (Number(d.grandTotal) || 0) - (Number(d.paidAmount) || 0)), 0));
  const overdueCount = billed.filter((d) => resolveDocStatus(d, today) === "OVERDUE" && (d.grandTotal - d.paidAmount) > 0.5).length;
  const lowStockCount = (gstState.items || []).filter((i) => i.type === "GOODS" && Number(i.currentStock) <= Number(i.lowStockThreshold || 5)).length;
  return {
    fyKey: fy,
    totalBilledFy,
    totalCollectedFy,
    outstanding,
    overdueCount,
    lowStockCount,
    collectionRatio: totalBilledFy > 0 ? Math.min(1, totalCollectedFy / totalBilledFy) : 0
  };
}

export function parseGstSnapshotFromProfileDocs(profileDocs) {
  const gstDocs = (profileDocs || []).filter((d) => isGstInternalDocId(d.id));
  const out = {
    settings: { defaultFirmId: "utility", byFirm: {}, updatedAtMs: 0 },
    parties: [],
    items: [],
    documents: [],
    payments: [],
    stockMovements: [],
    maxShardBytes: 0,
    totalCloudBytes: 0
  };
  const today = new Date().toISOString().slice(0, 10);
  for (const d of gstDocs) {
    const raw = String(d.defaultSlipFooter || "");
    const bytes = new Blob([raw]).size;
    out.totalCloudBytes += bytes;
    if (bytes > out.maxShardBytes) out.maxShardBytes = bytes;
    try {
      if (!raw) continue;
      const parsed = JSON.parse(raw);
      if (d.id === GST_DOC_ID_SETTINGS) out.settings = { defaultFirmId: "utility", byFirm: {}, ...parsed };
      else if (d.id === GST_DOC_ID_PARTIES) out.parties = Array.isArray(parsed.parties) ? parsed.parties : [];
      else if (d.id === GST_DOC_ID_ITEMS) out.items = Array.isArray(parsed.items) ? parsed.items : [];
      else if (d.id === GST_DOC_ID_PAYMENTS) out.payments = Array.isArray(parsed.payments) ? parsed.payments : [];
      else if (d.id === GST_DOC_ID_STOCK_LOG) out.stockMovements = Array.isArray(parsed.moves) ? parsed.moves : [];
      else if (d.id.startsWith(GST_DOC_PREFIX_DOCS) && Array.isArray(parsed.docs)) {
        out.documents.push(...parsed.docs);
      }
    } catch {
      // Ignore malformed shard gracefully
    }
  }
  out.documents = out.documents
    .map((doc) => ({ ...doc, status: resolveDocStatus(doc, today) }))
    .sort((a, b) => String(b.issueDate || "").localeCompare(String(a.issueDate || "")) || (b.updatedAtMs || 0) - (a.updatedAtMs || 0));
  out.parties.sort((a, b) => String(a.name || "").localeCompare(String(b.name || "")));
  out.items.sort((a, b) => String(a.name || "").localeCompare(String(b.name || "")));
  out.payments.sort((a, b) => String(b.paymentDate || "").localeCompare(String(a.paymentDate || "")) || (b.updatedAtMs || 0) - (a.updatedAtMs || 0));
  out.stockMovements.sort((a, b) => (b.timestampMs || 0) - (a.timestampMs || 0));
  return out;
}

export function buildMonthlyGstCsv(summary, docs) {
  const q = (v) => `"${String(v ?? "").replace(/"/g, '""')}"`;
  const lines = [
    `GST Output Summary — ${summary.monthYear}`,
    `Invoices,${summary.invoiceCount},Credit Notes,${summary.creditNoteCount}`,
    "Taxable Value,CGST,SGST,IGST,Total Tax,Grand Total",
    `${summary.taxableTotal},${summary.cgstTotal},${summary.sgstTotal},${summary.igstTotal},${summary.totalTax},${summary.grandTotal}`,
    "",
    "HSN/SAC Summary",
    "HSN/SAC,Qty,GST %,Taxable Value,CGST,SGST,IGST,Total Tax",
    ...summary.hsnRows.map((r) => `${q(r.hsnSac)},${r.totalQty},${r.gstRate},${r.taxableValue},${r.cgstAmount},${r.sgstAmount},${r.igstAmount},${r.totalTax}`),
    "",
    "Document Register",
    "Date,Type,Doc Number,Party,GSTIN,Place of Supply,Taxable,CGST,SGST,IGST,Grand Total,Paid,Status",
    ...(docs || []).filter((d) => String(d.issueDate || "").startsWith(summary.monthYear)).map((d) =>
      [q(d.issueDate), q(GST_DOC_TYPE_MAP[d.docType]?.label || d.docType), q(d.docNumber), q(d.partyName), q(d.partyGstin), q(d.placeOfSupplyCode), d.taxableTotal, d.cgstTotal, d.sgstTotal, d.igstTotal, d.grandTotal, d.paidAmount || 0, q(d.status)].join(",")
    )
  ];
  return lines.join("\n");
}

export function buildGstDocumentPrintHtml(doc, firm, firmSettings) {
  const meta = GST_DOC_TYPE_MAP[doc.docType] || GST_DOC_TYPES[0];
  const fs = firmSettings || defaultFirmSettings(doc.firmId, firm?.gstNumber);
  const sellerName = firm?.companyName || doc.firmName || "CrewBook Firm";
  const hsnRows = buildHsnSummary([doc]);
  const due = Math.max(0, round2((doc.grandTotal || 0) - (doc.paidAmount || 0)));
  const upiUri = buildUpiPaymentUri(fs.upiId, sellerName, due > 0.5 ? due : doc.grandTotal, doc.docNumber);
  const qrSvg = upiUri ? buildUpiQrSvg(upiUri) : "";

  return `<!doctype html><html><head><meta charset="utf-8"><title>${escHtml(doc.docNumber || meta.label)}</title>
  <style>
    body{font-family:Inter,Segoe UI,Arial,sans-serif;color:#0f172a;margin:0;padding:24px;background:#fff;font-size:12px}
    .sheet{max-width:800px;margin:0 auto;border:1px solid #cbd5e1;border-radius:6px;overflow:hidden}
    .hdr{display:flex;justify-content:space-between;align-items:flex-start;background:#ecfdf5;padding:18px 20px;border-bottom:1px solid #cbd5e1}
    .firm{font-size:19px;font-weight:800;letter-spacing:-.02em;margin-bottom:4px}
    .badge{background:#059669;color:#fff;font-weight:700;padding:7px 14px;border-radius:6px;font-size:13px;text-transform:uppercase;letter-spacing:.04em}
    .meta{display:grid;grid-template-columns:1.25fr 1fr;border-bottom:1px solid #cbd5e1}
    .meta>div{padding:12px 16px}.meta>div:first-child{border-right:1px solid #cbd5e1}
    .lbl{font-size:10px;text-transform:uppercase;font-weight:700;color:#059669;letter-spacing:.06em;margin-bottom:4px}
    table{width:100%;border-collapse:collapse}
    th{background:#0f172a;color:#fff;font-size:10.5px;text-transform:uppercase;padding:8px;text-align:left}
    td{padding:8px;border-bottom:1px solid #e2e8f0;vertical-align:top}
    .r{text-align:right;font-variant-numeric:tabular-nums}.mono{font-family:ui-monospace,Consolas,monospace}
    .split{display:grid;grid-template-columns:1.2fr 1fr;border-bottom:1px solid #cbd5e1}
    .split>div{padding:12px 16px}.split>div:first-child{border-right:1px solid #cbd5e1}
    .tot-row{display:flex;justify-content:space-between;padding:3px 0}
    .grand{background:#ecfdf5;padding:8px 10px;border-radius:5px;margin-top:6px;font-size:14px;font-weight:800;color:#065f46}
    .sig{display:flex;justify-content:space-between;padding:16px 20px;align-items:flex-end}
    @media print{body{padding:0}.sheet{border-radius:0}}
  </style></head><body><div class="sheet">
    <div class="hdr">
      <div>
        <div class="firm">${escHtml(sellerName.toUpperCase())}</div>
        <div style="color:#475569;margin-bottom:4px">${escHtml(firm?.address || "India")}</div>
        <div class="mono" style="font-size:11px"><b>GSTIN:</b> ${escHtml(firm?.gstNumber || doc.firmGstin || "—")} ${firm?.panNumber ? ` · <b>PAN:</b> ${escHtml(firm.panNumber)}` : ""} · <b>State:</b> ${escHtml(stateLabelForCode(doc.firmStateCode))}</div>
        ${firm?.phone || firm?.email ? `<div style="color:#475569;margin-top:3px;font-size:11px">${firm?.phone ? `Ph: ${escHtml(firm.phone)}` : ""}${firm?.phone && firm?.email ? " · " : ""}${firm?.email ? escHtml(firm.email) : ""}</div>` : ""}
      </div>
      <div style="text-align:right">
        <div class="badge">${escHtml(meta.label)}</div>
        <div style="font-size:10px;color:#475569;margin-top:6px">${meta.appliesGst ? "ORIGINAL FOR RECIPIENT" : "COMMERCIAL DOCUMENT"}</div>
      </div>
    </div>
    <div class="meta">
      <div>
        <div class="lbl">Bill To / Party</div>
        <div style="font-size:13.5px;font-weight:700">${escHtml(doc.partyName)}</div>
        <div style="color:#475569;margin:3px 0">${escHtml(doc.partyAddress || "—")}</div>
        <div class="mono" style="font-size:11px">${doc.partyGstin ? `<b>GSTIN:</b> ${escHtml(doc.partyGstin)} · ` : ""}${doc.partyPhone ? `Ph: ${escHtml(doc.partyPhone)}` : ""}</div>
        <div style="color:#475569;font-size:11px;margin-top:3px">Place of Supply: <b>${escHtml(stateLabelForCode(doc.placeOfSupplyCode))}</b> (${doc.isInterState ? "Inter-State IGST" : "Intra-State CGST+SGST"})</div>
      </div>
      <div class="mono" style="font-size:11.5px;line-height:1.8">
        <div class="tot-row"><span>${escHtml(meta.shortLabel)} No.</span><b>${escHtml(doc.docNumber || "DRAFT")}</b></div>
        <div class="tot-row"><span>Issue Date</span><b>${escHtml(doc.issueDate)}</b></div>
        <div class="tot-row"><span>Due Date</span><b>${escHtml(doc.dueDate || "—")}</b></div>
        ${doc.siteLocation ? `<div class="tot-row"><span>Site</span><b>${escHtml(doc.siteLocation)}</b></div>` : ""}
        ${doc.poNumber ? `<div class="tot-row"><span>PO / Ref</span><b>${escHtml(doc.poNumber)}</b></div>` : ""}
        ${doc.vehicleNumber ? `<div class="tot-row"><span>Vehicle No.</span><b>${escHtml(doc.vehicleNumber)}</b></div>` : ""}
        ${doc.transportMode ? `<div class="tot-row"><span>Transport</span><b>${escHtml(doc.transportMode)}</b></div>` : ""}
        ${doc.dispatchFrom ? `<div class="tot-row"><span>Dispatch From</span><b>${escHtml(doc.dispatchFrom)}</b></div>` : ""}
        ${doc.linkedDocNumber ? `<div class="tot-row"><span>Ref Doc</span><b>${escHtml(doc.linkedDocNumber)}</b></div>` : ""}
      </div>
    </div>
    <table>
      <thead><tr><th>#</th><th>Item / Description</th><th>HSN/SAC</th><th class="r">Qty</th><th class="r">Rate${doc.isTaxInclusive ? " (Incl.)" : ""}</th><th class="r">Disc</th><th class="r">${meta.appliesGst ? "GST %" : "Tax"}</th><th class="r">Total (₹)</th></tr></thead>
      <tbody>
        ${(doc.lines || []).map((l, i) => `<tr>
          <td>${i + 1}</td>
          <td><b>${escHtml(l.name)}</b></td>
          <td class="mono">${escHtml(l.hsnSac || "—")}</td>
          <td class="r mono">${l.quantity} ${escHtml(l.unit || "")}</td>
          <td class="r mono">${fmtPlain(l.rate)}</td>
          <td class="r mono">${l.discountPct > 0 ? `${l.discountPct}%` : "—"}</td>
          <td class="r mono">${meta.appliesGst ? `${l.gstRate}%` : "0%"}</td>
          <td class="r mono"><b>${fmtPlain(l.lineTotal)}</b></td>
        </tr>`).join("")}
      </tbody>
    </table>
    <div class="split">
      <div>
        <div class="lbl">Amount in Words</div>
        <div style="font-weight:700;margin-bottom:12px">${escHtml(doc.amountInWords || amountInWordsInr(doc.grandTotal))}</div>
        ${fs.bankName || fs.bankAccountNumber || fs.upiId ? `
          <div style="display:flex;justify-content:space-between;align-items:flex-start;gap:12px">
            <div>
              <div class="lbl">Bank & UPI Details</div>
              ${fs.bankName ? `<div>Bank: <b>${escHtml(fs.bankName)}</b></div>` : ""}
              ${fs.bankAccountNumber ? `<div class="mono">A/c: <b>${escHtml(fs.bankAccountNumber)}</b> · IFSC: <b>${escHtml(fs.bankIfsc)}</b></div>` : ""}
              ${fs.upiId ? `<div class="mono">UPI ID: <b>${escHtml(fs.upiId)}</b></div>` : ""}
              ${upiUri && !qrSvg ? `<div style="font-size:10px;color:#475569;margin-top:4px">Pay via UPI app using ID above</div>` : ""}
            </div>
            ${qrSvg ? `<div style="text-align:center;flex:0 0 auto;border:1px solid #cbd5e1;border-radius:6px;padding:4px;background:#fff">${qrSvg}<div style="font-size:9px;font-weight:700;color:#059669;margin-top:2px">SCAN TO PAY</div></div>` : ""}
          </div>
        ` : ""}
      </div>
      <div class="mono" style="font-size:11.5px">
        <div class="tot-row"><span>Subtotal</span><span>${fmtInr(doc.subtotal)}</span></div>
        ${doc.discountTotal > 0 ? `<div class="tot-row"><span>Discount</span><span>- ${fmtInr(doc.discountTotal)}</span></div>` : ""}
        <div class="tot-row"><b>Taxable Value</b><b>${fmtInr(doc.taxableTotal)}</b></div>
        ${meta.appliesGst ? (doc.isInterState
          ? `<div class="tot-row"><span>IGST</span><span>${fmtInr(doc.igstTotal)}</span></div>`
          : `<div class="tot-row"><span>CGST</span><span>${fmtInr(doc.cgstTotal)}</span></div><div class="tot-row"><span>SGST</span><span>${fmtInr(doc.sgstTotal)}</span></div>`) : ""}
        ${Math.abs(doc.roundOff || 0) > 0.001 ? `<div class="tot-row"><span>Round Off</span><span>${doc.roundOff >= 0 ? "+" : ""}${doc.roundOff.toFixed(2)}</span></div>` : ""}
        <div class="tot-row grand"><span>GRAND TOTAL</span><span>${fmtInr(doc.grandTotal)}</span></div>
        ${(doc.paidAmount || 0) > 0 ? `<div class="tot-row" style="margin-top:6px"><span>Paid</span><span>${fmtInr(doc.paidAmount)}</span></div><div class="tot-row"><b>Balance Due</b><b>${fmtInr(due)}</b></div>` : ""}
      </div>
    </div>
    ${meta.appliesGst && hsnRows.length ? `
      <table><thead><tr><th>HSN/SAC</th><th class="r">GST %</th><th class="r">Taxable</th><th class="r">CGST</th><th class="r">SGST</th><th class="r">IGST</th><th class="r">Total Tax</th></tr></thead>
      <tbody>${hsnRows.map((r) => `<tr><td class="mono">${escHtml(r.hsnSac)}</td><td class="r mono">${r.gstRate}%</td><td class="r mono">${fmtPlain(r.taxableValue)}</td><td class="r mono">${fmtPlain(r.cgstAmount)}</td><td class="r mono">${fmtPlain(r.sgstAmount)}</td><td class="r mono">${fmtPlain(r.igstAmount)}</td><td class="r mono"><b>${fmtPlain(r.totalTax)}</b></td></tr>`).join("")}</tbody></table>
    ` : ""}
    <div class="sig">
      <div style="max-width:60%">
        <div class="lbl">Terms & Conditions</div>
        ${doc.notes ? `<div style="margin-bottom:4px"><b>Note:</b> ${escHtml(doc.notes)}</div>` : ""}
        <div style="color:#475569;white-space:pre-line;font-size:10.5px">${escHtml(fs.terms || "")}</div>
      </div>
      <div style="text-align:right;min-width:190px">
        <div style="font-weight:700;margin-bottom:40px">For ${escHtml(sellerName)}</div>
        <div style="border-top:1px solid #94a3b8;padding-top:4px;font-size:11px;color:#475569">Authorised Signatory</div>
      </div>
    </div>
  </div></body></html>`;
}

export function buildPartyStatementHtml(ledger, firmName) {
  const balText = ledger.closingBalance >= 0
    ? `Receivable (Dr): ${fmtInr(ledger.closingBalance)}`
    : `Payable / Adv (Cr): ${fmtInr(-ledger.closingBalance)}`;
  return `<!doctype html><html><head><meta charset="utf-8"><title>Ledger — ${escHtml(ledger.party.name)}</title>
  <style>body{font-family:Inter,Arial,sans-serif;padding:24px;color:#0f172a;font-size:12px}
  table{width:100%;border-collapse:collapse;margin-top:14px}th{background:#0f172a;color:#fff;padding:8px;text-align:left;font-size:10.5px}
  td{padding:7px 8px;border-bottom:1px solid #e2e8f0}.r{text-align:right;font-family:ui-monospace,Consolas,monospace}</style></head><body>
  <h2 style="margin:0">Account Statement / Ledger</h2>
  <p style="color:#475569;margin:4px 0"><b>${escHtml(firmName)}</b> · Party: <b>${escHtml(ledger.party.name)}</b> ${ledger.party.gstin ? `(${escHtml(ledger.party.gstin)})` : ""}</p>
  <p style="color:#059669;font-weight:800;margin:4px 0">${escHtml(balText)}</p>
  <table><thead><tr><th>Date</th><th>Ref No.</th><th>Description</th><th class="r">Debit (₹)</th><th class="r">Credit (₹)</th><th class="r">Balance (₹)</th></tr></thead>
  <tbody>${ledger.entries.map((e) => `<tr><td>${escHtml(e.date)}</td><td>${escHtml(e.refNumber)}</td><td>${escHtml(e.description)}</td><td class="r">${e.debit > 0 ? fmtPlain(e.debit) : "—"}</td><td class="r">${e.credit > 0 ? fmtPlain(e.credit) : "—"}</td><td class="r"><b>${fmtPlain(e.runningBalance)}</b></td></tr>`).join("")}</tbody></table>
  </body></html>`;
}

function cleanImpText(raw) {
  if (raw === null || raw === undefined) return "";
  return String(raw)
    .replace(/\u00A0/g, " ")
    .replace(/\t/g, " ")
    .split("\n")
    .map((l) => l.replace(/[ \t\x0B\f\r]+/g, " ").trim())
    .join("\n")
    .replace(/\n{3,}/g, "\n\n")
    .trim();
}

function stripImpHtml(raw) {
  if (raw === null || raw === undefined) return "";
  return cleanImpText(
    String(raw)
      .replace(/\r\n/g, "\n")
      .replace(/\r/g, "\n")
      .replace(/<br\s*\/?>|<\/p>|<\/div>|<\/li>/gi, "\n")
      .replace(/<[^>]+>/g, "")
      .replace(/&nbsp;/g, " ")
      .replace(/&amp;/g, "&")
      .replace(/&lt;/g, "<")
      .replace(/&gt;/g, ">")
      .replace(/&quot;/g, '"')
      .replace(/&#39;/g, "'")
  );
}

const normImpKey = (s) => cleanImpText(s).toLowerCase().replace(/[^a-z0-9]/g, "");

function inferStateFromNameOrGstin(gstin, stateName, fallback = "27") {
  const g = cleanImpText(gstin).toUpperCase();
  if (/^\d{2}/.test(g)) return g.slice(0, 2);
  const sn = cleanImpText(stateName).toLowerCase();
  if (sn) {
    const exact = INDIAN_STATES.find(([, n]) => n.toLowerCase() === sn);
    if (exact) return exact[0];
    const partial = INDIAN_STATES.find(([, n]) => n.toLowerCase().includes(sn) || sn.includes(n.toLowerCase()));
    if (partial) return partial[0];
  }
  return String(fallback || "27").padStart(2, "0").slice(0, 2);
}

export function isFreeGstBackup(parsed) {
  if (!parsed || typeof parsed !== "object") return false;
  if (parsed.__freegstbill_backup === true) return true;
  const hasBills = Array.isArray(parsed.bills);
  const hasCore = Boolean(parsed.profile || Array.isArray(parsed.profiles) || Array.isArray(parsed.clients) || Array.isArray(parsed.products));
  return hasBills && hasCore;
}

export function buildFreeGstImportPlan(root, existingGst, firms = [], preferredFirmId = "") {
  if (!isFreeGstBackup(root)) throw new Error("Not a valid Free-GST-Billing-Software JSON backup.");
  const now = Date.now();
  const warnings = [];
  const sourceVersion = cleanImpText(root.version) || "unknown";
  const exportedAt = cleanImpText(root.exportedAt);
  const meta = root.meta || {};

  const matchFirm = (sp) => {
    if (!firms.length) return null;
    const g = cleanImpText(sp?.gstin).toUpperCase();
    if (g) {
      const hit = firms.find((f) => String(f.gstNumber || "").trim().toUpperCase() === g);
      if (hit) return hit;
    }
    const nk = normImpKey(sp?.businessName);
    if (nk) {
      const hit = firms.find((f) => normImpKey(f.companyName) === nk);
      if (hit) return hit;
      const partial = firms.find((f) => {
        const fn = normImpKey(f.companyName);
        return fn && (fn.includes(nk) || nk.includes(fn));
      });
      if (partial) return partial;
    }
    return firms.find((f) => f.id === preferredFirmId) || firms[0];
  };

  const srcProfiles = Array.isArray(root.profiles) && root.profiles.length
    ? root.profiles
    : (root.profile ? [root.profile] : []);
  const primarySrc = srcProfiles[0] || null;
  const primaryFirm = matchFirm(primarySrc);
  const primaryFirmId = primaryFirm?.id || preferredFirmId || "utility";

  const templates = Array.isArray(root.termsTemplates) ? root.termsTemplates : [];
  const bizGstin = cleanImpText(primarySrc?.gstin).toUpperCase();
  const bizName = cleanImpText(primarySrc?.businessName).toLowerCase();
  const prefTplId = meta[`defaultTermsId@@${bizGstin}`] || meta[`defaultTermsId@@NAME:${bizName}`] || "default";
  const tplHit = templates.find((t) => t?.id === prefTplId) || templates.find((t) => stripImpHtml(t?.content));
  const defaultTerms = tplHit ? stripImpHtml(tplHit.content) : "";

  const settingsByFirm = { ...(existingGst.settings?.byFirm || {}) };
  let firmsUpdated = 0;
  for (const sp of srcProfiles) {
    const tf = matchFirm(sp);
    const tid = tf?.id || primaryFirmId;
    const cur = settingsByFirm[tid] || getFirmSettings(existingGst.settings, tid, tf?.gstNumber || "");
    const gstin = cleanImpText(sp?.gstin).toUpperCase();
    settingsByFirm[tid] = {
      ...cur,
      firmId: tid,
      stateCode: inferStateFromNameOrGstin(gstin, sp?.state, cur.stateCode),
      bankName: cleanImpText(sp?.bankName) || cur.bankName,
      bankAccountNumber: cleanImpText(sp?.accountNumber) || cur.bankAccountNumber,
      bankIfsc: cleanImpText(sp?.ifsc).toUpperCase() || cur.bankIfsc,
      upiId: cleanImpText(sp?.upiId) || cur.upiId,
      terms: defaultTerms || cur.terms
    };
    firmsUpdated++;
  }

  const mergedParties = [...(existingGst.parties || [])];
  const partyByKey = new Map();
  const partyByGstin = new Map();
  for (const p of mergedParties) {
    partyByKey.set(`${p.type}|${normImpKey(p.name)}`, p);
    if (p.gstin) partyByGstin.set(`${p.type}|${String(p.gstin).trim().toUpperCase()}`, p);
  }
  let partiesAdded = 0;
  let duplicatesSkipped = 0;

  const ingestParties = (arr, type) => {
    for (const obj of Array.isArray(arr) ? arr : []) {
      const name = cleanImpText(obj?.name);
      if (!name) continue;
      const gstin = cleanImpText(obj?.gstin).toUpperCase();
      const gk = gstin ? `${type}|${gstin}` : "";
      const nk = `${type}|${normImpKey(name)}`;
      if ((gk && partyByGstin.has(gk)) || partyByKey.has(nk)) { duplicatesSkipped++; continue; }
      const addr = [cleanImpText(obj?.address), cleanImpText(obj?.city), cleanImpText(obj?.pin) ? `- ${cleanImpText(obj.pin)}` : ""]
        .filter(Boolean).join(", ").replace(", - ", " - ");
      const created = {
        id: cleanImpText(obj?.id) || `pty_${Math.random().toString(36).slice(2, 10)}`,
        type, name, gstin,
        stateCode: inferStateFromNameOrGstin(gstin, obj?.state, "27"),
        phone: cleanImpText(obj?.phone),
        email: cleanImpText(obj?.email),
        address: addr,
        creditDays: parseInt(cleanImpText(obj?.creditDays), 10) || 30,
        openingBalance: round2(Math.max(0, Number(obj?.openingBalance) || 0)),
        openingIsDebit: cleanImpText(obj?.openingBalanceType).toLowerCase() !== "cr",
        notes: obj?.isSEZ ? "SEZ" : "",
        updatedAtMs: now
      };
      mergedParties.push(created);
      partyByKey.set(nk, created);
      if (gk) partyByGstin.set(gk, created);
      partiesAdded++;
    }
  };
  ingestParties(root.clients, "CUSTOMER");
  ingestParties(root.suppliers, "VENDOR");

  const mergedItems = [...(existingGst.items || [])];
  const itemByKey = new Map();
  const itemById = new Map();
  for (const it of mergedItems) {
    itemByKey.set(normImpKey(it.name), it);
    itemById.set(it.id, it);
  }
  let itemsAdded = 0;
  for (const obj of Array.isArray(root.products) ? root.products : []) {
    const name = cleanImpText(obj?.name);
    if (!name) continue;
    const nk = normImpKey(name);
    const sid = cleanImpText(obj?.id);
    if (itemByKey.has(nk)) {
      if (sid) itemById.set(sid, itemByKey.get(nk));
      duplicatesSkipped++;
      continue;
    }
    const isService = cleanImpText(obj?.kind).toLowerCase() === "service";
    const rawUnit = cleanImpText(obj?.unit);
    const created = {
      id: sid || `itm_${Math.random().toString(36).slice(2, 10)}`,
      type: isService ? "SERVICE" : "GOODS",
      name,
      hsnSac: cleanImpText(obj?.hsn) || (isService ? "9985" : ""),
      unit: (!rawUnit || rawUnit.toUpperCase() === "NA") ? (isService ? "Service" : "Nos") : rawUnit,
      salePrice: round2(Math.max(0, Number(obj?.sellingPrice) || Number(obj?.rate) || 0)),
      purchasePrice: round2(Math.max(0, Number(obj?.purchasePrice) || 0)),
      gstRate: Math.min(28, Math.max(0, Number(obj?.taxPercent) || 0)),
      openingStock: isService ? 0 : round2(Number(obj?.stock ?? obj?.openingStock) || 0),
      currentStock: isService ? 0 : round2(Number(obj?.stock ?? obj?.openingStock) || 0),
      lowStockThreshold: 5,
      description: stripImpHtml(obj?.description),
      updatedAtMs: now
    };
    mergedItems.push(created);
    itemByKey.set(nk, created);
    itemById.set(created.id, created);
    itemsAdded++;
  }

  const mapType = (raw) => {
    const v = cleanImpText(raw).toLowerCase();
    if (["quotation", "estimate", "quote"].includes(v)) return "QUOTATION";
    if (["bill-of-supply", "bill_of_supply", "composition", "bos"].includes(v)) return "BILL_OF_SUPPLY";
    if (["credit-note", "credit_note", "cn"].includes(v)) return "CREDIT_NOTE";
    if (["delivery-challan", "delivery_challan", "challan", "dc"].includes(v)) return "DELIVERY_CHALLAN";
    return "TAX_INVOICE";
  };
  const mapPayMode = (raw) => {
    const v = cleanImpText(raw).toLowerCase();
    if (v.includes("upi") || v.includes("gpay") || v.includes("phonepe") || v.includes("paytm")) return "UPI";
    if (v.includes("cash")) return "CASH";
    if (v.includes("cheque") || v.includes("check")) return "CHEQUE";
    return "BANK_NEFT";
  };
  const parseSeq = (docNo) => {
    const m = String(docNo || "").trim().match(/(\d+)\s*$/);
    return m ? parseInt(m[1], 10) : 0;
  };

  const mergedDocuments = [...(existingGst.documents || [])];
  const existingDocKeys = new Set(mergedDocuments.map((d) => `${d.firmId}|${normImpKey(d.docNumber)}`));
  const docByNum = new Map(mergedDocuments.map((d) => [normImpKey(d.docNumber), d]));
  const touchedFyKeys = new Set();
  const sampleDocNumbers = [];
  const maxSeqMap = {};
  let docsAdded = 0;

  const mergedPayments = [...(existingGst.payments || [])];
  const existingPayIds = new Set(mergedPayments.map((p) => p.id));
  let paymentsAdded = 0;

  for (const bill of Array.isArray(root.bills) ? root.bills : []) {
    const data = bill?.data || {};
    const billProf = data.profile || primarySrc;
    const tf = matchFirm(billProf) || primaryFirm;
    const firmId = tf?.id || primaryFirmId;
    const firmName = tf?.companyName || cleanImpText(billProf?.businessName) || "Primary Firm";
    const firmGstin = cleanImpText(billProf?.gstin).toUpperCase() || tf?.gstNumber || "";
    const firmStateCode = inferStateFromNameOrGstin(firmGstin, billProf?.state, "27");
    const details = data.details || {};
    const docNumber = cleanImpText(bill?.invoiceNumber) || cleanImpText(details.invoiceNumber) || cleanImpText(bill?.id);
    const dk = `${firmId}|${normImpKey(docNumber)}`;
    if (docNumber && existingDocKeys.has(dk)) { duplicatesSkipped++; continue; }

    const issueDate = (cleanImpText(bill?.invoiceDate) || cleanImpText(details.invoiceDate) || exportedAt).slice(0, 10);
    const fyKey = financialYearKey(issueDate);
    const docType = mapType(bill?.invoiceType || data.invoiceType);
    const clientObj = data.client || {};
    const pName = cleanImpText(clientObj.name) || cleanImpText(bill?.clientName);
    const pGstin = cleanImpText(clientObj.gstin).toUpperCase();
    const matchedParty = (pGstin ? partyByGstin.get(`CUSTOMER|${pGstin}`) : null) || partyByKey.get(`CUSTOMER|${normImpKey(pName)}`);
    const posCode = inferStateFromNameOrGstin(pGstin, cleanImpText(details.placeOfSupply) || cleanImpText(clientObj.state), firmStateCode);
    const partyAddr = [cleanImpText(clientObj.address), cleanImpText(clientObj.city), cleanImpText(clientObj.pin) ? `- ${cleanImpText(clientObj.pin)}` : ""]
      .filter(Boolean).join(", ").replace(", - ", " - ") || matchedParty?.address || "";

    const lineDescs = [];
    const lines = [];
    for (const l of Array.isArray(data.items) ? data.items : []) {
      const lname = cleanImpText(l?.name);
      if (!lname) continue;
      const mi = itemById.get(cleanImpText(l?.productId)) || itemByKey.get(normImpKey(lname));
      const desc = stripImpHtml(l?.description);
      if (desc) lineDescs.push(`• ${lname}: ${desc}`);
      const ru = cleanImpText(l?.unit);
      lines.push({
        itemId: mi?.id || cleanImpText(l?.productId),
        name: lname,
        itemType: mi?.type || "SERVICE",
        hsnSac: cleanImpText(l?.hsn) || mi?.hsnSac || "",
        quantity: Number(l?.quantity) >= 0 ? Number(l.quantity) : 1,
        unit: (!ru || ru.toUpperCase() === "NA") ? (mi?.unit || "Service") : ru,
        rate: Number(l?.rate) >= 0 ? Number(l.rate) : 0,
        discountPct: Number(l?.discount) || 0,
        gstRate: Number(l?.taxPercent) || 0
      });
    }
    if (!lines.length) { warnings.push(`Skipped ${docNumber} (no line items).`); continue; }

    const notes = [
      cleanImpText(details.workDetails),
      stripImpHtml(data.customNotes),
      stripImpHtml(data.internalNote) ? `Internal: ${stripImpHtml(data.internalNote)}` : "",
      lineDescs.join("\n")
    ].filter(Boolean).join("\n");

    const paidAmount = round2(Math.max(0, Number(bill?.paidAmount) || 0));
    const computed = computeDocumentTotals({
      id: `fgst_${normImpKey(docNumber) || Math.random().toString(36).slice(2, 10)}`,
      docType, docNumber, fyKey, firmId, firmName, firmGstin, firmStateCode,
      partyId: matchedParty?.id || "",
      partyName: matchedParty?.name || pName,
      partyGstin: pGstin,
      partyPhone: cleanImpText(clientObj.phone) || matchedParty?.phone || "",
      partyAddress: partyAddr,
      placeOfSupplyCode: posCode,
      issueDate,
      dueDate: cleanImpText(details.dueDate).slice(0, 10),
      linkedDocNumber: cleanImpText(details.originalInvoiceRef),
      isTaxInclusive: Boolean(data.taxInclusive),
      lines, paidAmount, notes,
      status: "SENT",
      updatedAtMs: now
    });
    const rawSt = cleanImpText(bill?.status).toLowerCase();
    computed.status = rawSt === "paid" ? "PAID"
      : rawSt.includes("partial") ? "PARTIAL"
      : rawSt === "draft" ? "DRAFT"
      : rawSt === "cancelled" || rawSt === "canceled" ? "CANCELLED"
      : rawSt === "converted" ? "CONVERTED"
      : resolveDocStatus(computed, new Date().toISOString().slice(0, 10));

    mergedDocuments.push(computed);
    existingDocKeys.add(dk);
    docByNum.set(normImpKey(docNumber), computed);
    touchedFyKeys.add(fyKey);
    if (sampleDocNumbers.length < 5) sampleDocNumbers.push(docNumber);
    docsAdded++;

    const seq = parseSeq(docNumber);
    if (seq > 0) {
      maxSeqMap[firmId] = maxSeqMap[firmId] || {};
      maxSeqMap[firmId][fyKey] = maxSeqMap[firmId][fyKey] || {};
      maxSeqMap[firmId][fyKey][docType] = Math.max(maxSeqMap[firmId][fyKey][docType] || 0, seq);
    }

    for (const [pi, po] of (Array.isArray(bill?.payments) ? bill.payments : []).entries()) {
      const amt = round2(Number(po?.amount) || 0);
      if (amt <= 0) continue;
      const pid = cleanImpText(po?.id) || `fpay_${normImpKey(docNumber)}_${pi}`;
      if (existingPayIds.has(pid)) continue;
      mergedPayments.push({
        id: pid,
        partyId: computed.partyId,
        partyName: computed.partyName,
        docId: computed.id,
        docNumber: computed.docNumber,
        firmId,
        direction: "RECEIPT_IN",
        amount: amt,
        mode: mapPayMode(po?.mode || po?.method),
        referenceNo: cleanImpText(po?.reference || po?.ref),
        paymentDate: cleanImpText(po?.date).slice(0, 10) || issueDate,
        note: cleanImpText(po?.note),
        updatedAtMs: now
      });
      existingPayIds.add(pid);
      paymentsAdded++;
    }
  }

  for (const r of Array.isArray(root.receipts) ? root.receipts : []) {
    const amt = round2(Number(r?.amount) || 0);
    if (amt <= 0) continue;
    const rid = cleanImpText(r?.id) || `frcp_${Math.random().toString(36).slice(2, 10)}`;
    if (existingPayIds.has(rid)) { duplicatesSkipped++; continue; }
    const refNo = cleanImpText(r?.invoiceNumber || r?.billId);
    const linked = refNo ? docByNum.get(normImpKey(refNo)) : null;
    const pname = cleanImpText(r?.clientName || r?.partyName) || linked?.partyName || "";
    mergedPayments.push({
      id: rid,
      partyId: linked?.partyId || partyByKey.get(`CUSTOMER|${normImpKey(pname)}`)?.id || "",
      partyName: pname,
      docId: linked?.id || "",
      docNumber: refNo,
      firmId: linked?.firmId || primaryFirmId,
      direction: "RECEIPT_IN",
      amount: amt,
      mode: mapPayMode(r?.mode || r?.method),
      referenceNo: cleanImpText(r?.receiptNumber || r?.reference),
      paymentDate: cleanImpText(r?.date).slice(0, 10) || exportedAt.slice(0, 10),
      note: stripImpHtml(r?.note || r?.notes),
      updatedAtMs: now
    });
    existingPayIds.add(rid);
    paymentsAdded++;
  }

  const metaCounter = Number(meta.counter_INV) || 0;
  const fallbackFy = financialYearKey(exportedAt.slice(0, 10) || mergedDocuments[0]?.issueDate || "2026-12-14");
  let highestSeq = 0;
  const fids = new Set([...Object.keys(maxSeqMap), primaryFirmId]);
  for (const fid of fids) {
    const fs = settingsByFirm[fid] || getFirmSettings(existingGst.settings, fid);
    const counters = { ...(fs.countersByFy || {}) };
    const fyObj = maxSeqMap[fid] || {};
    for (const [fy, dtMap] of Object.entries(fyObj)) {
      counters[fy] = { ...(counters[fy] || {}) };
      for (const [dt, seq] of Object.entries(dtMap)) {
        const next = Math.max(Number(counters[fy][dt]) || 0, seq);
        counters[fy][dt] = next;
        if (dt === "TAX_INVOICE" && next > highestSeq) highestSeq = next;
      }
    }
    if (fid === primaryFirmId && metaCounter > 0) {
      const fyMeta = Object.keys(fyObj).sort().pop() || fallbackFy;
      counters[fyMeta] = { ...(counters[fyMeta] || {}) };
      const next = Math.max(Number(counters[fyMeta].TAX_INVOICE) || 0, metaCounter);
      counters[fyMeta].TAX_INVOICE = next;
      if (next > highestSeq) highestSeq = next;
    }
    settingsByFirm[fid] = { ...fs, firmId: fid, countersByFy: counters };
  }

  if (Array.isArray(root.expenses) && root.expenses.length) warnings.push(`${root.expenses.length} expense entry(ies) skipped.`);
  if (Array.isArray(root.purchases) && root.purchases.length) warnings.push(`${root.purchases.length} purchase entry(ies) skipped.`);

  return {
    sourceVersion,
    exportedAt,
    targetFirmName: primaryFirm?.companyName || cleanImpText(primarySrc?.businessName) || "Primary Firm",
    firmsUpdated,
    partiesAdded,
    itemsAdded,
    docsAdded,
    paymentsAdded,
    duplicatesSkipped,
    nextInvoiceSeq: highestSeq + 1,
    warnings,
    sampleDocNumbers,
    touchedFyKeys: [...touchedFyKeys],
    mergedSettings: { ...(existingGst.settings || {}), byFirm: settingsByFirm, updatedAtMs: now },
    mergedParties,
    mergedItems,
    mergedDocuments,
    mergedPayments
  };
}

