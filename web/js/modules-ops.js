import {
  ALL_FIRMS_ID, ALL_SITES, esc, num, fmtNum, formatInr, todayIso, monthLabel, formatDisplayDate, normalizeIsoDate,
  DEFAULT_SKILL_LEVELS, findSkillLevel, normSkillKey, skillMatchesScope, skillScopeRank, isSkillFirmSpecific, isSkillSiteSpecific,
  normalizeBreakup, breakupTotal, isBreakupConfigured, emptyBreakup, breakupSummaryText, isWorkerOutOfSyncWithSkill,
  skillScopeBadge, scopedPresetSkillId, canonicalSiteName, sitesForFirm, allSitesList,
  matchesEmployeeQuery, advanceBalancesByEmployee, dailyRateFor, otHourlyRateFor,
  validateBankForPayout, validateLetterReadiness, buildHrLetterHtml, buildHrLetterRef,
  computeRateDelta, formatRevisionLogEntry, resolveEffectiveDesignation,
  parseCustomComponents, defaultDeductionConfig,
  exportXlsx, exportCsv, readSpreadsheetFile, firmShort, matchEmployeeFuzzy
} from "./engines.js";

function siteOptionsHtml(sites, selected) {
  const canonSel = canonicalSiteName(selected || "");
  const list = [...new Set([...sites.map(canonicalSiteName).filter(Boolean), ...(canonSel ? [canonSel] : [])])].sort((a, b) => a.localeCompare(b));
  return `${list.map((s) => `<option value="${esc(s)}" ${s.toLowerCase() === canonSel.toLowerCase() ? "selected" : ""}>${esc(s)}</option>`).join("")}<option value="__ADD_NEW__">+ Add New Site…</option>`;
}

