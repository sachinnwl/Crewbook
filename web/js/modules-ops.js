import {
  ALL_FIRMS_ID, ALL_SITES, esc, num, fmtNum, formatInr, todayIso, monthLabel, formatDisplayDate,
  matchesEmployeeQuery, advanceBalancesByEmployee, dailyRateFor, otHourlyRateFor,
  validateBankForPayout, exportXlsx, exportCsv, readSpreadsheetFile, firmShort
} from "./engines.js";

function inScope(ctx, item) {
  const fOk = ctx.firmId === ALL_FIRMS_ID || item.firmId === ctx.firmId;
  const sOk = ctx.site === ALL_SITES || String(item.siteLocation || "").trim().toLowerCase() === ctx.site.trim().toLowerCase();
  return fOk && sOk;
}

export function renderAdvances(el, ctx) {
  let search = "";
  const advBal = () => advanceBalancesByEmployee(ctx.state.advances);
  const draw = () => {
    const balances = advBal();
    const list = ctx.state.advances
      .filter((a) => inScope(ctx, a))
      .filter((a) => !search.trim() || [a.employeeName, a.siteLocation, a.note, a.paymentMode].some((v) => String(v || "").toLowerCase().includes(search.trim().toLowerCase())))
      .sort((a, b) => String(b.entryDate || "").localeCompare(String(a.entryDate || "")));
    const totalOut = Object.values(balances).filter((v) => v > 0).reduce((a, b) => a + b, 0);

    el.innerHTML = `
      <div class="card">
        <div class="row-between">
          <div><div class="stat-label">Total Advance Outstanding</div><div class="stat-value">${formatInr(totalOut)}</div></div>
          <div class="row">
            <input id="adv-search" class="input" value="${esc(search)}" placeholder="Search entries…" style="width:220px" />
            <button class="btn btn-sm" id="adv-bulk">Bulk Advance</button>
            <button class="btn btn-primary btn-sm" id="adv-add">+ Log Advance</button>
          </div>
        </div>
      </div>
      <div class="table-wrap">
        <table>
          <thead><tr><th>Date</th><th>Worker</th><th>Site</th><th>Type</th><th>Mode</th><th class="num">Amount</th><th class="num">Worker Bal</th><th>Note</th><th></th></tr></thead>
          <tbody>
            ${list.map((a) => `<tr>
              <td class="mono small">${esc(a.entryDate || a.monthYear)}</td>
              <td class="bold">${esc(a.employeeName)}</td>
              <td class="small">${esc(a.siteLocation)}</td>
              <td><span class="pill ${a.type === "RECOVERY" ? "ok" : "warn"}">${esc(a.type)}</span></td>
              <td class="small">${esc(a.paymentMode || "Cash")}</td>
              <td class="num bold">${formatInr(a.amount)}</td>
              <td class="num muted">${formatInr(balances[a.employeeId] || 0)}</td>
              <td class="small muted">${esc(a.note || "")}</td>
              <td class="num"><button class="btn btn-sm btn-danger" data-del="${esc(a.id)}">Delete</button></td>
            </tr>`).join("") || `<tr><td colspan="9" class="muted" style="text-align:center;padding:24px">No advance entries yet.</td></tr>`}
          </tbody>
        </table>
      </div>`;

    el.querySelector("#adv-search").oninput = (e) => {
      const pos = e.target.selectionStart ?? e.target.value.length;
      search = e.target.value;
      draw();
      const s = el.querySelector("#adv-search");
      if (s) { s.focus(); s.setSelectionRange(pos, pos); }
    };
    el.querySelectorAll("[data-del]").forEach((b) => b.onclick = async () => {
      if (!confirm("Delete this entry?")) return;
      try {
        await ctx.deleteDoc("advances", b.dataset.del);
        ctx.toast("Advance entry removed", "ok");
      } catch (err) { ctx.toast(`Delete failed: ${err.message}`, "err"); }
    });
    el.querySelector("#adv-add").onclick = () => {
      const workers = ctx.state.employees.filter((e) => e.employmentStatus !== "INACTIVE").sort((a, b) => a.fullName.localeCompare(b.fullName));
      ctx.openModal(`
        <div class="row-between" style="margin-bottom:10px"><h3 style="margin:0">Log Advance / Recovery</h3><button type="button" class="btn btn-sm" data-close>Close</button></div>
        <form id="adv-form" class="form-grid">
          <div class="field full">
            <label>Search &amp; Select Worker *</label>
            <input id="pick-q" class="input" placeholder="Type name, code, site, mobile…" />
            <select name="employeeId" id="pick-sel" required size="5" style="margin-top:6px">
              ${workers.map((w) => `<option value="${esc(w.id)}">${esc(w.fullName)} — ${esc(w.empCode)} (${esc(w.siteLocation)})</option>`).join("")}
            </select>
          </div>
          <div class="field"><label>Type</label><select name="type"><option value="ADVANCE">ADVANCE (Payout)</option><option value="RECOVERY">RECOVERY (Received)</option></select></div>
          <div class="field"><label>Amount (₹) *</label><input name="amount" type="number" step="1" min="1" required class="input mono" /></div>
          <div class="field"><label>Date</label><input name="entryDate" type="date" class="input" value="${todayIso()}" /></div>
          <div class="field"><label>Payment Mode</label><select name="paymentMode"><option>Cash</option><option>UPI</option><option>Bank Transfer</option></select></div>
          <div class="field full"><label>Note</label><input name="note" class="input" /></div>
          <div class="field full row" style="justify-content:flex-end"><button type="submit" class="btn btn-primary">Save Entry</button></div>
        </form>`);
      document.querySelector("#pick-q").oninput = (ev) => {
        const filtered = workers.filter((w) => matchesEmployeeQuery(w, ev.target.value));
        document.querySelector("#pick-sel").innerHTML = filtered.map((w) => `<option value="${esc(w.id)}">${esc(w.fullName)} — ${esc(w.empCode)} (${esc(w.siteLocation)})</option>`).join("");
      };
      document.querySelector("#adv-form").onsubmit = async (ev) => {
        ev.preventDefault();
        const fd = new FormData(ev.target);
        const emp = workers.find((w) => w.id === fd.get("employeeId"));
        if (!emp) return;
        const dt = fd.get("entryDate") || todayIso();
        await ctx.saveDoc("advances", `adv_${Date.now()}`, {
          employeeId: emp.id, employeeName: emp.fullName, firmId: emp.firmId,
          siteLocation: emp.siteLocation || "", monthYear: dt.slice(0, 7),
          entryDate: dt, type: fd.get("type"), amount: num(fd.get("amount")),
          paymentMode: fd.get("paymentMode"), sourceSlipId: "", note: String(fd.get("note") || "").trim()
        });
        ctx.closeModal();
        ctx.toast("Advance saved & synced!", "ok");
      };
    };
    el.querySelector("#adv-bulk").onclick = () => {
      const workers = ctx.state.employees.filter((e) => e.employmentStatus !== "INACTIVE" && inScope(ctx, e)).sort((a, b) => a.fullName.localeCompare(b.fullName));
      const checked = new Set();
      ctx.openModal(`
        <div class="row-between" style="margin-bottom:10px"><h3 style="margin:0">Fast Bulk Advance Payout</h3><button type="button" class="btn btn-sm" data-close>Close</button></div>
        <div class="row" style="margin-bottom:10px">
          <input id="bk-q" class="input" placeholder="Search workers…" style="flex:1" />
          <input id="bk-amt" type="number" min="1" class="input mono" placeholder="Amount ₹" style="width:130px" value="1000" />
          <select id="bk-mode"><option>Cash</option><option>UPI</option><option>Bank Transfer</option></select>
        </div>
        <div id="bk-list" style="max-height:280px;overflow-y:auto;border:1px solid var(--border);border-radius:10px"></div>
        <div class="row-between" style="margin-top:12px">
          <span id="bk-count" class="muted small">0 workers selected</span>
          <button type="button" class="btn btn-primary" id="bk-save" disabled>Log Bulk Advance</button>
        </div>`);
      const renderList = () => {
        const q = document.querySelector("#bk-q")?.value || "";
        const vis = workers.filter((w) => matchesEmployeeQuery(w, q));
        const listEl = document.querySelector("#bk-list");
        if (!listEl) return;
        listEl.innerHTML = vis.length ? vis.map((w) => `<label class="list-row clickable" style="padding:7px 10px">
          <span class="row"><input type="checkbox" data-bw="${esc(w.id)}" ${checked.has(w.id) ? "checked" : ""} /> <b>${esc(w.fullName)}</b> <span class="muted small">${esc(w.siteLocation)}</span></span>
          <span class="mono small">${esc(w.empCode)}</span>
        </label>`).join("") : `<div class="muted small" style="padding:16px;text-align:center">No matching workers</div>`;
        listEl.querySelectorAll("[data-bw]").forEach((c) => c.onchange = () => {
          c.checked ? checked.add(c.dataset.bw) : checked.delete(c.dataset.bw);
          const cnt = document.querySelector("#bk-count");
          if (cnt) cnt.textContent = `${checked.size} worker${checked.size === 1 ? "" : "s"} selected`;
          const btn = document.querySelector("#bk-save");
          if (btn) btn.disabled = !checked.size;
        });
      };
      renderList();
      document.querySelector("#bk-q").oninput = renderList;
      document.querySelector("#bk-save").onclick = async () => {
        const btn = document.querySelector("#bk-save");
        const amt = num(document.querySelector("#bk-amt").value);
        if (amt <= 0) { ctx.toast("Enter amount greater than ₹0", "err"); return; }
        btn.disabled = true;
        try {
          const mode = document.querySelector("#bk-mode").value;
          const dt = todayIso();
          const items = [...checked].map((id, i) => {
            const w = workers.find((x) => x.id === id);
            return { id: `adv_${Date.now()}_${i}`, data: { employeeId: w.id, employeeName: w.fullName, firmId: w.firmId, siteLocation: w.siteLocation || "", monthYear: dt.slice(0, 7), entryDate: dt, type: "ADVANCE", amount: amt, paymentMode: mode, sourceSlipId: "", note: "Bulk Advance" } };
          });
          await ctx.batchSave("advances", items);
          ctx.closeModal();
          ctx.toast(`Logged ${items.length} advances (${formatInr(amt)} each)!`, "ok");
        } catch (err) {
          ctx.toast(`Bulk advance failed: ${err.message}`, "err");
          btn.disabled = false;
        }
      };
    };
  };
  draw();
}

