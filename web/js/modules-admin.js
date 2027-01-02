import {
  ALL_FIRMS_ID, ALL_SITES, CHANGELOG, esc, num, fmtNum, formatInr, shortInr,
  todayIso, monthLabel, normalizeIsoDate, formatDisplayDate, firmShort, sitesForFirm, canonicalSiteName, matchesEmployeeQuery,
  defaultDeductionConfig, advanceBalancesByEmployee, calculateRow, isMlwfMonth, lastDayOfMonthIso,
  STANDARD_WAGE_COMPONENTS, DEFAULT_PF_COMPONENTS, DEFAULT_ESI_COMPONENTS,
  parseCustomComponents, serializeCustomComponents, slugifyComponentId,
  exportXlsx, exportCsv, progressRingSvg, maskAadhaar
} from "./engines.js";
import { GST_DOC_ID_SETTINGS, defaultFirmSettings, derivePanFromGstin, getFirmSettings } from "./gst-engine.js";
import { buildTaxInvoiceFromRaBill } from "./v54-bridges.js";
import { STATE_PRESETS, previewRuleImpact } from "./v55-rules.js";

function suggestFirmShortCode(name) {
  const words = String(name || "").trim().split(/\s+/).filter(Boolean);
  if (!words.length) return "";
  return words.length === 1 ? words[0].slice(0, 4).toUpperCase() : words.slice(0, 4).map((w) => w[0].toUpperCase()).join("");
}

function generateFirmId(name, existingIds) {
  const slug = String(name || "").trim().toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_+|_+$/g, "").slice(0, 18) || "company";
  const rand = Math.random().toString(36).slice(2, 6);
  let candidate = `firm_${slug}_${rand}`;
  let idx = 2;
  while (existingIds.has(candidate) || candidate === "utility_eng" || candidate === "vedant_eng" || candidate === "utility_engineering" || candidate === "vedant_engineering") {
    candidate = `firm_${slug}_${rand}_${idx++}`;
  }
  return candidate;
}

export function openAddFirmModal(ctx, onCreated) {
  const existingIds = new Set((ctx.getFirms?.() || []).map((f) => f.id));
  let shortTouched = false;
  let panTouched = false;
  ctx.openModal({
    title: "Add New Firm",
    size: "lg",
    body: `
      <p class="small muted" style="margin:0 0 12px">Each firm keeps completely isolated invoices, parties, items, stock, payments, and books of account.</p>
      <div class="grid-2" style="gap:10px">
        <div class="field"><label>Firm Name *</label><input class="input" id="af-name" placeholder="e.g. Apex Trading Co." /></div>
        <div class="field"><label>Short Code</label><input class="input mono" id="af-code" maxlength="8" placeholder="ATC" /></div>
        <div class="field"><label>Business Type</label>
          <select class="input" id="af-type">
            <option value="TRADER">Trader / Material Supply (Stock ON)</option>
            <option value="SERVICE_PROVIDER">Service Provider (Clean — No Stock)</option>
          </select>
        </div>
        <div class="field"><label>Initial Site(s) (comma separated)</label><input class="input" id="af-sites" placeholder="Main Warehouse, Nashik" /></div>
        <div class="field"><label>GSTIN (Optional)</label><input class="input mono" id="af-gstin" maxlength="15" placeholder="27ABCDE1234F1Z5" /></div>
        <div class="field"><label>PAN (auto-derived from GSTIN)</label><input class="input mono" id="af-pan" maxlength="10" placeholder="ABCDE1234F" /></div>
        <div class="field"><label>Phone</label><input class="input" id="af-phone" /></div>
        <div class="field"><label>Email</label><input class="input" id="af-email" type="email" /></div>
      </div>
      <div class="field" style="margin-top:8px"><label>Registered / Office Address</label><input class="input" id="af-addr" /></div>
      <div style="font-weight:700;font-size:12.5px;margin:12px 0 6px">Bank Details for Invoice PDF (Optional)</div>
      <div class="grid-2" style="gap:10px">
        <div class="field"><label>A/C Name (defaults to Firm Name)</label><input class="input" id="af-acname" /></div>
        <div class="field"><label>Bank Name</label><input class="input" id="af-bank" /></div>
        <div class="field"><label>A/C Number</label><input class="input mono" id="af-acno" /></div>
        <div class="field"><label>A/C Type</label>
          <select class="input" id="af-actype"><option value="CURRENT">CURRENT</option><option value="SAVINGS">SAVINGS</option></select>
        </div>
        <div class="field"><label>IFSC Code</label><input class="input mono" id="af-ifsc" maxlength="15" /></div>
        <div class="field"><label>UPI ID</label><input class="input mono" id="af-upi" placeholder="business@upi" /></div>
      </div>
      <div class="row" style="justify-content:flex-end;gap:8px;margin-top:14px">
        <button type="button" class="btn" id="af-cancel">Cancel</button>
        <button type="button" class="btn btn-primary" id="af-create">Create Firm</button>
      </div>
    `
  });
  const m = document.querySelector("#modal-body") || document;
  const nameEl = m.querySelector("#af-name");
  const codeEl = m.querySelector("#af-code");
  const gstEl = m.querySelector("#af-gstin");
  const panEl = m.querySelector("#af-pan");
  nameEl.oninput = () => { if (!shortTouched) codeEl.value = suggestFirmShortCode(nameEl.value); };
  codeEl.oninput = () => { shortTouched = true; codeEl.value = codeEl.value.toUpperCase(); };
  gstEl.oninput = () => {
    gstEl.value = gstEl.value.toUpperCase();
    if (!panTouched) panEl.value = derivePanFromGstin(gstEl.value);
  };
  panEl.oninput = () => { panTouched = true; panEl.value = panEl.value.toUpperCase(); };
  m.querySelector("#af-cancel").onclick = () => ctx.closeModal();
  m.querySelector("#af-create").onclick = async () => {
    const companyName = nameEl.value.trim();
    if (!companyName) { ctx.toast("Please enter the firm name.", "err"); return; }
    const newId = generateFirmId(companyName, existingIds);
    const gstNumber = gstEl.value.trim().toUpperCase();
    const panNumber = panEl.value.trim().toUpperCase() || derivePanFromGstin(gstNumber);
    const cleanSites = [...new Set(String(m.querySelector("#af-sites").value || "").split(",").map(canonicalSiteName).filter(Boolean))].sort((a, b) => a.localeCompare(b)).join(", ");
    const shortCode = codeEl.value.trim().toUpperCase() || suggestFirmShortCode(companyName);
    const bizType = m.querySelector("#af-type").value;
    const baseFs = defaultFirmSettings(newId, gstNumber);
    const newFs = {
      ...baseFs,
      firmId: newId,
      businessType: bizType,
      pdfTemplate: "executive",
      invoiceTheme: "warm_stone",
      bankAccountName: m.querySelector("#af-acname").value.trim() || companyName,
      bankName: m.querySelector("#af-bank").value.trim(),
      bankAccountNumber: m.querySelector("#af-acno").value.trim(),
      bankAccountType: m.querySelector("#af-actype").value || "CURRENT",
      bankIfsc: m.querySelector("#af-ifsc").value.trim().toUpperCase(),
      upiId: m.querySelector("#af-upi").value.trim(),
      signatureLabel: "AUTHORIZED SIGNATORY"
    };
    const btn = m.querySelector("#af-create");
    btn.disabled = true; btn.textContent = "Creating…";
    try {
      await ctx.saveDoc("profile", newId, {
        companyName,
        shortCode,
        ownerName: "",
        phone: m.querySelector("#af-phone").value.trim(),
        email: m.querySelector("#af-email").value.trim(),
        address: m.querySelector("#af-addr").value.trim(),
        gstNumber,
        panNumber,
        sitesCsv: cleanSites,
        defaultSlipFooter: ""
      });
      const gst = ctx.getGstState?.() || { settings: { byFirm: {} } };
      const nextSettings = {
        ...(gst.settings || {}),
        byFirm: { ...((gst.settings && gst.settings.byFirm) || {}), [newId]: newFs },
        updatedAtMs: Date.now()
      };
      await ctx.saveDoc("profile", GST_DOC_ID_SETTINGS, {
        companyName: "GST Settings",
        shortCode: "GST",
        sitesCsv: "",
        defaultSlipFooter: JSON.stringify({ v: 1, ...nextSettings })
      });
      ctx.toast(`${companyName} created with isolated books!`, "ok");
      ctx.closeModal();
      ctx.setScope?.(newId, ALL_SITES);
      onCreated?.({ id: newId, companyName, shortCode, gstNumber, panNumber, sitesCsv: cleanSites }, newFs);
    } catch (err) {
      btn.disabled = false; btn.textContent = "Create Firm";
      ctx.toast(`Could not create firm: ${err.message}`, "err");
    }
  };
}

function siteOptionsHtml(sites, selected) {
  const canonSel = canonicalSiteName(selected || "");
  const list = [...new Set([...sites.map(canonicalSiteName).filter(Boolean), ...(canonSel ? [canonSel] : [])])].sort((a, b) => a.localeCompare(b));
  return `${list.map((s) => `<option value="${esc(s)}" ${s.toLowerCase() === canonSel.toLowerCase() ? "selected" : ""}>${esc(s)}</option>`).join("")}<option value="__ADD_NEW__">+ Add New Site…</option>`;
}

function wireFirmAndSiteDropdown(firmSel, siteSel, ctx, preferredSite = "") {
  if (!firmSel || !siteSel) return;
  const syncSites = (keep) => {
    const firm = ctx.firms().find((f) => f.id === firmSel.value) || ctx.firms()[0];
    const list = sitesForFirm(firm, ctx.state.employees);
    const chosen = keep || (ctx.site !== ALL_SITES ? ctx.site : (list[0] || ""));
    siteSel.innerHTML = siteOptionsHtml(list, chosen);
  };
  firmSel.addEventListener("change", () => syncSites(siteSel.value === "__ADD_NEW__" ? "" : siteSel.value));
  siteSel.addEventListener("change", async () => {
    if (siteSel.value !== "__ADD_NEW__") return;
    const raw = await ctx.prompt({
      title: "Add New Site",
      label: "Site name",
      placeholder: "e.g. Everest Tower",
      helper: "Auto-formatted to Title Case and saved to this firm.",
      confirmLabel: "Add Site"
    });
    const canon = canonicalSiteName(raw || "");
    if (!canon) { siteSel.selectedIndex = 0; return; }
    syncSites(canon);
    const firm = ctx.firms().find((f) => f.id === firmSel.value) || ctx.firms()[0];
    if (firm) {
      const nextCsv = [...new Set([...String(firm.sitesCsv || "").split(",").map(canonicalSiteName).filter(Boolean), canon])].sort((a, b) => a.localeCompare(b)).join(", ");
      await ctx.saveDoc("profile", firm.id, { ...firm, sitesCsv: nextCsv }).catch(() => {});
    }
  });
  syncSites(preferredSite);
}

const inScope = (row, ctx, siteKey = "siteLocation") => {
  const fOk = ctx.firmId === ALL_FIRMS_ID || !row.firmId || row.firmId === ctx.firmId;
  const sOk = ctx.site === ALL_SITES || String(row[siteKey] || "").trim().toLowerCase() === ctx.site.trim().toLowerCase();
  return fOk && sOk;
};

const activeFirm = (ctx) => {
  const firms = ctx.firms();
  return firms.find((f) => f.id === ctx.firmId) || firms[0];
};

const cfgFor = (ctx, firmId, sheetType) =>
  ctx.state.deduction_configs.find((c) => c.firmId === firmId && c.sheetType === sheetType)
  || defaultDeductionConfig(firmId, sheetType);

const nextBillNumber = (ctx, firmId) => {
  const firm = ctx.firms().find((f) => f.id === firmId);
  const code = firmShort(firm);
  const [y, m] = (ctx.month || todayIso().slice(0, 7)).split("-");
  const count = ctx.state.client_ra_bills.filter((b) => b.firmId === firmId && b.monthYear === ctx.month).length + 1;
  return `${code}/RA/${y}${m}/${String(count).padStart(2, "0")}`;
};

// -------------------- 1. CLIENT RA BILLS & RECEIVABLES --------------------
let raState = { filter: "ALL", search: "" };

