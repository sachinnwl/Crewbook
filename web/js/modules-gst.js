// CrewBook v5.0 — Desktop Invoices, Books of Account & Material Stock Workspace
import {
  GST_DOC_ID_SETTINGS,
  GST_DOC_ID_PARTIES,
  GST_DOC_ID_ITEMS,
  GST_DOC_ID_PAYMENTS,
  GST_DOC_ID_STOCK_LOG,
  GST_DOC_ID_PURCHASE_ORDERS,
  GST_DOC_ID_PURCHASES,
  GST_DOC_ID_DEBIT_NOTES,
  GST_MAX_SHARD_BYTES,
  GST_DOC_TYPES,
  GST_CORE_DOC_TYPES,
  GST_DOC_TYPE_MAP,
  INDIAN_STATES,
  GST_SLABS,
  COMMON_UNITS,
  ADJUSTMENT_REASONS,
  INVOICE_LAYOUTS,
  INVOICE_THEMES,
  normalizeLayoutId,
  round2,
  fmtInr,
  escHtml,
  stateLabelForCode,
  financialYearKey,
  formatDisplayDate,
  shardDocIdForFy,
  inferStateCode,
  validateGstin,
  buildInvoiceShareText,
  buildEmailSubject,
  computeStockValuation,
  duplicateAsDraft,
  convertDocToType,
  getFirmSettings,
  isFirmTrader,
  computeDocumentTotals,
  resolveDocStatus,
  peekNextDocNumber,
  raiseCounterIfHigher,
  nextDocNumber,
  computeStockDeltas,
  computePartyLedger,
  computeGstKpis,
  MINIMALIST_INVOICE_CSS,
  buildGstDocumentInnerHtml,
  buildGstDocumentPrintHtml,
  buildPartyStatementHtml,
  isFreeGstBackup,
  buildFreeGstImportPlan
} from "./gst-engine.js";
import {
  openItemHistoryModal,
  renderPurchasesPanel,
  renderDebitNotesPanel
} from "./modules-gst-trader.js";

let activeSubTab = "docs";
let docTypeFilter = "ALL";
let showMoreTypes = false;
let docSearch = "";
let partyTypeFilter = "ALL";
let lowStockOnly = false;
let itemsSubView = "catalog";
let itemSearch = "";
let settingsFirmId = "";

const COPY_STAMP_OPTIONS = [
  "ORIGINAL FOR RECIPIENT",
  "DUPLICATE FOR TRANSPORTER",
  "TRIPLICATE FOR SUPPLIER",
  ""
];

function mkId(prefix) {
  return `${prefix}_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`;
}

function ensureEditorStyles() {
  let st = document.getElementById("fg-editor-styles");
  if (!st) {
    st = document.createElement("style");
    st.id = "fg-editor-styles";
    document.head.appendChild(st);
  }
  st.textContent = `
    .fg-split{display:grid;grid-template-columns:minmax(360px,1.04fr) minmax(380px,1fr);gap:16px;align-items:start}
    .fg-split-form{max-height:78vh;overflow:auto;padding-right:6px}
    .fg-split-preview{position:sticky;top:0;max-height:78vh;overflow:auto;background:#e7e5e4;border-radius:10px;padding:10px 12px;border:1px solid #d6d3d1}
    .fg-preview-scale{transform-origin:top center}
    .fg-line-card{border:1px solid var(--border);border-radius:10px;padding:10px;margin-bottom:8px;background:var(--surface,rgba(255,255,255,0.02))}
    .fg-num-badge{display:inline-flex;align-items:center;gap:6px;padding:6px 12px;border-radius:8px;background:#f5f5f4;border:1px solid #d6d3d1;color:#1c1917;font-family:"JetBrains Mono",ui-monospace,monospace;font-weight:800;font-size:15px}
    .fg-toggle-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(175px,1fr));gap:8px;margin-top:8px}
    .fg-check{display:flex;align-items:center;gap:7px;font-size:12px;cursor:pointer;user-select:none}
    .fg-swatch-row{display:flex;gap:6px;align-items:center;flex-wrap:wrap}
    .fg-swatch{width:22px;height:22px;border-radius:50%;border:2px solid transparent;cursor:pointer;padding:0;transition:transform .12s}
    .fg-swatch:hover{transform:scale(1.1)}
    .fg-swatch.active{border-color:#fff;box-shadow:0 0 0 2px #1c1917}
    .fg-type-pill{display:inline-flex;align-items:center;gap:6px;padding:4px 10px;border-radius:999px;font-size:11.5px;font-weight:700;cursor:pointer;border:1px solid rgba(255,255,255,0.28);background:rgba(255,255,255,0.12);color:#fff}
    .fg-type-pill.trader{background:rgba(16,185,129,0.28);border-color:rgba(110,231,183,0.65)}
    .fg-act-strip{display:flex;gap:4px;flex-wrap:wrap;align-items:center}
    @media (max-width:1060px){.fg-split{grid-template-columns:1fr}.fg-split-form,.fg-split-preview{max-height:none;position:static}}
    ${MINIMALIST_INVOICE_CSS}
  `;
}

async function saveGstShard(ctx, docId, label, shortCode, payloadObj) {
  const json = JSON.stringify(payloadObj);
  const bytes = new Blob([json]).size;
  if (bytes >= GST_MAX_SHARD_BYTES) {
    throw new Error(`Cloud shard ${docId} exceeds safe size (${Math.round(bytes / 1024)} KB). Please export a backup and archive older entries.`);
  }
  await ctx.saveDoc("profile", docId, {
    companyName: label,
    shortCode,
    sitesCsv: "",
    defaultSlipFooter: json
  });
}

function downloadBlob(filename, content, mime) {
  const blob = new Blob([content], { type: mime });
  const a = document.createElement("a");
  a.href = URL.createObjectURL(blob);
  a.download = filename;
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 1500);
}

function openModalShell(title, subtitle, bodyHtml, widthPx = 760) {
  const back = document.createElement("div");
  back.className = "modal-backdrop";
  back.innerHTML = `<div class="modal-panel" style="max-width:${widthPx}px;width:97%;padding:18px 20px;max-height:94vh;overflow:auto">
    <div style="display:flex;justify-content:space-between;align-items:flex-start;gap:12px;margin-bottom:12px;border-bottom:1px solid var(--border);padding-bottom:10px">
      <div><h3 style="margin:0">${escHtml(title)}</h3>${subtitle ? `<div class="muted" style="font-size:12px;margin-top:2px">${escHtml(subtitle)}</div>` : ""}</div>
      <button type="button" class="btn btn-sm" data-mclose="1">Close</button>
    </div>
    <div>${bodyHtml}</div>
  </div>`;
  const close = () => {
    document.removeEventListener("keydown", onKey);
    back.remove();
  };
  const onKey = (e) => { if (e.key === "Escape") close(); };
  document.addEventListener("keydown", onKey);
  back.addEventListener("mousedown", (e) => { if (e.target === back) back.dataset.bd = "1"; });
  back.addEventListener("click", (e) => {
    if (e.target === back && back.dataset.bd === "1") close();
    delete back.dataset.bd;
  });
  back.querySelector("[data-mclose]").onclick = close;
  document.body.appendChild(back);
  return { modal: back, close };
}

function getEffectiveDateFmt(gst, firms, firmId) {
  const f = firms.find((x) => x.id === firmId) || firms[0];
  return getFirmSettings(gst.settings, f?.id, f?.gstNumber).dateFormat || "dd-mon-yyyy";
}

async function copyText(text, ctx, okMsg = "Payment summary copied.") {
  try {
    await navigator.clipboard.writeText(text);
    ctx.toast(okMsg, "ok");
  } catch {
    ctx.toast("Copy failed — select text manually.", "warn");
  }
}

function shareViaWhatsApp(doc, firm, fs, ctx) {
  const text = buildInvoiceShareText(doc, firm, fs);
  if (navigator.clipboard?.writeText) navigator.clipboard.writeText(text).catch(() => {});
  const digits = String(doc.partyPhone || "").replace(/\D/g, "").slice(-10);
  const target = digits.length === 10 ? `https://wa.me/91${digits}?text=${encodeURIComponent(text)}` : `https://wa.me/?text=${encodeURIComponent(text)}`;
  window.open(target, "_blank", "noopener,noreferrer");
  ctx.toast("WhatsApp opened & invoice summary copied.", "ok");
}

function shareViaEmail(doc, firm, fs, ctx) {
  const subj = encodeURIComponent(buildEmailSubject(doc, firm));
  const body = encodeURIComponent(buildInvoiceShareText(doc, firm, fs));
  const to = encodeURIComponent(String(doc.partyEmail || "").trim());
  window.location.href = `mailto:${to}?subject=${subj}&body=${body}`;
  ctx.toast("Email draft opened.", "ok");
}

function buildBooksCsv(documents, payments, fs) {
  const q = (v) => `"${String(v ?? "").replace(/"/g, '""')}"`;
  const lines = [
    "CrewBook — Books of Account Export",
    `Opening Bank Balance,${round2(fs?.openingBankBalance || 0)},Opening Cash Balance,${round2(fs?.openingCashBalance || 0)},As Of,${q(fs?.openingBalanceDate || "")}`,
    "",
    "Invoices & Bills",
    "Date,Number,Type,Party,Work Details,Subtotal,CGST,SGST,UTGST,IGST,Total,Paid,Balance Due,Status",
    ...(documents || []).map((d) => {
      const due = Math.max(0, round2((Number(d.grandTotal) || 0) - (Number(d.paidAmount) || 0)));
      return [
        q(formatDisplayDate(d.issueDate, fs?.dateFormat)), q(d.docNumber),
        q(GST_DOC_TYPE_MAP[d.docType]?.label || d.docType), q(d.partyName),
        q(d.workDetails || ""), round2(d.taxableTotal ?? d.subtotal),
        round2(d.cgstTotal || 0), round2(d.sgstTotal || 0), round2(d.utgstTotal || 0), round2(d.igstTotal || 0),
        round2(d.grandTotal), round2(d.paidAmount || 0), due, q(d.status)
      ].join(",");
    }),
    "",
    "Cash & Bank Book",
    "Date,Party,Direction,Mode,Reference,Linked Doc,Amount,Note",
    ...(payments || []).map((p) => [
      q(formatDisplayDate(p.paymentDate, fs?.dateFormat)), q(p.partyName),
      q(p.direction === "RECEIPT_IN" ? "Receipt In" : "Payment Out"), q(p.mode),
      q(p.referenceNo || ""), q(p.docNumber || "On Account"), round2(p.amount), q(p.note || "")
    ].join(","))
  ];
  return lines.join("\n");
}

function getCombinedOpeningBalances(gst, firms, firmIdFilter = "") {
  const activeFirms = firmIdFilter ? firms.filter((f) => f.id === firmIdFilter) : firms;
  const seen = new Set();
  let bank = 0, cash = 0, date = "";
  for (const f of activeFirms) {
    if (seen.has(f.id)) continue;
    seen.add(f.id);
    const fs = getFirmSettings(gst.settings, f.id, f.gstNumber);
    bank += Number(fs.openingBankBalance) || 0;
    cash += Number(fs.openingCashBalance) || 0;
    if (!date && fs.openingBalanceDate) date = fs.openingBalanceDate;
  }
  return { bank: round2(bank), cash: round2(cash), date };
}

export function renderGstBilling(el, ctx) {
  ensureEditorStyles();
  const gst = ctx.getGstState();
  const firms = ctx.getFirms();
  const activeFirm = firms.find((f) => f.id === ctx.firmId) || firms[0];
  const activeFs = getFirmSettings(gst.settings, activeFirm?.id, activeFirm?.gstNumber);
  const trader = isFirmTrader(gst.settings, activeFirm?.id);
  const kpis = computeGstKpis(gst, activeFirm?.id || "");
  const ringPct = Math.round(kpis.collectionRatio * 100);
  const ringDash = 157.08;
  const ringOffset = ringDash * (1 - kpis.collectionRatio);

  if (!trader && itemsSubView !== "catalog") itemsSubView = "catalog";

  const tabs = [
    ["docs", `Invoices & Bills (${gst.documents.filter((d) => !activeFirm || !d.firmId || d.firmId === activeFirm.id).length})`],
    ["parties", `Parties & Ledgers (${gst.parties.length})`],
    ["items", trader ? `Items & Stock (${gst.items.length})` : `Services (${gst.items.filter((i) => i.type === "SERVICE").length || gst.items.length})`],
    ["books", `Cash & Books (${gst.payments.length})`],
    ["settings", "Settings & Design"]
  ];

  el.innerHTML = `
    <div class="hero" style="margin-bottom:14px">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:18px;flex-wrap:wrap">
        <div>
          <div style="display:flex;align-items:center;gap:10px;flex-wrap:wrap">
            <div class="hero-kicker"><span class="sync-dot online"></span> ${escHtml(activeFirm?.companyName || "INVOICING")} · FY ${escHtml(kpis.fyKey)}</div>
            <button type="button" class="fg-type-pill ${trader ? "trader" : ""}" id="gst-toggle-biztype" title="Switch firm between Service Provider (clean, no stock clutter) and Trader (full inventory, POs & debit notes)">
              ${trader ? "Trader · Stock ON" : "Service · Clean"} ⇄
            </button>
          </div>
          <div class="hero-num mono" data-count-inr="${kpis.totalBilledFy}">${fmtInr(kpis.totalBilledFy)}</div>
          <div style="display:flex;gap:18px;margin-top:8px;font-size:12.5px;flex-wrap:wrap">
            <span>Collected: <b class="mono" style="color:#6ee7b7">${fmtInr(kpis.totalCollectedFy)}</b></span>
            <span>Outstanding: <b class="mono" style="color:${kpis.overdueCount ? "#fca5a5" : "#fde68a"}">${fmtInr(kpis.outstanding)}</b></span>
            ${kpis.overdueCount ? `<span class="badge danger">${kpis.overdueCount} Overdue</span>` : ""}
            ${trader && kpis.lowStockCount ? `<span class="badge warn">${kpis.lowStockCount} Low Stock</span>` : ""}
          </div>
        </div>
        <div style="display:flex;align-items:center;gap:14px">
          <div style="text-align:center">
            <svg width="64" height="64" viewBox="0 0 64 64">
              <circle cx="32" cy="32" r="25" fill="none" stroke="rgba(255,255,255,0.16)" stroke-width="6"/>
              <circle class="ring-progress" cx="32" cy="32" r="25" fill="none" stroke="#34d399" stroke-width="6"
                stroke-linecap="round" stroke-dasharray="${ringDash}" stroke-dashoffset="${ringOffset}" transform="rotate(-90 32 32)"/>
              <text x="32" y="36" text-anchor="middle" fill="#fff" font-size="13" font-weight="700" font-family="JetBrains Mono,monospace">${ringPct}%</text>
            </svg>
            <div style="font-size:10.5px;opacity:.75">Collected</div>
          </div>
          <button class="btn btn-primary" id="gst-new-inv-btn">+ New Invoice</button>
        </div>
      </div>
    </div>

    <div style="display:flex;gap:8px;flex-wrap:wrap;margin-bottom:14px">
      ${tabs.map(([id, label]) => `<button class="btn btn-sm ${activeSubTab === id ? "btn-primary" : ""}" data-gtab="${id}">${escHtml(label)}</button>`).join("")}
    </div>

    <div id="gst-tab-body"></div>
  `;

  el.querySelector("#gst-toggle-biztype").onclick = async () => {
    if (!activeFirm) return;
    const nextType = trader ? "SERVICE_PROVIDER" : "TRADER";
    const nextFs = { ...activeFs, firmId: activeFirm.id, businessType: nextType };
    const nextSettings = { ...gst.settings, byFirm: { ...(gst.settings.byFirm || {}), [activeFirm.id]: nextFs }, updatedAtMs: Date.now() };
    await saveGstShard(ctx, GST_DOC_ID_SETTINGS, "GST Settings", "GST", { v: 1, ...nextSettings });
    ctx.toast(`${activeFirm.companyName} set to ${nextType === "TRADER" ? "Trader (Stock ON)" : "Service Provider (Clean mode)"}.`, "ok");
    renderGstBilling(el, ctx);
  };
  el.querySelector("#gst-new-inv-btn").onclick = () => openDocEditor(el, ctx, { docType: "TAX_INVOICE", firmId: activeFirm?.id });
  el.querySelectorAll("[data-gtab]").forEach((b) => {
    b.onclick = () => { activeSubTab = b.dataset.gtab; renderGstBilling(el, ctx); };
  });

  const body = el.querySelector("#gst-tab-body");
  if (activeSubTab === "docs") renderDocsTab(body, el, ctx, gst, firms, activeFirm, activeFs, trader);
  else if (activeSubTab === "parties") renderPartiesTab(body, el, ctx, gst, firms, activeFirm);
  else if (activeSubTab === "items") renderItemsTab(body, el, ctx, gst, firms, activeFirm, activeFs, trader);
  else if (activeSubTab === "books") renderBooksTab(body, el, ctx, gst, firms, activeFirm);
  else renderSettingsTab(body, el, ctx, gst, firms);
}