function wireSiteAddSelect(selectEl, ctx, firmIdGetter) {
  if (!selectEl) return;
  selectEl.addEventListener("change", async () => {
    if (selectEl.value !== "__ADD_NEW__") return;
    const raw = await ctx.prompt({
      title: "Add New Site",
      label: "Site name",
      placeholder: "e.g. Everest Tower",
      helper: "Auto-formatted to clean Title Case across CrewBook.",
      confirmLabel: "Add Site"
    });
    const canon = canonicalSiteName(raw || "");
    if (!canon) { selectEl.selectedIndex = 0; return; }
    let opt = [...selectEl.options].find((o) => o.value.toLowerCase() === canon.toLowerCase());
    if (!opt) {
      opt = document.createElement("option");
      opt.value = canon; opt.textContent = canon;
      selectEl.insertBefore(opt, selectEl.querySelector('option[value="__ADD_NEW__"]'));
    }
    selectEl.value = canon;
    const fid = firmIdGetter();
    const firm = ctx.firms().find((f) => f.id === fid) || ctx.firms()[0];
    if (firm) {
      const nextCsv = [...new Set([...String(firm.sitesCsv || "").split(",").map(canonicalSiteName).filter(Boolean), canon])].sort((a, b) => a.localeCompare(b)).join(", ");
      await ctx.saveDoc("profile", firm.id, { ...firm, sitesCsv: nextCsv }).catch(() => {});
    }
  });
}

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
      const targetId = b.dataset.del;
      const snap = (ctx.state.advances || []).find((a) => a.id === targetId);
      const ok = await ctx.confirm({
        title: "Delete Advance Entry?",
        message: "This removes the advance/deduction entry from the ledger.",
        confirmLabel: "Delete",
        danger: true
      });
      if (!ok) return;
      try {
        await ctx.deleteDoc("advances", targetId);
        if (snap && ctx.toastUndo) {
          const { id: _id, userId: _u, createdAt: _c, updatedAt: _up, ...rest } = snap;
          ctx.toastUndo("Advance entry removed", async () => {
            await ctx.saveDoc("advances", targetId, rest);
            ctx.toast("Advance entry restored", "ok");
          });
        } else {
          ctx.toast("Advance entry removed", "ok");
        }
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
        try {
          await ctx.saveDoc("advances", `adv_${Date.now()}`, {
            employeeId: emp.id, employeeName: emp.fullName, firmId: emp.firmId,
            siteLocation: emp.siteLocation || "", monthYear: dt.slice(0, 7),
            entryDate: dt, type: fd.get("type"), amount: num(fd.get("amount")),
            paymentMode: fd.get("paymentMode"), sourceSlipId: "", note: String(fd.get("note") || "").trim()
          });
          ctx.closeModal();
          ctx.toast("Advance saved & synced!", "ok");
        } catch (err) {
          ctx.toast(`Save failed: ${err.message}`, "err");
        }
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

let _persistedSkillFirmId = "";
let _persistedSkillSite = "";

export function renderSkillLevels(el, ctx) {
  const firms = ctx.firms();
  const resolveDefaultFirmId = () => {
    if (_persistedSkillFirmId && firms.some((f) => f.id === _persistedSkillFirmId)) return _persistedSkillFirmId;
    if (ctx.firmId && ctx.firmId !== ALL_FIRMS_ID && firms.some((f) => f.id === ctx.firmId)) return ctx.firmId;
    return firms[0]?.id || ALL_FIRMS_ID;
  };
  let filterFirmId = resolveDefaultFirmId();
  const resolveSitesFor = (fid) => {
    const fObj = firms.find((f) => f.id === fid) || firms[0];
    return fObj ? sitesForFirm(fObj, ctx.state.employees) : allSitesList(firms, ctx.state.employees);
  };
  const resolveDefaultSite = (fid) => {
    const sites = resolveSitesFor(fid);
    if (_persistedSkillSite && sites.some((s) => s.toLowerCase() === _persistedSkillSite.toLowerCase())) {
      return sites.find((s) => s.toLowerCase() === _persistedSkillSite.toLowerCase()) || _persistedSkillSite;
    }
    if (ctx.site && ctx.site !== ALL_SITES && sites.some((s) => s.toLowerCase() === canonicalSiteName(ctx.site).toLowerCase())) {
      return sites.find((s) => s.toLowerCase() === canonicalSiteName(ctx.site).toLowerCase()) || canonicalSiteName(ctx.site);
    }
    return sites[0] || "";
  };
  let filterSite = resolveDefaultSite(filterFirmId);
  _persistedSkillFirmId = filterFirmId;
  _persistedSkillSite = filterSite;

  const setActiveScope = (nextFirmId, nextSite) => {
    filterFirmId = nextFirmId || firms[0]?.id || ALL_FIRMS_ID;
    const sites = resolveSitesFor(filterFirmId);
    if (nextSite && nextSite !== ALL_SITES) {
      filterSite = canonicalSiteName(nextSite);
    } else if (sites.length) {
      filterSite = sites[0];
    } else {
      filterSite = "";
    }
    _persistedSkillFirmId = filterFirmId;
    _persistedSkillSite = filterSite;
  };

  const getAllSkills = () => [...(ctx.state.skill_levels || [])]
    .sort((a, b) => (num(a.sortOrder) - num(b.sortOrder)) || String(a.name || "").localeCompare(String(b.name || "")));

  const buildSiteOptionsForSkill = (fid, selected) => {
    const fObj = firms.find((f) => f.id === fid);
    const base = fObj ? sitesForFirm(fObj, ctx.state.employees) : allSitesList(firms, ctx.state.employees);
    const canonSel = selected ? canonicalSiteName(selected) : "";
    const list = [...new Set([...base.map(canonicalSiteName).filter(Boolean), ...(canonSel ? [canonSel] : [])])].sort((a, b) => a.localeCompare(b));
    if (!list.length) {
      return `<option value="">No site configured yet</option><option value="__ADD_NEW__">+ Add New Site…</option>`;
    }
    return list.map((s) => `<option value="${esc(s)}" ${canonSel && s.toLowerCase() === canonSel.toLowerCase() ? "selected" : ""}>${esc(s)}</option>`).join("") +
      `<option value="__ADD_NEW__">+ Add New Site…</option>`;
  };

  const openSkillFormModal = (existing = null) => {
    const isEdit = !!existing;
    const defaultFid = (existing?.firmId && firms.some((f) => f.id === existing.firmId)) ? existing.firmId : (filterFirmId !== ALL_FIRMS_ID ? filterFirmId : (firms[0]?.id || ""));
    const defaultFirmSites = resolveSitesFor(defaultFid);
    const defaultSite = existing?.siteLocation ? canonicalSiteName(existing.siteLocation) : (filterSite ? canonicalSiteName(filterSite) : (defaultFirmSites[0] || ""));
    const sk = existing || { name: "", shortCode: "", actualDailyRate: "", actualOtHourlyRate: "", complianceDailyRate: "", complianceOtHourlyRate: "", notes: "" };
    const existingBk = normalizeBreakup(existing?.complianceBreakup || existing || emptyBreakup());
    const prevCompDaily = isEdit ? Math.max(0, num(existing?.complianceDailyRate)) : 0;
    const assignedCount = isEdit ? ctx.state.employees.filter((e) => e.skillLevelId === existing.id).length : 0;
    const customDefsForFirm = (fid) => {
      const cfgDoc = ctx.state.deduction_configs?.find((c) => c.firmId === fid && c.sheetType === "COMPLIANCE") || defaultDeductionConfig(fid, "COMPLIANCE");
      return parseCustomComponents(cfgDoc?.customComponentsJson);
    };
    const renderCustomBkInputs = (fid, currentCustom = {}) => {
      const defs = customDefsForFirm(fid);
      if (!defs.length) return "";
      return defs.map((d) => {
        const flags = [d.includeInPf ? "PF" : "", d.includeInEsi !== false ? "ESI" : ""].filter(Boolean).join("/");
        const v = num(currentCustom?.[d.id]);
        return `<div class="field"><label>${esc(d.label)} (₹/d)${flags ? ` <span class="small muted">[${flags}]</span>` : ""}</label><input name="cb_custom_${esc(d.id)}" data-custom-id="${esc(d.id)}" type="number" step="0.01" min="0" class="input mono sk-bk-in sk-bk-custom" value="${v > 0 ? v : ""}" placeholder="0" /></div>`;
      }).join("");
    };

    ctx.openModal(`
      <div class="row-between" style="margin-bottom:12px">
        <h3 style="margin:0">${isEdit ? "Edit Skill Level" : "Add Skill Level"}</h3>
        <button type="button" class="btn btn-sm" data-close>Close</button>
      </div>
      <form id="sk-form" class="form-grid">
        <div class="field"><label>Skill Level Name *</label><input name="name" class="input" required value="${esc(sk.name || "")}" placeholder="e.g. Skilled, Welder, Helper" /></div>
        <div class="field"><label>Short Code</label><input name="shortCode" class="input mono" value="${esc(sk.shortCode || "")}" placeholder="e.g. SK, HSK, USK" maxlength="8" /></div>
        <div class="field">
          <label>Firm *</label>
          <select name="firmId" id="sk-firm-select">
            ${firms.map((f) => `<option value="${esc(f.id)}" ${f.id === defaultFid ? "selected" : ""}>${esc(f.companyName)}</option>`).join("")}
          </select>
        </div>
        <div class="field">
          <label>Site *</label>
          <select name="siteLocation" id="sk-site-select">
            ${buildSiteOptionsForSkill(defaultFid, defaultSite)}
          </select>
        </div>
        <div class="field"><label>Actual Daily Rate (₹)</label><input name="actualDailyRate" type="number" step="0.01" min="0" class="input mono" value="${sk.actualDailyRate !== "" ? num(sk.actualDailyRate) : ""}" /></div>
        <div class="field"><label>Actual OT Hourly Rate (₹)</label><input name="actualOtHourlyRate" type="number" step="0.01" min="0" class="input mono" value="${sk.actualOtHourlyRate !== "" ? num(sk.actualOtHourlyRate) : ""}" /></div>
        <div class="field"><label>Compliance Daily Rate (₹)</label><input name="complianceDailyRate" id="sk-comp-daily" type="number" step="0.01" min="0" class="input mono" value="${sk.complianceDailyRate !== "" ? num(sk.complianceDailyRate) : ""}" /></div>
        <div class="field"><label>Compliance OT Hourly Rate (₹)</label><input name="complianceOtHourlyRate" type="number" step="0.01" min="0" class="input mono" value="${sk.complianceOtHourlyRate !== "" ? num(sk.complianceOtHourlyRate) : ""}" /></div>
        <div class="field full" style="padding:12px;border:1px solid var(--border);border-radius:12px;background:var(--surface-2, rgba(37,99,235,0.04))">
          <div class="row-between" style="margin-bottom:8px;flex-wrap:wrap;gap:6px">
            <div>
              <div class="bold small">Compliance Daily Rate Breakup (Compliance Sheet &amp; Slips Only)</div>
              <div class="small muted">Sum auto-fills TOTAL and updates Compliance Daily Rate. Actual sheet is unaffected.</div>
            </div>
            <span class="pill info mono" id="sk-bk-total">TOTAL: ₹0/d</span>
          </div>
          <div class="form-grid" style="grid-template-columns:repeat(auto-fit,minmax(140px,1fr));gap:8px">
            <div class="field"><label>BASIC (₹/d)</label><input name="cb_basic" type="number" step="0.01" min="0" class="input mono sk-bk-in" value="${existingBk.basic > 0 ? existingBk.basic : ""}" placeholder="0" /></div>
            <div class="field"><label>DA (₹/d)</label><input name="cb_da" type="number" step="0.01" min="0" class="input mono sk-bk-in" value="${existingBk.da > 0 ? existingBk.da : ""}" placeholder="0" /></div>
            <div class="field"><label>HRA (₹/d)</label><input name="cb_hra" type="number" step="0.01" min="0" class="input mono sk-bk-in" value="${existingBk.hra > 0 ? existingBk.hra : ""}" placeholder="0" /></div>
            <div class="field"><label>TEA/CANTEEN (₹/d)</label><input name="cb_teaCanteen" type="number" step="0.01" min="0" class="input mono sk-bk-in" value="${existingBk.teaCanteen > 0 ? existingBk.teaCanteen : ""}" placeholder="0" /></div>
            <div class="field"><label>CONVEYANCE (₹/d)</label><input name="cb_conveyance" type="number" step="0.01" min="0" class="input mono sk-bk-in" value="${existingBk.conveyance > 0 ? existingBk.conveyance : ""}" placeholder="0" /></div>
            <div class="field"><label>WASHING (₹/d)</label><input name="cb_washing" type="number" step="0.01" min="0" class="input mono sk-bk-in" value="${existingBk.washing > 0 ? existingBk.washing : ""}" placeholder="0" /></div>
            <div class="field"><label>LEAVE W/ WAGES (₹/d)</label><input name="cb_leaveWithWages" type="number" step="0.01" min="0" class="input mono sk-bk-in" value="${existingBk.leaveWithWages > 0 ? existingBk.leaveWithWages : ""}" placeholder="0" /></div>
            <div id="sk-bk-custom-host" style="display:contents">${renderCustomBkInputs(defaultFid, existingBk.customAmounts || {})}</div>
          </div>
          <div id="sk-bk-warn" class="small" style="display:none;margin-top:8px;padding:8px 10px;border-radius:8px;background:rgba(217,119,6,0.12);border:1px solid rgba(217,119,6,0.4);color:#b45309"></div>
        </div>
        <div class="field full"><label>Notes</label><input name="notes" class="input" value="${esc(sk.notes || "")}" placeholder="Optional trades included (e.g. Fitter, Electrician)" /></div>
        ${isEdit && assignedCount > 0 ? `
          <div class="field full" style="padding:10px 12px;border-radius:10px;background:var(--surface-2, rgba(37,99,235,0.08));border:1px solid var(--border)">
            <div class="small"><strong>Auto-Sync Rates:</strong> Saving will automatically overwrite Actual &amp; Compliance rates for matching assigned workers.</div>
          </div>` : ""}
        <div class="field full row" style="justify-content:flex-end">
          <button type="button" class="btn" data-close>Cancel</button>
          <button type="submit" class="btn btn-primary">${isEdit ? "Save Skill Level" : "Create Skill Level"}</button>
        </div>
      </form>
    `);

    const form = document.querySelector("#sk-form");
    const firmSel = document.querySelector("#sk-firm-select");
    const siteSel = document.querySelector("#sk-site-select");
    let lastSite = defaultSite;

    if (firmSel && siteSel) {
      firmSel.onchange = () => {
        siteSel.innerHTML = buildSiteOptionsForSkill(firmSel.value, "");
        lastSite = "";
        const host = document.querySelector("#sk-bk-custom-host");
        if (host) {
          const cur = readSkBk().customAmounts || {};
          host.innerHTML = renderCustomBkInputs(firmSel.value, cur);
          host.querySelectorAll(".sk-bk-in").forEach((inp) => inp.addEventListener("input", updateSkBkUi));
          updateSkBkUi();
        }
      };
      siteSel.onchange = async () => {
        if (siteSel.value !== "__ADD_NEW__") {
          lastSite = siteSel.value;
          return;
        }
        const raw = await ctx.prompt({
          title: "Add New Site",
          label: "Site name",
          placeholder: "e.g. Everest Tower",
          helper: "Auto-formatted to clean Title Case and added to this firm.",
          confirmLabel: "Add Site"
        });
        const clean = canonicalSiteName(raw || "");
        if (!clean) { siteSel.value = lastSite; return; }
        const fObj = firms.find((f) => f.id === firmSel.value);
        if (fObj) {
          const existingSites = sitesForFirm(fObj, ctx.state.employees);
          if (!existingSites.some((s) => s.toLowerCase() === clean.toLowerCase())) {
            const nextCsv = [...new Set([...String(fObj.sitesCsv || "").split(",").map(canonicalSiteName).filter(Boolean), clean])].sort((a, b) => a.localeCompare(b)).join(", ");
            try {
              await ctx.saveDoc("profile", fObj.id, { ...fObj, sitesCsv: nextCsv });
              fObj.sitesCsv = nextCsv;
              ctx.toast(`Added site "${clean}" to ${firmShort(fObj)}`, "ok");
            } catch (err) {
              ctx.toast(`Could not save site: ${err.message}`, "err");
            }
          }
        }
        siteSel.innerHTML = buildSiteOptionsForSkill(firmSel.value, clean);
        siteSel.value = clean;
        lastSite = clean;
      };
    }

    const readSkBk = () => {
      const customAmounts = { ...(existingBk.customAmounts || {}) };
      form.querySelectorAll(".sk-bk-custom").forEach((inp) => {
        const cid = inp.dataset.customId;
        if (!cid) return;
        const val = Math.max(0, num(inp.value));
        if (val > 0) customAmounts[cid] = val;
        else delete customAmounts[cid];
      });
      return normalizeBreakup({
        basic: form.elements.cb_basic?.value,
        da: form.elements.cb_da?.value,
        hra: form.elements.cb_hra?.value,
        teaCanteen: form.elements.cb_teaCanteen?.value,
        conveyance: form.elements.cb_conveyance?.value,
        washing: form.elements.cb_washing?.value,
        leaveWithWages: form.elements.cb_leaveWithWages?.value,
        customAmounts
      });
    };
    const updateSkBkUi = () => {
      const bk = readSkBk();
      const tot = breakupTotal(bk);
      const totEl = document.querySelector("#sk-bk-total");
      const warnEl = document.querySelector("#sk-bk-warn");
      if (totEl) totEl.textContent = `TOTAL: ₹${fmtNum(tot)}/d`;
      if (tot > 0 && form.elements.complianceDailyRate) {
        form.elements.complianceDailyRate.value = tot;
      }
      if (warnEl) {
        const diff = tot - prevCompDaily;
        if (tot > 0 && prevCompDaily > 0 && Math.abs(diff) > 0.01) {
          warnEl.style.display = "block";
          warnEl.textContent = `Note: Breakup TOTAL (₹${fmtNum(tot)}/d) differs from previously assigned Compliance rate (₹${fmtNum(prevCompDaily)}/d) by ${diff > 0 ? "+" : "-"}₹${fmtNum(Math.abs(diff))}/d. You will be asked to confirm before saving.`;
        } else {
          warnEl.style.display = "none";
        }
      }
    };
    form.querySelectorAll(".sk-bk-in").forEach((inp) => inp.addEventListener("input", updateSkBkUi));
    updateSkBkUi();

    form.onsubmit = async (ev) => {
      ev.preventDefault();
      const bk = readSkBk();
      const bkSum = breakupTotal(bk);
      if (bkSum > 0 && prevCompDaily > 0 && Math.abs(bkSum - prevCompDaily) > 0.01) {
        const diff = bkSum - prevCompDaily;
        const ok = await ctx.confirm({
          title: "Compliance Rate Mismatch",
          message: `Previously assigned rate: ₹${fmtNum(prevCompDaily)}/d vs new breakup total: ₹${fmtNum(bkSum)}/d.`,
          detail: `Difference: ${diff > 0 ? "+" : "-"}₹${fmtNum(Math.abs(diff))}/d. Overwrite Compliance Daily Rate with ₹${fmtNum(bkSum)}/d and save?`,
          confirmLabel: "Overwrite & Save"
        });
        if (!ok) return;
      }
      const btn = form.querySelector('button[type="submit"]');
      btn.disabled = true;
      try {
        const fd = new FormData(form);
        const name = String(fd.get("name") || "").trim();
        if (!name) return;
        const chosenFirm = String(fd.get("firmId") || filterFirmId || firms[0]?.id || "").trim();
        const rawSiteVal = String(fd.get("siteLocation") || "").trim();
        const chosenSite = rawSiteVal && rawSiteVal !== "__ADD_NEW__" ? canonicalSiteName(rawSiteVal) : canonicalSiteName(filterSite || "");
        const slugParts = [chosenFirm, chosenSite, normSkillKey(name)].filter(Boolean).map((p) => String(p).toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_|_$/g, ""));
        const id = existing?.id || (slugParts.join("_") || `skill_${Date.now()}`);
        const compDailyFinal = bkSum > 0 ? bkSum : Math.max(0, num(fd.get("complianceDailyRate")));
        const payload = {
          firmId: chosenFirm,
          siteLocation: chosenSite,
          name,
          shortCode: String(fd.get("shortCode") || "").trim().toUpperCase(),
          actualDailyRate: Math.max(0, num(fd.get("actualDailyRate"))),
          actualOtHourlyRate: Math.max(0, num(fd.get("actualOtHourlyRate"))),
          complianceDailyRate: compDailyFinal,
          complianceOtHourlyRate: Math.max(0, num(fd.get("complianceOtHourlyRate"))),
          compBasic: bk.basic,
          compDa: bk.da,
          compHra: bk.hra,
          compTeaCanteen: bk.teaCanteen,
          compConveyance: bk.conveyance,
          compWashing: bk.washing,
          compLeaveWithWages: bk.leaveWithWages,
          compCustomAmounts: bk.customAmounts || {},
          complianceBreakup: bk,
          sortOrder: existing?.sortOrder || (getAllSkills().length + 1),
          notes: String(fd.get("notes") || "").trim()
        };
        await ctx.saveDoc("skill_levels", id, payload);
        let syncedCount = 0;
        if (isEdit) {
          const assigned = ctx.state.employees.filter((e) =>
            e.skillLevelId === id &&
            (!chosenFirm || e.firmId === chosenFirm) &&
            (!chosenSite || canonicalSiteName(e.siteLocation).toLowerCase() === chosenSite.toLowerCase())
          );
          if (assigned.length) {
            await ctx.batchSave("employees", assigned.map((e) => {
              const data = { skillLevelId: id, skillLevelName: name };
              if (payload.actualDailyRate > 0) data.actualDailyRate = payload.actualDailyRate;
              if (payload.actualOtHourlyRate > 0) data.actualOtHourlyRate = payload.actualOtHourlyRate;
              if (payload.complianceDailyRate > 0) data.complianceDailyRate = payload.complianceDailyRate;
              if (payload.complianceOtHourlyRate > 0) data.complianceOtHourlyRate = payload.complianceOtHourlyRate;
              return { id: e.id, data };
            }));
            if (isBreakupConfigured(bk) && ctx.saveBulkEmployeeComplianceBreakups) {
              const bkMap = Object.fromEntries(assigned.map((e) => [e.id, bk]));
              await ctx.saveBulkEmployeeComplianceBreakups(bkMap).catch(() => {});
            }
            syncedCount = assigned.length;
          }
        }
        setActiveScope(chosenFirm, chosenSite);
        ctx.closeModal();
        ctx.toast(
          isEdit
            ? `Updated "${name}"${syncedCount ? ` • Overwrote rates for ${syncedCount} worker(s)` : ""}`
            : `Created skill level "${name}"`,
          "ok"
        );
        draw();
      } catch (err) {
        ctx.toast(`Save failed: ${err.message}`, "err");
        btn.disabled = false;
      }
    };
  };

  const openAssignCrewModal = (sk) => {
    const activeCrew = ctx.state.employees.filter((e) =>
      e.employmentStatus !== "INACTIVE" &&
      (!isSkillFirmSpecific(sk) || e.firmId === sk.firmId) &&
      (!isSkillSiteSpecific(sk) || canonicalSiteName(e.siteLocation).toLowerCase() === canonicalSiteName(sk.siteLocation).toLowerCase())
    ).sort((a, b) => String(a.fullName || "").localeCompare(String(b.fullName || "")));
    const chosen = new Set(activeCrew.filter((e) => e.skillLevelId === sk.id).map((e) => e.id));
    let q = "";

    const renderList = () => {
      const vis = activeCrew.filter((e) => matchesEmployeeQuery(e, q));
      const box = document.querySelector("#sa-list");
      if (!box) return;
      box.innerHTML = vis.map((e) => `
        <label class="list-row clickable" style="gap:10px">
          <input type="checkbox" data-sa-id="${esc(e.id)}" ${chosen.has(e.id) ? "checked" : ""} />
          <div style="flex:1">
            <div class="bold">${esc(e.fullName)} <span class="mono small muted">${esc(e.empCode || "")}</span></div>
            <div class="small muted">${esc(e.siteLocation || "—")}${e.skillLevelName ? ` • Currently: ${esc(e.skillLevelName)}` : ""}</div>
          </div>
          <span class="mono small">₹${fmtNum(e.actualDailyRate)} / ₹${fmtNum(e.complianceDailyRate)}</span>
        </label>`).join("") || `<div class="muted small" style="padding:18px;text-align:center">No matching workers in ${esc(skillScopeBadge(sk, firms))}</div>`;
      box.querySelectorAll("[data-sa-id]").forEach((chk) => {
        chk.onchange = () => {
          if (chk.checked) chosen.add(chk.dataset.saId);
          else chosen.delete(chk.dataset.saId);
          const btn = document.querySelector("#sa-apply");
          if (btn) btn.textContent = `Assign & Apply to ${chosen.size} Worker(s)`;
        };
      });
    };

    ctx.openModal(`
      <div class="row-between" style="margin-bottom:10px">
        <div>
          <h3 style="margin:0">Assign Crew to "${esc(sk.name)}"</h3>
          <div class="small muted">${esc(skillScopeBadge(sk, firms))} • Actual ₹${fmtNum(sk.actualDailyRate)}/d • Comp ₹${fmtNum(sk.complianceDailyRate)}/d</div>
        </div>
        <button type="button" class="btn btn-sm" data-close>Close</button>
      </div>
      <input id="sa-search" class="input" placeholder="Search name, code, site…" style="margin-bottom:8px" />
      <div class="row small" style="margin-bottom:8px;gap:16px">
        <label class="row" style="cursor:pointer"><input type="checkbox" id="sa-actual" checked /> Apply Actual Rates</label>
        <label class="row" style="cursor:pointer"><input type="checkbox" id="sa-comp" checked /> Apply Compliance Rates</label>
      </div>
      <div id="sa-list" style="max-height:46vh;overflow-y:auto;border:1px solid var(--border);border-radius:12px"></div>
      <div class="row" style="justify-content:flex-end;margin-top:12px">
        <button type="button" class="btn" data-close>Cancel</button>
        <button type="button" class="btn btn-primary" id="sa-apply">Assign &amp; Apply to ${chosen.size} Worker(s)</button>
      </div>
    `);
    renderList();
    document.querySelector("#sa-search").oninput = (e) => { q = e.target.value; renderList(); };
    document.querySelector("#sa-apply").onclick = async () => {
      const btn = document.querySelector("#sa-apply");
      if (!chosen.size) { ctx.toast("Select at least one worker", "warn"); return; }
      const applyA = document.querySelector("#sa-actual").checked;
      const applyC = document.querySelector("#sa-comp").checked;
      btn.disabled = true;
      try {
        const items = [...chosen].map((id) => {
          const data = { skillLevelId: sk.id, skillLevelName: sk.name };
          if (applyA) {
            if (num(sk.actualDailyRate) > 0) data.actualDailyRate = num(sk.actualDailyRate);
            if (num(sk.actualOtHourlyRate) > 0) data.actualOtHourlyRate = num(sk.actualOtHourlyRate);
          }
          if (applyC) {
            if (num(sk.complianceDailyRate) > 0) data.complianceDailyRate = num(sk.complianceDailyRate);
            if (num(sk.complianceOtHourlyRate) > 0) data.complianceOtHourlyRate = num(sk.complianceOtHourlyRate);
          }
          return { id, data };
        });
        setActiveScope(filterFirmId, filterSite);
        await ctx.batchSave("employees", items);
        if (applyC && isBreakupConfigured(sk.complianceBreakup || sk) && ctx.saveBulkEmployeeComplianceBreakups) {
          const skBk = normalizeBreakup(sk.complianceBreakup || sk);
          const bkMap = Object.fromEntries([...chosen].map((id) => [id, skBk]));
          await ctx.saveBulkEmployeeComplianceBreakups(bkMap).catch(() => {});
        }
        items.forEach(({ id, data }) => {
          const emp = ctx.state.employees.find((e) => e.id === id);
          if (emp) Object.assign(emp, data);
        });
        ctx.closeModal();
        ctx.toast(`Assigned "${sk.name}" to ${items.length} worker(s)!`, "ok");
        draw();
      } catch (err) {
        ctx.toast(`Assign failed: ${err.message}`, "err");
        btn.disabled = false;
      }
    };
  };

  const openCopyRateCardModal = () => {
    const allSkills = getAllSkills();
    const defaultTargetFirm = filterFirmId !== ALL_FIRMS_ID ? filterFirmId : (firms[0]?.id || "");
    const defaultTargetSite = filterSite !== ALL_SITES ? canonicalSiteName(filterSite) : "";
    const siteListFor = (fid) => {
      const fObj = firms.find((f) => f.id === fid);
      return fObj ? sitesForFirm(fObj, ctx.state.employees) : allSitesList(firms, ctx.state.employees);
    };

    const buildSiteOpts = (fid, sel) => {
      const list = siteListFor(fid);
      const canon = sel ? canonicalSiteName(sel) : "";
      return list.map((s) => `<option value="${esc(s)}" ${canon && s.toLowerCase() === canon.toLowerCase() ? "selected" : ""}>${esc(s)}</option>`).join("");
    };

    ctx.openModal(`
      <div class="row-between" style="margin-bottom:12px">
        <div>
          <h3 style="margin:0">Copy Rate Card (Site A → Site B)</h3>
          <div class="small muted">Clone all skill tiers &amp; full 7-part Compliance breakup in one step.</div>
        </div>
        <button type="button" class="btn btn-sm" data-close>Close</button>
      </div>
      <div class="form-grid">
        <div class="field"><label>Source Firm</label><select id="cp-src-firm">${firms.map((f) => `<option value="${esc(f.id)}" ${f.id === defaultTargetFirm ? "selected" : ""}>${esc(f.companyName)}</option>`).join("")}</select></div>
        <div class="field"><label>Source Site</label><select id="cp-src-site">${buildSiteOpts(defaultTargetFirm, "", true)}</select></div>
        <div class="field"><label>Target Firm</label><select id="cp-dst-firm">${firms.map((f) => `<option value="${esc(f.id)}" ${f.id === defaultTargetFirm ? "selected" : ""}>${esc(f.companyName)}</option>`).join("")}</select></div>
        <div class="field"><label>Target Site *</label><select id="cp-dst-site">${buildSiteOpts(defaultTargetFirm, defaultTargetSite, false)}</select></div>
        <div class="field full">
          <label class="row small" style="cursor:pointer;gap:8px">
            <input type="checkbox" id="cp-overwrite" checked />
            <span>Overwrite matching tier names if they already exist at the target site</span>
          </label>
        </div>
      </div>
      <div id="cp-preview" class="small" style="margin:12px 0;padding:10px 12px;border-radius:10px;background:var(--surface-alt);border:1px solid var(--border)"></div>
      <div class="row" style="justify-content:flex-end;gap:8px">
        <button type="button" class="btn" data-close>Cancel</button>
        <button type="button" class="btn btn-primary" id="cp-apply">Copy Rate Card</button>
      </div>
    `);

    const srcFirmEl = document.querySelector("#cp-src-firm");
    const srcSiteEl = document.querySelector("#cp-src-site");
    const dstFirmEl = document.querySelector("#cp-dst-firm");
    const dstSiteEl = document.querySelector("#cp-dst-site");
    const ovwEl = document.querySelector("#cp-overwrite");
    const prevEl = document.querySelector("#cp-preview");
    const applyBtn = document.querySelector("#cp-apply");

    const getSources = () => {
      const sf = srcFirmEl.value;
      const ss = canonicalSiteName(srcSiteEl.value || "");
      return allSkills.filter((sk) => {
        if (!ss) {
          return (!isSkillSiteSpecific(sk)) && (!isSkillFirmSpecific(sk) || sk.firmId === sf);
        }
        return isSkillSiteSpecific(sk) && canonicalSiteName(sk.siteLocation).toLowerCase() === ss.toLowerCase() &&
          (!isSkillFirmSpecific(sk) || sk.firmId === sf);
      });
    };

    const updatePreview = () => {
      const ss = canonicalSiteName(srcSiteEl.value || "");
      const ds = canonicalSiteName(dstSiteEl.value || "");
      const same = srcFirmEl.value === dstFirmEl.value && ss.toLowerCase() === ds.toLowerCase();
      const sources = getSources();
      if (!ds) {
        prevEl.textContent = "Please choose a target site (add a site in Firms & Settings if none exist yet).";
        applyBtn.disabled = true;
      } else if (same) {
        prevEl.textContent = "Source and Target are identical. Pick a different site.";
        applyBtn.disabled = true;
      } else if (!sources.length) {
        prevEl.textContent = `No tiers found in ${ss || "selected site"} to copy.`;
        applyBtn.disabled = true;
      } else {
        const existingAtDst = allSkills.filter((sk) => sk.firmId === dstFirmEl.value && canonicalSiteName(sk.siteLocation).toLowerCase() === ds.toLowerCase());
        const existingKeys = new Set(existingAtDst.map((x) => normSkillKey(x.name)));
        const willOverwrite = sources.filter((x) => existingKeys.has(normSkillKey(x.name))).length;
        const willCreate = sources.length - willOverwrite;
        prevEl.innerHTML = `Ready to copy <b>${sources.length} tier(s)</b> from <b>${esc(ss || "selected site")}</b> → <b>${esc(ds)}</b> (${willCreate} new${willOverwrite ? `, ${ovwEl.checked ? `overwrite ${willOverwrite}` : `skip ${willOverwrite}`}` : ""}).`;
        applyBtn.disabled = !ovwEl.checked && willCreate === 0;
      }
    };

    srcFirmEl.onchange = () => { srcSiteEl.innerHTML = buildSiteOpts(srcFirmEl.value, ""); updatePreview(); };
    dstFirmEl.onchange = () => { dstSiteEl.innerHTML = buildSiteOpts(dstFirmEl.value, ""); updatePreview(); };
    [srcSiteEl, dstSiteEl, ovwEl].forEach((n) => n.onchange = updatePreview);
    updatePreview();

    applyBtn.onclick = async () => {
      const df = dstFirmEl.value;
      const ds = canonicalSiteName(dstSiteEl.value || "");
      const sources = getSources();
      const existingAtDst = allSkills.filter((sk) => sk.firmId === df && canonicalSiteName(sk.siteLocation).toLowerCase() === ds.toLowerCase());
      const byName = new Map(existingAtDst.map((x) => [normSkillKey(x.name), x]));
      const items = [];
      for (const src of sources) {
        const key = normSkillKey(src.name);
        const hit = byName.get(key);
        if (hit && !ovwEl.checked) continue;
        const slugParts = [df, ds, key].filter(Boolean).map((p) => String(p).toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_|_$/g, ""));
        const id = hit ? hit.id : (slugParts.join("_") || `skill_${Date.now()}_${Math.random().toString(36).slice(2, 5)}`);
        const bk = normalizeBreakup(src.complianceBreakup || src);
        items.push({
          id,
          data: {
            firmId: df, siteLocation: ds, name: src.name, shortCode: src.shortCode || "",
            actualDailyRate: num(src.actualDailyRate), actualOtHourlyRate: num(src.actualOtHourlyRate),
            complianceDailyRate: num(src.complianceDailyRate), complianceOtHourlyRate: num(src.complianceOtHourlyRate),
            compBasic: bk.basic, compDa: bk.da, compHra: bk.hra, compTeaCanteen: bk.teaCanteen,
            compConveyance: bk.conveyance, compWashing: bk.washing, compLeaveWithWages: bk.leaveWithWages,
            complianceBreakup: bk, sortOrder: num(src.sortOrder) || 1, notes: src.notes || ""
          }
        });
      }
      if (!items.length) return;
      applyBtn.disabled = true;
      try {
        await ctx.batchSave("skill_levels", items);
        setActiveScope(df, ds);
        ctx.closeModal();
        ctx.toast(`Copied ${items.length} tier(s) to ${ds}!`, "ok");
        draw();
      } catch (err) {
        ctx.toast(`Copy failed: ${err.message}`, "err");
        applyBtn.disabled = false;
      }
    };
  };

  const getEmpBreakupMap = () => (typeof ctx.getEmpCompBreakups === "function" ? (ctx.getEmpCompBreakups() || {}) : {});
  const getScopedAssignedCrew = (sk) => ctx.state.employees.filter((e) =>
    e.employmentStatus !== "INACTIVE" &&
    e.skillLevelId === sk.id &&
    (!isSkillFirmSpecific(sk) || e.firmId === sk.firmId) &&
    (!isSkillSiteSpecific(sk) || canonicalSiteName(e.siteLocation).toLowerCase() === canonicalSiteName(sk.siteLocation).toLowerCase())
  );

  const renderCard = (sk, opts = {}) => {
    const assigned = getScopedAssignedCrew(sk);
    const cnt = assigned.length;
    const bkMap = getEmpBreakupMap();
    const outOfSyncCount = assigned.filter((e) => isWorkerOutOfSyncWithSkill(e, sk, bkMap[e.id])).length;
    const isInherited = Boolean(opts.inherited);
    const syncControlHtml = cnt === 0
      ? ""
      : outOfSyncCount === 0
        ? `<span class="pill ok" style="padding:5px 10px" title="All ${cnt} assigned worker(s) match this card's rates &amp; compliance breakup">Synced ✓</span>`
        : `<button type="button" class="btn btn-sm" data-sk-sync="${esc(sk.id)}" title="${outOfSyncCount} of ${cnt} assigned worker(s) differ from this card">Sync ${outOfSyncCount}</button>`;
    return `
      <div class="card ${isInherited ? "inherited-card" : ""}" style="margin:0">
        <div class="row-between" style="margin-bottom:10px">
          <div>
            <div class="bold" style="font-size:15.5px">${esc(sk.name)} ${sk.shortCode ? `<span class="pill info">${esc(sk.shortCode)}</span>` : ""} ${isInherited ? `<span class="pill">Inherited</span>` : ""}</div>
            <div class="small" style="color:${isInherited ? "var(--muted)" : "var(--primary)"};font-weight:600;margin-top:2px">${esc(skillScopeBadge(sk, firms))}</div>
            ${sk.notes ? `<div class="small muted">${esc(sk.notes)}</div>` : ""}
          </div>
          <span class="pill ${cnt ? "ok" : ""}">${cnt} crew</span>
        </div>
        <div class="grid-2" style="margin-bottom:12px">
          <div class="stat-tile">
            <div class="stat-label">Actual (Direct Payout)</div>
            <div class="mono bold" style="font-size:15.5px">${num(sk.actualDailyRate) > 0 ? `${formatInr(sk.actualDailyRate)}/d` : "Not set"}</div>
            <div class="small muted mono">OT: ${num(sk.actualOtHourlyRate) > 0 ? `${formatInr(sk.actualOtHourlyRate)}/hr` : "Auto"}</div>
          </div>
          <div class="stat-tile">
            <div class="stat-label">Compliance (PF/ESIC)</div>
            <div class="mono bold" style="font-size:15.5px">${num(sk.complianceDailyRate) > 0 ? `${formatInr(sk.complianceDailyRate)}/d` : "Not set"}</div>
            <div class="small muted mono">OT: ${num(sk.complianceOtHourlyRate) > 0 ? `${formatInr(sk.complianceOtHourlyRate)}/hr` : "Auto"}</div>
            ${breakupSummaryText(sk.complianceBreakup || sk) ? `<div class="small muted" style="font-size:10px;margin-top:4px">${esc(breakupSummaryText(sk.complianceBreakup || sk))}</div>` : ""}
          </div>
        </div>
        <div class="row" style="justify-content:flex-end;flex-wrap:wrap;gap:6px;align-items:center">
          ${isInherited
            ? `<button type="button" class="btn btn-primary btn-sm" data-sk-customize="${esc(sk.id)}">Customize for ${esc(opts.targetSiteLabel || "Site")}</button>`
            : `
              <button type="button" class="btn btn-sm" data-sk-assign="${esc(sk.id)}">Assign Crew</button>
              ${syncControlHtml}
              <button type="button" class="btn btn-sm" data-sk-edit="${esc(sk.id)}">Edit</button>
              <button type="button" class="btn btn-danger btn-sm" data-sk-del="${esc(sk.id)}">Delete</button>
            `}
        </div>
      </div>`;
  };

  const draw = () => {
    const allSkills = getAllSkills();
    const filterSites = resolveSitesFor(filterFirmId);
    if (filterSites.length && (!filterSite || !filterSites.some((s) => s.toLowerCase() === filterSite.toLowerCase()))) {
      filterSite = filterSites[0];
      _persistedSkillSite = filterSite;
    }
    const inFirm = (sk) => sk.firmId === filterFirmId;
    const isExactSite = (sk, sName) => isSkillSiteSpecific(sk) && canonicalSiteName(sk.siteLocation).toLowerCase() === canonicalSiteName(sName).toLowerCase();

    const customSiteCount = (sName) => allSkills.filter((sk) => inFirm(sk) && isExactSite(sk, sName)).length;
    const viewingSpecificSite = Boolean(filterSite && filterSite !== ALL_SITES);
    const siteOwnedSkills = viewingSpecificSite
      ? allSkills.filter((sk) => inFirm(sk) && isExactSite(sk, filterSite))
      : [];
    const legacyUnassigned = allSkills.filter((sk) =>
      (!isSkillFirmSpecific(sk) || !isSkillSiteSpecific(sk)) &&
      (!isSkillFirmSpecific(sk) || sk.firmId === filterFirmId)
    );

    const activeCrew = ctx.state.employees.filter((e) => e.employmentStatus !== "INACTIVE");
    const scopedCrew = activeCrew.filter((e) =>
      e.firmId === filterFirmId &&
      (!viewingSpecificSite || canonicalSiteName(e.siteLocation).toLowerCase() === canonicalSiteName(filterSite).toLowerCase())
    );
    const assignedTotal = scopedCrew.filter((e) => e.skillLevelId || e.skillLevelName).length;
    const unassignedTotal = Math.max(0, scopedCrew.length - assignedTotal);
    const seedFirm = filterFirmId !== ALL_FIRMS_ID ? filterFirmId : (firms[0]?.id || "");
    const seedSite = viewingSpecificSite ? canonicalSiteName(filterSite) : (filterSites[0] || "");

    const activeFirmObj = firms.find((f) => f.id === filterFirmId) || firms[0];
    const activeFirmLabel = activeFirmObj ? firmShort(activeFirmObj) : "Firm";

    el.innerHTML = `
      <div class="card">
        <div class="row-between" style="flex-wrap:wrap;gap:10px">
          <div>
            <h3 class="card-title">Skill Levels &amp; Rate Cards</h3>
            <div class="small muted">Every firm and site maintains its own independent rate card. Changes stay right here on <b>${esc(activeFirmLabel)}${viewingSpecificSite ? ` • ${esc(filterSite)}` : ""}</b>.</div>
          </div>
          <div class="row" style="flex-wrap:wrap;gap:6px">
            <select id="sk-filter-firm" class="select-compact" aria-label="Select Firm">
              ${firms.map((f) => `<option value="${esc(f.id)}" ${filterFirmId === f.id ? "selected" : ""}>${esc(firmShort(f))}</option>`).join("")}
            </select>
            <button type="button" class="btn btn-sm" id="sk-copy-card">Copy Site A → B</button>
            <button type="button" class="btn btn-sm" id="sk-seed">Presets</button>
            <button type="button" class="btn btn-primary btn-sm" id="sk-add">+ Add Skill</button>
          </div>
        </div>
        <div class="site-tab-strip" style="margin-top:12px" role="tablist" aria-label="Site Rate Cards">
          ${filterSites.length ? filterSites.map((s) => {
            const c = customSiteCount(s);
            const active = viewingSpecificSite && filterSite.toLowerCase() === s.toLowerCase();
            return `<button type="button" class="site-tab-pill ${active ? "active" : ""}" data-sk-tab="${esc(s)}">
              <span>${esc(s)}</span><span class="site-tab-count">${c}</span>
            </button>`;
          }).join("") : `<span class="small muted">No sites added for this firm yet — click "+ Add Skill" to add a site.</span>`}
        </div>
        <div class="grid-3" style="margin-top:12px">
          <div class="stat-tile"><div class="stat-label">${viewingSpecificSite ? `${esc(filterSite)} Tiers` : "Site Tiers"}</div><div class="stat-value">${siteOwnedSkills.length}</div></div>
          <div class="stat-tile"><div class="stat-label">Assigned Crew</div><div class="stat-value">${assignedTotal}</div></div>
          <div class="stat-tile"><div class="stat-label">Unassigned Crew</div><div class="stat-value" style="color:${unassignedTotal ? "var(--warn, #d97706)" : "inherit"}">${unassignedTotal}</div></div>
        </div>
      </div>

      ${viewingSpecificSite ? `<div class="small muted bold" style="text-transform:uppercase;letter-spacing:.06em;padding:2px 4px">${esc(activeFirmLabel)} • ${esc(filterSite)} Rate Card (${siteOwnedSkills.length})</div>` : ""}
      ${siteOwnedSkills.length ? `
        <div class="grid-2">${siteOwnedSkills.map((sk) => renderCard(sk)).join("")}</div>
      ` : `
        <div class="card" style="text-align:center;padding:28px">
          <div class="bold" style="font-size:15.5px;margin-bottom:6px">${viewingSpecificSite ? `No rate card for ${esc(filterSite)} yet` : "Select or add a site"}</div>
          <div class="small muted" style="margin-bottom:14px">${viewingSpecificSite ? "Load starter tiers for this site, copy a complete rate card from another site, or tap + Add Skill." : "Each firm & site gets its own independent skill rate card."}</div>
          <div class="row" style="justify-content:center;gap:8px;flex-wrap:wrap">
            ${viewingSpecificSite ? `<button type="button" class="btn btn-sm" id="sk-copy-empty">Copy from Another Site</button>` : ""}
            <button type="button" class="btn btn-primary btn-sm" id="sk-seed-empty">Load 4 Starter Tiers</button>
          </div>
        </div>
      `}

      ${viewingSpecificSite && legacyUnassigned.length ? `
        <div class="small muted bold" style="text-transform:uppercase;letter-spacing:.06em;padding:12px 4px 2px">Legacy Unassigned Tiers (${legacyUnassigned.length}) — assign to ${esc(filterSite)} to isolate</div>
        <div class="grid-2">${legacyUnassigned.map((sk) => renderCard(sk, { inherited: true, targetSiteLabel: filterSite })).join("")}</div>
      ` : ""}
    `;

    el.querySelector("#sk-filter-firm").onchange = (e) => {
      setActiveScope(e.target.value, "");
      draw();
    };
    el.querySelectorAll("[data-sk-tab]").forEach((b) => b.onclick = () => {
      setActiveScope(filterFirmId, b.dataset.skTab);
      draw();
    });

    const doSeed = async () => {
      try {
        const all = getAllSkills();
        const existingIds = new Set(all.map((s) => s.id));
        const existingNamesInScope = new Set(
          all.filter((s) => String(s.firmId || "") === seedFirm && String(s.siteLocation || "").toLowerCase() === seedSite.toLowerCase())
            .map((s) => normSkillKey(s.name))
        );
        const toAdd = DEFAULT_SKILL_LEVELS
          .map((p) => ({ p, id: scopedPresetSkillId(p.id, seedFirm, seedSite) }))
          .filter(({ p, id }) => !existingIds.has(id) && !existingNamesInScope.has(normSkillKey(p.name)));
        if (!toAdd.length) { ctx.toast("All 4 starter skill levels already exist for this scope.", "ok"); return; }
        await ctx.batchSave("skill_levels", toAdd.map(({ p, id }) => ({
          id,
          data: { firmId: seedFirm, siteLocation: seedSite, name: p.name, shortCode: p.shortCode, actualDailyRate: p.actualDailyRate, actualOtHourlyRate: p.actualOtHourlyRate, complianceDailyRate: p.complianceDailyRate, complianceOtHourlyRate: p.complianceOtHourlyRate, sortOrder: p.sortOrder, notes: p.notes }
        })));
        ctx.toast(`Loaded ${toAdd.length} starter skill level(s)!`, "ok");
        draw();
      } catch (err) {
        ctx.toast(`Preset load failed: ${err.message}`, "err");
      }
    };

    el.querySelector("#sk-add").onclick = () => openSkillFormModal(null);
    el.querySelector("#sk-copy-card").onclick = openCopyRateCardModal;
    el.querySelector("#sk-copy-empty")?.addEventListener("click", openCopyRateCardModal);
    el.querySelector("#sk-seed").onclick = doSeed;
    el.querySelector("#sk-seed-empty")?.addEventListener("click", doSeed);

    el.querySelectorAll("[data-sk-customize]").forEach((b) => b.onclick = async () => {
      const src = getAllSkills().find((s) => s.id === b.dataset.skCustomize);
      if (!src || !viewingSpecificSite) return;
      const targetFirm = filterFirmId !== ALL_FIRMS_ID ? filterFirmId : (src.firmId || firms[0]?.id || "");
      const targetSite = canonicalSiteName(filterSite);
      const bk = normalizeBreakup(src.complianceBreakup || src);
      const slug = [targetFirm, targetSite, normSkillKey(src.name)].filter(Boolean).map((p) => String(p).toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_|_$/g, "")).join("_");
      const newDoc = {
        firmId: targetFirm, siteLocation: targetSite, name: src.name, shortCode: src.shortCode || "",
        actualDailyRate: num(src.actualDailyRate), actualOtHourlyRate: num(src.actualOtHourlyRate),
        complianceDailyRate: num(src.complianceDailyRate), complianceOtHourlyRate: num(src.complianceOtHourlyRate),
        compBasic: bk.basic, compDa: bk.da, compHra: bk.hra, compTeaCanteen: bk.teaCanteen,
        compConveyance: bk.conveyance, compWashing: bk.washing, compLeaveWithWages: bk.leaveWithWages,
        complianceBreakup: bk, sortOrder: num(src.sortOrder) || 1, notes: src.notes || ""
      };
      try {
        setActiveScope(targetFirm, targetSite);
        await ctx.saveDoc("skill_levels", slug, newDoc);
        ctx.toast(`Created custom "${src.name}" card for ${targetSite}!`, "ok");
        draw();
        openSkillFormModal({ id: slug, ...newDoc });
      } catch (err) {
        ctx.toast(`Could not customize: ${err.message}`, "err");
      }
    });

    el.querySelectorAll("[data-sk-assign]").forEach((b) => b.onclick = () => {
      const sk = getAllSkills().find((s) => s.id === b.dataset.skAssign);
      if (sk) openAssignCrewModal(sk);
    });
    el.querySelectorAll("[data-sk-edit]").forEach((b) => b.onclick = () => {
      const sk = getAllSkills().find((s) => s.id === b.dataset.skEdit);
      if (sk) openSkillFormModal(sk);
    });
    el.querySelectorAll("[data-sk-sync]").forEach((b) => b.onclick = async () => {
      const sk = getAllSkills().find((s) => s.id === b.dataset.skSync);
      if (!sk) return;
      const assigned = getScopedAssignedCrew(sk);
      const bkMapNow = getEmpBreakupMap();
      const targets = assigned.filter((e) => isWorkerOutOfSyncWithSkill(e, sk, bkMapNow[e.id]));
      if (!targets.length) {
        ctx.toast(`All ${assigned.length} assigned worker(s) are already synced!`, "ok");
        draw();
        return;
      }
      const ok = await ctx.confirm({
        title: "Sync Out-of-Sync Workers?",
        message: `Push "${sk.name}" Actual & Compliance rates to ${targets.length} out-of-sync worker(s) (of ${assigned.length} assigned)?`,
        confirmLabel: `Sync ${targets.length}`
      });
      if (!ok) return;
      b.disabled = true;
      try {
        setActiveScope(filterFirmId, filterSite);
        const items = targets.map((e) => {
          const data = { skillLevelName: sk.name };
          if (num(sk.actualDailyRate) > 0) data.actualDailyRate = num(sk.actualDailyRate);
          if (num(sk.actualOtHourlyRate) > 0) data.actualOtHourlyRate = num(sk.actualOtHourlyRate);
          if (num(sk.complianceDailyRate) > 0) data.complianceDailyRate = num(sk.complianceDailyRate);
          if (num(sk.complianceOtHourlyRate) > 0) data.complianceOtHourlyRate = num(sk.complianceOtHourlyRate);
          return { id: e.id, data };
        });
        await ctx.batchSave("employees", items);
        if (isBreakupConfigured(sk.complianceBreakup || sk) && ctx.saveBulkEmployeeComplianceBreakups) {
          const skBk = normalizeBreakup(sk.complianceBreakup || sk);
          const bkMap = Object.fromEntries(targets.map((e) => [e.id, skBk]));
          await ctx.saveBulkEmployeeComplianceBreakups(bkMap).catch(() => {});
        }
        items.forEach(({ id, data }) => {
          const emp = ctx.state.employees.find((e) => e.id === id);
          if (emp) Object.assign(emp, data);
        });
        ctx.toast(`Synced "${sk.name}" rates to ${targets.length} worker(s)!`, "ok");
        draw();
      } catch (err) {
        ctx.toast(`Sync failed: ${err.message}`, "err");
        b.disabled = false;
      }
    });
    el.querySelectorAll("[data-sk-del]").forEach((b) => b.onclick = async () => {
      const sk = getAllSkills().find((s) => s.id === b.dataset.skDel);
      if (!sk) return;
      const ok = await ctx.confirm({
        title: `Delete "${sk.name}"?`,
        message: "Assigned workers will keep their current wage rates.",
        confirmLabel: "Delete Skill",
        danger: true
      });
      if (!ok) return;
      b.disabled = true;
      try {
        setActiveScope(filterFirmId, filterSite);
        await ctx.deleteDoc("skill_levels", sk.id);
        if (ctx.toastUndo) {
          const { id: _id, userId: _u, createdAt: _c, updatedAt: _up, ...rest } = sk;
          ctx.toastUndo(`Deleted "${sk.name}"`, async () => {
            setActiveScope(filterFirmId, filterSite);
            await ctx.saveDoc("skill_levels", sk.id, rest);
            ctx.toast(`Restored "${sk.name}"`, "ok");
            draw();
          });
        } else {
          ctx.toast(`Deleted "${sk.name}"`, "ok");
        }
        draw();
      } catch (err) {
        ctx.toast(`Delete failed: ${err.message}`, "err");
        b.disabled = false;
      }
    });
  };
  draw();
}