export function renderRaBills(el, ctx) {
  const today = todayIso();
  const bills = ctx.state.client_ra_bills
    .filter((b) => inScope(b, ctx))
    .sort((a, b) => String(b.billDate || "").localeCompare(String(a.billDate || "")));

  const isOverdue = (b) => b.status !== "PAID" && b.dueDate && b.dueDate < today && num(b.receivedAmount) < num(b.netReceivable);
  const totalBilled = bills.reduce((s, b) => s + num(b.netReceivable), 0);
  const totalReceived = bills.reduce((s, b) => s + num(b.receivedAmount), 0);
  const totalPending = Math.max(0, totalBilled - totalReceived);
  const overdueBills = bills.filter(isOverdue);
  const progress = totalBilled > 0 ? totalReceived / totalBilled : 0;

  const filtered = bills.filter((b) => {
    if (raState.filter === "PENDING" && b.status === "PAID") return false;
    if (raState.filter === "OVERDUE" && !isOverdue(b)) return false;
    if (raState.filter === "PAID" && b.status !== "PAID") return false;
    const q = raState.search.trim().toLowerCase();
    if (q && ![b.billNumber, b.siteLocation, b.monthYear, b.notes].some((x) => String(x || "").toLowerCase().includes(q))) return false;
    return true;
  });

  el.innerHTML = `
    <div class="hero-card">
      <div>
        <div class="small" style="opacity:.8">CLIENT RA BILLS &amp; RECEIVABLES (${esc(monthLabel(ctx.month))})</div>
        <div class="hero-value">${formatInr(totalPending)} <span style="font-size:14px;font-weight:500;opacity:.85">pending</span></div>
        <div class="small" style="opacity:.85">Billed ${formatInr(totalBilled)} • Received ${formatInr(totalReceived)} • ${overdueBills.length} overdue</div>
      </div>
      ${progressRingSvg(progress, 74, 6, "#2dd4bf", `${Math.round(progress * 100)}%`, "#fff")}
    </div>

    <div class="card">
      <div class="card-header">
        <div class="row">
          <input id="ra-search" class="input" placeholder="Search bill #, site, month…" value="${esc(raState.search)}" style="min-width:220px" />
          <select id="ra-status-filter" class="select-compact" aria-label="RA Bill Status Filter">
            ${[["ALL", "All Status"], ["PENDING", "Pending"], ["OVERDUE", "Overdue"], ["PAID", "Paid"]].map(([f, lbl]) => `<option value="${f}" ${raState.filter === f ? "selected" : ""}>${lbl}</option>`).join("")}
          </select>
        </div>
        <div class="row">
          <button class="btn" id="ra-export">Export Excel</button>
          <button class="btn btn-primary" id="ra-add">+ New RA Bill</button>
        </div>
      </div>

      <div class="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Bill #</th><th>Site</th><th>Month</th><th>Due</th>
              <th class="num">Work Value</th><th class="num">SC + GST</th><th class="num">TDS / Ret.</th>
              <th class="num">Receivable</th><th class="num">Received</th><th>Status</th><th>Actions</th>
            </tr>
          </thead>
          <tbody>
            ${filtered.length ? filtered.map((b) => {
              const due = num(b.netReceivable) - num(b.receivedAmount);
              const over = isOverdue(b);
              const pillCls = b.status === "PAID" ? "ok" : over ? "err" : "warn";
              const pillTxt = b.status === "PAID" ? "PAID" : over ? "OVERDUE" : b.status || "SUBMITTED";
              return `<tr>
                <td class="mono bold">${esc(b.billNumber || b.id)}</td>
                <td>${esc(b.siteLocation || "")}${b.challanAttached ? ' <span class="pill ok">Challan</span>' : ""}</td>
                <td class="mono">${esc(b.monthYear || "")}</td>
                <td class="mono ${over ? "bold" : ""}" style="${over ? "color:var(--danger)" : ""}">${esc(b.dueDate || "-")}</td>
                <td class="num">${formatInr(b.grossWorkValue)}</td>
                <td class="num">${formatInr(num(b.serviceChargeAmount) + num(b.gstAmount))}</td>
                <td class="num">${formatInr(num(b.tdsDeduction) + num(b.retentionDeduction))}</td>
                <td class="num bold">${formatInr(b.netReceivable)}</td>
                <td class="num">${formatInr(b.receivedAmount)}</td>
                <td><span class="pill ${pillCls}">${esc(pillTxt)}</span></td>
                <td>
                  <div class="row" style="gap:4px;flex-wrap:nowrap">
                    ${due > 0 ? `<button class="btn btn-sm btn-success" data-rapay="${esc(b.id)}">Log Pay</button>` : ""}
                    <button class="btn btn-sm btn-primary" data-rainv="${esc(b.id)}" title="Create GST Tax Invoice (SAC 998519)">Tax Invoice</button>
                    <button class="btn btn-sm" data-rawa="${esc(b.id)}" title="Copy WhatsApp reminder">WA</button>
                    <button class="btn btn-sm" data-raedit="${esc(b.id)}">Edit</button>
                    <button class="btn btn-sm btn-danger" data-radel="${esc(b.id)}">Del</button>
                  </div>
                </td>
              </tr>`;
            }).join("") : `<tr><td colspan="11" class="muted" style="text-align:center;padding:24px">No RA bills in this scope yet. Click "+ New RA Bill" to create one from your salary sheet.</td></tr>`}
          </tbody>
        </table>
      </div>
    </div>
  `;

  el.querySelector("#ra-search").oninput = (e) => {
    const pos = e.target.selectionStart ?? e.target.value.length;
    raState.search = e.target.value;
    renderRaBills(el, ctx);
    const s = el.querySelector("#ra-search");
    if (s) { s.focus(); s.setSelectionRange(pos, pos); }
  };
  el.querySelector("#ra-status-filter").onchange = (e) => { raState.filter = e.target.value; renderRaBills(el, ctx); };
  el.querySelector("#ra-add").onclick = () => openRaBillModal(ctx, null, () => renderRaBills(el, ctx));
  el.querySelector("#ra-export").onclick = () => {
    const aoa = [
      ["Bill Number", "Firm", "Site", "Month", "Bill Date", "Due Date", "Gross Work", "Service Charge", "GST", "TDS", "Retention", "Net Receivable", "Received", "Pending", "Status", "Challan Attached", "Notes"],
      ...filtered.map((b) => [b.billNumber, b.firmId, b.siteLocation, b.monthYear, b.billDate, b.dueDate, num(b.grossWorkValue), num(b.serviceChargeAmount), num(b.gstAmount), num(b.tdsDeduction), num(b.retentionDeduction), num(b.netReceivable), num(b.receivedAmount), Math.max(0, num(b.netReceivable) - num(b.receivedAmount)), b.status, b.challanAttached ? "Yes" : "No", b.notes || ""])
    ];
    exportXlsx(`CrewBook_RA_Bills_${ctx.month}.xlsx`, "RA Bills", aoa);
    ctx.toast("RA Bills Excel exported", "ok");
  };
  el.querySelectorAll("[data-raedit]").forEach((btn) => {
    btn.onclick = () => openRaBillModal(ctx, ctx.state.client_ra_bills.find((b) => b.id === btn.dataset.raedit), () => renderRaBills(el, ctx));
  });
  el.querySelectorAll("[data-rapay]").forEach((btn) => {
    btn.onclick = () => openRaPaymentModal(ctx, ctx.state.client_ra_bills.find((b) => b.id === btn.dataset.rapay), () => renderRaBills(el, ctx));
  });
  el.querySelectorAll("[data-rainv]").forEach((btn) => {
    btn.onclick = () => {
      const b = ctx.state.client_ra_bills.find((x) => x.id === btn.dataset.rainv);
      if (!b) return;
      const firm = ctx.firms().find((f) => f.id === b.firmId) || ctx.firms()[0];
      const gst = ctx.getGstState?.() || { settings: {}, parties: [] };
      const fs = getFirmSettings(gst.settings, firm?.id, firm?.gstNumber);
      const draft = buildTaxInvoiceFromRaBill(b, firm, fs, gst.parties || [], todayIso());
      ctx.openInvoiceDraft?.(draft);
    };
  });
  el.querySelectorAll("[data-rawa]").forEach((btn) => {
    btn.onclick = async () => {
      const b = ctx.state.client_ra_bills.find((x) => x.id === btn.dataset.rawa);
      if (!b) return;
      const pending = Math.max(0, num(b.netReceivable) - num(b.receivedAmount));
      const firm = ctx.firms().find((f) => f.id === b.firmId);
      const msg = `Payment Reminder — ${firm?.companyName || "CrewBook"}\nBill No: ${b.billNumber}\nSite: ${b.siteLocation} (${monthLabel(b.monthYear)})\nNet Receivable: ${formatInr(b.netReceivable)}\nReceived: ${formatInr(b.receivedAmount)}\nPending Balance: ${formatInr(pending)}\nDue Date: ${b.dueDate || "-"}\nKindly release the payment at the earliest. Thank you.`;
      ctx.copyText(msg, "WhatsApp reminder copied to clipboard");
    };
  });
  el.querySelectorAll("[data-radel]").forEach((btn) => {
    btn.onclick = async () => {
      const targetId = btn.dataset.radel;
      const snap = (ctx.state.client_ra_bills || []).find((x) => x.id === targetId);
      const ok = await ctx.confirm({
        title: "Delete Client RA Bill?",
        message: "This removes the RA bill record from receivables.",
        confirmLabel: "Delete RA Bill",
        danger: true
      });
      if (!ok) return;
      await ctx.deleteDoc("client_ra_bills", targetId);
      if (snap && ctx.toastUndo) {
        const { id: _id, userId: _u, createdAt: _c, updatedAt: _up, ...rest } = snap;
        ctx.toastUndo("RA bill deleted", async () => {
          await ctx.saveDoc("client_ra_bills", targetId, rest);
          ctx.toast("RA bill restored", "ok");
        });
      } else {
        ctx.toast("RA bill deleted", "ok");
      }
    };
  });
}

