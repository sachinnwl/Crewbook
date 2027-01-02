// CrewBook v5.0 — Desktop Trader Operations (Purchase Orders, Purchase Bills, Debit Notes, Stock History)
import {
  GST_DOC_ID_ITEMS,
  GST_DOC_ID_STOCK_LOG,
  GST_DOC_ID_SETTINGS,
  GST_DOC_ID_PURCHASE_ORDERS,
  GST_DOC_ID_PURCHASES,
  GST_DOC_ID_DEBIT_NOTES,
  INDIAN_STATES,
  GST_SLABS,
  round2,
  fmtInr,
  escHtml,
  financialYearKey,
  formatDisplayDate,
  inferStateCode,
  getFirmSettings,
  computePurchaseTotals,
  computeDebitNoteTotals,
  peekNextSeriesNumber,
  nextSeriesNumber,
  purchaseStockEffect,
  debitNoteStockEffect,
  mapDelta
} from "./gst-engine.js";

function mkId(prefix) {
  return `${prefix}_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`;
}

async function applyStockMapDelta(ctx, gst, saveGstShard, deltaMap, refMeta) {
  const keys = Object.keys(deltaMap || {});
  if (!keys.length) return;
  const items = (gst.items || []).map((x) => ({ ...x }));
  const moves = [...(gst.stockMovements || [])];
  const today = new Date().toISOString().slice(0, 10);
  const now = Date.now();
  let changed = false;
  for (const [itemId, delta] of Object.entries(deltaMap)) {
    const idx = items.findIndex((i) => i.id === itemId);
    if (idx < 0) continue;
    items[idx].currentStock = round2((Number(items[idx].currentStock) || 0) + delta);
    items[idx].updatedAtMs = now;
    changed = true;
    moves.unshift({
      id: mkId("stk"),
      firmId: refMeta.firmId || "",
      itemId,
      itemName: items[idx].name,
      moveType: refMeta.moveType || (delta >= 0 ? "PURCHASE_IN" : "DEBIT_RETURN"),
      qtyDelta: delta,
      refDocId: refMeta.refDocId || "",
      refDocNumber: refMeta.refDocNumber || "",
      reason: refMeta.reason || "",
      date: today,
      note: refMeta.note || "",
      timestampMs: now
    });
  }
  if (changed) {
    await saveGstShard(ctx, GST_DOC_ID_ITEMS, "GST Items", "ITM", { v: 1, items });
    await saveGstShard(ctx, GST_DOC_ID_STOCK_LOG, "GST Stock Log", "STK", { v: 1, moves: moves.slice(0, 500) });
  }
}

export function openItemHistoryModal(item, gst, dFmt, openModalShell) {
  const moves = (gst.stockMovements || []).filter((m) => m.itemId === item.id);
  openModalShell(
    `${item.name} — Stock History`,
    `Current: ${item.currentStock} ${item.unit || ""}${item.sku ? ` · SKU: ${item.sku}` : ""}${item.barcode ? ` · Barcode: ${item.barcode}` : ""}`,
    `<div style="max-height:380px;overflow:auto">
      <table class="table compact">
        <thead><tr><th>Date</th><th>Type</th><th>Ref</th><th>Reason / Note</th><th class="r">Delta</th></tr></thead>
        <tbody>
          ${moves.length ? moves.map((m) => `<tr>
            <td class="mono" style="white-space:nowrap">${escHtml(formatDisplayDate(m.date, dFmt))}</td>
            <td><span class="badge ${m.qtyDelta >= 0 ? "ok" : "danger"}">${escHtml(m.moveType)}</span></td>
            <td class="mono">${escHtml(m.refDocNumber || "—")}</td>
            <td>${escHtml([m.reason, m.note].filter(Boolean).join(" · ") || "—")}</td>
            <td class="r mono" style="color:${m.qtyDelta >= 0 ? "#059669" : "#dc2626"}"><b>${m.qtyDelta >= 0 ? "+" : ""}${m.qtyDelta}</b></td>
          </tr>`).join("") : `<tr><td colspan="5" class="muted">No stock movements recorded for this item yet.</td></tr>`}
        </tbody>
      </table>
    </div>`,
    720
  );
}

