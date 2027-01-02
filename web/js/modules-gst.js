// CrewBook v5.4 — Desktop Invoices, Books of Account & Material Stock Workspace
import {
  cloneInvoiceForNextCycle,
  computeCatalogMarginSummary,
  computeItemMargin,
  compute4BucketAging,
  overdueDocsWithDays,
  buildWhatsAppOverdueMessage,
  buildPartyWhatsAppReminderMessage,
  buildWhatsAppDeepLink,
  exactDaysBetween
} from "./v54-bridges.js";
import {
  resolveActiveGstSlabs,
  parseSlabsCsv,
  computeGstrSummaryAndItc,
  buildCaPackCsv,
  reconcilePartiesAndItemsFromDocs
} from "./v55-rules.js";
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
import { openAddFirmModal } from "./modules-admin.js";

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
    .fg-studio{display:flex;flex-direction:column;height:calc(94vh - 16px);max-height:920px;background:#f1f5f9;border-radius:14px;overflow:hidden;color:#0f172a;font-family:"Inter","Helvetica Neue",Arial,sans-serif}
    .fg-studio-bar{display:flex;align-items:center;justify-content:space-between;gap:8px;padding:10px 14px;background:#fff;border-bottom:1px solid #e2e8f0;flex-wrap:wrap;z-index:10;position:relative}
    .fg-studio-bar-l{display:flex;align-items:center;gap:6px;flex-wrap:wrap}
    .fg-sbtn{display:inline-flex;align-items:center;gap:5px;padding:6px 11px;border-radius:8px;border:1px solid #cbd5e1;background:#fff;color:#1e293b;font-size:12px;font-weight:600;cursor:pointer;line-height:1.2;transition:background .12s,border-color .12s}
    .fg-sbtn:hover{background:#f8fafc;border-color:#94a3b8}
    .fg-sbtn.primary{background:#2563eb;border-color:#2563eb;color:#fff}
    .fg-sbtn.primary:hover{background:#1d4ed8}
    .fg-sbtn.wa{background:#16a34a;border-color:#16a34a;color:#fff}
    .fg-sbtn.wa:hover{background:#15803d}
    .fg-draft-pill{display:inline-flex;align-items:center;gap:6px;padding:5px 10px;border-radius:999px;font-size:11.5px;font-weight:700;cursor:pointer;border:1px solid #fcd34d;background:#fef3c7;color:#92400e}
    .fg-draft-pill.ready{border-color:#86efac;background:#dcfce7;color:#166534}
    .fg-draft-dot{width:7px;height:7px;border-radius:50%;background:currentColor}
    .fg-total-pill{display:inline-flex;align-items:center;gap:6px;padding:6px 12px;border-radius:999px;background:#eff6ff;border:1px solid #bfdbfe;color:#1e3a8a;font-size:12.5px;font-weight:700;font-variant-numeric:tabular-nums}
    .fg-studio-body{flex:1;display:grid;grid-template-columns:minmax(420px,1.06fr) minmax(420px,1fr);min-height:0;overflow:hidden}
    .fg-studio-body.no-preview{grid-template-columns:1fr}
    .fg-studio-left{overflow-y:auto;padding:16px 18px 28px;display:flex;flex-direction:column;gap:14px}
    .fg-studio-right{overflow-y:auto;background:#e8edf2;border-left:1px solid #cbd5e1;padding:14px 18px 28px;display:flex;flex-direction:column;align-items:center;gap:12px}
    .fg-card{background:#fff;border:1px solid #e2e8f0;border-radius:12px;padding:16px 18px;box-shadow:0 1px 2px rgba(15,23,42,.03)}
    .fg-card-hd{display:flex;justify-content:space-between;align-items:center;margin-bottom:12px;gap:8px}
    .fg-card-title{font-size:14px;font-weight:700;color:#1d4ed8;letter-spacing:-.01em}
    .fg-lbl-sm{display:block;font-size:10px;font-weight:700;letter-spacing:.06em;text-transform:uppercase;color:#64748b;margin-bottom:5px}
    .fg-in{width:100%;box-sizing:border-box;padding:8px 10px;border:1px solid #cbd5e1;border-radius:8px;font-size:12.5px;color:#0f172a;background:#fff;outline:none;transition:border-color .12s,box-shadow .12s}
    .fg-in:focus{border-color:#2563eb;box-shadow:0 0 0 3px rgba(37,99,235,.12)}
    .fg-in.mono{font-family:"JetBrains Mono",ui-monospace,monospace;font-variant-numeric:tabular-nums}
    .fg-seg{display:inline-flex;border:1px solid #cbd5e1;border-radius:999px;padding:2px;background:#f8fafc;gap:2px}
    .fg-seg button{border:none;background:transparent;padding:5px 12px;border-radius:999px;font-size:11.5px;font-weight:600;color:#475569;cursor:pointer}
    .fg-seg button.active{background:#2563eb;color:#fff;box-shadow:0 1px 2px rgba(37,99,235,.25)}
    .fg-hint{font-size:11px;font-style:italic;color:#64748b;margin-top:6px}
    .fg-collapse-btn{display:inline-flex;align-items:center;gap:5px;border:none;background:transparent;color:#334155;font-size:12px;font-weight:700;padding:4px 0;cursor:pointer}
    .fg-collapse-btn:hover{color:#1d4ed8}
    .fg-line-box{border:1px solid #e2e8f0;border-radius:10px;padding:10px;margin-bottom:8px;background:#fcfdff}
    .fg-line-grid{display:grid;grid-template-columns:minmax(150px,1.9fr) minmax(66px,.75fr) minmax(54px,.55fr) minmax(70px,.7fr) minmax(72px,.8fr) minmax(64px,.65fr);gap:6px;align-items:end}
    .fg-line-foot{display:flex;justify-content:space-between;align-items:center;gap:8px;margin-top:7px;flex-wrap:wrap}
    .fg-chip-btn{border:1px solid #cbd5e1;background:#fff;color:#475569;border-radius:999px;padding:3px 9px;font-size:10.5px;font-weight:600;cursor:pointer}
    .fg-chip-btn:hover,.fg-chip-btn.active{border-color:#2563eb;color:#1d4ed8;background:#eff6ff}
    .fg-add-dashed{display:inline-flex;align-items:center;gap:6px;border:1.5px dashed #60a5fa;background:#eff6ff;color:#1d4ed8;border-radius:8px;padding:7px 14px;font-size:12px;font-weight:700;cursor:pointer}
    .fg-add-dashed:hover{background:#dbeafe}
    .fg-day-pill{border:1px solid #cbd5e1;background:#f8fafc;color:#334155;border-radius:999px;padding:2px 9px;font-size:10.5px;font-weight:600;cursor:pointer}
    .fg-day-pill:hover{border-color:#2563eb;color:#1d4ed8;background:#eff6ff}
    .fg-pv-toolbar{display:inline-flex;align-items:center;gap:8px;background:#fff;border:1px solid #e2e8f0;border-radius:999px;padding:5px 12px;box-shadow:0 2px 6px rgba(15,23,42,.06);font-size:11.5px;color:#334155;position:sticky;top:0;z-index:5}
    .fg-pv-toolbar button{border:1px solid #e2e8f0;background:#fff;border-radius:999px;padding:3px 8px;font-size:11px;font-weight:600;color:#334155;cursor:pointer}
    .fg-pv-toolbar button.active{background:#dbeafe;border-color:#60a5fa;color:#1d4ed8}
    .fg-pv-stage{width:100%;display:flex;justify-content:center;padding-bottom:24px}
    .fg-preview-scale{transform-origin:top center;width:794px;max-width:none;box-shadow:0 12px 30px rgba(15,23,42,.12);border-radius:4px;background:#fff}
    .fg-popover{position:absolute;top:52px;right:16px;width:320px;max-width:92vw;background:#fff;border:1px solid #cbd5e1;border-radius:12px;padding:14px;box-shadow:0 16px 36px rgba(15,23,42,.18);z-index:40}
    .fg-num-badge{display:inline-flex;align-items:center;gap:6px;padding:6px 12px;border-radius:8px;background:#f5f5f4;border:1px solid #d6d3d1;color:#1c1917;font-family:"JetBrains Mono",ui-monospace,monospace;font-weight:800;font-size:15px}
    .fg-toggle-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(175px,1fr));gap:8px;margin-top:8px}
    .fg-check{display:flex;align-items:center;gap:7px;font-size:12px;cursor:pointer;user-select:none;color:#334155}
    .fg-swatch-row{display:flex;gap:6px;align-items:center;flex-wrap:wrap}
    .fg-swatch{width:22px;height:22px;border-radius:50%;border:2px solid transparent;cursor:pointer;padding:0;transition:transform .12s}
    .fg-swatch:hover{transform:scale(1.1)}
    .fg-swatch.active{border-color:#fff;box-shadow:0 0 0 2px #1c1917}
    .fg-type-pill{display:inline-flex;align-items:center;gap:6px;padding:4px 10px;border-radius:999px;font-size:11.5px;font-weight:700;cursor:pointer;border:1px solid rgba(255,255,255,0.28);background:rgba(255,255,255,0.12);color:#fff}
    .fg-type-pill.trader{background:rgba(16,185,129,0.28);border-color:rgba(110,231,183,0.65)}
    .fg-act-strip{display:flex;gap:4px;flex-wrap:wrap;align-items:center}
    @media (max-width:1120px){.fg-studio-body{grid-template-columns:1fr}.fg-studio-right{border-left:none;border-top:1px solid #cbd5e1}.fg-line-grid{grid-template-columns:1fr 1fr}}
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

  const pendingBridgeDraft = ctx.consumePendingInvoiceDraft?.();
  if (pendingBridgeDraft) {
    activeTab = "docs";
    setTimeout(() => openDocEditor(el, ctx, pendingBridgeDraft), 0);
  }
  if (!trader && itemsSubView !== "catalog") itemsSubView = "catalog";
  const activeFirmId = activeFirm?.id || "";
  const firmDocsAll = (gst.documents || []).filter((d) => !activeFirmId || d.firmId === activeFirmId);
  const firmPartiesAll = (gst.parties || []).filter((p) => !activeFirmId || p.firmId === activeFirmId);
  const firmItemsAll = (gst.items || []).filter((i) => !activeFirmId || i.firmId === activeFirmId);
  const firmPaymentsAll = (gst.payments || []).filter((p) => !activeFirmId || p.firmId === activeFirmId);

  const unassignedCount =
    (gst.documents || []).filter((d) => !d.firmId).length +
    (gst.parties || []).filter((p) => !p.firmId).length +
    (gst.items || []).filter((i) => !i.firmId).length +
    (gst.payments || []).filter((p) => !p.firmId).length +
    (gst.stockMovements || []).filter((s) => !s.firmId).length +
    (gst.purchaseOrders || []).filter((p) => !p.firmId).length +
    (gst.purchases || []).filter((b) => !b.firmId).length +
    (gst.debitNotes || []).filter((d) => !d.firmId).length;

  const tabs = [
    ["docs", `Invoices & Bills (${firmDocsAll.length})`],
    ["parties", `Parties & Ledgers (${firmPartiesAll.length})`],
    ["items", trader ? `Items & Stock (${firmItemsAll.length})` : `Services (${firmItemsAll.filter((i) => i.type === "SERVICE").length})`],
    ["books", `Cash & Books (${firmPaymentsAll.length})`],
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
            <button type="button" class="fg-type-pill" id="gst-hero-add-firm" title="Add another independent firm with isolated books & stock">+ Add Firm</button>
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

    ${unassignedCount > 0 && activeFirm ? `
      <div class="card" style="padding:10px 14px;margin-bottom:12px;border-color:rgba(217,119,6,0.45);background:rgba(217,119,6,0.08);display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap">
        <span style="font-size:12.5px"><b>${unassignedCount} legacy record(s)</b> have no firm assigned and are hidden to prevent mixing between firms.</span>
        <button class="btn btn-sm btn-primary" id="gst-assign-unassigned">Assign to ${escHtml(activeFirm.shortCode || activeFirm.companyName)}</button>
      </div>
    ` : ""}

    <div style="display:flex;gap:8px;flex-wrap:wrap;margin-bottom:14px">
      ${tabs.map(([id, label]) => `<button class="btn btn-sm ${activeSubTab === id ? "btn-primary" : ""}" data-gtab="${id}">${escHtml(label)}</button>`).join("")}
    </div>

    <div id="gst-tab-body"></div>
  `;

  el.querySelector("#gst-hero-add-firm").onclick = () => {
    openAddFirmModal(ctx, (newFirm) => {
      settingsFirmId = newFirm.id;
      renderGstBilling(el, ctx);
    });
  };
  el.querySelector("#gst-assign-unassigned")?.addEventListener("click", async () => {
    if (!activeFirm) return;
    const ok = await ctx.confirm({
      title: `Assign ${unassignedCount} legacy record(s)?`,
      message: `Moves all unassigned documents, parties, items, payments, stock logs, POs, purchases, and debit notes exclusively to "${activeFirm.companyName}".`,
      confirmLabel: `Assign to ${activeFirm.shortCode || activeFirm.companyName}`
    });
    if (!ok) return;
    const fid = activeFirm.id;
    const byFy = {};
    const touchedFy = new Set();
    for (const d of gst.documents || []) {
      const fy = d.fyKey || financialYearKey(d.issueDate);
      if (!d.firmId) touchedFy.add(fy);
      (byFy[fy] = byFy[fy] || []).push(d.firmId ? d : { ...d, firmId: fid, updatedAtMs: Date.now() });
    }
    for (const fy of touchedFy) {
      await saveGstShard(ctx, shardDocIdForFy(fy), `GST Docs ${fy}`, "DOC", { v: 1, docs: byFy[fy] });
    }
    if ((gst.parties || []).some((x) => !x.firmId)) {
      await saveGstShard(ctx, GST_DOC_ID_PARTIES, "GST Parties", "PTY", { v: 1, parties: gst.parties.map((x) => x.firmId ? x : { ...x, firmId: fid }) });
    }
    if ((gst.items || []).some((x) => !x.firmId)) {
      await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items: gst.items.map((x) => x.firmId ? x : { ...x, firmId: fid }) });
    }
    if ((gst.payments || []).some((x) => !x.firmId)) {
      await saveGstShard(ctx, GST_DOC_ID_PAYMENTS, "GST Payments", "PAY", { v: 1, payments: gst.payments.map((x) => x.firmId ? x : { ...x, firmId: fid }) });
    }
    if ((gst.stockMovements || []).some((x) => !x.firmId)) {
      await saveGstShard(ctx, GST_DOC_ID_STOCK_LOG, "GST Stock Log", "STK", { v: 1, moves: gst.stockMovements.map((x) => x.firmId ? x : { ...x, firmId: fid }) });
    }
    if ((gst.purchaseOrders || []).some((x) => !x.firmId)) {
      await saveGstShard(ctx, GST_DOC_ID_PURCHASE_ORDERS, "GST Purchase Orders", "PO", { v: 1, orders: gst.purchaseOrders.map((x) => x.firmId ? x : { ...x, firmId: fid }) });
    }
    if ((gst.purchases || []).some((x) => !x.firmId)) {
      await saveGstShard(ctx, GST_DOC_ID_PURCHASES, "GST Purchases", "PUR", { v: 1, bills: gst.purchases.map((x) => x.firmId ? x : { ...x, firmId: fid }) });
    }
    if ((gst.debitNotes || []).some((x) => !x.firmId)) {
      await saveGstShard(ctx, GST_DOC_ID_DEBIT_NOTES, "GST Debit Notes", "DN", { v: 1, notes: gst.debitNotes.map((x) => x.firmId ? x : { ...x, firmId: fid }) });
    }
    ctx.toast(`Assigned ${unassignedCount} record(s) to ${activeFirm.companyName}.`, "ok");
    renderGstBilling(el, ctx);
  });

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
  const firmDocs = gst.documents.filter((d) => !activeFirm || d.firmId === activeFirm.id);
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
      openDocEditor(rootEl, ctx, cloneInvoiceForNextCycle(src));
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
  let previewLayout = normalizeLayoutId(initFs.pdfTemplate || "executive");
  let previewTheme = initFs.invoiceTheme || "warm_stone";
  let previewZoom = 0.88;
  let showPreview = true;
  let showCustomise = false;
  let showClientMore = Boolean(initial.partyGstin || initial.partyAddress || initial.partyEmail || initial.shippingAddress);
  let showInvoiceMore = Boolean(initial.poNumber || initial.workDetails || initial.vehicleNumber || initial.dispatchedThrough || initial.destination || initial.notes || initial.customTerms || initial.siteLocation);
  let showBillDiscount = Boolean(Number(initial.billDiscountValue) > 0);
  let printDueDate = initFs.showDueDate !== false;
  let printPos = initFs.showPlaceOfSupply !== false;
  let invoiceFor = isFirmTrader(gst.settings, defaultFirm?.id) ? "GOODS" : "SERVICES";
  if ((initial.lines || []).length > 1) {
    const hasG = initial.lines.some((l) => l.itemType === "GOODS");
    const hasS = initial.lines.some((l) => l.itemType === "SERVICE");
    if (hasG && hasS) invoiceFor = "MIXED";
    else if (hasG) invoiceFor = "GOODS";
    else invoiceFor = "SERVICES";
  }
  let receivedNow = 0;
  let receivedMode = "OTHER";
  const openDescLines = new Set((initial.lines || []).map((l, i) => (l.description ? i : -1)).filter((i) => i >= 0));
  const openDiscLines = new Set((initial.lines || []).map((l, i) => ((Number(l.discountPct) || 0) > 0 ? i : -1)).filter((i) => i >= 0));

  const addDaysIso = (baseIso, days) => {
    const dt = new Date((baseIso || today) + "T00:00:00");
    if (Number.isNaN(dt.getTime())) return today;
    dt.setDate(dt.getDate() + days);
    return dt.toISOString().slice(0, 10);
  };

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
    dueDate: initial.dueDate || "",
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
    copyLabel: initial.copyLabel !== undefined ? initial.copyLabel : "",
    notes: initial.notes || "",
    customTerms: initial.customTerms || "",
    status: initial.status || "DRAFT",
    paidAmount: Number(initial.paidAmount) || 0,
    linkedDocId: initial.linkedDocId || "",
    linkedDocNumber: initial.linkedDocNumber || "",
    lines: (initial.lines && initial.lines.length)
      ? initial.lines.map((l) => ({ ...l, description: l.description || "", gstRate: Number(l.gstRate) || 0, discountPct: Number(l.discountPct) || 0, freeQty: Number(l.freeQty) || 0, unitFactor: Number(l.unitFactor) || 1, returnCondition: l.returnCondition || "Good" }))
      : [{ itemId: "", name: "", description: "", itemType: isFirmTrader(gst.settings, defaultFirm?.id) ? "GOODS" : "SERVICE", hsnSac: "", quantity: 1, freeQty: 0, unit: "Nos", baseUnit: "Nos", altUnit: "", altUnitUsed: false, unitFactor: 1, rate: 0, purchaseRate: 0, discountPct: 0, gstRate: 18, serialNo: "", returnCondition: "Good" }]
  };

  const back = document.createElement("div");
  back.className = "modal-backdrop";
  back.style.padding = "10px";
  back.innerHTML = `<div class="modal-panel" style="max-width:1520px;width:98vw;padding:0;background:transparent;box-shadow:none;max-height:95vh;overflow:visible"><div id="ged-content" class="fg-studio"></div></div>`;
  document.body.appendChild(back);
  const close = () => back.remove();
  back.addEventListener("click", (e) => { if (e.target === back) close(); });

  const gstDocNoHint = (val) => {
    const clean = String(val || "");
    const ok = /^[A-Za-z0-9\-\/]*$/.test(clean);
    const len = clean.length;
    if (!ok) return `<span style="color:#dc2626">${len}/16 · Invalid char — GST allows letters, digits, - and /</span>`;
    if (len > 16) return `<span style="color:#dc2626">${len}/16 · Exceeds 16-char GST rule</span>`;
    return `${len}/16 · GST allows letters, digits, - and /`;
  };

  const refreshLivePreview = () => {
    const firm = firms.find((f) => f.id === working.firmId) || firms[0];
    const baseFs = getFirmSettings(gst.settings, firm?.id, firm?.gstNumber);
    const effFs = { ...baseFs, showDueDate: printDueDate, showPlaceOfSupply: printPos };
    working.firmGstin = firm?.gstNumber || "";
    working.firmStateCode = inferStateCode(firm?.gstNumber, baseFs.stateCode);
    const preview = computeDocumentTotals(working);
    preview.lines.forEach((pl, i) => {
      const cell = back.querySelector(`[data-ltotal="${i}"]`);
      if (cell) cell.textContent = fmtInr((preview.cgstTotal + preview.sgstTotal + preview.utgstTotal + preview.igstTotal) > 0 ? pl.lineTotal : pl.taxableValue);
    });
    const pvHost = back.querySelector("#ged-live-preview");
    if (pvHost) {
      pvHost.style.transform = `scale(${previewZoom})`;
      pvHost.innerHTML = buildGstDocumentInnerHtml(preview, firm, effFs, {
        isPreview: true,
        layoutOverride: previewLayout,
        themeOverride: previewTheme,
        copyLabelOverride: working.copyLabel
      });
    }
    const zLbl = back.querySelector("#ged-zoom-lbl");
    if (zLbl) zLbl.textContent = `${Math.round(previewZoom * 100)}%`;
    const totEl = back.querySelector("#ged-grand-live");
    if (totEl) totEl.textContent = fmtInr(preview.grandTotal);
    const noHint = back.querySelector("#ged-no-hint");
    if (noHint) noHint.innerHTML = gstDocNoHint(working.docNumber);
    const gstat = back.querySelector("#ged-gstin-msg");
    if (gstat) {
      const v = validateGstin(working.partyGstin);
      gstat.style.color = v.valid ? "#059669" : "#dc2626";
      gstat.textContent = v.message;
    }
  };

  const docTypeHint = (dt, mode) => {
    const label = GST_DOC_TYPE_MAP[dt]?.label || dt;
    const codeTip = mode === "SERVICES" ? "Use a <b>SAC code</b> (services accounting code) in the HSN/SAC field" : mode === "GOODS" ? "Use an <b>HSN code</b> for traded/supplied goods" : "Use <b>HSN</b> for goods and <b>SAC</b> for services";
    return `Standard ${label} · 💡 ${codeTip}`;
  };

  const computeFitZoom = () => {
    const rightEl = back.querySelector(".fg-studio-right");
    const w = rightEl ? rightEl.clientWidth - 40 : 620;
    return Math.max(0.5, Math.min(1.15, Math.floor((w / 794) * 100) / 100));
  };

  const rerender = () => {
    const firm = firms.find((f) => f.id === working.firmId) || firms[0];
    const fs = getFirmSettings(gst.settings, firm?.id, firm?.gstNumber);
    const trader = isFirmTrader(gst.settings, firm?.id);
    const docMeta = GST_DOC_TYPE_MAP[working.docType] || {};
    const preview = computeDocumentTotals(working);
    const gVal = validateGstin(working.partyGstin);
    const firmParties = gst.parties.filter((p) => !working.firmId || p.firmId === working.firmId);
    const isDraft = working.status === "DRAFT";
    const host = back.querySelector("#ged-content");

    host.innerHTML = `
      <div class="fg-studio-bar">
        <div class="fg-studio-bar-l">
          <button type="button" class="fg-sbtn" id="ged-cancel">← Back</button>
          <button type="button" class="fg-draft-pill ${isDraft ? "" : "ready"}" id="ged-draft-toggle" title="Click to toggle Draft / Final">
            <span class="fg-draft-dot"></span> ${isDraft ? "Draft" : "Ready"}
          </button>
          <button type="button" class="fg-sbtn primary" id="ged-save">✓ Save</button>
          <button type="button" class="fg-sbtn" id="ged-save-print">↓ Save PDF</button>
          <button type="button" class="fg-sbtn" id="ged-quick-print">🖨 Print</button>
          <button type="button" class="fg-sbtn wa" id="ged-wa">WhatsApp</button>
          <button type="button" class="fg-sbtn" id="ged-copy-summary">Copy / Email</button>
          <button type="button" class="fg-sbtn" id="ged-customise-btn">⚙ Customise</button>
          <button type="button" class="fg-sbtn" id="ged-toggle-preview">${showPreview ? "Hide Preview" : "Show Preview"}</button>
        </div>
        <div class="fg-total-pill">Total <span id="ged-grand-live">${fmtInr(preview.grandTotal)}</span></div>

        ${showCustomise ? `<div class="fg-popover" id="ged-customise-pop">
          <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px">
            <b style="font-size:13px">Customise Invoice Design</b>
            <button type="button" class="fg-chip-btn" id="ged-cust-close">Done</button>
          </div>
          <div class="fg-lbl-sm">Layout Template</div>
          <div style="display:grid;grid-template-columns:1fr 1fr;gap:5px;margin-bottom:12px">
            ${INVOICE_LAYOUTS.map((ly) => `<button type="button" class="fg-sbtn ${previewLayout === ly.id ? "primary" : ""}" style="justify-content:center;padding:6px 8px;font-size:11px" data-pvlayout="${ly.id}">${escHtml(ly.label)}</button>`).join("")}
          </div>
          <div class="fg-lbl-sm">Color Theme</div>
          <div class="fg-swatch-row" style="margin-bottom:12px">
            ${INVOICE_THEMES.map((th) => `<button type="button" class="fg-swatch ${previewTheme === th.id ? "active" : ""}" style="background:${th.primary}" title="${escHtml(th.label)}" data-pvtheme="${th.id}"></button>`).join("")}
          </div>
          ${docMeta.showsCopyStamp !== false ? `<div class="fg-lbl-sm">Copy Stamp</div>
          <select class="fg-in" id="ged-copy" style="margin-bottom:10px">
            ${COPY_STAMP_OPTIONS.map((c) => `<option value="${c}" ${working.copyLabel === c ? "selected" : ""}>${c || "None (Clean Header)"}</option>`).join("")}
          </select>` : ""}
          <div class="fg-lbl-sm">Rounding Rule</div>
          <select class="fg-in" id="ged-round">
            ${[["nearest", "Nearest ₹1"], ["up", "Round Up"], ["down", "Round Down"], ["none", "Exact Paise"]].map(([k, l]) => `<option value="${k}" ${working.roundOffMode === k ? "selected" : ""}>${l}</option>`).join("")}
          </select>
        </div>` : ""}
      </div>

      <div class="fg-studio-body ${showPreview ? "" : "no-preview"}">
        <div class="fg-studio-left">
          <!-- Card 1: Document type -->
          <div class="fg-card">
            <div class="fg-card-hd">
              <div class="fg-card-title">Document type</div>
              <div style="font-size:11px;color:#64748b;font-weight:600">${escHtml(firm?.companyName || "")} · <span style="color:${trader ? "#059669" : "#2563eb"}">${trader ? "Trader" : "Service Provider"}</span></div>
            </div>
            <div style="display:grid;grid-template-columns:1.1fr auto;gap:14px;align-items:end;flex-wrap:wrap">
              <div>
                <label class="fg-lbl-sm">Type</label>
                <select class="fg-in" id="ged-type">${GST_DOC_TYPES.map((t) => `<option value="${t.id}" ${working.docType === t.id ? "selected" : ""}>${escHtml(t.label)}</option>`).join("")}</select>
              </div>
              <div>
                <label class="fg-lbl-sm">This invoice is for</label>
                <div class="fg-seg">
                  ${[["GOODS", "Goods"], ["SERVICES", "Services"], ["MIXED", "Mixed"]].map(([id, lbl]) =>
                    `<button type="button" data-invfor="${id}" class="${invoiceFor === id ? "active" : ""}">${lbl}</button>`
                  ).join("")}
                </div>
              </div>
            </div>
            <div class="fg-hint">${docTypeHint(working.docType, invoiceFor)}</div>
          </div>

          <!-- Card 2: Billed To -->
          <div class="fg-card">
            <div class="fg-card-hd">
              <div class="fg-card-title">Billed To</div>
              <div style="display:flex;gap:6px;align-items:center">
                ${firmParties.length ? `<select class="fg-in" id="ged-party-pick" style="width:auto;padding:4px 8px;font-size:11.5px;max-width:190px">
                  <option value="">Saved clients (${firmParties.length})…</option>
                  ${firmParties.map((p) => `<option value="${p.id}" ${working.partyId === p.id ? "selected" : ""}>${escHtml(p.name)}</option>`).join("")}
                </select>` : ""}
                <button type="button" class="fg-sbtn primary" id="ged-new-client" style="padding:5px 10px;font-size:11.5px">+ New client</button>
              </div>
            </div>
            <div style="display:grid;gap:10px">
              <div>
                <label class="fg-lbl-sm">Customer Phone</label>
                <input class="fg-in mono" id="ged-pphone" value="${escHtml(working.partyPhone)}" placeholder="Type phone number: finds saved client, or adds with New client" />
              </div>
              <div>
                <label class="fg-lbl-sm">Client Name *</label>
                <input class="fg-in" id="ged-pname" value="${escHtml(working.partyName)}" placeholder="e.g. Everest Industries Ltd or Cash Sale" style="font-weight:600" />
              </div>
            </div>
            <div style="margin-top:10px">
              <button type="button" class="fg-collapse-btn" id="ged-toggle-client">${showClientMore ? "▾" : "▸"} More client details</button>
              ${!showClientMore ? `<div style="font-size:10.5px;color:#94a3b8;margin-left:14px">address, state, GSTIN, email, ship-to</div>` : `
                <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:10px;padding-top:10px;border-top:1px solid #f1f5f9">
                  <div style="grid-column:1/-1"><label class="fg-lbl-sm">Billing Address</label><textarea class="fg-in" id="ged-paddr" rows="2" placeholder="Street, city, pincode, state">${escHtml(working.partyAddress)}</textarea></div>
                  <div>
                    <label class="fg-lbl-sm">Buyer GSTIN</label>
                    <input class="fg-in mono" id="ged-pgst" maxlength="15" value="${escHtml(working.partyGstin)}" placeholder="27AAAAA0000A1Z5" />
                    <div id="ged-gstin-msg" style="font-size:10px;margin-top:2px;color:${gVal.valid ? "#059669" : "#dc2626"}">${escHtml(gVal.message)}</div>
                  </div>
                  <div><label class="fg-lbl-sm">Email (for sharing)</label><input class="fg-in" id="ged-pemail" value="${escHtml(working.partyEmail)}" placeholder="billing@client.com" /></div>
                  <div style="grid-column:1/-1"><label class="fg-lbl-sm">Shipping Address (if different)</label><input class="fg-in" id="ged-shipaddr" value="${escHtml(working.shippingAddress)}" placeholder="Leave blank if same as billing address" /></div>
                </div>
              `}
            </div>
          </div>

          <!-- Card 3: Line Items -->
          <div class="fg-card">
            <div class="fg-card-hd" style="flex-wrap:wrap">
              <div class="fg-card-title">Line Items</div>
              <div style="display:flex;gap:6px;align-items:center;flex-wrap:wrap">
                ${trader ? `<input class="fg-in" id="ged-barcode" placeholder="Scan Barcode / SKU" style="width:140px;padding:4px 8px;font-size:11px" />` : `<button type="button" class="fg-chip-btn" id="ged-prefill">⚡ Salary Sheet</button>`}
                <select class="fg-in" id="ged-cat-add" style="width:auto;padding:4px 8px;font-size:11px;max-width:170px">
                  <option value="">+ From Catalog…</option>
                  ${gst.items.filter((i) => (!working.firmId || i.firmId === working.firmId) && (trader || i.type === "SERVICE")).map((i) => `<option value="${i.id}">${escHtml(i.name)} (${fmtInr(i.salePrice)})</option>`).join("")}
                </select>
              </div>
            </div>
            <label class="fg-check" style="margin-bottom:10px">
              <input type="checkbox" id="ged-inclusive" ${working.isTaxInclusive ? "checked" : ""} /> Prices include tax
            </label>

            <div id="ged-lines-wrap">
              ${working.lines.map((l, idx) => {
                const descOpen = openDescLines.has(idx) || Boolean(l.description);
                const discOpen = openDiscLines.has(idx) || Number(l.discountPct) > 0;
                const codeLbl = invoiceFor === "SERVICES" ? "SAC" : "HSN/SAC";
                const estProfit = trader && Number(l.purchaseRate) > 0 ? round2((Number(l.rate) - Number(l.purchaseRate)) * (Number(l.quantity) || 0)) : null;
                return `<div class="fg-line-box">
                  <div class="fg-line-grid">
                    <div>
                      <label class="fg-lbl-sm">Item</label>
                      <input class="fg-in" data-lf="name" data-li="${idx}" value="${escHtml(l.name)}" placeholder="Item or service name" style="font-weight:600" />
                    </div>
                    <div>
                      <label class="fg-lbl-sm">${codeLbl}</label>
                      <input class="fg-in mono" data-lf="hsnSac" data-li="${idx}" value="${escHtml(l.hsnSac || "")}" placeholder="${invoiceFor === "SERVICES" ? "998519" : "HSN"}" />
                    </div>
                    <div>
                      <label class="fg-lbl-sm">Qty</label>
                      <input class="fg-in mono" type="number" step="any" data-lf="quantity" data-li="${idx}" value="${l.quantity}" />
                    </div>
                    <div>
                      <label class="fg-lbl-sm">Unit</label>
                      <input class="fg-in" data-lf="unit" data-li="${idx}" value="${escHtml(l.unit || "")}" placeholder="Nos" list="fg-unit-list" />
                    </div>
                    <div>
                      <label class="fg-lbl-sm">Rate</label>
                      <input class="fg-in mono" type="number" step="any" data-lf="rate" data-li="${idx}" value="${l.rate}" />
                    </div>
                    <div>
                      <label class="fg-lbl-sm">GST %</label>
                      <select class="fg-in mono" data-lf="gstRate" data-li="${idx}">${GST_SLABS.map((g) => `<option value="${g}" ${Number(l.gstRate) === g ? "selected" : ""}>${g}%</option>`).join("")}</select>
                    </div>
                  </div>
                  ${descOpen ? `<textarea class="fg-in" data-lf="description" data-li="${idx}" rows="2" placeholder="Additional description printed below item…" style="margin-top:6px;font-size:11.5px">${escHtml(l.description || "")}</textarea>` : ""}
                  ${discOpen ? `<div style="display:flex;gap:8px;align-items:center;margin-top:6px"><label class="fg-lbl-sm" style="margin:0">Line Disc %</label><input class="fg-in mono" type="number" step="any" data-lf="discountPct" data-li="${idx}" value="${l.discountPct || 0}" style="width:90px;padding:4px 8px" /></div>` : ""}
                  <div class="fg-line-foot">
                    <div style="display:flex;gap:5px;align-items:center;flex-wrap:wrap">
                      <button type="button" class="fg-chip-btn ${descOpen ? "active" : ""}" data-ldesc="${idx}">+ ${descOpen ? "Description" : "Add description"}</button>
                      <button type="button" class="fg-chip-btn ${discOpen ? "active" : ""}" data-ldisc="${idx}">+ Discount</button>
                      ${trader && l.altUnit ? `<label class="fg-check" style="font-size:10.5px"><input type="checkbox" data-lalt="${idx}" ${l.altUnitUsed ? "checked" : ""} /> ${escHtml(l.altUnit)} (×${l.unitFactor})</label>` : ""}
                      ${trader && working.docType === "CREDIT_NOTE" ? `<select class="fg-in" style="width:auto;padding:2px 6px;font-size:10.5px" data-lf="returnCondition" data-li="${idx}"><option value="Good" ${l.returnCondition !== "Damaged" ? "selected" : ""}>Good (Restock)</option><option value="Damaged" ${l.returnCondition === "Damaged" ? "selected" : ""}>Damaged</option></select>` : ""}
                      ${estProfit !== null ? `<span style="font-size:10.5px;font-weight:700;color:${estProfit >= 0 ? "#059669" : "#dc2626"}">Est. Profit ${fmtInr(estProfit)}</span>` : ""}
                    </div>
                    <div style="display:flex;gap:10px;align-items:center">
                      <span style="font-size:11.5px;color:#64748b">Amount <b class="mono" style="color:#0f172a;font-size:12.5px" data-ltotal="${idx}">${fmtInr(preview.lines[idx]?.lineTotal || 0)}</b></span>
                      ${working.lines.length > 1 ? `<button type="button" class="fg-chip-btn" style="color:#dc2626;border-color:#fecaca" data-lrm="${idx}" title="Remove line">🗑</button>` : ""}
                    </div>
                  </div>
                </div>`;
              }).join("")}
            </div>
            <datalist id="fg-unit-list"><option value="Nos"><option value="Month"><option value="Day"><option value="Hrs"><option value="Kg"><option value="Box"><option value="Set"><option value="Pcs"><option value="Ltr"><option value="Mtr"><option value="Service"></datalist>

            <div style="margin-top:8px;display:flex;align-items:center;gap:12px;flex-wrap:wrap">
              <button type="button" class="fg-add-dashed" id="ged-add-line">+ Add Item</button>
              <button type="button" class="fg-collapse-btn" id="ged-toggle-bdisc" style="color:#1d4ed8;font-size:11.5px">${showBillDiscount ? "− Hide bill discount" : "+ Discount on the whole bill"}</button>
            </div>
            ${showBillDiscount ? `<div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap;margin-top:10px;padding:10px;background:#f8fafc;border:1px solid #e2e8f0;border-radius:8px">
              <span class="fg-lbl-sm" style="margin:0">Whole-bill discount</span>
              <input class="fg-in mono" type="number" step="any" id="ged-bdisc" value="${working.billDiscountValue || 0}" style="width:100px" />
              <select class="fg-in" id="ged-bdisct" style="width:60px"><option value="percent" ${working.billDiscountType === "percent" ? "selected" : ""}>%</option><option value="fixed" ${working.billDiscountType === "fixed" ? "selected" : ""}>₹</option></select>
              <label class="fg-check"><input type="checkbox" id="ged-bdisc-pre" ${working.billDiscountBeforeGst ? "checked" : ""} /> Apply before GST</label>
            </div>` : ""}

            ${!working.id && docMeta.tracksPayment ? `<div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap;margin-top:12px;padding-top:12px;border-top:1px solid #f1f5f9">
              <span style="font-size:12px;font-weight:600;color:#475569">Received now</span>
              <input class="fg-in mono" type="number" step="any" id="ged-recnow" value="${receivedNow || ""}" placeholder="0" style="width:100px" />
              <button type="button" class="fg-sbtn" id="ged-recfull" style="padding:6px 10px">Full</button>
              <select class="fg-in" id="ged-recmode" style="width:125px">
                <option value="OTHER" ${receivedMode === "OTHER" ? "selected" : ""}>Other</option>
                <option value="UPI" ${receivedMode === "UPI" ? "selected" : ""}>UPI</option>
                <option value="BANK_NEFT" ${receivedMode === "BANK_NEFT" ? "selected" : ""}>Bank / NEFT</option>
                <option value="CASH" ${receivedMode === "CASH" ? "selected" : ""}>Cash</option>
                <option value="CHEQUE" ${receivedMode === "CHEQUE" ? "selected" : ""}>Cheque</option>
              </select>
              <div class="fg-hint" style="width:100%;margin-top:0">Saved as a payment receipt alongside this invoice.</div>
            </div>` : ""}
          </div>

          <!-- Card 4: Invoice Details -->
          <div class="fg-card">
            <div class="fg-card-hd">
              <div class="fg-card-title">Invoice Details</div>
              <div style="font-size:11px;color:#64748b">${preview.isInterState ? "Interstate · IGST" : preview.isIntraUt ? "Intra-UT · CGST+UTGST" : "Intrastate · CGST+SGST"}</div>
            </div>
            <div style="display:grid;grid-template-columns:1fr 1fr;gap:12px">
              <div>
                <label class="fg-lbl-sm">Invoice Number</label>
                <input class="fg-in mono" id="ged-no" value="${escHtml(working.docNumber)}" style="font-weight:700" />
                <div id="ged-no-hint" style="font-size:10px;color:#64748b;margin-top:3px">${gstDocNoHint(working.docNumber)}</div>
              </div>
              <div>
                <label class="fg-lbl-sm">Invoice Date</label>
                <input class="fg-in" type="date" id="ged-idate" value="${escHtml(working.issueDate)}" />
              </div>
              <div>
                <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:5px">
                  <label class="fg-lbl-sm" style="margin:0">Due Date</label>
                  <label style="font-size:10.5px;color:#475569;display:inline-flex;align-items:center;gap:4px;cursor:pointer"><input type="checkbox" id="ged-print-due" ${printDueDate ? "checked" : ""} /> Print</label>
                </div>
                <input class="fg-in" type="date" id="ged-ddate" value="${escHtml(working.dueDate)}" />
                <div style="display:flex;gap:5px;align-items:center;margin-top:5px">
                  <span style="font-size:10.5px;color:#64748b">Due in</span>
                  <button type="button" class="fg-day-pill" data-duedays="7">7 days</button>
                  <button type="button" class="fg-day-pill" data-duedays="15">15 days</button>
                  <button type="button" class="fg-day-pill" data-duedays="30">30 days</button>
                </div>
              </div>
              <div>
                <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:5px">
                  <label class="fg-lbl-sm" style="margin:0">Place of Supply</label>
                  <label style="font-size:10.5px;color:#475569;display:inline-flex;align-items:center;gap:4px;cursor:pointer"><input type="checkbox" id="ged-print-pos" ${printPos ? "checked" : ""} /> Print</label>
                </div>
                <select class="fg-in" id="ged-pos">${INDIAN_STATES.map(([c, n]) => `<option value="${c}" ${working.placeOfSupplyCode === c ? "selected" : ""}>${c} - ${n}</option>`).join("")}</select>
              </div>
            </div>

            <div style="margin-top:12px;padding-top:10px;border-top:1px solid #f1f5f9">
              <button type="button" class="fg-collapse-btn" id="ged-toggle-more">${showInvoiceMore ? "▾" : "▸"} More invoice details</button>
              ${!showInvoiceMore ? `<div style="font-size:10.5px;color:#94a3b8;margin-left:14px">Billing firm, work summary, PO #, dispatch, notes &amp; terms</div>` : `
                <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:10px">
                  <div style="grid-column:1/-1"><label class="fg-lbl-sm">Billing Firm</label><select class="fg-in" id="ged-firm">${firms.map((f) => `<option value="${f.id}" ${working.firmId === f.id ? "selected" : ""}>${escHtml(f.companyName)}</option>`).join("")}</select></div>
                  <div style="grid-column:1/-1"><label class="fg-lbl-sm">Work Details / Subject</label><input class="fg-in" id="ged-work" value="${escHtml(working.workDetails)}" placeholder="Optional scope or supply summary" /></div>
                  <div><label class="fg-lbl-sm">PO / Order No.</label><input class="fg-in" id="ged-po" value="${escHtml(working.poNumber)}" /></div>
                  <div><label class="fg-lbl-sm">PO Date</label><input class="fg-in" type="date" id="ged-bodate" value="${escHtml(working.buyerOrderDate)}" /></div>
                  <div><label class="fg-lbl-sm">Site / Location</label><input class="fg-in" id="ged-site" value="${escHtml(working.siteLocation)}" /></div>
                  <div><label class="fg-lbl-sm">Vehicle No.</label><input class="fg-in mono" id="ged-veh" value="${escHtml(working.vehicleNumber)}" /></div>
                  <div><label class="fg-lbl-sm">Dispatched Through</label><input class="fg-in" id="ged-tmode" value="${escHtml(working.dispatchedThrough)}" /></div>
                  <div><label class="fg-lbl-sm">Destination</label><input class="fg-in" id="ged-dest" value="${escHtml(working.destination)}" /></div>
                  <div style="grid-column:1/-1"><label class="fg-lbl-sm">Notes</label><textarea class="fg-in" id="ged-notes" rows="2">${escHtml(working.notes)}</textarea></div>
                  <div style="grid-column:1/-1"><label class="fg-lbl-sm">Terms &amp; Conditions (blank uses firm default)</label><textarea class="fg-in" id="ged-terms" rows="2" placeholder="${escHtml(fs.terms || "")}">${escHtml(working.customTerms)}</textarea></div>
                </div>
              `}
            </div>
          </div>
        </div>

        ${showPreview ? `<div class="fg-studio-right">
          <div class="fg-pv-toolbar">
            <span style="display:inline-flex;align-items:center;gap:5px;font-weight:700;letter-spacing:.05em;font-size:10.5px;color:#475569"><span style="width:7px;height:7px;border-radius:50%;background:#10b981;display:inline-block"></span> LIVE PREVIEW</span>
            <button type="button" id="ged-zoom-out">−</button>
            <span class="mono" id="ged-zoom-lbl" style="font-weight:700;min-width:36px;text-align:center">${Math.round(previewZoom * 100)}%</span>
            <button type="button" id="ged-zoom-in">+</button>
            <button type="button" id="ged-zoom-fit" class="active">Fit</button>
            <button type="button" id="ged-fullview">⤢ Full view</button>
          </div>
          <div class="fg-pv-stage">
            <div id="ged-live-preview" class="fg-preview-scale"></div>
          </div>
        </div>` : ""}
      </div>
    `;

    refreshLivePreview();

    const syncAutoNumber = () => {
      if (!working.id && !docNumberTouched) {
        const f = firms.find((x) => x.id === working.firmId) || firms[0];
        working.docNumber = peekNextDocNumber(getFirmSettings(gst.settings, f?.id, f?.gstNumber), working.docType, financialYearKey(working.issueDate));
        const noEl = host.querySelector("#ged-no");
        if (noEl) noEl.value = working.docNumber;
      }
    };

    const bindVal = (sel, key, upper = false) => {
      const elx = host.querySelector(sel);
      if (!elx) return;
      const fn = (e) => {
        working[key] = upper ? e.target.value.toUpperCase() : e.target.value;
        if (upper) e.target.value = working[key];
        refreshLivePreview();
      };
      elx.oninput = fn; elx.onchange = fn;
    };

    // Top bar actions
    host.querySelector("#ged-cancel").onclick = close;
    host.querySelector("#ged-draft-toggle").onclick = () => {
      working.status = working.status === "DRAFT" ? "SENT" : "DRAFT";
      rerender();
    };
    host.querySelector("#ged-customise-btn").onclick = () => { showCustomise = !showCustomise; rerender(); };
    const custClose = host.querySelector("#ged-cust-close");
    if (custClose) custClose.onclick = () => { showCustomise = false; rerender(); };
    host.querySelector("#ged-toggle-preview").onclick = () => { showPreview = !showPreview; rerender(); };
    host.querySelectorAll("[data-pvlayout]").forEach((b) => { b.onclick = () => { previewLayout = b.dataset.pvlayout; rerender(); }; });
    host.querySelectorAll("[data-pvtheme]").forEach((b) => { b.onclick = () => { previewTheme = b.dataset.pvtheme; rerender(); }; });
    bindVal("#ged-copy", "copyLabel");
    bindVal("#ged-round", "roundOffMode");

    // Preview toolbar
    const zOut = host.querySelector("#ged-zoom-out");
    if (zOut) zOut.onclick = () => { previewZoom = Math.max(0.45, Math.round((previewZoom - 0.08) * 100) / 100); refreshLivePreview(); };
    const zIn = host.querySelector("#ged-zoom-in");
    if (zIn) zIn.onclick = () => { previewZoom = Math.min(1.4, Math.round((previewZoom + 0.08) * 100) / 100); refreshLivePreview(); };
    const zFit = host.querySelector("#ged-zoom-fit");
    if (zFit) zFit.onclick = () => { previewZoom = computeFitZoom(); refreshLivePreview(); };
    const fvBtn = host.querySelector("#ged-fullview");
    if (fvBtn) fvBtn.onclick = () => {
      const f = firms.find((x) => x.id === working.firmId) || firms[0];
      const fSet = { ...getFirmSettings(gst.settings, f?.id, f?.gstNumber), showDueDate: printDueDate, showPlaceOfSupply: printPos };
      const pv = computeDocumentTotals(working);
      openModalShell(`${pv.docNumber || "Invoice"} — Full Preview`, "A4 Print Layout", `<div style="background:#e8edf2;padding:14px;border-radius:8px;overflow:auto">${buildGstDocumentInnerHtml(pv, f, fSet, { isPreview: true, layoutOverride: previewLayout, themeOverride: previewTheme, copyLabelOverride: working.copyLabel })}</div>`, 860);
    };

    // Quick share / print from top bar
    host.querySelector("#ged-quick-print").onclick = () => {
      const f = firms.find((x) => x.id === working.firmId) || firms[0];
      const fSet = { ...getFirmSettings(gst.settings, f?.id, f?.gstNumber), showDueDate: printDueDate, showPlaceOfSupply: printPos };
      const pv = computeDocumentTotals(working);
      ctx.printHtml(buildGstDocumentPrintHtml(pv, f, fSet, { layoutOverride: previewLayout, themeOverride: previewTheme, copyLabelOverride: working.copyLabel }), pv.docNumber || "Invoice");
    };
    host.querySelector("#ged-wa").onclick = () => {
      const pv = computeDocumentTotals(working);
      const phone = String(working.partyPhone || "").replace(/\D/g, "").slice(-10);
      const msg = `${GST_DOC_TYPE_MAP[pv.docType]?.label || "Invoice"} ${pv.docNumber}\nFrom: ${firm?.companyName || ""}\nBilled To: ${pv.partyName || "Client"}\nDate: ${pv.issueDate}\nAmount: ${fmtInr(pv.grandTotal)}`;
      window.open(`https://wa.me/${phone ? "91" + phone : ""}?text=${encodeURIComponent(msg)}`, "_blank", "noopener,noreferrer");
    };
    host.querySelector("#ged-copy-summary").onclick = async () => {
      const pv = computeDocumentTotals(working);
      const summary = `${GST_DOC_TYPE_MAP[pv.docType]?.label || "Invoice"} ${pv.docNumber} | ${firm?.companyName || ""} | Client: ${pv.partyName || "Client"} | Total: ${fmtInr(pv.grandTotal)}${pv.dueDate ? ` | Due: ${pv.dueDate}` : ""}`;
      try { await navigator.clipboard.writeText(summary); ctx.toast("Payment summary copied!", "ok"); } catch { ctx.toast("Summary ready — copy from preview.", "info"); }
    };

    // Card 1: Doc type & Goods/Services/Mixed
    host.querySelector("#ged-type").onchange = (e) => { working.docType = e.target.value; syncAutoNumber(); rerender(); };
    host.querySelectorAll("[data-invfor]").forEach((b) => {
      b.onclick = () => {
        invoiceFor = b.dataset.invfor;
        working.lines.forEach((l) => { if (invoiceFor === "SERVICES") l.itemType = "SERVICE"; else if (invoiceFor === "GOODS") l.itemType = "GOODS"; });
        rerender();
      };
    });

    // Card 2: Billed To
    const pPick = host.querySelector("#ged-party-pick");
    if (pPick) pPick.onchange = (e) => {
      const p = gst.parties.find((x) => x.id === e.target.value && (!working.firmId || x.firmId === working.firmId));
      if (!p) return;
      working.partyId = p.id; working.partyName = p.name; working.partyGstin = p.gstin || "";
      working.partyPhone = p.phone || ""; working.partyEmail = p.email || ""; working.partyAddress = p.address || "";
      working.shippingAddress = p.shippingAddress || "";
      working.placeOfSupplyCode = inferStateCode(p.gstin, p.stateCode);
      rerender();
    };
    host.querySelector("#ged-new-client").onclick = () => openPartyModal(rootEl, ctx, null, working.firmId);
    const pPhone = host.querySelector("#ged-pphone");
    pPhone.oninput = (e) => {
      working.partyPhone = e.target.value;
      const digits = working.partyPhone.replace(/\D/g, "").slice(-10);
      if (digits.length === 10) {
        const hit = firmParties.find((p) => String(p.phone || "").replace(/\D/g, "").slice(-10) === digits);
        if (hit && hit.id !== working.partyId) {
          working.partyId = hit.id; working.partyName = hit.name; working.partyGstin = hit.gstin || "";
          working.partyEmail = hit.email || ""; working.partyAddress = hit.address || "";
          working.shippingAddress = hit.shippingAddress || "";
          working.placeOfSupplyCode = inferStateCode(hit.gstin, hit.stateCode);
          ctx.toast(`Matched saved client: ${hit.name}`, "ok");
          rerender();
          return;
        }
      }
      refreshLivePreview();
    };
    bindVal("#ged-pname", "partyName");
    host.querySelector("#ged-toggle-client").onclick = () => { showClientMore = !showClientMore; rerender(); };
    bindVal("#ged-paddr", "partyAddress");
    bindVal("#ged-pemail", "partyEmail");
    bindVal("#ged-shipaddr", "shippingAddress");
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

    // Card 3: Line Items
    host.querySelector("#ged-inclusive").onchange = (e) => { working.isTaxInclusive = e.target.checked; refreshLivePreview(); };
    host.querySelector("#ged-toggle-bdisc").onclick = () => { showBillDiscount = !showBillDiscount; rerender(); };
    const bd = host.querySelector("#ged-bdisc"); if (bd) bd.oninput = (e) => { working.billDiscountValue = Number(e.target.value) || 0; refreshLivePreview(); };
    const bdt = host.querySelector("#ged-bdisct"); if (bdt) bdt.onchange = (e) => { working.billDiscountType = e.target.value; refreshLivePreview(); };
    const bdp = host.querySelector("#ged-bdisc-pre"); if (bdp) bdp.onchange = (e) => { working.billDiscountBeforeGst = e.target.checked; refreshLivePreview(); };
    const rn = host.querySelector("#ged-recnow"); if (rn) rn.oninput = (e) => { receivedNow = Number(e.target.value) || 0; };
    const rf = host.querySelector("#ged-recfull");
    if (rf) rf.onclick = () => {
      receivedNow = computeDocumentTotals(working).grandTotal;
      if (rn) rn.value = String(receivedNow);
    };
    const rm = host.querySelector("#ged-recmode"); if (rm) rm.onchange = (e) => { receivedMode = e.target.value; };

    const bc = host.querySelector("#ged-barcode");
    if (bc) bc.onkeydown = (e) => {
      if (e.key !== "Enter") return;
      e.preventDefault();
      const q = e.target.value.trim().toLowerCase();
      const it = gst.items.find((x) => (!working.firmId || x.firmId === working.firmId) && (String(x.barcode || "").toLowerCase() === q || String(x.sku || "").toLowerCase() === q));
      if (!it) { ctx.toast(`No item matches "${q}".`, "warn"); return; }
      working.lines.push({ itemId: it.id, name: it.name, description: it.description || "", itemType: it.type, hsnSac: it.hsnSac || "", quantity: 1, freeQty: 0, unit: it.unit || "Nos", baseUnit: it.unit || "Nos", altUnit: it.altUnit || "", altUnitUsed: false, unitFactor: Number(it.unitFactor) || 1, rate: it.salePrice || 0, purchaseRate: it.purchasePrice || 0, discountPct: 0, gstRate: Number(it.gstRate) || 0, serialNo: "", returnCondition: "Good" });
      rerender();
    };
    const pfBtn = host.querySelector("#ged-prefill");
    if (pfBtn) pfBtn.onclick = () => {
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
        working.lines = [{ itemId: "", name: "Manpower Supply Services", description: `${st || "All Sites"} · ${mo} · ${slips.length} workers`, itemType: "SERVICE", hsnSac: "998519", quantity: 1, unit: "Month", rate: gross, discountPct: 0, gstRate: 18 }];
        if (pct > 0) working.lines.push({ itemId: "", name: `Agency Service Charge (${round2(pct)}%)`, description: "", itemType: "SERVICE", hsnSac: "998519", quantity: 1, unit: "Month", rate: round2(gross * pct / 100), discountPct: 0, gstRate: 18 });
        openDescLines.add(0);
        pf.close(); rerender();
      };
    };

    host.querySelector("#ged-cat-add").onchange = (e) => {
      const it = gst.items.find((x) => x.id === e.target.value && (!working.firmId || x.firmId === working.firmId));
      if (!it) return;
      working.lines.push({ itemId: it.id, name: it.name, description: it.description || "", itemType: it.type, hsnSac: it.hsnSac || "", quantity: 1, freeQty: 0, unit: it.unit || "Nos", baseUnit: it.unit || "Nos", altUnit: it.altUnit || "", altUnitUsed: false, unitFactor: Number(it.unitFactor) || 1, rate: it.salePrice || 0, purchaseRate: it.purchasePrice || 0, discountPct: 0, gstRate: Number(it.gstRate) || 0, serialNo: "", returnCondition: "Good" });
      rerender();
    };
    host.querySelector("#ged-add-line").onclick = () => {
      working.lines.push({ itemId: "", name: "", description: "", itemType: invoiceFor === "GOODS" ? "GOODS" : "SERVICE", hsnSac: "", quantity: 1, freeQty: 0, unit: "Nos", unitFactor: 1, rate: 0, discountPct: 0, gstRate: 18, returnCondition: "Good" });
      rerender();
    };
    host.querySelectorAll("[data-ldesc]").forEach((b) => { b.onclick = () => { const i = Number(b.dataset.ldesc); if (openDescLines.has(i)) openDescLines.delete(i); else openDescLines.add(i); rerender(); }; });
    host.querySelectorAll("[data-ldisc]").forEach((b) => { b.onclick = () => { const i = Number(b.dataset.ldisc); if (openDiscLines.has(i)) openDiscLines.delete(i); else openDiscLines.add(i); rerender(); }; });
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
    host.querySelectorAll("[data-lrm]").forEach((btn) => { btn.onclick = () => { working.lines.splice(Number(btn.dataset.lrm), 1); rerender(); }; });

    // Card 4: Invoice Details
    host.querySelector("#ged-no").oninput = (e) => { working.docNumber = e.target.value; docNumberTouched = true; refreshLivePreview(); };
    host.querySelector("#ged-idate").onchange = (e) => { working.issueDate = e.target.value; syncAutoNumber(); refreshLivePreview(); };
    host.querySelector("#ged-ddate").onchange = (e) => { working.dueDate = e.target.value; refreshLivePreview(); };
    host.querySelectorAll("[data-duedays]").forEach((b) => {
      b.onclick = () => { working.dueDate = addDaysIso(working.issueDate, Number(b.dataset.duedays)); rerender(); };
    });
    host.querySelector("#ged-print-due").onchange = (e) => { printDueDate = e.target.checked; refreshLivePreview(); };
    host.querySelector("#ged-print-pos").onchange = (e) => { printPos = e.target.checked; refreshLivePreview(); };
    bindVal("#ged-pos", "placeOfSupplyCode");
    host.querySelector("#ged-toggle-more").onclick = () => { showInvoiceMore = !showInvoiceMore; rerender(); };
    const firmSel = host.querySelector("#ged-firm");
    if (firmSel) firmSel.onchange = (e) => {
      working.firmId = e.target.value;
      const f = firms.find((x) => x.id === working.firmId) || firms[0];
      const fSet = getFirmSettings(gst.settings, f?.id, f?.gstNumber);
      previewLayout = normalizeLayoutId(fSet.pdfTemplate || "executive");
      previewTheme = fSet.invoiceTheme || "warm_stone";
      invoiceFor = isFirmTrader(gst.settings, f?.id) ? "GOODS" : "SERVICES";
      syncAutoNumber(); rerender();
    };
    bindVal("#ged-work", "workDetails");
    bindVal("#ged-po", "poNumber");
    bindVal("#ged-bodate", "buyerOrderDate");
    bindVal("#ged-site", "siteLocation");
    bindVal("#ged-veh", "vehicleNumber", true);
    bindVal("#ged-tmode", "dispatchedThrough");
    bindVal("#ged-dest", "destination");
    bindVal("#ged-notes", "notes");
    bindVal("#ged-terms", "customTerms");

    const saveAndMaybePrint = async (printAfter) => {
      if (!working.partyName.trim()) { ctx.toast("Client name is required.", "err"); return; }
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
          const fSet = { ...getFirmSettings(ctx.getGstState().settings, saved.firmId, f?.gstNumber), showDueDate: printDueDate, showPlaceOfSupply: printPos };
          ctx.printHtml(buildGstDocumentPrintHtml(saved, f, fSet, { layoutOverride: previewLayout, themeOverride: previewTheme, copyLabelOverride: working.copyLabel }), saved.docNumber || "Invoice");
        }
      } catch (err) {
        ctx.toast(err.message || "Save failed.", "err");
      }
    };
    host.querySelector("#ged-save").onclick = () => saveAndMaybePrint(false);
    host.querySelector("#ged-save-print").onclick = () => saveAndMaybePrint(true);
  };
  rerender();
  requestAnimationFrame(() => {
    const fz = computeFitZoom();
    if (fz !== previewZoom) { previewZoom = fz; refreshLivePreview(); }
  });
}

function renderPartiesTab(body, rootEl, ctx, gst, firms, activeFirm) {
  const firmId = activeFirm?.id || "";
  const firmParties = gst.parties.filter((p) => !firmId || p.firmId === firmId);
  const firmDocs = gst.documents.filter((d) => !firmId || d.firmId === firmId);
  const firmPayments = gst.payments.filter((p) => !firmId || p.firmId === firmId);
  const firmPurchases = (gst.purchases || []).filter((b) => !firmId || b.firmId === firmId);
  const firmDebitNotes = (gst.debitNotes || []).filter((d) => !firmId || d.firmId === firmId);
  const list = firmParties.filter((p) => partyTypeFilter === "ALL" || p.type === partyTypeFilter);
  body.innerHTML = `
    <div class="toolbar" style="margin-bottom:12px">
      <div style="display:flex;gap:6px">
        ${[["ALL", `All (${firmParties.length})`], ["CUSTOMER", "Customers"], ["VENDOR", "Suppliers"]].map(([id, lbl]) =>
          `<button class="btn btn-sm ${partyTypeFilter === id ? "btn-primary" : ""}" data-ptf="${id}">${lbl}</button>`
        ).join("")}
      </div>
      <div style="display:flex;gap:8px">
        ${firmDocs.length > 0 ? `<button class="btn btn-sm" id="gst-sync-parties">Sync from Invoices</button>` : ""}
        <button class="btn btn-primary btn-sm" id="gst-add-party">+ Add Party</button>
      </div>
    </div>
    ${list.length === 0 ? `<div class="card empty-state"><div style="font-weight:700;margin-bottom:6px">${firmDocs.length > 0 ? `Found ${firmDocs.length} invoice(s) — sync missing parties automatically` : "No customers or suppliers for this firm yet"}</div><button class="btn btn-primary" id="gst-empty-party">${firmDocs.length > 0 ? "Sync Parties from Invoices" : "+ Add First Party"}</button></div>` : `
      <div class="card" style="padding:0;overflow:auto">
        <table class="table compact">
          <thead><tr><th>Name</th><th>Type</th><th>Phone</th><th>State</th><th>GSTIN</th><th class="r">Ledger Balance</th><th>Actions</th></tr></thead>
          <tbody>
            ${list.map((p) => {
              const ldg = computePartyLedger(p, firmDocs, firmPayments, firmPurchases, firmDebitNotes);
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
  const openAdd = () => openPartyModal(rootEl, ctx, null, firmId);
  const runSync = async () => {
    const res = reconcilePartiesAndItemsFromDocs(gst.documents || [], gst.parties || [], gst.items || [], gst.settings?.byFirm || {}, Date.now(), firmId);
    if (!res.hasChanges) { ctx.toast("All parties & services from invoices are already synced.", "ok"); return; }
    if (res.newParties.length) await saveGstShard(ctx, GST_DOC_ID_PARTIES, "GST Parties", "PTY", { v: 1, parties: res.mergedParties });
    if (res.newItems.length) await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items: res.mergedItems });
    ctx.toast(`Synced ${res.newParties.length} party & ${res.newItems.length} service/item(s) from invoices.`, "ok");
    renderGstBilling(rootEl, ctx);
  };
  body.querySelector("#gst-add-party").onclick = openAdd;
  const sp = body.querySelector("#gst-sync-parties"); if (sp) sp.onclick = runSync;
  const ep = body.querySelector("#gst-empty-party"); if (ep) ep.onclick = firmDocs.length > 0 ? runSync : openAdd;
  body.querySelectorAll("[data-pedit]").forEach((b) => { b.onclick = () => openPartyModal(rootEl, ctx, firmParties.find((x) => x.id === b.dataset.pedit), firmId); });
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
      const p = firmParties.find((x) => x.id === b.dataset.pldg);
      if (!p) return;
      const ldg = computePartyLedger(p, firmDocs, firmPayments, firmPurchases, firmDebitNotes);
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
          ${ldg.closingBalance > 0.5 ? (() => {
            const pFs = getFirmSettings(gst.settings, activeFirm?.id, activeFirm?.gstNumber);
            const todayStr = new Date().toISOString().slice(0, 10);
            const oldest = firmDocs
              .filter((d) => (d.partyId === p.id || String(d.partyName || "").toLowerCase() === String(p.name || "").toLowerCase()) && (d.docType === "TAX_INVOICE" || d.docType === "BILL_OF_SUPPLY") && (Number(d.grandTotal || 0) - Number(d.paidAmount || 0)) > 0.5)
              .reduce((mx, d) => Math.max(mx, exactDaysBetween(d.dueDate || d.issueDate || todayStr, todayStr)), 0);
            const msg = buildPartyWhatsAppReminderMessage(p.name, ldg.closingBalance, firmName, pFs.upiId || "", oldest);
            return `<a class="btn btn-sm" target="_blank" rel="noopener noreferrer" href="${buildWhatsAppDeepLink(p.phone || "", msg)}">WhatsApp Remind (UPI)</a>`;
          })() : ""}
          <button class="btn btn-primary btn-sm" id="ldg-print">Print Statement PDF</button>
        </div>`,
        740
      );
      modal.querySelector("#ldg-print").onclick = () => ctx.printHtml(buildPartyStatementHtml(ldg, firmName), `Ledger — ${p.name}`);
    };
  });
}

function openPartyModal(rootEl, ctx, existing, defaultFirmId = "") {
  const gst = ctx.getGstState();
  const p = existing || { firmId: defaultFirmId || ctx.firmId || "", type: "CUSTOMER", name: "", gstin: "", stateCode: "27", phone: "", email: "", address: "", openingBalance: 0, openingIsDebit: true };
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
      ...p, id: existing?.id || mkId("pty"),
      firmId: existing?.firmId || defaultFirmId || ctx.firmId || "",
      type: modal.querySelector("#pm-type").value,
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
  const firmId = activeFirm?.id || "";
  const firmItems = gst.items.filter((i) => !firmId || i.firmId === firmId);
  const firmPurchases = (gst.purchases || []).filter((b) => !firmId || b.firmId === firmId);
  const firmDebitNotes = (gst.debitNotes || []).filter((d) => !firmId || d.firmId === firmId);
  const dFmt = getEffectiveDateFmt(gst, firms, activeFirm?.id);
  const helpers = { saveGstShard, openModalShell, rerenderAll: () => renderGstBilling(rootEl, ctx), dFmt };

  if (!trader) {
    const services = firmItems.filter((i) => i.type === "SERVICE");
    const q = itemSearch.trim().toLowerCase();
    const shown = services.filter((i) => !q || String(i.name || "").toLowerCase().includes(q) || String(i.hsnSac || "").toLowerCase().includes(q));
    body.innerHTML = `
      <div class="toolbar" style="margin-bottom:12px;flex-wrap:wrap;gap:8px">
        <span class="muted" style="font-size:12px">Service Provider mode — inventory, POs &amp; stock tracking are hidden to keep billing clean.</span>
        <div style="display:flex;gap:8px">
          <input class="input" id="svc-search" placeholder="Search service or SAC…" value="${escHtml(itemSearch)}" style="min-width:190px" />
          ${(gst.documents || []).some((d) => !firmId || d.firmId === firmId) ? `<button class="btn btn-sm" id="gst-sync-svc">Sync from Invoices</button>` : ""}
          <button class="btn btn-primary btn-sm" id="gst-add-svc">+ Add Service</button>
        </div>
      </div>
      ${shown.length === 0 ? `<div class="card empty-state"><div style="font-weight:700;margin-bottom:6px">${(gst.documents || []).some((d) => !firmId || d.firmId === firmId) ? "Existing invoices found — sync services automatically" : "No services in catalog for this firm yet"}</div><button class="btn btn-primary" id="gst-empty-svc">${(gst.documents || []).some((d) => !firmId || d.firmId === firmId) ? "Sync Services from Invoices" : "+ Add First Service"}</button></div>` : `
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
    const addSvc = () => openItemModal(rootEl, ctx, null, false, firmId);
    const hasDocsHere = (gst.documents || []).some((d) => !firmId || d.firmId === firmId);
    const runSvcSync = async () => {
      const res = reconcilePartiesAndItemsFromDocs(gst.documents || [], gst.parties || [], gst.items || [], gst.settings?.byFirm || {}, Date.now(), firmId);
      if (!res.hasChanges) { ctx.toast("All services & parties from invoices are already synced.", "ok"); return; }
      if (res.newParties.length) await saveGstShard(ctx, GST_DOC_ID_PARTIES, "GST Parties", "PTY", { v: 1, parties: res.mergedParties });
      if (res.newItems.length) await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items: res.mergedItems });
      ctx.toast(`Synced ${res.newParties.length} party & ${res.newItems.length} service/item(s) from invoices.`, "ok");
      renderGstBilling(rootEl, ctx);
    };
    body.querySelector("#gst-add-svc").onclick = addSvc;
    const ss = body.querySelector("#gst-sync-svc"); if (ss) ss.onclick = runSvcSync;
    const es = body.querySelector("#gst-empty-svc"); if (es) es.onclick = hasDocsHere ? runSvcSync : addSvc;
    bindCatalogActions(body, rootEl, ctx, gst, false, dFmt, firmId);
    return;
  }

  body.innerHTML = `
    <div style="display:flex;gap:8px;margin-bottom:12px;flex-wrap:wrap">
      ${[["catalog", `Catalog & Stock (${firmItems.length})`], ["purchases", `Purchases & POs (${firmPurchases.length})`], ["debit_notes", `Debit Notes (${firmDebitNotes.length})`]].map(([id, lbl]) =>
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

  const val = computeStockValuation(firmItems);
  const mSum = computeCatalogMarginSummary(firmItems);
  const q = itemSearch.trim().toLowerCase();
  const shown = firmItems.filter((i) => {
    if (lowStockOnly && !(i.type === "GOODS" && Number(i.currentStock) <= Number(i.lowStockThreshold || 5))) return false;
    if (!q) return true;
    return String(i.name || "").toLowerCase().includes(q) || String(i.barcode || "").toLowerCase().includes(q) || String(i.sku || "").toLowerCase().includes(q) || String(i.hsnSac || "").toLowerCase().includes(q);
  });

  subHost.innerHTML = `
    <div class="grid-4" style="gap:8px;margin-bottom:10px">
      <div class="card" style="padding:10px"><div class="muted" style="font-size:11px">Stock Cost (${mSum.goodsCount})</div><div class="mono" style="font-size:15px;font-weight:800">${fmtInr(mSum.totalCostValue)}</div></div>
      <div class="card" style="padding:10px"><div class="muted" style="font-size:11px">Est. Sale Value</div><div class="mono" style="font-size:15px;font-weight:800">${fmtInr(mSum.totalRetailValue)}</div></div>
      <div class="card" style="padding:10px"><div class="muted" style="font-size:11px">Avg Margin</div><div class="mono" style="font-size:15px;font-weight:800;color:${mSum.avgMarginPct < 0 ? "#dc2626" : "#059669"}">${mSum.pricedCount ? `${mSum.avgMarginPct}%` : "—"}</div></div>
      <div class="card" style="padding:10px"><div class="muted" style="font-size:11px">Est. Profit</div><div class="mono" style="font-size:15px;font-weight:800;color:${mSum.totalPotentialProfit < 0 ? "#dc2626" : "#2563eb"}">${fmtInr(mSum.totalPotentialProfit)}</div></div>
    </div>
    <div class="toolbar" style="margin-bottom:12px;flex-wrap:wrap;gap:8px">
      <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap">
        <button class="btn btn-sm ${lowStockOnly ? "btn-primary" : ""}" id="gst-low-stock-toggle">${lowStockOnly ? "Showing Low Stock" : `Low Stock Alerts (${val.lowStockCount})`}</button>
        ${mSum.negativeMarginCount ? `<span class="badge danger">${mSum.negativeMarginCount} Negative Margin</span>` : ""}
      </div>
      <div style="display:flex;gap:8px;flex-wrap:wrap">
        <input class="input" id="itm-search" placeholder="Search name, barcode, SKU, HSN…" value="${escHtml(itemSearch)}" style="min-width:210px" />
        <button class="btn btn-primary btn-sm" id="gst-add-item">+ Add Item / Material</button>
      </div>
    </div>
    ${shown.length === 0 ? `<div class="card empty-state"><div style="font-weight:700;margin-bottom:6px">${lowStockOnly ? "No low-stock items!" : "No items yet"}</div><button class="btn btn-primary" id="gst-empty-item">+ Add Item</button></div>` : `
      <div class="card" style="padding:0;overflow:auto;margin-bottom:14px">
        <table class="table compact">
          <thead><tr><th>Name / SKU</th><th>Type</th><th class="r">Sale / Buy</th><th class="r">Margin</th><th class="r">Stock</th><th>HSN/SAC</th><th>Actions</th></tr></thead>
          <tbody>
            ${shown.map((it) => {
              const low = it.type === "GOODS" && Number(it.currentStock) <= Number(it.lowStockThreshold || 5);
              const mg = computeItemMargin(it);
              return `<tr>
                <td>
                  <b>${escHtml(it.name)}</b>
                  ${(it.sku || it.barcode) ? `<div class="muted mono" style="font-size:10.5px">${escHtml([it.sku ? `SKU:${it.sku}` : "", it.barcode ? `BC:${it.barcode}` : ""].filter(Boolean).join(" · "))}</div>` : ""}
                </td>
                <td><span class="badge ${it.type === "GOODS" ? "info" : "ok"}">${escHtml(it.type)}</span></td>
                <td class="r mono">${fmtInr(it.salePrice)}${it.purchasePrice ? `<div class="muted" style="font-size:10px">Buy ${fmtInr(it.purchasePrice)}</div>` : ""}</td>
                <td class="r mono">${mg.hasCost ? `<b style="color:${mg.isNegative ? "#dc2626" : "#059669"}">${mg.unitMargin >= 0 ? "+" : ""}${fmtInr(mg.unitMargin)}</b><div class="muted" style="font-size:10px">${mg.marginPct}%</div>` : "—"}</td>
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
  const addItem = () => openItemModal(rootEl, ctx, null, true, firmId);
  subHost.querySelector("#gst-add-item").onclick = addItem;
  const ei = subHost.querySelector("#gst-empty-item"); if (ei) ei.onclick = addItem;
  bindCatalogActions(subHost, rootEl, ctx, gst, true, dFmt, firmId);
}

function bindCatalogActions(scope, rootEl, ctx, gst, trader, dFmt, firmId = "") {
  scope.querySelectorAll("[data-iedit]").forEach((b) => {
    b.onclick = () => openItemModal(rootEl, ctx, gst.items.find((x) => x.id === b.dataset.iedit), trader, firmId);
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
        const moves = [{ id: mkId("stk"), firmId: it.firmId || firmId || ctx.firmId || "", itemId: it.id, itemName: it.name, moveType: "ADJUSTMENT", qtyDelta: delta, refDocId: "", refDocNumber: "", reason, date: new Date().toISOString().slice(0, 10), note: modal.querySelector("#sa-note").value.trim(), timestampMs: Date.now() }, ...(gst.stockMovements || [])];
        await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items });
        await saveGstShard(ctx, GST_DOC_ID_STOCK_LOG, "GST Stock Log", "STK", { v: 1, moves: moves.slice(0, 500) });
        ctx.toast("Stock updated.", "ok"); close(); renderGstBilling(rootEl, ctx);
      };
    };
  });
}

function openItemModal(rootEl, ctx, existing, trader, defaultFirmId = "") {
  const gst = ctx.getGstState();
  const it = existing || { firmId: defaultFirmId || ctx.firmId || "", type: trader ? "GOODS" : "SERVICE", name: "", description: "", hsnSac: "", unit: trader ? "Nos" : "Service", altUnit: "", unitFactor: 1, sku: "", barcode: "", salePrice: 0, purchasePrice: 0, gstRate: 18, openingStock: 0, currentStock: 0, lowStockThreshold: 5 };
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
      firmId: existing?.firmId || defaultFirmId || ctx.firmId || "",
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
  const firmId = activeFirm?.id || "";
  const firmDocs = gst.documents.filter((d) => !firmId || d.firmId === firmId);
  const firmPayments = gst.payments.filter((p) => !firmId || p.firmId === firmId);
  const opening = getCombinedOpeningBalances(gst, firms, firmId);
  let bankIn = 0, bankOut = 0, cashIn = 0, cashOut = 0;
  for (const p of firmPayments) {
    const isCash = String(p.mode || "").toUpperCase() === "CASH";
    const amt = Number(p.amount) || 0;
    if (p.direction === "RECEIPT_IN") { if (isCash) cashIn += amt; else bankIn += amt; }
    else { if (isCash) cashOut += amt; else bankOut += amt; }
  }
  const closingBank = round2(opening.bank + bankIn - bankOut);
  const closingCash = round2(opening.cash + cashIn - cashOut);
  const dFmt = getEffectiveDateFmt(gst, firms, activeFirm?.id);
  const booksFs = getFirmSettings(gst.settings, activeFirm?.id, activeFirm?.gstNumber);
  const todayIsoStr = new Date().toISOString().slice(0, 10);
  const aging4 = compute4BucketAging(firmDocs, todayIsoStr);
  const overdueRows = overdueDocsWithDays(firmDocs, todayIsoStr);
  const firmTitle = activeFirm?.companyName || "CrewBook";

  body.innerHTML = `
    <div class="grid-4" style="gap:10px;margin-bottom:10px">
      <div class="card" style="padding:12px"><div class="muted" style="font-size:11px">Opening Bank</div><div class="mono" style="font-size:16px;font-weight:800">${fmtInr(opening.bank)}</div></div>
      <div class="card" style="padding:12px"><div class="muted" style="font-size:11px">Opening Cash</div><div class="mono" style="font-size:16px;font-weight:800">${fmtInr(opening.cash)}</div></div>
      <div class="card" style="padding:12px"><div class="muted" style="font-size:11px">In / Out</div><div class="mono" style="font-size:13.5px;font-weight:700"><span style="color:#059669">+${fmtInr(bankIn + cashIn)}</span> · <span style="color:#dc2626">-${fmtInr(bankOut + cashOut)}</span></div></div>
      <div class="card" style="padding:12px;border-color:rgba(5,150,105,.35);background:rgba(5,150,105,.06)"><div class="muted" style="font-size:11px">Closing Bank / Cash</div><div class="mono" style="font-size:15px;font-weight:800;color:#059669">${fmtInr(closingBank)}</div><div class="mono muted" style="font-size:11px">Cash: ${fmtInr(closingCash)}</div></div>
    </div>
    <div class="grid-4" style="gap:8px;margin-bottom:12px">
      <div class="card" style="padding:10px"><div class="muted" style="font-size:11px">Aging 0–30 Days</div><div class="mono" style="font-size:15px;font-weight:800;color:#2563eb">${fmtInr(aging4.bucket0To30)}</div></div>
      <div class="card" style="padding:10px"><div class="muted" style="font-size:11px">Aging 31–60 Days</div><div class="mono" style="font-size:15px;font-weight:800;color:#d97706">${fmtInr(aging4.bucket31To60)}</div></div>
      <div class="card" style="padding:10px"><div class="muted" style="font-size:11px">Aging 61–90 Days</div><div class="mono" style="font-size:15px;font-weight:800;color:#ea580c">${fmtInr(aging4.bucket61To90)}</div></div>
      <div class="card" style="padding:10px"><div class="muted" style="font-size:11px">Aging 90+ Days</div><div class="mono" style="font-size:15px;font-weight:800;color:#dc2626">${fmtInr(aging4.bucket90Plus)}</div></div>
    </div>
    ${overdueRows.length ? `
      <div class="card" style="padding:12px;margin-bottom:12px;border-color:rgba(220,38,38,.3)">
        <div style="font-weight:700;font-size:13px;color:#dc2626;margin-bottom:8px">Overdue Follow-Up Queue (${overdueRows.length})</div>
        <div style="display:flex;flex-direction:column;gap:6px">
          ${overdueRows.slice(0, 6).map((row) => {
            const msg = buildWhatsAppOverdueMessage(row.doc, firmTitle, booksFs.upiId || "", todayIsoStr);
            return `<div style="display:flex;align-items:center;justify-content:space-between;gap:10px;padding:6px 0;border-top:1px solid var(--border)">
              <div><b>${escHtml(row.doc.partyName)}</b> · <span class="mono">${escHtml(row.doc.docNumber || row.doc.docType)}</span> <span class="badge danger">${row.overdueDays}d overdue</span></div>
              <div style="display:flex;align-items:center;gap:8px"><b class="mono">${fmtInr(row.balanceDue)}</b><a class="btn btn-sm btn-success" target="_blank" rel="noopener noreferrer" href="${buildWhatsAppDeepLink(row.doc.partyPhone || "", msg)}">WhatsApp (UPI)</a></div>
            </div>`;
          }).join("")}
        </div>
      </div>
    ` : ""}
    <div class="toolbar" style="margin-bottom:12px;flex-wrap:wrap;gap:8px">
      <span class="muted" style="font-size:12px">Receipts update invoice status, Party Ledgers &amp; Closing Bank/Cash automatically.</span>
      <div style="display:flex;gap:8px">
        <button class="btn btn-sm" id="gst-books-csv">Export Books CSV</button>
        <button class="btn btn-primary btn-sm" id="gst-rec-pay">+ Record Receipt / Payment</button>
      </div>
    </div>
    ${firmPayments.length === 0 ? `<div class="card empty-state"><div style="font-weight:700;margin-bottom:6px">No receipts or payments for this firm yet</div><button class="btn btn-primary" id="gst-empty-pay">+ Record First Entry</button></div>` : `
      <div class="card" style="padding:0;overflow:auto">
        <table class="table compact">
          <thead><tr><th>Date</th><th>Party</th><th>Type</th><th>Mode / Ref</th><th>Linked Doc</th><th class="r">Amount</th><th></th></tr></thead>
          <tbody>
            ${firmPayments.map((p) => {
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
  const openPay = () => openPaymentModal(rootEl, ctx, null, firmId);
  body.querySelector("#gst-rec-pay").onclick = openPay;
  const ep = body.querySelector("#gst-empty-pay"); if (ep) ep.onclick = openPay;
  body.querySelector("#gst-books-csv").onclick = () => {
    const fs = getFirmSettings(gst.settings, activeFirm?.id, activeFirm?.gstNumber);
    downloadBlob(`CrewBook_Books_${(activeFirm?.shortCode || "Firm").replace(/\s+/g, "_")}_${new Date().toISOString().slice(0, 10)}.csv`, buildBooksCsv(firmDocs, firmPayments, fs), "text/csv");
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

function openPaymentModal(rootEl, ctx, prefillDoc, defaultFirmId = "") {
  const gst = ctx.getGstState();
  const targetFirmId = prefillDoc?.firmId || defaultFirmId || ctx.firmId || "";
  const firmParties = gst.parties.filter((p) => !targetFirmId || p.firmId === targetFirmId);
  const due = prefillDoc ? Math.max(0, round2((prefillDoc.grandTotal || 0) - (prefillDoc.paidAmount || 0))) : 0;
  const { modal, close } = openModalShell("Record Receipt / Payment", prefillDoc ? `Linked to ${prefillDoc.docNumber}` : "On-account or linked entry", `
    <div class="grid-2" style="gap:10px">
      <label class="field">Direction<select class="input" id="py-dir"><option value="RECEIPT_IN">Receipt In (Customer)</option><option value="PAYMENT_OUT">Payment Out (Supplier)</option></select></label>
      <label class="field">Party *<input class="input" id="py-party" list="py-parties" value="${escHtml(prefillDoc?.partyName || "")}" /><datalist id="py-parties">${firmParties.map((p) => `<option value="${escHtml(p.name)}">`).join("")}</datalist></label>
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
    const matchedParty = firmParties.find((p) => p.name.toLowerCase() === partyName.toLowerCase());
    const pay = {
      id: mkId("pay"), partyId: prefillDoc?.partyId || matchedParty?.id || "", partyName,
      docId: prefillDoc?.id || "", docNumber: prefillDoc?.docNumber || "", firmId: targetFirmId,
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
  let chosenLayout = normalizeLayoutId(fs.pdfTemplate || "executive");
  let chosenTheme = fs.invoiceTheme || "warm_stone";

  body.innerHTML = `
    <div class="toolbar" style="margin-bottom:12px;flex-wrap:wrap;gap:8px">
      <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap">
        <label class="field" style="flex-direction:row;align-items:center;gap:8px;margin:0">
          <span style="font-weight:700">Firm</span>
          <select class="input" id="gs-firm" style="min-width:220px">${firms.map((f) => `<option value="${f.id}" ${f.id === firm?.id ? "selected" : ""}>${escHtml(f.companyName)}</option>`).join("")}</select>
        </label>
        <button type="button" class="btn btn-sm btn-primary" id="gs-add-firm">+ Add New Firm</button>
      </div>
      <label class="field" style="flex-direction:row;align-items:center;gap:8px;margin:0">
        <span style="font-weight:700">Business Type</span>
        <select class="input" id="gs-biztype">
          <option value="SERVICE_PROVIDER" ${!trader ? "selected" : ""}>Service Provider (Clean — No Stock)</option>
          <option value="TRADER" ${trader ? "selected" : ""}>Trader / Material Supply (Stock ON)</option>
        </select>
      </label>
    </div>

    <div class="card" style="margin-bottom:14px">
      <h4 style="margin:0 0 8px">Invoice Design Studio — 6 Layouts × 8 Color Themes</h4>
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
          <label class="field">A/C Name (defaults to Firm Name)<input class="input" id="gs-acname" value="${escHtml(fs.bankAccountName || "")}" placeholder="${escHtml(firm?.companyName || "")}" /></label>
          <label class="field">A/C Type<select class="input" id="gs-actype"><option value="CURRENT" ${(fs.bankAccountType || "CURRENT") === "CURRENT" ? "selected" : ""}>CURRENT</option><option value="SAVINGS" ${fs.bankAccountType === "SAVINGS" ? "selected" : ""}>SAVINGS</option></select></label>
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
        <label class="field">Signature Label<input class="input" id="gs-siglbl" value="${escHtml(fs.signatureLabel || "AUTHORIZED SIGNATORY")}" /></label>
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
          <button class="btn btn-sm" id="gs-export-json">Export JSON (v5.5)</button>
        </div>
      </div>
    </div>

    ${(() => {
      const mKey = ctx.month || new Date().toISOString().slice(0, 7);
      const fDocs = (gst.documents || []).filter((d) => !firm?.id || d.firmId === firm.id);
      const fPurchases = (gst.purchases || []).filter((p) => !firm?.id || p.firmId === firm.id);
      const gstr = computeGstrSummaryAndItc(fDocs, fPurchases, mKey);
      const slabsStr = String(fs.gstSlabsCsv || "0,5,18,40");
      return `
      <div class="card" style="margin-top:12px;border:1px solid var(--border)">
        <div class="row-between" style="flex-wrap:wrap;gap:8px;margin-bottom:8px">
          <div>
            <h3 class="card-title" style="margin:0">Tax Rules, GST 2.0 Slabs &amp; CA Pack</h3>
            <div class="muted" style="font-size:11px">Older invoices stay locked to their saved tax rates. Changes apply only to new drafts.</div>
          </div>
          <button type="button" class="btn btn-sm btn-primary" id="gs-ca-pack">Download CA Pack CSV (${escHtml(mKey)})</button>
        </div>
        <div class="form-grid" style="margin-bottom:10px">
          <label class="field">Active GST Slabs % (comma-separated)<input class="input mono" id="gs-slabs-csv" value="${escHtml(slabsStr)}" placeholder="0,5,18,40" /></label>
          <label class="field" style="justify-content:center"><span class="row small" style="cursor:pointer;margin-top:16px"><input type="checkbox" id="gs-legacy-slabs" ${fs.includeLegacySlabs ? "checked" : ""} /> Show legacy 12% &amp; 28% on new drafts</span></label>
          <label class="field">E-Way Bill Threshold (₹)<input class="input mono" type="number" id="gs-eway-lim" value="${Number(fs.ewayThreshold ?? 50000)}" /></label>
          <label class="field">TDS 194C Ind/HUF %<input class="input mono" type="number" step="0.1" id="gs-tds-ind" value="${Number(fs.tds194cIndPct ?? 1)}" /></label>
          <label class="field">TDS 194C Company/Firm %<input class="input mono" type="number" step="0.1" id="gs-tds-co" value="${Number(fs.tds194cCoPct ?? 2)}" /></label>
        </div>
        <div class="grid-3" style="display:grid;grid-template-columns:repeat(auto-fit,minmax(140px,1fr));gap:8px">
          <div class="stat-tile" style="border:1px solid var(--border);padding:8px 10px"><div class="muted" style="font-size:11px">Output GST (${escHtml(mKey)})</div><div class="mono bold">${fmtInr(gstr.totalOutputTax)}</div></div>
          <div class="stat-tile" style="border:1px solid var(--border);padding:8px 10px"><div class="muted" style="font-size:11px">Purchase ITC</div><div class="mono bold" style="color:var(--success)">${fmtInr(gstr.totalItc)}</div></div>
          <div class="stat-tile" style="border:1px solid var(--border);padding:8px 10px"><div class="muted" style="font-size:11px">Net GST Payable</div><div class="mono bold" style="color:var(--primary)">${fmtInr(gstr.netTaxPayable)}</div></div>
        </div>
      </div>`;
    })()}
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
  body.querySelector("#gs-add-firm").onclick = () => {
    openAddFirmModal(ctx, (newFirm) => {
      settingsFirmId = newFirm.id;
      renderGstBilling(rootEl, ctx);
    });
  };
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
      bankAccountName: body.querySelector("#gs-acname").value.trim(),
      bankAccountType: body.querySelector("#gs-actype").value || "CURRENT",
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
      signatureLabel: body.querySelector("#gs-siglbl").value.trim() || "AUTHORIZED SIGNATORY",
      declaration: body.querySelector("#gs-decl").value.trim(),
      terms: body.querySelector("#gs-terms").value.trim(),
      gstSlabsCsv: resolveActiveGstSlabs(parseSlabsCsv(body.querySelector("#gs-slabs-csv")?.value || "0,5,18,40")).join(",") || "0,5,18,40",
      includeLegacySlabs: Boolean(body.querySelector("#gs-legacy-slabs")?.checked),
      ewayThreshold: Math.max(0, Number(body.querySelector("#gs-eway-lim")?.value ?? 50000) || 50000),
      tds194cIndPct: Math.min(100, Math.max(0, Number(body.querySelector("#gs-tds-ind")?.value ?? 1) || 1)),
      tds194cCoPct: Math.min(100, Math.max(0, Number(body.querySelector("#gs-tds-co")?.value ?? 2) || 2))
    };
    const nextSettings = { ...gst.settings, byFirm: { ...(gst.settings.byFirm || {}), [firm.id]: nextFs }, updatedAtMs: Date.now() };
    await saveGstShard(ctx, GST_DOC_ID_SETTINGS, "GST Settings", "GST", { v: 1, ...nextSettings });
    ctx.toast(`Settings saved for ${firm.companyName}.`, "ok");
    renderGstBilling(rootEl, ctx);
  };

  body.querySelector("#gs-ca-pack")?.addEventListener("click", () => {
    const mKey = ctx.month || new Date().toISOString().slice(0, 7);
    const fDocs = (gst.documents || []).filter((d) => !firm?.id || d.firmId === firm.id);
    const fPurchases = (gst.purchases || []).filter((p) => !firm?.id || p.firmId === firm.id);
    const fSlips = (ctx.state?.salary_slips || []).filter((s) => !firm?.id || s.firmId === firm.id);
    const csv = buildCaPackCsv({
      firmName: firm?.companyName || "All Firms",
      monthKey: mKey,
      salesDocs: fDocs,
      purchaseBills: fPurchases,
      slips: fSlips
    });
    downloadBlob(`CrewBook_CA_Pack_${(firm?.id || "group")}_${mKey}.csv`, csv, "text/csv;charset=utf-8");
    ctx.toast(`CA Pack CSV downloaded for ${firm?.companyName || "Group"} (${mKey}).`, "ok");
  });

  body.querySelector("#gs-export-json").onclick = () => {
    const backup = JSON.stringify({
      app: "CrewBook Invoices & Books", version: "5.1", exportedAt: new Date().toISOString().slice(0, 10),
      settings: { v: 1, ...gst.settings }, parties: { v: 1, parties: gst.parties },
      items: { v: 1, items: gst.items }, documents: { v: 1, docs: gst.documents },
      payments: { v: 1, payments: gst.payments }, stockMovements: { v: 1, moves: gst.stockMovements },
      purchaseOrders: { v: 1, orders: gst.purchaseOrders || [] },
      purchases: { v: 1, bills: gst.purchases || [] },
      debitNotes: { v: 1, notes: gst.debitNotes || [] }
    }, null, 2);
    downloadBlob(`CrewBook_Books_Backup_${new Date().toISOString().slice(0, 10)}.json`, backup, "application/json");
    ctx.toast("v5.1 Backup JSON downloaded.", "ok");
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