export function renderBankPayout(el, ctx) {
  const empById = Object.fromEntries(ctx.state.employees.map((e) => [e.id, e]));
  const slips = ctx.state.salary_slips.filter((s) => s.monthYear === ctx.month && s.paymentStatus === "PENDING" && inScope(ctx, s));
  const ready = [], blocked = [];
  slips.forEach((s) => {
    const e = empById[s.employeeId] || {};
    const err = validateBankForPayout(e.bankAccountNumber, e.ifscCode, s.netPay);
    (err ? blocked : ready).push({ slip: s, emp: e, err });
  });

  el.innerHTML = `
    <div class="card">
      <div class="row-between">
        <div><h3 class="card-title">Bank NEFT Payout — ${esc(monthLabel(ctx.month))}</h3><div class="muted small">${ready.length} ready (${formatInr(ready.reduce((a, r) => a + num(r.slip.netPay), 0))}) • ${blocked.length} blocked (missing/invalid bank or IFSC)</div></div>
        <div class="row">
          <button class="btn btn-primary btn-sm" id="bk-univ">Export Universal XLSX</button>
          <button class="btn btn-sm" id="bk-hdfc">HDFC CSV</button>
          <button class="btn btn-sm" id="bk-icici">ICICI CSV</button>
          <button class="btn btn-sm" id="bk-sbi">SBI CSV</button>
        </div>
      </div>
    </div>
    ${blocked.length ? `<div class="card"><h3 class="card-title" style="color:var(--danger);margin-bottom:8px">Blocked Slips (${blocked.length})</h3>
      ${blocked.map((b) => `<div class="list-row"><div><b>${esc(b.slip.employeeName)}</b> <span class="muted small">${esc(b.slip.siteLocation)}</span></div><span class="pill err">${esc(b.err)}</span></div>`).join("")}
    </div>` : ""}
    <div class="table-wrap"><table>
      <thead><tr><th>Beneficiary</th><th>Bank</th><th>Account No.</th><th>IFSC</th><th class="num">Amount</th></tr></thead>
      <tbody>${ready.map((r) => `<tr><td class="bold">${esc(r.slip.employeeName)}</td><td>${esc(r.emp.bankName || "")}</td><td class="mono">${esc(r.emp.bankAccountNumber)}</td><td class="mono">${esc(r.emp.ifscCode)}</td><td class="num bold">${formatInr(r.slip.netPay)}</td></tr>`).join("") || `<tr><td colspan="5" class="muted" style="text-align:center;padding:24px">No ready pending slips for this scope.</td></tr>`}</tbody>
    </table></div>`;

  const aoa = (bank) => {
    if (bank === "HDFC") return [["TxnType", "BeneficiaryCode", "AccountNo", "Amount", "BeneficiaryName", "IFSC", "Narration"], ...ready.map((r) => ["N", r.emp.empCode || "", r.emp.bankAccountNumber, Math.round(r.slip.netPay), r.slip.employeeName, r.emp.ifscCode, `Salary ${ctx.month}`])];
    return [["Beneficiary Name", "Account Number", "IFSC", "Bank Name", "Amount", "Site", "Narration"], ...ready.map((r) => [r.slip.employeeName, r.emp.bankAccountNumber, r.emp.ifscCode, r.emp.bankName || "", Math.round(r.slip.netPay), r.slip.siteLocation, `Salary ${ctx.month}`])];
  };
  el.querySelector("#bk-univ").onclick = () => exportXlsx(`NEFT_Universal_${ctx.month}.xlsx`, "NEFT", aoa("UNIV"));
  el.querySelector("#bk-hdfc").onclick = () => exportCsv(`NEFT_HDFC_${ctx.month}.csv`, aoa("HDFC"));
  el.querySelector("#bk-icici").onclick = () => exportCsv(`NEFT_ICICI_${ctx.month}.csv`, aoa("ICICI"));
  el.querySelector("#bk-sbi").onclick = () => exportCsv(`NEFT_SBI_${ctx.month}.csv`, aoa("SBI"));
}