export function renderRatesAndUploads(el, ctx, initialMode = "actual_rates") {
  let mode = initialMode === "rates" ? "actual_rates" : initialMode;
  const firms = ctx.firms();
  const fid = ctx.firmId === ALL_FIRMS_ID ? firms[0].id : ctx.firmId;
  const draw = () => {
    const crew = ctx.state.employees.filter((e) => e.employmentStatus !== "INACTIVE" && e.firmId === fid && (ctx.site === ALL_SITES || String(e.siteLocation || "").toLowerCase() === ctx.site.toLowerCase()));
    const skills = ctx.state.skill_levels || [];
    const isActual = mode === "actual_rates";
    const isComp = mode === "compliance_rates";
    const isUploads = mode === "uploads";
    const title = isActual ? "Actual Rate Uploader (Direct Payout)"
      : isComp ? "Compliance Rate Uploader (PF / ESIC / Statutory)"
      : "Mandays & OT Days Upload (Synced to Both Sheets)";

    el.innerHTML = `
      <div class="card">
        <div class="row" style="margin-bottom:10px">
          <button type="button" class="chip ${isActual ? "active" : ""}" data-rm="actual_rates">Actual Rates</button>
          <button type="button" class="chip ${isComp ? "active" : ""}" data-rm="compliance_rates">Compliance Rates</button>
          <button type="button" class="chip ${isUploads ? "active" : ""}" data-rm="uploads">Mandays &amp; OT Days</button>
        </div>
        <div class="row-between">
          <div><h3 class="card-title">${title}</h3>
          <div class="muted small">Scope: ${esc(firms.find((f) => f.id === fid)?.companyName || "")} • ${esc(ctx.site)} • ${esc(monthLabel(ctx.month))} (${crew.length} crew)${!isUploads ? " • Fill Skill Level to auto-fill blank rates, or enter custom rates." : ""}</div></div>
          <div class="row">
            <button type="button" class="btn btn-sm" id="ru-open-skills">Skill Levels</button>
            <button type="button" class="btn btn-sm" id="ru-open-all">6-Tab Importer</button>
            <button type="button" class="btn btn-sm" id="ru-tpl">Download Template (.xlsx)</button>
            <label class="btn btn-primary btn-sm" style="margin:0;cursor:pointer">Upload Excel / CSV <input id="ru-file" type="file" accept=".xlsx,.xls,.csv" hidden /></label>
          </div>
        </div>
        <div id="ru-preview" style="margin-top:12px" class="muted small">Download the pre-filled template, update Skill Level and/or rates in Excel, and upload back here to sync immediately with mobile.</div>
      </div>
      <div class="table-wrap"><table>
        <thead><tr>
          <th>Code</th><th>Name</th><th>Site</th><th>Skill Level</th>
          ${isActual ? `<th class="num">Actual Daily</th><th class="num">Actual OT/h</th>` : isComp ? `<th class="num">Comp Daily</th><th class="num">Comp OT/h</th>` : `<th class="num">Present Days</th><th class="num">OT Days</th>`}
        </tr></thead>
        <tbody>${crew.map((e) => {
          const att = ctx.state.attendance_entries.find((a) => a.monthYear === ctx.month && a.employeeId === e.id);
          return `<tr>
            <td class="mono">${esc(e.empCode)}</td>
            <td class="bold">${esc(e.fullName)}</td>
            <td>${esc(e.siteLocation)}</td>
            <td>${e.skillLevelName ? `<span class="pill info">${esc(e.skillLevelName)}</span>` : `<span class="muted small">—</span>`}</td>
            ${isActual ? `<td class="num">${fmtNum(e.actualDailyRate)}</td><td class="num">${fmtNum(e.actualOtHourlyRate)}</td>`
              : isComp ? `<td class="num">${fmtNum(e.complianceDailyRate)}</td><td class="num">${fmtNum(e.complianceOtHourlyRate)}</td>`
              : `<td class="num">${fmtNum(att?.presentDays || 0)}</td><td class="num">${fmtNum(att?.otDays || 0)}</td>`}
          </tr>`;
        }).join("")}</tbody>
      </table></div>`;

    el.querySelectorAll("[data-rm]").forEach((b) => b.onclick = () => { mode = b.dataset.rm; draw(); });
    el.querySelector("#ru-open-skills").onclick = () => ctx.navigate("skills");
    el.querySelector("#ru-open-all").onclick = () => ctx.navigate("importer");
    el.querySelector("#ru-tpl").onclick = () => {
      if (isActual) {
        exportXlsx(`Actual_Rates_${ctx.site}.xlsx`, "Actual Rates", [
          ["Emp Code", "Full Name", "Site", "Skill Level", "Actual Daily Rate", "Actual OT Hourly Rate"],
          ...crew.map((e) => [e.empCode, e.fullName, e.siteLocation, e.skillLevelName || "", num(e.actualDailyRate), num(e.actualOtHourlyRate)])
        ]);
      } else if (isComp) {
        exportXlsx(`Compliance_Rates_${ctx.site}.xlsx`, "Compliance Rates", [
          ["Emp Code", "Full Name", "Site", "Skill Level", "Compliance Daily Rate", "Compliance OT Hourly Rate"],
          ...crew.map((e) => [e.empCode, e.fullName, e.siteLocation, e.skillLevelName || "", num(e.complianceDailyRate), num(e.complianceOtHourlyRate)])
        ]);
      } else {
        const attMap = Object.fromEntries(ctx.state.attendance_entries.filter((a) => a.monthYear === ctx.month).map((a) => [a.employeeId, a]));
        exportXlsx(`Attendance_${ctx.site}_${ctx.month}.xlsx`, "Attendance", [
          ["Emp Code", "Full Name", "Site", "Present Days", "OT Days"],
          ...crew.map((e) => [e.empCode, e.fullName, e.siteLocation, num(attMap[e.id]?.presentDays), num(attMap[e.id]?.otDays)])
        ]);
      }
    };

    el.querySelector("#ru-file").onchange = async (ev) => {
      const file = ev.target.files?.[0];
      if (!file) return;
      let rows = [];
      try {
        rows = await readSpreadsheetFile(file);
      } catch (err) {
        ctx.toast(`Could not read file: ${err.message}`, "err");
        return;
      } finally {
        ev.target.value = "";
      }
      const hasVal = (v) => v !== undefined && v !== null && String(v).trim() !== "";
      const normCol = (k) => String(k || "").toLowerCase().replace(/[^a-z0-9]/g, "");
      const getCol = (rowObj, ...aliases) => {
        for (const a of aliases) {
          if (rowObj[a] !== undefined && rowObj[a] !== null && String(rowObj[a]).trim() !== "") return rowObj[a];
        }
        const map = {};
        for (const [k, v] of Object.entries(rowObj)) map[normCol(k)] = v;
        for (const a of aliases) {
          const val = map[normCol(a)];
          if (val !== undefined && val !== null && String(val).trim() !== "") return val;
        }
        return undefined;
      };
      const updates = [];
      let autoFilledCount = 0;
      let fuzzyCount = 0;
      let unknownSkills = 0;

      for (const r of rows) {
        const code = String(getCol(r, "Emp Code", "EmpCode", "Code", "Employee Code") ?? "").trim();
        const name = String(getCol(r, "Full Name", "FullName", "Name", "Employee Name", "Worker Name") ?? "").trim();
        const uan = String(getCol(r, "UAN Number", "UAN", "UAN No", "PF UAN") ?? "").trim();
        const esi = String(getCol(r, "ESIC Number", "ESIC", "ESI Number", "ESIC IP", "IP Number") ?? "").trim();
        const matchRes = matchEmployeeFuzzy({ empCode: code, uanNumber: uan, esiNumber: esi, fullName: name }, crew);
        const emp = matchRes?.employee;
        if (!emp) continue;
        if (matchRes.isFuzzy) fuzzyCount++;

        if (!isUploads) {
          const patch = {};
          const rawSkill = String(getCol(r, "Skill Level", "SkillLevel", "Skill", "Skill Tier", "Category", "Grade") ?? "").trim();
          const matchedSkill = rawSkill ? findSkillLevel(skills, rawSkill, emp.firmId, emp.siteLocation) : null;
          if (matchedSkill) {
            patch.skillLevelId = matchedSkill.id;
            patch.skillLevelName = matchedSkill.name;
          } else if (rawSkill) {
            unknownSkills++;
          }

          if (isActual) {
            const aD = getCol(r, "Actual Daily Rate", "ActualDailyRate", "Daily Rate", "DailyRate");
            const aO = getCol(r, "Actual OT Hourly Rate", "ActualOtHourlyRate", "OT Hourly Rate", "OtHourlyRate");
            if (hasVal(aD)) patch.actualDailyRate = num(aD, emp.actualDailyRate);
            else if (matchedSkill && num(matchedSkill.actualDailyRate) > 0) { patch.actualDailyRate = num(matchedSkill.actualDailyRate); autoFilledCount++; }
            if (hasVal(aO)) patch.actualOtHourlyRate = num(aO, emp.actualOtHourlyRate);
            else if (matchedSkill && num(matchedSkill.actualOtHourlyRate) > 0) patch.actualOtHourlyRate = num(matchedSkill.actualOtHourlyRate);
          } else {
            const cD = getCol(r, "Compliance Daily Rate", "ComplianceDailyRate", "Comp Rate", "Daily Rate", "DailyRate");
            const cO = getCol(r, "Compliance OT Hourly Rate", "ComplianceOtHourlyRate", "Comp OT Rate", "OT Hourly Rate", "OtHourlyRate");
            if (hasVal(cD)) patch.complianceDailyRate = num(cD, emp.complianceDailyRate);
            else if (matchedSkill && num(matchedSkill.complianceDailyRate) > 0) { patch.complianceDailyRate = num(matchedSkill.complianceDailyRate); autoFilledCount++; }
            if (hasVal(cO)) patch.complianceOtHourlyRate = num(cO, emp.complianceOtHourlyRate);
            else if (matchedSkill && num(matchedSkill.complianceOtHourlyRate) > 0) patch.complianceOtHourlyRate = num(matchedSkill.complianceOtHourlyRate);
          }
          if (Object.keys(patch).length) updates.push({ id: emp.id, data: patch });
        } else {
          const pd = getCol(r, "Present Days", "PresentDays", "Mandays", "Mandy", "Mandys", "P Day", "PDays", "Days", "W.Days");
          const od = getCol(r, "OT Days", "OtDays", "OTDays", "OT Day", "Overtime Days", "OT");
          const oh = getCol(r, "OT Hours", "OtHours", "OT Hrs", "Overtime Hours", "OT Hour", "O/T Hrs");
          const cfg = ctx.state.deduction_configs.find((c) => c.firmId === emp.firmId && num(c.hoursPerDay) > 0)
            || ctx.state.deduction_configs.find((c) => num(c.hoursPerDay) > 0);
          const hoursPerDay = Math.min(24, Math.max(1, num(cfg?.hoursPerDay, 8)));
          const data = { firmId: emp.firmId, firmName: emp.firmName, siteLocation: canonicalSiteName(emp.siteLocation), employeeId: emp.id, employeeName: emp.fullName, empCode: emp.empCode || "", monthYear: ctx.month };
          let hasAny = false;
          if (hasVal(pd)) { data.presentDays = Math.min(31, Math.max(0, num(pd))); hasAny = true; }
          if (hasVal(oh) && hasVal(od)) {
            data.otHours = Math.min(500, Math.max(0, num(oh)));
            data.otDays = Math.min(31, Math.max(0, num(od)));
            hasAny = true;
          } else if (hasVal(oh)) {
            data.otHours = Math.min(500, Math.max(0, num(oh)));
            data.otDays = Math.round(Math.min(31, data.otHours / hoursPerDay) * 1000) / 1000;
            hasAny = true;
          } else if (hasVal(od)) {
            data.otDays = Math.min(31, Math.max(0, num(od)));
            data.otHours = Math.round(data.otDays * hoursPerDay * 100) / 100;
            hasAny = true;
          }
          if (hasAny) updates.push({ id: `${ctx.month}_${emp.id}`, data });
        }
      }
      const fuzzyTxt = fuzzyCount ? ` • <span style="color:#d97706"><b>${fuzzyCount}</b> typo/order matched</span>` : "";
      const warnTxt = unknownSkills ? ` • <span style="color:var(--warn, #d97706)">${unknownSkills} unknown skill name(s) ignored</span>` : "";
      el.querySelector("#ru-preview").innerHTML = updates.length
        ? `Matched <b>${updates.length}</b> of ${rows.length} rows${fuzzyTxt}${autoFilledCount ? ` (<b>${autoFilledCount}</b> auto-filled from Skill Level)` : ""}${warnTxt}. <button type="button" class="btn btn-primary btn-sm" id="ru-apply">Apply &amp; Sync Now</button>`
        : `<span style="color:var(--danger)">0 matching changes found in this firm/site.${warnTxt}</span>`;
      const btn = el.querySelector("#ru-apply");
      if (btn) btn.onclick = async () => {
        btn.disabled = true;
        try {
          await ctx.batchSave(!isUploads ? "employees" : "attendance_entries", updates);
          ctx.toast(`Synced ${updates.length} rows to cloud!`, "ok");
          draw();
        } catch (err) {
          ctx.toast(`Sync failed: ${err.message}`, "err");
          btn.disabled = false;
        }
      };
    };
  };
  draw();
}