function renderDocsTab(body, rootEl, ctx, gst, firms, activeFirm, activeFs, trader) {
  const firmDocs = gst.documents.filter((d) => !activeFirm || !d.firmId || d.firmId === activeFirm.id);
  const filtered = firmDocs.filter((d) => {
    if (docTypeFilter !== "ALL" && d.docType !== docTypeFilter) return false;
    const q = docSearch.trim().toLowerCase();
    if (!q) return true;
    return String(d.docNumber || "").toLowerCase().includes(q) ||
      String(d.partyName || "").toLowerCase().includes(q) ||
      String(d.workDetails || "").toLowerCase().includes(q) ||
      String(d.siteLocation || "").toLowerCase().includes(q);
  });

  const fyNow = financialYearKey(new Date().toISOString().slice(0, 10));
  const nextNoPreview = peekNextDocNumber(activeFs, "TAX_INVOICE", fyNow);
  const shownTypes = showMoreTypes ? GST_DOC_TYPES : GST_CORE_DOC_TYPES;

  body.innerHTML = `
    <div class="toolbar" style="margin-bottom:12px;flex-wrap:wrap;gap:8px">
      <div style="display:flex;gap:6px;flex-wrap:wrap;align-items:center">
        <button class="btn btn-sm ${docTypeFilter === "ALL" ? "btn-primary" : ""}" data-dtf="ALL">All</button>
        ${shownTypes.map((t) => `<button class="btn btn-sm ${docTypeFilter === t.id ? "btn-primary" : ""}" data-dtf="${t.id}">${escHtml(t.shortLabel)}</button>`).join("")}
        <button class="btn btn-sm" id="gst-more-types">${showMoreTypes ? "Less ▴" : "+ SO / Est / CN ▾"}</button>
      </div>
      <div style="display:flex;gap:8px;flex-wrap:wrap;align-items:center">
        <span class="muted" style="font-size:11.5px">Next: <b class="mono">${escHtml(nextNoPreview)}</b></span>
        <input class="input" id="gst-doc-search" placeholder="Search bill no., party, work…" value="${escHtml(docSearch)}" style="min-width:200px"/>
        <button class="btn btn-sm" id="gst-new-quote-btn">+ Quote</button>
        <button class="btn btn-sm" id="gst-new-dc-btn">+ Challan</button>
        <button class="btn btn-sm" id="gst-new-bos-btn">+ Bill of Supply</button>
      </div>
    </div>
    ${filtered.length === 0 ? `
      <div class="card empty-state">
        <div style="font-size:15px;font-weight:700;margin-bottom:4px">No documents found</div>
        <div class="muted" style="margin-bottom:12px">Create a Tax Invoice, Bill of Supply, Quotation, or Delivery Challan — or import your Free-GST-Billing backup in Settings &amp; Design.</div>
        <button class="btn btn-primary" id="gst-empty-inv">+ Create First Invoice</button>
      </div>
    ` : `
      <div class="card" style="padding:0;overflow:auto">
        <table class="table compact">
          <thead><tr><th>Date</th><th>Number</th><th>Type</th><th>Party &amp; Work Details</th><th class="r">Total</th><th class="r">Due</th><th>Status</th><th>Share &amp; Actions</th></tr></thead>
          <tbody>
            ${filtered.map((d) => {
              const due = Math.max(0, round2((d.grandTotal || 0) - (d.paidAmount || 0)));
              const sCls = d.status === "PAID" ? "ok" : d.status === "OVERDUE" || d.status === "CANCELLED" ? "danger" : d.status === "PARTIAL" ? "warn" : d.status === "CONVERTED" ? "info" : "";
              const dFmt = getEffectiveDateFmt(gst, firms, d.firmId);
              const subLine = d.workDetails || d.siteLocation || "";
              const canConvert = ["QUOTATION", "SALES_ORDER", "PROFORMA", "DELIVERY_CHALLAN"].includes(d.docType) && d.status !== "CONVERTED" && d.status !== "CANCELLED";
              return `<tr style="${d.status === "CANCELLED" ? "opacity:.68" : ""}">
                <td class="mono" style="white-space:nowrap">${escHtml(formatDisplayDate(d.issueDate, dFmt))}</td>
                <td class="mono" style="white-space:nowrap"><b>${escHtml(d.docNumber || "DRAFT")}</b></td>
                <td>${escHtml(GST_DOC_TYPE_MAP[d.docType]?.shortLabel || d.docType)}</td>
                <td>
                  <b>${escHtml(d.partyName)}</b>
                  ${subLine ? `<div class="muted" style="font-size:11px;max-width:250px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap" title="${escHtml(subLine)}">${escHtml(subLine)}</div>` : ""}
                </td>
                <td class="r mono"><b>${fmtInr(d.grandTotal)}</b></td>
                <td class="r mono" style="color:${due > 0.5 && d.docType !== "CREDIT_NOTE" && d.status !== "CANCELLED" ? "#d97706" : "inherit"}">${GST_DOC_TYPE_MAP[d.docType]?.affectsRec && d.docType !== "CREDIT_NOTE" && d.status !== "CANCELLED" ? fmtInr(due) : "—"}</td>
                <td><span class="badge ${sCls}">${escHtml(d.status)}</span></td>
                <td>
                  <div class="fg-act-strip">
                    <button class="btn btn-sm" data-dpdf="${d.id}" title="Print / Save A4 PDF">PDF</button>
                    <button class="btn btn-sm" data-dwa="${d.id}" title="Share on WhatsApp">WA</button>
                    <button class="btn btn-sm" data-dmail="${d.id}" title="Send by Email">Mail</button>
                    <button class="btn btn-sm" data-dcopy="${d.id}" title="Copy Payment Summary">Copy</button>
                    <button class="btn btn-sm" data-dedit="${d.id}">Edit</button>
                    <button class="btn btn-sm" data-ddup="${d.id}" title="Duplicate as Draft">Dup</button>
                    ${canConvert ? `<button class="btn btn-sm" data-dconv="${d.id}" title="Convert to Tax Invoice">→ Inv</button>` : ""}
                    ${(d.docType === "TAX_INVOICE" || d.docType === "BILL_OF_SUPPLY") && d.status !== "CANCELLED" && due > 0.5 ? `<button class="btn btn-sm btn-primary" data-dpay="${d.id}">Pay</button>` : ""}
                    ${d.docType === "TAX_INVOICE" && d.status !== "DRAFT" && d.status !== "CANCELLED" ? `<button class="btn btn-sm" data-dcn="${d.id}" title="Issue Credit Note">CN</button>` : ""}
                    ${d.status !== "CANCELLED" && d.status !== "DRAFT" ? `<button class="btn btn-sm" data-dcancel="${d.id}" title="Cancel document (keeps serial number)">Void</button>` : ""}
                    <button class="btn btn-sm btn-danger" data-ddel="${d.id}">Del</button>
                  </div>
                </td>
              </tr>`;
            }).join("")}
          </tbody>
        </table>
      </div>
    `}
  `;

  body.querySelectorAll("[data-dtf]").forEach((b) => {
    b.onclick = () => { docTypeFilter = b.dataset.dtf; renderDocsTab(body, rootEl, ctx, gst, firms, activeFirm, activeFs, trader); };
  });
  body.querySelector("#gst-more-types").onclick = () => { showMoreTypes = !showMoreTypes; renderDocsTab(body, rootEl, ctx, gst, firms, activeFirm, activeFs, trader); };
  const searchEl = body.querySelector("#gst-doc-search");
  searchEl.oninput = () => {
    docSearch = searchEl.value;
    const pos = searchEl.selectionStart;
    renderDocsTab(body, rootEl, ctx, gst, firms, activeFirm, activeFs, trader);
    const next = body.querySelector("#gst-doc-search");
    if (next) { next.focus(); next.setSelectionRange(pos, pos); }
  };
  body.querySelector("#gst-new-quote-btn").onclick = () => openDocEditor(rootEl, ctx, { docType: "QUOTATION", firmId: activeFirm?.id });
  body.querySelector("#gst-new-dc-btn").onclick = () => openDocEditor(rootEl, ctx, { docType: "DELIVERY_CHALLAN", firmId: activeFirm?.id });
  body.querySelector("#gst-new-bos-btn").onclick = () => openDocEditor(rootEl, ctx, { docType: "BILL_OF_SUPPLY", firmId: activeFirm?.id });
  const emptyInv = body.querySelector("#gst-empty-inv");
  if (emptyInv) emptyInv.onclick = () => openDocEditor(rootEl, ctx, { docType: "TAX_INVOICE", firmId: activeFirm?.id });

  const docFirmAndSet = (doc) => {
    const firm = firms.find((f) => f.id === doc.firmId) || activeFirm || firms[0];
    return { firm, fs: getFirmSettings(gst.settings, firm?.id, firm?.gstNumber) };
  };

  body.querySelectorAll("[data-dpdf]").forEach((b) => {
    b.onclick = () => {
      const doc = gst.documents.find((x) => x.id === b.dataset.dpdf);
      if (!doc) return;
      const { firm, fs } = docFirmAndSet(doc);
      ctx.printHtml(buildGstDocumentPrintHtml(doc, firm, fs), doc.docNumber || "Invoice");
    };
  });
  body.querySelectorAll("[data-dwa]").forEach((b) => {
    b.onclick = () => {
      const doc = gst.documents.find((x) => x.id === b.dataset.dwa);
      if (!doc) return;
      const { firm, fs } = docFirmAndSet(doc);
      shareViaWhatsApp(doc, firm, fs, ctx);
    };
  });
  body.querySelectorAll("[data-dmail]").forEach((b) => {
    b.onclick = () => {
      const doc = gst.documents.find((x) => x.id === b.dataset.dmail);
      if (!doc) return;
      const { firm, fs } = docFirmAndSet(doc);
      shareViaEmail(doc, firm, fs, ctx);
    };
  });
  body.querySelectorAll("[data-dcopy]").forEach((b) => {
    b.onclick = () => {
      const doc = gst.documents.find((x) => x.id === b.dataset.dcopy);
      if (!doc) return;
      const { firm, fs } = docFirmAndSet(doc);
      copyText(buildInvoiceShareText(doc, firm, fs), ctx);
    };
  });
  body.querySelectorAll("[data-dedit]").forEach((b) => {
    b.onclick = () => openDocEditor(rootEl, ctx, gst.documents.find((x) => x.id === b.dataset.dedit));
  });
  body.querySelectorAll("[data-dpay]").forEach((b) => {
    b.onclick = () => openPaymentModal(rootEl, ctx, gst.documents.find((x) => x.id === b.dataset.dpay));
  });
  body.querySelectorAll("[data-ddup]").forEach((b) => {
    b.onclick = () => {
      const src = gst.documents.find((x) => x.id === b.dataset.ddup);
      if (!src) return;
      openDocEditor(rootEl, ctx, duplicateAsDraft(src));
    };
  });
  body.querySelectorAll("[data-dconv]").forEach((b) => {
    b.onclick = async () => {
      const src = gst.documents.find((x) => x.id === b.dataset.dconv);
      if (!src) return;
      const ok = await ctx.confirm({
        title: `Convert ${src.docNumber} to Tax Invoice?`,
        message: `Creates a numbered Tax Invoice for ${src.partyName} (${fmtInr(src.grandTotal)}) and marks this source Converted.`,
        detail: trader ? "Goods lines will deduct from current stock." : "Service firm — zero stock impact.",
        confirmLabel: "Convert to Invoice"
      });
      if (!ok) return;
      await persistDocument(ctx, convertDocToType(src, "TAX_INVOICE"), true);
      ctx.toast("Converted to Tax Invoice.", "ok");
      renderGstBilling(rootEl, ctx);
    };
  });
  body.querySelectorAll("[data-dcn]").forEach((b) => {
    b.onclick = async () => {
      const inv = gst.documents.find((x) => x.id === b.dataset.dcn);
      if (!inv) return;
      const ok = await ctx.confirm({
        title: `Issue Credit Note for ${inv.docNumber}?`,
        message: `Creates a Credit Note for ${inv.partyName} (${fmtInr(inv.grandTotal)}) linked to this invoice.`,
        detail: trader ? "Good-condition Goods lines will return to stock." : "Service firm — zero stock impact.",
        confirmLabel: "Issue Credit Note"
      });
      if (!ok) return;
      await persistDocument(ctx, convertDocToType(inv, "CREDIT_NOTE"), false);
      ctx.toast("Credit Note issued.", "ok");
      renderGstBilling(rootEl, ctx);
    };
  });
  body.querySelectorAll("[data-dcancel]").forEach((b) => {
    b.onclick = async () => {
      const doc = gst.documents.find((x) => x.id === b.dataset.dcancel);
      if (!doc) return;
      const ok = await ctx.confirm({
        title: `Cancel ${doc.docNumber}?`,
        message: "Keeps the invoice number intact with a CANCELLED watermark and excludes it from totals.",
        detail: trader ? "Any deducted Goods stock will be restored." : "",
        confirmLabel: "Cancel (Keep #)",
        danger: true
      });
      if (!ok) return;
      const fy = doc.fyKey || financialYearKey(doc.issueDate);
      const cancelled = { ...doc, status: "CANCELLED", stockApplied: {}, updatedAtMs: Date.now() };
      const sameFy = gst.documents.filter((x) => (x.fyKey || financialYearKey(x.issueDate)) === fy && x.id !== doc.id);
      await saveGstShard(ctx, shardDocIdForFy(fy), `GST Docs ${fy}`, "DOC", { v: 1, docs: [...sameFy, cancelled] });
      const deltas = computeStockDeltas(doc, cancelled, isFirmTrader(gst.settings, doc.firmId));
      if (Object.keys(deltas).length) await applyStockDeltas(ctx, gst, deltas, { ...cancelled, docNumber: `${doc.docNumber} (Cancelled)` });
      ctx.toast(`${doc.docNumber} cancelled (number preserved).`, "ok");
      renderGstBilling(rootEl, ctx);
    };
  });
  body.querySelectorAll("[data-ddel]").forEach((b) => {
    b.onclick = async () => {
      const doc = gst.documents.find((x) => x.id === b.dataset.ddel);
      if (!doc) return;
      const ok = await ctx.confirm({
        title: `Delete ${doc.docNumber || "Document"}?`,
        message: "Removes this document from your register.",
        detail: trader ? "Any stock deducted by Goods lines will be restored automatically." : "",
        confirmLabel: "Delete Document",
        danger: true
      });
      if (!ok) return;
      const fy = doc.fyKey || financialYearKey(doc.issueDate);
      const shardId = shardDocIdForFy(fy);
      const sameFy = gst.documents.filter((x) => (x.fyKey || financialYearKey(x.issueDate)) === fy && x.id !== doc.id);
      await saveGstShard(ctx, shardId, `GST Docs ${fy}`, "DOC", { v: 1, docs: sameFy });
      const deltas = computeStockDeltas(doc, null, isFirmTrader(gst.settings, doc.firmId));
      if (Object.keys(deltas).length) await applyStockDeltas(ctx, gst, deltas, { ...doc, docNumber: `${doc.docNumber} (Deleted)` });
      ctx.toast("Document deleted.", "ok");
      renderGstBilling(rootEl, ctx);
    };
  });
}

async function applyStockDeltas(ctx, gst, deltas, refDoc) {
  const items = gst.items.map((x) => ({ ...x }));
  const moves = [...(gst.stockMovements || [])];
  const today = new Date().toISOString().slice(0, 10);
  const now = Date.now();
  let changed = false;
  for (const [itemId, delta] of Object.entries(deltas)) {
    const idx = items.findIndex((i) => i.id === itemId);
    if (idx < 0) continue;
    items[idx].currentStock = round2((Number(items[idx].currentStock) || 0) + delta);
    items[idx].updatedAtMs = now;
    changed = true;
    moves.unshift({
      id: mkId("stk"), firmId: refDoc.firmId || "", itemId, itemName: items[idx].name,
      moveType: refDoc.docType === "CREDIT_NOTE" ? "CREDIT_RETURN" : refDoc.docType === "DELIVERY_CHALLAN" ? "CHALLAN_OUT" : delta < 0 ? "SALE_OUT" : "ADJUSTMENT",
      qtyDelta: delta, refDocId: refDoc.id || "", refDocNumber: refDoc.docNumber || "", date: today,
      reason: GST_DOC_TYPE_MAP[refDoc.docType]?.label || "", note: "", timestampMs: now
    });
  }
  if (changed) {
    await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items });
    await saveGstShard(ctx, GST_DOC_ID_STOCK_LOG, "GST Stock Log", "STK", { v: 1, moves: moves.slice(0, 500) });
  }
}