function openRaBillModal(ctx, existing, onDone) {
  const firms = ctx.firms();
  const defFirmId = existing?.firmId || (ctx.firmId !== ALL_FIRMS_ID ? ctx.firmId : firms[0].id);
  const allSites = sitesForFirm(firms.find((f) => f.id === defFirmId), ctx.state.employees);
  const defSite = existing?.siteLocation || (ctx.site !== ALL_SITES ? ctx.site : (allSites[0] || ""));
  const today = todayIso();
  const dueDef = new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10);

  ctx.openModal(`
    <div class="row-between" style="margin-bottom:12px">
      <h3 style="margin:0">${existing ? "Edit" : "New"} Client RA Bill</h3>
      <button type="button" class="btn btn-sm" id="m-close" data-close>Close</button>
    </div>
    <div class="row" style="margin-bottom:12px">
      <button type="button" class="btn btn-sm" id="ra-prefill">Auto-Fill from ${esc(monthLabel(ctx.month))} Salary Sheet</button>
    </div>
    <form id="ra-form" class="form-grid">
      <div class="field"><label>Firm</label>
        <select name="firmId" id="ra-firm">${firms.map((f) => `<option value="${esc(f.id)}" ${f.id === defFirmId ? "selected" : ""}>${esc(f.companyName)}</option>`).join("")}</select>
      </div>
      <div class="field"><label>Contract Site</label><select name="siteLocation" id="ra-site" required>${siteOptionsHtml(allSites, defSite)}</select></div>
      <div class="field"><label>Bill Month</label><input class="input mono" type="month" name="monthYear" value="${esc(existing?.monthYear || ctx.month)}" required /></div>
      <div class="field"><label>Bill Number</label><input class="input mono" name="billNumber" value="${esc(existing?.billNumber || nextBillNumber(ctx, defFirmId))}" required /></div>
      <div class="field"><label>Bill Date</label><input class="input mono" type="date" name="billDate" value="${esc(normalizeIsoDate(existing?.billDate || today))}" /></div>
      <div class="field"><label>Due Date</label><input class="input mono" type="date" name="dueDate" value="${esc(normalizeIsoDate(existing?.dueDate || dueDef))}" /></div>
      <div class="field"><label>Gross Work / Wage Value (₹)</label><input class="input mono" type="number" step="0.01" name="grossWorkValue" value="${num(existing?.grossWorkValue)}" /></div>
      <div class="field"><label>Service Charge (₹)</label><input class="input mono" type="number" step="0.01" name="serviceChargeAmount" value="${num(existing?.serviceChargeAmount)}" /></div>
      <div class="field"><label>GST 18% (₹)</label><input class="input mono" type="number" step="0.01" name="gstAmount" value="${num(existing?.gstAmount)}" /></div>
      <div class="field"><label>TDS Deduction (₹)</label><input class="input mono" type="number" step="0.01" name="tdsDeduction" value="${num(existing?.tdsDeduction)}" /></div>
      <div class="field"><label>Retention Deduction (₹)</label><input class="input mono" type="number" step="0.01" name="retentionDeduction" value="${num(existing?.retentionDeduction)}" /></div>
      <div class="field"><label>Received Amount (₹)</label><input class="input mono" type="number" step="0.01" name="receivedAmount" value="${num(existing?.receivedAmount)}" /></div>
      <div class="field"><label>Status</label>
        <select name="status">
          ${["DRAFT", "SUBMITTED", "PARTIAL", "PAID", "OVERDUE"].map((s) => `<option value="${s}" ${(existing?.status || "SUBMITTED") === s ? "selected" : ""}>${s}</option>`).join("")}
        </select>
      </div>
      <div class="field"><label>Compliance Challan</label>
        <label class="row small" style="padding:8px 0"><input type="checkbox" name="challanAttached" ${existing?.challanAttached ? "checked" : ""} /> EPFO/ESIC Challan attached</label>
      </div>
      <div class="field full"><div class="stat-tile row-between"><span class="stat-label">Calculated Net Receivable</span><span id="ra-net-prev" class="stat-value">₹0</span></div></div>
      <div class="field full"><label>Notes</label><textarea class="input" name="notes" rows="2">${esc(existing?.notes || "")}</textarea></div>
      <div class="field full row" style="justify-content:flex-end">
        <button type="button" class="btn" id="ra-calc-tax">Auto 8% SC + 18% GST + 2% TDS</button>
        <button type="submit" class="btn btn-primary">${existing ? "Save Changes" : "Create RA Bill"}</button>
      </div>
    </form>
  `);

  const form = document.querySelector("#ra-form");
  wireFirmAndSiteDropdown(form.firmId, form.siteLocation, ctx, defSite);
  const updateNet = () => {
    const net = num(form.grossWorkValue.value) + num(form.serviceChargeAmount.value) + num(form.gstAmount.value) - num(form.tdsDeduction.value) - num(form.retentionDeduction.value);
    document.querySelector("#ra-net-prev").textContent = formatInr(net);
  };
  ["grossWorkValue", "serviceChargeAmount", "gstAmount", "tdsDeduction", "retentionDeduction"].forEach((k) => { form[k].oninput = updateNet; });
  updateNet();

  document.querySelector("#ra-calc-tax").onclick = () => {
    const g = num(form.grossWorkValue.value);
    const sc = Math.round(g * 0.08);
    const gst = Math.round((g + sc) * 0.18);
    const tds = Math.round((g + sc) * 0.02);
    form.serviceChargeAmount.value = sc;
    form.gstAmount.value = gst;
    form.tdsDeduction.value = tds;
    updateNet();
  };

  document.querySelector("#ra-prefill").onclick = () => {
    const fid = form.firmId.value;
    const site = form.siteLocation.value.trim().toLowerCase();
    const my = form.monthYear.value;
    const cfg = cfgFor(ctx, fid, "COMPLIANCE");
    const crew = ctx.state.employees.filter((e) => e.firmId === fid && (!site || String(e.siteLocation || "").trim().toLowerCase() === site));
    const advBal = advanceBalancesByEmployee(ctx.state.advances);
    let total = 0;
    for (const e of crew) {
      const att = ctx.state.attendance_entries.find((a) => a.employeeId === e.id && a.monthYear === my);
      if (!att || num(att.presentDays) <= 0) continue;
      const r = calculateRow(e, att, cfg, "COMPLIANCE", my, advBal[e.id] || 0, ctx.resolveComplianceBreakup?.(e) || null);
      total += r.grossEarnings + r.pfEr + r.esicEr + r.mlwfEr;
    }
    const sc = Math.round(total * (num(cfg.serviceChargePercent, 8) / 100));
    form.grossWorkValue.value = Math.round(total);
    form.serviceChargeAmount.value = sc;
    form.gstAmount.value = Math.round((total + sc) * 0.18);
    form.tdsDeduction.value = Math.round((total + sc) * 0.02);
    updateNet();
    ctx.toast(`Loaded ${crew.length} workers' wage + employer statutory cost`, "ok");
  };

  document.querySelector("#m-close").onclick = ctx.closeModal;
  form.onsubmit = async (e) => {
    e.preventDefault();
    const gross = Math.max(0, num(form.grossWorkValue.value));
    const sc = Math.max(0, num(form.serviceChargeAmount.value));
    const gst = Math.max(0, num(form.gstAmount.value));
    const tds = Math.max(0, num(form.tdsDeduction.value));
    const ret = Math.max(0, num(form.retentionDeduction.value));
    const rec = Math.max(0, num(form.receivedAmount.value));
    const net = Math.max(0, gross + sc + gst - tds - ret);
    const status = rec >= net && net > 0 ? "PAID" : (rec > 0 ? "PARTIAL" : form.status.value);
    try {
      await ctx.saveDoc("client_ra_bills", existing?.id || `ra_${Date.now()}`, {
        firmId: form.firmId.value,
        siteLocation: form.siteLocation.value === "__ADD_NEW__" ? "" : canonicalSiteName(form.siteLocation.value),
        monthYear: form.monthYear.value,
        billNumber: form.billNumber.value.trim(),
        billDate: form.billDate.value,
        dueDate: form.dueDate.value,
        grossWorkValue: gross, serviceChargeAmount: sc, gstAmount: gst,
        tdsDeduction: tds, retentionDeduction: ret, netReceivable: net,
        receivedAmount: rec, receivedDate: rec > 0 ? (existing?.receivedDate || todayIso()) : "",
        status, challanAttached: form.challanAttached.checked, notes: form.notes.value.trim()
      });
      ctx.closeModal();
      ctx.toast(existing ? "RA bill updated" : "RA bill created", "ok");
      onDone?.();
    } catch (err) {
      ctx.toast(`Save failed: ${err.message}`, "err");
    }
  };
}

function openRaPaymentModal(ctx, bill, onDone) {
  if (!bill) return;
  const remaining = Math.max(0, num(bill.netReceivable) - num(bill.receivedAmount));
  ctx.openModal(`
    <div class="row-between" style="margin-bottom:12px">
      <h3 style="margin:0">Log Payment — ${esc(bill.billNumber)}</h3>
      <button type="button" class="btn btn-sm" id="m-close" data-close>Close</button>
    </div>
    <p class="small muted">Net Receivable: <strong class="mono">${formatInr(bill.netReceivable)}</strong> • Pending: <strong class="mono">${formatInr(remaining)}</strong></p>
    <form id="rapay-form" class="form-grid">
      <div class="field"><label>Amount Received Now (₹)</label><input class="input mono" type="number" step="0.01" name="amt" value="${remaining}" required /></div>
      <div class="field"><label>Payment Date</label><input class="input mono" type="date" name="date" value="${todayIso()}" required /></div>
      <div class="field full row" style="justify-content:flex-end">
        <button type="submit" class="btn btn-success">Record Payment</button>
      </div>
    </form>
  `);
  document.querySelector("#m-close").onclick = ctx.closeModal;
  document.querySelector("#rapay-form").onsubmit = async (e) => {
    e.preventDefault();
    const f = e.target;
    const totalRec = num(bill.receivedAmount) + num(f.amt.value);
    const status = totalRec >= num(bill.netReceivable) ? "PAID" : "PARTIAL";
    try {
      await ctx.saveDoc("client_ra_bills", bill.id, { receivedAmount: totalRec, receivedDate: f.date.value, status });
      ctx.closeModal();
      ctx.toast(status === "PAID" ? "RA bill marked Paid" : "Partial payment logged", "ok");
      onDone?.();
    } catch (err) {
      ctx.toast(`Payment update failed: ${err.message}`, "err");
    }
  };
}

// -------------------- 2. SITE EXPENSES & NET PROFIT --------------------
export function renderSiteProfit(el, ctx) {
  const firms = ctx.firms();
  const fid = ctx.firmId === ALL_FIRMS_ID ? firms[0].id : ctx.firmId;
  const site = ctx.site === ALL_SITES ? (sitesForFirm(firms.find((f) => f.id === fid), ctx.state.employees)[0] || "All Sites") : ctx.site;
  const billingDoc = ctx.state.monthly_billing.find((b) => b.firmId === fid && b.monthYear === ctx.month && String(b.siteLocation || "").toLowerCase() === site.toLowerCase()) || null;
  const cfg = cfgFor(ctx, fid, "ACTUAL");
  const advBal = advanceBalancesByEmployee(ctx.state.advances);
  const crew = ctx.state.employees.filter((e) => e.employmentStatus !== "INACTIVE" && e.firmId === fid && (site === "All Sites" || String(e.siteLocation || "").toLowerCase() === site.toLowerCase()));
  let wageCost = 0; let erStatCost = 0;
  for (const e of crew) {
    const att = ctx.state.attendance_entries.find((a) => a.employeeId === e.id && a.monthYear === ctx.month);
    if (!att || num(att.presentDays) <= 0) continue;
    const r = calculateRow(e, att, cfg, "ACTUAL", ctx.month, advBal[e.id] || 0);
    wageCost += r.grossEarnings;
    erStatCost += r.pfEr + r.esicEr + r.mlwfEr;
  }

  const expenses = ctx.state.site_expenses
    .filter((x) => x.firmId === fid && x.monthYear === ctx.month && (site === "All Sites" || String(x.siteLocation || "").toLowerCase() === site.toLowerCase()))
    .sort((a, b) => String(b.expenseDate || "").localeCompare(String(a.expenseDate || "")));
  const expTotal = expenses.reduce((s, x) => s + num(x.amount), 0);
  const billAmt = num(billingDoc?.clientBillAmount);
  const scPct = num(billingDoc?.serviceChargePercent, num(cfg.serviceChargePercent, 8));
  const effectiveRev = billAmt > 0 ? billAmt : (wageCost + erStatCost) * (1 + scPct / 100);
  const netProfit = effectiveRev - wageCost - erStatCost - expTotal;
  const margin = effectiveRev > 0 ? (netProfit / effectiveRev) * 100 : 0;

  el.innerHTML = `
    <div class="grid-4">
      <div class="card"><div class="stat-label">${billAmt > 0 ? "Client RA Bill" : "Est. Billing"}</div><div class="stat-value">${formatInr(effectiveRev)}</div><div class="small muted">${esc(site)} • ${esc(monthLabel(ctx.month))}</div></div>
      <div class="card"><div class="stat-label">Wages + Employer Stat.</div><div class="stat-value">${formatInr(wageCost + erStatCost)}</div><div class="small muted">Wages ${formatInr(wageCost)} • Stat ${formatInr(erStatCost)}</div></div>
      <div class="card"><div class="stat-label">Site Expenses</div><div class="stat-value">${formatInr(expTotal)}</div><div class="small muted">${expenses.length} logged entries</div></div>
      <div class="card"><div class="stat-label">True Net Profit</div><div class="stat-value" style="color:${netProfit >= 0 ? "var(--success)" : "var(--danger)"}">${formatInr(netProfit)}</div><div class="small muted">${margin.toFixed(1)}% margin</div></div>
    </div>

    <div class="grid-2">
      <div class="card">
        <h3 class="card-title" style="margin-bottom:12px">Monthly Billing Basis (${esc(firmShort(firms.find((f) => f.id === fid)))} • ${esc(site)})</h3>
        <form id="bill-form" class="form-grid">
          <div class="field"><label>Client RA Bill Amount (₹)</label><input class="input mono" type="number" step="0.01" name="clientBillAmount" value="${billAmt}" /></div>
          <div class="field"><label>Service Charge %</label><input class="input mono" type="number" step="0.1" name="serviceChargePercent" value="${scPct}" /></div>
          <div class="field full"><label>Notes</label><input class="input" name="notes" value="${esc(billingDoc?.notes || "")}" /></div>
          <div class="field full row" style="justify-content:flex-end"><button class="btn btn-primary" type="submit">Save Billing</button></div>
        </form>
      </div>

      <div class="card">
        <h3 class="card-title" style="margin-bottom:12px">Log Site Expense</h3>
        <form id="exp-form" class="form-grid">
          <div class="field"><label>Date</label><input class="input mono" type="date" name="expenseDate" value="${todayIso()}" required /></div>
          <div class="field"><label>Category</label>
            <select name="category">
              ${["Transport", "Safety / PPE", "Tools", "Lodging", "Food / Tea", "Medical", "Misc"].map((c) => `<option>${c}</option>`).join("")}
            </select>
          </div>
          <div class="field"><label>Amount (₹)</label><input class="input mono" type="number" step="0.01" name="amount" required /></div>
          <div class="field"><label>Note</label><input class="input" name="note" placeholder="Bill ref or description" /></div>
          <div class="field full row" style="justify-content:flex-end"><button class="btn btn-success" type="submit">+ Add Expense</button></div>
        </form>
      </div>
    </div>

    <div class="card">
      <div class="card-header"><h3 class="card-title">Logged Site Expenses (${expenses.length})</h3></div>
      <div class="table-wrap">
        <table>
          <thead><tr><th>Date</th><th>Category</th><th>Site</th><th>Note</th><th class="num">Amount</th><th></th></tr></thead>
          <tbody>
            ${expenses.length ? expenses.map((x) => `<tr>
              <td class="mono">${esc(x.expenseDate || "")}</td>
              <td><span class="pill info">${esc(x.category || "")}</span></td>
              <td>${esc(x.siteLocation || "")}</td>
              <td>${esc(x.note || "-")}</td>
              <td class="num bold">${formatInr(x.amount)}</td>
              <td><button class="btn btn-sm btn-danger" data-expdel="${esc(x.id)}">Del</button></td>
            </tr>`).join("") : `<tr><td colspan="6" class="muted" style="text-align:center;padding:20px">No site expenses logged for ${esc(monthLabel(ctx.month))}.</td></tr>`}
          </tbody>
        </table>
      </div>
    </div>
  `;

  el.querySelector("#bill-form").onsubmit = async (e) => {
    e.preventDefault();
    if (site === ALL_SITES) {
      ctx.toast("Select a specific Contract Site from the top bar before saving billing.", "warn");
      return;
    }
    const f = e.target;
    const id = billingDoc?.id || `bill_${fid}_${site.replace(/\W+/g, "_")}_${ctx.month}`;
    try {
      await ctx.saveDoc("monthly_billing", id, {
        firmId: fid, siteLocation: canonicalSiteName(site), monthYear: ctx.month,
        clientBillAmount: Math.max(0, num(f.clientBillAmount.value)),
        serviceChargePercent: Math.max(0, num(f.serviceChargePercent.value)),
        notes: f.notes.value.trim()
      });
      ctx.toast("Monthly billing saved", "ok");
    } catch (err) {
      ctx.toast(`Billing save failed: ${err.message}`, "err");
    }
  };
  el.querySelector("#exp-form").onsubmit = async (e) => {
    e.preventDefault();
    if (site === ALL_SITES) {
      ctx.toast("Select a specific Contract Site from the top bar before logging expenses.", "warn");
      return;
    }
    const f = e.target;
    try {
      await ctx.saveDoc("site_expenses", `exp_${Date.now()}`, {
        firmId: fid, siteLocation: canonicalSiteName(site), monthYear: ctx.month,
        expenseDate: f.expenseDate.value, category: f.category.value,
        amount: Math.max(0, num(f.amount.value)), note: f.note.value.trim()
      });
      ctx.toast("Expense added", "ok");
    } catch (err) {
      ctx.toast(`Expense save failed: ${err.message}`, "err");
    }
  };
  el.querySelectorAll("[data-expdel]").forEach((btn) => {
    btn.onclick = async () => {
      try {
        await ctx.deleteDoc("site_expenses", btn.dataset.expdel);
        ctx.toast("Expense deleted", "ok");
      } catch (err) {
        ctx.toast(`Delete failed: ${err.message}`, "err");
      }
    };
  });
}