export function openHrLetterFlow(ctx, emp, type = "OFFER", opts = {}) {
  if (!emp) return;
  let mode = String(type || "OFFER").toUpperCase();
  const findFirm = (e) => ctx.firms().find((f) => f.id === e?.firmId) || ctx.firms()[0];
  const doPrint = (targetEmp, extraOpts = {}) => {
    const firm = findFirm(targetEmp);
    const html = buildHrLetterHtml(mode, firm, [targetEmp], { ...opts, ...extraOpts });
    if (!html) return;
    ctx.printHtml(html);
  };

  // For standard Experience Cert when all fields exist & not forced, print right away
  const isOfferLike = ["OFFER", "REAPPOINTMENT", "PROMOTION"].includes(mode);
  const readiness = validateLetterReadiness(emp, mode);
  if (!opts.forceDialog && mode === "EXPERIENCE" && readiness.ready) {
    doPrint(emp);
    ctx.toast("Experience Certificate ready!", "ok");
    return;
  }
  // If user wants immediate print for already-complete OFFER from New Joiners without forcing dialog:
  if (!opts.forceDialog && mode === "OFFER" && readiness.ready && opts.quickPrint) {
    doPrint(emp);
    ctx.toast("Offer / Appointment Letter ready!", "ok");
    return;
  }

  const firm = findFirm(emp);
  const siteList = sitesForFirm(firm, ctx.state.employees);
  const allSkills = ctx.state.skill_levels || [];
  const scopedSkills = [...allSkills]
    .filter((s) => skillMatchesScope(s, emp.firmId || firm?.id, emp.siteLocation || ""))
    .sort((a, b) => skillScopeRank(b, emp.firmId || firm?.id, emp.siteLocation || "") - skillScopeRank(a, emp.firmId || firm?.id, emp.siteLocation || "") || String(a.name || "").localeCompare(String(b.name || "")));
  const skillOptions = scopedSkills.length ? scopedSkills : allSkills;

  const initialSkillObj = (emp.skillLevelId ? allSkills.find((s) => s.id === emp.skillLevelId) : null)
    || findSkillLevel(allSkills, emp.skillLevelName || emp.designation, emp.firmId || firm?.id, emp.siteLocation || "")
    || null;

  let rateBasis = String(opts.rateBasis || (num(emp.actualDailyRate) > 0 ? "ACTUAL" : num(emp.complianceDailyRate) > 0 ? "COMPLIANCE" : "ACTUAL")).toUpperCase() === "COMPLIANCE" ? "COMPLIANCE" : "ACTUAL";
  const prevSkillName = emp.skillLevelName || emp.designation || "";
  const prevActualRate = num(emp.actualDailyRate);
  const prevCompRate = num(emp.complianceDailyRate);

  const missingKeys = new Set(readiness.missing.map((m) => m.key));
  const errStyle = (key) => (missingKeys.has(key) ? "border-color:#dc2626;background:#fef2f2" : "");
  const errNote = (key, msg) => (missingKeys.has(key) ? `<div style="color:#b91c1c;font-size:11px;margin-top:2px">${esc(msg)}</div>` : "");
  const initialRate = rateBasis === "COMPLIANCE"
    ? (prevCompRate > 0 ? prevCompRate : prevActualRate)
    : (prevActualRate > 0 ? prevActualRate : prevCompRate);
  const initialDesig = emp.designation || initialSkillObj?.name || "";

  const headingFor = (m) => m === "PROMOTION"
    ? "Promote / Salary Hike Letter"
    : m === "REAPPOINTMENT"
      ? "Re-appointment Letter"
      : m === "EXPERIENCE"
        ? "Complete Details — Experience Cert."
        : "Appointment Letter";

  ctx.openModal(`<div class="row-between" style="margin-bottom:10px">
      <div>
        <h3 style="margin:0" id="hl-modal-title">${headingFor(mode)}</h3>
        <div class="muted small">${esc(emp.fullName || "Worker")} • ${esc(emp.empCode || "No code")}${prevSkillName ? ` • Current: ${esc(prevSkillName)}` : ""}</div>
      </div>
      <button type="button" class="btn btn-sm" data-close>Close</button>
    </div>
    ${!readiness.ready ? `<div style="background:var(--warn-soft);border:1px solid var(--warn);color:var(--warn);border-radius:8px;padding:9px 12px;font-size:12px;margin-bottom:10px">
      <b>Missing ${readiness.missingCount} required field${readiness.missingCount === 1 ? "" : "s"}:</b>
      ${readiness.missing.map((m) => esc(m.label)).join(", ")}. Pick a Skill Level below to auto-fill trade &amp; rate.
    </div>` : ""}
    <div id="hl-delta-banner" style="display:none;border-radius:8px;padding:9px 12px;font-size:12px;margin-bottom:10px;border:1px solid var(--border)"></div>
    <form id="hl-fill-form" class="form-grid">
      ${mode !== "EXPERIENCE" ? `
      <div class="field"><label>Letter Type</label>
        <select name="letterMode" id="hl-mode">
          <option value="OFFER" ${mode === "OFFER" ? "selected" : ""}>Offer / Appointment Letter</option>
          <option value="REAPPOINTMENT" ${mode === "REAPPOINTMENT" ? "selected" : ""}>Re-appointment Letter</option>
          <option value="PROMOTION" ${mode === "PROMOTION" ? "selected" : ""}>Promotion / Salary Revision Letter</option>
        </select>
      </div>
      <div class="field"><label>Rate Basis on Letter</label>
        <div class="row" style="gap:6px">
          <button type="button" class="chip ${rateBasis === "ACTUAL" ? "active" : ""}" id="hl-basis-actual" style="flex:1">Actual Rate</button>
          <button type="button" class="chip ${rateBasis === "COMPLIANCE" ? "active" : ""}" id="hl-basis-comp" style="flex:1">Compliance Rate</button>
        </div>
      </div>
      <div class="field full"><label>Skill Level (Auto-fills Designation &amp; Rate)</label>
        <select name="skillLevelId" id="hl-skill">
          <option value="">— Select Skill Level (${skillOptions.length} configured) —</option>
          ${skillOptions.map((s) => `<option value="${esc(s.id)}" ${initialSkillObj?.id === s.id ? "selected" : ""}>${esc(s.name)} — Actual ₹${fmtNum(s.actualDailyRate)}/d • Comp ₹${fmtNum(s.complianceDailyRate)}/d</option>`).join("")}
        </select>
      </div>` : ""}
      <div class="field"><label>Full Name *</label><input name="fullName" class="input" value="${esc(emp.fullName || "")}" style="${errStyle("fullName")}" required />${errNote("fullName", "Required on letter")}</div>
      <div class="field"><label>Employee Code *</label><input name="empCode" class="input mono" value="${esc(emp.empCode || "")}" style="${errStyle("empCode")}" required />${errNote("empCode", "Required for Ref No. & record")}</div>
      <div class="field"><label>Designation / Trade *</label><input name="designation" id="hl-desig" class="input" value="${esc(initialDesig)}" placeholder="Auto-filled from Skill Level" style="${errStyle("designation")}" required />${errNote("designation", "Pick a Skill Level or enter trade")}</div>
      <div class="field"><label>Contract Site *</label><select name="siteLocation" id="hl-site" style="${errStyle("siteLocation")}" required><option value="">Select site…</option>${siteOptionsHtml(siteList, emp.siteLocation || "")}</select>${errNote("siteLocation", "Select deployment site")}</div>
      <div class="field"><label>Mobile Number (10 digits) *</label><input name="mobileNumber" type="tel" class="input mono" value="${esc(emp.mobileNumber || "")}" placeholder="10-digit mobile" style="${errStyle("mobileNumber")}" required />${errNote("mobileNumber", "Enter valid 10-digit mobile")}</div>
      ${isOfferLike
        ? `<div class="field"><label id="hl-rate-lbl">${rateBasis === "COMPLIANCE" ? "Compliance" : "Actual"} Daily Wage Rate (₹) *</label><input name="dailyRate" id="hl-rate" type="number" step="0.01" min="1" class="input mono" value="${esc(initialRate > 0 ? initialRate : "")}" placeholder="Auto-filled from Skill" style="${errStyle("actualDailyRate")}" required />${errNote("actualDailyRate", "Must be > 0")}</div>`
        : `<div class="field"><label>Date of Exit *</label><input name="dateOfExit" type="date" class="input" value="${esc(normalizeIsoDate(emp.dateOfExit || "") || todayIso())}" style="${errStyle("dateOfExit")}" required />${errNote("dateOfExit", "Required relieving date")}</div>`
      }
      <div class="field"><label id="hl-date-lbl">${mode === "PROMOTION" ? "Effective Date *" : mode === "REAPPOINTMENT" ? "Re-appointment Date *" : "Date of Joining *"}</label><input name="effectiveDate" id="hl-date" type="date" class="input" value="${esc(mode === "OFFER" || mode === "EXPERIENCE" ? (normalizeIsoDate(emp.dateOfJoining || "") || todayIso()) : todayIso())}" style="${errStyle("dateOfJoining")}" required />${errNote("dateOfJoining", "Required date")}</div>
      <div class="field"><label>Client Company (Optional)</label><input name="clientCompanyName" class="input" value="${esc(opts.clientCompanyName || "")}" placeholder="Shown beside site name" /></div>
      <div class="field full"><label>${mode === "EXPERIENCE" ? "Conduct / Relieving Remarks (Optional)" : mode === "PROMOTION" ? "Revision Remarks (Optional)" : "Additional Terms (Optional)"}</label><textarea name="customRemarks" class="input" rows="2" placeholder="${mode === "EXPERIENCE" ? "Leave blank for standard conduct paragraph" : "Optional clause appended to letter"}">${esc(opts.customRemarks || "")}</textarea></div>
      ${mode !== "EXPERIENCE" ? `<label class="field full row small" style="flex-direction:row;align-items:center;gap:8px;cursor:pointer"><input type="checkbox" name="appendRevisionLog" id="hl-log" ${mode !== "OFFER" ? "checked" : ""} /> Record dated skill/rate revision entry in worker profile notes</label>` : ""}
      <div id="hl-err" class="field full" style="color:#b91c1c;font-size:12px;display:none"></div>
      <div class="field full row" style="justify-content:flex-end;gap:8px">
        <button type="button" class="btn" data-close>Cancel</button>
        <button type="submit" class="btn btn-primary" id="hl-save-btn">Save &amp; Generate</button>
      </div>
    </form>`);

  wireSiteAddSelect(document.querySelector("#hl-site"), ctx, () => firm?.id || ctx.firms()[0]?.id);

  const skillSel = document.querySelector("#hl-skill");
  const modeSel = document.querySelector("#hl-mode");
  const desigIn = document.querySelector("#hl-desig");
  const rateIn = document.querySelector("#hl-rate");
  const rateLbl = document.querySelector("#hl-rate-lbl");
  const dateLbl = document.querySelector("#hl-date-lbl");
  const dateIn = document.querySelector("#hl-date");
  const deltaBox = document.querySelector("#hl-delta-banner");
  const btnActual = document.querySelector("#hl-basis-actual");
  const btnComp = document.querySelector("#hl-basis-comp");
  const titleEl = document.querySelector("#hl-modal-title");
  const logCb = document.querySelector("#hl-log");

  const getPrevBasisRate = () => (rateBasis === "COMPLIANCE" ? prevCompRate : prevActualRate);
  const updateDeltaBanner = () => {
    if (!deltaBox || mode === "EXPERIENCE" || !rateIn) return;
    const prevR = getPrevBasisRate();
    const nextR = num(rateIn.value);
    const sk = skillSel ? allSkills.find((s) => s.id === skillSel.value) : null;
    if (nextR <= 0) { deltaBox.style.display = "none"; return; }
    const delta = computeRateDelta(prevR, nextR);
    if (mode === "PROMOTION" || (prevR > 0 && Math.abs(nextR - prevR) > 0.01)) {
      const bg = delta.kind === "hike" ? "var(--success-soft)" : delta.kind === "cut" ? "var(--warn-soft)" : "var(--surface-alt)";
      const fg = delta.kind === "hike" ? "var(--success)" : delta.kind === "cut" ? "var(--warn)" : "var(--text)";
      deltaBox.style.display = "block";
      deltaBox.style.background = bg;
      deltaBox.style.color = fg;
      deltaBox.style.borderColor = fg;
      const roleSwap = sk && prevSkillName && sk.name !== prevSkillName ? `${esc(prevSkillName)} → <b>${esc(sk.name)}</b> • ` : "";
      deltaBox.innerHTML = `${roleSwap}<span class="mono"><b>₹${fmtNum(prevR)}/d → ₹${fmtNum(nextR)}/d</b></span> (${rateBasis === "COMPLIANCE" ? "Compliance" : "Actual"}) — <b>${esc(delta.label)}</b>`;
    } else {
      deltaBox.style.display = "none";
    }
  };

  const applySkillToFields = () => {
    if (!skillSel) return;
    const sk = allSkills.find((s) => s.id === skillSel.value);
    if (!sk) { updateDeltaBanner(); return; }
    if (desigIn) desigIn.value = sk.name;
    const chosenRate = rateBasis === "COMPLIANCE"
      ? (num(sk.complianceDailyRate) > 0 ? num(sk.complianceDailyRate) : num(sk.actualDailyRate))
      : (num(sk.actualDailyRate) > 0 ? num(sk.actualDailyRate) : num(sk.complianceDailyRate));
    if (rateIn && chosenRate > 0) rateIn.value = chosenRate;
    updateDeltaBanner();
  };

  const setBasis = (nextBasis) => {
    rateBasis = nextBasis;
    btnActual?.classList.toggle("active", rateBasis === "ACTUAL");
    btnComp?.classList.toggle("active", rateBasis === "COMPLIANCE");
    if (rateLbl) rateLbl.textContent = `${rateBasis === "COMPLIANCE" ? "Compliance" : "Actual"} Daily Wage Rate (₹) *`;
    const sk = skillSel ? allSkills.find((s) => s.id === skillSel.value) : null;
    const targetRate = sk
      ? (rateBasis === "COMPLIANCE" ? (num(sk.complianceDailyRate) || num(sk.actualDailyRate)) : (num(sk.actualDailyRate) || num(sk.complianceDailyRate)))
      : (rateBasis === "COMPLIANCE" ? (prevCompRate || prevActualRate) : (prevActualRate || prevCompRate));
    if (rateIn && targetRate > 0) rateIn.value = targetRate;
    updateDeltaBanner();
  };

  btnActual?.addEventListener("click", () => setBasis("ACTUAL"));
  btnComp?.addEventListener("click", () => setBasis("COMPLIANCE"));
  skillSel?.addEventListener("change", applySkillToFields);
  rateIn?.addEventListener("input", updateDeltaBanner);
  modeSel?.addEventListener("change", () => {
    mode = modeSel.value;
    if (titleEl) titleEl.textContent = headingFor(mode);
    if (dateLbl) dateLbl.textContent = mode === "PROMOTION" ? "Effective Date *" : mode === "REAPPOINTMENT" ? "Re-appointment Date *" : "Date of Joining *";
    if (dateIn && mode !== "OFFER") dateIn.value = todayIso();
    if (logCb) logCb.checked = mode !== "OFFER";
    updateDeltaBanner();
  });
  updateDeltaBanner();

  document.querySelector("#hl-fill-form").onsubmit = async (ev) => {
    ev.preventDefault();
    const fd = new FormData(ev.target);
    const errBox = document.querySelector("#hl-err");
    const rawSite = String(fd.get("siteLocation") || "").trim();
    const siteClean = rawSite === "__ADD_NEW__" ? "" : canonicalSiteName(rawSite);
    const pickedSkill = mode !== "EXPERIENCE" && fd.get("skillLevelId")
      ? allSkills.find((s) => s.id === String(fd.get("skillLevelId")))
      : null;
    const enteredRate = Math.max(0, num(fd.get("dailyRate")));
    const effectiveDateIso = normalizeIsoDate(String(fd.get("effectiveDate") || "").trim()) || todayIso();

    const patch = {
      fullName: String(fd.get("fullName") || "").trim(),
      empCode: String(fd.get("empCode") || "").trim(),
      designation: String(fd.get("designation") || "").trim() || (pickedSkill?.name || ""),
      siteLocation: siteClean,
      mobileNumber: String(fd.get("mobileNumber") || "").replace(/\D/g, "").slice(-10)
    };
    if (mode === "OFFER" || mode === "EXPERIENCE") {
      patch.dateOfJoining = effectiveDateIso;
    } else if (!emp.dateOfJoining) {
      patch.dateOfJoining = effectiveDateIso;
    }
    if (pickedSkill) {
      patch.skillLevelId = pickedSkill.id;
      patch.skillLevelName = pickedSkill.name;
      if (num(pickedSkill.actualDailyRate) > 0 && rateBasis !== "ACTUAL") patch.actualDailyRate = num(pickedSkill.actualDailyRate);
      if (num(pickedSkill.actualOtHourlyRate) > 0) patch.actualOtHourlyRate = num(pickedSkill.actualOtHourlyRate);
      if (num(pickedSkill.complianceDailyRate) > 0 && rateBasis !== "COMPLIANCE") patch.complianceDailyRate = num(pickedSkill.complianceDailyRate);
      if (num(pickedSkill.complianceOtHourlyRate) > 0) patch.complianceOtHourlyRate = num(pickedSkill.complianceOtHourlyRate);
    }
    if (mode !== "EXPERIENCE") {
      if (rateBasis === "COMPLIANCE") patch.complianceDailyRate = enteredRate;
      else patch.actualDailyRate = enteredRate;
    } else {
      patch.dateOfExit = normalizeIsoDate(String(fd.get("dateOfExit") || "").trim());
    }

    const refNo = buildHrLetterRef(mode, firm, { ...emp, ...patch });
    if (mode !== "EXPERIENCE" && fd.get("appendRevisionLog")) {
      const logLine = formatRevisionLogEntry({
        mode,
        effectiveDate: effectiveDateIso,
        oldSkill: prevSkillName || emp.designation,
        newSkill: patch.skillLevelName || patch.designation,
        oldRate: getPrevBasisRate(),
        newRate: enteredRate,
        rateBasis,
        refNo
      });
      const existingNotes = String(emp.notes || "").trim();
      patch.notes = existingNotes ? `${logLine}\n${existingNotes}`.slice(0, 1000) : logLine;
    }

    const merged = { ...emp, ...patch };
    const recheck = validateLetterReadiness(merged, mode);
    if (!recheck.ready) {
      if (errBox) {
        errBox.style.display = "block";
        errBox.textContent = `Please complete: ${recheck.missing.map((m) => m.label).join(", ")}`;
      }
      return;
    }
    const btn = document.querySelector("#hl-save-btn");
    if (btn) { btn.disabled = true; btn.textContent = "Saving…"; }
    try {
      await ctx.saveDoc("employees", emp.id, patch);
      if (pickedSkill && isBreakupConfigured(pickedSkill.complianceBreakup || pickedSkill) && ctx.saveEmployeeComplianceBreakup) {
        await ctx.saveEmployeeComplianceBreakup(emp.id, normalizeBreakup(pickedSkill.complianceBreakup || pickedSkill)).catch(() => {});
      }
      const clientCompanyName = String(fd.get("clientCompanyName") || "").trim();
      const customRemarks = String(fd.get("customRemarks") || "").trim();
      ctx.closeModal();
      ctx.toast("Profile synced & letter generated!", "ok");
      doPrint(merged, {
        clientCompanyName,
        customRemarks,
        rateBasis,
        effectiveDate: effectiveDateIso,
        prevSkillName,
        prevDesignation: emp.designation || prevSkillName,
        prevDailyRate: getPrevBasisRate()
      });
    } catch (err) {
      if (errBox) { errBox.style.display = "block"; errBox.textContent = `Save failed: ${err.message}`; }
      if (btn) { btn.disabled = false; btn.textContent = "Save & Generate"; }
    }
  };
}