async function persistDocument(ctx, rawDoc, markSourceConverted = false, receivedNow = 0, receivedMode = "UPI") {
  const gst = ctx.getGstState();
  const firms = ctx.getFirms();
  const firm = firms.find((f) => f.id === rawDoc.firmId) || firms[0];
  const fyKey = financialYearKey(rawDoc.issueDate || new Date().toISOString().slice(0, 10));
  const shardId = shardDocIdForFy(fyKey);
  const id = rawDoc.id || mkId("gst");
  const prevDoc = gst.documents.find((d) => d.id === id) || null;
  const fs = getFirmSettings(gst.settings, firm?.id || rawDoc.firmId, firm?.gstNumber);
  const trader = isFirmTrader(gst.settings, firm?.id || rawDoc.firmId);

  let docNumber = String(rawDoc.docNumber || "").trim();
  let updatedFs = null;
  if (!docNumber) {
    const next = nextDocNumber(fs, firm?.shortCode, rawDoc.docType, fyKey);
    docNumber = next.number;
    updatedFs = next.firmSettings;
  } else {
    const raised = raiseCounterIfHigher(fs, rawDoc.docType, fyKey, docNumber);
    if (JSON.stringify(raised.countersByFy) !== JSON.stringify(fs.countersByFy)) updatedFs = raised;
  }
  if (updatedFs) {
    const nextSettings = { ...gst.settings, byFirm: { ...(gst.settings.byFirm || {}), [firm?.id || rawDoc.firmId]: updatedFs }, updatedAtMs: Date.now() };
    await saveGstShard(ctx, GST_DOC_ID_SETTINGS, "GST Settings", "GST", { v: 1, ...nextSettings });
  }

  const paidNow = Math.max(0, round2(Number(receivedNow) || 0));
  const basePaid = round2((Number(rawDoc.paidAmount) || 0) + (prevDoc ? 0 : paidNow));
  const computed = computeDocumentTotals({
    ...rawDoc, id, docNumber, fyKey,
    firmId: firm?.id || rawDoc.firmId,
    firmName: firm?.companyName || rawDoc.firmName,
    firmGstin: firm?.gstNumber || rawDoc.firmGstin,
    firmStateCode: inferStateCode(firm?.gstNumber, fs.stateCode),
    roundOffMode: rawDoc.roundOffMode || fs.roundOffMode || "nearest",
    paidAmount: basePaid,
    updatedAtMs: Date.now()
  });
  computed.status = resolveDocStatus(computed);

  const deltas = computeStockDeltas(prevDoc, computed, trader);
  const nextApplied = {};
  if (trader && computed.status !== "DRAFT" && computed.status !== "CANCELLED") {
    const meta = GST_DOC_TYPE_MAP[computed.docType];
    const sign = meta?.stockOut ? -1 : meta?.stockReturn ? 1 : 0;
    if (sign !== 0) {
      for (const l of computed.lines || []) {
        if (!l.itemId || l.itemType !== "GOODS" || l.isDeliveryCharge) continue;
        if (computed.docType === "CREDIT_NOTE" && l.returnCondition === "Damaged") continue;
        const effQty = ((Number(l.quantity) || 0) + Math.max(0, Number(l.freeQty) || 0)) * (Number(l.unitFactor) > 0 ? Number(l.unitFactor) : 1);
        if (effQty > 0) nextApplied[l.itemId] = round2((nextApplied[l.itemId] || 0) + sign * effQty);
      }
    }
  }
  computed.stockApplied = nextApplied;

  const shardList = gst.documents.filter((d) => (d.fyKey || financialYearKey(d.issueDate)) === fyKey && d.id !== id);
  shardList.push(computed);
  await saveGstShard(ctx, shardId, `GST Docs ${fyKey}`, "DOC", { v: 1, docs: shardList });

  if (!prevDoc && paidNow > 0.01 && GST_DOC_TYPE_MAP[computed.docType]?.tracksPayment) {
    const pay = {
      id: mkId("pay"), partyId: computed.partyId || "", partyName: computed.partyName,
      docId: computed.id, docNumber: computed.docNumber, firmId: computed.firmId,
      direction: "RECEIPT_IN", amount: paidNow, mode: receivedMode || "UPI",
      referenceNo: "", paymentDate: computed.issueDate, note: "Received at billing", updatedAtMs: Date.now()
    };
    await saveGstShard(ctx, GST_DOC_ID_PAYMENTS, "GST Payments", "PAY", { v: 1, payments: [pay, ...(gst.payments || [])] });
  }

  if (markSourceConverted && computed.linkedDocId) {
    const src = gst.documents.find((d) => d.id === computed.linkedDocId);
    if (src) {
      const sFy = src.fyKey || financialYearKey(src.issueDate);
      const sList = gst.documents.filter((d) => (d.fyKey || financialYearKey(d.issueDate)) === sFy)
        .map((d) => (d.id === src.id ? { ...d, status: "CONVERTED", updatedAtMs: Date.now() } : d));
      await saveGstShard(ctx, shardDocIdForFy(sFy), `GST Docs ${sFy}`, "DOC", { v: 1, docs: sList });
    }
  }

  if (Object.keys(deltas).length) await applyStockDeltas(ctx, gst, deltas, computed);
  return computed;
}