// -------------------- 3. STATUTORY DEDUCTION RULES --------------------
let ruleSheet = "COMPLIANCE";

export function renderDeductionRules(el, ctx) {
  const firms = ctx.firms();
  const fid = ctx.firmId === ALL_FIRMS_ID ? firms[0].id : ctx.firmId;
  const cfg = cfgFor(ctx, fid, ruleSheet);
  const pfSelected = new Set(String(cfg.pfComponentsCsv || DEFAULT_PF_COMPONENTS).split(",").map((x) => x.trim()).filter(Boolean));
  const esiSelected = new Set(String(cfg.esiComponentsCsv || DEFAULT_ESI_COMPONENTS).split(",").map((x) => x.trim()).filter(Boolean));
  let customList = parseCustomComponents(cfg.customComponentsJson).map((c) => ({ ...c }));

  const renderCustomRowsHtml = () => {
    if (!customList.length) {
      return `<div class="small muted" style="padding:10px 0">No custom components added yet. Add allowances such as Night Shift, Attendance Bonus, or Special Allowance below.</div>`;
    }
    return customList.map((c, idx) => `
      <div class="row" style="gap:8px;padding:8px 10px;border:1px solid var(--border);border-radius:10px;background:var(--surface-2,rgba(15,23,42,0.02));flex-wrap:wrap" data-crow="${idx}">
        <input type="text" class="input" data-clabel="${idx}" value="${esc(c.label)}" style="flex:1;min-width:160px" placeholder="Component label" />
        <label class="row small" style="cursor:pointer;white-space:nowrap"><input type="checkbox" data-cpf="${idx}" ${c.includeInPf ? "checked" : ""} /> PF</label>
        <label class="row small" style="cursor:pointer;white-space:nowrap"><input type="checkbox" data-cesi="${idx}" ${c.includeInEsi !== false ? "checked" : ""} /> ESI</label>
        <button type="button" class="btn btn-sm" style="color:var(--danger,#dc2626)" data-cdel="${idx}">Delete</button>
      </div>`).join("");
  };

  const wireCustomHandlers = () => {
    const box = el.querySelector("#custom-comp-list");
    if (!box) return;
    box.querySelectorAll("[data-clabel]").forEach((inp) => {
      inp.oninput = () => { const i = Number(inp.dataset.clabel); if (customList[i]) customList[i].label = inp.value; };
    });
    box.querySelectorAll("[data-cpf]").forEach((chk) => {
      chk.onchange = () => { const i = Number(chk.dataset.cpf); if (customList[i]) customList[i].includeInPf = chk.checked; };
    });
    box.querySelectorAll("[data-cesi]").forEach((chk) => {
      chk.onchange = () => { const i = Number(chk.dataset.cesi); if (customList[i]) customList[i].includeInEsi = chk.checked; };
    });
    box.querySelectorAll("[data-cdel]").forEach((btn) => {
      btn.onclick = () => {
        const i = Number(btn.dataset.cdel);
        customList.splice(i, 1);
        box.innerHTML = renderCustomRowsHtml();
        wireCustomHandlers();
      };
    });
  };

  el.innerHTML = `
    <div class="card">
      <div class="card-header">
        <div>
          <h3 class="card-title">Statutory Rules — ${esc(firms.find((f) => f.id === fid)?.companyName || "")}</h3>
          <div class="small muted">PF strictly on Compliance working, configurable PF/ESI wage components, custom compliance components, PTRC &amp; MLWF.</div>
        </div>
        <div class="row" style="flex-wrap:wrap;gap:6px">
          <button class="chip ${ruleSheet === "COMPLIANCE" ? "active" : ""}" data-rs="COMPLIANCE">Compliance Sheet</button>
          <button class="chip ${ruleSheet === "ACTUAL" ? "active" : ""}" data-rs="ACTUAL">Actual Sheet</button>
          <button class="btn" id="rule-reset">Reset to 2026 Defaults</button>
        </div>
      </div>

      ${(() => {
        const preview = previewRuleImpact(
          20000,
          9000,
          { pfWageCap: num(cfg.pfWageCap, 25000), pfEmpPct: num(cfg.pfPercent, 12), esiWageCap: num(cfg.esicWageCap, 21000), esiEmpPct: num(cfg.esicPercent, 0.75), wageCode50Enabled: Boolean(cfg.applyFiftyPctWageRule), wageCodeFloorPct: 50 },
          { pfWageCap: num(cfg.pfWageCap, 25000), pfEmpPct: num(cfg.pfPercent, 12), esiWageCap: num(cfg.esicWageCap, 21000), esiEmpPct: num(cfg.esicPercent, 0.75), wageCode50Enabled: Boolean(cfg.applyFiftyPctWageRule), wageCodeFloorPct: 50 }
        );
        return `
        <div style="margin-bottom:12px;padding:12px;border:1px solid var(--border);border-radius:12px;background:var(--surface-2,rgba(37,99,235,0.03))">
          <div class="row-between" style="flex-wrap:wrap;gap:8px;margin-bottom:8px">
            <div>
              <div class="bold small">State Presets &amp; 50% Wage Code Check</div>
              <div class="muted" style="font-size:11px">Closed salary slips stay permanently locked. Tap a preset to prefill PT &amp; MLWF rules:</div>
            </div>
            <div class="row" style="gap:6px;flex-wrap:wrap">
              ${STATE_PRESETS.map((p) => `<button type="button" class="chip" data-preset="${p.statePreset}">${p.statePreset}</button>`).join("")}
            </div>
          </div>
          <div class="small mono">Sample ₹20,000 Gross (₹9,000 Basic+DA = ${preview.wageCodeCheck.ratioPct}%) • PF Emp ${formatInr(preview.newPfEmp)} • ESI Emp ${formatInr(preview.newEsiEmp)}${preview.wageCodeCheck.isBelowFloor ? ` • <span style="color:var(--warn)">Below 50% Wage Code floor (add-back ${formatInr(preview.wageCodeCheck.addBackAmount)})</span>` : ""}</div>
        </div>`;
      })()}

      <form id="rule-form" class="form-grid">
        <div class="field full"><div class="card-title">Provident Fund (EPFO)</div></div>
        <div class="field"><label class="row" style="cursor:pointer"><input type="checkbox" name="pfEnabled" ${cfg.pfEnabled ? "checked" : ""} /> Enable PF Deduction</label></div>
        <div class="field"><label class="row" style="cursor:pointer"><input type="checkbox" name="pfStrictComplianceOnly" ${cfg.pfStrictComplianceOnly !== false ? "checked" : ""} /> <strong>PF strictly on Compliance working only</strong></label><div class="small muted">When enabled, Actual salary sheets always keep PF at ₹0.</div></div>
        <div class="field"><label>PF Wage Ceiling (₹)</label><input class="input mono" type="number" name="pfWageCap" value="${num(cfg.pfWageCap, 25000)}" /></div>
        <div class="field"><label>Employee PF %</label><input class="input mono" type="number" step="0.01" name="pfPercent" value="${num(cfg.pfPercent, 12)}" /></div>
        <div class="field"><label>Employer PF %</label><input class="input mono" type="number" step="0.01" name="pfEmployerPercent" value="${num(cfg.pfEmployerPercent, 12)}" /></div>

        <div class="field full"><div class="card-title" style="margin-top:8px">ESIC</div></div>
        <div class="field"><label class="row" style="cursor:pointer"><input type="checkbox" name="esicEnabled" ${cfg.esicEnabled ? "checked" : ""} /> Enable ESIC Deduction</label></div>
        <div class="field"><label>ESIC Monthly Wage Ceiling (₹)</label><input class="input mono" type="number" name="esicWageCap" value="${num(cfg.esicWageCap, 21000)}" /></div>
        <div class="field"><label>Employee ESIC %</label><input class="input mono" type="number" step="0.01" name="esicPercent" value="${num(cfg.esicPercent, 0.75)}" /></div>
        <div class="field"><label>Employer ESIC %</label><input class="input mono" type="number" step="0.01" name="esicEmployerPercent" value="${num(cfg.esicEmployerPercent, 3.25)}" /></div>
        <div class="field"><label>Daily Wage Exemption (≤ ₹/day)</label><input class="input mono" type="number" name="esicDailyExemptWage" value="${num(cfg.esicDailyExemptWage, 176)}" /></div>

        <div class="field full" style="margin-top:10px;padding:14px;border:1px solid var(--border);border-radius:12px;background:var(--surface-2,rgba(37,99,235,0.03))">
          <div class="row-between" style="margin-bottom:8px;flex-wrap:wrap;gap:8px">
            <div>
              <div class="card-title" style="font-size:15px">PF &amp; ESI Wage Component Matrix</div>
              <div class="small muted">Choose which salary components are counted when computing PF and ESIC wage bases.</div>
            </div>
            <label class="row small" style="cursor:pointer;padding:6px 10px;border:1px solid var(--border);border-radius:999px;background:var(--surface,#fff)">
              <input type="checkbox" name="applyFiftyPctWageRule" ${cfg.applyFiftyPctWageRule ? "checked" : ""} /> Apply 50% Wage Floor Rule (Code on Social Security)
            </label>
          </div>
          <div class="form-grid" style="grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:12px">
            <div>
              <div class="small bold" style="margin-bottom:6px;color:var(--primary,#1d4ed8)">Include in PF Calculation</div>
              <div style="display:flex;flex-direction:column;gap:6px">
                ${STANDARD_WAGE_COMPONENTS.map(([k, lbl]) => `
                  <label class="row small" style="cursor:pointer"><input type="checkbox" name="pf_comp_${k}" ${pfSelected.has(k) ? "checked" : ""} /> ${esc(lbl)}</label>`).join("")}
              </div>
            </div>
            <div>
              <div class="small bold" style="margin-bottom:6px;color:#047857">Include in ESIC Calculation</div>
              <div style="display:flex;flex-direction:column;gap:6px">
                ${STANDARD_WAGE_COMPONENTS.map(([k, lbl]) => `
                  <label class="row small" style="cursor:pointer"><input type="checkbox" name="esi_comp_${k}" ${esiSelected.has(k) ? "checked" : ""} /> ${esc(lbl)}</label>`).join("")}
              </div>
            </div>
          </div>

          <div style="margin-top:14px;padding-top:12px;border-top:1px solid var(--border)">
            <div class="row-between" style="margin-bottom:8px;flex-wrap:wrap;gap:8px">
              <div>
                <div class="small bold">Custom Compliance Components</div>
                <div class="small muted">Added components immediately appear in Employee Rates, Skill Levels, Salary Sheets &amp; Slips for this firm.</div>
              </div>
              <div class="row" style="gap:6px">
                <input type="text" id="new-custom-comp-label" class="input" style="width:200px" placeholder="e.g. Night Shift Allowance" />
                <button type="button" class="btn btn-sm" id="add-custom-comp-btn">+ Add Component</button>
              </div>
            </div>
            <div id="custom-comp-list" style="display:flex;flex-direction:column;gap:6px">
              ${renderCustomRowsHtml()}
            </div>
          </div>
        </div>

        <div class="field full"><div class="card-title" style="margin-top:8px">Professional Tax (Maharashtra PTRC)</div></div>
        <div class="field"><label class="row"><input type="checkbox" name="ptrcEnabled" ${cfg.ptrcEnabled ? "checked" : ""} /> Enable PTRC</label></div>
        <div class="field"><label>Mode</label><select name="ptrcMode"><option value="SLAB_MH" ${cfg.ptrcMode !== "FIXED" ? "selected" : ""}>MH Slabs (Male/Female/Feb)</option><option value="FIXED" ${cfg.ptrcMode === "FIXED" ? "selected" : ""}>Fixed Amount</option></select></div>
        <div class="field"><label>Fixed Amt (₹)</label><input class="input mono" type="number" name="ptrcFixedAmount" value="${num(cfg.ptrcFixedAmount, 200)}" /></div>
        <div class="field"><label>Female Exemption Limit (₹)</label><input class="input mono" type="number" name="ptrcFemaleExemption" value="${num(cfg.ptrcFemaleExemption, 25000)}" /></div>
        <div class="field"><label>Feb PTRC Amount (₹)</label><input class="input mono" type="number" name="ptrcFebAmount" value="${num(cfg.ptrcFebAmount, 300)}" /></div>
        <div class="field"><label>High Slab Amount (₹)</label><input class="input mono" type="number" name="ptrcSlabHighAmt" value="${num(cfg.ptrcSlabHighAmt, 200)}" /></div>

        <div class="field full"><div class="card-title" style="margin-top:8px">MLWF &amp; Shift Settings</div></div>
        <div class="field"><label class="row"><input type="checkbox" name="mlwfEnabled" ${cfg.mlwfEnabled ? "checked" : ""} /> Enable MLWF (Jun &amp; Dec)</label></div>
        <div class="field"><label>MLWF Employee / Employer (₹)</label>
          <div class="row"><input class="input mono" style="width:90px" type="number" name="mlwfEmployeeAmount" value="${num(cfg.mlwfEmployeeAmount, 25)}" /><input class="input mono" style="width:90px" type="number" name="mlwfEmployerAmount" value="${num(cfg.mlwfEmployerAmount, 75)}" /></div>
        </div>
        <div class="field"><label>Hours per Day</label><input class="input mono" type="number" step="0.5" name="hoursPerDay" value="${num(cfg.hoursPerDay, 8)}" /></div>
        <div class="field"><label>OT Multiplier</label><input class="input mono" type="number" step="0.1" name="otMultiplier" value="${num(cfg.otMultiplier, 1)}" /></div>
        <div class="field"><label>Default Service Charge %</label><input class="input mono" type="number" step="0.1" name="serviceChargePercent" value="${num(cfg.serviceChargePercent, 8)}" /></div>

        <div class="field full row" style="justify-content:flex-end;margin-top:8px">
          <button type="submit" class="btn btn-primary">Save Rules</button>
        </div>
      </form>
    </div>
  `;

  wireCustomHandlers();
  el.querySelector("#add-custom-comp-btn").onclick = () => {
    const inp = el.querySelector("#new-custom-comp-label");
    const label = String(inp?.value || "").trim();
    if (!label) { ctx.toast("Enter a component label first", "err"); return; }
    const id = slugifyComponentId(label, new Set(customList.map((c) => c.id)));
    customList.push({ id, label, includeInPf: false, includeInEsi: true });
    inp.value = "";
    el.querySelector("#custom-comp-list").innerHTML = renderCustomRowsHtml();
    wireCustomHandlers();
  };

  el.querySelectorAll("[data-rs]").forEach((btn) => { btn.onclick = () => { ruleSheet = btn.dataset.rs; renderDeductionRules(el, ctx); }; });
  el.querySelectorAll("[data-preset]").forEach((btn) => {
    btn.onclick = () => {
      const p = STATE_PRESETS.find((x) => x.statePreset === btn.dataset.preset);
      const form = el.querySelector("#rule-form");
      if (!p || !form) return;
      if (form.ptrcEnabled) form.ptrcEnabled.checked = p.ptrcEnabled;
      if (form.ptrcSlabLow) form.ptrcSlabLow.value = p.ptrcSlabLow;
      if (form.ptrcSlabMid) form.ptrcSlabMid.value = p.ptrcSlabMid;
      if (form.ptrcSlabMidAmt) form.ptrcSlabMidAmt.value = p.ptrcSlabMidAmt;
      if (form.ptrcSlabHighAmt) form.ptrcSlabHighAmt.value = p.ptrcSlabHighAmt;
      if (form.ptrcFebAmount) form.ptrcFebAmount.value = p.ptrcFebAmount;
      if (form.ptrcFemaleExemption) form.ptrcFemaleExemption.value = p.ptrcFemaleExemption;
      if (form.mlwfEnabled) form.mlwfEnabled.checked = p.mlwfEnabled;
      if (form.mlwfEmployeeAmount) form.mlwfEmployeeAmount.value = p.mlwfEmpAmount;
      if (form.mlwfEmployerAmount) form.mlwfEmployerAmount.value = p.mlwfErAmount;
      ctx.toast?.(`Loaded ${p.label} preset — click Save Rules to apply.`, "ok");
    };
  });
  el.querySelector("#rule-reset").onclick = async () => {
    const def = defaultDeductionConfig(fid, ruleSheet);
    const { id, ...data } = def;
    await ctx.saveDoc("deduction_configs", id, data);
    ctx.toast("Reset to 2026 statutory defaults", "ok");
  };
  el.querySelector("#rule-form").onsubmit = async (e) => {
    e.preventDefault();
    const f = e.target;
    const pfKeys = STANDARD_WAGE_COMPONENTS.map(([k]) => k).filter((k) => f.elements[`pf_comp_${k}`]?.checked);
    const esiKeys = STANDARD_WAGE_COMPONENTS.map(([k]) => k).filter((k) => f.elements[`esi_comp_${k}`]?.checked);
    const cleanedCustom = customList.map((c) => ({ ...c, label: String(c.label || "").trim() })).filter((c) => c.label);
    await ctx.saveDoc("deduction_configs", `${fid}_${ruleSheet}`, {
      firmId: fid, sheetType: ruleSheet,
      pfEnabled: f.pfEnabled.checked, pfStrictComplianceOnly: f.pfStrictComplianceOnly.checked,
      pfComponentsCsv: pfKeys.length ? pfKeys.join(",") : DEFAULT_PF_COMPONENTS,
      pfPercent: num(f.pfPercent.value), pfEmployerPercent: num(f.pfEmployerPercent.value), pfWageCap: num(f.pfWageCap.value),
      esicEnabled: f.esicEnabled.checked,
      esiComponentsCsv: esiKeys.length ? esiKeys.join(",") : DEFAULT_ESI_COMPONENTS,
      esicPercent: num(f.esicPercent.value), esicEmployerPercent: num(f.esicEmployerPercent.value), esicWageCap: num(f.esicWageCap.value), esicDailyExemptWage: num(f.esicDailyExemptWage.value),
      applyFiftyPctWageRule: f.applyFiftyPctWageRule.checked,
      customComponentsJson: serializeCustomComponents(cleanedCustom),
      ptrcEnabled: f.ptrcEnabled.checked, ptrcMode: f.ptrcMode.value, ptrcFixedAmount: num(f.ptrcFixedAmount.value),
      ptrcSlabLow: num(cfg.ptrcSlabLow, 7500), ptrcSlabMid: num(cfg.ptrcSlabMid, 10000), ptrcSlabMidAmt: num(cfg.ptrcSlabMidAmt, 175),
      ptrcSlabHighAmt: num(f.ptrcSlabHighAmt.value), ptrcFebAmount: num(f.ptrcFebAmount.value), ptrcFemaleExemption: num(f.ptrcFemaleExemption.value),
      mlwfEnabled: f.mlwfEnabled.checked, mlwfEmployeeAmount: num(f.mlwfEmployeeAmount.value), mlwfEmployerAmount: num(f.mlwfEmployerAmount.value),
      hoursPerDay: num(f.hoursPerDay.value, 8), otMultiplier: num(f.otMultiplier.value, 1), serviceChargePercent: num(f.serviceChargePercent.value, 8)
    });
    ctx.toast("Statutory rules & component matrix saved", "ok");
  };
}

