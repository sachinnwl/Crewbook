// CrewBook v4.4 — Desktop GST Billing, Ledgers & Inventory Workspace
import {
  GST_DOC_ID_SETTINGS,
  GST_DOC_ID_PARTIES,
  GST_DOC_ID_ITEMS,
  GST_DOC_ID_PAYMENTS,
  GST_DOC_ID_STOCK_LOG,
  GST_DOC_PREFIX_DOCS,
  GST_MAX_SHARD_BYTES,
  GST_DOC_TYPES,
  GST_DOC_TYPE_MAP,
  INDIAN_STATES,
  GST_SLABS,
  COMMON_UNITS,
  round2,
  fmtInr,
  escHtml,
  stateLabelForCode,
  financialYearKey,
  shardDocIdForFy,
  inferStateCode,
  validateGstin,
  computeStockValuation,
  duplicateAsDraft,
  getFirmSettings,
  computeDocumentTotals,
  resolveDocStatus,
  nextDocNumber,
  computeStockDeltas,
  buildMonthlySummary,
  computePartyLedger,
  computeGstKpis,
  buildMonthlyGstCsv,
  buildGstDocumentPrintHtml,
  buildPartyStatementHtml,
  isFreeGstBackup,
  buildFreeGstImportPlan
} from "./gst-engine.js";

let activeSubTab = "docs";
let docTypeFilter = "ALL";
let docSearch = "";
let partyTypeFilter = "ALL";
let lowStockOnly = false;
let summaryMonth = "";
let summaryFirmId = "";