export function renderPurchasesPanel(host, rootEl, ctx, gst, firms, activeFirm, fs, helpers) {
  const { saveGstShard, openModalShell, rerenderAll, dFmt } = helpers;
  const pos = (gst.purchaseOrders || []).filter((p) => !activeFirm || p.firmId === activeFirm.id);
  const bills = (gst.purchases || []).filter((b) => !activeFirm || b.firmId === activeFirm.id);

  host.innerHTML = `
    <div class="toolbar" style="margin-bottom:12px;flex-wrap:wrap;gap:8px">
      <span class="muted" style="font-size:12px">Purchase Orders create no stock change until converted into a Purchase Bill. Purchase Bills automatically add stock &amp; supplier payable.</span>
      <div style="display:flex;gap:8px;flex-wrap:wrap">
        <button class="btn btn-sm" id="trd-new-po">+ New Purchase Order</button>
        <button class="btn btn-primary btn-sm" id="trd-new-bill">+ Record Purchase Bill</button>
      </div>
    </div>

    <div class="card" style="padding:0;overflow:auto;margin-bottom:14px">
      <div style="padding:10px 14px;border-bottom:1px solid var(--border);display:flex;justify-content:space-between;align-items:center">
        <b>Purchase Orders (${pos.length})</b>
      </div>
      ${pos.length === 0 ? `<div class="empty-state" style="padding:20px">No purchase orders yet for ${escHtml(activeFirm?.companyName || "this firm")}.</div>` : `
        <table class="table compact">
          <thead><tr><th>Date</th><th>PO No.</th><th>Supplier</th><th class="r">Total</th><th>Status</th><th>Actions</th></tr></thead>
          <tbody>
            ${pos.map((po) => `<tr>
              <td class="mono">${escHtml(formatDisplayDate(po.issueDate, dFmt))}</td>
              <td class="mono"><b>${escHtml(po.poNumber || "PO")}</b></td>
              <td><b>${escHtml(po.vendorName || "—")}</b></td>
              <td class="r mono"><b>${fmtInr(po.grandTotal)}</b></td>
              <td><span class="badge ${po.status === "RECEIVED" ? "ok" : po.status === "CANCELLED" ? "danger" : "info"}">${escHtml(po.status || "OPEN")}</span></td>
              <td style="white-space:nowrap">
                ${po.status !== "RECEIVED" ? `<button class="btn btn-sm btn-primary" data-po2bill="${po.id}">→ Bill</button>` : ""}
                <button class="btn btn-sm" data-poedit="${po.id}">Edit</button>
                <button class="btn btn-sm btn-danger" data-podel="${po.id}">Del</button>
              </td>
            </tr>`).join("")}
          </tbody>
        </table>
      `}
    </div>

    <div class="card" style="padding:0;overflow:auto">
      <div style="padding:10px 14px;border-bottom:1px solid var(--border);display:flex;justify-content:space-between;align-items:center">
        <b>Purchase Bills (${bills.length})</b>
        <span class="muted mono" style="font-size:11.5px">Total: ${fmtInr(bills.reduce((s, b) => s + (Number(b.grandTotal) || 0), 0))}</span>
      </div>
      ${bills.length === 0 ? `<div class="empty-state" style="padding:20px">No purchase bills yet. Record incoming material to auto-increment inventory.</div>` : `
        <table class="table compact">
          <thead><tr><th>Date</th><th>Bill No.</th><th>Vendor Inv</th><th>Supplier</th><th class="r">Total</th><th class="r">Paid</th><th>Actions</th></tr></thead>
          <tbody>
            ${bills.map((b) => `<tr>
              <td class="mono">${escHtml(formatDisplayDate(b.billDate, dFmt))}</td>
              <td class="mono"><b>${escHtml(b.billNumber || "PUR")}</b></td>
              <td class="mono muted">${escHtml(b.vendorInvoiceNo || "—")}</td>
              <td><b>${escHtml(b.vendorName || "—")}</b></td>
              <td class="r mono"><b>${fmtInr(b.grandTotal)}</b></td>
              <td class="r mono">${fmtInr(b.paidAmount || 0)}</td>
              <td style="white-space:nowrap">
                <button class="btn btn-sm" data-biledit="${b.id}">Edit</button>
                <button class="btn btn-sm btn-danger" data-bildel="${b.id}">Del</button>
              </td>
            </tr>`).join("")}
          </tbody>
        </table>
      `}
    </div>
  `;

  host.querySelector("#trd-new-po").onclick = () => openTraderEntryModal("PO", rootEl, ctx, gst, firms, activeFirm, fs, null, { saveGstShard, openModalShell, rerenderAll });
  host.querySelector("#trd-new-bill").onclick = () => openTraderEntryModal("BILL", rootEl, ctx, gst, firms, activeFirm, fs, null, { saveGstShard, openModalShell, rerenderAll });

  host.querySelectorAll("[data-poedit]").forEach((b) => {
    b.onclick = () => openTraderEntryModal("PO", rootEl, ctx, gst, firms, activeFirm, fs, gst.purchaseOrders.find((x) => x.id === b.dataset.poedit), { saveGstShard, openModalShell, rerenderAll });
  });
  host.querySelectorAll("[data-po2bill]").forEach((b) => {
    b.onclick = () => {
      const po = gst.purchaseOrders.find((x) => x.id === b.dataset.po2bill);
      if (!po) return;
      openTraderEntryModal("BILL", rootEl, ctx, gst, firms, activeFirm, fs, {
        ...po,
        id: "",
        billNumber: "",
        linkedPoId: po.id,
        billDate: new Date().toISOString().slice(0, 10)
      }, { saveGstShard, openModalShell, rerenderAll, markPoId: po.id });
    };
  });
  host.querySelectorAll("[data-podel]").forEach((b) => {
    b.onclick = async () => {
      const po = gst.purchaseOrders.find((x) => x.id === b.dataset.podel);
      if (!po) return;
      const ok = await ctx.confirm({ title: `Delete PO ${po.poNumber}?`, message: "Removes this purchase order (no stock impact).", confirmLabel: "Delete PO", danger: true });
      if (!ok) return;
      await saveGstShard(ctx, GST_DOC_ID_PURCHASE_ORDERS, "GST Purchase Orders", "PO", { v: 1, orders: gst.purchaseOrders.filter((x) => x.id !== po.id) });
      ctx.toast("Purchase order deleted.", "ok");
      rerenderAll();
    };
  });
  host.querySelectorAll("[data-biledit]").forEach((b) => {
    b.onclick = () => openTraderEntryModal("BILL", rootEl, ctx, gst, firms, activeFirm, fs, gst.purchases.find((x) => x.id === b.dataset.biledit), { saveGstShard, openModalShell, rerenderAll });
  });
  host.querySelectorAll("[data-bildel]").forEach((b) => {
    b.onclick = async () => {
      const bill = gst.purchases.find((x) => x.id === b.dataset.bildel);
      if (!bill) return;
      const ok = await ctx.confirm({ title: `Delete Purchase Bill ${bill.billNumber}?`, message: "Stock added by this bill will be reversed automatically.", confirmLabel: "Delete Bill", danger: true });
      if (!ok) return;
      await saveGstShard(ctx, GST_DOC_ID_PURCHASES, "GST Purchases", "PUR", { v: 1, bills: gst.purchases.filter((x) => x.id !== bill.id) });
      const prevEff = (bill.stockApplied && Object.keys(bill.stockApplied).length) ? bill.stockApplied : purchaseStockEffect(bill.lines);
      const delta = mapDelta(prevEff, {});
      if (Object.keys(delta).length) {
        await applyStockMapDelta(ctx, gst, saveGstShard, delta, { firmId: bill.firmId, moveType: "ADJUSTMENT", refDocId: bill.id, refDocNumber: `${bill.billNumber} (Del)`, reason: "Purchase Deleted" });
      }
      ctx.toast("Purchase bill deleted & stock reversed.", "ok");
      rerenderAll();
    };
  });
}