// -------------------- 4. STATUTORY CHALLAN SUMMARY --------------------
export function renderChallan(el, ctx) {
  const firms = ctx.firms();
  const fid = ctx.firmId === ALL_FIRMS_ID ? firms[0].id : ctx.firmId;
  const cfg = cfgFor(ctx, fid, "COMPLIANCE");
  const advBal = advanceBalancesByEmployee(ctx.state.advances);
  const crew = ctx.state.employees.filter((e) => e.employmentStatus !== "INACTIVE" && e.firmId === fid && (ctx.site === ALL_SITES || String(e.siteLocation || "").toLowerCase() === ctx.site.toLowerCase()));
  const rows = crew.map((e) => {
    const att = ctx.state.attendance_entries.find((a) => a.employeeId === e.id && a.monthYear === ctx.month);
    return att && num(att.presentDays) > 0 ? calculateRow(e, att, cfg, "COMPLIANCE", ctx.month, advBal[e.id] || 0, ctx.resolveComplianceBreakup?.(e) || null) : null;
  }).filter(Boolean);

  const sum = (fn) => rows.reduce((s, r) => s + fn(r), 0);
  const pfEmp = sum((r) => r.pfEmp), pfEr = sum((r) => r.pfEr), pfCnt = rows.filter((r) => r.pfEmp > 0 || r.pfEr > 0).length;
  const esicEmp = sum((r) => r.esicEmp), esicEr = sum((r) => r.esicEr), esicCnt = rows.filter((r) => r.esicEmp > 0 || r.esicEr > 0).length;
  const ptrc = sum((r) => r.ptrc), ptrcCnt = rows.filter((r) => r.ptrc > 0).length;
  const mlwfEmp = sum((r) => r.mlwfEmp), mlwfEr = sum((r) => r.mlwfEr), mlwfCnt = rows.filter((r) => r.mlwfEmp > 0).length;
  const grandTotal = pfEmp + pfEr + esicEmp + esicEr + ptrc + mlwfEmp + mlwfEr;

  el.innerHTML = `
    <div class="hero-card">
      <div>
        <div class="small" style="opacity:.8">STATUTORY CHALLAN LIABILITY (${esc(monthLabel(ctx.month))})</div>
        <div class="hero-value">${formatInr(grandTotal)}</div>
        <div class="small" style="opacity:.85">${rows.length} billed workers • ${esc(ctx.site)} • ${isMlwfMonth(ctx.month) ? "MLWF Due Month" : "Non-MLWF Month"}</div>
      </div>
      <div class="row">
        <button class="btn" id="ch-csv">Export CSV</button>
        <button class="btn btn-primary" id="ch-print">Print Summary</button>
      </div>
    </div>

    <div class="grid-4">
      <div class="card"><div class="stat-label">EPFO PF (Due 15th)</div><div class="stat-value">${formatInr(pfEmp + pfEr)}</div><div class="small muted">${pfCnt} workers • Emp ${formatInr(pfEmp)} + Er ${formatInr(pfEr)}</div></div>
      <div class="card"><div class="stat-label">ESIC (Due 15th)</div><div class="stat-value">${formatInr(esicEmp + esicEr)}</div><div class="small muted">${esicCnt} workers • Emp ${formatInr(esicEmp)} + Er ${formatInr(esicEr)}</div></div>
      <div class="card"><div class="stat-label">MH PTRC (Due End Mo.)</div><div class="stat-value">${formatInr(ptrc)}</div><div class="small muted">${ptrcCnt} workers • Employee PT</div></div>
      <div class="card"><div class="stat-label">MLWF (Jun / Dec)</div><div class="stat-value">${formatInr(mlwfEmp + mlwfEr)}</div><div class="small muted">${mlwfCnt} workers • Emp ${formatInr(mlwfEmp)} + Er ${formatInr(mlwfEr)}</div></div>
    </div>

    <div class="card">
      <div class="card-header"><h3 class="card-title">Worker-Wise Compliance Breakdown</h3></div>
      <div class="table-wrap">
        <table>
          <thead><tr><th>Emp Code</th><th>Name</th><th>UAN / ESIC</th><th class="num">Gross</th><th class="num">PF (E+R)</th><th class="num">ESIC (E+R)</th><th class="num">PTRC</th><th class="num">MLWF</th><th class="num">Total</th></tr></thead>
          <tbody>
            ${rows.length ? rows.map((r) => `<tr>
              <td class="mono">${esc(r.employee.empCode || "")}</td>
              <td class="bold">${esc(r.employee.fullName || "")}</td>
              <td class="mono small muted">${esc(r.employee.uanNumber || "-")} / ${esc(r.employee.esiNumber || "-")}</td>
              <td class="num">${formatInr(r.grossEarnings)}</td>
              <td class="num">${formatInr(r.pfEmp + r.pfEr)}</td>
              <td class="num">${formatInr(r.esicEmp + r.esicEr)}</td>
              <td class="num">${formatInr(r.ptrc)}</td>
              <td class="num">${formatInr(r.mlwfEmp + r.mlwfEr)}</td>
              <td class="num bold">${formatInr(r.pfEmp + r.pfEr + r.esicEmp + r.esicEr + r.ptrc + r.mlwfEmp + r.mlwfEr)}</td>
            </tr>`).join("") : `<tr><td colspan="9" class="muted" style="text-align:center;padding:24px">No attendance logged for ${esc(monthLabel(ctx.month))}.</td></tr>`}
          </tbody>
        </table>
      </div>
    </div>
  `;

  el.querySelector("#ch-csv").onclick = () => {
    exportCsv(`Challan_${ctx.month}.csv`, [
      ["Emp Code", "Name", "UAN", "ESIC", "Gross", "PF Emp", "PF Er", "ESIC Emp", "ESIC Er", "PTRC", "MLWF Emp", "MLWF Er"],
      ...rows.map((r) => [r.employee.empCode, r.employee.fullName, r.employee.uanNumber, r.employee.esiNumber, Math.round(r.grossEarnings), r.pfEmp, r.pfEr, r.esicEmp, r.esicEr, r.ptrc, r.mlwfEmp, r.mlwfEr])
    ]);
    ctx.toast("Challan CSV downloaded", "ok");
  };
  el.querySelector("#ch-print").onclick = () => {
    ctx.printHtml(`<div class="print-sheet"><h2>Statutory Challan Summary — ${esc(monthLabel(ctx.month))}</h2><p>Total Liability: <strong>${formatInr(grandTotal)}</strong></p><table><thead><tr><th>Code</th><th>Name</th><th>Gross</th><th>PF E+R</th><th>ESIC E+R</th><th>PTRC</th><th>MLWF</th></tr></thead><tbody>${rows.map((r) => `<tr><td>${esc(r.employee.empCode)}</td><td>${esc(r.employee.fullName)}</td><td>${formatInr(r.grossEarnings)}</td><td>${formatInr(r.pfEmp + r.pfEr)}</td><td>${formatInr(r.esicEmp + r.esicEr)}</td><td>${formatInr(r.ptrc)}</td><td>${formatInr(r.mlwfEmp + r.mlwfEr)}</td></tr>`).join("")}</tbody></table></div>`);
  };
}