function mkId(prefix) {
  return `${prefix}_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`;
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
  back.innerHTML = `<div class="modal-panel" style="max-width:${widthPx}px;width:96%;padding:20px;max-height:92vh;overflow:auto">
    <div style="display:flex;justify-content:space-between;align-items:flex-start;gap:12px;margin-bottom:14px;border-bottom:1px solid var(--border);padding-bottom:10px">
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

export function renderGstBilling(el, ctx) {
  const gst = ctx.getGstState();
  const firms = ctx.getFirms();
  const kpis = computeGstKpis(gst);
  if (!summaryMonth) summaryMonth = ctx.month || new Date().toISOString().slice(0, 7);

  const ringPct = Math.round(kpis.collectionRatio * 100);
  const ringDash = 157.08;
  const ringOffset = ringDash * (1 - kpis.collectionRatio);

  const tabs = [
    ["docs", `Invoices & Docs (${gst.documents.length})`],
    ["parties", `Parties & Ledgers (${gst.parties.length})`],
    ["items", `Items & Stock (${gst.items.length})`],
    ["payments", `Payments (${gst.payments.length})`],
    ["summary", "GST Summary & Settings"]
  ];

  el.innerHTML = `
    <div class="hero" style="margin-bottom:14px">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:18px;flex-wrap:wrap">
        <div>
          <div class="hero-kicker"><span class="sync-dot online"></span> GST BILLING · FY ${escHtml(kpis.fyKey)}</div>
          <div class="hero-num mono" data-count-inr="${kpis.totalBilledFy}">${fmtInr(kpis.totalBilledFy)}</div>
          <div style="display:flex;gap:18px;margin-top:8px;font-size:12.5px;flex-wrap:wrap">
            <span>Collected: <b class="mono" style="color:#6ee7b7">${fmtInr(kpis.totalCollectedFy)}</b></span>
            <span>Outstanding: <b class="mono" style="color:${kpis.overdueCount ? "#fca5a5" : "#fde68a"}">${fmtInr(kpis.outstanding)}</b></span>
            ${kpis.overdueCount ? `<span class="badge danger">${kpis.overdueCount} Overdue</span>` : ""}
            ${kpis.lowStockCount ? `<span class="badge warn">${kpis.lowStockCount} Low Stock</span>` : ""}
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
          <button class="btn btn-primary" id="gst-new-inv-btn">+ New Tax Invoice</button>
        </div>
      </div>
    </div>

    <div style="display:flex;gap:8px;flex-wrap:wrap;margin-bottom:14px">
      ${tabs.map(([id, label]) => `<button class="btn btn-sm ${activeSubTab === id ? "btn-primary" : ""}" data-gtab="${id}">${escHtml(label)}</button>`).join("")}
    </div>

    <div id="gst-tab-body"></div>
  `;

  el.querySelector("#gst-new-inv-btn").onclick = () => openDocEditor(el, ctx, { docType: "TAX_INVOICE" });
  el.querySelectorAll("[data-gtab]").forEach((b) => {
    b.onclick = () => {
      activeSubTab = b.dataset.gtab;
      renderGstBilling(el, ctx);
    };
  });

  const body = el.querySelector("#gst-tab-body");
  if (activeSubTab === "docs") renderDocsTab(body, el, ctx, gst, firms);
  else if (activeSubTab === "parties") renderPartiesTab(body, el, ctx, gst, firms);
  else if (activeSubTab === "items") renderItemsTab(body, el, ctx, gst);
  else if (activeSubTab === "payments") renderPaymentsTab(body, el, ctx, gst);
  else renderSummaryTab(body, el, ctx, gst, firms);
}

function renderDocsTab(body, rootEl, ctx, gst, firms) {
  const filtered = gst.documents.filter((d) => {
    if (docTypeFilter !== "ALL" && d.docType !== docTypeFilter) return false;
    const q = docSearch.trim().toLowerCase();
    if (!q) return true;
    return String(d.docNumber || "").toLowerCase().includes(q) ||
      String(d.partyName || "").toLowerCase().includes(q) ||
      String(d.siteLocation || "").toLowerCase().includes(q);
  });

  body.innerHTML = `
    <div class="toolbar" style="margin-bottom:12px;flex-wrap:wrap;gap:8px">
      <div style="display:flex;gap:6px;flex-wrap:wrap">
        <button class="btn btn-sm ${docTypeFilter === "ALL" ? "btn-primary" : ""}" data-dtf="ALL">All</button>
        ${GST_DOC_TYPES.map((t) => `<button class="btn btn-sm ${docTypeFilter === t.id ? "btn-primary" : ""}" data-dtf="${t.id}">${escHtml(t.shortLabel)}</button>`).join("")}
      </div>
      <input class="input" id="gst-doc-search" placeholder="Search invoice no., party, site…" value="${escHtml(docSearch)}" style="min-width:220px"/>
      <button class="btn btn-sm" id="gst-new-quote-btn">+ Quote</button>
      <button class="btn btn-sm" id="gst-new-bos-btn">+ BOS</button>
      <button class="btn btn-sm" id="gst-new-dc-btn">+ Challan</button>
    </div>
    ${filtered.length === 0 ? `
      <div class="card empty-state">
        <div style="font-size:15px;font-weight:700;margin-bottom:4px">No GST documents yet</div>
        <div class="muted" style="margin-bottom:12px">Create a Tax Invoice, Quotation, Bill of Supply, Credit Note, or Delivery Challan — or pre-fill straight from a Salary Sheet.</div>
        <button class="btn btn-primary" id="gst-empty-inv">+ Create Tax Invoice</button>
      </div>
    ` : `
      <div class="card" style="padding:0;overflow:auto">
        <table class="table compact">
          <thead><tr><th>Date</th><th>No.</th><th>Type</th><th>Party / Site</th><th>Tax Mode</th><th class="r">Total</th><th class="r">Due</th><th>Status</th><th>Actions</th></tr></thead>
          <tbody>
            ${filtered.map((d) => {
              const due = Math.max(0, round2((d.grandTotal || 0) - (d.paidAmount || 0)));
              const sCls = d.status === "PAID" ? "ok" : d.status === "OVERDUE" ? "danger" : d.status === "PARTIAL" ? "warn" : d.status === "CONVERTED" ? "info" : "";
              return `<tr>
                <td class="mono">${escHtml(d.issueDate)}</td>
                <td class="mono"><b>${escHtml(d.docNumber || "DRAFT")}</b></td>
                <td>${escHtml(GST_DOC_TYPE_MAP[d.docType]?.shortLabel || d.docType)}</td>
                <td><b>${escHtml(d.partyName)}</b>${d.siteLocation ? `<div class="muted" style="font-size:11px">${escHtml(d.siteLocation)}</div>` : ""}</td>
                <td style="font-size:11px">${GST_DOC_TYPE_MAP[d.docType]?.appliesGst ? (d.isInterState ? "IGST" : "CGST+SGST") : "Zero Tax"}</td>
                <td class="r mono"><b>${fmtInr(d.grandTotal)}</b></td>
                <td class="r mono" style="color:${due > 0.5 && d.docType !== "CREDIT_NOTE" ? "#d97706" : "inherit"}">${GST_DOC_TYPE_MAP[d.docType]?.affectsRec && d.docType !== "CREDIT_NOTE" ? fmtInr(due) : "—"}</td>
                <td><span class="badge ${sCls}">${escHtml(d.status)}</span></td>
                <td style="white-space:nowrap">
                  <button class="btn btn-sm" data-dpdf="${d.id}" title="Print / PDF">PDF</button>
                  <button class="btn btn-sm" data-ddup="${d.id}" title="Duplicate as fresh Draft">Dup</button>
                  ${d.docType === "QUOTATION" && d.status !== "CONVERTED" ? `<button class="btn btn-sm" data-dconv="${d.id}" title="Convert to Tax Invoice">→ Inv</button>` : ""}
                  ${(d.docType === "TAX_INVOICE" || d.docType === "BILL_OF_SUPPLY") && due > 0.5 ? `<button class="btn btn-sm btn-primary" data-dpay="${d.id}">Pay</button>` : ""}
                  ${d.docType === "TAX_INVOICE" && d.status !== "DRAFT" ? `<button class="btn btn-sm" data-dcn="${d.id}" title="Issue Credit Note">CN</button>` : ""}
                  <button class="btn btn-sm" data-dedit="${d.id}">Edit</button>
                  <button class="btn btn-sm btn-danger" data-ddel="${d.id}">Del</button>
                </td>
              </tr>`;
            }).join("")}
          </tbody>
        </table>
      </div>
    `}
  `;

  body.querySelectorAll("[data-dtf]").forEach((b) => {
    b.onclick = () => { docTypeFilter = b.dataset.dtf; renderDocsTab(body, rootEl, ctx, gst, firms); };
  });
  const searchEl = body.querySelector("#gst-doc-search");
  searchEl.oninput = () => {
    docSearch = searchEl.value;
    const pos = searchEl.selectionStart;
    renderDocsTab(body, rootEl, ctx, gst, firms);
    const next = body.querySelector("#gst-doc-search");
    if (next) { next.focus(); next.setSelectionRange(pos, pos); }
  };
  body.querySelector("#gst-new-quote-btn").onclick = () => openDocEditor(rootEl, ctx, { docType: "QUOTATION" });
  body.querySelector("#gst-new-bos-btn").onclick = () => openDocEditor(rootEl, ctx, { docType: "BILL_OF_SUPPLY" });
  body.querySelector("#gst-new-dc-btn").onclick = () => openDocEditor(rootEl, ctx, { docType: "DELIVERY_CHALLAN" });
  const emptyInv = body.querySelector("#gst-empty-inv");
  if (emptyInv) emptyInv.onclick = () => openDocEditor(rootEl, ctx, { docType: "TAX_INVOICE" });

  body.querySelectorAll("[data-dpdf]").forEach((b) => {
    b.onclick = () => {
      const doc = gst.documents.find((x) => x.id === b.dataset.dpdf);
      if (!doc) return;
      const firm = firms.find((f) => f.id === doc.firmId) || firms[0];
      const fs = getFirmSettings(gst.settings, doc.firmId, firm?.gstNumber);
      ctx.printHtml(buildGstDocumentPrintHtml(doc, firm, fs), doc.docNumber || "GST Document");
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
      const q = gst.documents.find((x) => x.id === b.dataset.dconv);
      if (!q) return;
      const ok = await ctx.confirm({
        title: `Convert ${q.docNumber || "Quotation"} to Tax Invoice?`,
        message: `Creates a numbered Tax Invoice for ${q.partyName} (${fmtInr(q.grandTotal)}) and marks this quotation Converted.`,
        detail: "Goods line items will deduct from current stock.",
        confirmLabel: "Convert to Invoice"
      });
      if (!ok) return;
      const today = new Date().toISOString().slice(0, 10);
      const due = new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10);
      await persistDocument(ctx, {
        ...q, id: "", docType: "TAX_INVOICE", docNumber: "", issueDate: today, dueDate: due,
        linkedDocId: q.id, linkedDocNumber: q.docNumber, paidAmount: 0, status: "SENT"
      }, true);
      ctx.toast("Quotation converted to Tax Invoice.", "ok");
      renderGstBilling(rootEl, ctx);
    };
  });
  body.querySelectorAll("[data-dcn]").forEach((b) => {
    b.onclick = async () => {
      const inv = gst.documents.find((x) => x.id === b.dataset.dcn);
      if (!inv) return;
      const ok = await ctx.confirm({
        title: `Issue Credit Note for ${inv.docNumber || "Invoice"}?`,
        message: `Creates a Credit Note for ${inv.partyName} (${fmtInr(inv.grandTotal)}) linked to this invoice.`,
        detail: "Any Goods line items will be returned to stock automatically.",
        confirmLabel: "Issue Credit Note"
      });
      if (!ok) return;
      const today = new Date().toISOString().slice(0, 10);
      await persistDocument(ctx, {
        ...inv, id: "", docType: "CREDIT_NOTE", docNumber: "", issueDate: today, dueDate: today,
        linkedDocId: inv.id, linkedDocNumber: inv.docNumber, paidAmount: 0, status: "SENT",
        notes: `Adjustment / Return against ${inv.docNumber}`
      }, false);
      ctx.toast("Credit Note issued & stock returned.", "ok");
      renderGstBilling(rootEl, ctx);
    };
  });
  body.querySelectorAll("[data-ddel]").forEach((b) => {
    b.onclick = async () => {
      const doc = gst.documents.find((x) => x.id === b.dataset.ddel);
      if (!doc) return;
      const linkedPays = gst.payments.filter((p) => p.docId === doc.id);
      const orphanWarn = linkedPays.length
        ? ` Warning: ${linkedPays.length} linked payment(s) (${fmtInr(linkedPays.reduce((s, p) => s + (Number(p.amount) || 0), 0))}) remain on-account in the party ledger.`
        : "";
      const ok = await ctx.confirm({
        title: `Delete ${doc.docNumber || "GST Document"}?`,
        message: "This removes the document from your register.",
        detail: `Any stock deducted by Goods lines will be restored automatically.${orphanWarn}`,
        confirmLabel: "Delete Document",
        danger: true
      });
      if (!ok) return;
      const fy = doc.fyKey || financialYearKey(doc.issueDate);
      const shardId = shardDocIdForFy(fy);
      const sameFy = gst.documents.filter((x) => (x.fyKey || financialYearKey(x.issueDate)) === fy && x.id !== doc.id);
      await saveGstShard(ctx, shardId, `GST Docs ${fy}`, "DOC", { v: 1, docs: sameFy });
      const deltas = computeStockDeltas(doc, null);
      if (Object.keys(deltas).length) await applyStockDeltas(ctx, gst, deltas, { ...doc, docNumber: `${doc.docNumber} (Deleted)` });
      if (ctx.toastUndo) {
        ctx.toastUndo(`Deleted ${doc.docNumber || "document"}`, async () => {
          const cur = ctx.getGstState();
          const restoredFy = cur.documents.filter((x) => (x.fyKey || financialYearKey(x.issueDate)) === fy && x.id !== doc.id);
          await saveGstShard(ctx, shardId, `GST Docs ${fy}`, "DOC", { v: 1, docs: [...restoredFy, doc] });
          const reApply = computeStockDeltas(null, doc);
          if (Object.keys(reApply).length) await applyStockDeltas(ctx, cur, reApply, { ...doc, docNumber: `${doc.docNumber} (Restored)` });
          ctx.toast(`Restored ${doc.docNumber || "document"}`, "ok");
          renderGstBilling(rootEl, ctx);
        });
      } else {
        ctx.toast("Document deleted.", "ok");
      }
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
      id: mkId("stk"), itemId, itemName: items[idx].name,
      moveType: refDoc.docType === "CREDIT_NOTE" ? "CREDIT_RETURN" : refDoc.docType === "DELIVERY_CHALLAN" ? "CHALLAN_OUT" : delta < 0 ? "SALE_OUT" : "ADJUSTMENT",
      qtyDelta: delta, refDocId: refDoc.id || "", refDocNumber: refDoc.docNumber || "", date: today, note: GST_DOC_TYPE_MAP[refDoc.docType]?.label || "", timestampMs: now
    });
  }
  if (changed) {
    await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items });
    await saveGstShard(ctx, GST_DOC_ID_STOCK_LOG, "GST Stock Log", "STK", { v: 1, moves: moves.slice(0, 400) });
  }
}

async function persistDocument(ctx, rawDoc, markQuoteConverted = false) {
  const gst = ctx.getGstState();
  const firms = ctx.getFirms();
  const firm = firms.find((f) => f.id === rawDoc.firmId) || firms[0];
  const fyKey = financialYearKey(rawDoc.issueDate || new Date().toISOString().slice(0, 10));
  const shardId = shardDocIdForFy(fyKey);
  const id = rawDoc.id || mkId("gst");
  const prevDoc = gst.documents.find((d) => d.id === id) || null;

  let docNumber = String(rawDoc.docNumber || "").trim();
  if (!docNumber) {
    const fs = getFirmSettings(gst.settings, firm?.id || rawDoc.firmId, firm?.gstNumber);
    const next = nextDocNumber(fs, firm?.shortCode, rawDoc.docType, fyKey);
    docNumber = next.number;
    const nextSettings = {
      ...gst.settings,
      byFirm: { ...(gst.settings.byFirm || {}), [firm?.id || rawDoc.firmId]: next.firmSettings },
      updatedAtMs: Date.now()
    };
    await saveGstShard(ctx, GST_DOC_ID_SETTINGS, "GST Settings", "GST", { v: 1, ...nextSettings });
  }

  const computed = computeDocumentTotals({
    ...rawDoc, id, docNumber, fyKey,
    firmId: firm?.id || rawDoc.firmId,
    firmName: firm?.companyName || rawDoc.firmName,
    firmGstin: firm?.gstNumber || rawDoc.firmGstin,
    updatedAtMs: Date.now()
  });
  computed.status = resolveDocStatus(computed);

  const shardList = gst.documents.filter((d) => (d.fyKey || financialYearKey(d.issueDate)) === fyKey && d.id !== id);
  shardList.push(computed);
  await saveGstShard(ctx, shardId, `GST Docs ${fyKey}`, "DOC", { v: 1, docs: shardList });

  if (markQuoteConverted && computed.linkedDocId) {
    const quote = gst.documents.find((d) => d.id === computed.linkedDocId);
    if (quote) {
      const qFy = quote.fyKey || financialYearKey(quote.issueDate);
      const qList = gst.documents.filter((d) => (d.fyKey || financialYearKey(d.issueDate)) === qFy)
        .map((d) => (d.id === quote.id ? { ...d, status: "CONVERTED", updatedAtMs: Date.now() } : d));
      await saveGstShard(ctx, shardDocIdForFy(qFy), `GST Docs ${qFy}`, "DOC", { v: 1, docs: qList });
    }
  }

  const deltas = computeStockDeltas(prevDoc, computed);
  if (Object.keys(deltas).length) await applyStockDeltas(ctx, gst, deltas, computed);
  return computed;
}

function openDocEditor(rootEl, ctx, initial = {}) {
  const gst = ctx.getGstState();
  const firms = ctx.getFirms();
  const today = new Date().toISOString().slice(0, 10);
  const defaultFirm = firms.find((f) => f.id === (initial.firmId || ctx.firmId)) || firms[0];
  const fs = getFirmSettings(gst.settings, defaultFirm?.id, defaultFirm?.gstNumber);

  const working = {
    id: initial.id || "",
    docType: initial.docType || "TAX_INVOICE",
    docNumber: initial.docNumber || "",
    firmId: defaultFirm?.id || "utility",
    firmName: defaultFirm?.companyName || "",
    firmGstin: defaultFirm?.gstNumber || "",
    firmStateCode: inferStateCode(defaultFirm?.gstNumber, fs.stateCode),
    siteLocation: initial.siteLocation || "",
    partyId: initial.partyId || "",
    partyName: initial.partyName || "",
    partyGstin: initial.partyGstin || "",
    partyPhone: initial.partyPhone || "",
    partyAddress: initial.partyAddress || "",
    placeOfSupplyCode: initial.placeOfSupplyCode || fs.stateCode || "27",
    issueDate: initial.issueDate || today,
    dueDate: initial.dueDate || new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10),
    poNumber: initial.poNumber || "",
    vehicleNumber: initial.vehicleNumber || "",
    transportMode: initial.transportMode || "",
    dispatchFrom: initial.dispatchFrom || "",
    isTaxInclusive: Boolean(initial.isTaxInclusive),
    notes: initial.notes || "",
    status: initial.status || "SENT",
    paidAmount: initial.paidAmount || 0,
    linkedDocId: initial.linkedDocId || "",
    linkedDocNumber: initial.linkedDocNumber || "",
    lines: (initial.lines && initial.lines.length)
      ? initial.lines.map((l) => ({ ...l }))
      : [{ itemId: "", name: "", itemType: "SERVICE", hsnSac: "998519", quantity: 1, unit: "Month", rate: 0, discountPct: 0, gstRate: 18 }]
  };

  const { modal, close } = openModalShell(
    working.id ? `Edit ${working.docNumber || GST_DOC_TYPE_MAP[working.docType]?.label}` : `New ${GST_DOC_TYPE_MAP[working.docType]?.label}`,
    "Auto-calculates intra-state CGST + SGST vs inter-state IGST & Indian amount in words.",
    `<div id="ged-content"></div>`,
    840
  );

  const updateTotalsLive = () => {
    const firm = firms.find((f) => f.id === working.firmId) || firms[0];
    working.firmGstin = firm?.gstNumber || "";
    working.firmStateCode = inferStateCode(firm?.gstNumber, getFirmSettings(gst.settings, firm?.id, firm?.gstNumber).stateCode);
    const preview = computeDocumentTotals(working);
    const appliesGst = GST_DOC_TYPE_MAP[working.docType]?.appliesGst !== false;
    preview.lines.forEach((pl, i) => {
      const cell = modal.querySelector(`[data-ltotal="${i}"]`);
      if (cell) cell.textContent = fmtInr(pl.lineTotal || 0);
    });
    const box = modal.querySelector("#ged-totals-box");
    if (box) {
      box.innerHTML = `
        <div style="display:flex;justify-content:space-between;font-size:12.5px"><span>Taxable Value</span><b class="mono">${fmtInr(preview.taxableTotal)}</b></div>
        ${appliesGst ? (preview.isInterState
          ? `<div style="display:flex;justify-content:space-between;font-size:12.5px"><span>IGST (Inter-State)</span><b class="mono">${fmtInr(preview.igstTotal)}</b></div>`
          : `<div style="display:flex;justify-content:space-between;font-size:12.5px"><span>CGST</span><b class="mono">${fmtInr(preview.cgstTotal)}</b></div><div style="display:flex;justify-content:space-between;font-size:12.5px"><span>SGST</span><b class="mono">${fmtInr(preview.sgstTotal)}</b></div>`) : `<div class="muted" style="font-size:11.5px">Zero-tax commercial document</div>`}
        ${Math.abs(preview.roundOff || 0) > 0.001 ? `<div style="display:flex;justify-content:space-between;font-size:12px" class="muted"><span>Round Off</span><span class="mono">${preview.roundOff >= 0 ? "+" : ""}${preview.roundOff.toFixed(2)}</span></div>` : ""}
        <div style="display:flex;justify-content:space-between;font-size:16px;font-weight:800;border-top:1px solid var(--border);margin-top:6px;padding-top:6px;color:#059669"><span>Grand Total</span><span class="mono">${fmtInr(preview.grandTotal)}</span></div>
        <div class="muted" style="font-size:11px;margin-top:3px">${escHtml(preview.amountInWords)}</div>
      `;
    }
    const gstat = modal.querySelector("#ged-gstin-msg");
    if (gstat) {
      const v = validateGstin(working.partyGstin);
      gstat.className = v.message ? (v.valid ? "gst-field-ok" : "gst-field-err") : "";
      gstat.textContent = v.message;
    }
  };

  const rerender = () => {
    const firm = firms.find((f) => f.id === working.firmId) || firms[0];
    working.firmGstin = firm?.gstNumber || "";
    working.firmStateCode = inferStateCode(firm?.gstNumber, getFirmSettings(gst.settings, firm?.id, firm?.gstNumber).stateCode);
    const preview = computeDocumentTotals(working);
    const appliesGst = GST_DOC_TYPE_MAP[working.docType]?.appliesGst !== false;
    const gVal = validateGstin(working.partyGstin);

    const host = modal.querySelector("#ged-content");
    host.innerHTML = `
      <div class="grid-3" style="gap:10px;margin-bottom:10px">
        <label class="field">Document Type
          <select class="input" id="ged-type">${GST_DOC_TYPES.map((t) => `<option value="${t.id}" ${working.docType === t.id ? "selected" : ""}>${t.label}</option>`).join("")}</select>
        </label>
        <label class="field">Billing Firm (Seller)
          <select class="input" id="ged-firm">${firms.map((f) => `<option value="${f.id}" ${working.firmId === f.id ? "selected" : ""}>${escHtml(f.companyName)}</option>`).join("")}</select>
        </label>
        <label class="field">Saved Party Picker
          <select class="input" id="ged-party-pick">
            <option value="">— Choose or type below —</option>
            ${gst.parties.map((p) => `<option value="${p.id}" ${working.partyId === p.id ? "selected" : ""}>${escHtml(p.name)} (${p.type})</option>`).join("")}
          </select>
        </label>
      </div>
      <div class="grid-3" style="gap:10px;margin-bottom:10px">
        <label class="field">Party Name *<input class="input" id="ged-pname" value="${escHtml(working.partyName)}" /></label>
        <label class="field">Buyer GSTIN
          <input class="input mono" id="ged-pgst" maxlength="15" value="${escHtml(working.partyGstin)}" placeholder="27ABCDE1234F1Z5" />
          <small id="ged-gstin-msg" class="${gVal.message ? (gVal.valid ? "gst-field-ok" : "gst-field-err") : ""}">${escHtml(gVal.message)}</small>
        </label>
        <label class="field">Place of Supply
          <select class="input" id="ged-pos">${INDIAN_STATES.map(([c, n]) => `<option value="${c}" ${working.placeOfSupplyCode === c ? "selected" : ""}>${c} - ${n}</option>`).join("")}</select>
        </label>
      </div>
      <div class="grid-4" style="gap:10px;margin-bottom:10px">
        <label class="field">Issue Date<input class="input" type="date" id="ged-idate" value="${escHtml(working.issueDate)}" /></label>
        <label class="field">Due Date<input class="input" type="date" id="ged-ddate" value="${escHtml(working.dueDate)}" /></label>
        <label class="field">Site (Optional)<input class="input" id="ged-site" value="${escHtml(working.siteLocation)}" /></label>
        <label class="field">PO / Ref No.<input class="input" id="ged-po" value="${escHtml(working.poNumber)}" /></label>
      </div>
      <div class="grid-3" style="gap:10px;margin-bottom:10px">
        <label class="field">Vehicle No. (Optional)<input class="input mono" id="ged-veh" value="${escHtml(working.vehicleNumber)}" placeholder="MH-12-AB-1234" /></label>
        <label class="field">Transport Mode<input class="input" id="ged-tmode" value="${escHtml(working.transportMode)}" placeholder="By Road / Courier" /></label>
        <label class="field">Dispatch From<input class="input" id="ged-disp" value="${escHtml(working.dispatchFrom)}" placeholder="Warehouse / City" /></label>
      </div>
      <div style="display:flex;justify-content:space-between;align-items:center;margin:10px 0;flex-wrap:wrap;gap:8px">
        <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap">
          <button type="button" class="btn btn-sm" id="ged-prefill">⚡ Pre-fill from Salary Sheet…</button>
          <label style="display:flex;align-items:center;gap:6px;font-size:12px;font-weight:600;cursor:pointer">
            <input type="checkbox" id="ged-inclusive" ${working.isTaxInclusive ? "checked" : ""} ${appliesGst ? "" : "disabled"} />
            Rates include GST
          </label>
        </div>
        <div style="display:flex;gap:8px;align-items:center">
          <select class="input" id="ged-cat-add" style="width:auto">
            <option value="">+ Add from Catalog…</option>
            ${gst.items.map((i) => `<option value="${i.id}">${escHtml(i.name)} (${fmtInr(i.salePrice)})</option>`).join("")}
          </select>
          <button type="button" class="btn btn-sm" id="ged-add-line">+ Blank Line</button>
        </div>
      </div>
      <div style="overflow:auto;border:1px solid var(--border);border-radius:10px;margin-bottom:10px">
        <table class="table compact">
          <thead><tr><th>Item / Description</th><th>HSN/SAC</th><th>Qty</th><th>Rate ₹${working.isTaxInclusive && appliesGst ? " (Incl)" : ""}</th><th>Disc %</th><th>GST %</th><th class="r">Total</th><th></th></tr></thead>
          <tbody>
            ${working.lines.map((l, idx) => `<tr>
              <td><input class="input" data-lf="name" data-li="${idx}" value="${escHtml(l.name)}" style="min-width:190px"/></td>
              <td><input class="input mono" data-lf="hsnSac" data-li="${idx}" value="${escHtml(l.hsnSac)}" style="width:86px"/></td>
              <td><input class="input mono" type="number" step="any" data-lf="quantity" data-li="${idx}" value="${l.quantity}" style="width:68px"/></td>
              <td><input class="input mono" type="number" step="any" data-lf="rate" data-li="${idx}" value="${l.rate}" style="width:94px"/></td>
              <td><input class="input mono" type="number" step="any" data-lf="discountPct" data-li="${idx}" value="${l.discountPct || 0}" style="width:60px"/></td>
              <td><select class="input mono" data-lf="gstRate" data-li="${idx}" ${appliesGst ? "" : "disabled"} style="width:74px">${GST_SLABS.map((g) => `<option value="${g}" ${Number(l.gstRate) === g ? "selected" : ""}>${g}%</option>`).join("")}</select></td>
              <td class="r mono"><b data-ltotal="${idx}">${fmtInr(preview.lines[idx]?.lineTotal || 0)}</b></td>
              <td>${working.lines.length > 1 ? `<button type="button" class="btn btn-sm btn-danger" data-lrm="${idx}">×</button>` : ""}</td>
            </tr>`).join("")}
          </tbody>
        </table>
      </div>
      <div class="grid-2" style="gap:12px;align-items:start">
        <div>
          <label class="field">Remarks / Notes<input class="input" id="ged-notes" value="${escHtml(working.notes)}" /></label>
          <label style="display:flex;align-items:center;gap:8px;margin-top:8px;font-size:12.5px">
            <input type="checkbox" id="ged-draft" ${working.status === "DRAFT" ? "checked" : ""} /> Save as Draft (does not deduct stock)
          </label>
        </div>
        <div class="card" id="ged-totals-box" style="background:rgba(5,150,105,0.08);border-color:rgba(5,150,105,0.28);padding:12px"></div>
      </div>
      <div style="display:flex;justify-content:flex-end;gap:10px;margin-top:14px">
        <button type="button" class="btn" id="ged-cancel">Cancel</button>
        <button type="button" class="btn btn-primary" id="ged-save">Save Document</button>
      </div>
    `;
    updateTotalsLive();

    host.querySelector("#ged-type").onchange = (e) => { working.docType = e.target.value; rerender(); };
    host.querySelector("#ged-firm").onchange = (e) => { working.firmId = e.target.value; rerender(); };
    host.querySelector("#ged-party-pick").onchange = (e) => {
      const p = gst.parties.find((x) => x.id === e.target.value);
      if (!p) return;
      working.partyId = p.id; working.partyName = p.name; working.partyGstin = p.gstin || "";
      working.partyPhone = p.phone || ""; working.partyAddress = p.address || "";
      working.placeOfSupplyCode = inferStateCode(p.gstin, p.stateCode);
      rerender();
    };
    host.querySelector("#ged-pname").oninput = (e) => { working.partyName = e.target.value; };
    host.querySelector("#ged-pgst").oninput = (e) => {
      working.partyGstin = e.target.value.toUpperCase();
      e.target.value = working.partyGstin;
      if (/^\d{2}/.test(working.partyGstin)) {
        const st = working.partyGstin.slice(0, 2);
        if (INDIAN_STATES.some(([c]) => c === st) && working.placeOfSupplyCode !== st) {
          working.placeOfSupplyCode = st;
          const posEl = host.querySelector("#ged-pos");
          if (posEl) posEl.value = st;
        }
      }
      updateTotalsLive();
    };
    host.querySelector("#ged-pos").onchange = (e) => { working.placeOfSupplyCode = e.target.value; updateTotalsLive(); };
    host.querySelector("#ged-idate").onchange = (e) => { working.issueDate = e.target.value; };
    host.querySelector("#ged-ddate").onchange = (e) => { working.dueDate = e.target.value; };
    host.querySelector("#ged-site").oninput = (e) => { working.siteLocation = e.target.value; };
    host.querySelector("#ged-po").oninput = (e) => { working.poNumber = e.target.value; };
    host.querySelector("#ged-veh").oninput = (e) => { working.vehicleNumber = e.target.value.toUpperCase(); };
    host.querySelector("#ged-tmode").oninput = (e) => { working.transportMode = e.target.value; };
    host.querySelector("#ged-disp").oninput = (e) => { working.dispatchFrom = e.target.value; };
    host.querySelector("#ged-notes").oninput = (e) => { working.notes = e.target.value; };
    host.querySelector("#ged-draft").onchange = (e) => { working.status = e.target.checked ? "DRAFT" : "SENT"; };
    host.querySelector("#ged-inclusive").onchange = (e) => { working.isTaxInclusive = e.target.checked; rerender(); };

    host.querySelector("#ged-prefill").onclick = () => {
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
        if (gross <= 0) { ctx.toast(`No Actual salary slips found for ${mo}${st ? ` · ${st}` : ""}.`, "warn"); return; }
        working.siteLocation = st || working.siteLocation;
        working.lines = [
          { itemId: "", name: `Manpower Supply Services — ${st || "All Sites"} (${mo}, ${slips.length} workers)`, itemType: "SERVICE", hsnSac: "998519", quantity: 1, unit: "Month", rate: gross, discountPct: 0, gstRate: 18 }
        ];
        if (pct > 0) {
          working.lines.push({ itemId: "", name: `Agency Service Charge (${round2(pct)}%)`, itemType: "SERVICE", hsnSac: "998519", quantity: 1, unit: "Month", rate: round2(gross * pct / 100), discountPct: 0, gstRate: 18 });
        }
        pf.close();
        rerender();
      };
    };
    host.querySelector("#ged-cat-add").onchange = (e) => {
      const it = gst.items.find((x) => x.id === e.target.value);
      if (!it) return;
      working.lines.push({ itemId: it.id, name: it.name, itemType: it.type, hsnSac: it.hsnSac, quantity: 1, unit: it.unit, rate: it.salePrice, discountPct: 0, gstRate: it.gstRate });
      rerender();
    };
    host.querySelector("#ged-add-line").onclick = () => {
      working.lines.push({ itemId: "", name: "", itemType: "SERVICE", hsnSac: "998519", quantity: 1, unit: "Nos", rate: 0, discountPct: 0, gstRate: 18 });
      rerender();
    };
    host.querySelectorAll("[data-lf]").forEach((inp) => {
      const handler = () => {
        const idx = Number(inp.dataset.li);
        const f = inp.dataset.lf;
        working.lines[idx][f] = ["quantity", "rate", "discountPct", "gstRate"].includes(f) ? Number(inp.value) || 0 : inp.value;
        updateTotalsLive();
      };
      inp.oninput = handler;
      if (inp.tagName === "SELECT") inp.onchange = handler;
    });
    host.querySelectorAll("[data-lrm]").forEach((btn) => {
      btn.onclick = () => { working.lines.splice(Number(btn.dataset.lrm), 1); rerender(); };
    });
    host.querySelector("#ged-cancel").onclick = close;
    host.querySelector("#ged-save").onclick = async () => {
      if (!working.partyName.trim()) { ctx.toast("Party name is required.", "err"); return; }
      const gCheck = validateGstin(working.partyGstin);
      if (!gCheck.valid) { ctx.toast(gCheck.message, "err"); return; }
      const validLines = working.lines.filter((l) => l.name.trim() || Number(l.rate) > 0);
      if (!validLines.length) { ctx.toast("Add at least one line item.", "err"); return; }
      try {
        await persistDocument(ctx, { ...working, lines: validLines });
        ctx.toast("GST document saved & synced.", "ok");
        close();
        renderGstBilling(rootEl, ctx);
      } catch (err) {
        ctx.toast(err.message || "Save failed.", "err");
      }
    };
  };
  rerender();
}

function renderPartiesTab(body, rootEl, ctx, gst, firms) {
  const list = gst.parties.filter((p) => partyTypeFilter === "ALL" || p.type === partyTypeFilter);
  body.innerHTML = `
    <div class="toolbar" style="margin-bottom:12px">
      <div style="display:flex;gap:6px">
        ${[["ALL", `All (${gst.parties.length})`], ["CUSTOMER", "Customers"], ["VENDOR", "Vendors"]].map(([id, lbl]) =>
          `<button class="btn btn-sm ${partyTypeFilter === id ? "btn-primary" : ""}" data-ptf="${id}">${lbl}</button>`
        ).join("")}
      </div>
      <button class="btn btn-primary btn-sm" id="gst-add-party">+ Add Party</button>
    </div>
    ${list.length === 0 ? `
      <div class="card empty-state">
        <div style="font-weight:700;margin-bottom:4px">No customers or vendors yet</div>
        <div class="muted" style="margin-bottom:10px">Save client GSTINs, state codes, and opening balances for instant invoicing and running ledgers.</div>
        <button class="btn btn-primary" id="gst-empty-party">+ Add First Party</button>
      </div>
    ` : `
      <div class="card" style="padding:0;overflow:auto">
        <table class="table compact">
          <thead><tr><th>Name</th><th>Type</th><th>GSTIN</th><th>State</th><th>Phone</th><th class="r">Ledger Balance</th><th>Actions</th></tr></thead>
          <tbody>
            ${list.map((p) => {
              const ldg = computePartyLedger(p, gst.documents, gst.payments);
              const bal = ldg.closingBalance;
              return `<tr>
                <td><b>${escHtml(p.name)}</b></td>
                <td><span class="badge ${p.type === "CUSTOMER" ? "ok" : "info"}">${escHtml(p.type)}</span></td>
                <td class="mono">${escHtml(p.gstin || "—")}</td>
                <td>${escHtml(stateLabelForCode(p.stateCode))}</td>
                <td class="mono">${escHtml(p.phone || "—")}</td>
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
  body.querySelectorAll("[data-ptf]").forEach((b) => { b.onclick = () => { partyTypeFilter = b.dataset.ptf; renderPartiesTab(body, rootEl, ctx, gst, firms); }; });
  const openAdd = () => openPartyModal(rootEl, ctx, null);
  body.querySelector("#gst-add-party").onclick = openAdd;
  const ep = body.querySelector("#gst-empty-party"); if (ep) ep.onclick = openAdd;
  body.querySelectorAll("[data-pedit]").forEach((b) => { b.onclick = () => openPartyModal(rootEl, ctx, gst.parties.find((x) => x.id === b.dataset.pedit)); });
  body.querySelectorAll("[data-pdel]").forEach((b) => {
    b.onclick = async () => {
      const p = gst.parties.find((x) => x.id === b.dataset.pdel);
      if (!p) return;
      const ok = await ctx.confirm({
        title: `Remove "${p.name || "Party"}"?`,
        message: "Past invoices keep their saved snapshot name, while this party leaves your directory.",
        confirmLabel: "Remove Party",
        danger: true
      });
      if (!ok) return;
      await saveGstShard(ctx, GST_DOC_ID_PARTIES, "GST Parties", "PTY", { v: 1, parties: gst.parties.filter((x) => x.id !== p.id) });
      if (ctx.toastUndo) {
        ctx.toastUndo(`Removed ${p.name || "party"}`, async () => {
          const cur = ctx.getGstState();
          await saveGstShard(ctx, GST_DOC_ID_PARTIES, "GST Parties", "PTY", { v: 1, parties: [...cur.parties.filter((x) => x.id !== p.id), p] });
          ctx.toast(`Restored ${p.name || "party"}`, "ok");
          renderGstBilling(rootEl, ctx);
        });
      } else {
        ctx.toast("Party removed.", "ok");
      }
      renderGstBilling(rootEl, ctx);
    };
  });
  body.querySelectorAll("[data-pldg]").forEach((b) => {
    b.onclick = () => {
      const p = gst.parties.find((x) => x.id === b.dataset.pldg);
      if (!p) return;
      const ldg = computePartyLedger(p, gst.documents, gst.payments);
      const firmName = firms[0]?.companyName || "CrewBook";
      const { modal } = openModalShell(
        `${p.name} — Account Ledger`,
        `Closing Balance: ${fmtInr(Math.abs(ldg.closingBalance))} ${ldg.closingBalance >= 0 ? "Dr (Receivable)" : "Cr (Payable/Adv)"}`,
        `<div style="max-height:360px;overflow:auto"><table class="table compact">
          <thead><tr><th>Date</th><th>Ref</th><th>Description</th><th class="r">Debit</th><th class="r">Credit</th><th class="r">Balance</th></tr></thead>
          <tbody>${ldg.entries.length ? ldg.entries.map((e) => `<tr><td class="mono">${escHtml(e.date)}</td><td class="mono">${escHtml(e.refNumber)}</td><td>${escHtml(e.description)}</td><td class="r mono">${e.debit ? fmtInr(e.debit) : "—"}</td><td class="r mono">${e.credit ? fmtInr(e.credit) : "—"}</td><td class="r mono"><b>${fmtInr(e.runningBalance)}</b></td></tr>`).join("") : `<tr><td colspan="6" class="muted">No transactions recorded yet.</td></tr>`}</tbody>
        </table></div>
        <div style="display:flex;gap:8px;justify-content:flex-end;margin-top:12px">
          ${ldg.closingBalance > 0.5 && p.phone ? `<a class="btn btn-sm" target="_blank" href="https://wa.me/91${p.phone.replace(/\D/g, "").slice(-10)}?text=${encodeURIComponent(`Hello ${p.name}, friendly payment reminder from ${firmName}: pending balance is ${fmtInr(ldg.closingBalance)}.`)}">WhatsApp Remind</a>` : ""}
          <button class="btn btn-primary btn-sm" id="ldg-print">Print PDF Statement</button>
        </div>`,
        720
      );
      modal.querySelector("#ldg-print").onclick = () => ctx.printHtml(buildPartyStatementHtml(ldg, firmName), `Ledger — ${p.name}`);
    };
  });
}

function openPartyModal(rootEl, ctx, existing) {
  const gst = ctx.getGstState();
  const p = existing || { type: "CUSTOMER", name: "", gstin: "", stateCode: "27", phone: "", email: "", address: "", openingBalance: 0, openingIsDebit: true };
  const initCheck = validateGstin(p.gstin);
  const { modal, close } = openModalShell(existing ? "Edit Party" : "Add Customer / Vendor", "", `
    <div class="grid-2" style="gap:10px">
      <label class="field">Type<select class="input" id="pm-type"><option value="CUSTOMER" ${p.type === "CUSTOMER" ? "selected" : ""}>Customer</option><option value="VENDOR" ${p.type === "VENDOR" ? "selected" : ""}>Vendor</option></select></label>
      <label class="field">Party Name *<input class="input" id="pm-name" value="${escHtml(p.name)}" /></label>
      <label class="field">GSTIN
        <input class="input mono" id="pm-gstin" maxlength="15" value="${escHtml(p.gstin)}" placeholder="27ABCDE1234F1Z5" />
        <small id="pm-gstin-msg" class="${initCheck.message ? (initCheck.valid ? "gst-field-ok" : "gst-field-err") : ""}">${escHtml(initCheck.message)}</small>
      </label>
      <label class="field">State<select class="input" id="pm-state">${INDIAN_STATES.map(([c, n]) => `<option value="${c}" ${p.stateCode === c ? "selected" : ""}>${c} - ${n}</option>`).join("")}</select></label>
      <label class="field">Phone<input class="input" id="pm-phone" value="${escHtml(p.phone)}" /></label>
      <label class="field">Email<input class="input" id="pm-email" value="${escHtml(p.email)}" /></label>
      <label class="field">Opening Balance ₹<input class="input mono" type="number" step="any" id="pm-op" value="${p.openingBalance || 0}" /></label>
      <label class="field">Opening Type
        <select class="input" id="pm-op-dir">
          <option value="DR" ${p.openingIsDebit !== false ? "selected" : ""}>Dr — Receivable (To Collect)</option>
          <option value="CR" ${p.openingIsDebit === false ? "selected" : ""}>Cr — Payable / Advance</option>
        </select>
      </label>
    </div>
    <label class="field" style="margin-top:8px">Address<input class="input" id="pm-addr" value="${escHtml(p.address)}" /></label>
    <div style="display:flex;justify-content:flex-end;gap:8px;margin-top:14px">
      <button class="btn" id="pm-cancel">Cancel</button>
      <button class="btn btn-primary" id="pm-save">Save Party</button>
    </div>
  `, 620);
  const gInp = modal.querySelector("#pm-gstin");
  const gMsg = modal.querySelector("#pm-gstin-msg");
  const sSel = modal.querySelector("#pm-state");
  gInp.oninput = () => {
    const val = gInp.value.toUpperCase();
    gInp.value = val;
    const chk = validateGstin(val);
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
    const next = [...gst.parties.filter((x) => x.id !== saved.id), saved];
    await saveGstShard(ctx, GST_DOC_ID_PARTIES, "GST Parties", "PTY", { v: 1, parties: next });
    ctx.toast("Party saved.", "ok");
    close();
    renderGstBilling(rootEl, ctx);
  };
}

function renderItemsTab(body, rootEl, ctx, gst) {
  const val = computeStockValuation(gst.items);
  const shown = lowStockOnly
    ? gst.items.filter((i) => i.type === "GOODS" && Number(i.currentStock) <= Number(i.lowStockThreshold || 5))
    : gst.items;
  body.innerHTML = `
    <div class="toolbar" style="margin-bottom:12px;flex-wrap:wrap;gap:8px">
      <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap">
        <span class="badge info">Stock Value: <b class="mono">${fmtInr(val.totalValue)}</b> (${val.goodsCount} Goods)</span>
        <button class="btn btn-sm ${lowStockOnly ? "btn-primary" : ""}" id="gst-low-stock-toggle">${lowStockOnly ? "Showing Low Stock" : `Low Stock Only (${val.lowStockCount})`}</button>
      </div>
      <button class="btn btn-primary btn-sm" id="gst-add-item">+ Add Item / Service</button>
    </div>
    ${shown.length === 0 ? `
      <div class="card empty-state">
        <div style="font-weight:700;margin-bottom:4px">${lowStockOnly ? "No low-stock items — all stocked goods are healthy!" : "No items or services yet"}</div>
        <div class="muted" style="margin-bottom:10px">${lowStockOnly ? "Toggle off Low Stock Only to view the complete catalog." : "Add HSN/SAC-coded services or stock-tracked goods to speed up billing."}</div>
        ${lowStockOnly ? `<button class="btn btn-sm" id="gst-clear-low">Show All Items</button>` : `<button class="btn btn-primary" id="gst-empty-item">+ Add Item / Service</button>`}
      </div>
    ` : `
      <div class="card" style="padding:0;overflow:auto;margin-bottom:14px">
        <table class="table compact">
          <thead><tr><th>Name</th><th>Type</th><th>HSN/SAC</th><th class="r">Sale Price</th><th class="r">GST %</th><th class="r">Stock</th><th>Actions</th></tr></thead>
          <tbody>
            ${shown.map((it) => {
              const low = it.type === "GOODS" && Number(it.currentStock) <= Number(it.lowStockThreshold || 5);
              return `<tr>
                <td><b>${escHtml(it.name)}</b></td>
                <td><span class="badge ${it.type === "GOODS" ? "info" : "ok"}">${escHtml(it.type)}</span></td>
                <td class="mono">${escHtml(it.hsnSac || "—")}</td>
                <td class="r mono">${fmtInr(it.salePrice)} <small class="muted">/ ${escHtml(it.unit)}</small></td>
                <td class="r mono">${it.gstRate}%</td>
                <td class="r mono">${it.type === "GOODS" ? `<b style="color:${low ? "#d97706" : "#059669"}">${it.currentStock} ${escHtml(it.unit)}</b>${low ? ` <span class="badge warn">LOW</span>` : ""}` : "—"}</td>
                <td style="white-space:nowrap">
                  ${it.type === "GOODS" ? `<button class="btn btn-sm" data-iadj="${it.id}">Stock ±</button>` : ""}
                  <button class="btn btn-sm" data-iedit="${it.id}">Edit</button>
                  <button class="btn btn-sm btn-danger" data-idel="${it.id}">Del</button>
                </td>
              </tr>`;
            }).join("")}
          </tbody>
        </table>
      </div>
    `}
    ${gst.stockMovements.length ? `
      <div class="card">
        <h4 style="margin:0 0 8px">Recent Stock Movements</h4>
        <table class="table compact">
          <thead><tr><th>Date</th><th>Item</th><th>Type</th><th>Ref</th><th class="r">Qty</th></tr></thead>
          <tbody>${gst.stockMovements.slice(0, 15).map((m) => `<tr><td class="mono">${escHtml(m.date)}</td><td>${escHtml(m.itemName)}</td><td>${escHtml(m.moveType)}</td><td class="mono">${escHtml(m.refDocNumber || m.note || "—")}</td><td class="r mono" style="color:${m.qtyDelta >= 0 ? "#059669" : "#dc2626"}"><b>${m.qtyDelta >= 0 ? "+" : ""}${m.qtyDelta}</b></td></tr>`).join("")}</tbody>
        </table>
      </div>
    ` : ""}
  `;
  body.querySelector("#gst-low-stock-toggle").onclick = () => { lowStockOnly = !lowStockOnly; renderItemsTab(body, rootEl, ctx, gst); };
  const cl = body.querySelector("#gst-clear-low"); if (cl) cl.onclick = () => { lowStockOnly = false; renderItemsTab(body, rootEl, ctx, gst); };
  const openAdd = () => openItemModal(rootEl, ctx, null);
  body.querySelector("#gst-add-item").onclick = openAdd;
  const ei = body.querySelector("#gst-empty-item"); if (ei) ei.onclick = openAdd;
  body.querySelectorAll("[data-iedit]").forEach((b) => { b.onclick = () => openItemModal(rootEl, ctx, gst.items.find((x) => x.id === b.dataset.iedit)); });
  body.querySelectorAll("[data-idel]").forEach((b) => {
    b.onclick = async () => {
      const it = gst.items.find((x) => x.id === b.dataset.idel);
      if (!it) return;
      const ok = await ctx.confirm({
        title: `Delete "${it.name || "Item"}"?`,
        message: "Removes this item from the catalog and stops stock alerts for it.",
        confirmLabel: "Delete Item",
        danger: true
      });
      if (!ok) return;
      await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items: gst.items.filter((x) => x.id !== it.id) });
      if (ctx.toastUndo) {
        ctx.toastUndo(`Deleted ${it.name || "item"}`, async () => {
          const cur = ctx.getGstState();
          await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items: [...cur.items.filter((x) => x.id !== it.id), it] });
          ctx.toast(`Restored ${it.name || "item"}`, "ok");
          renderGstBilling(rootEl, ctx);
        });
      } else {
        ctx.toast("Item removed.", "ok");
      }
      renderGstBilling(rootEl, ctx);
    };
  });
  body.querySelectorAll("[data-iadj]").forEach((b) => {
    b.onclick = () => {
      const it = gst.items.find((x) => x.id === b.dataset.iadj);
      if (!it) return;
      const { modal, close } = openModalShell(`Adjust Stock — ${it.name}`, `Current: ${it.currentStock} ${it.unit}`, `
        <div class="grid-2" style="gap:10px">
          <label class="field">Direction<select class="input" id="sa-dir"><option value="1">Stock In (+)</option><option value="-1">Stock Out (-)</option></select></label>
          <label class="field">Quantity<input class="input mono" type="number" step="any" id="sa-qty" /></label>
        </div>
        <label class="field" style="margin-top:8px">Note / Ref<input class="input" id="sa-note" /></label>
        <div style="display:flex;justify-content:flex-end;gap:8px;margin-top:12px"><button class="btn" id="sa-cancel">Cancel</button><button class="btn btn-primary" id="sa-save">Update Stock</button></div>
      `, 440);
      modal.querySelector("#sa-cancel").onclick = close;
      modal.querySelector("#sa-save").onclick = async () => {
        const mag = Number(modal.querySelector("#sa-qty").value) || 0;
        if (mag <= 0) { ctx.toast("Enter a positive quantity.", "err"); return; }
        const dir = Number(modal.querySelector("#sa-dir").value);
        const delta = round2(dir * mag);
        const items = gst.items.map((x) => (x.id === it.id ? { ...x, currentStock: round2((x.currentStock || 0) + delta), updatedAtMs: Date.now() } : x));
        const moves = [{ id: mkId("stk"), itemId: it.id, itemName: it.name, moveType: dir > 0 ? "PURCHASE_IN" : "ADJUSTMENT", qtyDelta: delta, refDocId: "", refDocNumber: "", date: new Date().toISOString().slice(0, 10), note: modal.querySelector("#sa-note").value.trim(), timestampMs: Date.now() }, ...(gst.stockMovements || [])];
        await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items });
        await saveGstShard(ctx, GST_DOC_ID_STOCK_LOG, "GST Stock Log", "STK", { v: 1, moves: moves.slice(0, 400) });
        ctx.toast("Stock updated.", "ok");
        close();
        renderGstBilling(rootEl, ctx);
      };
    };
  });
}