export function renderRatesAndUploads(el, ctx, mode = "rates") {
  const firms = ctx.firms();
  const fid = ctx.firmId === ALL_FIRMS_ID ? firms[0].id : ctx.firmId;
  const crew = ctx.state.employees.filter((e) => e.employmentStatus !== "INACTIVE" && e.firmId === fid && (ctx.site === ALL_SITES || String(e.siteLocation || "").toLowerCase() === ctx.site.toLowerCase()));

  el.innerHTML = `
    <div class="card">
      <div class="row-between">
        <div><h3 class="card-title">${mode === "rates" ? "Daily & OT Rate Sheets (Excel Sync)" : "Mandays & OT Days Upload (Excel / CSV)"}</h3>
        <div class="muted small">Scope: ${esc(firms.find((f) => f.id === fid)?.companyName || "")} • ${esc(ctx.site)} • ${esc(monthLabel(ctx.month))} (${crew.length} crew)</div></div>
        <div class="row">
          <button type="button" class="btn btn-sm" id="ru-open-all">All-in-One Importer</button>
          <button type="button" class="btn btn-sm" id="ru-tpl">Download Template (.xlsx)</button>
          <label class="btn btn-primary btn-sm" style="margin:0;cursor:pointer">Upload Excel / CSV <input id="ru-file" type="file" accept=".xlsx,.xls,.csv" hidden /></label>
        </div>
      </div>
      <div id="ru-preview" style="margin-top:12px" class="muted small">Download the pre-filled template, update values in Excel, and upload back here to sync immediately with mobile.</div>
    </div>
    <div class="table-wrap"><table>
      <thead><tr><th>Code</th><th>Name</th><th>Site</th><th class="num">Actual Daily</th><th class="num">Actual OT/h</th><th class="num">Comp Daily</th><th class="num">Comp OT/h</th></tr></thead>
      <tbody>${crew.map((e) => `<tr><td class="mono">${esc(e.empCode)}</td><td class="bold">${esc(e.fullName)}</td><td>${esc(e.siteLocation)}</td><td class="num">${fmtNum(e.actualDailyRate)}</td><td class="num">${fmtNum(e.actualOtHourlyRate)}</td><td class="num">${fmtNum(e.complianceDailyRate)}</td><td class="num">${fmtNum(e.complianceOtHourlyRate)}</td></tr>`).join("")}</tbody>
    </table></div>`;

  el.querySelector("#ru-tpl").onclick = () => {
    if (mode === "rates") {
      exportXlsx(`Rates_${ctx.site}.xlsx`, "Rates", [["EmpCode", "FullName", "Site", "ActualDailyRate", "ActualOtHourlyRate", "ComplianceDailyRate", "ComplianceOtHourlyRate"], ...crew.map((e) => [e.empCode, e.fullName, e.siteLocation, num(e.actualDailyRate), num(e.actualOtHourlyRate), num(e.complianceDailyRate), num(e.complianceOtHourlyRate)])]);
    } else {
      const attMap = Object.fromEntries(ctx.state.attendance_entries.filter((a) => a.monthYear === ctx.month).map((a) => [a.employeeId, a]));
      exportXlsx(`Attendance_${ctx.site}_${ctx.month}.xlsx`, "Attendance", [["EmpCode", "FullName", "Site", "PresentDays", "OtDays"], ...crew.map((e) => [e.empCode, e.fullName, e.siteLocation, num(attMap[e.id]?.presentDays), num(attMap[e.id]?.otDays)])]);
    }
  };

  el.querySelector("#ru-open-all").onclick = () => ctx.navigate("importer");
  el.querySelector("#ru-file").onchange = async (ev) => {
    const file = ev.target.files?.[0];
    if (!file) return;
    let rows = [];
    try {
      rows = await readSpreadsheetFile(file);
    } catch (err) {
      ctx.toast(`Could not read file: ${err.message}`, "err");
      ev.target.value = "";
      return;
    } finally {
      ev.target.value = "";
    }
    const byCode = Object.fromEntries(crew.filter((e) => e.empCode).map((e) => [e.empCode.trim().toUpperCase(), e]));
    const byName = Object.fromEntries(crew.map((e) => [e.fullName.trim().toLowerCase(), e]));
    const hasVal = (v) => v !== undefined && v !== null && String(v).trim() !== "";
    const updates = [];
    for (const r of rows) {
      const code = String(r.EmpCode || r.Code || r.empCode || r["Emp Code"] || "").trim().toUpperCase();
      const name = String(r.FullName || r.Name || r.fullName || r["Full Name"] || "").trim().toLowerCase();
      const emp = byCode[code] || byName[name];
      if (!emp) continue;
      if (mode === "rates") {
        const patch = {};
        const aD = r.ActualDailyRate ?? r["Actual Daily Rate"];
        const aO = r.ActualOtHourlyRate ?? r["Actual OT Hourly Rate"];
        const cD = r.ComplianceDailyRate ?? r["Compliance Daily Rate"];
        const cO = r.ComplianceOtHourlyRate ?? r["Compliance OT Hourly Rate"];
        if (hasVal(aD)) patch.actualDailyRate = num(aD, emp.actualDailyRate);
        if (hasVal(aO)) patch.actualOtHourlyRate = num(aO, emp.actualOtHourlyRate);
        if (hasVal(cD)) patch.complianceDailyRate = num(cD, emp.complianceDailyRate);
        if (hasVal(cO)) patch.complianceOtHourlyRate = num(cO, emp.complianceOtHourlyRate);
        if (Object.keys(patch).length) updates.push({ id: emp.id, data: patch });
      } else {
        const pd = r.PresentDays ?? r.Mandays ?? r.Days ?? r["Present Days"];
        const od = r.OtDays ?? r.OTDays ?? r.OT ?? r["OT Days"];
        const data = { firmId: emp.firmId, firmName: emp.firmName, siteLocation: emp.siteLocation, employeeId: emp.id, employeeName: emp.fullName, empCode: emp.empCode || "", monthYear: ctx.month };
        let hasAny = false;
        if (hasVal(pd)) { data.presentDays = Math.min(31, Math.max(0, num(pd))); hasAny = true; }
        if (hasVal(od)) { data.otDays = Math.min(31, Math.max(0, num(od))); data.otHours = Math.round(data.otDays * 8 * 100) / 100; hasAny = true; }
        if (hasAny) updates.push({ id: `${ctx.month}_${emp.id}`, data });
      }
    }
    el.querySelector("#ru-preview").innerHTML = updates.length
      ? `Matched <b>${updates.length}</b> of ${rows.length} rows. <button type="button" class="btn btn-primary btn-sm" id="ru-apply">Apply &amp; Sync Now</button>`
      : `<span style="color:var(--danger)">0 matching workers found in this firm/site.</span>`;
    const btn = el.querySelector("#ru-apply");
    if (btn) btn.onclick = async () => {
      btn.disabled = true;
      try {
        await ctx.batchSave(mode === "rates" ? "employees" : "attendance_entries", updates);
        ctx.toast(`Synced ${updates.length} rows to cloud!`, "ok");
      } catch (err) {
        ctx.toast(`Sync failed: ${err.message}`, "err");
        btn.disabled = false;
      }
    };
  };
}