function openDocEditor(rootEl, ctx, initial = {}) {
  ensureEditorStyles();
  const gst = ctx.getGstState();
  const firms = ctx.getFirms();
  const today = new Date().toISOString().slice(0, 10);
  const defaultFirm = firms.find((f) => f.id === (initial.firmId || ctx.firmId)) || firms[0];
  const initFs = getFirmSettings(gst.settings, defaultFirm?.id, defaultFirm?.gstNumber);
  const initIssue = initial.issueDate || today;
  const initFy = financialYearKey(initIssue);
  const initDocType = initial.docType || "TAX_INVOICE";
  let docNumberTouched = Boolean(initial.docNumber);
  let previewLayout = normalizeLayoutId(initFs.pdfTemplate || "minimal");
  let previewTheme = initFs.invoiceTheme || "warm_stone";
  let receivedNow = 0;
  let receivedMode = "UPI";
  let showExtras = Boolean(
    initial.partyGstin || initial.vehicleNumber || initial.transportMode || initial.dispatchFrom ||
    initial.buyerOrderDate || initial.destination || initial.billDiscountValue ||
    (initial.lines || []).some((l) => (Number(l.gstRate) || 0) > 0 || (Number(l.discountPct) || 0) > 0 || String(l.hsnSac || "").trim())
  );

  const working = {
    id: initial.id || "",
    docType: initDocType,
    docNumber: initial.docNumber || peekNextDocNumber(initFs, initDocType, initFy),
    firmId: defaultFirm?.id || "utility",
    firmName: defaultFirm?.companyName || "",
    firmGstin: defaultFirm?.gstNumber || "",
    firmStateCode: inferStateCode(defaultFirm?.gstNumber, initFs.stateCode),
    siteLocation: initial.siteLocation || "",
    workDetails: initial.workDetails || "",
    partyId: initial.partyId || "",
    partyName: initial.partyName || "",
    partyGstin: initial.partyGstin || "",
    partyPhone: initial.partyPhone || "",
    partyEmail: initial.partyEmail || "",
    partyAddress: initial.partyAddress || "",
    shippingAddress: initial.shippingAddress || "",
    placeOfSupplyCode: initial.placeOfSupplyCode || initFs.stateCode || "27",
    issueDate: initIssue,
    dueDate: initial.dueDate || new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10),
    poNumber: initial.poNumber || "",
    buyerOrderDate: initial.buyerOrderDate || "",
    dispatchedThrough: initial.dispatchedThrough || initial.transportMode || "",
    destination: initial.destination || "",
    vehicleNumber: initial.vehicleNumber || "",
    servicePeriodFrom: initial.servicePeriodFrom || "",
    servicePeriodTo: initial.servicePeriodTo || "",
    isTaxInclusive: Boolean(initial.isTaxInclusive),
    billDiscountType: initial.billDiscountType || "percent",
    billDiscountValue: Number(initial.billDiscountValue) || 0,
    billDiscountBeforeGst: Boolean(initial.billDiscountBeforeGst),
    roundOffMode: initial.roundOffMode || initFs.roundOffMode || "nearest",
    copyLabel: initial.copyLabel !== undefined ? initial.copyLabel : "ORIGINAL FOR RECIPIENT",
    notes: initial.notes || "",
    customTerms: initial.customTerms || "",
    status: initial.status || "SENT",
    paidAmount: Number(initial.paidAmount) || 0,
    linkedDocId: initial.linkedDocId || "",
    linkedDocNumber: initial.linkedDocNumber || "",
    lines: (initial.lines && initial.lines.length)
      ? initial.lines.map((l) => ({ ...l, description: l.description || "", gstRate: Number(l.gstRate) || 0, discountPct: Number(l.discountPct) || 0, freeQty: Number(l.freeQty) || 0, unitFactor: Number(l.unitFactor) || 1, returnCondition: l.returnCondition || "Good" }))
      : [{ itemId: "", name: "", description: "", itemType: isFirmTrader(gst.settings, defaultFirm?.id) ? "GOODS" : "SERVICE", hsnSac: "", quantity: 1, freeQty: 0, unit: "", baseUnit: "", altUnit: "", altUnitUsed: false, unitFactor: 1, rate: 0, purchaseRate: 0, discountPct: 0, gstRate: 18, serialNo: "", returnCondition: "Good" }]
  };

  const { modal, close } = openModalShell(
    working.id ? `Edit ${working.docNumber || GST_DOC_TYPE_MAP[working.docType]?.label}` : `New ${GST_DOC_TYPE_MAP[working.docType]?.label}`,
    "Live A4 multi-layout preview — pick any design or color theme without losing your draft.",
    `<div id="ged-content"></div>`,
    1340
  );

  const refreshLivePreview = () => {
    const firm = firms.find((f) => f.id === working.firmId) || firms[0];
    const fs = getFirmSettings(gst.settings, firm?.id, firm?.gstNumber);
    working.firmGstin = firm?.gstNumber || "";
    working.firmStateCode = inferStateCode(firm?.gstNumber, fs.stateCode);
    const preview = computeDocumentTotals(working);
    preview.lines.forEach((pl, i) => {
      const cell = modal.querySelector(`[data-ltotal="${i}"]`);
      if (cell) cell.textContent = fmtInr((preview.cgstTotal + preview.sgstTotal + preview.utgstTotal + preview.igstTotal) > 0 ? pl.lineTotal : pl.taxableValue);
    });
    const prevHost = modal.querySelector("#ged-live-preview");
    if (prevHost) {
      prevHost.innerHTML = buildGstDocumentInnerHtml(preview, firm, fs, {
        isPreview: true,
        layoutOverride: previewLayout,
        themeOverride: previewTheme
      });
    }
    const totalEl = modal.querySelector("#ged-grand-live");
    if (totalEl) totalEl.textContent = fmtInr(preview.grandTotal);
    const gstat = modal.querySelector("#ged-gstin-msg");
    if (gstat) {
      const v = validateGstin(working.partyGstin);
      gstat.className = v.message ? (v.valid ? "gst-field-ok" : "gst-field-err") : "";
      gstat.textContent = v.message;
    }
  };

  const rerender = () => {
    const firm = firms.find((f) => f.id === working.firmId) || firms[0];
    const fs = getFirmSettings(gst.settings, firm?.id, firm?.gstNumber);
    const trader = isFirmTrader(gst.settings, firm?.id);
    const docMeta = GST_DOC_TYPE_MAP[working.docType] || {};
    const preview = computeDocumentTotals(working);
    const gVal = validateGstin(working.partyGstin);

    const host = modal.querySelector("#ged-content");
    host.innerHTML = `
      <div class="fg-split">
        <div class="fg-split-form">
          <div class="grid-3" style="gap:8px;margin-bottom:8px">
            <label class="field">Document Type
              <select class="input" id="ged-type">${GST_DOC_TYPES.map((t) => `<option value="${t.id}" ${working.docType === t.id ? "selected" : ""}>${escHtml(t.label)}</option>`).join("")}</select>
            </label>
            <label class="field">Number
              <input class="input mono" id="ged-no" value="${escHtml(working.docNumber)}" />
            </label>
            <label class="field">Billing Firm
              <select class="input" id="ged-firm">${firms.map((f) => `<option value="${f.id}" ${working.firmId === f.id ? "selected" : ""}>${escHtml(f.companyName)}</option>`).join("")}</select>
            </label>
          </div>

          <div class="grid-2" style="gap:8px;margin-bottom:8px">
            <label class="field">Saved Party
              <select class="input" id="ged-party-pick">
                <option value="">— Choose or type below —</option>
                ${gst.parties.map((p) => `<option value="${p.id}" ${working.partyId === p.id ? "selected" : ""}>${escHtml(p.name)}</option>`).join("")}
              </select>
            </label>
            <label class="field">Party Name *
              <input class="input" id="ged-pname" value="${escHtml(working.partyName)}" />
            </label>
          </div>

          <div class="grid-3" style="gap:8px;margin-bottom:8px">
            <label class="field">Issue Date<input class="input" type="date" id="ged-idate" value="${escHtml(working.issueDate)}" /></label>
            <label class="field">Due Date<input class="input" type="date" id="ged-ddate" value="${escHtml(working.dueDate)}" /></label>
            <label class="field">PO / Ref No.<input class="input" id="ged-po" value="${escHtml(working.poNumber)}" /></label>
          </div>

          <label class="field" style="margin-bottom:10px">Work Details / Subject
            <input class="input" id="ged-work" value="${escHtml(working.workDetails)}" placeholder="Optional scope or supply summary" />
          </label>

          <div style="display:flex;justify-content:space-between;align-items:center;margin:10px 0 8px;flex-wrap:wrap;gap:6px">
            <b style="font-size:12.5px">Line Items ${trader ? "(Material / Service)" : "(Services)"}</b>
            <div style="display:flex;gap:6px;align-items:center;flex-wrap:wrap">
              ${trader ? `<input class="input" id="ged-barcode" placeholder="Scan Barcode / SKU" style="width:140px;padding:4px 7px;font-size:11.5px" />` : `<button type="button" class="btn btn-sm" id="ged-prefill">⚡ Salary Sheet</button>`}
              <select class="input" id="ged-cat-add" style="width:auto;padding:4px 8px;font-size:12px">
                <option value="">+ From Catalog…</option>
                ${gst.items.filter((i) => trader || i.type === "SERVICE").map((i) => `<option value="${i.id}">${escHtml(i.name)} (${fmtInr(i.salePrice)})</option>`).join("")}
              </select>
              <button type="button" class="btn btn-sm btn-primary" id="ged-add-line">+ Line</button>
            </div>
          </div>

          <div id="ged-lines-wrap">
            ${working.lines.map((l, idx) => {
              const estProfit = trader && Number(l.purchaseRate) > 0 ? round2((Number(l.rate) - Number(l.purchaseRate)) * (Number(l.quantity) || 0)) : null;
              return `<div class="fg-line-card">
                <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;margin-bottom:6px">
                  <span class="muted" style="font-size:11px;font-weight:700">ITEM #${idx + 1}${estProfit !== null ? ` · <span style="color:${estProfit >= 0 ? "#059669" : "#dc2626"}">Est. Profit ${fmtInr(estProfit)}</span>` : ""}</span>
                  <div style="display:flex;align-items:center;gap:8px">
                    <b class="mono" style="font-size:12.5px" data-ltotal="${idx}">${fmtInr(preview.lines[idx]?.lineTotal || 0)}</b>
                    ${working.lines.length > 1 ? `<button type="button" class="btn btn-sm btn-danger" data-lrm="${idx}" style="padding:2px 8px">×</button>` : ""}
                  </div>
                </div>
                <input class="input" data-lf="name" data-li="${idx}" value="${escHtml(l.name)}" placeholder="Item / Service name *" style="margin-bottom:6px;font-weight:600" />
                <textarea class="input" data-lf="description" data-li="${idx}" rows="1" placeholder="Description (optional)" style="margin-bottom:6px;font-size:12px">${escHtml(l.description || "")}</textarea>
                <div class="grid-4" style="gap:6px">
                  <label class="field" style="font-size:11px">Qty<input class="input mono" type="number" step="any" data-lf="quantity" data-li="${idx}" value="${l.quantity}" /></label>
                  <label class="field" style="font-size:11px">Unit<input class="input" data-lf="unit" data-li="${idx}" value="${escHtml(l.unit || "")}" placeholder="Nos" /></label>
                  <label class="field" style="font-size:11px">Rate ₹<input class="input mono" type="number" step="any" data-lf="rate" data-li="${idx}" value="${l.rate}" /></label>
                  <label class="field" style="font-size:11px">GST %<select class="input mono" data-lf="gstRate" data-li="${idx}">${GST_SLABS.map((g) => `<option value="${g}" ${Number(l.gstRate) === g ? "selected" : ""}>${g}%</option>`).join("")}</select></label>
                </div>
                ${showExtras || trader ? `
                  <div class="grid-3" style="gap:6px;margin-top:6px">
                    <label class="field" style="font-size:11px">HSN/SAC<input class="input mono" data-lf="hsnSac" data-li="${idx}" value="${escHtml(l.hsnSac || "")}" /></label>
                    <label class="field" style="font-size:11px">Disc %<input class="input mono" type="number" step="any" data-lf="discountPct" data-li="${idx}" value="${l.discountPct || 0}" /></label>
                    ${trader ? `<label class="field" style="font-size:11px">Free Qty<input class="input mono" type="number" step="any" data-lf="freeQty" data-li="${idx}" value="${l.freeQty || 0}" /></label>` : `<div></div>`}
                  </div>
                ` : ""}
                ${trader && (l.altUnit || working.docType === "CREDIT_NOTE" || l.serialNo) ? `
                  <div style="display:flex;gap:8px;align-items:center;margin-top:6px;flex-wrap:wrap">
                    ${l.altUnit ? `<label class="fg-check"><input type="checkbox" data-lalt="${idx}" ${l.altUnitUsed ? "checked" : ""} /> Use Alt Unit (${escHtml(l.altUnit)} × ${l.unitFactor})</label>` : ""}
                    ${working.docType === "CREDIT_NOTE" ? `<label class="field" style="font-size:10.5px;flex-direction:row;align-items:center;gap:4px">Return:<select class="input" style="padding:2px 6px" data-lf="returnCondition" data-li="${idx}"><option value="Good" ${l.returnCondition !== "Damaged" ? "selected" : ""}>Good (Restock)</option><option value="Damaged" ${l.returnCondition === "Damaged" ? "selected" : ""}>Damaged (No Restock)</option></select></label>` : ""}
                    <input class="input" data-lf="serialNo" data-li="${idx}" value="${escHtml(l.serialNo || "")}" placeholder="Serial / Batch (opt)" style="max-width:160px;padding:3px 7px;font-size:11px" />
                  </div>
                ` : ""}
              </div>`;
            }).join("")}
          </div>

          <button type="button" class="btn btn-sm" id="ged-toggle-extras" style="width:100%;margin:4px 0 10px">
            ${showExtras ? "▾ Hide Discount, GSTIN, Round-Off & Dispatch Details" : "▸ Bill Discount, GSTIN, Copy Stamp, Round-Off & Dispatch"}
          </button>

          ${showExtras ? `
            <div class="card" style="padding:10px;margin-bottom:10px">
              <div class="grid-3" style="gap:8px;margin-bottom:8px">
                <label class="field" style="font-size:11px">Bill Discount
                  <div style="display:flex;gap:4px">
                    <input class="input mono" type="number" step="any" id="ged-bdisc" value="${working.billDiscountValue || 0}" style="flex:1" />
                    <select class="input" id="ged-bdisct" style="width:54px"><option value="percent" ${working.billDiscountType === "percent" ? "selected" : ""}>%</option><option value="fixed" ${working.billDiscountType === "fixed" ? "selected" : ""}>₹</option></select>
                  </div>
                </label>
                <label class="field" style="font-size:11px">Round-Off
                  <select class="input" id="ged-round">
                    ${[["nearest", "Nearest ₹"], ["up", "Round Up"], ["down", "Round Down"], ["none", "Exact Paise"]].map(([k, l]) => `<option value="${k}" ${working.roundOffMode === k ? "selected" : ""}>${l}</option>`).join("")}
                  </select>
                </label>
                ${docMeta.showsCopyStamp !== false ? `<label class="field" style="font-size:11px">Copy Stamp
                  <select class="input" id="ged-copy">${COPY_STAMP_OPTIONS.map((c) => `<option value="${c}" ${working.copyLabel === c ? "selected" : ""}>${c || "None"}</option>`).join("")}</select>
                </label>` : `<div></div>`}
              </div>
              <div style="display:flex;gap:14px;flex-wrap:wrap;margin-bottom:8px">
                <label class="fg-check"><input type="checkbox" id="ged-bdisc-pre" ${working.billDiscountBeforeGst ? "checked" : ""} /> Bill discount before GST</label>
                <label class="fg-check"><input type="checkbox" id="ged-inclusive" ${working.isTaxInclusive ? "checked" : ""} /> Rates are tax-inclusive</label>
              </div>
              <div class="grid-2" style="gap:8px;margin-bottom:8px">
                <label class="field" style="font-size:11px">Buyer GSTIN
                  <input class="input mono" id="ged-pgst" maxlength="15" value="${escHtml(working.partyGstin)}" />
                  <small id="ged-gstin-msg" class="${gVal.message ? (gVal.valid ? "gst-field-ok" : "gst-field-err") : ""}">${escHtml(gVal.message)}</small>
                </label>
                <label class="field" style="font-size:11px">Place of Supply
                  <select class="input" id="ged-pos">${INDIAN_STATES.map(([c, n]) => `<option value="${c}" ${working.placeOfSupplyCode === c ? "selected" : ""}>${c} - ${n}</option>`).join("")}</select>
                </label>
                <label class="field" style="font-size:11px">Buyer Order Date<input class="input" type="date" id="ged-bodate" value="${escHtml(working.buyerOrderDate)}" /></label>
                <label class="field" style="font-size:11px">Site / Location<input class="input" id="ged-site" value="${escHtml(working.siteLocation)}" /></label>
                <label class="field" style="font-size:11px">Vehicle No.<input class="input mono" id="ged-veh" value="${escHtml(working.vehicleNumber)}" /></label>
                <label class="field" style="font-size:11px">Dispatched Through<input class="input" id="ged-tmode" value="${escHtml(working.dispatchedThrough)}" /></label>
                <label class="field" style="font-size:11px">Destination<input class="input" id="ged-dest" value="${escHtml(working.destination)}" /></label>
                <label class="field" style="font-size:11px">Email (for sharing)<input class="input" id="ged-pemail" value="${escHtml(working.partyEmail)}" /></label>
              </div>
            </div>
          ` : ""}

          ${!working.id && docMeta.tracksPayment ? `
            <div class="card" style="padding:10px;margin-bottom:10px;border-color:rgba(16,185,129,.35)">
              <div class="grid-2" style="gap:8px">
                <label class="field" style="font-size:11px">Received Now ₹ (instant receipt)
                  <input class="input mono" type="number" step="any" id="ged-recnow" value="${receivedNow || ""}" placeholder="0.00" />
                </label>
                <label class="field" style="font-size:11px">Payment Mode
                  <select class="input" id="ged-recmode">
                    <option value="UPI" ${receivedMode === "UPI" ? "selected" : ""}>UPI</option>
                    <option value="BANK_NEFT" ${receivedMode === "BANK_NEFT" ? "selected" : ""}>Bank / NEFT</option>
                    <option value="CASH" ${receivedMode === "CASH" ? "selected" : ""}>Cash</option>
                    <option value="CHEQUE" ${receivedMode === "CHEQUE" ? "selected" : ""}>Cheque</option>
                  </select>
                </label>
              </div>
            </div>
          ` : ""}

          <label class="field" style="margin-bottom:8px">Notes<textarea class="input" id="ged-notes" rows="2">${escHtml(working.notes)}</textarea></label>
          <label class="field" style="margin-bottom:8px">Terms &amp; Conditions (blank uses firm default)<textarea class="input" id="ged-terms" rows="2" placeholder="${escHtml(fs.terms || "")}">${escHtml(working.customTerms)}</textarea></label>

          <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:8px;padding-top:10px;border-top:1px solid var(--border)">
            <label class="fg-check"><input type="checkbox" id="ged-draft" ${working.status === "DRAFT" ? "checked" : ""} /> Save as Draft</label>
            <div style="font-size:13px">Total: <b class="mono" id="ged-grand-live" style="font-size:15px">${fmtInr(preview.grandTotal)}</b></div>
          </div>
          <div style="display:flex;justify-content:flex-end;gap:8px;margin-top:12px;flex-wrap:wrap">
            <button type="button" class="btn" id="ged-cancel">Cancel</button>
            <button type="button" class="btn" id="ged-save">Save</button>
            <button type="button" class="btn btn-primary" id="ged-save-print">Save &amp; PDF</button>
          </div>
        </div>

        <div class="fg-split-preview">
          <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap;margin-bottom:8px">
            <div style="display:flex;gap:4px;flex-wrap:wrap">
              ${INVOICE_LAYOUTS.map((ly) => `<button type="button" class="btn btn-sm ${previewLayout === ly.id ? "btn-primary" : ""}" style="padding:3px 8px;font-size:11px" data-pvlayout="${ly.id}">${escHtml(ly.label)}</button>`).join("")}
            </div>
            <div class="fg-swatch-row">
              ${INVOICE_THEMES.map((th) => `<button type="button" class="fg-swatch ${previewTheme === th.id ? "active" : ""}" style="background:${th.primary}" title="${escHtml(th.label)}" data-pvtheme="${th.id}"></button>`).join("")}
            </div>
          </div>
          <div id="ged-live-preview" class="fg-preview-scale"></div>
        </div>
      </div>
    `;

    refreshLivePreview();

    host.querySelectorAll("[data-pvlayout]").forEach((b) => {
      b.onclick = () => { previewLayout = b.dataset.pvlayout; rerender(); };
    });
    host.querySelectorAll("[data-pvtheme]").forEach((b) => {
      b.onclick = () => { previewTheme = b.dataset.pvtheme; rerender(); };
    });

    const syncAutoNumber = () => {
      if (!working.id && !docNumberTouched) {
        const f = firms.find((x) => x.id === working.firmId) || firms[0];
        working.docNumber = peekNextDocNumber(getFirmSettings(gst.settings, f?.id, f?.gstNumber), working.docType, financialYearKey(working.issueDate));
        const noEl = host.querySelector("#ged-no");
        if (noEl) noEl.value = working.docNumber;
      }
    };

    host.querySelector("#ged-type").onchange = (e) => { working.docType = e.target.value; syncAutoNumber(); rerender(); };
    host.querySelector("#ged-firm").onchange = (e) => {
      working.firmId = e.target.value;
      const f = firms.find((x) => x.id === working.firmId) || firms[0];
      const fSet = getFirmSettings(gst.settings, f?.id, f?.gstNumber);
      previewLayout = normalizeLayoutId(fSet.pdfTemplate || "minimal");
      previewTheme = fSet.invoiceTheme || "warm_stone";
      syncAutoNumber(); rerender();
    };
    host.querySelector("#ged-no").oninput = (e) => { working.docNumber = e.target.value; docNumberTouched = true; refreshLivePreview(); };
    host.querySelector("#ged-party-pick").onchange = (e) => {
      const p = gst.parties.find((x) => x.id === e.target.value);
      if (!p) return;
      working.partyId = p.id; working.partyName = p.name; working.partyGstin = p.gstin || "";
      working.partyPhone = p.phone || ""; working.partyEmail = p.email || ""; working.partyAddress = p.address || "";
      working.placeOfSupplyCode = inferStateCode(p.gstin, p.stateCode);
      rerender();
    };
    host.querySelector("#ged-pname").oninput = (e) => { working.partyName = e.target.value; refreshLivePreview(); };
    host.querySelector("#ged-idate").onchange = (e) => { working.issueDate = e.target.value; syncAutoNumber(); refreshLivePreview(); };
    host.querySelector("#ged-ddate").onchange = (e) => { working.dueDate = e.target.value; refreshLivePreview(); };
    host.querySelector("#ged-po").oninput = (e) => { working.poNumber = e.target.value; refreshLivePreview(); };
    host.querySelector("#ged-work").oninput = (e) => { working.workDetails = e.target.value; refreshLivePreview(); };
    host.querySelector("#ged-notes").oninput = (e) => { working.notes = e.target.value; refreshLivePreview(); };
    host.querySelector("#ged-terms").oninput = (e) => { working.customTerms = e.target.value; refreshLivePreview(); };
    host.querySelector("#ged-draft").onchange = (e) => { working.status = e.target.checked ? "DRAFT" : "SENT"; };
    host.querySelector("#ged-toggle-extras").onclick = () => { showExtras = !showExtras; rerender(); };

    const bindVal = (sel, key, upper = false, rer = false) => {
      const elx = host.querySelector(sel);
      if (!elx) return;
      const fn = (e) => {
        working[key] = upper ? e.target.value.toUpperCase() : e.target.value;
        if (upper) e.target.value = working[key];
        if (rer) rerender(); else refreshLivePreview();
      };
      elx.oninput = fn; elx.onchange = fn;
    };
    bindVal("#ged-pos", "placeOfSupplyCode");
    bindVal("#ged-bodate", "buyerOrderDate");
    bindVal("#ged-site", "siteLocation");
    bindVal("#ged-veh", "vehicleNumber", true);
    bindVal("#ged-tmode", "dispatchedThrough");
    bindVal("#ged-dest", "destination");
    bindVal("#ged-pemail", "partyEmail");
    bindVal("#ged-round", "roundOffMode");
    bindVal("#ged-copy", "copyLabel");

    const bd = host.querySelector("#ged-bdisc"); if (bd) bd.oninput = (e) => { working.billDiscountValue = Number(e.target.value) || 0; refreshLivePreview(); };
    const bdt = host.querySelector("#ged-bdisct"); if (bdt) bdt.onchange = (e) => { working.billDiscountType = e.target.value; refreshLivePreview(); };
    const bdp = host.querySelector("#ged-bdisc-pre"); if (bdp) bdp.onchange = (e) => { working.billDiscountBeforeGst = e.target.checked; refreshLivePreview(); };
    const inc = host.querySelector("#ged-inclusive"); if (inc) inc.onchange = (e) => { working.isTaxInclusive = e.target.checked; refreshLivePreview(); };
    const rn = host.querySelector("#ged-recnow"); if (rn) rn.oninput = (e) => { receivedNow = Number(e.target.value) || 0; };
    const rm = host.querySelector("#ged-recmode"); if (rm) rm.onchange = (e) => { receivedMode = e.target.value; };
    const pgst = host.querySelector("#ged-pgst");
    if (pgst) {
      pgst.oninput = (e) => {
        working.partyGstin = e.target.value.toUpperCase();
        e.target.value = working.partyGstin;
        if (/^\d{2}/.test(working.partyGstin) && INDIAN_STATES.some(([c]) => c === working.partyGstin.slice(0, 2))) {
          working.placeOfSupplyCode = working.partyGstin.slice(0, 2);
          const posEl = host.querySelector("#ged-pos");
          if (posEl) posEl.value = working.placeOfSupplyCode;
        }
        refreshLivePreview();
      };
    }

    const bc = host.querySelector("#ged-barcode");
    if (bc) {
      bc.onkeydown = (e) => {
        if (e.key !== "Enter") return;
        e.preventDefault();
        const q = e.target.value.trim().toLowerCase();
        const it = gst.items.find((x) => String(x.barcode || "").toLowerCase() === q || String(x.sku || "").toLowerCase() === q);
        if (!it) { ctx.toast(`No item matches "${q}".`, "warn"); return; }
        working.lines.push({ itemId: it.id, name: it.name, description: it.description || "", itemType: it.type, hsnSac: it.hsnSac || "", quantity: 1, freeQty: 0, unit: it.unit || "", baseUnit: it.unit || "", altUnit: it.altUnit || "", altUnitUsed: false, unitFactor: Number(it.unitFactor) || 1, rate: it.salePrice || 0, purchaseRate: it.purchasePrice || 0, discountPct: 0, gstRate: Number(it.gstRate) || 0, serialNo: "", returnCondition: "Good" });
        rerender();
      };
    }
    const pfBtn = host.querySelector("#ged-prefill");
    if (pfBtn) {
      pfBtn.onclick = () => {
        const pf = openModalShell("Pre-fill from Salary Sheet", "Choose month, site filter, and agency service charge %", `
          <div class="grid-3" style="gap:10px">
            <label class="field">Month<input class="input" type="month" id="pf-mo" value="${escHtml(ctx.month)}" /></label>
            <label class="field">Site (blank = all)<input class="input" id="pf-site" value="${escHtml(working.siteLocation)}" /></label>
            <label class="field">Service Charge %<input class="input mono" type="number" step="0.5" min="0" max="100" id="pf-pct" value="10" /></label>
          </div>
          <div style="display:flex;justify-content:flex-end;gap:8px;margin-top:12px">
            <button type="button" class="btn" id="pf-cancel">Cancel</button>
            <button type="button" class="btn btn-primary" id="pf-apply">Pre-fill Lines</button>
          </div>
        `, 500);
        pf.modal.querySelector("#pf-cancel").onclick = pf.close;
        pf.modal.querySelector("#pf-apply").onclick = () => {
          const mo = pf.modal.querySelector("#pf-mo").value || ctx.month;
          const st = pf.modal.querySelector("#pf-site").value.trim();
          const pct = Math.max(0, Number(pf.modal.querySelector("#pf-pct").value) || 0);
          const slips = (ctx.state.salary_slips || []).filter((s) =>
            s.firmId === working.firmId && s.monthYear === mo && s.sheetType === "ACTUAL" &&
            (!st || String(s.siteLocation || "").toLowerCase() === st.toLowerCase())
          );
          const gross = round2(slips.reduce((sum, s) => sum + (Number(s.grossEarnings) || 0), 0));
          if (gross <= 0) { ctx.toast(`No Actual salary slips found for ${mo}.`, "warn"); return; }
          working.siteLocation = st || working.siteLocation;
          working.workDetails = `MANPOWER SUPPLY — ${st || "ALL SITES"} (${mo})`;
          working.lines = [{ itemId: "", name: "Manpower Supply Services", description: `${st || "All Sites"} · ${mo} · ${slips.length} workers`, itemType: "SERVICE", hsnSac: "9985", quantity: 1, unit: "Month", rate: gross, discountPct: 0, gstRate: 18 }];
          if (pct > 0) working.lines.push({ itemId: "", name: `Agency Service Charge (${round2(pct)}%)`, description: "", itemType: "SERVICE", hsnSac: "9985", quantity: 1, unit: "Month", rate: round2(gross * pct / 100), discountPct: 0, gstRate: 18 });
          pf.close(); rerender();
        };
      };
    }

    host.querySelector("#ged-cat-add").onchange = (e) => {
      const it = gst.items.find((x) => x.id === e.target.value);
      if (!it) return;
      working.lines.push({ itemId: it.id, name: it.name, description: it.description || "", itemType: it.type, hsnSac: it.hsnSac || "", quantity: 1, freeQty: 0, unit: it.unit || "", baseUnit: it.unit || "", altUnit: it.altUnit || "", altUnitUsed: false, unitFactor: Number(it.unitFactor) || 1, rate: it.salePrice || 0, purchaseRate: it.purchasePrice || 0, discountPct: 0, gstRate: Number(it.gstRate) || 0, serialNo: "", returnCondition: "Good" });
      rerender();
    };
    host.querySelector("#ged-add-line").onclick = () => {
      working.lines.push({ itemId: "", name: "", description: "", itemType: trader ? "GOODS" : "SERVICE", hsnSac: "", quantity: 1, freeQty: 0, unit: "", unitFactor: 1, rate: 0, discountPct: 0, gstRate: 18, returnCondition: "Good" });
      rerender();
    };
    host.querySelectorAll("[data-lalt]").forEach((cb) => {
      cb.onchange = () => {
        const l = working.lines[Number(cb.dataset.lalt)];
        l.altUnitUsed = cb.checked;
        l.unit = cb.checked ? (l.altUnit || l.unit) : (l.baseUnit || l.unit);
        refreshLivePreview();
      };
    });
    host.querySelectorAll("[data-lf]").forEach((inp) => {
      const handler = () => {
        const idx = Number(inp.dataset.li);
        const f = inp.dataset.lf;
        working.lines[idx][f] = ["quantity", "freeQty", "rate", "discountPct", "gstRate"].includes(f) ? Number(inp.value) || 0 : inp.value;
        refreshLivePreview();
      };
      inp.oninput = handler;
      if (inp.tagName === "SELECT") inp.onchange = handler;
    });
    host.querySelectorAll("[data-lrm]").forEach((btn) => {
      btn.onclick = () => { working.lines.splice(Number(btn.dataset.lrm), 1); rerender(); };
    });

    const saveAndMaybePrint = async (printAfter) => {
      if (!working.partyName.trim()) { ctx.toast("Party name is required.", "err"); return; }
      const gCheck = validateGstin(working.partyGstin);
      if (!gCheck.valid) { ctx.toast(gCheck.message, "err"); return; }
      const validLines = working.lines.filter((l) => l.name.trim() || Number(l.rate) > 0);
      if (!validLines.length) { ctx.toast("Add at least one line item.", "err"); return; }
      try {
        const saved = await persistDocument(ctx, { ...working, lines: validLines }, false, receivedNow, receivedMode);
        ctx.toast(`Saved ${saved.docNumber}.`, "ok");
        close();
        renderGstBilling(rootEl, ctx);
        if (printAfter) {
          const f = firms.find((x) => x.id === saved.firmId) || firms[0];
          const fSet = getFirmSettings(ctx.getGstState().settings, saved.firmId, f?.gstNumber);
          ctx.printHtml(buildGstDocumentPrintHtml(saved, f, fSet, { layoutOverride: previewLayout, themeOverride: previewTheme }), saved.docNumber || "Invoice");
        }
      } catch (err) {
        ctx.toast(err.message || "Save failed.", "err");
      }
    };
    host.querySelector("#ged-cancel").onclick = close;
    host.querySelector("#ged-save").onclick = () => saveAndMaybePrint(false);
    host.querySelector("#ged-save-print").onclick = () => saveAndMaybePrint(true);
  };
  rerender();
}