function openItemModal(rootEl, ctx, existing) {
  const gst = ctx.getGstState();
  const it = existing || { type: "SERVICE", name: "", hsnSac: "998519", unit: "Month", salePrice: 0, purchasePrice: 0, gstRate: 18, openingStock: 0, currentStock: 0, lowStockThreshold: 5 };
  const { modal, close } = openModalShell(existing ? "Edit Item / Service" : "Add Item / Service", "", `
    <div class="grid-3" style="gap:10px">
      <label class="field">Type<select class="input" id="im-type"><option value="SERVICE" ${it.type === "SERVICE" ? "selected" : ""}>Service</option><option value="GOODS" ${it.type === "GOODS" ? "selected" : ""}>Goods (Stocked)</option></select></label>
      <label class="field" style="grid-column:span 2">Name *<input class="input" id="im-name" value="${escHtml(it.name)}" /></label>
      <label class="field">HSN / SAC<input class="input mono" id="im-hsn" value="${escHtml(it.hsnSac)}" /></label>
      <label class="field">Unit<select class="input" id="im-unit">${COMMON_UNITS.map((u) => `<option value="${u}" ${it.unit === u ? "selected" : ""}>${u}</option>`).join("")}</select></label>
      <label class="field">GST %<select class="input mono" id="im-gst">${GST_SLABS.map((g) => `<option value="${g}" ${Number(it.gstRate) === g ? "selected" : ""}>${g}%</option>`).join("")}</select></label>
      <label class="field">Sale Price ₹<input class="input mono" type="number" step="any" id="im-sale" value="${it.salePrice || 0}" /></label>
      <label class="field">Purchase Price ₹<input class="input mono" type="number" step="any" id="im-pur" value="${it.purchasePrice || 0}" /></label>
      <label class="field">Opening Stock<input class="input mono" type="number" step="any" id="im-open" value="${it.openingStock || 0}" /></label>
    </div>
    <label class="field" style="margin-top:8px">Low Stock Alert Threshold<input class="input mono" type="number" step="any" id="im-low" value="${it.lowStockThreshold || 5}" style="max-width:200px" /></label>
    <div style="display:flex;justify-content:flex-end;gap:8px;margin-top:14px"><button class="btn" id="im-cancel">Cancel</button><button class="btn btn-primary" id="im-save">Save Item</button></div>
  `, 620);
  modal.querySelector("#im-cancel").onclick = close;
  modal.querySelector("#im-save").onclick = async () => {
    const name = modal.querySelector("#im-name").value.trim();
    if (!name) { ctx.toast("Item name is required.", "err"); return; }
    const opening = Number(modal.querySelector("#im-open").value) || 0;
    const saved = {
      ...it, id: existing?.id || mkId("itm"), type: modal.querySelector("#im-type").value,
      name, hsnSac: modal.querySelector("#im-hsn").value.trim(), unit: modal.querySelector("#im-unit").value,
      gstRate: Number(modal.querySelector("#im-gst").value) || 0, salePrice: Number(modal.querySelector("#im-sale").value) || 0,
      purchasePrice: Number(modal.querySelector("#im-pur").value) || 0, openingStock: opening,
      currentStock: existing ? it.currentStock : opening, lowStockThreshold: Number(modal.querySelector("#im-low").value) || 5,
      updatedAtMs: Date.now()
    };
    await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items: [...gst.items.filter((x) => x.id !== saved.id), saved] });
    ctx.toast("Item saved.", "ok");
    close();
    renderGstBilling(rootEl, ctx);
  };
}