export function renderLifecycle(el, ctx) {
  let tab = "exits";
  const draw = () => {
    const portalPending = ctx.state.employees.filter((e) => (e.employmentStatus === "INACTIVE" || e.dateOfExit) && ((e.uanNumber && !e.epfoExitMarked) || (e.esiNumber && !e.esicExitMarked)));
    const transfers = [...ctx.state.worker_transfers].sort((a, b) => String(b.transferDate || "").localeCompare(String(a.transferDate || "")));
    const fnfs = [...ctx.state.exit_settlements].sort((a, b) => String(b.dateOfExit || "").localeCompare(String(a.dateOfExit || "")));
    el.innerHTML = `
      <div class="card">
        <div class="row-between">
          <div class="row">
            <button class="chip ${tab === "exits" ? "active" : ""}" data-t="exits">EPFO/ESIC Exits (${portalPending.length})</button>
            <button class="chip ${tab === "transfers" ? "active" : ""}" data-t="transfers">Transfers (${transfers.length})</button>
            <button class="chip ${tab === "fnf" ? "active" : ""}" data-t="fnf">F&amp;F Settlements (${fnfs.length})</button>
          </div>
          <div class="row">
            <button class="btn btn-sm" id="lc-transfer">+ Transfer Worker</button>
            <button class="btn btn-primary btn-sm" id="lc-fnf">+ New F&amp;F</button>
          </div>
        </div>
      </div>
      ${tab === "exits" ? `<div class="table-wrap"><table>
        <thead><tr><th>Worker</th><th>Site</th><th>Exit Date</th><th>UAN</th><th>ESIC IP</th><th>Actions</th></tr></thead>
        <tbody>${portalPending.map((e) => `<tr><td class="bold">${esc(e.fullName)}</td><td>${esc(e.siteLocation)}</td><td class="mono">${esc(e.dateOfExit || "—")}</td><td class="mono">${esc(e.uanNumber || "—")}</td><td class="mono">${esc(e.esiNumber || "—")}</td>
          <td class="row">${e.uanNumber && !e.epfoExitMarked ? `<button class="btn btn-sm" data-epfo="${esc(e.id)}">Mark EPFO</button>` : ""}${e.esiNumber && !e.esicExitMarked ? `<button class="btn btn-sm" data-esic="${esc(e.id)}">Mark ESIC</button>` : ""}</td></tr>`).join("") || `<tr><td colspan="6" class="muted" style="text-align:center;padding:24px">All EPFO/ESIC exits are up to date!</td></tr>`}</tbody>
      </table></div>` : tab === "transfers" ? `<div class="table-wrap"><table>
        <thead><tr><th>Date</th><th>Worker</th><th>From</th><th>To</th><th>Reason</th></tr></thead>
        <tbody>${transfers.map((t) => `<tr><td class="mono">${esc(t.transferDate)}</td><td class="bold">${esc(t.employeeName)}</td><td>${esc(t.fromSite)}</td><td>${esc(t.toSite)}</td><td>${esc(t.reason)}</td></tr>`).join("") || `<tr><td colspan="5" class="muted" style="text-align:center;padding:24px">No transfers logged yet.</td></tr>`}</tbody>
      </table></div>` : `<div class="table-wrap"><table>
        <thead><tr><th>Worker</th><th>Exit Date</th><th class="num">Dues</th><th class="num">Adv Ded</th><th class="num">PPE Ded</th><th class="num">Net F&amp;F</th><th>Status</th><th></th></tr></thead>
        <tbody>${fnfs.map((f) => `<tr><td class="bold">${esc(f.employeeName)}</td><td class="mono">${esc(f.dateOfExit)}</td><td class="num">${formatInr(num(f.pendingWages) + num(f.otPay) + num(f.bonusOrArrears))}</td><td class="num">${formatInr(f.advanceDeduction)}</td><td class="num">${formatInr(f.ppeDeduction)}</td><td class="num bold">${formatInr(f.netSettlement)}</td><td><span class="pill ${f.settlementStatus === "SETTLED" ? "ok" : "warn"}">${esc(f.settlementStatus)}</span></td>
          <td class="num"><button class="btn btn-sm" data-nd="${esc(f.id)}">No-Dues PDF</button> ${f.settlementStatus !== "SETTLED" ? `<button class="btn btn-success btn-sm" data-settle="${esc(f.id)}">Settle</button>` : ""}</td></tr>`).join("") || `<tr><td colspan="8" class="muted" style="text-align:center;padding:24px">No F&amp;F settlements yet.</td></tr>`}</tbody>
      </table></div>`}`;

    el.querySelectorAll("[data-t]").forEach((b) => b.onclick = () => { tab = b.dataset.t; draw(); });
    el.querySelectorAll("[data-epfo]").forEach((b) => b.onclick = async () => { await ctx.saveDoc("employees", b.dataset.epfo, { epfoExitMarked: true, epfoExitDate: todayIso() }); ctx.toast("EPFO exit marked!", "ok"); });
    el.querySelectorAll("[data-esic]").forEach((b) => b.onclick = async () => { await ctx.saveDoc("employees", b.dataset.esic, { esicExitMarked: true, esicExitDate: todayIso() }); ctx.toast("ESIC exit marked!", "ok"); });
    el.querySelectorAll("[data-settle]").forEach((b) => b.onclick = async () => { await ctx.saveDoc("exit_settlements", b.dataset.settle, { settlementStatus: "SETTLED", paymentDate: todayIso() }); ctx.toast("F&F marked Settled!", "ok"); });
    el.querySelectorAll("[data-nd]").forEach((b) => b.onclick = () => {
      const f = fnfs.find((x) => x.id === b.dataset.nd);
      ctx.printHtml(`<div class="print-sheet"><h2>Full &amp; Final Settlement / No-Dues Voucher</h2><p><b>Worker:</b> ${esc(f.employeeName)} (${esc(f.empCode)}) • <b>Site:</b> ${esc(f.siteLocation)} • <b>Exit:</b> ${esc(f.dateOfExit)} (${esc(f.exitReason)})</p><p>Pending Wages: ${formatInr(f.pendingWages)} | OT: ${formatInr(f.otPay)} | Bonus/Arrears: ${formatInr(f.bonusOrArrears)}</p><p>Advance Recovery: -${formatInr(f.advanceDeduction)} | Unreturned PPE: -${formatInr(f.ppeDeduction)} | Statutory/Other: -${formatInr(num(f.statutoryDeduction) + num(f.otherDeduction))}</p><h3>Net Settlement Payable: ${formatInr(f.netSettlement)} (${esc(f.settlementStatus)})</h3></div>`);
    });
    el.querySelector("#lc-transfer").onclick = () => {
      const workers = ctx.state.employees.filter((e) => e.employmentStatus !== "INACTIVE").sort((a, b) => a.fullName.localeCompare(b.fullName));
      ctx.openModal(`<div class="row-between" style="margin-bottom:10px"><h3 style="margin:0">Transfer Worker</h3><button type="button" class="btn btn-sm" data-close>Close</button></div>
        <form id="tr-form" class="form-grid">
          <div class="field full"><label>Worker *</label><input id="tr-q" class="input" placeholder="Search worker…" /><select name="employeeId" id="tr-sel" size="4" required>${workers.map((w) => `<option value="${esc(w.id)}">${esc(w.fullName)} (${esc(w.siteLocation)})</option>`).join("")}</select></div>
          <div class="field"><label>To Site *</label><input name="toSite" class="input" required /></div>
          <div class="field"><label>Date</label><input name="transferDate" type="date" class="input" value="${todayIso()}" /></div>
          <div class="field full"><label>Reason</label><input name="reason" class="input" value="Client Requirement" /></div>
          <div class="field full row" style="justify-content:flex-end"><button type="submit" class="btn btn-primary">Confirm Transfer</button></div>
        </form>`);
      document.querySelector("#tr-q").oninput = (ev) => { const f = workers.filter((w) => matchesEmployeeQuery(w, ev.target.value)); document.querySelector("#tr-sel").innerHTML = f.map((w) => `<option value="${esc(w.id)}">${esc(w.fullName)} (${esc(w.siteLocation)})</option>`).join(""); };
      document.querySelector("#tr-form").onsubmit = async (ev) => {
        ev.preventDefault(); const fd = new FormData(ev.target);
        const w = workers.find((x) => x.id === fd.get("employeeId")); if (!w) return;
        const toSite = String(fd.get("toSite")).trim(); const dt = fd.get("transferDate") || todayIso();
        await ctx.saveDoc("worker_transfers", `tr_${Date.now()}`, { employeeId: w.id, employeeName: w.fullName, empCode: w.empCode || "", fromFirmId: w.firmId, toFirmId: w.firmId, fromSite: w.siteLocation || "", toSite, transferDate: dt, reason: fd.get("reason") || "", note: "" });
        await ctx.saveDoc("employees", w.id, { siteLocation: toSite, lastTransferDate: dt });
        ctx.closeModal(); ctx.toast("Worker transferred & synced!", "ok");
      };
    };
    el.querySelector("#lc-fnf").onclick = () => {
      const workers = [...ctx.state.employees].sort((a, b) => a.fullName.localeCompare(b.fullName));
      const balances = advanceBalancesByEmployee(ctx.state.advances);
      ctx.openModal(`<div class="row-between" style="margin-bottom:10px"><h3 style="margin:0">New F&amp;F Settlement</h3><button type="button" class="btn btn-sm" data-close>Close</button></div>
        <form id="fnf-form" class="form-grid">
          <div class="field full"><label>Worker *</label><input id="fnf-q" class="input" placeholder="Search worker…" /><select name="employeeId" id="fnf-sel" size="4" required>${workers.map((w) => `<option value="${esc(w.id)}">${esc(w.fullName)} (${esc(w.siteLocation)})</option>`).join("")}</select></div>
          <div class="field"><label>Exit Date</label><input name="dateOfExit" type="date" class="input" value="${todayIso()}" /></div>
          <div class="field"><label>Reason</label><select name="exitReason"><option>Resigned</option><option>Terminated</option><option>Absconded</option><option>Site Closed</option><option>Contract Ended</option></select></div>
          <div class="field"><label>Pending Wages (₹)</label><input name="pendingWages" type="number" class="input mono" value="0" /></div>
          <div class="field"><label>OT Pay (₹)</label><input name="otPay" type="number" class="input mono" value="0" /></div>
          <div class="field"><label>Advance Deduction (₹)</label><input name="advanceDeduction" id="fnf-adv" type="number" class="input mono" value="0" /></div>
          <div class="field"><label>Unreturned PPE Deduction (₹)</label><input name="ppeDeduction" id="fnf-ppe" type="number" class="input mono" value="0" /></div>
          <div class="field full row" style="justify-content:flex-end"><button type="submit" class="btn btn-primary">Create F&amp;F</button></div>
        </form>`);
      const sel = document.querySelector("#fnf-sel");
      const prefillFnf = () => {
        const id = sel.value;
        document.querySelector("#fnf-adv").value = id ? Math.max(0, Math.round(balances[id] || 0)) : 0;
        const ppeCost = id ? ctx.state.ppe_issues.filter((p) => p.employeeId === id && p.status === "ISSUED").reduce((a, p) => a + num(p.quantity, 1) * num(p.unitCost), 0) : 0;
        document.querySelector("#fnf-ppe").value = Math.round(ppeCost);
      };
      sel.onchange = prefillFnf;
      if (workers.length) { sel.selectedIndex = 0; prefillFnf(); }
      document.querySelector("#fnf-q").oninput = (ev) => { const f = workers.filter((w) => matchesEmployeeQuery(w, ev.target.value)); sel.innerHTML = f.map((w) => `<option value="${esc(w.id)}">${esc(w.fullName)} (${esc(w.siteLocation)})</option>`).join(""); if (f.length) { sel.selectedIndex = 0; prefillFnf(); } };
      document.querySelector("#fnf-form").onsubmit = async (ev) => {
        ev.preventDefault(); const fd = new FormData(ev.target);
        const w = workers.find((x) => x.id === fd.get("employeeId")); if (!w) return;
        const pw = num(fd.get("pendingWages")), ot = num(fd.get("otPay")), adv = num(fd.get("advanceDeduction")), ppe = num(fd.get("ppeDeduction"));
        await ctx.saveDoc("exit_settlements", `fnf_${Date.now()}`, {
          employeeId: w.id, employeeName: w.fullName, empCode: w.empCode || "", firmId: w.firmId, siteLocation: w.siteLocation || "",
          dateOfJoining: w.dateOfJoining || "", dateOfExit: fd.get("dateOfExit") || todayIso(), exitReason: fd.get("exitReason"),
          pendingWages: pw, otPay: ot, bonusOrArrears: 0, advanceDeduction: adv, ppeDeduction: ppe, statutoryDeduction: 0, otherDeduction: 0,
          netSettlement: pw + ot - adv - ppe, settlementStatus: "PENDING", paymentDate: "", paymentMode: "Bank Transfer", settledPpeIdsCsv: "", advanceRecoveryLogged: false, remarks: ""
        });
        await ctx.saveDoc("employees", w.id, { employmentStatus: "INACTIVE", dateOfExit: fd.get("dateOfExit") || todayIso(), exitReason: fd.get("exitReason") });
        ctx.closeModal(); ctx.toast("F&F created & worker marked inactive!", "ok");
      };
    };
  };
  draw();
}

