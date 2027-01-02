// CrewBook v5.0 — Pure GST Tax, Indian Numbering, Stock Ledger & Multi-Layout Print Engine
// Field schema matches Android GstBillingModels.kt / GstTaxEngine.kt 1:1 for live cloud sync.
import {
  INVOICE_LAYOUTS,
  INVOICE_THEMES,
  MULTI_LAYOUT_INVOICE_CSS,
  normalizeLayoutId,
  getThemePalette,
  renderInvoiceInnerHtml,
  renderInvoicePrintHtml
} from "./gst-templates.js";

export { INVOICE_LAYOUTS, INVOICE_THEMES, normalizeLayoutId, getThemePalette };

export const GST_DOC_ID_SETTINGS = "cb_gst_settings";
export const GST_DOC_ID_PARTIES = "cb_gst_parties";
export const GST_DOC_ID_ITEMS = "cb_gst_items";
export const GST_DOC_ID_PAYMENTS = "cb_gst_payments";
export const GST_DOC_ID_STOCK_LOG = "cb_gst_stock_log";
export const GST_DOC_ID_PURCHASE_ORDERS = "cb_gst_purchase_orders";
export const GST_DOC_ID_PURCHASES = "cb_gst_purchases";
export const GST_DOC_ID_DEBIT_NOTES = "cb_gst_debit_notes";
export const GST_DOC_PREFIX_DOCS = "cb_gst_docs_";
export const GST_INTERNAL_PREFIX = "cb_gst_";
export const GST_MAX_SHARD_BYTES = 950000;

export const UT_WITHOUT_LEGISLATURE = new Set(["04", "26", "31", "35", "38"]);
export const ADJUSTMENT_REASONS = ["Damaged", "Lost / Missing", "Found / Surplus", "Count Correction", "Opening Stock"];

export const GST_DOC_TYPES = [
  { id: "TAX_INVOICE", label: "Tax Invoice", shortLabel: "Invoice", prefix: "INV", appliesGst: true, stockOut: true, stockReturn: false, affectsRec: true, tracksPayment: true, showsCopyStamp: true, isCore: true },
  { id: "BILL_OF_SUPPLY", label: "Bill of Supply", shortLabel: "Bill", prefix: "BOS", appliesGst: false, stockOut: true, stockReturn: false, affectsRec: true, tracksPayment: true, showsCopyStamp: true, isCore: true },
  { id: "QUOTATION", label: "Quotation / Estimate", shortLabel: "Quote", prefix: "QT", appliesGst: true, stockOut: false, stockReturn: false, affectsRec: false, tracksPayment: false, showsCopyStamp: false, isCore: true },
  { id: "DELIVERY_CHALLAN", label: "Delivery Challan", shortLabel: "DC", prefix: "DC", appliesGst: false, stockOut: true, stockReturn: false, affectsRec: false, tracksPayment: false, showsCopyStamp: true, isCore: true },
  { id: "SALES_ORDER", label: "Sales Order", shortLabel: "SO", prefix: "SO", appliesGst: true, stockOut: false, stockReturn: false, affectsRec: false, tracksPayment: false, showsCopyStamp: false, isCore: false },
  { id: "PROFORMA", label: "Proforma Invoice", shortLabel: "Proforma", prefix: "EST", appliesGst: true, stockOut: false, stockReturn: false, affectsRec: false, tracksPayment: false, showsCopyStamp: false, isCore: false },
  { id: "CREDIT_NOTE", label: "Credit Note", shortLabel: "CN", prefix: "CN", appliesGst: true, stockOut: false, stockReturn: true, affectsRec: true, tracksPayment: false, showsCopyStamp: true, isCore: false }
];

export const GST_CORE_DOC_TYPES = GST_DOC_TYPES.filter((t) => t.isCore);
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

const MONTHS_SHORT = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];

export function formatDisplayDate(isoDate, fmt = "dd-mon-yyyy") {
  const clean = String(isoDate || "").trim().slice(0, 10);
  const p = clean.split("-");
  if (p.length !== 3) return clean;
  const y = p[0];
  const m = parseInt(p[1], 10);
  const d = parseInt(p[2], 10);
  if (!m || m < 1 || m > 12 || !d) return clean;
  const dd = String(d).padStart(2, "0");
  const mm = String(m).padStart(2, "0");
  const f = String(fmt || "dd-mon-yyyy").toLowerCase();
  if (f === "dd/mm/yyyy") return `${dd}/${mm}/${y}`;
  if (f === "yyyy-mm-dd") return clean;
  return `${dd}-${MONTHS_SHORT[m - 1]}-${y}`;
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

const GSTIN_CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
export function gstinChecksumOk(gstin) {
  const s = String(gstin || "").trim().toUpperCase();
  if (s.length !== 15) return false;
  let sum = 0;
  for (let i = 0; i < 14; i++) {
    const val = GSTIN_CHARS.indexOf(s[i]);
    if (val < 0) return false;
    const prod = val * (i % 2 === 0 ? 1 : 2);
    sum += Math.floor(prod / 36) + (prod % 36);
  }
  const check = (36 - (sum % 36)) % 36;
  return GSTIN_CHARS[check] === s[14];
}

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
  if (!INDIAN_STATES.some(([c]) => c === st)) {
    return { valid: false, message: `Unknown state code "${st}"`, stateCode: "" };
  }
  if (!gstinChecksumOk(clean)) {
    return { valid: true, message: `Format OK (verify check digit) · ${stateLabelForCode(st)}`, stateCode: st };
  }
  return { valid: true, message: `Valid GSTIN · ${stateLabelForCode(st)}`, stateCode: st };
}