export function renderLifecycle(el, ctx) {
  let tab = "joiners";
  const openTransferModal = (preselectEmpId = "") => {
    const workers = ctx.state.employees.filter((e) => e.employmentStatus !== "INACTIVE").sort((a, b) => a.fullName.localeCompare(b.fullName));
    const allSites = allSitesList(ctx.firms(), ctx.state.employees);
    ctx.openModal(`<div class="row-between" style="margin-bottom:10px"><h3 style="margin:0">Transfer Worker</h3><button type="button" class="btn btn-sm" data-close>Close</button></div>
      <form id="tr-form" class="form-grid">
        <div class="field full"><label>Worker *</label><input id="tr-q" class="input" placeholder="Search worker…" /><select name="employeeId" id="tr-sel" size="4" required>${workers.map((w) => `<option value="${esc(w.id)}" ${w.id === preselectEmpId ? "selected" : ""}>${esc(w.fullName)} (${esc(w.siteLocation)})</option>`).join("")}</select></div>
        <div class="field"><label>To Site *</label><select name="toSite" id="tr-site" required>${siteOptionsHtml(allSites, ctx.site === ALL_SITES ? (allSites[0] || "") : ctx.site)}</select></div>
        <div class="field"><label>Date</label><input name="transferDate" type="date" class="input" value="${todayIso()}" /></div>
        <div class="field full"><label>Reason</label><input name="reason" class="input" value="Client Requirement" /></div>
        <div class="field full row" style="justify-content:flex-end"><button type="submit" class="btn btn-primary">Confirm Transfer</button></div>
      </form>`);
    wireSiteAddSelect(document.querySelector("#tr-site"), ctx, () => {
      const w = workers.find((x) => x.id === document.querySelector("#tr-sel")?.value);
      return w?.firmId || ctx.firms()[0]?.id;
    });
    document.querySelector("#tr-q").oninput = (ev) => {
      const f = workers.filter((w) => matchesEmployeeQuery(w, ev.target.value));
      document.querySelector("#tr-sel").innerHTML = f.map((w) => `<option value="${esc(w.id)}">${esc(w.fullName)} (${esc(w.siteLocation)})</option>`).join("");
    };
    document.querySelector("#tr-form").onsubmit = async (ev) => {
      ev.preventDefault(); const fd = new FormData(ev.target);
      const w = workers.find((x) => x.id === fd.get("employeeId")); if (!w) return;
      const toSite = canonicalSiteName(fd.get("toSite")); if (!toSite || toSite === "__ADD_NEW__") return;
      const dt = fd.get("transferDate") || todayIso();
      try {
        await ctx.saveDoc("worker_transfers", `tr_${Date.now()}`, { employeeId: w.id, employeeName: w.fullName, empCode: w.empCode || "", fromFirmId: w.firmId, toFirmId: w.firmId, fromSite: canonicalSiteName(w.siteLocation || ""), toSite, transferDate: dt, reason: fd.get("reason") || "", note: "" });
        await ctx.saveDoc("employees", w.id, { siteLocation: toSite, lastTransferDate: dt });
        ctx.closeModal(); ctx.toast("Worker transferred & synced!", "ok");
      } catch (err) { ctx.toast(`Transfer failed: ${err.message}`, "err"); }
    };
  };

  const draw = () => {
    const scopedEmps = ctx.state.employees.filter((e) => inScope(ctx, e));
    const curYm = todayIso().slice(0, 7);
    const prevDate = new Date();
    prevDate.setMonth(prevDate.getMonth() - 1);
    const prevYm = prevDate.toISOString().slice(0, 7);
    const activeScoped = scopedEmps.filter((e) => e.employmentStatus !== "INACTIVE");
    const recentJoiners = activeScoped
      .filter((e) => {
        const doj = normalizeIsoDate(e.dateOfJoining || "");
        return doj.startsWith(curYm) || doj.startsWith(prevYm);
      })
      .sort((a, b) => normalizeIsoDate(b.dateOfJoining || "").localeCompare(normalizeIsoDate(a.dateOfJoining || "")));
    const joiners = recentJoiners.length
      ? recentJoiners
      : activeScoped
          .filter((e) => e.dateOfJoining)
          .sort((a, b) => normalizeIsoDate(b.dateOfJoining || "").localeCompare(normalizeIsoDate(a.dateOfJoining || "")))
          .slice(0, 15);
    const finalJoiners = joiners.length ? joiners : activeScoped.slice(0, 15);

    const portalPending = scopedEmps.filter((e) => (e.employmentStatus === "INACTIVE" || e.dateOfExit) && ((e.uanNumber && !e.epfoExitMarked) || (e.esiNumber && !e.esicExitMarked)));
    const transfers = [...ctx.state.worker_transfers].filter((t) => ctx.firmId === ALL_FIRMS_ID || t.fromFirmId === ctx.firmId || t.toFirmId === ctx.firmId).sort((a, b) => String(b.transferDate || "").localeCompare(String(a.transferDate || "")));
    const fnfs = [...ctx.state.exit_settlements].filter((f) => inScope(ctx, f)).sort((a, b) => String(b.dateOfExit || "").localeCompare(String(a.dateOfExit || "")));

    el.innerHTML = `
      <div class="card">
        <div class="row-between">
          <div class="row" style="flex-wrap:wrap">
            <button class="chip ${tab === "joiners" ? "active" : ""}" data-t="joiners">New Joiners (${finalJoiners.length})</button>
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
      ${tab === "joiners" ? `<div class="table-wrap"><table>
        <thead><tr><th>Worker</th><th>Site</th><th>DOJ</th><th class="num">Daily Rate</th><th>Letter Status</th><th>Actions</th></tr></thead>
        <tbody>${finalJoiners.map((e) => {
          const chk = validateLetterReadiness(e, "OFFER");
          return `<tr>
            <td><div class="bold">${esc(e.fullName)}</div><div class="muted small">${esc(e.empCode || "—")} • ${esc(e.designation || "No designation")}</div></td>
            <td>${esc(e.siteLocation || "—")}</td>
            <td class="mono small">${e.dateOfJoining ? esc(formatDisplayDate(e.dateOfJoining)) : "—"}</td>
            <td class="num mono">${num(e.actualDailyRate) > 0 ? formatInr(e.actualDailyRate) : (num(e.complianceDailyRate) > 0 ? `${formatInr(e.complianceDailyRate)} (C)` : "—")}</td>
            <td><span class="pill ${chk.ready ? "ok" : "warn"}">${chk.ready ? "Letter Ready" : `Missing ${chk.missingCount}`}</span></td>
            <td class="row" style="gap:6px">
              <button class="btn btn-primary btn-sm" data-offer="${esc(e.id)}">Offer Letter</button>
              <button class="btn btn-sm" data-tr-emp="${esc(e.id)}">Transfer</button>
            </td>
          </tr>`;
        }).join("") || `<tr><td colspan="6" class="muted" style="text-align:center;padding:24px">No active employees found in this firm/site.</td></tr>`}</tbody>
      </table></div>` : tab === "exits" ? `<div class="table-wrap"><table>
        <thead><tr><th>Worker</th><th>Site</th><th>Exit Date</th><th>UAN</th><th>ESIC IP</th><th>Actions</th></tr></thead>
        <tbody>${portalPending.map((e) => {
          const chk = validateLetterReadiness(e, "EXPERIENCE");
          return `<tr><td class="bold">${esc(e.fullName)}</td><td>${esc(e.siteLocation)}</td><td class="mono">${esc(e.dateOfExit || "—")}</td><td class="mono">${esc(e.uanNumber || "—")}</td><td class="mono">${esc(e.esiNumber || "—")}</td>
            <td class="row" style="gap:6px;flex-wrap:wrap">
              <button class="btn btn-primary btn-sm" data-exp="${esc(e.id)}">${chk.ready ? "Experience Cert." : `Exp. Cert (${chk.missingCount})`}</button>
              ${e.uanNumber && !e.epfoExitMarked ? `<button class="btn btn-sm" data-epfo="${esc(e.id)}">Mark EPFO</button>` : ""}
              ${e.esiNumber && !e.esicExitMarked ? `<button class="btn btn-sm" data-esic="${esc(e.id)}">Mark ESIC</button>` : ""}
            </td></tr>`;
        }).join("") || `<tr><td colspan="6" class="muted" style="text-align:center;padding:24px">All EPFO/ESIC exits are up to date!</td></tr>`}</tbody>
      </table></div>` : tab === "transfers" ? `<div class="table-wrap"><table>
        <thead><tr><th>Date</th><th>Worker</th><th>From</th><th>To</th><th>Reason</th></tr></thead>
        <tbody>${transfers.map((t) => `<tr><td class="mono">${esc(t.transferDate)}</td><td class="bold">${esc(t.employeeName)}</td><td>${esc(t.fromSite)}</td><td>${esc(t.toSite)}</td><td>${esc(t.reason)}</td></tr>`).join("") || `<tr><td colspan="5" class="muted" style="text-align:center;padding:24px">No transfers logged yet.</td></tr>`}</tbody>
      </table></div>` : `<div class="table-wrap"><table>
        <thead><tr><th>Worker</th><th>Exit Date</th><th class="num">Dues</th><th class="num">Adv Ded</th><th class="num">PPE Ded</th><th class="num">Net F&amp;F</th><th>Status</th><th></th></tr></thead>
        <tbody>${fnfs.map((f) => `<tr><td class="bold">${esc(f.employeeName)}</td><td class="mono">${esc(f.dateOfExit)}</td><td class="num">${formatInr(num(f.pendingWages) + num(f.otPay) + num(f.bonusOrArrears))}</td><td class="num">${formatInr(f.advanceDeduction)}</td><td class="num">${formatInr(f.ppeDeduction)}</td><td class="num bold">${formatInr(f.netSettlement)}</td><td><span class="pill ${f.settlementStatus === "SETTLED" ? "ok" : "warn"}">${esc(f.settlementStatus)}</span></td>
          <td class="num"><button class="btn btn-sm" data-nd="${esc(f.id)}">No-Dues PDF</button> ${f.settlementStatus !== "SETTLED" ? `<button class="btn btn-success btn-sm" data-settle="${esc(f.id)}">Settle</button>` : ""}</td></tr>`).join("") || `<tr><td colspan="8" class="muted" style="text-align:center;padding:24px">No F&amp;F settlements yet.</td></tr>`}</tbody>
      </table></div>`}`;

    el.querySelectorAll("[data-t]").forEach((b) => b.onclick = () => { tab = b.dataset.t; draw(); });
    el.querySelectorAll("[data-offer]").forEach((b) => b.onclick = () => {
      const emp = ctx.state.employees.find((x) => x.id === b.dataset.offer);
      openHrLetterFlow(ctx, emp, "OFFER");
    });
    el.querySelectorAll("[data-tr-emp]").forEach((b) => b.onclick = () => openTransferModal(b.dataset.trEmp));
    el.querySelectorAll("[data-exp]").forEach((b) => b.onclick = () => {
      const emp = ctx.state.employees.find((x) => x.id === b.dataset.exp);
      openHrLetterFlow(ctx, emp, "EXPERIENCE");
    });
    el.querySelectorAll("[data-epfo]").forEach((b) => b.onclick = async () => {
      try {
        await ctx.saveDoc("employees", b.dataset.epfo, { epfoExitMarked: true, epfoExitDate: todayIso() });
        ctx.toast("EPFO exit marked!", "ok");
      } catch (err) { ctx.toast(`EPFO update failed: ${err.message}`, "err"); }
    });
    el.querySelectorAll("[data-esic]").forEach((b) => b.onclick = async () => {
      try {
        await ctx.saveDoc("employees", b.dataset.esic, { esicExitMarked: true, esicExitDate: todayIso() });
        ctx.toast("ESIC exit marked!", "ok");
      } catch (err) { ctx.toast(`ESIC update failed: ${err.message}`, "err"); }
    });
    el.querySelectorAll("[data-settle]").forEach((b) => b.onclick = async () => {
      try {
        await ctx.saveDoc("exit_settlements", b.dataset.settle, { settlementStatus: "SETTLED", paymentDate: todayIso() });
        ctx.toast("F&F marked Settled!", "ok");
      } catch (err) { ctx.toast(`Settlement update failed: ${err.message}`, "err"); }
    });
    el.querySelectorAll("[data-nd]").forEach((b) => b.onclick = () => {
      const f = fnfs.find((x) => x.id === b.dataset.nd);
      ctx.printHtml(`<div class="print-sheet"><h2>Full &amp; Final Settlement / No-Dues Voucher</h2><p><b>Worker:</b> ${esc(f.employeeName)} (${esc(f.empCode)}) • <b>Site:</b> ${esc(f.siteLocation)} • <b>Exit:</b> ${esc(f.dateOfExit)} (${esc(f.exitReason)})</p><p>Pending Wages: ${formatInr(f.pendingWages)} | OT: ${formatInr(f.otPay)} | Bonus/Arrears: ${formatInr(f.bonusOrArrears)}</p><p>Advance Recovery: -${formatInr(f.advanceDeduction)} | Unreturned PPE: -${formatInr(f.ppeDeduction)} | Statutory/Other: -${formatInr(num(f.statutoryDeduction) + num(f.otherDeduction))}</p><h3>Net Settlement Payable: ${formatInr(f.netSettlement)} (${esc(f.settlementStatus)})</h3></div>`);
    });
    el.querySelector("#lc-transfer").onclick = () => openTransferModal();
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
        try {
          await ctx.saveDoc("exit_settlements", `fnf_${Date.now()}`, {
            employeeId: w.id, employeeName: w.fullName, empCode: w.empCode || "", firmId: w.firmId, siteLocation: w.siteLocation || "",
            dateOfJoining: w.dateOfJoining || "", dateOfExit: fd.get("dateOfExit") || todayIso(), exitReason: fd.get("exitReason"),
            pendingWages: pw, otPay: ot, bonusOrArrears: 0, advanceDeduction: adv, ppeDeduction: ppe, statutoryDeduction: 0, otherDeduction: 0,
            netSettlement: pw + ot - adv - ppe, settlementStatus: "PENDING", paymentDate: "", paymentMode: "Bank Transfer", settledPpeIdsCsv: "", advanceRecoveryLogged: false, remarks: ""
          });
          await ctx.saveDoc("employees", w.id, { employmentStatus: "INACTIVE", dateOfExit: fd.get("dateOfExit") || todayIso(), exitReason: fd.get("exitReason") });
          ctx.closeModal(); ctx.toast("F&F created & worker marked inactive!", "ok");
        } catch (err) { ctx.toast(`F&F save failed: ${err.message}`, "err"); }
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
  el.querySelectorAll("[data-ret]").forEach((b) => b.onclick = async () => {
    try {
      await ctx.saveDoc("ppe_issues", b.dataset.ret, { status: "RETURNED", returnDate: todayIso() });
      ctx.toast("Marked returned!", "ok");
    } catch (err) { ctx.toast(`PPE update failed: ${err.message}`, "err"); }
  });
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
      try {
        await ctx.saveDoc("ppe_issues", `ppe_${Date.now()}`, { firmId: w.firmId, employeeId: w.id, employeeName: w.fullName, siteLocation: w.siteLocation || "", category: fd.get("category"), itemLabel: String(fd.get("itemLabel") || "").trim(), quantity: Math.max(1, num(fd.get("quantity"), 1)), unitCost: num(fd.get("unitCost")), issueDate: todayIso(), returnDate: "", status: "ISSUED", note: "" });
        ctx.closeModal(); ctx.toast("PPE issued!", "ok");
      } catch (err) { ctx.toast(`PPE issue failed: ${err.message}`, "err"); }
    };
  };
}