export function renderPpeLog(el, ctx) {
  const issues = ctx.state.ppe_issues.filter((p) => inScope(ctx, p)).sort((a, b) => String(b.issueDate || "").localeCompare(String(a.issueDate || "")));
  el.innerHTML = `<div class="card row-between"><div><h3 class="card-title">PPE &amp; Uniform Log</h3><div class="muted small">${issues.filter((p) => p.status === "ISSUED").length} currently issued</div></div><button class="btn btn-primary btn-sm" id="ppe-add">+ Issue PPE</button></div>
    <div class="table-wrap"><table><thead><tr><th>Date</th><th>Worker</th><th>Site</th><th>Item</th><th class="num">Qty</th><th class="num">Cost</th><th>Status</th><th></th></tr></thead>
    <tbody>${issues.map((p) => `<tr><td class="mono small">${esc(p.issueDate)}</td><td class="bold">${esc(p.employeeName)}</td><td class="small">${esc(p.siteLocation)}</td><td>${esc(p.itemLabel || p.category)}</td><td class="num">${num(p.quantity, 1)}</td><td class="num">${formatInr(num(p.quantity, 1) * num(p.unitCost))}</td><td><span class="pill ${p.status === "RETURNED" ? "ok" : p.status === "ISSUED" ? "warn" : "err"}">${esc(p.status)}</span></td>
      <td class="num">${p.status === "ISSUED" ? `<button class="btn btn-sm" data-ret="${esc(p.id)}">Return</button>` : ""}</td></tr>`).join("") || `<tr><td colspan="8" class="muted" style="text-align:center;padding:24px">No PPE issued yet.</td></tr>`}</tbody></table></div>`;
  el.querySelectorAll("[data-ret]").forEach((b) => b.onclick = async () => { await ctx.saveDoc("ppe_issues", b.dataset.ret, { status: "RETURNED", returnDate: todayIso() }); ctx.toast("Marked returned!", "ok"); });
  el.querySelector("#ppe-add").onclick = () => {
    const workers = ctx.state.employees.filter((e) => e.employmentStatus !== "INACTIVE").sort((a, b) => a.fullName.localeCompare(b.fullName));
    ctx.openModal(`<div class="row-between" style="margin-bottom:10px"><h3 style="margin:0">Issue PPE / Uniform</h3><button type="button" class="btn btn-sm" data-close>Close</button></div>
      <form id="ppe-form" class="form-grid">
        <div class="field full"><label>Worker *</label><input id="ppe-q" class="input" placeholder="Search worker…" /><select name="employeeId" id="ppe-sel" size="4" required>${workers.map((w) => `<option value="${esc(w.id)}">${esc(w.fullName)} (${esc(w.siteLocation)})</option>`).join("")}</select></div>
        <div class="field"><label>Category</label><select name="category"><option>Helmet</option><option>Safety Shoes</option><option>Jacket</option><option>Gloves</option><option>Uniform</option><option>ID Badge</option><option>Tool</option><option>Other</option></select></div>
        <div class="field"><label>Item Label</label><input name="itemLabel" class="input" placeholder="e.g. Steel-toe Size 8" /></div>
        <div class="field"><label>Qty</label><input name="quantity" type="number" min="1" class="input mono" value="1" /></div>
        <div class="field"><label>Unit Cost (₹)</label><input name="unitCost" type="number" min="0" class="input mono" value="0" /></div>
        <div class="field full row" style="justify-content:flex-end"><button type="submit" class="btn btn-primary">Save Issue</button></div>
      </form>`);
    document.querySelector("#ppe-q").oninput = (ev) => { const f = workers.filter((w) => matchesEmployeeQuery(w, ev.target.value)); document.querySelector("#ppe-sel").innerHTML = f.map((w) => `<option value="${esc(w.id)}">${esc(w.fullName)} (${esc(w.siteLocation)})</option>`).join(""); };
    document.querySelector("#ppe-form").onsubmit = async (ev) => {
      ev.preventDefault(); const fd = new FormData(ev.target);
      const w = workers.find((x) => x.id === fd.get("employeeId")); if (!w) return;
      await ctx.saveDoc("ppe_issues", `ppe_${Date.now()}`, { firmId: w.firmId, employeeId: w.id, employeeName: w.fullName, siteLocation: w.siteLocation || "", category: fd.get("category"), itemLabel: String(fd.get("itemLabel") || "").trim(), quantity: Math.max(1, num(fd.get("quantity"), 1)), unitCost: num(fd.get("unitCost")), issueDate: todayIso(), returnDate: "", status: "ISSUED", note: "" });
      ctx.closeModal(); ctx.toast("PPE issued!", "ok");
    };
  };
}