function renderPaymentsTab(body, rootEl, ctx, gst) {
  body.innerHTML = `
    <div class="toolbar" style="margin-bottom:12px">
      <span class="muted">Incoming receipts automatically update linked invoice status (Partial → Paid) and Party Ledgers.</span>
      <button class="btn btn-primary btn-sm" id="gst-rec-pay">+ Record Payment</button>
    </div>
    ${gst.payments.length === 0 ? `
      <div class="card empty-state"><div style="font-weight:700;margin-bottom:4px">No payments recorded yet</div><button class="btn btn-primary" id="gst-empty-pay">+ Record Payment</button></div>
    ` : `
      <div class="card" style="padding:0;overflow:auto">
        <table class="table compact">
          <thead><tr><th>Date</th><th>Party</th><th>Direction</th><th>Mode / Ref</th><th>Invoice</th><th class="r">Amount</th><th></th></tr></thead>
          <tbody>
            ${gst.payments.map((p) => {
              const isIn = p.direction === "RECEIPT_IN";
              return `<tr>
                <td class="mono">${escHtml(p.paymentDate)}</td>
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
  body.querySelectorAll("[data-paydel]").forEach((b) => {
    b.onclick = async () => {
      const p = gst.payments.find((x) => x.id === b.dataset.paydel);
      if (!p) return;
      const ok = await ctx.confirm({
        title: "Delete Payment Entry?",
        message: `Remove ${fmtInr(p.amount || 0)} payment entry for ${p.partyName || "party"}?`,
        detail: p.docId ? "The linked invoice's paid balance will be updated automatically." : "",
        confirmLabel: "Delete Payment",
        danger: true
      });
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
      if (ctx.toastUndo) {
        ctx.toastUndo("Payment removed", async () => {
          const cur = ctx.getGstState();
          await saveGstShard(ctx, GST_DOC_ID_PAYMENTS, "GST Payments", "PAY", { v: 1, payments: [...cur.payments.filter((x) => x.id !== p.id), p] });
          if (p.docId && p.direction === "RECEIPT_IN") {
            const doc = cur.documents.find((d) => d.id === p.docId);
            if (doc) {
              const fy = doc.fyKey || financialYearKey(doc.issueDate);
              const nextDocs = cur.documents.filter((d) => (d.fyKey || financialYearKey(d.issueDate)) === fy).map((d) => {
                if (d.id !== doc.id) return d;
                const upd = { ...d, paidAmount: round2((d.paidAmount || 0) + (p.amount || 0)), updatedAtMs: Date.now() };
                return { ...upd, status: resolveDocStatus(upd) };
              });
              await saveGstShard(ctx, shardDocIdForFy(fy), `GST Docs ${fy}`, "DOC", { v: 1, docs: nextDocs });
            }
          }
          ctx.toast("Payment restored", "ok");
          renderGstBilling(rootEl, ctx);
        });
      } else {
        ctx.toast("Payment removed.", "ok");
      }
      renderGstBilling(rootEl, ctx);
    };
  });
}

function openPaymentModal(rootEl, ctx, prefillDoc) {
  const gst = ctx.getGstState();
  const due = prefillDoc ? Math.max(0, round2((prefillDoc.grandTotal || 0) - (prefillDoc.paidAmount || 0))) : 0;
  const { modal, close } = openModalShell("Record Payment", prefillDoc ? `Linked to ${prefillDoc.docNumber}` : "On-account or linked payment", `
    <div class="grid-2" style="gap:10px">
      <label class="field">Direction<select class="input" id="py-dir"><option value="RECEIPT_IN">Receipt In (Customer)</option><option value="PAYMENT_OUT">Payment Out (Vendor)</option></select></label>
      <label class="field">Party *<input class="input" id="py-party" list="py-parties" value="${escHtml(prefillDoc?.partyName || "")}" /><datalist id="py-parties">${gst.parties.map((p) => `<option value="${escHtml(p.name)}">`).join("")}</datalist></label>
      <label class="field">Amount ₹ *<input class="input mono" type="number" step="any" id="py-amt" value="${due > 0 ? due : ""}" /></label>
      <label class="field">Date<input class="input" type="date" id="py-date" value="${new Date().toISOString().slice(0, 10)}" /></label>
      <label class="field">Mode<select class="input" id="py-mode"><option value="BANK_NEFT">Bank / NEFT</option><option value="UPI">UPI</option><option value="CASH">Cash</option><option value="CHEQUE">Cheque</option></select></label>
      <label class="field">UTR / Reference No.<input class="input mono" id="py-ref" /></label>
    </div>
    <div style="display:flex;justify-content:flex-end;gap:8px;margin-top:14px"><button class="btn" id="py-cancel">Cancel</button><button class="btn btn-primary" id="py-save">Save Payment</button></div>
  `, 540);
  modal.querySelector("#py-cancel").onclick = close;
  modal.querySelector("#py-save").onclick = async () => {
    const amt = round2(Number(modal.querySelector("#py-amt").value) || 0);
    const partyName = modal.querySelector("#py-party").value.trim();
    const dir = modal.querySelector("#py-dir").value;
    if (amt <= 0 || !partyName) { ctx.toast("Enter party and positive amount.", "err"); return; }
    if (prefillDoc && dir === "RECEIPT_IN" && amt > due + 0.5) {
      const ok = await ctx.confirm({
        title: "Overpayment Warning",
        message: `You entered ${fmtInr(amt)}, which exceeds ${prefillDoc.docNumber}'s balance due (${fmtInr(due)}).`,
        detail: `The extra ${fmtInr(amt - due)} will remain as an advance credit on the party ledger.`,
        confirmLabel: "Record Anyway"
      });
      if (!ok) return;
    }
    const matchedParty = gst.parties.find((p) => p.name.toLowerCase() === partyName.toLowerCase());
    const pay = {
      id: mkId("pay"), partyId: prefillDoc?.partyId || matchedParty?.id || "", partyName,
      docId: prefillDoc?.id || "", docNumber: prefillDoc?.docNumber || "", firmId: prefillDoc?.firmId || ctx.firmId,
      direction: modal.querySelector("#py-dir").value, amount: amt, mode: modal.querySelector("#py-mode").value,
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
    ctx.toast("Payment recorded.", "ok");
    close();
    renderGstBilling(rootEl, ctx);
  };
}