function renderPartiesTab(body, rootEl, ctx, gst, firms, activeFirm) {
  const list = gst.parties.filter((p) => partyTypeFilter === "ALL" || p.type === partyTypeFilter);
  body.innerHTML = `
    <div class="toolbar" style="margin-bottom:12px">
      <div style="display:flex;gap:6px">
        ${[["ALL", `All (${gst.parties.length})`], ["CUSTOMER", "Customers"], ["VENDOR", "Suppliers"]].map(([id, lbl]) =>
          `<button class="btn btn-sm ${partyTypeFilter === id ? "btn-primary" : ""}" data-ptf="${id}">${lbl}</button>`
        ).join("")}
      </div>
      <button class="btn btn-primary btn-sm" id="gst-add-party">+ Add Party</button>
    </div>
    ${list.length === 0 ? `<div class="card empty-state"><div style="font-weight:700;margin-bottom:6px">No customers or suppliers yet</div><button class="btn btn-primary" id="gst-empty-party">+ Add First Party</button></div>` : `
      <div class="card" style="padding:0;overflow:auto">
        <table class="table compact">
          <thead><tr><th>Name</th><th>Type</th><th>Phone</th><th>State</th><th>GSTIN</th><th class="r">Ledger Balance</th><th>Actions</th></tr></thead>
          <tbody>
            ${list.map((p) => {
              const ldg = computePartyLedger(p, gst.documents, gst.payments, gst.purchases, gst.debitNotes);
              const bal = ldg.closingBalance;
              return `<tr>
                <td><b>${escHtml(p.name)}</b></td>
                <td><span class="badge ${p.type === "CUSTOMER" ? "ok" : "info"}">${p.type === "VENDOR" ? "SUPPLIER" : "CUSTOMER"}</span></td>
                <td class="mono">${escHtml(p.phone || "—")}</td>
                <td>${escHtml(stateLabelForCode(p.stateCode))}</td>
                <td class="mono muted">${escHtml(p.gstin || "—")}</td>
                <td class="r mono" style="color:${bal > 0.5 ? "#d97706" : "#059669"}"><b>${fmtInr(Math.abs(bal))}</b> <small>${bal > 0.5 ? "Dr" : bal < -0.5 ? "Cr" : ""}</small></td>
                <td style="white-space:nowrap">
                  <button class="btn btn-sm" data-pldg="${p.id}">Ledger</button>
                  <button class="btn btn-sm" data-pedit="${p.id}">Edit</button>
                  <button class="btn btn-sm btn-danger" data-pdel="${p.id}">Del</button>
                </td>
              </tr>`;
            }).join("")}
          </tbody>
        </table>
      </div>
    `}
  `;
  body.querySelectorAll("[data-ptf]").forEach((b) => { b.onclick = () => { partyTypeFilter = b.dataset.ptf; renderPartiesTab(body, rootEl, ctx, gst, firms, activeFirm); }; });
  const openAdd = () => openPartyModal(rootEl, ctx, null);
  body.querySelector("#gst-add-party").onclick = openAdd;
  const ep = body.querySelector("#gst-empty-party"); if (ep) ep.onclick = openAdd;
  body.querySelectorAll("[data-pedit]").forEach((b) => { b.onclick = () => openPartyModal(rootEl, ctx, gst.parties.find((x) => x.id === b.dataset.pedit)); });
  body.querySelectorAll("[data-pdel]").forEach((b) => {
    b.onclick = async () => {
      const p = gst.parties.find((x) => x.id === b.dataset.pdel);
      if (!p) return;
      const ok = await ctx.confirm({ title: `Remove "${p.name}"?`, message: "Past invoices keep their snapshot name.", confirmLabel: "Remove Party", danger: true });
      if (!ok) return;
      await saveGstShard(ctx, GST_DOC_ID_PARTIES, "GST Parties", "PTY", { v: 1, parties: gst.parties.filter((x) => x.id !== p.id) });
      ctx.toast("Party removed.", "ok");
      renderGstBilling(rootEl, ctx);
    };
  });
  body.querySelectorAll("[data-pldg]").forEach((b) => {
    b.onclick = () => {
      const p = gst.parties.find((x) => x.id === b.dataset.pldg);
      if (!p) return;
      const ldg = computePartyLedger(p, gst.documents, gst.payments, gst.purchases, gst.debitNotes);
      const firmName = activeFirm?.companyName || "CrewBook";
      const dFmt = getEffectiveDateFmt(gst, firms, activeFirm?.id);
      const { modal } = openModalShell(
        `${p.name} — Account Ledger`,
        `Closing Balance: ${fmtInr(Math.abs(ldg.closingBalance))} ${ldg.closingBalance >= 0 ? "Dr (Receivable)" : "Cr (Payable/Adv)"}`,
        `<div style="max-height:360px;overflow:auto"><table class="table compact">
          <thead><tr><th>Date</th><th>Ref</th><th>Description</th><th class="r">Debit</th><th class="r">Credit</th><th class="r">Balance</th></tr></thead>
          <tbody>${ldg.entries.length ? ldg.entries.map((e) => `<tr><td class="mono">${escHtml(e.date === "Opening" ? "Opening" : formatDisplayDate(e.date, dFmt))}</td><td class="mono">${escHtml(e.refNumber)}</td><td>${escHtml(e.description)}</td><td class="r mono">${e.debit ? fmtInr(e.debit) : "—"}</td><td class="r mono">${e.credit ? fmtInr(e.credit) : "—"}</td><td class="r mono"><b>${fmtInr(e.runningBalance)}</b></td></tr>`).join("") : `<tr><td colspan="6" class="muted">No transactions recorded yet.</td></tr>`}</tbody>
        </table></div>
        <div style="display:flex;gap:8px;justify-content:flex-end;margin-top:12px">
          ${ldg.closingBalance > 0.5 && p.phone ? `<a class="btn btn-sm" target="_blank" rel="noopener noreferrer" href="https://wa.me/91${p.phone.replace(/\D/g, "").slice(-10)}?text=${encodeURIComponent(`Hello ${p.name}, friendly payment reminder from ${firmName}: pending balance is ${fmtInr(ldg.closingBalance)}.`)}">WhatsApp Remind</a>` : ""}
          <button class="btn btn-primary btn-sm" id="ldg-print">Print Statement PDF</button>
        </div>`,
        740
      );
      modal.querySelector("#ldg-print").onclick = () => ctx.printHtml(buildPartyStatementHtml(ldg, firmName), `Ledger — ${p.name}`);
    };
  });
}

function openPartyModal(rootEl, ctx, existing) {
  const gst = ctx.getGstState();
  const p = existing || { type: "CUSTOMER", name: "", gstin: "", stateCode: "27", phone: "", email: "", address: "", openingBalance: 0, openingIsDebit: true };
  const initCheck = validateGstin(p.gstin);
  const { modal, close } = openModalShell(existing ? "Edit Party" : "Add Customer / Supplier", "", `
    <div class="grid-2" style="gap:10px">
      <label class="field">Type<select class="input" id="pm-type"><option value="CUSTOMER" ${p.type === "CUSTOMER" ? "selected" : ""}>Customer</option><option value="VENDOR" ${p.type === "VENDOR" ? "selected" : ""}>Supplier / Vendor</option></select></label>
      <label class="field">Party Name *<input class="input" id="pm-name" value="${escHtml(p.name)}" /></label>
      <label class="field">Phone<input class="input" id="pm-phone" value="${escHtml(p.phone)}" /></label>
      <label class="field">Email<input class="input" id="pm-email" value="${escHtml(p.email)}" /></label>
      <label class="field">Opening Balance ₹<input class="input mono" type="number" step="any" id="pm-op" value="${p.openingBalance || 0}" /></label>
      <label class="field">Opening Type<select class="input" id="pm-op-dir"><option value="DR" ${p.openingIsDebit !== false ? "selected" : ""}>Dr — Receivable</option><option value="CR" ${p.openingIsDebit === false ? "selected" : ""}>Cr — Payable / Adv</option></select></label>
      <label class="field">GSTIN (Optional)<input class="input mono" id="pm-gstin" maxlength="15" value="${escHtml(p.gstin)}" /><small id="pm-gstin-msg" class="${initCheck.message ? (initCheck.valid ? "gst-field-ok" : "gst-field-err") : ""}">${escHtml(initCheck.message)}</small></label>
      <label class="field">State<select class="input" id="pm-state">${INDIAN_STATES.map(([c, n]) => `<option value="${c}" ${p.stateCode === c ? "selected" : ""}>${c} - ${n}</option>`).join("")}</select></label>
    </div>
    <label class="field" style="margin-top:8px">Address<input class="input" id="pm-addr" value="${escHtml(p.address)}" /></label>
    <div style="display:flex;justify-content:flex-end;gap:8px;margin-top:14px"><button class="btn" id="pm-cancel">Cancel</button><button class="btn btn-primary" id="pm-save">Save Party</button></div>
  `, 620);
  const gInp = modal.querySelector("#pm-gstin");
  const gMsg = modal.querySelector("#pm-gstin-msg");
  const sSel = modal.querySelector("#pm-state");
  gInp.oninput = () => {
    gInp.value = gInp.value.toUpperCase();
    const chk = validateGstin(gInp.value);
    gMsg.className = chk.message ? (chk.valid ? "gst-field-ok" : "gst-field-err") : "";
    gMsg.textContent = chk.message;
    if (chk.stateCode && INDIAN_STATES.some(([c]) => c === chk.stateCode)) sSel.value = chk.stateCode;
  };
  modal.querySelector("#pm-cancel").onclick = close;
  modal.querySelector("#pm-save").onclick = async () => {
    const name = modal.querySelector("#pm-name").value.trim();
    if (!name) { ctx.toast("Party name is required.", "err"); return; }
    const gstin = gInp.value.trim().toUpperCase();
    const chk = validateGstin(gstin);
    if (!chk.valid) { ctx.toast(chk.message, "err"); return; }
    const saved = {
      ...p, id: existing?.id || mkId("pty"), type: modal.querySelector("#pm-type").value,
      name, gstin, stateCode: inferStateCode(gstin, sSel.value),
      phone: modal.querySelector("#pm-phone").value.trim(), email: modal.querySelector("#pm-email").value.trim(),
      address: modal.querySelector("#pm-addr").value.trim(),
      openingBalance: Number(modal.querySelector("#pm-op").value) || 0,
      openingIsDebit: modal.querySelector("#pm-op-dir").value !== "CR",
      updatedAtMs: Date.now()
    };
    await saveGstShard(ctx, GST_DOC_ID_PARTIES, "GST Parties", "PTY", { v: 1, parties: [...gst.parties.filter((x) => x.id !== saved.id), saved] });
    ctx.toast("Party saved.", "ok"); close(); renderGstBilling(rootEl, ctx);
  };
}