export function renderHiringBoard(el, ctx) {
  const reqs = ctx.state.job_requisitions.filter((r) => inScope(ctx, r));
  const cands = ctx.state.candidates.filter((c) => ctx.firmId === ALL_FIRMS_ID || c.firmId === ctx.firmId);
  el.innerHTML = `
    <div class="grid-2">
      <div class="card">
        <div class="card-header"><h3 class="card-title">Open Requisitions (${reqs.length})</h3><button class="btn btn-primary btn-sm" id="hr-add-req">+ Need</button></div>
        ${reqs.map((r) => `<div class="list-row"><div><b>${esc(r.roleTrade)}</b> <span class="pill ${r.urgency === "URGENT" ? "err" : "info"}">${esc(r.urgency)}</span><div class="muted small">${esc(r.siteLocation)} • ${num(r.headcountFilled)}/${num(r.headcountNeeded)} filled</div></div><span class="mono small">${formatInr(r.dailyRateBudget)}/d</span></div>`).join("") || `<p class="muted small">No open requisitions.</p>`}
      </div>
      <div class="card">
        <div class="card-header"><h3 class="card-title">Candidates (${cands.length})</h3><button class="btn btn-primary btn-sm" id="hr-add-cand">+ Candidate</button></div>
        ${cands.map((c) => `<div class="list-row"><div><b>${esc(c.fullName)}</b><div class="muted small">${esc(c.skillTrade)} • ${esc(c.preferredSite)} • ${esc(c.mobileNumber || "—")}</div></div><span class="pill info">${esc(c.stage)}</span></div>`).join("") || `<p class="muted small">No candidates added yet.</p>`}
      </div>
    </div>`;
  el.querySelector("#hr-add-req").onclick = () => {
    const f = ctx.firms()[0];
    ctx.openModal(`<div class="row-between" style="margin-bottom:10px"><h3 style="margin:0">Add Manpower Requisition</h3><button type="button" class="btn btn-sm" data-close>Close</button></div><form id="req-f" class="form-grid">
      <div class="field"><label>Role / Trade *</label><input name="roleTrade" class="input" required /></div>
      <div class="field"><label>Site</label><input name="siteLocation" class="input" value="${esc(ctx.site === ALL_SITES ? "" : ctx.site)}" /></div>
      <div class="field"><label>Headcount Needed</label><input name="headcountNeeded" type="number" min="1" class="input" value="1" /></div>
      <div class="field"><label>Daily Rate Budget (₹)</label><input name="dailyRateBudget" type="number" class="input" value="600" /></div>
      <div class="field"><label>Urgency</label><select name="urgency"><option>NORMAL</option><option>URGENT</option></select></div>
      <div class="field full row" style="justify-content:flex-end"><button type="button" class="btn" data-close>Cancel</button><button type="submit" class="btn btn-primary">Save</button></div></form>`);
    document.querySelector("#req-f").onsubmit = async (ev) => {
      ev.preventDefault(); const fd = new FormData(ev.target);
      await ctx.saveDoc("job_requisitions", `req_${Date.now()}`, { firmId: ctx.firmId === ALL_FIRMS_ID ? f.id : ctx.firmId, siteLocation: fd.get("siteLocation") || "", roleTrade: fd.get("roleTrade"), headcountNeeded: Math.max(1, num(fd.get("headcountNeeded"), 1)), headcountFilled: 0, dailyRateBudget: num(fd.get("dailyRateBudget")), urgency: fd.get("urgency"), targetDate: "", status: "OPEN", note: "" });
      ctx.closeModal(); ctx.toast("Requisition added!", "ok");
    };
  };
  el.querySelector("#hr-add-cand").onclick = () => {
    const f = ctx.firms()[0];
    ctx.openModal(`<div class="row-between" style="margin-bottom:10px"><h3 style="margin:0">Add Candidate</h3><button type="button" class="btn btn-sm" data-close>Close</button></div><form id="cn-f" class="form-grid">
      <div class="field"><label>Full Name *</label><input name="fullName" class="input" required /></div>
      <div class="field"><label>Mobile</label><input name="mobileNumber" class="input" /></div>
      <div class="field"><label>Skill / Trade</label><input name="skillTrade" class="input" /></div>
      <div class="field"><label>Preferred Site</label><input name="preferredSite" class="input" /></div>
      <div class="field full row" style="justify-content:flex-end"><button type="button" class="btn" data-close>Cancel</button><button type="submit" class="btn btn-primary">Save</button></div></form>`);
    document.querySelector("#cn-f").onsubmit = async (ev) => {
      ev.preventDefault(); const fd = new FormData(ev.target);
      await ctx.saveDoc("candidates", `cand_${Date.now()}`, { firmId: ctx.firmId === ALL_FIRMS_ID ? f.id : ctx.firmId, requisitionId: "", fullName: fd.get("fullName"), mobileNumber: fd.get("mobileNumber") || "", skillTrade: fd.get("skillTrade") || "", preferredSite: fd.get("preferredSite") || "", expectedDailyRate: 0, kycReady: false, stage: "NEW", hiredEmployeeId: "", note: "" });
      ctx.closeModal(); ctx.toast("Candidate added!", "ok");
    };
  };
}