export function renderHiringBoard(el, ctx) {
  const reqs = ctx.state.job_requisitions.filter((r) => inScope(ctx, r));
  const cands = ctx.state.candidates.filter((c) => ctx.firmId === ALL_FIRMS_ID || c.firmId === ctx.firmId);
  const allSkills = ctx.state.skill_levels || [];
  el.innerHTML = `
    <div class="grid-2">
      <div class="card">
        <div class="card-header"><h3 class="card-title">Open Requisitions (${reqs.length})</h3><button class="btn btn-primary btn-sm" id="hr-add-req">+ Need</button></div>
        ${reqs.map((r) => `<div class="list-row"><div><b>${esc(r.roleTrade)}</b> <span class="pill ${r.urgency === "URGENT" ? "err" : "info"}">${esc(r.urgency)}</span><div class="muted small">${esc(r.siteLocation)} • ${num(r.headcountFilled)}/${num(r.headcountNeeded)} filled</div></div><span class="mono small">${formatInr(r.dailyRateBudget)}/d</span></div>`).join("") || `<p class="muted small">No open requisitions.</p>`}
      </div>
      <div class="card">
        <div class="card-header"><h3 class="card-title">Candidates (${cands.length})</h3><button class="btn btn-primary btn-sm" id="hr-add-cand">+ Candidate</button></div>
        ${cands.map((c) => `<div class="list-row">
          <div><b>${esc(c.fullName)}</b><div class="muted small">${esc(c.skillTrade || "—")} • ${esc(c.preferredSite || "—")} • ${esc(c.mobileNumber || "—")}${num(c.expectedDailyRate) > 0 ? ` • ₹${fmtNum(c.expectedDailyRate)}/d` : ""}</div></div>
          <div class="row" style="gap:6px">
            <span class="pill ${c.stage === "HIRED" ? "ok" : "info"}">${esc(c.stage)}</span>
            ${c.stage !== "HIRED" ? `<button type="button" class="btn btn-primary btn-sm" data-hire-cand="${esc(c.id)}">Hire → Crew</button>` : ""}
          </div>
        </div>`).join("") || `<p class="muted small">No candidates added yet.</p>`}
      </div>
    </div>`;

  el.querySelectorAll("[data-hire-cand]").forEach((btn) => {
    btn.onclick = () => {
      const c = cands.find((x) => x.id === btn.dataset.hireCand);
      if (!c) return;
      const sk = findSkillLevel(allSkills, c.skillTrade, c.firmId, c.preferredSite);
      if (ctx.openEmployeeModalWithPrefill) {
        ctx.openEmployeeModalWithPrefill({
          firmId: c.firmId,
          fullName: c.fullName || "",
          mobileNumber: c.mobileNumber || "",
          siteLocation: c.preferredSite || "",
          designation: sk?.name || c.skillTrade || "",
          skillLevelId: sk?.id || "",
          skillLevelName: sk?.name || "",
          actualDailyRate: num(sk?.actualDailyRate) || num(c.expectedDailyRate) || 0,
          actualOtHourlyRate: num(sk?.actualOtHourlyRate) || 0,
          complianceDailyRate: num(sk?.complianceDailyRate) || 0,
          complianceOtHourlyRate: num(sk?.complianceOtHourlyRate) || 0,
          dateOfJoining: todayIso(),
          _hiredCandidateId: c.id
        });
      }
    };
  });

  el.querySelector("#hr-add-req").onclick = () => {
    const f = ctx.firms().find((x) => x.id === ctx.firmId) || ctx.firms()[0];
    const siteList = sitesForFirm(f, ctx.state.employees);
    const scopedSkills = allSkills.filter((s) => skillMatchesScope(s, f?.id, ctx.site === ALL_SITES ? "" : ctx.site));
    const opts = scopedSkills.length ? scopedSkills : allSkills;
    ctx.openModal(`<div class="row-between" style="margin-bottom:10px"><h3 style="margin:0">Add Manpower Requisition</h3><button type="button" class="btn btn-sm" data-close>Close</button></div><form id="req-f" class="form-grid">
      ${opts.length ? `<div class="field full"><label>Skill Level (Auto-fills Trade &amp; Budget)</label><select id="req-skill"><option value="">— Choose Skill Level —</option>${opts.map((s) => `<option value="${esc(s.id)}">${esc(s.name)} — ₹${fmtNum(s.actualDailyRate)}/d</option>`).join("")}</select></div>` : ""}
      <div class="field"><label>Role / Trade *</label><input name="roleTrade" id="req-role" class="input" required /></div>
      <div class="field"><label>Site</label><select name="siteLocation" id="req-site">${siteOptionsHtml(siteList, ctx.site === ALL_SITES ? (siteList[0] || "") : ctx.site)}</select></div>
      <div class="field"><label>Headcount Needed</label><input name="headcountNeeded" type="number" min="1" class="input" value="1" /></div>
      <div class="field"><label>Daily Rate Budget (₹)</label><input name="dailyRateBudget" id="req-rate" type="number" class="input" value="600" /></div>
      <div class="field"><label>Urgency</label><select name="urgency"><option>NORMAL</option><option>URGENT</option></select></div>
      <div class="field full row" style="justify-content:flex-end"><button type="button" class="btn" data-close>Cancel</button><button type="submit" class="btn btn-primary">Save</button></div></form>`);
    wireSiteAddSelect(document.querySelector("#req-site"), ctx, () => f.id);
    document.querySelector("#req-skill")?.addEventListener("change", (ev) => {
      const sk = allSkills.find((s) => s.id === ev.target.value);
      if (!sk) return;
      document.querySelector("#req-role").value = sk.name;
      if (num(sk.actualDailyRate) > 0) document.querySelector("#req-rate").value = num(sk.actualDailyRate);
    });
    document.querySelector("#req-f").onsubmit = async (ev) => {
      ev.preventDefault(); const fd = new FormData(ev.target);
      const rawSite = fd.get("siteLocation") || "";
      try {
        await ctx.saveDoc("job_requisitions", `req_${Date.now()}`, { firmId: ctx.firmId === ALL_FIRMS_ID ? f.id : ctx.firmId, siteLocation: rawSite === "__ADD_NEW__" ? "" : canonicalSiteName(rawSite), roleTrade: fd.get("roleTrade"), headcountNeeded: Math.max(1, num(fd.get("headcountNeeded"), 1)), headcountFilled: 0, dailyRateBudget: num(fd.get("dailyRateBudget")), urgency: fd.get("urgency"), targetDate: "", status: "OPEN", note: "" });
        ctx.closeModal(); ctx.toast("Requisition added!", "ok");
      } catch (err) { ctx.toast(`Requisition failed: ${err.message}`, "err"); }
    };
  };
  el.querySelector("#hr-add-cand").onclick = () => {
    const f = ctx.firms().find((x) => x.id === ctx.firmId) || ctx.firms()[0];
    const siteList = sitesForFirm(f, ctx.state.employees);
    const scopedSkills = allSkills.filter((s) => skillMatchesScope(s, f?.id, ctx.site === ALL_SITES ? "" : ctx.site));
    const opts = scopedSkills.length ? scopedSkills : allSkills;
    ctx.openModal(`<div class="row-between" style="margin-bottom:10px"><h3 style="margin:0">Add Candidate</h3><button type="button" class="btn btn-sm" data-close>Close</button></div><form id="cn-f" class="form-grid">
      <div class="field"><label>Full Name *</label><input name="fullName" class="input" required /></div>
      <div class="field"><label>Mobile</label><input name="mobileNumber" class="input" /></div>
      ${opts.length ? `<div class="field full"><label>Skill Level (Auto-fills Trade &amp; Expected Rate)</label><select id="cand-skill"><option value="">— Choose Skill Level —</option>${opts.map((s) => `<option value="${esc(s.id)}">${esc(s.name)} — ₹${fmtNum(s.actualDailyRate)}/d</option>`).join("")}</select></div>` : ""}
      <div class="field"><label>Skill / Trade</label><input name="skillTrade" id="cand-trade" class="input" /></div>
      <div class="field"><label>Expected Daily Rate (₹)</label><input name="expectedDailyRate" id="cand-rate" type="number" class="input" placeholder="0" /></div>
      <div class="field full"><label>Preferred Site</label><select name="preferredSite" id="cand-site">${siteOptionsHtml(siteList, ctx.site === ALL_SITES ? (siteList[0] || "") : ctx.site)}</select></div>
      <div class="field full row" style="justify-content:flex-end"><button type="button" class="btn" data-close>Cancel</button><button type="submit" class="btn btn-primary">Save</button></div></form>`);
    wireSiteAddSelect(document.querySelector("#cand-site"), ctx, () => f.id);
    document.querySelector("#cand-skill")?.addEventListener("change", (ev) => {
      const sk = allSkills.find((s) => s.id === ev.target.value);
      if (!sk) return;
      document.querySelector("#cand-trade").value = sk.name;
      if (num(sk.actualDailyRate) > 0) document.querySelector("#cand-rate").value = num(sk.actualDailyRate);
    });
    document.querySelector("#cn-f").onsubmit = async (ev) => {
      ev.preventDefault(); const fd = new FormData(ev.target);
      const rawSite = fd.get("preferredSite") || "";
      try {
        await ctx.saveDoc("candidates", `cand_${Date.now()}`, { firmId: ctx.firmId === ALL_FIRMS_ID ? f.id : ctx.firmId, requisitionId: "", fullName: fd.get("fullName"), mobileNumber: fd.get("mobileNumber") || "", skillTrade: fd.get("skillTrade") || "", preferredSite: rawSite === "__ADD_NEW__" ? "" : canonicalSiteName(rawSite), expectedDailyRate: num(fd.get("expectedDailyRate")), kycReady: false, stage: "NEW", hiredEmployeeId: "", note: "" });
        ctx.closeModal(); ctx.toast("Candidate added!", "ok");
      } catch (err) { ctx.toast(`Candidate save failed: ${err.message}`, "err"); }
    };
  };
}