export function buildInvoiceShareText(doc, firm, fs) {
  const seller = firm?.companyName || doc.firmName || "Our Firm";
  const meta = GST_DOC_TYPE_MAP[doc.docType] || GST_DOC_TYPES[0];
  const due = Math.max(0, round2((Number(doc.grandTotal) || 0) - (Number(doc.paidAmount) || 0)));
  const lines = [
    `*${meta.label}* — ${doc.docNumber || "DRAFT"}`,
    `From: ${seller}`,
    `To: ${doc.partyName || "Client"}`,
    `Date: ${formatDisplayDate(doc.issueDate, fs?.dateFormat || "dd-mon-yyyy")}`,
    `Total: ${fmtInr(doc.grandTotal)}`
  ];
  if (meta.tracksPayment !== false && Number(doc.paidAmount) > 0.01) lines.push(`Paid: ${fmtInr(doc.paidAmount)}`);
  if (meta.tracksPayment !== false && due > 0.5) lines.push(`Balance Due: ${fmtInr(due)}`);
  if (fs?.upiId && due > 0.5 && meta.tracksPayment !== false) {
    lines.push(`Pay via UPI: ${fs.upiId}`);
    lines.push(buildUpiPaymentUri(fs.upiId, seller, due, doc.docNumber));
  }
  lines.push("", "Thank you for your business!");
  return lines.join("\n");
}

export function buildEmailSubject(doc, firm) {
  const seller = firm?.companyName || doc.firmName || "CrewBook";
  const meta = GST_DOC_TYPE_MAP[doc.docType] || GST_DOC_TYPES[0];
  return `${meta.label} ${doc.docNumber || ""} from ${seller}`.trim();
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
    businessType: "SERVICE_PROVIDER",
    stateCode: inferStateCode(gstNumber, "27"),
    invoicePrefix: "INV",
    quotationPrefix: "QT",
    soPrefix: "SO",
    proformaPrefix: "EST",
    bosPrefix: "BOS",
    creditNotePrefix: "CN",
    challanPrefix: "DC",
    poPrefix: "PO",
    dnPrefix: "DN",
    brandPrefix: "",
    separator: "/",
    showFinYear: true,
    numberFormatMode: "branded",
    padDigits: 4,
    startNumber: 1,
    dateFormat: "dd-mon-yyyy",
    pdfTemplate: "executive",
    invoiceTheme: "warm_stone",
    roundOffMode: "nearest",
    lowStockThreshold: 5,
    showBankDetails: true,
    showAmountWords: true,
    showTaxInWords: false,
    showDueDate: true,
    showItemUnit: true,
    showTerms: true,
    showNotes: true,
    showHsnSummary: false,
    showDeclaration: false,
    showCustomerSeal: false,
    showSystemGeneratedNote: false,
    showUpi: false,
    showRoundOff: true,
    openingCashBalance: 0,
    openingBankBalance: 0,
    openingBalanceDate: "",
    bankName: "",
    bankAccountName: "",
    bankAccountNumber: "",
    bankAccountType: "CURRENT",
    bankIfsc: "",
    upiId: "",
    terms: "1. Payment due within 30 days of invoice date.\n2. Subject to local jurisdiction.",
    declaration: "We declare that this invoice shows the actual price of the goods/services described and that all particulars are true and correct.",
    signatureLabel: "AUTHORIZED SIGNATORY",
    gstSlabsCsv: "0,5,18,40",
    includeLegacySlabs: false,
    defaultGstRate: 18,
    ewayThreshold: 50000,
    tds194cIndPct: 1,
    tds194cCoPct: 2,
    clientPosJson: "",
    filingChecksJson: "",
    countersByFy: {}
  };
}

export function getFirmSettings(settings, firmId, gstNumber = "") {
  const base = defaultFirmSettings(firmId, gstNumber);
  const existing = settings?.byFirm?.[firmId];
  return existing ? { ...base, ...existing } : base;
}

function computeRoundOff(rawTotal, mode = "nearest", manual = null) {
  if (manual !== null && manual !== undefined && manual !== "" && Number.isFinite(Number(manual))) return round2(Number(manual));
  const m = String(mode || "nearest").toLowerCase();
  if (m === "none" || m === "off" || m === "exact") return 0;
  const rounded = m === "up" ? Math.ceil(rawTotal) : m === "down" ? Math.floor(rawTotal) : Math.round(rawTotal);
  return round2(rounded - rawTotal);
}

export function computeLine(line, docType, interState, isTaxInclusive = false, intraUt = false, billDiscShare = 0) {
  const meta = GST_DOC_TYPE_MAP[docType] || GST_DOC_TYPES[0];
  const qty = Number.isFinite(Number(line.quantity)) && Number(line.quantity) >= 0 ? Number(line.quantity) : 0;
  const rate = Number.isFinite(Number(line.rate)) && Number(line.rate) >= 0 ? Number(line.rate) : 0;
  const discType = line.discountType === "fixed" ? "fixed" : "percent";
  const discVal = Math.max(0, Number(line.discountValue !== undefined ? line.discountValue : line.discountPct) || 0);
  const discPct = discType === "percent" ? Math.min(100, discVal) : 0;
  const gstRate = meta.appliesGst ? Math.max(0, Math.min(28, Number(line.gstRate) || 0)) : 0;

  const gross = round2(qty * rate);
  const discAmt = discType === "fixed" ? round2(Math.min(gross, discVal)) : round2(gross * (discPct / 100));
  const netEntered = round2(Math.max(0, gross - discAmt));
  const afterPreDisc = round2(Math.max(0, netEntered - Math.max(0, Number(billDiscShare) || 0)));
  const taxable = (isTaxInclusive && meta.appliesGst && gstRate > 0)
    ? round2(afterPreDisc / (1 + gstRate / 100))
    : afterPreDisc;

  let cgstRate = 0, sgstRate = 0, utgstRate = 0, igstRate = 0;
  let cgstAmount = 0, sgstAmount = 0, utgstAmount = 0, igstAmount = 0;

  if (meta.appliesGst && gstRate > 0) {
    if (interState) {
      igstRate = gstRate;
      igstAmount = isTaxInclusive ? round2(afterPreDisc - taxable) : round2(taxable * gstRate / 100);
    } else {
      const half = round2(gstRate / 2);
      const totalTax = isTaxInclusive ? round2(afterPreDisc - taxable) : round2(taxable * gstRate / 100);
      const taxPaise = Math.round(totalTax * 100);
      const firstHalf = Math.ceil(taxPaise / 2) / 100;
      const secondHalf = round2(totalTax - firstHalf);
      cgstRate = half;
      cgstAmount = firstHalf;
      if (intraUt) {
        utgstRate = half;
        utgstAmount = secondHalf;
      } else {
        sgstRate = half;
        sgstAmount = secondHalf;
      }
    }
  }

  return {
    ...line,
    itemId: line.itemId || "",
    name: String(line.name || ""),
    description: String(line.description || ""),
    itemType: line.itemType === "GOODS" ? "GOODS" : "SERVICE",
    hsnSac: String(line.hsnSac || ""),
    quantity: qty,
    unit: String(line.unit ?? ""),
    baseUnit: String(line.baseUnit || line.unit || ""),
    altUnitUsed: Boolean(line.altUnitUsed),
    unitFactor: Number(line.unitFactor) > 0 ? Number(line.unitFactor) : 1,
    freeQty: Math.max(0, Number(line.freeQty) || 0),
    serialNo: String(line.serialNo || ""),
    returnCondition: line.returnCondition === "Damaged" ? "Damaged" : "Good",
    rate,
    discountType: discType,
    discountValue: discVal,
    discountPct: discPct,
    billDiscShare: round2(Number(billDiscShare) || 0),
    gstRate,
    grossAmount: gross,
    discountAmount: discAmt,
    taxableValue: taxable,
    cgstRate,
    cgstAmount,
    sgstRate,
    sgstAmount,
    utgstRate,
    utgstAmount,
    igstRate,
    igstAmount,
    lineTotal: round2(taxable + cgstAmount + sgstAmount + utgstAmount + igstAmount)
  };
}