export function renderHrLetters(el, ctx) {
  let type = "OFFER", q = "";
  const selected = new Set();
  const draw = () => {
    const workers = ctx.state.employees.filter((e) => inScope(ctx, e) && matchesEmployeeQuery(e, q)).sort((a, b) => a.fullName.localeCompare(b.fullName));
    el.innerHTML = `<div class="card">
      <div class="row-between">
        <div class="row">${[["OFFER", "Offer Letter"], ["EXPERIENCE", "Experience Cert"], ["GATE_PASS", "Plant Gate Pass"]].map(([k, l]) => `<button class="chip ${type === k ? "active" : ""}" data-lt="${k}">${l}</button>`).join("")}</div>
        <button class="btn btn-primary btn-sm" id="lt-print" ${selected.size ? "" : "disabled"}>Print PDF (${selected.size})</button>
      </div>
      <input id="lt-q" class="input" value="${esc(q)}" placeholder="Search workers by name, code, site…" style="width:100%;margin-top:10px" />
    </div>
    <div class="card" style="max-height:460px;overflow-y:auto">
      ${workers.map((w) => `<label class="list-row clickable"><span class="row"><input type="checkbox" data-lw="${esc(w.id)}" ${selected.has(w.id) ? "checked" : ""} /> <b>${esc(w.fullName)}</b> <span class="muted small">${esc(w.designation || "Worker")} • ${esc(w.siteLocation)}</span></span><span class="mono small">${esc(w.empCode)}</span></label>`).join("")}
    </div>`;
    el.querySelectorAll("[data-lt]").forEach((b) => b.onclick = () => { type = b.dataset.lt; draw(); });
    el.querySelector("#lt-q").oninput = (ev) => {
      const pos = ev.target.selectionStart ?? ev.target.value.length;
      q = ev.target.value;
      draw();
      const i = el.querySelector("#lt-q");
      if (i) { i.focus(); i.setSelectionRange(pos, pos); }
    };
    el.querySelectorAll("[data-lw]").forEach((c) => c.onchange = () => {
      c.checked ? selected.add(c.dataset.lw) : selected.delete(c.dataset.lw);
      const pbtn = el.querySelector("#lt-print");
      if (pbtn) { pbtn.disabled = !selected.size; pbtn.textContent = `Print PDF (${selected.size})`; }
    });
    el.querySelector("#lt-print").onclick = () => {
      const list = ctx.state.employees.filter((e) => selected.has(e.id));
      if (!list.length) return;
      const html = type === "GATE_PASS"
        ? `<div class="print-sheet"><h2>Plant Gate Pass Request — ${esc(list[0].firmName)}</h2><p>Date: ${formatDisplayDate(todayIso())}</p><table><thead><tr><th>#</th><th>Name</th><th>Code</th><th>Site</th><th>Designation</th><th>Aadhaar</th></tr></thead><tbody>${list.map((w, i) => `<tr><td>${i + 1}</td><td>${esc(w.fullName)}</td><td>${esc(w.empCode)}</td><td>${esc(w.siteLocation)}</td><td>${esc(w.designation)}</td><td>${esc(w.aadhaarNumber || "—")}</td></tr>`).join("")}</tbody></table></div>`
        : list.map((w) => `<div class="print-sheet"><h2>${esc(w.firmName)}</h2><h3>${type === "OFFER" ? "Offer / Deployment Letter" : "Experience & Relieving Certificate"}</h3><p>Date: ${formatDisplayDate(todayIso())}</p><p>This is to certify that <b>${esc(w.fullName)}</b> (Emp Code: ${esc(w.empCode)}, Designation: ${esc(w.designation || "Worker")}) ${type === "OFFER" ? `is offered deployment at <b>${esc(w.siteLocation)}</b> at a daily wage rate of <b>${formatInr(w.actualDailyRate)}</b>.` : `worked with us at <b>${esc(w.siteLocation)}</b> from <b>${esc(w.dateOfJoining ? formatDisplayDate(w.dateOfJoining) : "—")}</b> to <b>${esc(w.dateOfExit ? formatDisplayDate(w.dateOfExit) : formatDisplayDate(todayIso()))}</b>.`}</p><p style="margin-top:40px">Authorized Signatory<br/>${esc(w.firmName)}</p></div>`).join("");
      ctx.printHtml(html);
    };
  };
  draw();
}