function renderItemsTab(body, rootEl, ctx, gst, firms, activeFirm, activeFs, trader) {
  const dFmt = getEffectiveDateFmt(gst, firms, activeFirm?.id);
  const helpers = { saveGstShard, openModalShell, rerenderAll: () => renderGstBilling(rootEl, ctx), dFmt };

  if (!trader) {
    const services = gst.items.filter((i) => i.type === "SERVICE");
    const q = itemSearch.trim().toLowerCase();
    const shown = services.filter((i) => !q || String(i.name || "").toLowerCase().includes(q) || String(i.hsnSac || "").toLowerCase().includes(q));
    body.innerHTML = `
      <div class="toolbar" style="margin-bottom:12px;flex-wrap:wrap;gap:8px">
        <span class="muted" style="font-size:12px">Service Provider mode — inventory, POs &amp; stock tracking are hidden to keep billing clean.</span>
        <div style="display:flex;gap:8px">
          <input class="input" id="svc-search" placeholder="Search service or SAC…" value="${escHtml(itemSearch)}" style="min-width:190px" />
          <button class="btn btn-primary btn-sm" id="gst-add-svc">+ Add Service</button>
        </div>
      </div>
      ${shown.length === 0 ? `<div class="card empty-state"><div style="font-weight:700;margin-bottom:6px">No services in catalog yet</div><button class="btn btn-primary" id="gst-empty-svc">+ Add First Service</button></div>` : `
        <div class="card" style="padding:0;overflow:auto">
          <table class="table compact">
            <thead><tr><th>Service Name</th><th>SAC</th><th class="r">Rate</th><th class="r">Default GST</th><th>Actions</th></tr></thead>
            <tbody>
              ${shown.map((it) => `<tr>
                <td><b>${escHtml(it.name)}</b>${it.description ? `<div class="muted" style="font-size:11px">${escHtml(it.description)}</div>` : ""}</td>
                <td class="mono muted">${escHtml(it.hsnSac || "—")}</td>
                <td class="r mono">${fmtInr(it.salePrice)}${it.unit ? ` <small class="muted">/ ${escHtml(it.unit)}</small>` : ""}</td>
                <td class="r mono">${Number(it.gstRate) || 0}%</td>
                <td style="white-space:nowrap">
                  <button class="btn btn-sm" data-iedit="${it.id}">Edit</button>
                  <button class="btn btn-sm btn-danger" data-idel="${it.id}">Del</button>
                </td>
              </tr>`).join("")}
            </tbody>
          </table>
        </div>
      `}
    `;
    const sEl = body.querySelector("#svc-search");
    sEl.oninput = () => { itemSearch = sEl.value; renderItemsTab(body, rootEl, ctx, gst, firms, activeFirm, activeFs, trader); };
    const addSvc = () => openItemModal(rootEl, ctx, null, false);
    body.querySelector("#gst-add-svc").onclick = addSvc;
    const es = body.querySelector("#gst-empty-svc"); if (es) es.onclick = addSvc;
    bindCatalogActions(body, rootEl, ctx, gst, false, dFmt);
    return;
  }

  body.innerHTML = `
    <div style="display:flex;gap:8px;margin-bottom:12px;flex-wrap:wrap">
      ${[["catalog", `Catalog & Stock (${gst.items.length})`], ["purchases", `Purchases & POs (${(gst.purchases || []).length})`], ["debit_notes", `Debit Notes (${(gst.debitNotes || []).length})`]].map(([id, lbl]) =>
        `<button class="btn btn-sm ${itemsSubView === id ? "btn-primary" : ""}" data-isub="${id}">${escHtml(lbl)}</button>`
      ).join("")}
    </div>
    <div id="items-sub-host"></div>
  `;
  body.querySelectorAll("[data-isub]").forEach((b) => {
    b.onclick = () => { itemsSubView = b.dataset.isub; renderItemsTab(body, rootEl, ctx, gst, firms, activeFirm, activeFs, trader); };
  });
  const subHost = body.querySelector("#items-sub-host");
  if (itemsSubView === "purchases") { renderPurchasesPanel(subHost, rootEl, ctx, gst, firms, activeFirm, activeFs, helpers); return; }
  if (itemsSubView === "debit_notes") { renderDebitNotesPanel(subHost, rootEl, ctx, gst, firms, activeFirm, activeFs, helpers); return; }

  const val = computeStockValuation(gst.items);
  const q = itemSearch.trim().toLowerCase();
  const shown = gst.items.filter((i) => {
    if (lowStockOnly && !(i.type === "GOODS" && Number(i.currentStock) <= Number(i.lowStockThreshold || 5))) return false;
    if (!q) return true;
    return String(i.name || "").toLowerCase().includes(q) || String(i.barcode || "").toLowerCase().includes(q) || String(i.sku || "").toLowerCase().includes(q) || String(i.hsnSac || "").toLowerCase().includes(q);
  });

  subHost.innerHTML = `
    <div class="toolbar" style="margin-bottom:12px;flex-wrap:wrap;gap:8px">
      <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap">
        <span class="badge info">Stock Value: <b class="mono">${fmtInr(val.totalValue)}</b> (${val.goodsCount} Goods)</span>
        <button class="btn btn-sm ${lowStockOnly ? "btn-primary" : ""}" id="gst-low-stock-toggle">${lowStockOnly ? "Showing Low Stock" : `Low Stock (${val.lowStockCount})`}</button>
      </div>
      <div style="display:flex;gap:8px;flex-wrap:wrap">
        <input class="input" id="itm-search" placeholder="Search name, barcode, SKU, HSN…" value="${escHtml(itemSearch)}" style="min-width:210px" />
        <button class="btn btn-primary btn-sm" id="gst-add-item">+ Add Item / Material</button>
      </div>
    </div>
    ${shown.length === 0 ? `<div class="card empty-state"><div style="font-weight:700;margin-bottom:6px">${lowStockOnly ? "No low-stock items!" : "No items yet"}</div><button class="btn btn-primary" id="gst-empty-item">+ Add Item</button></div>` : `
      <div class="card" style="padding:0;overflow:auto;margin-bottom:14px">
        <table class="table compact">
          <thead><tr><th>Name / SKU</th><th>Type</th><th class="r">Sale / Buy</th><th class="r">Stock</th><th>HSN/SAC</th><th>Actions</th></tr></thead>
          <tbody>
            ${shown.map((it) => {
              const low = it.type === "GOODS" && Number(it.currentStock) <= Number(it.lowStockThreshold || 5);
              return `<tr>
                <td>
                  <b>${escHtml(it.name)}</b>
                  ${(it.sku || it.barcode) ? `<div class="muted mono" style="font-size:10.5px">${escHtml([it.sku ? `SKU:${it.sku}` : "", it.barcode ? `BC:${it.barcode}` : ""].filter(Boolean).join(" · "))}</div>` : ""}
                </td>
                <td><span class="badge ${it.type === "GOODS" ? "info" : "ok"}">${escHtml(it.type)}</span></td>
                <td class="r mono">${fmtInr(it.salePrice)}${it.purchasePrice ? `<div class="muted" style="font-size:10px">Buy ${fmtInr(it.purchasePrice)}</div>` : ""}</td>
                <td class="r mono">${it.type === "GOODS" ? `<b style="color:${low ? "#d97706" : "#059669"}">${it.currentStock} ${escHtml(it.unit)}</b>${low ? ` <span class="badge warn">LOW</span>` : ""}` : "—"}</td>
                <td class="mono muted">${escHtml(it.hsnSac || "—")}</td>
                <td style="white-space:nowrap">
                  ${it.type === "GOODS" ? `<button class="btn btn-sm" data-ihist="${it.id}">Log</button> <button class="btn btn-sm" data-iadj="${it.id}">Stock ±</button>` : ""}
                  <button class="btn btn-sm" data-iedit="${it.id}">Edit</button>
                  <button class="btn btn-sm btn-danger" data-idel="${it.id}">Del</button>
                </td>
              </tr>`;
            }).join("")}
          </tbody>
        </table>
      </div>
    `}
  `;
  subHost.querySelector("#gst-low-stock-toggle").onclick = () => { lowStockOnly = !lowStockOnly; renderItemsTab(body, rootEl, ctx, gst, firms, activeFirm, activeFs, trader); };
  const sEl = subHost.querySelector("#itm-search");
  sEl.oninput = () => { itemSearch = sEl.value; renderItemsTab(body, rootEl, ctx, gst, firms, activeFirm, activeFs, trader); };
  const addItem = () => openItemModal(rootEl, ctx, null, true);
  subHost.querySelector("#gst-add-item").onclick = addItem;
  const ei = subHost.querySelector("#gst-empty-item"); if (ei) ei.onclick = addItem;
  bindCatalogActions(subHost, rootEl, ctx, gst, true, dFmt);
}

function bindCatalogActions(scope, rootEl, ctx, gst, trader, dFmt) {
  scope.querySelectorAll("[data-iedit]").forEach((b) => {
    b.onclick = () => openItemModal(rootEl, ctx, gst.items.find((x) => x.id === b.dataset.iedit), trader);
  });
  scope.querySelectorAll("[data-ihist]").forEach((b) => {
    b.onclick = () => {
      const it = gst.items.find((x) => x.id === b.dataset.ihist);
      if (it) openItemHistoryModal(it, gst, dFmt, openModalShell);
    };
  });
  scope.querySelectorAll("[data-idel]").forEach((b) => {
    b.onclick = async () => {
      const it = gst.items.find((x) => x.id === b.dataset.idel);
      if (!it) return;
      const ok = await ctx.confirm({ title: `Delete "${it.name}"?`, message: "Removes this item from the catalog.", confirmLabel: "Delete Item", danger: true });
      if (!ok) return;
      await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items: gst.items.filter((x) => x.id !== it.id) });
      ctx.toast("Item deleted.", "ok"); renderGstBilling(rootEl, ctx);
    };
  });
  scope.querySelectorAll("[data-iadj]").forEach((b) => {
    b.onclick = () => {
      const it = gst.items.find((x) => x.id === b.dataset.iadj);
      if (!it) return;
      const { modal, close } = openModalShell(`Adjust Stock — ${it.name}`, `Current: ${it.currentStock} ${it.unit}`, `
        <div class="grid-2" style="gap:10px">
          <label class="field">Direction<select class="input" id="sa-dir"><option value="1">Stock In (+)</option><option value="-1">Stock Out (-)</option></select></label>
          <label class="field">Quantity<input class="input mono" type="number" step="any" id="sa-qty" /></label>
        </div>
        <label class="field" style="margin-top:8px">Reason<select class="input" id="sa-reason">${ADJUSTMENT_REASONS.map((r) => `<option value="${escHtml(r)}">${escHtml(r)}</option>`).join("")}</select></label>
        <label class="field" style="margin-top:8px">Note / Ref<input class="input" id="sa-note" /></label>
        <div style="display:flex;justify-content:flex-end;gap:8px;margin-top:12px"><button class="btn" id="sa-cancel">Cancel</button><button class="btn btn-primary" id="sa-save">Update Stock</button></div>
      `, 460);
      modal.querySelector("#sa-cancel").onclick = close;
      modal.querySelector("#sa-save").onclick = async () => {
        const mag = Number(modal.querySelector("#sa-qty").value) || 0;
        if (mag <= 0) { ctx.toast("Enter a positive quantity.", "err"); return; }
        const dir = Number(modal.querySelector("#sa-dir").value);
        const delta = round2(dir * mag);
        const reason = modal.querySelector("#sa-reason").value;
        const items = gst.items.map((x) => (x.id === it.id ? { ...x, currentStock: round2((x.currentStock || 0) + delta), updatedAtMs: Date.now() } : x));
        const moves = [{ id: mkId("stk"), firmId: ctx.firmId || "", itemId: it.id, itemName: it.name, moveType: "ADJUSTMENT", qtyDelta: delta, refDocId: "", refDocNumber: "", reason, date: new Date().toISOString().slice(0, 10), note: modal.querySelector("#sa-note").value.trim(), timestampMs: Date.now() }, ...(gst.stockMovements || [])];
        await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items });
        await saveGstShard(ctx, GST_DOC_ID_STOCK_LOG, "GST Stock Log", "STK", { v: 1, moves: moves.slice(0, 500) });
        ctx.toast("Stock updated.", "ok"); close(); renderGstBilling(rootEl, ctx);
      };
    };
  });
}

function openItemModal(rootEl, ctx, existing, trader) {
  const gst = ctx.getGstState();
  const it = existing || { type: trader ? "GOODS" : "SERVICE", name: "", description: "", hsnSac: "", unit: trader ? "Nos" : "Service", altUnit: "", unitFactor: 1, sku: "", barcode: "", salePrice: 0, purchasePrice: 0, gstRate: 18, openingStock: 0, currentStock: 0, lowStockThreshold: 5 };
  const { modal, close } = openModalShell(existing ? "Edit Catalog Entry" : (trader ? "Add Item / Material" : "Add Service"), "", `
    <div class="grid-3" style="gap:10px">
      ${trader ? `<label class="field">Type<select class="input" id="im-type"><option value="GOODS" ${it.type === "GOODS" ? "selected" : ""}>Goods (Stocked)</option><option value="SERVICE" ${it.type === "SERVICE" ? "selected" : ""}>Service</option></select></label>` : `<input type="hidden" id="im-type" value="SERVICE" />`}
      <label class="field" style="grid-column:span ${trader ? 2 : 3}">Name *<input class="input" id="im-name" value="${escHtml(it.name)}" /></label>
      <label class="field" style="grid-column:span 3">Default Description<textarea class="input" id="im-desc" rows="2">${escHtml(it.description || "")}</textarea></label>
      <label class="field">Unit<select class="input" id="im-unit"><option value="" ${!it.unit ? "selected" : ""}>None</option>${COMMON_UNITS.map((u) => `<option value="${u}" ${it.unit === u ? "selected" : ""}>${u}</option>`).join("")}</select></label>
      <label class="field">Sale Rate ₹<input class="input mono" type="number" step="any" id="im-sale" value="${it.salePrice || 0}" /></label>
      <label class="field">${trader ? "HSN / SAC" : "SAC Code"}<input class="input mono" id="im-hsn" value="${escHtml(it.hsnSac || "")}" /></label>
      <label class="field">GST %<select class="input mono" id="im-gst">${GST_SLABS.map((g) => `<option value="${g}" ${Number(it.gstRate) === g ? "selected" : ""}>${g}%</option>`).join("")}</select></label>
      ${trader ? `
        <label class="field">Purchase Cost ₹<input class="input mono" type="number" step="any" id="im-pur" value="${it.purchasePrice || 0}" /></label>
        <label class="field">Opening Stock<input class="input mono" type="number" step="any" id="im-open" value="${it.openingStock || 0}" /></label>
        <label class="field">Low Stock Alert<input class="input mono" type="number" step="any" id="im-low" value="${it.lowStockThreshold || 5}" /></label>
        <label class="field">Secondary Unit (opt)<input class="input" id="im-altu" value="${escHtml(it.altUnit || "")}" placeholder="e.g. Box" /></label>
        <label class="field">1 Alt = N Base<input class="input mono" type="number" step="any" id="im-ufac" value="${it.unitFactor || 1}" /></label>
        <label class="field">SKU<input class="input mono" id="im-sku" value="${escHtml(it.sku || "")}" /></label>
        <label class="field">Barcode<input class="input mono" id="im-bc" value="${escHtml(it.barcode || "")}" /></label>
      ` : ""}
    </div>
    <div style="display:flex;justify-content:flex-end;gap:8px;margin-top:14px"><button class="btn" id="im-cancel">Cancel</button><button class="btn btn-primary" id="im-save">Save</button></div>
  `, 640);
  modal.querySelector("#im-cancel").onclick = close;
  modal.querySelector("#im-save").onclick = async () => {
    const name = modal.querySelector("#im-name").value.trim();
    if (!name) { ctx.toast("Name is required.", "err"); return; }
    const opening = trader ? (Number(modal.querySelector("#im-open")?.value) || 0) : 0;
    const saved = {
      ...it, id: existing?.id || mkId("itm"),
      type: trader ? modal.querySelector("#im-type").value : "SERVICE",
      name, description: modal.querySelector("#im-desc").value.trim(),
      hsnSac: modal.querySelector("#im-hsn").value.trim(), unit: modal.querySelector("#im-unit").value,
      gstRate: Number(modal.querySelector("#im-gst").value) || 0, salePrice: Number(modal.querySelector("#im-sale").value) || 0,
      purchasePrice: trader ? (Number(modal.querySelector("#im-pur")?.value) || 0) : 0,
      openingStock: opening, currentStock: existing ? it.currentStock : opening,
      lowStockThreshold: trader ? (Number(modal.querySelector("#im-low")?.value) || 5) : 5,
      altUnit: trader ? (modal.querySelector("#im-altu")?.value.trim() || "") : "",
      unitFactor: trader ? Math.max(0.001, Number(modal.querySelector("#im-ufac")?.value) || 1) : 1,
      sku: trader ? (modal.querySelector("#im-sku")?.value.trim() || "") : "",
      barcode: trader ? (modal.querySelector("#im-bc")?.value.trim() || "") : "",
      updatedAtMs: Date.now()
    };
    await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items: [...gst.items.filter((x) => x.id !== saved.id), saved] });
    ctx.toast("Saved.", "ok"); close(); renderGstBilling(rootEl, ctx);
  };
}

function renderBooksTab(body, rootEl, ctx, gst, firms, activeFirm) {
  const opening = getCombinedOpeningBalances(gst, firms, activeFirm?.id || "");
  let bankIn = 0, bankOut = 0, cashIn = 0, cashOut = 0;
  for (const p of gst.payments) {
    const isCash = String(p.mode || "").toUpperCase() === "CASH";
    const amt = Number(p.amount) || 0;
    if (p.direction === "RECEIPT_IN") { if (isCash) cashIn += amt; else bankIn += amt; }
    else { if (isCash) cashOut += amt; else bankOut += amt; }
  }
  const closingBank = round2(opening.bank + bankIn - bankOut);
  const closingCash = round2(opening.cash + cashIn - cashOut);
  const dFmt = getEffectiveDateFmt(gst, firms, activeFirm?.id);

  body.innerHTML = `
    <div class="grid-4" style="gap:10px;margin-bottom:12px">
      <div class="card" style="padding:12px"><div class="muted" style="font-size:11px">Opening Bank</div><div class="mono" style="font-size:16px;font-weight:800">${fmtInr(opening.bank)}</div></div>
      <div class="card" style="padding:12px"><div class="muted" style="font-size:11px">Opening Cash</div><div class="mono" style="font-size:16px;font-weight:800">${fmtInr(opening.cash)}</div></div>
      <div class="card" style="padding:12px"><div class="muted" style="font-size:11px">In / Out</div><div class="mono" style="font-size:13.5px;font-weight:700"><span style="color:#059669">+${fmtInr(bankIn + cashIn)}</span> · <span style="color:#dc2626">-${fmtInr(bankOut + cashOut)}</span></div></div>
      <div class="card" style="padding:12px;border-color:rgba(5,150,105,.35);background:rgba(5,150,105,.06)"><div class="muted" style="font-size:11px">Closing Bank / Cash</div><div class="mono" style="font-size:15px;font-weight:800;color:#059669">${fmtInr(closingBank)}</div><div class="mono muted" style="font-size:11px">Cash: ${fmtInr(closingCash)}</div></div>
    </div>
    <div class="toolbar" style="margin-bottom:12px;flex-wrap:wrap;gap:8px">
      <span class="muted" style="font-size:12px">Receipts update invoice status, Party Ledgers &amp; Closing Bank/Cash automatically.</span>
      <div style="display:flex;gap:8px">
        <button class="btn btn-sm" id="gst-books-csv">Export Books CSV</button>
        <button class="btn btn-primary btn-sm" id="gst-rec-pay">+ Record Receipt / Payment</button>
      </div>
    </div>
    ${gst.payments.length === 0 ? `<div class="card empty-state"><div style="font-weight:700;margin-bottom:6px">No receipts or payments yet</div><button class="btn btn-primary" id="gst-empty-pay">+ Record First Entry</button></div>` : `
      <div class="card" style="padding:0;overflow:auto">
        <table class="table compact">
          <thead><tr><th>Date</th><th>Party</th><th>Type</th><th>Mode / Ref</th><th>Linked Doc</th><th class="r">Amount</th><th></th></tr></thead>
          <tbody>
            ${gst.payments.map((p) => {
              const isIn = p.direction === "RECEIPT_IN";
              return `<tr>
                <td class="mono">${escHtml(formatDisplayDate(p.paymentDate, dFmt))}</td>
                <td><b>${escHtml(p.partyName)}</b></td>
                <td><span class="badge ${isIn ? "ok" : "danger"}">${isIn ? "Receipt In" : "Payment Out"}</span></td>
                <td class="mono">${escHtml(p.mode)}${p.referenceNo ? ` · ${escHtml(p.referenceNo)}` : ""}</td>
                <td class="mono">${escHtml(p.docNumber || "On Account")}</td>
                <td class="r mono" style="color:${isIn ? "#059669" : "#dc2626"}"><b>${isIn ? "+" : "-"}${fmtInr(p.amount)}</b></td>
                <td><button class="btn btn-sm btn-danger" data-paydel="${p.id}">Del</button></td>
              </tr>`;
            }).join("")}
          </tbody>
        </table>
      </div>
    `}
  `;
  const openPay = () => openPaymentModal(rootEl, ctx, null);
  body.querySelector("#gst-rec-pay").onclick = openPay;
  const ep = body.querySelector("#gst-empty-pay"); if (ep) ep.onclick = openPay;
  body.querySelector("#gst-books-csv").onclick = () => {
    const fs = getFirmSettings(gst.settings, activeFirm?.id, activeFirm?.gstNumber);
    downloadBlob(`CrewBook_Books_${new Date().toISOString().slice(0, 10)}.csv`, buildBooksCsv(gst.documents, gst.payments, fs), "text/csv");
    ctx.toast("Books CSV downloaded.", "ok");
  };
  body.querySelectorAll("[data-paydel]").forEach((b) => {
    b.onclick = async () => {
      const p = gst.payments.find((x) => x.id === b.dataset.paydel);
      if (!p) return;
      const ok = await ctx.confirm({ title: "Delete Entry?", message: `Remove ${fmtInr(p.amount)} for ${p.partyName}?`, confirmLabel: "Delete", danger: true });
      if (!ok) return;
      await saveGstShard(ctx, GST_DOC_ID_PAYMENTS, "GST Payments", "PAY", { v: 1, payments: gst.payments.filter((x) => x.id !== p.id) });
      if (p.docId && p.direction === "RECEIPT_IN") {
        const doc = gst.documents.find((d) => d.id === p.docId);
        if (doc) {
          const fy = doc.fyKey || financialYearKey(doc.issueDate);
          const nextDocs = gst.documents.filter((d) => (d.fyKey || financialYearKey(d.issueDate)) === fy).map((d) => {
            if (d.id !== doc.id) return d;
            const upd = { ...d, paidAmount: round2(Math.max(0, (d.paidAmount || 0) - p.amount)), updatedAtMs: Date.now() };
            return { ...upd, status: resolveDocStatus(upd) };
          });
          await saveGstShard(ctx, shardDocIdForFy(fy), `GST Docs ${fy}`, "DOC", { v: 1, docs: nextDocs });
        }
      }
      ctx.toast("Entry removed.", "ok"); renderGstBilling(rootEl, ctx);
    };
  });
}

function openPaymentModal(rootEl, ctx, prefillDoc) {
  const gst = ctx.getGstState();
  const due = prefillDoc ? Math.max(0, round2((prefillDoc.grandTotal || 0) - (prefillDoc.paidAmount || 0))) : 0;
  const { modal, close } = openModalShell("Record Receipt / Payment", prefillDoc ? `Linked to ${prefillDoc.docNumber}` : "On-account or linked entry", `
    <div class="grid-2" style="gap:10px">
      <label class="field">Direction<select class="input" id="py-dir"><option value="RECEIPT_IN">Receipt In (Customer)</option><option value="PAYMENT_OUT">Payment Out (Supplier)</option></select></label>
      <label class="field">Party *<input class="input" id="py-party" list="py-parties" value="${escHtml(prefillDoc?.partyName || "")}" /><datalist id="py-parties">${gst.parties.map((p) => `<option value="${escHtml(p.name)}">`).join("")}</datalist></label>
      <label class="field">Amount ₹ *<input class="input mono" type="number" step="any" id="py-amt" value="${due > 0 ? due : ""}" /></label>
      <label class="field">Date<input class="input" type="date" id="py-date" value="${new Date().toISOString().slice(0, 10)}" /></label>
      <label class="field">Mode<select class="input" id="py-mode"><option value="BANK_NEFT">Bank / NEFT</option><option value="UPI">UPI</option><option value="CASH">Cash</option><option value="CHEQUE">Cheque</option></select></label>
      <label class="field">UTR / Reference<input class="input mono" id="py-ref" /></label>
    </div>
    <div style="display:flex;justify-content:flex-end;gap:8px;margin-top:14px"><button class="btn" id="py-cancel">Cancel</button><button class="btn btn-primary" id="py-save">Save Entry</button></div>
  `, 540);
  modal.querySelector("#py-cancel").onclick = close;
  modal.querySelector("#py-save").onclick = async () => {
    const amt = round2(Number(modal.querySelector("#py-amt").value) || 0);
    const partyName = modal.querySelector("#py-party").value.trim();
    const dir = modal.querySelector("#py-dir").value;
    if (amt <= 0 || !partyName) { ctx.toast("Enter party and positive amount.", "err"); return; }
    const matchedParty = gst.parties.find((p) => p.name.toLowerCase() === partyName.toLowerCase());
    const pay = {
      id: mkId("pay"), partyId: prefillDoc?.partyId || matchedParty?.id || "", partyName,
      docId: prefillDoc?.id || "", docNumber: prefillDoc?.docNumber || "", firmId: prefillDoc?.firmId || ctx.firmId,
      direction: dir, amount: amt, mode: modal.querySelector("#py-mode").value,
      referenceNo: modal.querySelector("#py-ref").value.trim(), paymentDate: modal.querySelector("#py-date").value,
      note: "", updatedAtMs: Date.now()
    };
    await saveGstShard(ctx, GST_DOC_ID_PAYMENTS, "GST Payments", "PAY", { v: 1, payments: [pay, ...gst.payments] });
    if (pay.docId && pay.direction === "RECEIPT_IN") {
      const fy = prefillDoc.fyKey || financialYearKey(prefillDoc.issueDate);
      const nextDocs = gst.documents.filter((d) => (d.fyKey || financialYearKey(d.issueDate)) === fy).map((d) => {
        if (d.id !== pay.docId) return d;
        const upd = { ...d, paidAmount: round2((d.paidAmount || 0) + pay.amount), updatedAtMs: Date.now() };
        return { ...upd, status: resolveDocStatus(upd) };
      });
      await saveGstShard(ctx, shardDocIdForFy(fy), `GST Docs ${fy}`, "DOC", { v: 1, docs: nextDocs });
    }
    ctx.toast("Entry recorded.", "ok"); close(); renderGstBilling(rootEl, ctx);
  };
}

function renderSettingsTab(body, rootEl, ctx, gst, firms) {
  if (!settingsFirmId || !firms.some((f) => f.id === settingsFirmId)) {
    settingsFirmId = (firms.find((f) => f.id === ctx.firmId) || firms[0])?.id || "";
  }
  const firm = firms.find((f) => f.id === settingsFirmId) || firms[0];
  const fs = getFirmSettings(gst.settings, firm?.id, firm?.gstNumber);
  const trader = String(fs.businessType || "SERVICE_PROVIDER").toUpperCase() === "TRADER";
  const fyNow = financialYearKey(new Date().toISOString().slice(0, 10));
  const shardPct = Math.min(100, Math.round(((gst.maxShardBytes || 0) / GST_MAX_SHARD_BYTES) * 100));
  let chosenLayout = normalizeLayoutId(fs.pdfTemplate || "minimal");
  let chosenTheme = fs.invoiceTheme || "warm_stone";

  body.innerHTML = `
    <div class="toolbar" style="margin-bottom:12px;flex-wrap:wrap;gap:8px">
      <label class="field" style="flex-direction:row;align-items:center;gap:8px;margin:0">
        <span style="font-weight:700">Firm</span>
        <select class="input" id="gs-firm" style="min-width:220px">${firms.map((f) => `<option value="${f.id}" ${f.id === firm?.id ? "selected" : ""}>${escHtml(f.companyName)}</option>`).join("")}</select>
      </label>
      <label class="field" style="flex-direction:row;align-items:center;gap:8px;margin:0">
        <span style="font-weight:700">Business Type</span>
        <select class="input" id="gs-biztype">
          <option value="SERVICE_PROVIDER" ${!trader ? "selected" : ""}>Service Provider (Clean — No Stock)</option>
          <option value="TRADER" ${trader ? "selected" : ""}>Trader / Material Supply (Stock ON)</option>
        </select>
      </label>
    </div>

    <div class="card" style="margin-bottom:14px">
      <h4 style="margin:0 0 8px">Invoice Design Studio — 5 Layouts × 8 Color Themes</h4>
      <div style="display:flex;gap:8px;flex-wrap:wrap;margin-bottom:10px">
        ${INVOICE_LAYOUTS.map((ly) => `<button type="button" class="btn btn-sm ${chosenLayout === ly.id ? "btn-primary" : ""}" data-gslayout="${ly.id}">${escHtml(ly.label)}</button>`).join("")}
      </div>
      <div class="fg-swatch-row">
        ${INVOICE_THEMES.map((th) => `<button type="button" class="fg-swatch ${chosenTheme === th.id ? "active" : ""}" style="background:${th.primary};width:26px;height:26px" title="${escHtml(th.label)}" data-gstheme="${th.id}"></button>`).join("")}
        <span class="muted" id="gs-theme-lbl" style="font-size:12px;margin-left:6px">${escHtml(INVOICE_THEMES.find((t) => t.id === chosenTheme)?.label || "Warm Stone")}</span>
      </div>
    </div>

    <div class="grid-2" style="gap:14px;align-items:start">
      <div class="card">
        <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px">
          <h4 style="margin:0">Document Numbering Format</h4>
          <span class="fg-num-badge" id="gs-num-preview">${escHtml(peekNextDocNumber(fs, "TAX_INVOICE", fyNow))}</span>
        </div>
        <div class="grid-3" style="gap:8px;margin-bottom:8px">
          <label class="field">Invoice Prefix<input class="input mono" id="gs-invp" value="${escHtml(fs.invoicePrefix)}" /></label>
          <label class="field">Brand Prefix<input class="input mono" id="gs-brandp" value="${escHtml(fs.brandPrefix || "")}" placeholder="Optional" /></label>
          <label class="field">Separator<select class="input mono" id="gs-sep"><option value="/" ${fs.separator !== "-" ? "selected" : ""}>/</option><option value="-" ${fs.separator === "-" ? "selected" : ""}>-</option></select></label>
          <label class="field">Zero-Pad<select class="input mono" id="gs-pad">${[3, 4, 5, 6].map((n) => `<option value="${n}" ${(Number(fs.padDigits) || 4) === n ? "selected" : ""}>${n} digits</option>`).join("")}</select></label>
          <label class="field">Start #<input class="input mono" type="number" min="1" id="gs-start" value="${Number(fs.startNumber) || 1}" /></label>
          <label class="field">Date Format<select class="input" id="gs-datefmt"><option value="dd-mon-yyyy" ${(fs.dateFormat || "dd-mon-yyyy") === "dd-mon-yyyy" ? "selected" : ""}>14-Dec-2026</option><option value="dd/mm/yyyy" ${fs.dateFormat === "dd/mm/yyyy" ? "selected" : ""}>14/12/2026</option><option value="yyyy-mm-dd" ${fs.dateFormat === "yyyy-mm-dd" ? "selected" : ""}>2026-12-14</option></select></label>
        </div>
        <label class="fg-check" style="margin-bottom:8px"><input type="checkbox" id="gs-showfy" ${fs.showFinYear !== false ? "checked" : ""} /> Include FY (${escHtml(fyNow)})</label>
        <div class="grid-4" style="gap:6px">
          <label class="field" style="font-size:11px">Quote<input class="input mono" id="gs-qtp" value="${escHtml(fs.quotationPrefix)}" /></label>
          <label class="field" style="font-size:11px">Bill<input class="input mono" id="gs-bosp" value="${escHtml(fs.bosPrefix)}" /></label>
          <label class="field" style="font-size:11px">Credit Note<input class="input mono" id="gs-cnp" value="${escHtml(fs.creditNotePrefix || "CN")}" /></label>
          <label class="field" style="font-size:11px">Challan<input class="input mono" id="gs-dcp" value="${escHtml(fs.challanPrefix || "DC")}" /></label>
          <label class="field" style="font-size:11px">Sales Order<input class="input mono" id="gs-sop" value="${escHtml(fs.salesOrderPrefix || "SO")}" /></label>
          <label class="field" style="font-size:11px">Proforma<input class="input mono" id="gs-estp" value="${escHtml(fs.proformaPrefix || "EST")}" /></label>
          ${trader ? `<label class="field" style="font-size:11px">PO<input class="input mono" id="gs-pop" value="${escHtml(fs.poPrefix || "PO")}" /></label>
          <label class="field" style="font-size:11px">Debit Note<input class="input mono" id="gs-dnp" value="${escHtml(fs.debitNotePrefix || "DN")}" /></label>` : ""}
        </div>
      </div>

      <div class="card">
        <h4 style="margin:0 0 10px">Opening Balances, Round-Off &amp; Bank</h4>
        <div class="grid-3" style="gap:8px;margin-bottom:8px">
          <label class="field">Opening Bank ₹<input class="input mono" type="number" step="any" id="gs-opbank" value="${Number(fs.openingBankBalance) || 0}" /></label>
          <label class="field">Opening Cash ₹<input class="input mono" type="number" step="any" id="gs-opcash" value="${Number(fs.openingCashBalance) || 0}" /></label>
          <label class="field">As-Of Date<input class="input" type="date" id="gs-opdate" value="${escHtml(fs.openingBalanceDate || "")}" /></label>
        </div>
        <div class="grid-2" style="gap:8px;margin-bottom:8px">
          <label class="field">Default Round-Off<select class="input" id="gs-round">${[["nearest", "Nearest ₹"], ["up", "Round Up"], ["down", "Round Down"], ["none", "Exact Paise"]].map(([k, l]) => `<option value="${k}" ${(fs.roundOffMode || "nearest") === k ? "selected" : ""}>${l}</option>`).join("")}</select></label>
          ${trader ? `<label class="field">Low-Stock Default Alert<input class="input mono" type="number" id="gs-lowt" value="${Number(fs.lowStockThreshold) || 5}" /></label>` : `<div></div>`}
          <label class="field">Bank Name<input class="input" id="gs-bank" value="${escHtml(fs.bankName)}" /></label>
          <label class="field">UPI ID<input class="input mono" id="gs-upi" value="${escHtml(fs.upiId)}" placeholder="business@upi" /></label>
          <label class="field">Account Number<input class="input mono" id="gs-ac" value="${escHtml(fs.bankAccountNumber)}" /></label>
          <label class="field">IFSC Code<input class="input mono" id="gs-ifsc" value="${escHtml(fs.bankIfsc)}" /></label>
        </div>
      </div>
    </div>

    <div class="card" style="margin-top:14px">
      <h4 style="margin:0 0 6px">PDF Print Options, Declaration &amp; Default Terms</h4>
      <div class="fg-toggle-grid">
        <label class="fg-check"><input type="checkbox" id="gs-t-bank" ${fs.showBankDetails !== false ? "checked" : ""} /> Bank Details</label>
        <label class="fg-check"><input type="checkbox" id="gs-t-words" ${fs.showAmountWords !== false ? "checked" : ""} /> Amount in Words</label>
        <label class="fg-check"><input type="checkbox" id="gs-t-taxw" ${fs.showTaxInWords ? "checked" : ""} /> Tax in Words</label>
        <label class="fg-check"><input type="checkbox" id="gs-t-due" ${fs.showDueDate !== false ? "checked" : ""} /> Due Date</label>
        <label class="fg-check"><input type="checkbox" id="gs-t-unit" ${fs.showItemUnit !== false ? "checked" : ""} /> Item Unit</label>
        <label class="fg-check"><input type="checkbox" id="gs-t-notes" ${fs.showNotes !== false ? "checked" : ""} /> Notes</label>
        <label class="fg-check"><input type="checkbox" id="gs-t-terms" ${fs.showTerms !== false ? "checked" : ""} /> Terms</label>
        <label class="fg-check"><input type="checkbox" id="gs-t-round" ${fs.showRoundOff !== false ? "checked" : ""} /> Round Off</label>
        <label class="fg-check"><input type="checkbox" id="gs-t-hsn" ${fs.showHsnSummary ? "checked" : ""} /> HSN Summary</label>
        <label class="fg-check"><input type="checkbox" id="gs-t-upi" ${fs.showUpi ? "checked" : ""} /> UPI QR Code</label>
        <label class="fg-check"><input type="checkbox" id="gs-t-decl" ${fs.showDeclaration ? "checked" : ""} /> Declaration</label>
        <label class="fg-check"><input type="checkbox" id="gs-t-seal" ${fs.showCustomerSeal ? "checked" : ""} /> Customer Seal</label>
        <label class="fg-check"><input type="checkbox" id="gs-t-sysn" ${fs.showSystemGeneratedNote ? "checked" : ""} /> Computer-Gen Note</label>
      </div>
      <div class="grid-2" style="gap:10px;margin-top:10px">
        <label class="field">Signature Label<input class="input" id="gs-siglbl" value="${escHtml(fs.signatureLabel || "Authorised Signatory")}" /></label>
        <label class="field">Declaration Text<input class="input" id="gs-decl" value="${escHtml(fs.declaration || "")}" placeholder="We declare that this invoice shows actual price..." /></label>
      </div>
      <label class="field" style="margin-top:10px">Default Terms &amp; Conditions<textarea class="input" id="gs-terms" rows="3">${escHtml(fs.terms)}</textarea></label>
      <div style="display:flex;justify-content:flex-end;margin-top:10px"><button class="btn btn-primary" id="gs-save">Save Firm Design &amp; Settings</button></div>
    </div>

    <div class="card" style="margin-top:14px;border-color:rgba(15,118,110,.35);background:rgba(15,118,110,.05)">
      <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:10px">
        <div>
          <h4 style="margin:0">Import from Free-GST-Billing-Software</h4>
          <div class="muted" style="font-size:12px">Non-destructive import for <span class="mono">freegstbill-backup-*.json</span>. Preserves numbering, Work Details, descriptions, terms, opening balances, parties, items &amp; receipts.</div>
        </div>
        <div>
          <input type="file" id="gs-freegst-file" accept=".json,application/json" style="display:none" />
          <button class="btn btn-primary btn-sm" id="gs-freegst-btn">Import Free-GST-Billing JSON</button>
        </div>
      </div>
    </div>

    <div class="card" style="margin-top:14px">
      <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:10px">
        <div>
          <h4 style="margin:0">Cloud Sync Health &amp; JSON Backup</h4>
          <div class="muted mono" style="font-size:12px">Largest shard: ${Math.round((gst.maxShardBytes || 0) / 1024)} KB / ${Math.round(GST_MAX_SHARD_BYTES / 1024)} KB (${shardPct}%) · Total: ${Math.round((gst.totalCloudBytes || 0) / 1024)} KB</div>
        </div>
        <div style="display:flex;gap:8px">
          <input type="file" id="gs-import-file" accept=".json,application/json" style="display:none" />
          <button class="btn btn-sm" id="gs-import-json">Import JSON</button>
          <button class="btn btn-sm" id="gs-export-json">Export JSON (v5.0)</button>
        </div>
      </div>
    </div>
  `;

  body.querySelectorAll("[data-gslayout]").forEach((b) => {
    b.onclick = () => {
      chosenLayout = b.dataset.gslayout;
      body.querySelectorAll("[data-gslayout]").forEach((x) => x.classList.toggle("btn-primary", x.dataset.gslayout === chosenLayout));
    };
  });
  body.querySelectorAll("[data-gstheme]").forEach((b) => {
    b.onclick = () => {
      chosenTheme = b.dataset.gstheme;
      body.querySelectorAll("[data-gstheme]").forEach((x) => x.classList.toggle("active", x.dataset.gstheme === chosenTheme));
      const lbl = body.querySelector("#gs-theme-lbl");
      if (lbl) lbl.textContent = INVOICE_THEMES.find((t) => t.id === chosenTheme)?.label || chosenTheme;
    };
  });
  const updateNumPreview = () => {
    const pv = body.querySelector("#gs-num-preview");
    if (pv) pv.textContent = peekNextDocNumber({
      ...fs,
      invoicePrefix: body.querySelector("#gs-invp").value.trim().toUpperCase() || "INV",
      brandPrefix: body.querySelector("#gs-brandp").value.trim().toUpperCase(),
      separator: body.querySelector("#gs-sep").value,
      padDigits: Number(body.querySelector("#gs-pad").value) || 4,
      startNumber: Math.max(1, Number(body.querySelector("#gs-start").value) || 1),
      showFinYear: body.querySelector("#gs-showfy").checked
    }, "TAX_INVOICE", fyNow);
  };
  ["#gs-invp", "#gs-brandp", "#gs-sep", "#gs-pad", "#gs-start", "#gs-showfy"].forEach((sel) => {
    const n = body.querySelector(sel);
    if (n) { n.oninput = updateNumPreview; n.onchange = updateNumPreview; }
  });

  body.querySelector("#gs-firm").onchange = (e) => { settingsFirmId = e.target.value; renderSettingsTab(body, rootEl, ctx, gst, firms); };
  body.querySelector("#gs-save").onclick = async () => {
    const nextFs = {
      ...fs, firmId: firm.id,
      businessType: body.querySelector("#gs-biztype").value,
      pdfTemplate: chosenLayout, invoiceTheme: chosenTheme,
      invoicePrefix: body.querySelector("#gs-invp").value.trim().toUpperCase() || "INV",
      brandPrefix: body.querySelector("#gs-brandp").value.trim().toUpperCase(),
      separator: body.querySelector("#gs-sep").value === "-" ? "-" : "/",
      padDigits: Number(body.querySelector("#gs-pad").value) || 4,
      startNumber: Math.max(1, Number(body.querySelector("#gs-start").value) || 1),
      showFinYear: body.querySelector("#gs-showfy").checked,
      dateFormat: body.querySelector("#gs-datefmt").value,
      quotationPrefix: body.querySelector("#gs-qtp").value.trim().toUpperCase() || "QT",
      bosPrefix: body.querySelector("#gs-bosp").value.trim().toUpperCase() || "BOS",
      creditNotePrefix: body.querySelector("#gs-cnp").value.trim().toUpperCase() || "CN",
      challanPrefix: body.querySelector("#gs-dcp").value.trim().toUpperCase() || "DC",
      salesOrderPrefix: body.querySelector("#gs-sop").value.trim().toUpperCase() || "SO",
      proformaPrefix: body.querySelector("#gs-estp").value.trim().toUpperCase() || "EST",
      poPrefix: body.querySelector("#gs-pop")?.value.trim().toUpperCase() || fs.poPrefix || "PO",
      debitNotePrefix: body.querySelector("#gs-dnp")?.value.trim().toUpperCase() || fs.debitNotePrefix || "DN",
      roundOffMode: body.querySelector("#gs-round").value,
      lowStockThreshold: Number(body.querySelector("#gs-lowt")?.value) || fs.lowStockThreshold || 5,
      openingBankBalance: round2(Number(body.querySelector("#gs-opbank").value) || 0),
      openingCashBalance: round2(Number(body.querySelector("#gs-opcash").value) || 0),
      openingBalanceDate: body.querySelector("#gs-opdate").value,
      bankName: body.querySelector("#gs-bank").value.trim(),
      bankAccountNumber: body.querySelector("#gs-ac").value.trim(),
      bankIfsc: body.querySelector("#gs-ifsc").value.trim().toUpperCase(),
      upiId: body.querySelector("#gs-upi").value.trim(),
      showBankDetails: body.querySelector("#gs-t-bank").checked,
      showAmountWords: body.querySelector("#gs-t-words").checked,
      showTaxInWords: body.querySelector("#gs-t-taxw").checked,
      showDueDate: body.querySelector("#gs-t-due").checked,
      showItemUnit: body.querySelector("#gs-t-unit").checked,
      showNotes: body.querySelector("#gs-t-notes").checked,
      showTerms: body.querySelector("#gs-t-terms").checked,
      showRoundOff: body.querySelector("#gs-t-round").checked,
      showHsnSummary: body.querySelector("#gs-t-hsn").checked,
      showUpi: body.querySelector("#gs-t-upi").checked,
      showDeclaration: body.querySelector("#gs-t-decl").checked,
      showCustomerSeal: body.querySelector("#gs-t-seal").checked,
      showSystemGeneratedNote: body.querySelector("#gs-t-sysn").checked,
      signatureLabel: body.querySelector("#gs-siglbl").value.trim() || "Authorised Signatory",
      declaration: body.querySelector("#gs-decl").value.trim(),
      terms: body.querySelector("#gs-terms").value.trim()
    };
    const nextSettings = { ...gst.settings, byFirm: { ...(gst.settings.byFirm || {}), [firm.id]: nextFs }, updatedAtMs: Date.now() };
    await saveGstShard(ctx, GST_DOC_ID_SETTINGS, "GST Settings", "GST", { v: 1, ...nextSettings });
    ctx.toast(`Settings saved for ${firm.companyName}.`, "ok");
    renderGstBilling(rootEl, ctx);
  };

  body.querySelector("#gs-export-json").onclick = () => {
    const backup = JSON.stringify({
      app: "CrewBook Invoices & Books", version: "5.0", exportedAt: new Date().toISOString().slice(0, 10),
      settings: { v: 1, ...gst.settings }, parties: { v: 1, parties: gst.parties },
      items: { v: 1, items: gst.items }, documents: { v: 1, docs: gst.documents },
      payments: { v: 1, payments: gst.payments }, stockMovements: { v: 1, moves: gst.stockMovements },
      purchaseOrders: { v: 1, orders: gst.purchaseOrders || [] },
      purchases: { v: 1, bills: gst.purchases || [] },
      debitNotes: { v: 1, notes: gst.debitNotes || [] }
    }, null, 2);
    downloadBlob(`CrewBook_Books_Backup_${new Date().toISOString().slice(0, 10)}.json`, backup, "application/json");
    ctx.toast("v5.0 Backup JSON downloaded.", "ok");
  };

  const runFreeGstImport = async (parsed) => {
    const plan = buildFreeGstImportPlan(parsed, gst, firms, firm?.id || "");
    const ok = await ctx.confirm({
      title: `Import Free-GST-Billing Backup (v${plan.sourceVersion})?`,
      message: `Adds ${plan.docsAdded} new bill(s)${plan.docsUpdated ? `, enriches ${plan.docsUpdated} existing bill(s)` : ""}, ${plan.partiesAdded} party(s), ${plan.itemsAdded} item(s).`,
      detail: `Next invoice: ${plan.nextInvoiceNumber} · Duplicates skipped: ${plan.duplicatesSkipped}`,
      confirmLabel: "Import into CrewBook"
    });
    if (!ok) return;
    await saveGstShard(ctx, GST_DOC_ID_SETTINGS, "GST Settings", "GST", { v: 1, ...plan.mergedSettings });
    await saveGstShard(ctx, GST_DOC_ID_PARTIES, "GST Parties", "PTY", { v: 1, parties: plan.mergedParties });
    await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items: plan.mergedItems });
    await saveGstShard(ctx, GST_DOC_ID_PAYMENTS, "GST Payments", "PAY", { v: 1, payments: plan.mergedPayments });
    const byFy = {};
    for (const d of plan.mergedDocuments) { const fy = d.fyKey || financialYearKey(d.issueDate); (byFy[fy] = byFy[fy] || []).push(d); }
    for (const fy of (plan.touchedFyKeys.length ? plan.touchedFyKeys : Object.keys(byFy))) {
      if (byFy[fy]) await saveGstShard(ctx, shardDocIdForFy(fy), `GST Docs ${fy}`, "DOC", { v: 1, docs: byFy[fy] });
    }
    ctx.toast(`Imported +${plan.docsAdded}${plan.docsUpdated ? `, updated ${plan.docsUpdated}` : ""} bill(s).`, "ok");
    renderGstBilling(rootEl, ctx);
  };

  const fgInp = body.querySelector("#gs-freegst-file");
  body.querySelector("#gs-freegst-btn").onclick = () => fgInp.click();
  fgInp.onchange = async () => {
    const f = fgInp.files?.[0]; if (!f) return;
    try { await runFreeGstImport(JSON.parse(await f.text())); }
    catch (err) { ctx.toast(err.message || "Invalid backup JSON.", "err"); }
    finally { fgInp.value = ""; }
  };

  const fileInp = body.querySelector("#gs-import-file");
  body.querySelector("#gs-import-json").onclick = () => fileInp.click();
  fileInp.onchange = async () => {
    const f = fileInp.files?.[0]; if (!f) return;
    try {
      const parsed = JSON.parse(await f.text());
      if (isFreeGstBackup(parsed)) { await runFreeGstImport(parsed); return; }
      const ok = await ctx.confirm({
        title: "Restore CrewBook Backup JSON?",
        message: `Imports settings, ${parsed.parties?.parties?.length || 0} parties, ${parsed.items?.items?.length || 0} items, ${parsed.documents?.docs?.length || 0} documents.`,
        confirmLabel: "Restore"
      });
      if (!ok) return;
      if (parsed.settings) await saveGstShard(ctx, GST_DOC_ID_SETTINGS, "GST Settings", "GST", { v: 1, ...parsed.settings });
      if (Array.isArray(parsed.parties?.parties)) await saveGstShard(ctx, GST_DOC_ID_PARTIES, "GST Parties", "PTY", { v: 1, parties: parsed.parties.parties });
      if (Array.isArray(parsed.items?.items)) await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items: parsed.items.items });
      if (Array.isArray(parsed.payments?.payments)) await saveGstShard(ctx, GST_DOC_ID_PAYMENTS, "GST Payments", "PAY", { v: 1, payments: parsed.payments.payments });
      if (Array.isArray(parsed.stockMovements?.moves)) await saveGstShard(ctx, GST_DOC_ID_STOCK_LOG, "GST Stock Log", "STK", { v: 1, moves: parsed.stockMovements.moves.slice(0, 500) });
      if (Array.isArray(parsed.purchaseOrders?.orders)) await saveGstShard(ctx, GST_DOC_ID_PURCHASE_ORDERS, "GST Purchase Orders", "PO", { v: 1, orders: parsed.purchaseOrders.orders });
      if (Array.isArray(parsed.purchases?.bills)) await saveGstShard(ctx, GST_DOC_ID_PURCHASES, "GST Purchases", "PUR", { v: 1, bills: parsed.purchases.bills });
      if (Array.isArray(parsed.debitNotes?.notes)) await saveGstShard(ctx, GST_DOC_ID_DEBIT_NOTES, "GST Debit Notes", "DN", { v: 1, notes: parsed.debitNotes.notes });
      if (Array.isArray(parsed.documents?.docs)) {
        const byFy = {};
        for (const d of parsed.documents.docs) { const fy = d.fyKey || financialYearKey(d.issueDate); (byFy[fy] = byFy[fy] || []).push(d); }
        for (const [fy, docs] of Object.entries(byFy)) await saveGstShard(ctx, shardDocIdForFy(fy), `GST Docs ${fy}`, "DOC", { v: 1, docs });
      }
      ctx.toast("Backup restored.", "ok"); renderGstBilling(rootEl, ctx);
    } catch (err) { ctx.toast(err.message || "Invalid backup JSON.", "err"); }
    finally { fileInp.value = ""; }
  };
}