export function renderHrLetters(el, ctx) {
  let type = "OFFER", q = "", clientCompanyName = "", customRemarks = "";
  const selected = new Set();
  const draw = () => {
    const workers = ctx.state.employees.filter((e) => inScope(ctx, e) && matchesEmployeeQuery(e, q)).sort((a, b) => a.fullName.localeCompare(b.fullName));
    el.innerHTML = `<div class="card">
      <div class="row-between" style="flex-wrap:wrap;gap:10px">
        <div class="row" style="gap:10px;flex-wrap:wrap">
          <label class="muted small">Letter Type</label>
          <select id="lt-type" class="select-compact">
            <option value="OFFER" ${type === "OFFER" ? "selected" : ""}>Offer / Appointment Letter</option>
            <option value="REAPPOINTMENT" ${type === "REAPPOINTMENT" ? "selected" : ""}>Re-appointment Letter</option>
            <option value="PROMOTION" ${type === "PROMOTION" ? "selected" : ""}>Promotion / Salary Revision Letter</option>
            <option value="EXPERIENCE" ${type === "EXPERIENCE" ? "selected" : ""}>Relieving &amp; Experience Cert.</option>
            <option value="GATE_PASS" ${type === "GATE_PASS" ? "selected" : ""}>Plant Gate Pass Request</option>
          </select>
        </div>
        <button class="btn btn-primary btn-sm" id="lt-print" ${selected.size ? "" : "disabled"}>Print PDF (${selected.size})</button>
      </div>
      <div class="form-grid" style="margin-top:10px">
        <div class="field"><label>Client Company (Optional)</label><input id="lt-client" class="input" value="${esc(clientCompanyName)}" placeholder="Shown beside site name" /></div>
        <div class="field"><label>${type === "EXPERIENCE" ? "Conduct / Remarks (Optional)" : type === "OFFER" ? "Additional Terms (Optional)" : "Valid Until / Note (Optional)"}</label><input id="lt-remarks" class="input" value="${esc(customRemarks)}" placeholder="${type === "EXPERIENCE" ? "Leave blank for standard conduct paragraph" : type === "OFFER" ? "Appended as clause #6" : "YYYY-MM-DD or note"}" /></div>
      </div>
      <input id="lt-q" class="input" value="${esc(q)}" placeholder="Search workers by name, code, site…" style="width:100%;margin-top:10px" />
    </div>
    <div class="card" style="max-height:460px;overflow-y:auto">
      ${workers.map((w) => {
        const chk = type === "GATE_PASS" ? { ready: true, missingCount: 0 } : validateLetterReadiness(w, type);
        return `<label class="list-row clickable">
          <span class="row" style="gap:8px;flex-wrap:wrap">
            <input type="checkbox" data-lw="${esc(w.id)}" ${selected.has(w.id) ? "checked" : ""} />
            <b>${esc(w.fullName)}</b>
            <span class="muted small">${esc(w.designation || "Worker")} • ${esc(w.siteLocation || "—")}</span>
            ${type !== "GATE_PASS" ? `<span class="pill ${chk.ready ? "ok" : "warn"}">${chk.ready ? "Ready" : `Missing ${chk.missingCount}`}</span>` : ""}
          </span>
          <span class="mono small">${esc(w.empCode || "—")}</span>
        </label>`;
      }).join("") || `<p class="muted small" style="padding:12px">No matching workers found.</p>`}
    </div>`;
    el.querySelector("#lt-type").onchange = (ev) => { type = ev.target.value; draw(); };
    el.querySelector("#lt-client").oninput = (ev) => { clientCompanyName = ev.target.value; };
    el.querySelector("#lt-remarks").oninput = (ev) => { customRemarks = ev.target.value; };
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
      const opts = { clientCompanyName, customRemarks, validUntil: type === "GATE_PASS" ? customRemarks : "" };
      if (type !== "GATE_PASS" && list.length === 1) {
        openHrLetterFlow(ctx, list[0], type, opts);
        return;
      }
      const firm = ctx.firms().find((f) => f.id === list[0].firmId) || ctx.firms()[0];
      const html = buildHrLetterHtml(type, firm, list, opts);
      if (html) ctx.printHtml(html);
    };
  };
  draw();
}