function renderSummaryTab(body, rootEl, ctx, gst, firms) {
  if (!summaryFirmId || !firms.some((f) => f.id === summaryFirmId)) {
    const ctxMatch = firms.find((f) => f.id === ctx.firmId);
    summaryFirmId = ctxMatch?.id || firms[0]?.id || "";
  }
  const firm = firms.find((f) => f.id === summaryFirmId) || firms[0];
  const summary = buildMonthlySummary(gst.documents, summaryMonth, firm?.id || "");
  const fs = getFirmSettings(gst.settings, firm?.id, firm?.gstNumber);
  const shardPct = Math.min(100, Math.round(((gst.maxShardBytes || 0) / GST_MAX_SHARD_BYTES) * 100));

  body.innerHTML = `
    <div class="toolbar" style="margin-bottom:12px">
      <label class="field" style="flex-direction:row;align-items:center;gap:8px;margin:0">
        <span style="font-weight:700;white-space:nowrap">Active Firm</span>
        <select class="input" id="gs-firm" style="min-width:220px">
          ${firms.map((f) => `<option value="${f.id}" ${f.id === firm?.id ? "selected" : ""}>${escHtml(f.companyName)}</option>`).join("")}
        </select>
      </label>
      <span class="muted" style="font-size:12px">Monthly GSTR-1 summary, prefixes &amp; bank details are strictly scoped per firm.</span>
    </div>
    <div class="grid-2" style="gap:14px;align-items:start">
      <div class="card">
        <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;gap:8px;flex-wrap:wrap">
          <h4 style="margin:0">Monthly GST Output Summary</h4>
          <div style="display:flex;gap:8px">
            <input class="input" type="month" id="gs-month" value="${escHtml(summaryMonth)}" />
            <button class="btn btn-sm btn-primary" id="gs-csv">Export CSV</button>
          </div>
        </div>
        <div class="grid-4" style="gap:8px;margin-bottom:10px">
          <div><div class="muted" style="font-size:11px">Taxable</div><b class="mono">${fmtInr(summary.taxableTotal)}</b></div>
          <div><div class="muted" style="font-size:11px">CGST</div><b class="mono">${fmtInr(summary.cgstTotal)}</b></div>
          <div><div class="muted" style="font-size:11px">SGST</div><b class="mono">${fmtInr(summary.sgstTotal)}</b></div>
          <div><div class="muted" style="font-size:11px">IGST</div><b class="mono">${fmtInr(summary.igstTotal)}</b></div>
        </div>
        <div style="font-size:13px;font-weight:700;color:#059669;margin-bottom:10px">Total Output Tax: <span class="mono">${fmtInr(summary.totalTax)}</span> (${summary.invoiceCount} inv · ${summary.creditNoteCount} CN)</div>
        ${summary.hsnRows.length ? `
          <table class="table compact"><thead><tr><th>HSN/SAC</th><th class="r">GST%</th><th class="r">Taxable</th><th class="r">Tax</th></tr></thead>
          <tbody>${summary.hsnRows.map((r) => `<tr><td class="mono">${escHtml(r.hsnSac)}</td><td class="r mono">${r.gstRate}%</td><td class="r mono">${fmtInr(r.taxableValue)}</td><td class="r mono"><b>${fmtInr(r.totalTax)}</b></td></tr>`).join("")}</tbody></table>
        ` : `<div class="muted">No issued tax invoices for ${escHtml(firm?.companyName || "")} in ${escHtml(summaryMonth)}.</div>`}
      </div>

      <div class="card">
        <h4 style="margin:0 0 10px">Firm Prefixes, Bank & UPI (${escHtml(firm?.companyName || "")})</h4>
        <div class="grid-3" style="gap:8px;margin-bottom:8px">
          <label class="field">INV Prefix<input class="input mono" id="gs-invp" value="${escHtml(fs.invoicePrefix)}" /></label>
          <label class="field">QT Prefix<input class="input mono" id="gs-qtp" value="${escHtml(fs.quotationPrefix)}" /></label>
          <label class="field">BOS Prefix<input class="input mono" id="gs-bosp" value="${escHtml(fs.bosPrefix)}" /></label>
          <label class="field">CN Prefix<input class="input mono" id="gs-cnp" value="${escHtml(fs.creditNotePrefix || "CN")}" /></label>
          <label class="field">DC Prefix<input class="input mono" id="gs-dcp" value="${escHtml(fs.challanPrefix || "DC")}" /></label>
          <label class="field">Seller State<select class="input" id="gs-state">${INDIAN_STATES.map(([c, n]) => `<option value="${c}" ${fs.stateCode === c ? "selected" : ""}>${c} - ${n}</option>`).join("")}</select></label>
        </div>
        <div class="grid-2" style="gap:8px;margin-bottom:8px">
          <label class="field">Bank Name<input class="input" id="gs-bank" value="${escHtml(fs.bankName)}" /></label>
          <label class="field">UPI ID (prints Scan QR)<input class="input mono" id="gs-upi" value="${escHtml(fs.upiId)}" placeholder="business@upi" /></label>
          <label class="field">Account Number<input class="input mono" id="gs-ac" value="${escHtml(fs.bankAccountNumber)}" /></label>
          <label class="field">IFSC Code<input class="input mono" id="gs-ifsc" value="${escHtml(fs.bankIfsc)}" /></label>
        </div>
        <label class="field" style="margin-bottom:10px">Terms & Conditions<textarea class="input" id="gs-terms" rows="3">${escHtml(fs.terms)}</textarea></label>
        <button class="btn btn-primary" id="gs-save">Save Firm GST Settings</button>
      </div>
    </div>

    <div class="card" style="margin-top:14px;border-color:rgba(15,118,110,.35);background:rgba(15,118,110,.05)">
      <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:10px">
        <div>
          <h4 style="margin:0">Import from Free-GST-Billing-Software</h4>
          <div class="muted" style="font-size:12px">One-click non-destructive import for <span class="mono">freegstbill-backup-*.json</span>. Merges bank/terms, clients, suppliers, services/items, invoices, receipts &amp; invoice counter safely.</div>
        </div>
        <div style="display:flex;gap:8px">
          <input type="file" id="gs-freegst-file" accept=".json,application/json" style="display:none" />
          <button class="btn btn-primary btn-sm" id="gs-freegst-btn">Import Free-GST-Billing JSON</button>
        </div>
      </div>
    </div>

    <div class="card" style="margin-top:14px">
      <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:10px">
        <div>
          <h4 style="margin:0">Cloud Sync Health & JSON Backup</h4>
          <div class="muted mono" style="font-size:12px">Largest FY shard: ${Math.round((gst.maxShardBytes || 0) / 1024)} KB / ${Math.round(GST_MAX_SHARD_BYTES / 1024)} KB (${shardPct}%) · Total: ${Math.round((gst.totalCloudBytes || 0) / 1024)} KB</div>
        </div>
        <div style="display:flex;gap:8px">
          <input type="file" id="gs-import-file" accept=".json,application/json" style="display:none" />
          <button class="btn btn-sm" id="gs-import-json">Import JSON Backup</button>
          <button class="btn btn-sm" id="gs-export-json">Export JSON Backup</button>
        </div>
      </div>
    </div>
  `;

  body.querySelector("#gs-firm").onchange = (e) => { summaryFirmId = e.target.value; renderSummaryTab(body, rootEl, ctx, gst, firms); };
  body.querySelector("#gs-month").onchange = (e) => { summaryMonth = e.target.value; renderSummaryTab(body, rootEl, ctx, gst, firms); };
  body.querySelector("#gs-csv").onclick = () => {
    const firmDocs = gst.documents.filter((d) => !firm?.id || d.firmId === firm.id);
    downloadBlob(`CrewBook_GST_${firm?.shortCode || "ALL"}_${summaryMonth}.csv`, buildMonthlyGstCsv(summary, firmDocs), "text/csv");
    ctx.toast("GST Summary CSV downloaded.", "ok");
  };
  body.querySelector("#gs-save").onclick = async () => {
    const nextFs = {
      ...fs, firmId: firm.id,
      stateCode: body.querySelector("#gs-state").value,
      invoicePrefix: body.querySelector("#gs-invp").value.trim().toUpperCase() || "INV",
      quotationPrefix: body.querySelector("#gs-qtp").value.trim().toUpperCase() || "QT",
      bosPrefix: body.querySelector("#gs-bosp").value.trim().toUpperCase() || "BOS",
      creditNotePrefix: body.querySelector("#gs-cnp").value.trim().toUpperCase() || "CN",
      challanPrefix: body.querySelector("#gs-dcp").value.trim().toUpperCase() || "DC",
      bankName: body.querySelector("#gs-bank").value.trim(),
      bankAccountNumber: body.querySelector("#gs-ac").value.trim(),
      bankIfsc: body.querySelector("#gs-ifsc").value.trim().toUpperCase(),
      upiId: body.querySelector("#gs-upi").value.trim(),
      terms: body.querySelector("#gs-terms").value.trim()
    };
    const nextSettings = { ...gst.settings, byFirm: { ...(gst.settings.byFirm || {}), [firm.id]: nextFs }, updatedAtMs: Date.now() };
    await saveGstShard(ctx, GST_DOC_ID_SETTINGS, "GST Settings", "GST", { v: 1, ...nextSettings });
    ctx.toast(`GST settings saved for ${firm.companyName}.`, "ok");
    renderGstBilling(rootEl, ctx);
  };
  body.querySelector("#gs-export-json").onclick = () => {
    const backup = JSON.stringify({ app: "CrewBook GST Billing", version: "4.4", exportedAt: new Date().toISOString().slice(0, 10), settings: { v: 1, ...gst.settings }, parties: { v: 1, parties: gst.parties }, items: { v: 1, items: gst.items }, documents: { v: 1, docs: gst.documents }, payments: { v: 1, payments: gst.payments }, stockMovements: { v: 1, moves: gst.stockMovements } }, null, 2);
    downloadBlob(`CrewBook_GST_Backup_${new Date().toISOString().slice(0, 10)}.json`, backup, "application/json");
    ctx.toast("Backup JSON downloaded.", "ok");
  };
  const runFreeGstImport = async (parsed) => {
    const plan = buildFreeGstImportPlan(parsed, gst, firms, firm?.id || "");
    const lines = [
      `Target firm: ${plan.targetFirmName}${plan.exportedAt ? ` (exported ${plan.exportedAt.slice(0, 10)})` : ""}`,
      `Firms updated: ${plan.firmsUpdated} · Parties +${plan.partiesAdded} · Items +${plan.itemsAdded}`,
      `Invoices/Docs +${plan.docsAdded} · Receipts +${plan.paymentsAdded} · Duplicates skipped: ${plan.duplicatesSkipped}`,
      plan.nextInvoiceSeq > 1 ? `Next invoice counter: #${String(plan.nextInvoiceSeq).padStart(4, "0")}` : "",
      plan.sampleDocNumbers.length ? `Samples: ${plan.sampleDocNumbers.join(", ")}` : "",
      plan.warnings.length ? `Notes: ${plan.warnings.join(" ")}` : ""
    ].filter(Boolean).join(" | ");
    const ok = await ctx.confirm({
      title: `Import Free-GST-Billing Backup (v${plan.sourceVersion})?`,
      message: `Non-destructive merge: adds ${plan.docsAdded} doc(s), ${plan.partiesAdded} party(s), ${plan.itemsAdded} item(s), and ${plan.paymentsAdded} payment(s) without overwriting existing CrewBook data.`,
      detail: lines,
      confirmLabel: "Import All into CrewBook"
    });
    if (!ok) return;
    await saveGstShard(ctx, GST_DOC_ID_SETTINGS, "GST Settings", "GST", { v: 1, ...plan.mergedSettings });
    await saveGstShard(ctx, GST_DOC_ID_PARTIES, "GST Parties", "PTY", { v: 1, parties: plan.mergedParties });
    await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items: plan.mergedItems });
    await saveGstShard(ctx, GST_DOC_ID_PAYMENTS, "GST Payments", "PAY", { v: 1, payments: plan.mergedPayments });
    const byFy = {};
    for (const d of plan.mergedDocuments) {
      const fy = d.fyKey || financialYearKey(d.issueDate);
      (byFy[fy] = byFy[fy] || []).push(d);
    }
    const targetFys = plan.touchedFyKeys.length ? plan.touchedFyKeys : Object.keys(byFy);
    for (const fy of targetFys) {
      if (byFy[fy]) await saveGstShard(ctx, shardDocIdForFy(fy), `GST Docs ${fy}`, "DOC", { v: 1, docs: byFy[fy] });
    }
    ctx.toast(`Imported ${plan.docsAdded} invoice(s), ${plan.partiesAdded} party(s), ${plan.itemsAdded} item(s). Next INV #${plan.nextInvoiceSeq}.`, "ok");
    renderGstBilling(rootEl, ctx);
  };

  const fgInp = body.querySelector("#gs-freegst-file");
  body.querySelector("#gs-freegst-btn").onclick = () => fgInp.click();
  fgInp.onchange = async () => {
    const f = fgInp.files?.[0];
    if (!f) return;
    try {
      const parsed = JSON.parse(await f.text());
      await runFreeGstImport(parsed);
    } catch (err) {
      ctx.toast(err.message || "Invalid Free-GST-Billing JSON backup.", "err");
    } finally {
      fgInp.value = "";
    }
  };

  const fileInp = body.querySelector("#gs-import-file");
  body.querySelector("#gs-import-json").onclick = () => fileInp.click();
  fileInp.onchange = async () => {
    const f = fileInp.files?.[0];
    if (!f) return;
    try {
      const parsed = JSON.parse(await f.text());
      if (isFreeGstBackup(parsed)) {
        await runFreeGstImport(parsed);
        return;
      }
      const ok = await ctx.confirm({
        title: "Restore GST Backup JSON?",
        message: `Imports settings, ${parsed.parties?.parties?.length || 0} parties, ${parsed.items?.items?.length || 0} items, ${parsed.documents?.docs?.length || 0} documents, and ${parsed.payments?.payments?.length || 0} payments.`,
        detail: "Existing shards for included FYs will be replaced.",
        confirmLabel: "Restore Backup"
      });
      if (!ok) return;
      let count = 0;
      if (parsed.settings) { await saveGstShard(ctx, GST_DOC_ID_SETTINGS, "GST Settings", "GST", { v: 1, ...parsed.settings }); count++; }
      if (Array.isArray(parsed.parties?.parties)) { await saveGstShard(ctx, GST_DOC_ID_PARTIES, "GST Parties", "PTY", { v: 1, parties: parsed.parties.parties }); count++; }
      if (Array.isArray(parsed.items?.items)) { await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items: parsed.items.items }); count++; }
      if (Array.isArray(parsed.payments?.payments)) { await saveGstShard(ctx, GST_DOC_ID_PAYMENTS, "GST Payments", "PAY", { v: 1, payments: parsed.payments.payments }); count++; }
      if (Array.isArray(parsed.stockMovements?.moves)) { await saveGstShard(ctx, GST_DOC_ID_STOCK_LOG, "GST Stock Log", "STK", { v: 1, moves: parsed.stockMovements.moves.slice(0, 400) }); count++; }
      if (Array.isArray(parsed.documents?.docs)) {
        const byFy = {};
        for (const d of parsed.documents.docs) {
          const fy = d.fyKey || financialYearKey(d.issueDate);
          (byFy[fy] = byFy[fy] || []).push(d);
        }
        for (const [fy, docs] of Object.entries(byFy)) {
          await saveGstShard(ctx, shardDocIdForFy(fy), `GST Docs ${fy}`, "DOC", { v: 1, docs });
          count++;
        }
      }
      ctx.toast(`Restored ${count} GST cloud shard(s).`, "ok");
      renderGstBilling(rootEl, ctx);
    } catch (err) {
      ctx.toast(err.message || "Invalid GST backup JSON.", "err");
    } finally {
      fileInp.value = "";
    }
  };
}