export function renderDebitNotesPanel(host, rootEl, ctx, gst, firms, activeFirm, fs, helpers) {
  const { saveGstShard, openModalShell, rerenderAll, dFmt } = helpers;
  const list = (gst.debitNotes || []).filter((d) => !activeFirm || d.firmId === activeFirm.id);

  host.innerHTML = `
    <div class="toolbar" style="margin-bottom:12px;flex-wrap:wrap;gap:8px">
      <span class="muted" style="font-size:12px">Supplier Debit Notes record returns to vendors and automatically deduct Goods stock.</span>
      <button class="btn btn-primary btn-sm" id="trd-new-dn">+ New Debit Note</button>
    </div>
    ${list.length === 0 ? `<div class="card empty-state">No supplier debit notes recorded yet for ${escHtml(activeFirm?.companyName || "this firm")}.</div>` : `
      <div class="card" style="padding:0;overflow:auto">
        <table class="table compact">
          <thead><tr><th>Date</th><th>DN No.</th><th>Supplier</th><th>Ref Bill</th><th class="r">Total</th><th>Actions</th></tr></thead>
          <tbody>
            ${list.map((dn) => `<tr>
              <td class="mono">${escHtml(formatDisplayDate(dn.issueDate, dFmt))}</td>
              <td class="mono"><b>${escHtml(dn.noteNumber || "DN")}</b></td>
              <td><b>${escHtml(dn.vendorName || "—")}</b></td>
              <td class="mono muted">${escHtml(dn.linkedBillNumber || "—")}</td>
              <td class="r mono"><b>${fmtInr(dn.grandTotal)}</b></td>
              <td style="white-space:nowrap">
                <button class="btn btn-sm" data-dnedit="${dn.id}">Edit</button>
                <button class="btn btn-sm btn-danger" data-dndel="${dn.id}">Del</button>
              </td>
            </tr>`).join("")}
          </tbody>
        </table>
      </div>
    `}
  `;
  host.querySelector("#trd-new-dn").onclick = () => openTraderEntryModal("DN", rootEl, ctx, gst, firms, activeFirm, fs, null, { saveGstShard, openModalShell, rerenderAll });
  host.querySelectorAll("[data-dnedit]").forEach((b) => {
    b.onclick = () => openTraderEntryModal("DN", rootEl, ctx, gst, firms, activeFirm, fs, gst.debitNotes.find((x) => x.id === b.dataset.dnedit), { saveGstShard, openModalShell, rerenderAll });
  });
  host.querySelectorAll("[data-dndel]").forEach((b) => {
    b.onclick = async () => {
      const dn = gst.debitNotes.find((x) => x.id === b.dataset.dndel);
      if (!dn) return;
      const ok = await ctx.confirm({ title: `Delete Debit Note ${dn.noteNumber}?`, message: "Stock deducted by this return will be restored automatically.", confirmLabel: "Delete Note", danger: true });
      if (!ok) return;
      await saveGstShard(ctx, GST_DOC_ID_DEBIT_NOTES, "GST Debit Notes", "DN", { v: 1, notes: gst.debitNotes.filter((x) => x.id !== dn.id) });
      const prevEff = (dn.stockApplied && Object.keys(dn.stockApplied).length) ? dn.stockApplied : debitNoteStockEffect(dn.lines);
      const delta = mapDelta(prevEff, {});
      if (Object.keys(delta).length) {
        await applyStockMapDelta(ctx, gst, saveGstShard, delta, { firmId: dn.firmId, moveType: "ADJUSTMENT", refDocId: dn.id, refDocNumber: `${dn.noteNumber} (Del)`, reason: "Debit Note Deleted" });
      }
      ctx.toast("Debit note deleted & stock restored.", "ok");
      rerenderAll();
    };
  });
}