export function computeDocumentTotals(doc) {
  const sellerState = inferStateCode(doc.firmGstin, doc.firmStateCode || "27");
  const posState = String(doc.placeOfSupplyCode || sellerState).trim().padStart(2, "0");
  const interState = sellerState !== posState;
  const intraUt = !interState && UT_WITHOUT_LEGISLATURE.has(posState);
  const inclusive = Boolean(doc.isTaxInclusive);
  const rawLines = doc.lines || [];

  const preSum = round2(rawLines.reduce((s, l) => {
    const g = (Number(l.quantity) || 0) * (Number(l.rate) || 0);
    const d = l.discountType === "fixed" ? Math.min(g, Number(l.discountValue) || 0) : g * ((Number(l.discountValue !== undefined ? l.discountValue : l.discountPct) || 0) / 100);
    return s + Math.max(0, g - d);
  }, 0));

  const billDiscType = doc.billDiscountType === "percent" ? "percent" : "fixed";
  const billDiscVal = Math.max(0, Number(doc.billDiscountValue) || 0);
  const billDiscBeforeGst = Boolean(doc.billDiscountBeforeGst);
  const billDiscAmt = billDiscVal > 0 ? round2(Math.min(preSum, billDiscType === "percent" ? preSum * Math.min(100, billDiscVal) / 100 : billDiscVal)) : 0;

  let shares = rawLines.map(() => 0);
  if (billDiscBeforeGst && billDiscAmt > 0 && preSum > 0) {
    let remPaise = Math.round(billDiscAmt * 100);
    shares = rawLines.map((l, i) => {
      if (i === rawLines.length - 1) return round2(Math.max(0, remPaise) / 100);
      const g = (Number(l.quantity) || 0) * (Number(l.rate) || 0);
      const share = Math.round(billDiscAmt * (g / preSum) * 100);
      remPaise -= share;
      return round2(Math.max(0, share) / 100);
    });
  }

  const lines = rawLines.map((l, i) => computeLine(l, doc.docType, interState, inclusive, intraUt, shares[i]));
  const subtotal = round2(lines.reduce((s, l) => s + l.grossAmount, 0));
  const discountTotal = round2(lines.reduce((s, l) => s + l.discountAmount, 0));
  const taxableTotal = round2(lines.reduce((s, l) => s + l.taxableValue, 0));
  const cgstTotal = round2(lines.reduce((s, l) => s + l.cgstAmount, 0));
  const sgstTotal = round2(lines.reduce((s, l) => s + l.sgstAmount, 0));
  const utgstTotal = round2(lines.reduce((s, l) => s + l.utgstAmount, 0));
  const igstTotal = round2(lines.reduce((s, l) => s + l.igstAmount, 0));

  const postDisc = billDiscBeforeGst ? 0 : billDiscAmt;
  const rawGrand = round2(Math.max(0, taxableTotal + cgstTotal + sgstTotal + utgstTotal + igstTotal - postDisc));
  const roundOff = computeRoundOff(rawGrand, doc.roundOffMode || "nearest", doc.roundOffManual);
  const grandTotal = round2(rawGrand + roundOff);
  const estProfit = round2(lines.reduce((s, l) => {
    const cost = (Number(l.purchaseCost) || 0) * ((Number(l.quantity) || 0) + (Number(l.freeQty) || 0)) * (Number(l.unitFactor) || 1);
    return s + (cost > 0 ? l.taxableValue - cost : 0);
  }, 0));
  const fyKey = doc.fyKey || financialYearKey(doc.issueDate);

  return {
    ...doc,
    fyKey,
    firmStateCode: sellerState,
    placeOfSupplyCode: posState,
    isInterState: interState,
    isIntraUt: intraUt,
    isTaxInclusive: inclusive,
    billDiscountType: billDiscType,
    billDiscountValue: billDiscVal,
    billDiscountBeforeGst: billDiscBeforeGst,
    billDiscountAmount: billDiscAmt,
    lines,
    subtotal,
    discountTotal,
    taxableTotal,
    cgstTotal,
    sgstTotal,
    utgstTotal,
    igstTotal,
    roundOff,
    grandTotal,
    estimatedProfit: estProfit,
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

function formatDocNumberParts(fs, docType, fyKey, seq) {
  const meta = GST_DOC_TYPE_MAP[docType] || GST_DOC_TYPES[0];
  const sep = fs.separator === "-" ? "-" : "/";
  const pad = Math.min(6, Math.max(1, parseInt(fs.padDigits, 10) || 4));
  const seqStr = String(seq).padStart(pad, "0");
  const typePrefix = String(
    docType === "TAX_INVOICE" ? fs.invoicePrefix
      : docType === "QUOTATION" ? fs.quotationPrefix
      : docType === "SALES_ORDER" ? fs.soPrefix
      : docType === "PROFORMA" ? fs.proformaPrefix
      : docType === "BILL_OF_SUPPLY" ? fs.bosPrefix
      : docType === "CREDIT_NOTE" ? fs.creditNotePrefix
      : docType === "PO" ? fs.poPrefix
      : docType === "DN" ? fs.dnPrefix
      : fs.challanPrefix || meta.prefix
  ).trim().toUpperCase() || meta.prefix || docType;
  const brand = String(fs.brandPrefix || "").trim().toUpperCase();
  const head = (docType === "TAX_INVOICE" && brand) ? brand : typePrefix;
  const parts = [];
  if (head) parts.push(head);
  if (fs.showFinYear !== false && fs.numberFormatMode !== "sequential" && fyKey) parts.push(fyKey);
  parts.push(seqStr);
  return parts.join(sep);
}

export function peekNextDocNumber(firmSettings, docType, fyKey) {
  const fs = { ...defaultFirmSettings(""), ...(firmSettings || {}) };
  const current = Number(fs.countersByFy?.[fyKey]?.[docType]) || 0;
  const nextSeq = Math.max(current + 1, Math.max(1, parseInt(fs.startNumber, 10) || 1));
  return formatDocNumberParts(fs, docType, fyKey, nextSeq);
}

export function parseTrailingDocSeq(docNumber) {
  const m = String(docNumber || "").trim().match(/(\d+)\s*$/);
  return m ? parseInt(m[1], 10) : 0;
}

export function raiseCounterIfHigher(firmSettings, docType, fyKey, typedNumber) {
  const fs = { ...defaultFirmSettings(""), ...(firmSettings || {}) };
  const seq = parseTrailingDocSeq(typedNumber);
  if (seq <= 0) return fs;
  const current = Number(fs.countersByFy?.[fyKey]?.[docType]) || 0;
  if (seq <= current) return fs;
  const countersByFy = { ...(fs.countersByFy || {}) };
  countersByFy[fyKey] = { ...(countersByFy[fyKey] || {}), [docType]: seq };
  return { ...fs, countersByFy };
}

export function nextDocNumber(firmSettings, _shortCode, docType, fyKey) {
  const fs = { ...defaultFirmSettings(""), ...(firmSettings || {}) };
  const countersByFy = { ...(fs.countersByFy || {}) };
  const fyMap = { ...(countersByFy[fyKey] || {}) };
  const current = Number(fyMap[docType]) || 0;
  const nextSeq = Math.max(current + 1, Math.max(1, parseInt(fs.startNumber, 10) || 1));
  fyMap[docType] = nextSeq;
  countersByFy[fyKey] = fyMap;
  const number = formatDocNumberParts(fs, docType, fyKey, nextSeq);
  return { number, firmSettings: { ...fs, countersByFy } };
}

export function stockEffectMap(doc, firmIsTrader = true) {
  if (!doc || !firmIsTrader || doc.status === "DRAFT" || doc.status === "CANCELLED") return {};
  const meta = GST_DOC_TYPE_MAP[doc.docType];
  if (!meta) return {};
  const sign = meta.stockOut ? -1 : meta.stockReturn ? 1 : 0;
  if (!sign) return {};
  const map = {};
  for (const l of doc.lines || []) {
    if (!l.itemId || l.itemType !== "GOODS" || l.isDeliveryCharge) continue;
    if (doc.docType === "CREDIT_NOTE" && l.returnCondition === "Damaged") continue;
    const effQty = ((Number(l.quantity) || 0) + Math.max(0, Number(l.freeQty) || 0)) * (Number(l.unitFactor) > 0 ? Number(l.unitFactor) : 1);
    if (effQty > 0) map[l.itemId] = round2((map[l.itemId] || 0) + sign * effQty);
  }
  return map;
}

export function computeStockDeltas(prevDoc, nextDoc, firmIsTrader = true) {
  const p = (prevDoc?.stockApplied && Object.keys(prevDoc.stockApplied).length > 0)
    ? prevDoc.stockApplied
    : stockEffectMap(prevDoc, firmIsTrader);
  const n = stockEffectMap(nextDoc, firmIsTrader);
  const ids = new Set([...Object.keys(p), ...Object.keys(n)]);
  const out = {};
  for (const id of ids) {
    const d = round2((n[id] || 0) - (p[id] || 0));
    if (Math.abs(d) > 0.0001) out[id] = d;
  }
  return out;
}

export function purchaseStockEffect(lines) {
  const map = {};
  for (const l of lines || []) {
    if (!l.itemId || l.itemType !== "GOODS" || l.isDeliveryCharge) continue;
    const q = ((Number(l.quantity) || 0) + Math.max(0, Number(l.freeQty) || 0)) * (Number(l.unitFactor) > 0 ? Number(l.unitFactor) : 1);
    if (q > 0) map[l.itemId] = round2((map[l.itemId] || 0) + q);
  }
  return map;
}

export function debitNoteStockEffect(lines) {
  const map = {};
  for (const l of lines || []) {
    if (!l.itemId || l.itemType !== "GOODS" || l.isDeliveryCharge) continue;
    const q = ((Number(l.quantity) || 0) + Math.max(0, Number(l.freeQty) || 0)) * (Number(l.unitFactor) > 0 ? Number(l.unitFactor) : 1);
    if (q > 0) map[l.itemId] = round2((map[l.itemId] || 0) - q);
  }
  return map;
}

export function mapDelta(fromMap = {}, toMap = {}) {
  const out = {};
  for (const id of new Set([...Object.keys(fromMap || {}), ...Object.keys(toMap || {})])) {
    const d = round2((Number(toMap[id]) || 0) - (Number(fromMap[id]) || 0));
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

function numToIndianWordsExec(num) {
  let n = Math.floor(Math.abs(num));
  if (n === 0) return "";
  const parts = [];
  const crores = Math.floor(n / 10000000);
  if (crores > 0) { parts.push(`${numToIndianWordsExec(crores)} Crore`); n %= 10000000; }
  const lakhs = Math.floor(n / 100000);
  if (lakhs > 0) { parts.push(`${twoDigitWords(lakhs)} Lakh`); n %= 100000; }
  const thousands = Math.floor(n / 1000);
  if (thousands > 0) { parts.push(`${twoDigitWords(thousands)} Thousand`); n %= 1000; }
  if (n > 0) {
    const h = Math.floor(n / 100);
    const rem = n % 100;
    if (h > 0 && rem > 0) parts.push(`${ONES[h]} Hundred And ${twoDigitWords(rem)}`);
    else if (h > 0) parts.push(`${ONES[h]} Hundred`);
    else parts.push(twoDigitWords(rem));
  }
  return parts.join(" ").trim();
}

export function amountInWordsExecutive(amount) {
  const n = Number(amount);
  if (!Number.isFinite(n) || n <= 0) return "Zero Rupees Only";
  const rounded = round2(Math.abs(n));
  const rupees = Math.floor(rounded);
  const paise = Math.round((rounded - rupees) * 100);
  const sign = n < 0 ? "Minus " : "";
  const rw = rupees === 0 ? "Zero" : numToIndianWordsExec(rupees);
  return paise > 0
    ? `${sign}${rw} Rupees And ${numToIndianWordsExec(paise)} Paise Only`
    : `${sign}${rw} Rupees Only`;
}

export function derivePanFromGstin(gstin) {
  const g = String(gstin || "").trim().toUpperCase();
  return g.length >= 12 ? g.slice(2, 12) : "";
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
      const row = map.get(key) || { hsnSac: hsn, gstRate: rate, totalQty: 0, taxableValue: 0, cgstAmount: 0, sgstAmount: 0, utgstAmount: 0, igstAmount: 0, totalTax: 0 };
      row.totalQty = round2(row.totalQty + sign * (Number(l.quantity) || 0));
      row.taxableValue = round2(row.taxableValue + sign * (Number(l.taxableValue) || 0));
      row.cgstAmount = round2(row.cgstAmount + sign * (Number(l.cgstAmount) || 0));
      row.sgstAmount = round2(row.sgstAmount + sign * (Number(l.sgstAmount) || 0));
      row.utgstAmount = round2(row.utgstAmount + sign * (Number(l.utgstAmount) || 0));
      row.igstAmount = round2(row.igstAmount + sign * (Number(l.igstAmount) || 0));
      row.totalTax = round2(row.cgstAmount + row.sgstAmount + row.utgstAmount + row.igstAmount);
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

export function computePartyLedger(party, allDocs, allPayments, allPurchases = [], allDebitNotes = []) {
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
  for (const pb of allPurchases || []) {
    if (pb.vendorId !== party.id || pb.status === "CANCELLED") continue;
    rows.push({
      date: pb.billDate || "",
      order: 1,
      refNumber: pb.billNumber || "PUR",
      description: `Purchase Bill${pb.vendorInvoiceNo ? ` · Ref ${pb.vendorInvoiceNo}` : ""}`,
      debit: 0,
      credit: round2(pb.grandTotal),
      isPayment: false
    });
  }
  for (const dn of allDebitNotes || []) {
    if (dn.vendorId !== party.id || dn.status === "CANCELLED") continue;
    rows.push({
      date: dn.issueDate || "",
      order: 1,
      refNumber: dn.noteNumber || "DN",
      description: `Debit Note${dn.linkedBillNumber ? ` · ${dn.linkedBillNumber}` : ""}`,
      debit: round2(dn.grandTotal),
      credit: 0,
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

export function isFirmTrader(settings, firmId = "") {
  const fs = firmId ? getFirmSettings(settings, firmId) : null;
  if (!fs) {
    const byFirm = settings?.byFirm || {};
    return Object.values(byFirm).some((x) => String(x?.businessType || "").toUpperCase() === "TRADER");
  }
  return String(fs.businessType || "SERVICE_PROVIDER").toUpperCase() === "TRADER";
}

export function computeGstKpis(gstState, firmId = "") {
  const today = new Date().toISOString().slice(0, 10);
  const fy = financialYearKey(today);
  const docs = (gstState.documents || []).filter((d) => !firmId || d.firmId === firmId);
  const billed = docs.filter(
    (d) => d.status !== "DRAFT" && d.status !== "CANCELLED" && (d.docType === "TAX_INVOICE" || d.docType === "BILL_OF_SUPPLY")
  );
  const fyDocs = billed.filter((d) => (d.fyKey || financialYearKey(d.issueDate)) === fy);
  const cnFy = docs
    .filter((d) => d.status !== "DRAFT" && d.status !== "CANCELLED" && d.docType === "CREDIT_NOTE" && (d.fyKey || financialYearKey(d.issueDate)) === fy)
    .reduce((s, d) => s + (Number(d.grandTotal) || 0), 0);
  const totalBilledFy = round2(Math.max(0, fyDocs.reduce((s, d) => s + (Number(d.grandTotal) || 0), 0) - cnFy));
  const totalCollectedFy = round2(fyDocs.reduce((s, d) => s + (Number(d.paidAmount) || 0), 0));
  const outstanding = round2(billed.reduce((s, d) => s + Math.max(0, (Number(d.grandTotal) || 0) - (Number(d.paidAmount) || 0)), 0));
  const overdueCount = billed.filter((d) => resolveDocStatus(d, today) === "OVERDUE" && (d.grandTotal - d.paidAmount) > 0.5).length;
  const trader = isFirmTrader(gstState.settings, firmId);
  const lowStockCount = trader
    ? (gstState.items || []).filter((i) => (!firmId || i.firmId === firmId) && i.type === "GOODS" && Number(i.currentStock) <= Number(i.lowStockThreshold || 5)).length
    : 0;
  return {
    fyKey: fy,
    totalBilledFy,
    totalCollectedFy,
    outstanding,
    overdueCount,
    lowStockCount,
    isTrader: trader,
    collectionRatio: totalBilledFy > 0 ? Math.min(1, totalCollectedFy / totalBilledFy) : 0
  };
}

export function computePurchaseTotals(bill) {
  const isInterState = String(bill.vendorStateCode || "27").padStart(2, "0") !== String(bill.firmStateCode || "27").padStart(2, "0");
  const isUt = !isInterState && UT_WITHOUT_LEGISLATURE.has(String(bill.firmStateCode || "27").padStart(2, "0"));
  let taxableTotal = 0, cgstTotal = 0, sgstTotal = 0, utgstTotal = 0, igstTotal = 0, rawGrand = 0;
  const lines = (bill.lines || []).map((l) => {
    const qty = Math.max(0, Number(l.quantity) || 0);
    const rate = Math.max(0, Number(l.rate) || 0);
    const discPct = Math.min(100, Math.max(0, Number(l.discountPct) || 0));
    const gstRate = Math.max(0, Number(l.gstRate) || 0);
    const gross = qty * rate;
    const discVal = round2(gross * discPct / 100);
    const taxable = round2(Math.max(0, gross - discVal));
    const taxPaise = Math.round(taxable * gstRate);
    let cgst = 0, sgst = 0, utgst = 0, igst = 0;
    if (gstRate > 0) {
      if (isInterState) igst = taxPaise / 100;
      else {
        const halfUp = Math.ceil(taxPaise / 2) / 100;
        const halfDown = Math.floor(taxPaise / 2) / 100;
        cgst = halfUp;
        if (isUt) utgst = halfDown; else sgst = halfDown;
      }
    }
    const lineTotal = round2(taxable + cgst + sgst + utgst + igst);
    taxableTotal += taxable; cgstTotal += cgst; sgstTotal += sgst; utgstTotal += utgst; igstTotal += igst; rawGrand += lineTotal;
    return { ...l, discountValue: discVal, taxableValue: taxable, cgstAmount: cgst, sgstAmount: sgst, utgstAmount: utgst, igstAmount: igst, lineTotal };
  });
  const grandTotal = round2(Math.round(rawGrand));
  return {
    ...bill, lines, isInterState,
    taxableTotal: round2(taxableTotal), cgstTotal: round2(cgstTotal), sgstTotal: round2(sgstTotal),
    utgstTotal: round2(utgstTotal), igstTotal: round2(igstTotal),
    roundOff: round2(grandTotal - rawGrand), grandTotal
  };
}

export function computeDebitNoteTotals(dn) {
  return computePurchaseTotals(dn);
}

export function peekNextSeriesNumber(firmSettings, seriesKey, defaultPrefix, fyKey) {
  const fs = { ...defaultFirmSettings(""), ...(firmSettings || {}) };
  const sep = fs.separator === "-" ? "-" : "/";
  const pad = Math.min(6, Math.max(1, parseInt(fs.padDigits, 10) || 4));
  const prefix = (
    seriesKey === "PO" ? (fs.poPrefix || defaultPrefix || "PO")
      : seriesKey === "DN" ? (fs.debitNotePrefix || defaultPrefix || "DN")
      : defaultPrefix || seriesKey
  ).trim().toUpperCase();
  const current = Number(fs.countersByFy?.[fyKey]?.[seriesKey]) || 0;
  const nextSeq = Math.max(current + 1, Math.max(1, parseInt(fs.startNumber, 10) || 1));
  const seqStr = String(nextSeq).padStart(pad, "0");
  const parts = [prefix];
  if (fs.showFinYear !== false && fs.numberFormatMode !== "sequential" && fyKey) parts.push(fyKey);
  parts.push(seqStr);
  return parts.join(sep);
}

export function nextSeriesNumber(firmSettings, seriesKey, defaultPrefix, fyKey) {
  const fs = { ...defaultFirmSettings(""), ...(firmSettings || {}) };
  const countersByFy = { ...(fs.countersByFy || {}) };
  const fyMap = { ...(countersByFy[fyKey] || {}) };
  const current = Number(fyMap[seriesKey]) || 0;
  const nextSeq = Math.max(current + 1, Math.max(1, parseInt(fs.startNumber, 10) || 1));
  fyMap[seriesKey] = nextSeq;
  countersByFy[fyKey] = fyMap;
  const number = peekNextSeriesNumber({ ...fs, countersByFy: { ...(fs.countersByFy || {}), [fyKey]: { ...fyMap, [seriesKey]: current } } }, seriesKey, defaultPrefix, fyKey);
  return { number, firmSettings: { ...fs, countersByFy } };
}

export function convertDocToType(sourceDoc, targetType, todayIso = new Date().toISOString().slice(0, 10), dueDays = 30) {
  const dueIso = new Date(new Date(todayIso).getTime() + dueDays * 86400000).toISOString().slice(0, 10);
  return {
    ...sourceDoc,
    id: "",
    docType: targetType,
    docNumber: "",
    issueDate: todayIso,
    dueDate: targetType === "CREDIT_NOTE" ? todayIso : dueIso,
    linkedDocId: sourceDoc.id || "",
    linkedDocNumber: sourceDoc.docNumber || "",
    paidAmount: 0,
    stockApplied: {},
    status: "SENT",
    notes: targetType === "CREDIT_NOTE"
      ? `Adjustment / Return against ${sourceDoc.docNumber || "invoice"}`
      : (sourceDoc.notes || "")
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
    purchaseOrders: [],
    purchases: [],
    debitNotes: [],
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
      else if (d.id === GST_DOC_ID_PURCHASE_ORDERS) out.purchaseOrders = Array.isArray(parsed.orders) ? parsed.orders : [];
      else if (d.id === GST_DOC_ID_PURCHASES) out.purchases = Array.isArray(parsed.bills) ? parsed.bills : [];
      else if (d.id === GST_DOC_ID_DEBIT_NOTES) out.debitNotes = Array.isArray(parsed.notes) ? parsed.notes : [];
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
  out.purchaseOrders.sort((a, b) => String(b.issueDate || "").localeCompare(String(a.issueDate || "")));
  out.purchases.sort((a, b) => String(b.billDate || "").localeCompare(String(a.billDate || "")));
  out.debitNotes.sort((a, b) => String(b.issueDate || "").localeCompare(String(a.issueDate || "")));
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

const TEMPLATE_HELPERS = {
  docTypeMap: GST_DOC_TYPE_MAP,
  buildHsnSummary,
  stateLabel: stateLabelForCode,
  amountInWords: amountInWordsInr,
  amountInWordsExecutive,
  buildUpiUri: buildUpiPaymentUri,
  buildUpiQrSvg
};

export function buildGstDocumentInnerHtml(doc, firm, firmSettings, opts = {}) {
  return renderInvoiceInnerHtml(doc, firm, firmSettings, TEMPLATE_HELPERS, opts);
}

export const MINIMALIST_INVOICE_CSS = MULTI_LAYOUT_INVOICE_CSS;

export function buildGstDocumentPrintHtml(doc, firm, firmSettings, opts = {}) {
  return renderInvoicePrintHtml(doc, firm, firmSettings, TEMPLATE_HELPERS, opts);
}

export function buildPartyStatementHtml(ledger, firmName) {
  const balText = ledger.closingBalance >= 0
    ? `Receivable (Dr): ${fmtInr(ledger.closingBalance)}`
    : `Payable / Adv (Cr): ${fmtInr(-ledger.closingBalance)}`;
  return `<!doctype html><html><head><meta charset="utf-8"><title>Statement — ${escHtml(ledger.party.name)}</title>
  <style>body{font-family:Inter,Arial,sans-serif;padding:24px;color:#1c1917;font-size:12px}
  table{width:100%;border-collapse:collapse;margin-top:14px}th{background:#f5f5f4;color:#1c1917;border-bottom:1.5px solid #1c1917;padding:8px;text-align:left;font-size:10px;text-transform:uppercase;letter-spacing:.06em}
  td{padding:7px 8px;border-bottom:1px solid #e7e5e4}.r{text-align:right;font-family:ui-monospace,Consolas,monospace}</style></head><body>
  <h2 style="margin:0">Account Statement</h2>
  <p style="color:#57534e;margin:4px 0"><b>${escHtml(firmName)}</b> · Party: <b>${escHtml(ledger.party.name)}</b></p>
  <p style="color:#1c1917;font-weight:800;margin:4px 0">${escHtml(balText)}</p>
  <table><thead><tr><th>Date</th><th>Ref No.</th><th>Description</th><th class="r">Debit (₹)</th><th class="r">Credit (₹)</th><th class="r">Balance (₹)</th></tr></thead>
  <tbody>${ledger.entries.map((e) => `<tr><td>${escHtml(formatDisplayDate(e.date))}</td><td>${escHtml(e.refNumber)}</td><td>${escHtml(e.description)}</td><td class="r">${e.debit > 0 ? fmtPlain(e.debit) : "—"}</td><td class="r">${e.credit > 0 ? fmtPlain(e.credit) : "—"}</td><td class="r"><b>${fmtPlain(e.runningBalance)}</b></td></tr>`).join("")}</tbody></table>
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

  const invNumSet = meta.invoiceNumberSettings || {};
  const invFormatMode = cleanImpText(invNumSet.format) || "branded";
  const invBrandPrefix = cleanImpText(invNumSet.brandPrefix);
  const invSep = cleanImpText(invNumSet.separator) === "-" ? "-" : "/";
  const invShowFy = invNumSet.showFinYear !== false;
  const invStartNumber = Math.max(1, parseInt(invNumSet.startNumber, 10) || 1);
  const invPadDigits = Math.min(6, Math.max(1, parseInt(invNumSet.padDigits, 10) || 4));

  let parsedPrint = null;
  try {
    const rawPs = root.localStorage?.gst_printSettings;
    if (rawPs) parsedPrint = typeof rawPs === "string" ? JSON.parse(rawPs) : rawPs;
  } catch { parsedPrint = null; }
  const importedDateFormat = cleanImpText(parsedPrint?.dateFormat) || "dd-mon-yyyy";
  const importedTemplate = cleanImpText(parsedPrint?.pdfTemplate) || "minimalist";
  const importedShowUpi = Boolean(parsedPrint?.showUPI);

  let openingBankBalance = 0;
  let openingCashBalance = 0;
  let openingBalanceDate = "";
  for (const tr of Array.isArray(root.transfers) ? root.transfers : []) {
    if (cleanImpText(tr?.kind).toLowerCase() !== "opening") continue;
    const amt = Number(tr?.amount) || 0;
    const dest = cleanImpText(tr?.to).toLowerCase();
    const dt = cleanImpText(tr?.date).slice(0, 10);
    if (dt && !openingBalanceDate) openingBalanceDate = dt;
    if (dest === "cash") openingCashBalance += amt;
    else openingBankBalance += amt;
  }
  openingBankBalance = round2(openingBankBalance);
  openingCashBalance = round2(openingCashBalance);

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
      brandPrefix: invBrandPrefix,
      separator: invSep,
      showFinYear: invShowFy,
      numberFormatMode: invFormatMode,
      padDigits: invPadDigits,
      startNumber: invStartNumber,
      dateFormat: importedDateFormat,
      pdfTemplate: importedTemplate,
      showUpi: importedShowUpi,
      showHsnSummary: false,
      openingBankBalance: (openingBankBalance > 0 || !cur.openingBankBalance) ? openingBankBalance : cur.openingBankBalance,
      openingCashBalance: (openingCashBalance > 0 || !cur.openingCashBalance) ? openingCashBalance : cur.openingCashBalance,
      openingBalanceDate: openingBalanceDate || cur.openingBalanceDate,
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
  const existingDocIdxByKey = new Map();
  mergedDocuments.forEach((d, idx) => existingDocIdxByKey.set(`${d.firmId}|${normImpKey(d.docNumber)}`, idx));
  const docByNum = new Map(mergedDocuments.map((d) => [normImpKey(d.docNumber), d]));
  const touchedFyKeys = new Set();
  const sampleDocNumbers = [];
  const maxSeqMap = {};
  let docsAdded = 0;
  let docsUpdated = 0;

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
    const existingIdx = docNumber ? existingDocIdxByKey.get(dk) : undefined;
    const existingMatch = existingIdx !== undefined ? mergedDocuments[existingIdx] : null;
    const canEnrich = Boolean(
      existingMatch && String(existingMatch.id || "").startsWith("fgst_") &&
      (!existingMatch.workDetails || !existingMatch.customTerms || (existingMatch.lines || []).some((l) => !l.description))
    );
    if (existingMatch && !canEnrich) { duplicatesSkipped++; continue; }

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

    const lines = [];
    for (const l of Array.isArray(data.items) ? data.items : []) {
      const lname = cleanImpText(l?.name);
      if (!lname) continue;
      const mi = itemById.get(cleanImpText(l?.productId)) || itemByKey.get(normImpKey(lname));
      const desc = stripImpHtml(l?.description);
      const ru = cleanImpText(l?.unit);
      lines.push({
        itemId: mi?.id || cleanImpText(l?.productId),
        name: lname,
        description: desc,
        itemType: mi?.type || "SERVICE",
        hsnSac: cleanImpText(l?.hsn) || mi?.hsnSac || "",
        quantity: Number(l?.quantity) >= 0 ? Number(l.quantity) : 1,
        unit: ru.toUpperCase() === "NA" ? "" : ru,
        rate: Number(l?.rate) >= 0 ? Number(l.rate) : 0,
        discountPct: Number(l?.discount) || 0,
        gstRate: Number(l?.taxPercent) || 0
      });
    }
    if (!lines.length) { warnings.push(`Skipped ${docNumber} (no line items).`); continue; }

    const workDetails = cleanImpText(details.workDetails);
    const notes = stripImpHtml(data.customNotes);
    const customTerms = stripImpHtml(data.customTerms);
    const internalNote = stripImpHtml(data.internalNote);

    const impPaid = round2(Math.max(0, Number(bill?.paidAmount) || 0));
    const paidAmount = existingMatch ? Math.max(Number(existingMatch.paidAmount) || 0, impPaid) : impPaid;
    const computed = computeDocumentTotals({
      id: existingMatch?.id || `fgst_${normImpKey(docNumber) || Math.random().toString(36).slice(2, 10)}`,
      docType, docNumber, fyKey, firmId, firmName, firmGstin, firmStateCode,
      partyId: matchedParty?.id || existingMatch?.partyId || "",
      partyName: matchedParty?.name || pName,
      partyGstin: pGstin,
      partyPhone: cleanImpText(clientObj.phone) || matchedParty?.phone || "",
      partyAddress: partyAddr,
      placeOfSupplyCode: posCode,
      issueDate,
      dueDate: cleanImpText(details.dueDate).slice(0, 10),
      linkedDocNumber: cleanImpText(details.originalInvoiceRef),
      isTaxInclusive: Boolean(data.taxInclusive),
      lines, paidAmount, workDetails, notes, customTerms, internalNote,
      status: "SENT",
      updatedAtMs: now
    });
    const rawSt = cleanImpText(bill?.status).toLowerCase();
    computed.status = (existingMatch && (Number(existingMatch.paidAmount) || 0) > 0.01)
      ? resolveDocStatus(computed, exportedAt.slice(0, 10) || new Date().toISOString().slice(0, 10))
      : rawSt === "paid" ? "PAID"
      : rawSt.includes("partial") ? "PARTIAL"
      : rawSt === "draft" ? "DRAFT"
      : rawSt === "cancelled" || rawSt === "canceled" ? "CANCELLED"
      : rawSt === "converted" ? "CONVERTED"
      : resolveDocStatus(computed, new Date().toISOString().slice(0, 10));

    if (existingIdx !== undefined && existingMatch) {
      const existingLines = existingMatch.lines || [];
      const didChange = (existingMatch.workDetails || "") !== (computed.workDetails || "") ||
        (existingMatch.notes || "") !== (computed.notes || "") ||
        (existingMatch.customTerms || "") !== (computed.customTerms || "") ||
        (existingMatch.internalNote || "") !== (computed.internalNote || "") ||
        existingLines.length !== lines.length ||
        existingLines.some((el, i) => (el.description || "") !== (lines[i]?.description || "") || (el.unit || "") !== (lines[i]?.unit || ""));
      if (didChange) {
        mergedDocuments[existingIdx] = computed;
        docsUpdated++;
        touchedFyKeys.add(fyKey);
      } else {
        duplicatesSkipped++;
      }
    } else {
      mergedDocuments.push(computed);
      existingDocIdxByKey.set(dk, mergedDocuments.length - 1);
      docsAdded++;
      touchedFyKeys.add(fyKey);
    }
    docByNum.set(normImpKey(docNumber), existingIdx !== undefined ? mergedDocuments[existingIdx] : computed);
    if (sampleDocNumbers.length < 5) sampleDocNumbers.push(docNumber);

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

  const primarySettings = settingsByFirm[primaryFirmId] || getFirmSettings(existingGst.settings, primaryFirmId);
  const previewFy = Object.keys(maxSeqMap[primaryFirmId] || {}).sort().pop() || fallbackFy;
  const nextInvoiceNumber = peekNextDocNumber(primarySettings, "TAX_INVOICE", previewFy);

  return {
    sourceVersion,
    exportedAt,
    targetFirmName: primaryFirm?.companyName || cleanImpText(primarySrc?.businessName) || "Primary Firm",
    firmsUpdated,
    partiesAdded,
    itemsAdded,
    docsAdded,
    docsUpdated,
    paymentsAdded,
    duplicatesSkipped,
    nextInvoiceSeq: highestSeq + 1,
    nextInvoiceNumber,
    openingBankBalance,
    openingCashBalance,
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