// -------------------- 5. CLRA STATUTORY REGISTERS --------------------
let clraTab = "XIII";

export function renderClraRegisters(el, ctx) {
  const firms = ctx.firms();
  const fid = ctx.firmId === ALL_FIRMS_ID ? firms[0].id : ctx.firmId;
  const firm = firms.find((f) => f.id === fid);
  const cfg = cfgFor(ctx, fid, "COMPLIANCE");
  const advBal = advanceBalancesByEmployee(ctx.state.advances);
  const crew = ctx.state.employees.filter((e) => e.firmId === fid && (ctx.site === ALL_SITES || String(e.siteLocation || "").toLowerCase() === ctx.site.toLowerCase()));
  const attMap = Object.fromEntries(ctx.state.attendance_entries.filter((a) => a.monthYear === ctx.month).map((a) => [a.employeeId, a]));

  const buildForm = (key) => {
    if (key === "XIII") return {
      title: "Form XIII — Register of Workmen Employed by Contractor",
      headers: ["Sl", "Name", "Father/Spouse", "Gender", "Designation", "Address", "DOJ", "Exit Date", "Reason", "Aadhaar"],
      rows: crew.map((e, i) => [i + 1, e.fullName, e.fatherOrSpouseName || "-", e.gender || "-", e.designation || "-", e.address || "-", e.dateOfJoining ? formatDisplayDate(e.dateOfJoining) : "-", e.dateOfExit ? formatDisplayDate(e.dateOfExit) : "-", e.exitReason || "-", maskAadhaar(e.aadhaarNumber) || "-"])
    };
    if (key === "XVII") return {
      title: "Form XVII — Register of Wages / Muster Roll",
      headers: ["Sl", "Code", "Name", "Designation", "Days", "OT Hrs", "Rate", "Basic", "OT Pay", "Gross", "PF", "ESIC", "PTRC", "Adv", "Net Pay"],
      rows: crew.filter((e) => num(attMap[e.id]?.presentDays) > 0).map((e, i) => {
        const r = calculateRow(e, attMap[e.id], cfg, "COMPLIANCE", ctx.month, advBal[e.id] || 0, ctx.resolveComplianceBreakup?.(e) || null);
        return [i + 1, e.empCode || "", e.fullName, e.designation || "", fmtNum(r.presentDays), fmtNum(r.otHours), Math.round(r.dailyRate), Math.round(r.basicWages), Math.round(r.otPay), Math.round(r.grossEarnings), r.pfEmp, r.esicEmp, r.ptrc, Math.round(r.advanceDeduction), Math.round(r.netPay)];
      })
    };
    if (key === "XXII") return {
      title: "Form XXII — Register of Advances",
      headers: ["Sl", "Date", "Name", "Site", "Type", "Mode", "Amount (₹)", "Note"],
      rows: ctx.state.advances.filter((a) => a.firmId === fid && (!ctx.month || a.monthYear === ctx.month)).map((a, i) => [i + 1, a.entryDate || "", a.employeeName || "", a.siteLocation || "", a.type || "ADVANCE", a.paymentMode || "", num(a.amount), a.note || ""])
    };
    return {
      title: "Form XXIII — Register of Overtime",
      headers: ["Sl", "Code", "Name", "Designation", "OT Hours", "OT Days", "OT Rate/hr", "OT Earnings (₹)"],
      rows: crew.filter((e) => num(attMap[e.id]?.otHours) > 0 || num(attMap[e.id]?.otDays) > 0).map((e, i) => {
        const r = calculateRow(e, attMap[e.id], cfg, "COMPLIANCE", ctx.month, 0, ctx.resolveComplianceBreakup?.(e) || null);
        return [i + 1, e.empCode || "", e.fullName, e.designation || "", fmtNum(r.otHours), fmtNum(r.otDays), fmtNum(r.otRate), Math.round(r.otPay)];
      })
    };
  };

  const active = buildForm(clraTab);

  el.innerHTML = `
    <div class="card">
      <div class="card-header">
        <div>
          <h3 class="card-title">CLRA Audit Registers — ${esc(firm?.companyName || "")}</h3>
          <div class="small muted">${esc(ctx.site)} • ${esc(monthLabel(ctx.month))}</div>
        </div>
        <div class="row">
          <button class="btn" id="clra-pack">Export 4-Form Audit Pack</button>
          <button class="btn" id="clra-xlsx">Export Excel</button>
          <button class="btn btn-primary" id="clra-print">Print PDF</button>
        </div>
      </div>

      <div class="row" style="margin-bottom:12px">
        ${[["XIII", "Form XIII (Workmen)"], ["XVII", "Form XVII (Wages)"], ["XXII", "Form XXII (Advances)"], ["XXIII", "Form XXIII (Overtime)"]].map(([k, lbl]) =>
          `<button class="chip ${clraTab === k ? "active" : ""}" data-clra="${k}">${lbl}</button>`).join("")}
      </div>

      <div class="small bold" style="margin-bottom:8px">${esc(active.title)} (${active.rows.length} rows)</div>
      <div class="table-wrap">
        <table>
          <thead><tr>${active.headers.map((h) => `<th>${esc(h)}</th>`).join("")}</tr></thead>
          <tbody>
            ${active.rows.length ? active.rows.map((r) => `<tr>${r.map((v) => `<td>${esc(v)}</td>`).join("")}</tr>`).join("") : `<tr><td colspan="${active.headers.length}" class="muted" style="text-align:center;padding:24px">No records available for this register in ${esc(monthLabel(ctx.month))}.</td></tr>`}
          </tbody>
        </table>
      </div>
    </div>
  `;

  el.querySelectorAll("[data-clra]").forEach((btn) => { btn.onclick = () => { clraTab = btn.dataset.clra; renderClraRegisters(el, ctx); }; });
  el.querySelector("#clra-xlsx").onclick = () => {
    exportXlsx(`CLRA_Form_${clraTab}_${ctx.month}.xlsx`, `Form ${clraTab}`, [active.headers, ...active.rows]);
    ctx.toast(`Form ${clraTab} Excel exported`, "ok");
  };
  el.querySelector("#clra-pack").onclick = () => {
    if (!window.XLSX) { ctx.toast("Excel library loading — try again", "err"); return; }
    const wb = window.XLSX.utils.book_new();
    for (const k of ["XIII", "XVII", "XXII", "XXIII"]) {
      const f = buildForm(k);
      window.XLSX.utils.book_append_sheet(wb, window.XLSX.utils.aoa_to_sheet([f.headers, ...f.rows]), `Form ${k}`);
    }
    window.XLSX.writeFile(wb, `CLRA_Audit_Pack_${firmShort(firm)}_${ctx.month}.xlsx`);
    ctx.toast("4-Form CLRA Audit Pack exported", "ok");
  };
  el.querySelector("#clra-print").onclick = () => {
    ctx.printHtml(`<div class="print-sheet"><h2>${esc(active.title)}</h2><p>${esc(firm?.companyName || "")} • ${esc(ctx.site)} • ${esc(monthLabel(ctx.month))}</p><table><thead><tr>${active.headers.map((h) => `<th>${esc(h)}</th>`).join("")}</tr></thead><tbody>${active.rows.map((r) => `<tr>${r.map((v) => `<td>${esc(v)}</td>`).join("")}</tr>`).join("")}</tbody></table></div>`);
  };
}

// -------------------- 6. COMPLIANCE VAULT & STATUTORY CALENDAR --------------------
export function renderComplianceVault(el, ctx) {
  const today = todayIso();
  const limit30 = new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10);
  const recs = ctx.state.compliance_records
    .filter((r) => inScope(r, ctx))
    .sort((a, b) => String(a.expiryDate || "9999").localeCompare(String(b.expiryDate || "9999")));

  const [y, m] = (ctx.month || todayIso().slice(0, 7)).split("-").map(Number);
  const nextM = m === 12 ? 1 : m + 1;
  const nextY = m === 12 ? y + 1 : y;
  const calDue = [
    { title: "EPFO ECR Filing & Payment", due: `${nextY}-${String(nextM).padStart(2, "0")}-15`, note: `15th of following month (for ${monthLabel(ctx.month)})` },
    { title: "ESIC Contribution Return", due: `${nextY}-${String(nextM).padStart(2, "0")}-15`, note: `15th of following month (for ${monthLabel(ctx.month)})` },
    { title: "MH PTRC Professional Tax", due: lastDayOfMonthIso(nextY, nextM), note: `Last day of following month (for ${monthLabel(ctx.month)})` },
    { title: "GST GSTR-1 / GSTR-3B", due: `${nextY}-${String(nextM).padStart(2, "0")}-20`, note: `11th / 20th of following month` }
  ];
  if (m === 6 || m === 12) calDue.push({ title: "MLWF Half-Yearly Return", due: `${nextY}-${String(nextM).padStart(2, "0")}-15`, note: "15th of July / January" });

  el.innerHTML = `
    <div class="grid-2">
      <div class="card">
        <div class="card-header">
          <h3 class="card-title">Licences, WC Policies &amp; Work Orders</h3>
          <button class="btn btn-primary btn-sm" id="comp-add">+ Add Record</button>
        </div>
        <div>
          ${recs.length ? recs.map((r) => {
            const exp = r.expiryDate || "";
            const isExp = exp && exp < today;
            const soon = exp && exp >= today && exp <= limit30;
            const pill = r.status === "FILED" ? "ok" : isExp ? "err" : soon ? "warn" : "info";
            return `<div class="list-row">
              <div style="min-width:0">
                <div class="bold">${esc(r.title || r.recordType)}</div>
                <div class="small muted">${esc(r.recordType)} • ${esc(r.siteLocation || "All")} • Ref: ${esc(r.referenceNumber || "-")} • Exp: <span class="mono">${esc(exp || "-")}</span></div>
                ${r.note ? `<div class="small muted">${esc(r.note)}</div>` : ""}
              </div>
              <div class="row" style="gap:4px">
                <span class="pill ${pill}">${isExp ? "EXPIRED" : soon ? "SOON" : esc(r.status || "ACTIVE")}</span>
                <button class="btn btn-sm" data-cedit="${esc(r.id)}">Edit</button>
                <button class="btn btn-sm btn-danger" data-cdel="${esc(r.id)}">Del</button>
              </div>
            </div>`;
          }).join("") : `<p class="muted small">No licences, WC policies, or work orders saved yet. Add them to receive 30-day expiry alerts.</p>`}
        </div>
      </div>

      <div class="card">
        <div class="card-header"><h3 class="card-title">Statutory Filing Calendar (${esc(monthLabel(ctx.month))})</h3></div>
        ${calDue.map((c) => `<div class="list-row">
          <div><div class="bold">${esc(c.title)}</div><div class="small muted">${esc(c.note)}</div></div>
          <span class="pill ${c.due < today ? "warn" : "info"} mono">${esc(c.due)}</span>
        </div>`).join("")}
      </div>
    </div>
  `;

  el.querySelector("#comp-add").onclick = () => openComplianceModal(ctx, null);
  el.querySelectorAll("[data-cedit]").forEach((btn) => { btn.onclick = () => openComplianceModal(ctx, ctx.state.compliance_records.find((r) => r.id === btn.dataset.cedit)); });
  el.querySelectorAll("[data-cdel]").forEach((btn) => {
    btn.onclick = async () => {
      const targetId = btn.dataset.cdel;
      const snap = (ctx.state.compliance_records || []).find((x) => x.id === targetId);
      const ok = await ctx.confirm({
        title: "Delete Compliance Record?",
        message: "This removes the compliance document from your vault.",
        confirmLabel: "Delete Record",
        danger: true
      });
      if (!ok) return;
      await ctx.deleteDoc("compliance_records", targetId);
      if (snap && ctx.toastUndo) {
        const { id: _id, userId: _u, createdAt: _c, updatedAt: _up, ...rest } = snap;
        ctx.toastUndo("Compliance record deleted", async () => {
          await ctx.saveDoc("compliance_records", targetId, rest);
          ctx.toast("Compliance record restored", "ok");
        });
      } else {
        ctx.toast("Compliance record deleted", "ok");
      }
    };
  });
}