export function openTraderEntryModal(mode, rootEl, ctx, gst, firms, activeFirm, fs, initial, helpers) {
  const { saveGstShard, openModalShell, rerenderAll, markPoId } = helpers;
  const today = new Date().toISOString().slice(0, 10);
  const fyNow = financialYearKey(initial?.billDate || initial?.issueDate || today);
  const firmState = inferStateCode(activeFirm?.gstNumber, fs?.stateCode || "27");
  const titleMap = { PO: "Purchase Order", BILL: "Purchase Bill (Adds Stock)", DN: "Debit Note (Supplier Return)" };
  const autoNo = mode === "PO"
    ? (initial?.poNumber || peekNextSeriesNumber(fs, "PO", "PO", fyNow))
    : mode === "DN"
      ? (initial?.noteNumber || peekNextSeriesNumber(fs, "DN", "DN", fyNow))
      : (initial?.billNumber || `PUR/${fyNow}/${String((gst.purchases || []).length + 1).padStart(4, "0")}`);

  const working = {
    id: initial?.id || "",
    number: autoNo,
    date: initial?.billDate || initial?.issueDate || today,
    vendorId: initial?.vendorId || "",
    vendorName: initial?.vendorName || "",
    vendorGstin: initial?.vendorGstin || "",
    vendorStateCode: initial?.vendorStateCode || firmState,
    vendorInvoiceNo: initial?.vendorInvoiceNo || "",
    linkedBillNumber: initial?.linkedBillNumber || "",
    linkedPoId: initial?.linkedPoId || markPoId || "",
    notes: initial?.notes || "",
    paidAmount: Number(initial?.paidAmount) || 0,
    status: initial?.status || (mode === "PO" ? "OPEN" : "RECORDED"),
    lines: (initial?.lines && initial.lines.length)
      ? initial.lines.map((l) => ({ ...l }))
      : [{ itemId: "", name: "", itemType: "GOODS", hsnSac: "", quantity: 1, freeQty: 0, unit: "Nos", unitFactor: 1, rate: 0, discountPct: 0, gstRate: 18, isDeliveryCharge: false }]
  };

  const { modal, close } = openModalShell(
    `${working.id ? "Edit" : "New"} ${titleMap[mode]}`,
    activeFirm?.companyName || "",
    `<div id="trd-modal-body"></div>`,
    880
  );

  const renderForm = () => {
    const calc = mode === "DN"
      ? computeDebitNoteTotals({ ...working, firmStateCode: firmState })
      : computePurchaseTotals({ ...working, firmStateCode: firmState });
    const firmParties = (gst.parties || []).filter((p) => !activeFirm || p.firmId === activeFirm.id);
    const firmItems = (gst.items || []).filter((i) => !activeFirm || i.firmId === activeFirm.id);
    const vendors = firmParties.filter((p) => p.type === "VENDOR");
    const host = modal.querySelector("#trd-modal-body");
    host.innerHTML = `
      <div class="grid-3" style="gap:8px;margin-bottom:8px">
        <label class="field">${mode === "PO" ? "PO Number" : mode === "DN" ? "DN Number" : "Bill Number"}
          <input class="input mono" id="tm-no" value="${escHtml(working.number)}" />
        </label>
        <label class="field">Date<input class="input" type="date" id="tm-date" value="${escHtml(working.date)}" /></label>
        <label class="field">${mode === "BILL" ? "Supplier Inv No." : mode === "DN" ? "Ref Bill No." : "Status"}
          ${mode === "PO"
            ? `<select class="input" id="tm-status">${["OPEN", "SENT", "RECEIVED", "CANCELLED"].map((s) => `<option value="${s}" ${working.status === s ? "selected" : ""}>${s}</option>`).join("")}</select>`
            : `<input class="input mono" id="tm-ref" value="${escHtml(mode === "BILL" ? working.vendorInvoiceNo : working.linkedBillNumber)}" placeholder="Optional" />`}
        </label>
      </div>
      <div class="grid-3" style="gap:8px;margin-bottom:10px">
        <label class="field">Saved Supplier
          <select class="input" id="tm-vpick">
            <option value="">— Pick Supplier —</option>
            ${(vendors.length ? vendors : firmParties).map((p) => `<option value="${p.id}" ${working.vendorId === p.id ? "selected" : ""}>${escHtml(p.name)}</option>`).join("")}
          </select>
        </label>
        <label class="field">Supplier Name *<input class="input" id="tm-vname" value="${escHtml(working.vendorName)}" /></label>
        <label class="field">Supplier State
          <select class="input" id="tm-vstate">${INDIAN_STATES.map(([c, n]) => `<option value="${c}" ${working.vendorStateCode === c ? "selected" : ""}>${c} - ${n}</option>`).join("")}</select>
        </label>
      </div>

      <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap;margin-bottom:8px">
        <div style="display:flex;gap:6px;align-items:center;flex-wrap:wrap">
          <input class="input" id="tm-barcode" placeholder="Scan Barcode / SKU…" style="width:170px;padding:4px 8px;font-size:12px" />
          <select class="input" id="tm-cat" style="width:auto;padding:4px 8px;font-size:12px">
            <option value="">+ From Catalog…</option>
            ${firmItems.map((i) => `<option value="${i.id}">${escHtml(i.name)} (${fmtInr(i.purchasePrice || i.salePrice)})</option>`).join("")}
          </select>
        </div>
        <div style="display:flex;gap:6px">
          ${mode === "BILL" ? `<button type="button" class="btn btn-sm" id="tm-add-deliv">+ Delivery Charge (996812)</button>` : ""}
          <button type="button" class="btn btn-sm btn-primary" id="tm-add-line">+ Line</button>
        </div>
      </div>

      <div style="max-height:280px;overflow:auto;border:1px solid var(--border);border-radius:8px;padding:8px">
        ${working.lines.map((l, i) => `
          <div class="fg-line-card" style="padding:8px;margin-bottom:6px">
            <div style="display:flex;gap:6px;align-items:center;margin-bottom:6px">
              <input class="input" data-tlf="name" data-tli="${i}" value="${escHtml(l.name)}" placeholder="Item / Material name *" style="flex:1;font-weight:600" />
              <span class="mono" style="font-size:12px;font-weight:700">${fmtInr(calc.lines[i]?.lineTotal || 0)}</span>
              ${working.lines.length > 1 ? `<button type="button" class="btn btn-sm btn-danger" data-tlrm="${i}">×</button>` : ""}
            </div>
            <div style="display:grid;grid-template-columns:repeat(6,1fr);gap:6px">
              <label class="field" style="font-size:10px">HSN/SAC<input class="input mono" data-tlf="hsnSac" data-tli="${i}" value="${escHtml(l.hsnSac || "")}" /></label>
              <label class="field" style="font-size:10px">Qty<input class="input mono" type="number" step="any" data-tlf="quantity" data-tli="${i}" value="${l.quantity}" /></label>
              <label class="field" style="font-size:10px">Free Qty<input class="input mono" type="number" step="any" data-tlf="freeQty" data-tli="${i}" value="${l.freeQty || 0}" /></label>
              <label class="field" style="font-size:10px">Rate ₹<input class="input mono" type="number" step="any" data-tlf="rate" data-tli="${i}" value="${l.rate}" /></label>
              <label class="field" style="font-size:10px">Disc %<input class="input mono" type="number" step="any" data-tlf="discountPct" data-tli="${i}" value="${l.discountPct || 0}" /></label>
              <label class="field" style="font-size:10px">GST %<select class="input mono" data-tlf="gstRate" data-tli="${i}">${GST_SLABS.map((g) => `<option value="${g}" ${Number(l.gstRate) === g ? "selected" : ""}>${g}%</option>`).join("")}</select></label>
            </div>
          </div>
        `).join("")}
      </div>

      <div style="display:flex;justify-content:space-between;align-items:center;margin-top:10px;flex-wrap:wrap;gap:10px">
        <div class="muted" style="font-size:12px">
          Taxable: <b class="mono">${fmtInr(calc.taxableTotal)}</b> · Tax: <b class="mono">${fmtInr(calc.cgstTotal + calc.sgstTotal + calc.utgstTotal + calc.igstTotal)}</b>
        </div>
        <div style="font-size:15px">Total: <b class="mono">${fmtInr(calc.grandTotal)}</b></div>
      </div>

      <div style="display:flex;justify-content:flex-end;gap:8px;margin-top:12px">
        <button type="button" class="btn" id="tm-cancel">Cancel</button>
        <button type="button" class="btn btn-primary" id="tm-save">Save ${escHtml(mode === "PO" ? "PO" : mode === "DN" ? "Debit Note" : "Purchase Bill")}</button>
      </div>
    `;

    host.querySelector("#tm-no").oninput = (e) => { working.number = e.target.value; };
    host.querySelector("#tm-date").onchange = (e) => { working.date = e.target.value; };
    const stEl = host.querySelector("#tm-status"); if (stEl) stEl.onchange = (e) => { working.status = e.target.value; };
    const rfEl = host.querySelector("#tm-ref"); if (rfEl) rfEl.oninput = (e) => { if (mode === "BILL") working.vendorInvoiceNo = e.target.value; else working.linkedBillNumber = e.target.value; };
    host.querySelector("#tm-vname").oninput = (e) => { working.vendorName = e.target.value; };
    host.querySelector("#tm-vstate").onchange = (e) => { working.vendorStateCode = e.target.value; renderForm(); };
    host.querySelector("#tm-vpick").onchange = (e) => {
      const p = firmParties.find((x) => x.id === e.target.value);
      if (!p) return;
      working.vendorId = p.id; working.vendorName = p.name; working.vendorGstin = p.gstin || "";
      working.vendorStateCode = inferStateCode(p.gstin, p.stateCode || firmState);
      renderForm();
    };
    host.querySelector("#tm-barcode").onkeydown = (e) => {
      if (e.key !== "Enter") return;
      e.preventDefault();
      const q = e.target.value.trim().toLowerCase();
      const it = firmItems.find((x) => String(x.barcode || "").toLowerCase() === q || String(x.sku || "").toLowerCase() === q);
      if (!it) { ctx.toast(`No item matches "${q}".`, "warn"); return; }
      working.lines.push({ itemId: it.id, name: it.name, itemType: it.type, hsnSac: it.hsnSac || "", quantity: 1, freeQty: 0, unit: it.unit || "Nos", unitFactor: 1, rate: it.purchasePrice || it.salePrice || 0, discountPct: 0, gstRate: Number(it.gstRate) || 0, isDeliveryCharge: false });
      renderForm();
    };
    host.querySelector("#tm-cat").onchange = (e) => {
      const it = firmItems.find((x) => x.id === e.target.value);
      if (!it) return;
      working.lines.push({ itemId: it.id, name: it.name, itemType: it.type, hsnSac: it.hsnSac || "", quantity: 1, freeQty: 0, unit: it.unit || "Nos", unitFactor: 1, rate: it.purchasePrice || it.salePrice || 0, discountPct: 0, gstRate: Number(it.gstRate) || 0, isDeliveryCharge: false });
      renderForm();
    };
    const delivBtn = host.querySelector("#tm-add-deliv");
    if (delivBtn) delivBtn.onclick = () => {
      working.lines.push({ itemId: "", name: "Delivery / Freight Charges", itemType: "SERVICE", hsnSac: "996812", quantity: 1, freeQty: 0, unit: "Lot", unitFactor: 1, rate: 0, discountPct: 0, gstRate: 18, isDeliveryCharge: true });
      renderForm();
    };
    host.querySelector("#tm-add-line").onclick = () => {
      working.lines.push({ itemId: "", name: "", itemType: "GOODS", hsnSac: "", quantity: 1, freeQty: 0, unit: "Nos", unitFactor: 1, rate: 0, discountPct: 0, gstRate: 18, isDeliveryCharge: false });
      renderForm();
    };
    host.querySelectorAll("[data-tlf]").forEach((inp) => {
      const fn = () => {
        const idx = Number(inp.dataset.tli);
        const f = inp.dataset.tlf;
        working.lines[idx][f] = ["quantity", "freeQty", "rate", "discountPct", "gstRate"].includes(f) ? (Number(inp.value) || 0) : inp.value;
      };
      inp.oninput = fn;
      if (inp.tagName === "SELECT") inp.onchange = () => { fn(); renderForm(); };
    });
    host.querySelectorAll("[data-tlrm]").forEach((btn) => {
      btn.onclick = () => { working.lines.splice(Number(btn.dataset.tlrm), 1); renderForm(); };
    });
    host.querySelector("#tm-cancel").onclick = close;
    host.querySelector("#tm-save").onclick = async () => {
      if (!working.vendorName.trim()) { ctx.toast("Supplier name is required.", "err"); return; }
      const validLines = working.lines.filter((l) => l.name.trim());
      if (!validLines.length) { ctx.toast("Add at least one line item.", "err"); return; }
      const now = Date.now();
      const fy = financialYearKey(working.date);
      const id = working.id || mkId(mode === "PO" ? "po" : mode === "DN" ? "dn" : "pur");

      if (mode === "PO") {
        let num = working.number.trim();
        if (!working.id && num === autoNo) {
          const next = nextSeriesNumber(fs, "PO", "PO", fy);
          num = next.number;
          await saveGstShard(ctx, GST_DOC_ID_SETTINGS, "GST Settings", "GST", { v: 1, ...gst.settings, byFirm: { ...(gst.settings.byFirm || {}), [activeFirm.id]: next.firmSettings }, updatedAtMs: now });
        }
        const computed = computePurchaseTotals({ id, poNumber: num, firmId: activeFirm.id, firmStateCode: firmState, vendorId: working.vendorId, vendorName: working.vendorName, vendorGstin: working.vendorGstin, vendorStateCode: working.vendorStateCode, issueDate: working.date, status: working.status, lines: validLines, updatedAtMs: now });
        await saveGstShard(ctx, GST_DOC_ID_PURCHASE_ORDERS, "GST Purchase Orders", "PO", { v: 1, orders: [...(gst.purchaseOrders || []).filter((x) => x.id !== id), computed] });
      } else if (mode === "BILL") {
        const prev = (gst.purchases || []).find((x) => x.id === id) || null;
        const prevEff = prev ? ((prev.stockApplied && Object.keys(prev.stockApplied).length) ? prev.stockApplied : purchaseStockEffect(prev.lines)) : {};
        const nextEff = purchaseStockEffect(validLines);
        const computed = computePurchaseTotals({ id, billNumber: working.number.trim() || autoNo, vendorInvoiceNo: working.vendorInvoiceNo, linkedPoId: working.linkedPoId, firmId: activeFirm.id, firmStateCode: firmState, vendorId: working.vendorId, vendorName: working.vendorName, vendorGstin: working.vendorGstin, vendorStateCode: working.vendorStateCode, billDate: working.date, paidAmount: working.paidAmount, status: "RECORDED", lines: validLines, stockApplied: nextEff, updatedAtMs: now });
        await saveGstShard(ctx, GST_DOC_ID_PURCHASES, "GST Purchases", "PUR", { v: 1, bills: [...(gst.purchases || []).filter((x) => x.id !== id), computed] });
        if (working.linkedPoId) {
          const nextPos = (gst.purchaseOrders || []).map((p) => p.id === working.linkedPoId ? { ...p, status: "RECEIVED", updatedAtMs: now } : p);
          await saveGstShard(ctx, GST_DOC_ID_PURCHASE_ORDERS, "GST Purchase Orders", "PO", { v: 1, orders: nextPos });
        }
        const delta = mapDelta(prevEff, nextEff);
        if (Object.keys(delta).length) {
          await applyStockMapDelta(ctx, gst, saveGstShard, delta, { firmId: activeFirm.id, moveType: "PURCHASE_IN", refDocId: id, refDocNumber: computed.billNumber, reason: "Purchase Bill" });
        }
      } else {
        let num = working.number.trim();
        if (!working.id && num === autoNo) {
          const next = nextSeriesNumber(fs, "DN", "DN", fy);
          num = next.number;
          await saveGstShard(ctx, GST_DOC_ID_SETTINGS, "GST Settings", "GST", { v: 1, ...gst.settings, byFirm: { ...(gst.settings.byFirm || {}), [activeFirm.id]: next.firmSettings }, updatedAtMs: now });
        }
        const prev = (gst.debitNotes || []).find((x) => x.id === id) || null;
        const prevEff = prev ? ((prev.stockApplied && Object.keys(prev.stockApplied).length) ? prev.stockApplied : debitNoteStockEffect(prev.lines)) : {};
        const nextEff = debitNoteStockEffect(validLines);
        const computed = computeDebitNoteTotals({ id, noteNumber: num, linkedBillNumber: working.linkedBillNumber, firmId: activeFirm.id, firmStateCode: firmState, vendorId: working.vendorId, vendorName: working.vendorName, vendorGstin: working.vendorGstin, vendorStateCode: working.vendorStateCode, issueDate: working.date, status: "ISSUED", lines: validLines, stockApplied: nextEff, updatedAtMs: now });
        await saveGstShard(ctx, GST_DOC_ID_DEBIT_NOTES, "GST Debit Notes", "DN", { v: 1, notes: [...(gst.debitNotes || []).filter((x) => x.id !== id), computed] });
        const delta = mapDelta(prevEff, nextEff);
        if (Object.keys(delta).length) {
          await applyStockMapDelta(ctx, gst, saveGstShard, delta, { firmId: activeFirm.id, moveType: "DEBIT_RETURN", refDocId: id, refDocNumber: computed.noteNumber, reason: "Supplier Return" });
        }
      }
      ctx.toast(`${titleMap[mode]} saved.`, "ok");
      close();
      rerenderAll();
    };
  };
  renderForm();
}
