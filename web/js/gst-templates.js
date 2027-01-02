// CrewBook v5.0 — 5 Invoice Layouts × 8 Color Themes (1:1 parity with Android GstPdfLayouts.kt)

export const INVOICE_LAYOUTS = [
  { id: "executive", label: "Executive (Exact)" },
  { id: "minimal", label: "Minimal" },
  { id: "classic", label: "Classic" },
  { id: "modern", label: "Modern" },
  { id: "boxed", label: "Boxed Grid" },
  { id: "tally", label: "Tally Style" }
];

export const INVOICE_THEMES = [
  { id: "warm_stone", label: "Warm Stone", primary: "#1C1917", primaryDark: "#0C0A09", softBg: "#F5F5F4", border: "#D6D3D1", ink: "#1C1917" },
  { id: "royal_indigo", label: "Royal Indigo", primary: "#4338CA", primaryDark: "#312E81", softBg: "#EEF2FF", border: "#C7D2FE", ink: "#1E1B4B" },
  { id: "forest_emerald", label: "Forest Emerald", primary: "#047857", primaryDark: "#064E3B", softBg: "#ECFDF5", border: "#A7F3D0", ink: "#022C22" },
  { id: "slate_steel", label: "Slate Steel", primary: "#334155", primaryDark: "#0F172A", softBg: "#F1F5F9", border: "#CBD5E1", ink: "#0F172A" },
  { id: "burgundy", label: "Burgundy", primary: "#9F1239", primaryDark: "#881337", softBg: "#FFF1F2", border: "#FECDD3", ink: "#4C0519" },
  { id: "ocean_teal", label: "Ocean Teal", primary: "#0F766E", primaryDark: "#115E59", softBg: "#F0FDFA", border: "#99F6E4", ink: "#042F2E" },
  { id: "burnt_amber", label: "Burnt Amber", primary: "#B45309", primaryDark: "#78350F", softBg: "#FFFBEB", border: "#FDE68A", ink: "#451A03" },
  { id: "charcoal_mono", label: "Charcoal Mono", primary: "#111827", primaryDark: "#030712", softBg: "#F3F4F6", border: "#D1D5DB", ink: "#030712" }
];

export function normalizeLayoutId(raw) {
  const s = String(raw || "").trim().toLowerCase();
  if (s === "exact") return "executive";
  if (s === "minimalist") return "minimal";
  return INVOICE_LAYOUTS.some((l) => l.id === s) ? s : "executive";
}

export function getThemePalette(id) {
  return INVOICE_THEMES.find((t) => t.id === String(id || "").toLowerCase()) || INVOICE_THEMES[0];
}