function openComplianceModal(ctx, existing) {
  const firms = ctx.firms();
  const fid = existing?.firmId || (ctx.firmId !== ALL_FIRMS_ID ? ctx.firmId : firms[0].id);
  const siteList = sitesForFirm(firms.find((f) => f.id === fid), ctx.state.employees);
  const defSite = existing?.siteLocation || (ctx.site !== ALL_SITES ? ctx.site : (siteList[0] || ""));
  ctx.openModal(`
    <div class="row-between" style="margin-bottom:12px"><h3 style="margin:0">${existing ? "Edit" : "Add"} Compliance Record</h3><button type="button" class="btn btn-sm" id="m-close" data-close>Close</button></div>
    <form id="comp-form" class="form-grid">
      <div class="field"><label>Firm</label><select name="firmId">${firms.map((f) => `<option value="${esc(f.id)}" ${f.id === fid ? "selected" : ""}>${esc(f.companyName)}</option>`).join("")}</select></div>
      <div class="field"><label>Site</label><select name="siteLocation">${siteOptionsHtml(siteList, defSite)}</select></div>
      <div class="field"><label>Type</label><select name="recordType">${["LABOUR_LICENCE", "WC_POLICY", "WORK_ORDER", "GST_REG", "SAFETY_CERT", "GATE_PASS", "STATUTORY_FILING"].map((t) => `<option value="${t}" ${existing?.recordType === t ? "selected" : ""}>${t.replace(/_/g, " ")}</option>`).join("")}</select></div>
      <div class="field"><label>Title</label><input class="input" name="title" value="${esc(existing?.title || "")}" required /></div>
      <div class="field"><label>Reference / Policy #</label><input class="input mono" name="referenceNumber" value="${esc(existing?.referenceNumber || "")}" /></div>
      <div class="field"><label>Status</label><select name="status">${["ACTIVE", "EXPIRING", "EXPIRED", "FILED"].map((s) => `<option value="${s}" ${(existing?.status || "ACTIVE") === s ? "selected" : ""}>${s}</option>`).join("")}</select></div>
      <div class="field"><label>Issue Date</label><input class="input mono" type="date" name="issueDate" value="${esc(normalizeIsoDate(existing?.issueDate || todayIso()))}" /></div>
      <div class="field"><label>Expiry / Due Date</label><input class="input mono" type="date" name="expiryDate" value="${esc(normalizeIsoDate(existing?.expiryDate || ""))}" /></div>
      <div class="field"><label>Max Headcount</label><input class="input mono" type="number" name="maxHeadcount" value="${num(existing?.maxHeadcount)}" /></div>
      <div class="field"><label>Contract / Cover Value (₹)</label><input class="input mono" type="number" name="contractValue" value="${num(existing?.contractValue)}" /></div>
      <div class="field full"><label>Note</label><textarea class="input" name="note" rows="2">${esc(existing?.note || "")}</textarea></div>
      <div class="field full row" style="justify-content:flex-end"><button class="btn btn-primary" type="submit">Save Record</button></div>
    </form>
  `);
  const compForm = document.querySelector("#comp-form");
  wireFirmAndSiteDropdown(compForm.firmId, compForm.siteLocation, ctx, defSite);
  document.querySelector("#m-close").onclick = ctx.closeModal;
  compForm.onsubmit = async (e) => {
    e.preventDefault();
    const f = e.target;
    await ctx.saveDoc("compliance_records", existing?.id || `comp_${Date.now()}`, {
      firmId: f.firmId.value, siteLocation: f.siteLocation.value === "__ADD_NEW__" ? "" : canonicalSiteName(f.siteLocation.value), recordType: f.recordType.value,
      title: f.title.value.trim(), referenceNumber: f.referenceNumber.value.trim(),
      issueDate: f.issueDate.value, expiryDate: f.expiryDate.value,
      maxHeadcount: num(f.maxHeadcount.value), contractValue: num(f.contractValue.value),
      status: f.status.value, note: f.note.value.trim()
    });
    ctx.closeModal();
    ctx.toast("Compliance record saved", "ok");
  };
}

// -------------------- 7. SAFETY INCIDENTS & HSE REGISTER --------------------
export function renderIncidents(el, ctx) {
  const list = ctx.state.site_incidents
    .filter((i) => inScope(i, ctx))
    .sort((a, b) => String(b.incidentDate || "").localeCompare(String(a.incidentDate || "")));
  const openCnt = list.filter((i) => i.status !== "CLOSED").length;
  const majorCnt = list.filter((i) => ["MAJOR", "CRITICAL"].includes(i.severity) && i.status !== "CLOSED").length;

  el.innerHTML = `
    <div class="grid-3">
      <div class="card"><div class="stat-label">Total Incidents</div><div class="stat-value">${list.length}</div></div>
      <div class="card"><div class="stat-label">Open Investigations</div><div class="stat-value" style="color:var(--warn)">${openCnt}</div></div>
      <div class="card"><div class="stat-label">Major / Critical Open</div><div class="stat-value" style="color:var(--danger)">${majorCnt}</div></div>
    </div>

    <div class="card">
      <div class="card-header">
        <h3 class="card-title">Site Safety Incident &amp; HSE Register</h3>
        <button class="btn btn-primary" id="inc-add">+ Log Incident</button>
      </div>
      <div class="table-wrap">
        <table>
          <thead><tr><th>Date</th><th>Site</th><th>Category</th><th>Severity</th><th>Workers</th><th>Claim</th><th>Status</th><th>Actions</th></tr></thead>
          <tbody>
            ${list.length ? list.map((i) => `<tr>
              <td class="mono">${esc(i.incidentDate || "")}</td>
              <td>${esc(i.siteLocation || "")}</td>
              <td>${esc(i.category || "")}</td>
              <td><span class="pill ${["MAJOR", "CRITICAL"].includes(i.severity) ? "err" : i.severity === "MINOR" ? "warn" : "info"}">${esc(i.severity || "")}</span></td>
              <td>${esc(i.employeeNamesSummary || "-")}</td>
              <td>${esc(i.claimStatus || "NA")}</td>
              <td><span class="pill ${i.status === "CLOSED" ? "ok" : "warn"}">${esc(i.status || "OPEN")}</span></td>
              <td><div class="row" style="gap:4px">
                <button class="btn btn-sm" data-iedit="${esc(i.id)}">Edit</button>
                <button class="btn btn-sm btn-danger" data-idel="${esc(i.id)}">Del</button>
              </div></td>
            </tr>`).join("") : `<tr><td colspan="8" class="muted" style="text-align:center;padding:24px">Zero safety incidents recorded in this scope.</td></tr>`}
          </tbody>
        </table>
      </div>
    </div>
  `;

  el.querySelector("#inc-add").onclick = () => openIncidentModal(ctx, null);
  el.querySelectorAll("[data-iedit]").forEach((b) => { b.onclick = () => openIncidentModal(ctx, ctx.state.site_incidents.find((x) => x.id === b.dataset.iedit)); });
  el.querySelectorAll("[data-idel]").forEach((b) => {
    b.onclick = async () => {
      const targetId = b.dataset.idel;
      const snap = (ctx.state.site_incidents || []).find((x) => x.id === targetId);
      const ok = await ctx.confirm({
        title: "Delete HSE Incident?",
        message: "This removes the safety incident from your register.",
        confirmLabel: "Delete Incident",
        danger: true
      });
      if (!ok) return;
      await ctx.deleteDoc("site_incidents", targetId);
      if (snap && ctx.toastUndo) {
        const { id: _id, userId: _u, createdAt: _c, updatedAt: _up, ...rest } = snap;
        ctx.toastUndo("Incident deleted", async () => {
          await ctx.saveDoc("site_incidents", targetId, rest);
          ctx.toast("Incident restored", "ok");
        });
      } else {
        ctx.toast("Incident deleted", "ok");
      }
    };
  });
}

function openIncidentModal(ctx, existing) {
  const firms = ctx.firms();
  const fid = existing?.firmId || (ctx.firmId !== ALL_FIRMS_ID ? ctx.firmId : firms[0].id);
  const siteList = sitesForFirm(firms.find((f) => f.id === fid), ctx.state.employees);
  const defSite = existing?.siteLocation || (ctx.site !== ALL_SITES ? ctx.site : (siteList[0] || ""));
  ctx.openModal(`
    <div class="row-between" style="margin-bottom:12px"><h3 style="margin:0">${existing ? "Edit" : "Log"} Safety Incident</h3><button type="button" class="btn btn-sm" id="m-close" data-close>Close</button></div>
    <form id="inc-form" class="form-grid">
      <div class="field"><label>Firm</label><select name="firmId">${firms.map((f) => `<option value="${esc(f.id)}" ${f.id === fid ? "selected" : ""}>${esc(f.companyName)}</option>`).join("")}</select></div>
      <div class="field"><label>Site</label><select name="siteLocation" required>${siteOptionsHtml(siteList, defSite)}</select></div>
      <div class="field"><label>Incident Date</label><input class="input mono" type="date" name="incidentDate" value="${esc(normalizeIsoDate(existing?.incidentDate || todayIso()))}" required /></div>
      <div class="field"><label>Category</label><select name="category">${["INJURY", "NEAR_MISS", "SAFETY_VIOLATION", "CLIENT_COMPLAINT", "PROPERTY_DAMAGE", "DISCIPLINARY"].map((c) => `<option value="${c}" ${existing?.category === c ? "selected" : ""}>${c.replace(/_/g, " ")}</option>`).join("")}</select></div>
      <div class="field"><label>Severity</label><select name="severity">${["MINOR", "MODERATE", "MAJOR", "CRITICAL"].map((s) => `<option value="${s}" ${(existing?.severity || "MINOR") === s ? "selected" : ""}>${s}</option>`).join("")}</select></div>
      <div class="field"><label>ESIC / WC Claim</label><select name="claimStatus">${["NA", "PENDING", "FILED", "CLOSED"].map((s) => `<option value="${s}" ${(existing?.claimStatus || "NA") === s ? "selected" : ""}>${s}</option>`).join("")}</select></div>
      <div class="field"><label>Status</label><select name="status">${["OPEN", "INVESTIGATING", "CLOSED"].map((s) => `<option value="${s}" ${(existing?.status || "OPEN") === s ? "selected" : ""}>${s}</option>`).join("")}</select></div>
      <div class="field"><label>Affected Worker(s)</label><input class="input" name="employeeNamesSummary" value="${esc(existing?.employeeNamesSummary || "")}" placeholder="Name(s) or Emp Code" /></div>
      <div class="field full"><label>Description</label><textarea class="input" name="description" rows="2" required>${esc(existing?.description || "")}</textarea></div>
      <div class="field full"><label>Corrective Action Taken</label><textarea class="input" name="actionTaken" rows="2">${esc(existing?.actionTaken || "")}</textarea></div>
      <div class="field full row" style="justify-content:flex-end"><button class="btn btn-primary" type="submit">Save Incident</button></div>
    </form>
  `);
  const incForm = document.querySelector("#inc-form");
  wireFirmAndSiteDropdown(incForm.firmId, incForm.siteLocation, ctx, defSite);
  document.querySelector("#m-close").onclick = ctx.closeModal;
  incForm.onsubmit = async (e) => {
    e.preventDefault();
    const f = e.target;
    await ctx.saveDoc("site_incidents", existing?.id || `inc_${Date.now()}`, {
      firmId: f.firmId.value, siteLocation: f.siteLocation.value === "__ADD_NEW__" ? "" : canonicalSiteName(f.siteLocation.value),
      incidentDate: f.incidentDate.value, category: f.category.value,
      severity: f.severity.value, claimStatus: f.claimStatus.value,
      status: f.status.value, employeeIdsCsv: existing?.employeeIdsCsv || "",
      employeeNamesSummary: f.employeeNamesSummary.value.trim(),
      description: f.description.value.trim(), actionTaken: f.actionTaken.value.trim()
    });
    ctx.closeModal();
    ctx.toast("HSE incident saved", "ok");
  };
}

// -------------------- 8. BONUS (8.33%-20%) & GRATUITY --------------------
let bgState = { bonusPct: 8.33, fte1Yr: false, search: "" };

export function renderBonusGratuity(el, ctx) {
  const todayMs = Date.now();
  const crew = ctx.state.employees
    .filter((e) => e.employmentStatus !== "INACTIVE" && inScope(e, ctx) && matchesEmployeeQuery(e, bgState.search))
    .sort((a, b) => String(a.fullName || "").localeCompare(String(b.fullName || "")));

  const calc = crew.map((e) => {
    const rate = num(e.complianceDailyRate) || num(e.actualDailyRate);
    const monthly = rate * 26;
    const annualBasic = Math.min(monthly, 21000) * 12;
    const bonus = Math.round(annualBasic * (bgState.bonusPct / 100));
    const dojIso = normalizeIsoDate(e.dateOfJoining || "");
    const dojMs = /^\d{4}-\d{2}-\d{2}$/.test(dojIso) ? Date.parse(`${dojIso}T00:00:00Z`) : NaN;
    const years = Number.isFinite(dojMs) ? Math.max(0, (todayMs - dojMs) / (365.25 * 86400000)) : 0;
    const minYrs = bgState.fte1Yr ? 1 : 5;
    const eligible = years >= minYrs;
    const roundedYrs = years >= minYrs ? Math.round(years) : 0;
    const gratuity = eligible && rate > 0 ? Math.round((monthly * 15 * roundedYrs) / 26) : 0;
    return { e, rate, monthly, bonus, years, eligible, gratuity };
  });

  const totalBonus = calc.reduce((s, r) => s + r.bonus, 0);
  const totalGrat = calc.reduce((s, r) => s + r.gratuity, 0);

  el.innerHTML = `
    <div class="grid-3">
      <div class="card"><div class="stat-label">Bonus Provision (${bgState.bonusPct}%)</div><div class="stat-value">${formatInr(totalBonus)}</div><div class="small muted">${calc.length} active workers</div></div>
      <div class="card"><div class="stat-label">Gratuity Liability</div><div class="stat-value">${formatInr(totalGrat)}</div><div class="small muted">${calc.filter((r) => r.eligible).length} eligible (≥${bgState.fte1Yr ? 1 : 5} yr)</div></div>
      <div class="card"><div class="stat-label">Combined Provision</div><div class="stat-value" style="color:var(--primary)">${formatInr(totalBonus + totalGrat)}</div></div>
    </div>

    <div class="card">
      <div class="card-header">
        <div class="row">
          <input id="bg-search" class="input" placeholder="Search worker, code, site…" value="${esc(bgState.search)}" style="min-width:220px" />
          <label class="row small">Bonus % <input id="bg-pct" class="input mono" style="width:78px" type="number" step="0.01" min="8.33" max="20" value="${bgState.bonusPct}" /></label>
          <label class="row small"><input id="bg-fte" type="checkbox" ${bgState.fte1Yr ? "checked" : ""} /> FTE 1-Yr Eligibility</label>
        </div>
        <button class="btn" id="bg-export">Export Excel</button>
      </div>
      <div class="table-wrap">
        <table>
          <thead><tr><th>Code</th><th>Name</th><th>Site</th><th>DOJ</th><th class="num">Tenure</th><th class="num">Wage/Day</th><th class="num">Bonus (${bgState.bonusPct}%)</th><th class="num">Gratuity</th><th>Status</th></tr></thead>
          <tbody>
            ${calc.length ? calc.map((r) => `<tr>
              <td class="mono">${esc(r.e.empCode || "")}</td>
              <td class="bold">${esc(r.e.fullName || "")}</td>
              <td>${esc(r.e.siteLocation || "")}</td>
              <td class="mono">${esc(r.e.dateOfJoining ? formatDisplayDate(r.e.dateOfJoining) : "-")}</td>
              <td class="num">${r.years ? `${r.years.toFixed(1)}y` : "-"}</td>
              <td class="num">${r.rate ? formatInr(r.rate) : "-"}</td>
              <td class="num bold">${formatInr(r.bonus)}</td>
              <td class="num bold">${formatInr(r.gratuity)}</td>
              <td><span class="pill ${r.eligible ? "ok" : "warn"}">${r.eligible ? "ELIGIBLE" : "ACCRUING"}</span></td>
            </tr>`).join("") : `<tr><td colspan="9" class="muted" style="text-align:center;padding:24px">No workers match "${esc(bgState.search)}".</td></tr>`}
          </tbody>
        </table>
      </div>
    </div>
  `;

  el.querySelector("#bg-search").oninput = (e) => {
    const pos = e.target.selectionStart ?? e.target.value.length;
    bgState.search = e.target.value;
    renderBonusGratuity(el, ctx);
    const s = el.querySelector("#bg-search");
    if (s) { s.focus(); s.setSelectionRange(pos, pos); }
  };
  el.querySelector("#bg-pct").onchange = (e) => { bgState.bonusPct = Math.max(8.33, Math.min(20, num(e.target.value, 8.33))); renderBonusGratuity(el, ctx); };
  el.querySelector("#bg-fte").onchange = (e) => { bgState.fte1Yr = e.target.checked; renderBonusGratuity(el, ctx); };
  el.querySelector("#bg-export").onclick = () => {
    exportXlsx(`Bonus_Gratuity_${ctx.month}.xlsx`, "Bonus & Gratuity", [
      ["Emp Code", "Name", "Site", "DOJ", "Tenure (Yrs)", "Daily Rate", "Bonus %", "Annual Bonus", "Gratuity Eligible", "Gratuity"],
      ...calc.map((r) => [r.e.empCode, r.e.fullName, r.e.siteLocation, r.e.dateOfJoining, Number(r.years.toFixed(2)), r.rate, bgState.bonusPct, r.bonus, r.eligible ? "Yes" : "No", r.gratuity])
    ]);
    ctx.toast("Bonus & Gratuity Excel exported", "ok");
  };
}

// -------------------- 9. SETTINGS, FIRMS & COMPACT CHANGELOG --------------------
export function renderSettings(el, ctx) {
  const firms = ctx.firms();
  const latest = CHANGELOG[0];

  el.innerHTML = `
    <div class="grid-2">
      <div class="card">
        <h3 class="card-title" style="margin-bottom:10px">Appearance &amp; Cloud Sync</h3>
        <div class="row" style="margin-bottom:12px">
          ${["system", "light", "dark"].map((t) => `<button class="chip ${ctx.theme === t ? "active" : ""}" data-theme-set="${t}">${t[0].toUpperCase() + t.slice(1)}</button>`).join("")}
        </div>
        <div class="stat-tile col" style="gap:4px">
          <div class="small muted">Signed in account</div>
          <div class="bold">${esc(ctx.user?.displayName || ctx.user?.email || "Owner")}</div>
          <div class="small muted mono">${esc(ctx.user?.email || "")}</div>
          <div class="small" style="margin-top:4px">${esc(ctx.syncText())}</div>
        </div>
        <div class="row" style="margin-top:12px;justify-content:flex-end">
          <button class="btn btn-danger" id="btn-signout">Sign Out</button>
        </div>
      </div>

      <div class="card">
        <h3 class="card-title" style="margin-bottom:10px">Desktop App, Bookmark &amp; Launchers</h3>
        <div class="small muted" style="margin-bottom:10px">Keep CrewBook Desktop one click away in Chrome, Windows, or Mac with zero 404 errors:</div>
        <div class="stat-tile col" style="gap:6px;margin-bottom:10px">
          <div class="small muted">Permanent Desktop URL</div>
          <div class="mono bold small" style="word-break:break-all">https://sachinnwl.github.io/Crewbook/</div>
        </div>
        <div class="row" style="gap:8px;flex-wrap:wrap">
          <button type="button" class="btn btn-sm" id="btn-settings-copy-url">Copy Permanent Link</button>
          <button type="button" class="btn btn-primary btn-sm" id="btn-settings-install-bookmark">Bookmark &amp; PC Launchers</button>
        </div>
      </div>
    </div>

    <div class="card">
      <h3 class="card-title" style="margin-bottom:10px">What's New (v${esc(latest.versionName)} Build ${latest.versionCode})</h3>
      <details id="settings-changelog">
        <summary class="btn btn-sm" style="list-style:none;width:100%;justify-content:space-between">
          <span>View release notes &amp; changelog (${CHANGELOG.length} versions)</span>
          <span class="mono muted">▾</span>
        </summary>
        <div class="changelog-box" style="margin-top:10px">
          ${CHANGELOG.map((r) => `<div class="changelog-entry">
            <div class="row-between"><strong class="mono">v${esc(r.versionName)} (Build ${r.versionCode})</strong><span class="small muted">${esc(r.date)}</span></div>
            <ul>${r.changes.map((c) => `<li>${esc(c)}</li>`).join("")}</ul>
          </div>`).join("")}
        </div>
        <div class="small muted" style="text-align:center;margin-top:6px">Scroll inside box to view all releases</div>
      </details>
    </div>

    <div class="card">
      <div class="card-header" style="flex-wrap:wrap;gap:8px">
        <div>
          <h3 class="card-title">Firm Profiles &amp; Contract Sites (${firms.length})</h3>
          <div class="small muted">Add multiple independent firms — each has isolated invoices, parties, items, stock &amp; books.</div>
        </div>
        <div class="row" style="gap:8px">
          <button class="btn btn-primary btn-sm" id="btn-add-firm">+ Add New Firm</button>
          <button class="btn btn-sm" id="btn-clean-sites">Clean Site Typos &amp; Verify</button>
        </div>
      </div>
      <div class="grid-2">
        ${firms.map((f) => `<form class="stat-tile col" data-firmform="${esc(f.id)}" style="gap:8px">
          <div class="bold">${esc(f.companyName)} <span class="pill info mono">${esc(firmShort(f))}</span></div>
          <div class="field"><label>Company Name</label><input class="input" name="companyName" value="${esc(f.companyName || "")}" required /></div>
          <div class="field"><label>Short Code</label><input class="input mono" name="shortCode" value="${esc(f.shortCode || "")}" /></div>
          <div class="field"><label>Contract Sites (comma separated)</label><input class="input" name="sitesCsv" value="${esc(f.sitesCsv || "")}" /></div>
          <div class="field"><label>GST Number</label><input class="input mono" name="gstNumber" value="${esc(f.gstNumber || "")}" /></div>
          <div class="field"><label>PAN Number</label><input class="input mono" name="panNumber" value="${esc(f.panNumber || "")}" /></div>
          <div class="field"><label>Address</label><input class="input" name="address" value="${esc(f.address || "")}" /></div>
          <div class="row" style="justify-content:space-between;gap:8px">
            ${firms.length > 1 && f.id !== "utility_eng" && f.id !== "vedant_eng"
              ? `<button class="btn btn-danger btn-sm" type="button" data-firmdel="${esc(f.id)}" data-firmname="${esc(f.companyName)}">Remove</button>`
              : `<span></span>`}
            <button class="btn btn-primary btn-sm" type="submit">Save ${esc(firmShort(f))}</button>
          </div>
        </form>`).join("")}
      </div>
    </div>
  `;

  el.querySelectorAll("[data-theme-set]").forEach((btn) => {
    btn.onclick = () => { ctx.setTheme(btn.dataset.themeSet); renderSettings(el, ctx); };
  });
  el.querySelector("#btn-signout").onclick = () => ctx.signOut();
  el.querySelector("#btn-settings-copy-url")?.addEventListener("click", () => ctx.copyText("https://sachinnwl.github.io/Crewbook/", "Copied CrewBook Desktop URL!"));
  el.querySelector("#btn-settings-install-bookmark")?.addEventListener("click", () => ctx.openInstallBookmark?.());
  el.querySelector("#btn-add-firm")?.addEventListener("click", () => {
    openAddFirmModal(ctx, () => renderSettings(el, ctx));
  });
  el.querySelectorAll("[data-firmdel]").forEach((btn) => {
    btn.onclick = async () => {
      const fid = btn.dataset.firmdel;
      const fname = btn.dataset.firmname || fid;
      const ok = await ctx.confirm({
        title: `Remove "${fname}"?`,
        message: "Removes this firm from the firm switcher. Existing invoices or employees linked to its ID are not erased.",
        confirmLabel: "Remove Firm",
        danger: true
      });
      if (!ok) return;
      try {
        await ctx.deleteDoc("profile", fid);
        if (ctx.firmId === fid) ctx.setScope(ALL_FIRMS_ID, ALL_SITES);
        ctx.toast(`${fname} removed.`, "ok");
        renderSettings(el, ctx);
      } catch (err) {
        ctx.toast(`Could not remove firm: ${err.message}`, "err");
      }
    };
  });
  el.querySelector("#btn-clean-sites").onclick = async () => {
    const btn = el.querySelector("#btn-clean-sites");
    btn.disabled = true; btn.textContent = "Cleaning…";
    try { await ctx.cleanSiteTypos?.(true); } finally { btn.disabled = false; btn.textContent = "Clean Site Typos & Verify"; }
  };
  el.querySelectorAll("[data-firmform]").forEach((form) => {
    form.onsubmit = async (e) => {
      e.preventDefault();
      const fid = form.dataset.firmform;
      const existing = firms.find((f) => f.id === fid) || {};
      const cleanSites = [...new Set(String(form.sitesCsv.value || "").split(",").map(canonicalSiteName).filter(Boolean))].sort((a, b) => a.localeCompare(b)).join(", ");
      try {
        await ctx.saveDoc("profile", fid, {
          companyName: form.companyName.value.trim(),
          shortCode: form.shortCode.value.trim().toUpperCase(),
          ownerName: existing.ownerName || "",
          phone: existing.phone || "",
          email: existing.email || "",
          address: form.address.value.trim(),
          gstNumber: form.gstNumber.value.trim().toUpperCase(),
          panNumber: form.panNumber.value.trim().toUpperCase(),
          sitesCsv: cleanSites,
          defaultSlipFooter: existing.defaultSlipFooter || ""
        });
        ctx.toast("Firm profile synced to mobile", "ok");
      } catch (err) {
        ctx.toast(`Could not save firm: ${err.message}`, "err");
      }
    };
  });
}