function esc(s) {
  return String(s ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function fmtInr(v) {
  return "₹" + (Number(v) || 0).toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

function fmtPlain(v) {
  return (Number(v) || 0).toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

function trimQty(v) {
  const n = Number(v) || 0;
  return Number.isInteger(n) ? String(n) : n.toFixed(2).replace(/\.?0+$/, "");
}

const MONTHS_SHORT = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
function fmtDate(iso, fmt = "dd-mon-yyyy") {
  const clean = String(iso || "").trim().slice(0, 10);
  const p = clean.split("-");
  if (p.length !== 3) return clean;
  const m = parseInt(p[1], 10);
  const d = parseInt(p[2], 10);
  if (!m || m < 1 || m > 12 || !d) return clean;
  const dd = String(d).padStart(2, "0");
  const mm = String(m).padStart(2, "0");
  if (fmt === "dd/mm/yyyy") return `${dd}/${mm}/${p[0]}`;
  if (fmt === "yyyy-mm-dd") return clean;
  return `${dd}-${MONTHS_SHORT[m - 1]}-${p[0]}`;
}

export const MULTI_LAYOUT_INVOICE_CSS = `
  .fg-sheet{position:relative;overflow:hidden;background:#fff;color:var(--inv-ink,#1c1917);font-family:"Inter","Helvetica Neue",Arial,sans-serif;font-size:11.2px;line-height:1.42;border:1px solid var(--inv-border,#d6d3d1);max-width:794px;margin:0 auto;box-sizing:border-box}
  .fg-wm{position:absolute;top:45%;left:50%;transform:translate(-50%,-50%) rotate(-32deg);font-size:74px;font-weight:900;letter-spacing:.14em;color:rgba(220,38,38,.16);pointer-events:none;white-space:nowrap;z-index:2}
  .fg-num{font-family:"JetBrains Mono",ui-monospace,monospace;font-variant-numeric:tabular-nums}
  .fg-lbl{font-size:8.6px;font-weight:700;text-transform:uppercase;letter-spacing:.09em;color:#78716c;margin-bottom:2px}
  .fg-muted{color:#78716c}
  .fg-hdr{display:flex;justify-content:space-between;align-items:flex-start;gap:16px;padding:18px 22px 14px;border-bottom:1.5px solid var(--inv-primary,#1c1917)}
  .fg-layout-modern .fg-hdr{background:var(--inv-primary);color:#fff;border-bottom:none}
  .fg-layout-modern .fg-hdr .fg-sub,.fg-layout-modern .fg-hdr .fg-doc-date,.fg-layout-modern .fg-hdr .fg-doc-title,.fg-layout-modern .fg-hdr .fg-copy{color:rgba(255,255,255,.86)}
  .fg-layout-modern .fg-hdr .fg-firm,.fg-layout-modern .fg-hdr .fg-doc-no{color:#fff}
  .fg-layout-classic .fg-hdr{flex-direction:column;align-items:center;text-align:center;border-bottom:3px double var(--inv-primary)}
  .fg-layout-classic .fg-hdr-band{display:flex;justify-content:space-between;align-items:center;padding:8px 22px;background:var(--inv-soft);border-bottom:1px solid var(--inv-border)}
  .fg-layout-tally .fg-tally-title{text-align:center;font-weight:800;font-size:13px;letter-spacing:.09em;padding:6px 18px;background:var(--inv-soft);border-bottom:1px solid var(--inv-ink);position:relative}
  .fg-layout-tally .fg-tally-title .fg-copy{position:absolute;right:14px;top:8px}
  .fg-layout-tally .fg-hdr{padding:0;border-bottom:1px solid var(--inv-ink);display:grid;grid-template-columns:1.25fr 1fr;gap:0}
  .fg-layout-tally .fg-hdr-left{padding:12px 16px;border-right:1px solid var(--inv-ink)}
  .fg-layout-tally .fg-tally-grid{display:grid;grid-template-columns:1fr 1fr}
  .fg-layout-tally .fg-tally-cell{padding:7px 10px;border-bottom:1px solid var(--inv-ink);border-right:1px solid var(--inv-ink);font-size:10px}
  .fg-layout-tally .fg-tally-cell:nth-child(2n){border-right:none}
  .fg-layout-tally .fg-tally-cell:nth-last-child(-n+2){border-bottom:none}
  .fg-layout-boxed{border:1.2px solid var(--inv-ink)}
  .fg-layout-boxed .fg-hdr{padding:0;display:grid;grid-template-columns:1.45fr 1fr;gap:0;border-bottom:1px solid var(--inv-border)}
  .fg-layout-boxed .fg-hdr-left{padding:14px 16px;border-right:1px solid var(--inv-border)}
  .fg-layout-boxed .fg-hdr-right{padding:14px 16px;background:var(--inv-soft);text-align:left}
  .fg-firm{font-size:16px;font-weight:800;letter-spacing:.02em;color:var(--inv-primary-dark,#1c1917);margin-bottom:3px}
  .fg-sub{color:#57534e;font-size:10.3px;white-space:pre-line}
  .fg-doc-title{font-size:10.5px;font-weight:800;letter-spacing:.12em;color:var(--inv-primary)}
  .fg-doc-no{font-size:14px;font-weight:800;color:var(--inv-ink);margin:2px 0}
  .fg-doc-date{font-size:10px;color:#57534e}
  .fg-copy{font-size:8px;font-weight:700;letter-spacing:.08em;color:#78716c;text-transform:uppercase;margin-bottom:2px}
  .fg-parties{display:grid;grid-template-columns:1.25fr 1fr;gap:14px;padding:12px 22px;border-bottom:1px solid var(--inv-border);background:#fafaf9}
  .fg-layout-boxed .fg-parties,.fg-layout-tally .fg-parties{padding:0;gap:0;background:#fff}
  .fg-layout-boxed .fg-party-box,.fg-layout-tally .fg-party-box{padding:10px 14px}
  .fg-layout-boxed .fg-party-box:first-child,.fg-layout-tally .fg-party-box:first-child{border-right:1px solid var(--inv-border)}
  .fg-party-name{font-size:12.5px;font-weight:700;color:var(--inv-ink)}
  .fg-ref-row{display:flex;justify-content:space-between;gap:8px;font-size:10px;padding:1px 0;color:#57534e}
  .fg-ref-row b{color:var(--inv-ink)}
  .fg-work{padding:8px 22px;background:var(--inv-soft);border-bottom:1px solid var(--inv-border);font-size:10.2px}
  .fg-table{width:100%;border-collapse:collapse}
  .fg-table th{background:var(--inv-soft);color:var(--inv-ink);font-size:8.8px;text-transform:uppercase;letter-spacing:.06em;font-weight:700;padding:7px 9px;border-bottom:1px solid var(--inv-primary);text-align:left}
  .fg-layout-modern .fg-table th{background:var(--inv-primary);color:#fff}
  .fg-layout-minimal .fg-table th{background:#fff;border-bottom:1.4px solid var(--inv-primary)}
  .fg-table td{padding:8px 9px;border-bottom:1px solid #e7e5e4;vertical-align:top}
  .fg-layout-modern .fg-table tbody tr:nth-child(even) td{background:#fafaf9}
  .fg-layout-boxed .fg-table th,.fg-layout-boxed .fg-table td,.fg-layout-tally .fg-table th,.fg-layout-tally .fg-table td{border-right:1px solid var(--inv-border)}
  .fg-layout-boxed .fg-table th:last-child,.fg-layout-boxed .fg-table td:last-child,.fg-layout-tally .fg-table th:last-child,.fg-layout-tally .fg-table td:last-child{border-right:none}
  .fg-table th:first-child,.fg-table td:first-child{padding-left:20px}
  .fg-table th:last-child,.fg-table td:last-child{padding-right:20px}
  .fg-table .r{text-align:right}
  .fg-item-name{font-weight:700;font-size:11px;color:var(--inv-ink)}
  .fg-item-desc{font-size:9.8px;color:#57534e;margin-top:1px;white-space:pre-line}
  .fg-item-meta{font-size:8.8px;color:var(--inv-primary-dark);margin-top:2px;font-weight:600}
  .fg-bottom{display:grid;grid-template-columns:1.25fr 1fr;gap:18px;padding:12px 22px;border-bottom:1px solid var(--inv-border);align-items:start}
  .fg-words{font-weight:600;font-size:10.4px;margin-bottom:6px;color:var(--inv-ink)}
  .fg-bank{font-size:9.8px;color:#44403c;line-height:1.45}
  .fg-tot-row{display:flex;justify-content:space-between;gap:12px;padding:2px 0;font-size:10.5px;color:#44403c}
  .fg-grand{display:flex;justify-content:space-between;gap:12px;margin-top:6px;padding:7px 10px;background:var(--inv-soft);border-top:1.5px solid var(--inv-primary);border-bottom:1.5px solid var(--inv-primary);font-size:13px;font-weight:800;color:var(--inv-ink)}
  .fg-layout-modern .fg-grand{background:var(--inv-primary);color:#fff;border-radius:6px;border:none}
  .fg-hsn{border-top:1px solid var(--inv-border)}
  .fg-hsn th{font-size:8.2px;padding:5px 8px}
  .fg-hsn td{font-size:9px;padding:4px 8px}
  .fg-foot{display:flex;justify-content:space-between;gap:20px;padding:14px 22px 16px;align-items:flex-end}
  .fg-foot-left{flex:1;min-width:0}
  .fg-notes{font-size:9.8px;font-weight:600;white-space:pre-line;margin-bottom:5px}
  .fg-terms{font-size:9px;color:#57534e;white-space:pre-line}
  .fg-sig-wrap{display:flex;gap:18px;align-items:flex-end;flex:0 0 auto}
  .fg-sig{min-width:130px;text-align:right}
  .fg-sig-for{font-size:9.4px;font-weight:700;margin-bottom:36px}
  .fg-sig-line{border-top:1px solid #a8a29e;padding-top:3px;font-size:9px;color:#57534e}
  .fg-sysnote{text-align:center;font-size:8.2px;color:#78716c;padding:4px 12px 10px}
  /* Executive (Exact match to reference Tax Invoice PDF & Free-GST-Billing-Software) */
  .ex-sheet{position:relative;overflow:hidden;background:#fff;color:#181311;font-family:"Inter","Helvetica Neue",Arial,sans-serif;font-size:11px;line-height:1.42;max-width:794px;width:100%;margin:0 auto;padding:34px 36px 28px;box-sizing:border-box;border:1px solid #e7e5e4;border-radius:4px;font-variant-numeric:tabular-nums}
  .ex-hdr{display:flex;justify-content:space-between;align-items:flex-start;gap:24px;padding-bottom:16px;border-bottom:1px solid #e5e5e3}
  .ex-firm{font-size:16px;font-weight:800;letter-spacing:.01em;color:#181311;text-transform:uppercase;margin-bottom:5px}
  .ex-firm-meta{font-size:9.5px;line-height:1.52;color:#57534e;text-transform:uppercase;white-space:pre-line}
  .ex-title{font-size:21px;font-weight:800;letter-spacing:.015em;color:#181311;text-transform:uppercase;line-height:1.05;text-align:right}
  .ex-meta-no{font-size:10.5px;font-weight:600;color:#44403c;margin-top:8px;text-align:right;font-variant-numeric:tabular-nums;white-space:nowrap}
  .ex-meta-dt{font-size:9.8px;color:#57534e;margin-top:2px;text-align:right;letter-spacing:.025em;text-transform:uppercase;white-space:nowrap}
  .ex-bill-card{margin-top:20px;display:flex;justify-content:space-between;align-items:flex-start;gap:20px;padding:16px 20px;background:#f7f7f6;border:1px solid #e5e5e3;border-radius:8px}
  .ex-kicker{font-size:8.6px;font-weight:700;letter-spacing:.05em;text-transform:uppercase;color:#78716c;margin-bottom:5px}
  .ex-party{font-size:12.5px;font-weight:800;color:#181311;text-transform:uppercase;margin-bottom:3px;line-height:1.25}
  .ex-party-sub{font-size:9.6px;line-height:1.48;color:#44403c;text-transform:uppercase;white-space:pre-line}
  .ex-party-gst{font-size:9.6px;font-weight:700;color:#181311;margin-top:3px;text-transform:uppercase;letter-spacing:.01em}
  .ex-pos{text-align:right;flex-shrink:0}
  .ex-pos-val{font-size:12px;font-weight:800;color:#181311;text-transform:uppercase;margin-bottom:8px}
  .ex-pos-pill{display:inline-block;padding:4px 11px;border-radius:999px;background:#fff;border:1px solid #d6d3d1;font-size:8.4px;font-weight:700;letter-spacing:.025em;color:#44403c;text-transform:uppercase;white-space:nowrap}
  .ex-tbl{width:100%;border-collapse:collapse;margin-top:20px;table-layout:auto}
  .ex-tbl thead th{background:var(--ex-hdr,#181311);color:#fff;font-size:8.4px;font-weight:700;letter-spacing:.04em;text-transform:uppercase;padding:8px 6px;text-align:left;vertical-align:middle;border:0.5px solid rgba(255,255,255,.16);white-space:nowrap}
  .ex-tbl thead th.c{text-align:center}
  .ex-tbl thead th.r{text-align:right}
  .ex-tbl tbody td{padding:11px 6px;border-bottom:1px solid #ecebe9;vertical-align:top;font-size:9.3px;color:#181311}
  .ex-tbl tbody td.c{text-align:center;white-space:nowrap}
  .ex-tbl tbody td.r{text-align:right;font-variant-numeric:tabular-nums;white-space:nowrap}
  .ex-item-name{font-size:9.6px;font-weight:700;color:#181311;text-transform:uppercase;line-height:1.35;word-break:break-word}
  .ex-item-desc{font-size:8.5px;color:#78716c;text-transform:uppercase;margin-top:2px;line-height:1.38;white-space:pre-line}
  .ex-item-disc{font-size:8.2px;color:#b45309;font-weight:600;text-transform:uppercase;margin-top:2px}
  .ex-mid{margin-top:20px;display:grid;grid-template-columns:1.22fr 1fr;gap:28px;align-items:start}
  .ex-words{font-style:italic;font-size:10.6px;line-height:1.46;color:#181311;margin-top:4px}
  .ex-tot-row{display:flex;justify-content:space-between;align-items:center;padding:4px 2px;font-size:10px;color:#44403c}
  .ex-tot-row .lbl{font-size:9.2px;font-weight:600;letter-spacing:.03em;text-transform:uppercase;color:#78716c}
  .ex-tot-row .val{font-weight:600;color:#181311;font-variant-numeric:tabular-nums;white-space:nowrap}
  .ex-due-box{margin-top:10px;padding:12px 15px;background:#f3f2f0;border:1px solid #e5e5e3;border-radius:7px;display:flex;justify-content:space-between;align-items:center;gap:12px}
  .ex-due-lbl{font-size:10.5px;font-weight:800;line-height:1.2;color:#181311;text-transform:uppercase;letter-spacing:.03em}
  .ex-due-val{font-size:18px;font-weight:800;color:#181311;font-variant-numeric:tabular-nums;white-space:nowrap}
  .ex-bank{margin-top:28px;padding-top:15px;border-top:1px solid #ecebe9}
  .ex-bank-title{font-size:9.4px;font-weight:700;letter-spacing:.04em;text-transform:uppercase;color:#44403c;margin-bottom:8px}
  .ex-bank-grid{display:grid;grid-template-columns:86px 1fr;gap:4px 12px;font-size:9.6px;align-items:baseline}
  .ex-bank-lbl{color:#9ca3af;text-transform:uppercase;font-size:8.6px;font-weight:600;letter-spacing:.03em;white-space:nowrap}
  .ex-bank-val{color:#181311;font-weight:700;text-transform:uppercase;word-break:break-word}
  .ex-foot{margin-top:26px;display:grid;grid-template-columns:1.38fr 1fr;gap:24px;align-items:end}
  .ex-terms-txt{font-size:8.5px;line-height:1.48;color:#57534e;text-transform:uppercase;white-space:pre-line}
  .ex-sig{text-align:right}
  .ex-sig-for{font-size:9.4px;font-weight:800;color:#181311;text-transform:uppercase;margin-bottom:46px}
  .ex-sig-line{border-top:1px solid #181311;width:190px;margin-left:auto;padding-top:5px;font-size:8.6px;font-weight:700;color:#181311;text-transform:uppercase;letter-spacing:.035em;text-align:center}
  @media print{.fg-sheet,.ex-sheet{border:none;border-radius:0;box-shadow:none;max-width:none}.ex-sheet{padding:12px 14px}}
`;

function fmtExecDate(iso) {
  const clean = String(iso || "").trim().slice(0, 10);
  const p = clean.split("-");
  if (p.length !== 3) return clean.toUpperCase();
  const m = parseInt(p[1], 10);
  const d = parseInt(p[2], 10);
  if (!m || m < 1 || m > 12 || !d) return clean.toUpperCase();
  return `${String(d).padStart(2, "0")} ${MONTHS_SHORT[m - 1].toUpperCase()} ${p[0]}`;
}

function execWordsFallback(amount) {
  const ONES = ["", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"];
  const TENS = ["", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"];
  const two = (n) => (n < 20 ? ONES[n] : n % 10 === 0 ? TENS[n / 10] : `${TENS[Math.floor(n / 10)]} ${ONES[n % 10]}`);
  const conv = (num) => {
    let n = Math.floor(Math.abs(num));
    const parts = [];
    const cr = Math.floor(n / 10000000); if (cr > 0) { parts.push(`${conv(cr)} Crore`); n %= 10000000; }
    const lk = Math.floor(n / 100000); if (lk > 0) { parts.push(`${two(lk)} Lakh`); n %= 100000; }
    const th = Math.floor(n / 1000); if (th > 0) { parts.push(`${two(th)} Thousand`); n %= 1000; }
    if (n > 0) {
      const h = Math.floor(n / 100), rem = n % 100;
      if (h > 0 && rem > 0) parts.push(`${ONES[h]} Hundred And ${two(rem)}`);
      else if (h > 0) parts.push(`${ONES[h]} Hundred`);
      else parts.push(two(rem));
    }
    return parts.join(" ").trim();
  };
  const n = Math.round((Number(amount) || 0) * 100) / 100;
  if (n <= 0) return "Zero Rupees Only";
  const r = Math.floor(n), paise = Math.round((n - r) * 100);
  const rw = r === 0 ? "Zero" : conv(r);
  return paise > 0 ? `${rw} Rupees And ${conv(paise)} Paise Only` : `${rw} Rupees Only`;
}

function renderExecutiveInvoiceHtml(doc, firm, fs, helpers, opts = {}) {
  const theme = getThemePalette(opts.themeOverride || fs?.invoiceTheme || "warm_stone");
  const sellerName = firm?.companyName || doc.firmName || "Your Business";
  const sellerGstin = firm?.gstNumber || doc.firmGstin || "";
  const sellerPan = (firm?.panNumber || (sellerGstin.length >= 12 ? sellerGstin.slice(2, 12) : "")).toUpperCase();
  const docMeta = helpers.docTypeMap[doc.docType] || {};
  const appliesGst = docMeta.appliesGst !== false;
  const docTitle = doc.docType === "TAX_INVOICE" ? "TAX INVOICE" : String(docMeta.label || doc.docType).toUpperCase();
  const isCancelled = doc.status === "CANCELLED";
  const posNameRaw = helpers.stateLabel(doc.placeOfSupplyCode || firm?.stateCode || "27");
  const posName = String(posNameRaw || "MAHARASHTRA").replace(/^\d+\s*-\s*/, "").toUpperCase();
  const supplyBadge = doc.isInterState ? "INTERSTATE (IGST)" : (doc.isIntraUt ? "INTRA-UT (CGST + UTGST)" : "INTRASTATE (CGST + SGST)");
  const sellerLines = [
    firm?.address ? String(firm.address).trim() : "",
    sellerGstin ? `GSTIN: ${sellerGstin.toUpperCase()}` : "",
    firm?.email ? String(firm.email).trim() : "",
    firm?.phone ? `PH: ${firm.phone}` : ""
  ].filter(Boolean);
  const dueVal = Math.max(0, (Number(doc.grandTotal) || 0) - (Number(doc.paidAmount) || 0));
  const upiUri = (fs?.showUpi && fs?.upiId) ? helpers.buildUpiUri(fs.upiId, sellerName, dueVal > 0 ? dueVal : doc.grandTotal, doc.docNumber) : "";
  const qrSvg = upiUri ? helpers.buildUpiQrSvg(upiUri) : "";
  const wordsTxt = (helpers.amountInWordsExecutive ? helpers.amountInWordsExecutive(doc.grandTotal) : execWordsFallback(doc.grandTotal));
  const effectiveTerms = doc.customTerms || fs?.terms || "";
  const showCopy = opts.copyLabelOverride ? String(opts.copyLabelOverride).toUpperCase() : "";
  const acctName = (fs?.bankAccountName || sellerName).toUpperCase();
  const acctNoDisp = [fs?.bankAccountNumber || "", fs?.bankAccountType ? String(fs.bankAccountType).toUpperCase() : ""].filter(Boolean).join(" · ");
  const hasHsnOnly = (doc.lines || []).every((l) => /^99/.test(String(l.hsnSac || "").trim()));
  const codeColLabel = hasHsnOnly ? "SAC" : "HSN/SAC";
  const taxColHdr = doc.isInterState
    ? `<th class="c" colspan="2">IGST</th>`
    : `<th class="c" colspan="2">CGST</th><th class="c" colspan="2">${doc.isIntraUt ? "UTGST" : "SGST"}</th>`;
  const taxSubHdr = doc.isInterState
    ? `<th class="c" style="width:42px">%</th><th class="r" style="width:68px">AMT</th>`
    : `<th class="c" style="width:36px">%</th><th class="r" style="width:62px">AMT</th><th class="c" style="width:36px">%</th><th class="r" style="width:62px">AMT</th>`;
  const hdrBg = theme.id === "warm_stone" ? "#181311" : theme.primary;
  return `<div class="ex-sheet" style="--ex-hdr:${hdrBg}">
    ${isCancelled ? `<div class="fg-wm">CANCELLED</div>` : ""}
    <div class="ex-hdr">
      <div>
        <div class="ex-firm">${esc(sellerName)}</div>
        <div class="ex-firm-meta">${sellerLines.map((ln) => esc(ln)).join("\n")}</div>
      </div>
      <div>
        ${showCopy ? `<div class="fg-copy" style="text-align:right">${esc(showCopy)}</div>` : ""}
        <div class="ex-title">${esc(docTitle)}</div>
        <div class="ex-meta-no">${esc(doc.docNumber || "DRAFT")}</div>
        <div class="ex-meta-dt">${esc(fmtExecDate(doc.issueDate))}</div>
        ${fs?.showDueDate !== false && doc.dueDate ? `<div class="ex-meta-dt" style="color:#78716c;font-size:9px;margin-top:3px">DUE: ${esc(fmtExecDate(doc.dueDate))}</div>` : ""}
      </div>
    </div>

    <div class="ex-bill-card">
      <div>
        <div class="ex-kicker">${doc.docType === "QUOTATION" ? "QUOTE FOR" : "BILL TO"}</div>
        <div class="ex-party">${esc(doc.partyName || "Cash / Walk-in")}</div>
        ${doc.partyAddress ? `<div class="ex-party-sub">${esc(doc.partyAddress)}</div>` : ""}
        ${doc.partyPhone ? `<div class="ex-party-sub">PH: ${esc(doc.partyPhone)}</div>` : ""}
        ${doc.partyGstin ? `<div class="ex-party-gst">GSTIN: ${esc(doc.partyGstin)}</div>` : ""}
        ${doc.shippingAddress && doc.shippingAddress !== doc.partyAddress ? `<div class="ex-party-sub" style="margin-top:4px"><b>SHIP TO:</b> ${esc(doc.shippingAddress)}</div>` : ""}
      </div>
      ${fs?.showPlaceOfSupply !== false ? `<div class="ex-pos">
        <div class="ex-kicker">PLACE OF SUPPLY</div>
        <div class="ex-pos-val">${esc(posName || "-")}</div>
        ${appliesGst ? `<div class="ex-pos-pill">${esc(supplyBadge)}</div>` : ""}
      </div>` : ""}
    </div>

    ${doc.workDetails ? `<div style="margin-top:12px;padding:8px 12px;background:#fafaf9;border:1px solid #e5e5e3;border-radius:6px;font-size:9.2px;text-transform:uppercase"><b>WORK DETAILS:</b> ${esc(doc.workDetails)}</div>` : ""}

    <table class="ex-tbl">
      <thead>
        <tr>
          <th class="c" rowspan="${appliesGst ? 2 : 1}" style="width:28px">#</th>
          <th rowspan="${appliesGst ? 2 : 1}">DESCRIPTION</th>
          <th class="c" rowspan="${appliesGst ? 2 : 1}" style="width:62px">${codeColLabel}</th>
          <th class="c" rowspan="${appliesGst ? 2 : 1}" style="width:46px">QTY</th>
          <th class="r" rowspan="${appliesGst ? 2 : 1}" style="width:86px">RATE</th>
          ${appliesGst ? taxColHdr : ""}
          <th class="r" rowspan="${appliesGst ? 2 : 1}" style="width:88px">AMOUNT</th>
        </tr>
        ${appliesGst ? `<tr>${taxSubHdr}</tr>` : ""}
      </thead>
      <tbody>
        ${(doc.lines || []).map((l, i) => {
          const u = String(l.unit || "").trim().toLowerCase();
          const isServiceDash = l.itemType === "SERVICE" && Number(l.quantity) === 1 && (!u || u === "service" || u === "na" || u === "-");
          const qtyDisp = isServiceDash ? "-" : (fs?.showItemUnit !== false && l.unit ? `${trimQty(l.quantity)} ${l.unit}` : trimQty(l.quantity));
          const taxCells = appliesGst
            ? (doc.isInterState
              ? `<td class="c">${trimQty(l.igstRate || l.gstRate || 0)}%</td><td class="r">${fmtInr(l.igstAmount || 0)}</td>`
              : `<td class="c">${trimQty(l.cgstRate || 0)}%</td><td class="r">${fmtInr(l.cgstAmount || 0)}</td><td class="c">${trimQty(doc.isIntraUt ? (l.utgstRate || 0) : (l.sgstRate || 0))}%</td><td class="r">${fmtInr(doc.isIntraUt ? (l.utgstAmount || 0) : (l.sgstAmount || 0))}</td>`)
            : "";
          return `<tr>
            <td class="c">${i + 1}</td>
            <td>
              <div class="ex-item-name">${esc(l.name || "-")}</div>
              ${l.description ? `<div class="ex-item-desc">${esc(l.description)}</div>` : ""}
              ${Number(l.discountAmount) > 0.009 ? `<div class="ex-item-disc">DISCOUNT: -${fmtInr(l.discountAmount)}${l.discountType === "PERCENT" && Number(l.discountValue) > 0 ? ` (${trimQty(l.discountValue)}%)` : ""}</div>` : ""}
            </td>
            <td class="c">${esc(l.hsnSac || "-")}</td>
            <td class="c">${esc(qtyDisp)}</td>
            <td class="r">${fmtInr(l.rate)}</td>
            ${taxCells}
            <td class="r"><b>${fmtInr(appliesGst ? l.lineTotal : l.taxableValue)}</b></td>
          </tr>`;
        }).join("")}
      </tbody>
    </table>

    <div class="ex-mid">
      <div>
        ${fs?.showAmountWords !== false ? `<div class="ex-kicker">AMOUNT IN WORDS</div><div class="ex-words">${esc(wordsTxt)}</div>` : ""}
        ${doc.poNumber ? `<div style="margin-top:12px;font-size:9px;color:#57534e;text-transform:uppercase"><b>PO / ORDER NO:</b> ${esc(doc.poNumber)}</div>` : ""}
      </div>
      <div>
        <div class="ex-tot-row"><span class="lbl">SUBTOTAL</span><span class="val">${fmtInr(doc.taxableTotal)}</span></div>
        ${Number(doc.billDiscountAmount) > 0.009 ? `<div class="ex-tot-row"><span class="lbl">DISCOUNT</span><span class="val">- ${fmtInr(doc.billDiscountAmount)}</span></div>` : ""}
        ${appliesGst ? (doc.isInterState
          ? `<div class="ex-tot-row"><span class="lbl">IGST</span><span class="val">${fmtInr(doc.igstTotal || 0)}</span></div>`
          : `<div class="ex-tot-row"><span class="lbl">CGST</span><span class="val">${fmtInr(doc.cgstTotal || 0)}</span></div><div class="ex-tot-row"><span class="lbl">${doc.isIntraUt ? "UTGST" : "SGST"}</span><span class="val">${fmtInr(doc.isIntraUt ? (doc.utgstTotal || 0) : (doc.sgstTotal || 0))}</span></div>`) : ""}
        ${fs?.showRoundOff !== false && Math.abs(Number(doc.roundOff) || 0) > 0.001 ? `<div class="ex-tot-row"><span class="lbl">ROUND OFF</span><span class="val">${Number(doc.roundOff) >= 0 ? "+" : ""}${Number(doc.roundOff).toFixed(2)}</span></div>` : ""}
        <div class="ex-due-box">
          <div class="ex-due-lbl">TOTAL<br/>DUE</div>
          <div class="ex-due-val">${fmtInr(doc.grandTotal)}</div>
        </div>
        ${docMeta.tracksPayment !== false && Number(doc.paidAmount) > 0.01 ? `<div class="ex-tot-row" style="margin-top:6px"><span class="lbl">PAID</span><span class="val">${fmtInr(doc.paidAmount)}</span></div><div class="ex-tot-row"><span class="lbl">BALANCE DUE</span><span class="val"><b>${fmtInr(dueVal)}</b></span></div>` : ""}
      </div>
    </div>

    ${(fs?.showBankDetails !== false && (fs?.bankName || fs?.bankAccountNumber || sellerPan)) ? `<div class="ex-bank">
      <div class="ex-bank-title">BANK DETAILS</div>
      <div style="display:flex;justify-content:space-between;align-items:flex-start;gap:16px">
        <div class="ex-bank-grid">
          <div class="ex-bank-lbl">A/C NAME</div><div class="ex-bank-val">${esc(acctName)}</div>
          ${fs?.bankName ? `<div class="ex-bank-lbl">BANK</div><div class="ex-bank-val">${esc(fs.bankName)}</div>` : ""}
          ${acctNoDisp ? `<div class="ex-bank-lbl">A/C NO</div><div class="ex-bank-val">${esc(acctNoDisp)}</div>` : ""}
          ${fs?.bankIfsc ? `<div class="ex-bank-lbl">IFSC CODE</div><div class="ex-bank-val">${esc(fs.bankIfsc)}</div>` : ""}
          ${sellerPan ? `<div class="ex-bank-lbl">PAN</div><div class="ex-bank-val">${esc(sellerPan)}</div>` : ""}
          ${fs?.showUpi && fs?.upiId ? `<div class="ex-bank-lbl">UPI</div><div class="ex-bank-val">${esc(fs.upiId)}</div>` : ""}
        </div>
        ${qrSvg ? `<div style="border:1px solid #e5e5e3;padding:3px;background:#fff">${qrSvg}</div>` : ""}
      </div>
    </div>` : ""}

    <div class="ex-foot">
      <div>
        ${fs?.showNotes !== false && doc.notes ? `<div class="ex-bank-title" style="margin-bottom:4px">NOTES</div><div class="ex-terms-txt" style="margin-bottom:8px">${esc(doc.notes)}</div>` : ""}
        ${fs?.showTerms !== false && effectiveTerms ? `<div class="ex-bank-title" style="margin-bottom:4px">TERMS &amp; CONDITIONS</div><div class="ex-terms-txt">${esc(effectiveTerms)}</div>` : ""}
      </div>
      <div class="ex-sig">
        <div class="ex-sig-for">FOR ${esc(sellerName)}</div>
        <div class="ex-sig-line">${esc(fs?.signatureLabel || "AUTHORIZED SIGNATORY")}</div>
      </div>
    </div>
  </div>`;
}

export function renderInvoiceInnerHtml(doc, firm, fs, helpers, opts = {}) {
  const layout = normalizeLayoutId(opts.layoutOverride || fs?.pdfTemplate || "executive");
  if (layout === "executive") return renderExecutiveInvoiceHtml(doc, firm, fs, helpers, opts);
  const theme = getThemePalette(opts.themeOverride || fs?.invoiceTheme || "warm_stone");
  const dateFmt = fs?.dateFormat || "dd-mon-yyyy";
  const sellerName = firm?.companyName || doc.firmName || "Your Business";
  const sellerGstin = firm?.gstNumber || doc.firmGstin || "";
  const sellerPan = firm?.panNumber || "";
  const docMeta = helpers.docTypeMap[doc.docType] || {};
  const totalTaxVal = (Number(doc.cgstTotal) || 0) + (Number(doc.sgstTotal) || 0) + (Number(doc.utgstTotal) || 0) + (Number(doc.igstTotal) || 0);
  const hasAnyTax = Boolean(docMeta.appliesGst) && (totalTaxVal > 0.001 || (doc.lines || []).some((l) => (Number(l.gstRate) || 0) > 0.001));
  const hasDisc = (Number(doc.discountTotal) || 0) > 0.001 || (doc.lines || []).some((l) => (Number(l.discountValue) || 0) > 0.001 || (Number(l.discountPct) || 0) > 0.001);
  const hasHsn = (doc.lines || []).some((l) => String(l.hsnSac || "").trim());
  const showUnit = fs?.showItemUnit !== false;
  const docTitle = doc.docType === "TAX_INVOICE" ? (hasAnyTax ? "TAX INVOICE" : "INVOICE") : String(docMeta.label || doc.docType).toUpperCase();
  const showCopy = docMeta.showsCopyStamp !== false && Boolean(opts.copyLabelOverride || doc.copyLabel);
  const copyTxt = String(opts.copyLabelOverride || doc.copyLabel || "ORIGINAL FOR RECIPIENT").toUpperCase();
  const dueVal = Math.max(0, (Number(doc.grandTotal) || 0) - (Number(doc.paidAmount) || 0));
  const sellerMeta = [sellerGstin ? `GSTIN: ${sellerGstin}` : "", sellerPan ? `PAN: ${sellerPan}` : "", firm?.phone ? `Ph: ${firm.phone}` : "", firm?.email || ""].filter(Boolean).join("  ·  ");
  const isCancelled = doc.status === "CANCELLED";
  const effectiveTerms = doc.customTerms || fs?.terms || "";
  const hsnRows = (fs?.showHsnSummary && hasAnyTax) ? helpers.buildHsnSummary([doc]) : [];

  const headerHtml = layout === "tally"
    ? `<div class="fg-tally-title">${esc(docTitle)}${showCopy ? `<span class="fg-copy">(${esc(copyTxt)})</span>` : ""}</div>
       <div class="fg-hdr">
         <div class="fg-hdr-left">
           <div class="fg-firm">${esc(sellerName.toUpperCase())}</div>
           ${firm?.address ? `<div class="fg-sub">${esc(firm.address)}</div>` : ""}
           ${sellerMeta ? `<div class="fg-sub" style="margin-top:3px"><b>${esc(sellerMeta)}</b></div>` : ""}
         </div>
         <div class="fg-tally-grid">
           <div class="fg-tally-cell"><div class="fg-lbl">Invoice No.</div><b class="fg-num">${esc(doc.docNumber || "DRAFT")}</b></div>
           <div class="fg-tally-cell"><div class="fg-lbl">Dated</div><b>${esc(fmtDate(doc.issueDate, dateFmt))}</b></div>
           <div class="fg-tally-cell"><div class="fg-lbl">Buyer Order / Ref</div><b>${esc(doc.poNumber || doc.deliveryNote || "—")}</b></div>
           <div class="fg-tally-cell"><div class="fg-lbl">${fs?.showDueDate !== false && doc.dueDate ? "Due Date" : "Terms"}</div><b>${esc(fs?.showDueDate !== false && doc.dueDate ? fmtDate(doc.dueDate, dateFmt) : (doc.paymentTerms || "—"))}</b></div>
         </div>
       </div>`
    : layout === "classic"
      ? `<div class="fg-hdr">
           <div class="fg-firm" style="font-size:18px">${esc(sellerName.toUpperCase())}</div>
           ${firm?.address ? `<div class="fg-sub">${esc(firm.address)}</div>` : ""}
           ${sellerMeta ? `<div class="fg-sub" style="margin-top:2px">${esc(sellerMeta)}</div>` : ""}
         </div>
         <div class="fg-hdr-band">
           <div class="fg-doc-title" style="font-size:12px">${esc(docTitle)}</div>
           <div style="text-align:right">
             <span class="fg-doc-no fg-num" style="font-size:12.5px">#${esc(doc.docNumber || "DRAFT")}</span>
             <span class="fg-doc-date" style="margin-left:10px">Date: ${esc(fmtDate(doc.issueDate, dateFmt))}${fs?.showDueDate !== false && doc.dueDate && docMeta.tracksPayment !== false ? ` · Due: ${esc(fmtDate(doc.dueDate, dateFmt))}` : ""}</span>
             ${showCopy ? `<div class="fg-copy">${esc(copyTxt)}</div>` : ""}
           </div>
         </div>`
      : `<div class="fg-hdr">
           <div class="fg-hdr-left">
             <div class="fg-firm">${esc(layout === "modern" ? sellerName : sellerName.toUpperCase())}</div>
             ${firm?.address ? `<div class="fg-sub">${esc(firm.address)}</div>` : ""}
             ${sellerMeta ? `<div class="fg-sub" style="margin-top:3px">${esc(sellerMeta)}</div>` : ""}
           </div>
           <div class="fg-hdr-right" style="${layout === "boxed" ? "" : "text-align:right"}">
             ${showCopy ? `<div class="fg-copy">${esc(copyTxt)}</div>` : ""}
             <div class="fg-doc-title">${esc(docTitle)}</div>
             <div class="fg-doc-no fg-num">${esc(doc.docNumber || "DRAFT")}</div>
             <div class="fg-doc-date">Date: ${esc(fmtDate(doc.issueDate, dateFmt))}</div>
             ${fs?.showDueDate !== false && doc.dueDate && docMeta.tracksPayment !== false ? `<div class="fg-doc-date">Due: ${esc(fmtDate(doc.dueDate, dateFmt))}</div>` : ""}
           </div>
         </div>`;

  const detailsRows = [
    ["Place of Supply", helpers.stateLabel(doc.placeOfSupplyCode)],
    hasAnyTax ? ["Supply", doc.isInterState ? "Inter-State (IGST)" : (doc.isIntraUt ? "Intra-UT (CGST+UTGST)" : "Intra-State (CGST+SGST)")] : null,
    doc.poNumber ? ["PO / Order", `${doc.poNumber}${doc.buyerOrderDate ? ` (${fmtDate(doc.buyerOrderDate, dateFmt)})` : ""}`] : null,
    doc.siteLocation ? ["Site", doc.siteLocation] : null,
    doc.vehicleNumber ? ["Vehicle", doc.vehicleNumber] : null,
    (doc.dispatchedThrough || doc.transportMode) ? ["Dispatch", doc.dispatchedThrough || doc.transportMode] : null,
    doc.destination ? ["Destination", doc.destination] : null,
    doc.servicePeriodFrom ? ["Period", `${fmtDate(doc.servicePeriodFrom, dateFmt)}${doc.servicePeriodTo ? ` to ${fmtDate(doc.servicePeriodTo, dateFmt)}` : ""}`] : null
  ].filter(Boolean);

  const upiUri = (fs?.showUpi && fs?.upiId) ? helpers.buildUpiUri(fs.upiId, sellerName, dueVal > 0 ? dueVal : doc.grandTotal, doc.docNumber) : "";
  const qrSvg = upiUri ? helpers.buildUpiQrSvg(upiUri) : "";

  const vars = `--inv-primary:${theme.primary};--inv-primary-dark:${theme.primaryDark};--inv-soft:${theme.softBg};--inv-border:${theme.border};--inv-ink:${theme.ink};`;

  return `<div class="fg-sheet fg-layout-${layout}" style="${vars}">
    ${isCancelled ? `<div class="fg-wm">CANCELLED</div>` : ""}
    ${headerHtml}
    <div class="fg-parties">
      <div class="fg-party-box">
        <div class="fg-lbl">${doc.docType === "QUOTATION" ? "Quote For" : "Bill To"}</div>
        <div class="fg-party-name">${esc(doc.partyName || "Cash / Walk-in")}</div>
        ${doc.partyAddress ? `<div class="fg-sub">${esc(doc.partyAddress)}</div>` : ""}
        <div class="fg-sub" style="margin-top:2px">${esc([doc.partyGstin ? `GSTIN: ${doc.partyGstin}` : "", doc.partyPhone ? `Ph: ${doc.partyPhone}` : "", doc.partyEmail || ""].filter(Boolean).join(" · "))}</div>
        ${doc.shippingAddress && doc.shippingAddress !== doc.partyAddress ? `<div class="fg-sub" style="margin-top:3px"><b>Ship To:</b> ${esc(doc.shippingAddress)}</div>` : ""}
      </div>
      <div class="fg-party-box">
        <div class="fg-lbl">Details</div>
        ${detailsRows.map(([k, v]) => `<div class="fg-ref-row"><span>${esc(k)}</span><b class="fg-num">${esc(v)}</b></div>`).join("")}
      </div>
    </div>
    ${doc.workDetails ? `<div class="fg-work"><div class="fg-lbl">Work / Service Details</div><div>${esc(doc.workDetails)}</div></div>` : ""}
    <table class="fg-table">
      <thead><tr>
        <th style="width:28px">#</th>
        <th>Item / Service</th>
        ${hasHsn ? `<th style="width:70px">HSN/SAC</th>` : ""}
        <th class="r" style="width:72px">Qty</th>
        <th class="r" style="width:86px">Rate</th>
        ${hasDisc ? `<th class="r" style="width:58px">Disc</th>` : ""}
        ${hasAnyTax ? `<th class="r" style="width:54px">GST</th>` : ""}
        <th class="r" style="width:98px">Amount (₹)</th>
      </tr></thead>
      <tbody>
        ${(doc.lines || []).map((l, i) => {
          const metaParts = [
            (l.altUnitUsed && Number(l.unitFactor) > 1.0001 && l.baseUnit) ? `= ${trimQty((Number(l.quantity) || 0) * Number(l.unitFactor))} ${l.baseUnit}` : "",
            Number(l.freeQty) > 0.001 ? `+${trimQty(l.freeQty)} free` : "",
            l.serialNo ? `S/N: ${l.serialNo}` : ""
          ].filter(Boolean).join(" · ");
          const discTxt = l.discountType === "fixed" && Number(l.discountValue) > 0 ? `₹${trimQty(l.discountValue)}` : (Number(l.discountPct) > 0 ? `${trimQty(l.discountPct)}%` : "—");
          return `<tr>
            <td class="fg-num fg-muted">${i + 1}</td>
            <td>
              <div class="fg-item-name">${esc(l.name || "Item")}</div>
              ${l.description ? `<div class="fg-item-desc">${esc(l.description)}</div>` : ""}
              ${metaParts ? `<div class="fg-item-meta">${esc(metaParts)}</div>` : ""}
            </td>
            ${hasHsn ? `<td class="fg-num fg-muted">${esc(l.hsnSac || "")}</td>` : ""}
            <td class="r fg-num">${esc(showUnit && l.unit ? `${trimQty(l.quantity)} ${l.unit}` : trimQty(l.quantity))}</td>
            <td class="r fg-num">${fmtPlain(l.rate)}</td>
            ${hasDisc ? `<td class="r fg-num fg-muted">${esc(discTxt)}</td>` : ""}
            ${hasAnyTax ? `<td class="r fg-num fg-muted">${Number(l.gstRate) > 0 ? `${trimQty(l.gstRate)}%` : "0%"}</td>` : ""}
            <td class="r fg-num"><b>${fmtPlain(hasAnyTax ? l.lineTotal : l.taxableValue)}</b></td>
          </tr>`;
        }).join("")}
      </tbody>
    </table>
    <div class="fg-bottom">
      <div>
        ${fs?.showAmountWords !== false ? `<div class="fg-lbl">Amount in Words</div><div class="fg-words">${esc(doc.amountInWords || helpers.amountInWords(doc.grandTotal))}</div>` : ""}
        ${(fs?.showTaxInWords || layout === "tally") && hasAnyTax && totalTaxVal > 0.01 ? `<div class="fg-lbl">Tax in Words</div><div class="fg-sub" style="margin-bottom:5px">${esc(helpers.amountInWords(totalTaxVal))}</div>` : ""}
        ${(fs?.showBankDetails !== false && (fs?.bankName || fs?.bankAccountNumber)) ? `<div style="display:flex;gap:12px;align-items:flex-start">
          <div class="fg-bank"><div class="fg-lbl">Bank Details</div>${fs.bankName ? `<div><b>${esc(fs.bankName)}</b></div>` : ""}${fs.bankAccountNumber ? `<div class="fg-num">A/c: ${esc(fs.bankAccountNumber)}</div>` : ""}${fs.bankIfsc ? `<div class="fg-num">IFSC: ${esc(fs.bankIfsc)}</div>` : ""}${fs.showUpi && fs.upiId ? `<div class="fg-num" style="margin-top:2px"><b>UPI:</b> ${esc(fs.upiId)}</div>` : ""}</div>
          ${qrSvg ? `<div style="border:1px solid var(--inv-border);padding:2px;background:#fff">${qrSvg}</div>` : ""}
        </div>` : (fs?.showUpi && fs?.upiId ? `<div class="fg-bank fg-num"><b>UPI:</b> ${esc(fs.upiId)}</div>` : "")}
      </div>
      <div>
        ${Number(doc.billDiscountAmount) > 0.009 ? `<div class="fg-tot-row"><span>${doc.billDiscountBeforeGst ? "Bill Disc (pre-GST)" : "Bill Discount"}</span><span class="fg-num">- ${fmtInr(doc.billDiscountAmount)}</span></div>` : ""}
        <div class="fg-tot-row"><span>${hasAnyTax ? "Taxable Value" : "Subtotal"}</span><span class="fg-num">${fmtInr(doc.taxableTotal)}</span></div>
        ${hasAnyTax ? (doc.isInterState ? `<div class="fg-tot-row"><span>IGST</span><span class="fg-num">${fmtInr(doc.igstTotal)}</span></div>` : `<div class="fg-tot-row"><span>CGST</span><span class="fg-num">${fmtInr(doc.cgstTotal)}</span></div><div class="fg-tot-row"><span>${doc.isIntraUt ? "UTGST" : "SGST"}</span><span class="fg-num">${fmtInr(doc.isIntraUt ? doc.utgstTotal : doc.sgstTotal)}</span></div>`) : ""}
        ${fs?.showRoundOff !== false && Math.abs(Number(doc.roundOff) || 0) > 0.001 ? `<div class="fg-tot-row fg-muted"><span>Round Off</span><span class="fg-num">${Number(doc.roundOff) >= 0 ? "+" : ""}${Number(doc.roundOff).toFixed(2)}</span></div>` : ""}
        <div class="fg-grand"><span>TOTAL</span><span class="fg-num">${fmtInr(doc.grandTotal)}</span></div>
        ${docMeta.tracksPayment !== false && Number(doc.paidAmount) > 0.01 ? `<div class="fg-tot-row" style="margin-top:4px"><span>Paid</span><span class="fg-num">${fmtInr(doc.paidAmount)}</span></div><div class="fg-tot-row"><b>Balance Due</b><b class="fg-num">${fmtInr(dueVal)}</b></div>` : ""}
      </div>
    </div>
    ${hsnRows.length ? `<table class="fg-table fg-hsn"><thead><tr><th>HSN/SAC</th><th class="r">Rate</th><th class="r">Taxable</th><th class="r">CGST</th><th class="r">${doc.isIntraUt ? "UTGST" : "SGST"}</th><th class="r">IGST</th><th class="r">Total Tax</th></tr></thead><tbody>${hsnRows.map((r) => `<tr><td class="fg-num">${esc(r.hsnSac)}</td><td class="r fg-num">${r.gstRate}%</td><td class="r fg-num">${fmtPlain(r.taxableValue)}</td><td class="r fg-num">${fmtPlain(r.cgstAmount)}</td><td class="r fg-num">${fmtPlain(doc.isIntraUt ? r.utgstAmount : r.sgstAmount)}</td><td class="r fg-num">${fmtPlain(r.igstAmount)}</td><td class="r fg-num"><b>${fmtPlain(r.totalTax)}</b></td></tr>`).join("")}</tbody></table>` : ""}
    <div class="fg-foot">
      <div class="fg-foot-left">
        ${fs?.showNotes !== false && doc.notes ? `<div class="fg-lbl">Notes</div><div class="fg-notes">${esc(doc.notes)}</div>` : ""}
        ${fs?.showTerms !== false && effectiveTerms ? `<div class="fg-lbl">Terms &amp; Conditions</div><div class="fg-terms">${esc(effectiveTerms)}</div>` : ""}
        ${fs?.showDeclaration && fs?.declaration ? `<div class="fg-lbl" style="margin-top:5px">Declaration</div><div class="fg-terms">${esc(fs.declaration)}</div>` : ""}
      </div>
      <div class="fg-sig-wrap">
        ${fs?.showCustomerSeal ? `<div class="fg-sig" style="text-align:left"><div class="fg-sig-for">&nbsp;</div><div class="fg-sig-line">Customer Seal &amp; Sign</div></div>` : ""}
        <div class="fg-sig">
          <div class="fg-sig-for">For ${esc(sellerName.toUpperCase())}</div>
          <div class="fg-sig-line">${esc(fs?.signatureLabel || "Authorised Signatory")}</div>
        </div>
      </div>
    </div>
    ${fs?.showSystemGeneratedNote ? `<div class="fg-sysnote">This is a computer-generated document and does not require a physical signature.</div>` : ""}
  </div>`;
}

export function renderInvoicePrintHtml(doc, firm, fs, helpers, opts = {}) {
  return `<!doctype html><html><head><meta charset="utf-8"><title>${esc(doc.docNumber || doc.docType)}</title>
  <style>body{margin:0;padding:20px;background:#f5f5f4;color:#1c1917}${MULTI_LAYOUT_INVOICE_CSS}@media print{body{padding:0;background:#fff}}</style>
  </head><body>${renderInvoiceInnerHtml(doc, firm, fs, helpers, opts)}</body></html>`;
}
