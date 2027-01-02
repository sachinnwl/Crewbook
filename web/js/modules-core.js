import {
  ALL_FIRMS_ID, ALL_SITES, esc, num, fmtNum, formatInr, shortInr, todayIso, monthLabel,
  normalizeIsoDate, formatDisplayDate, findSkillLevel, skillMatchesScope, skillScopeRank, skillScopeBadge,
  normalizeBreakup, breakupTotal, isBreakupConfigured, emptyBreakup, appendBreakupTag, stripBreakupTag,
  breakupSummaryText, resolveComplianceBreakupForSlip,
  canonicalSiteName, generateNextEmpCodeForFirm,
  firmShort, sitesForFirm, matchesEmployeeQuery, dailyRateFor, otHourlyRateFor,
  defaultDeductionConfig, advanceBalancesByEmployee, calculateRow, computeCloseSteps,
  detectAllAlerts, buildSiteHubRows, exportXlsx, compressImageToBase64, progressRingSvg, lastSixMonthKeys, maskAadhaar,
  buildHrLetterHtml, computeRateDelta, resolveEffectiveDesignation, formatRevisionLogEntry,
  parseCustomComponents
} from "./engines.js";
import { runLocalOcrScan, openOcrReviewModal } from "./ocr.js";
import { computeGstKpis, getFirmSettings, isFirmTrader } from "./gst-engine.js";
import {
  overdueDocsWithDays,
  buildWhatsAppOverdueMessage,
  buildWhatsAppDeepLink,
  buildTaxInvoiceFromSalarySheet
} from "./v54-bridges.js";
import {
  computeGroupPnlRollup,
  buildMonthlyOwnerCalendar,
  computeBillingCycleWindow
} from "./v55-rules.js";

function inScope(ctx, item) {
  const fOk = ctx.firmId === ALL_FIRMS_ID || item.firmId === ctx.firmId;
  const sOk = ctx.site === ALL_SITES || String(item.siteLocation || "").trim().toLowerCase() === ctx.site.trim().toLowerCase();
  return fOk && sOk;
}

export function renderHome(el, ctx) {
  const firms = ctx.firms();
  const activeFirm = firms.find((f) => f.id === ctx.firmId);
  const crew = ctx.state.employees.filter((e) => e.employmentStatus !== "INACTIVE" && inScope(ctx, e));
  const steps = computeCloseSteps(ctx.state, ctx.firmId, ctx.site, ctx.month, "ACTUAL");
  const coreSteps = steps.filter((s) => s.key !== "OT");
  const closeProg = coreSteps.length ? coreSteps.reduce((a, s) => a + s.progress, 0) / coreSteps.length : 0;
  const alerts = detectAllAlerts(ctx.state, ctx.firmId, ctx.site, ctx.month, "ACTUAL");
  const siteRows = buildSiteHubRows(ctx.state, firms, ctx.firmId, ctx.month);
  const monthSlips = ctx.state.salary_slips.filter((s) => s.monthYear === ctx.month && inScope(ctx, s) && (s.sheetType || "ACTUAL") === "ACTUAL");
  const allMonthSlips = monthSlips.length ? monthSlips : ctx.state.salary_slips.filter((s) => s.monthYear === ctx.month && inScope(ctx, s));
  const paidCount = allMonthSlips.filter((s) => s.paymentStatus === "PAID").length;
  const pendingSlips = ctx.state.salary_slips.filter((s) => inScope(ctx, s) && s.paymentStatus === "PENDING");
  const pendingTotal = pendingSlips.reduce((a, s) => a + num(s.netPay), 0);
  const payrollTotal = allMonthSlips.reduce((a, s) => a + num(s.netPay), 0) || siteRows.reduce((a, r) => a + r.estimatedNet, 0);
  const critCount = alerts.filter((a) => a.severity === "CRITICAL").length;
  const warnCount = alerts.filter((a) => a.severity === "WARNING").length;

  const hour = new Date().getHours();
  const greetingPrefix = hour < 12 ? "Good morning" : hour < 17 ? "Good afternoon" : "Good evening";

  // 6-month payroll trend
  const trendKeys = lastSixMonthKeys(ctx.month);
  const trendData = trendKeys.map((k) => {
    const ms = ctx.state.salary_slips.filter((s) => s.monthYear === k && inScope(ctx, s));
    const act = ms.filter((s) => (s.sheetType || "ACTUAL") === "ACTUAL");
    const total = (act.length ? act : ms).reduce((a, s) => a + num(s.netPay), 0);
    return { key: k, short: monthLabel(k).slice(0, 3), label: monthLabel(k), total };
  });
  const maxTrend = Math.max(1, ...trendData.map((t) => t.total));
  const hasTrendData = trendData.some((t) => t.total > 0);

  // Site distribution bars
  const usePay = siteRows.some((r) => r.estimatedNet > 0);
  const sortedSites = [...siteRows].sort((a, b) => (usePay ? b.estimatedNet - a.estimatedNet : b.activeCrew - a.activeCrew));
  const maxSiteVal = Math.max(1, ...sortedSites.map((r) => (usePay ? r.estimatedNet : r.activeCrew)));
  const siteColors = ["var(--primary)", "var(--warn)", "var(--success)", "var(--indigo)", "var(--info)"];

  const svgIcon = (paths) => `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${paths}</svg>`;
  const icoCrew = svgIcon(`<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/>`);
  const icoPaid = svgIcon(`<circle cx="12" cy="12" r="9"/><path d="M9 12l2 2 4-4"/>`);
  const icoPending = svgIcon(`<rect x="2" y="5" width="20" height="14" rx="2"/><path d="M2 10h20"/>`);
  const icoAlert = svgIcon(`<path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9"/><path d="M13.73 21a2 2 0 0 1-3.46 0"/>`);
  const icoAdd = svgIcon(`<path d="M16 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="8.5" cy="7" r="4"/><line x1="20" y1="8" x2="20" y2="14"/><line x1="23" y1="11" x2="17" y2="11"/>`);
  const icoSlip = svgIcon(`<path d="M14 2H6a2 2 0 0 0-2 2v16l3-2 2 2 3-2 3 2 2-2 3 2V8z"/><path d="M8 10h8M8 14h5"/>`);
  const icoLetter = svgIcon(`<rect x="3" y="5" width="18" height="14" rx="2"/><path d="M3 7l9 6 9-6"/>`);
  const icoTrend = svgIcon(`<path d="M3 17l6-6 4 4 8-8"/><path d="M14 7h7v7"/>`);
  const icoSites = svgIcon(`<rect x="3" y="3" width="7" height="7" rx="1"/><rect x="14" y="3" width="7" height="7" rx="1"/><rect x="3" y="14" width="7" height="7" rx="1"/><rect x="14" y="14" width="7" height="7" rx="1"/>`);

  const gst = ctx.getGstState?.() || { settings: {}, documents: [], parties: [], items: [], payments: [] };
  const scopeFirmId = ctx.firmId === ALL_FIRMS_ID ? "" : ctx.firmId;
  const gk = computeGstKpis(gst, scopeFirmId);
  const firmDocs = (gst.documents || []).filter((d) => !scopeFirmId || d.firmId === scopeFirmId);
  const firmSettings = getFirmSettings(gst.settings, activeFirm?.id || "", activeFirm?.gstNumber || "");
  const isTraderScope = activeFirm ? isFirmTrader(gst.settings, activeFirm.id) : false;
  const overdueQueue = overdueDocsWithDays(firmDocs, todayIso());
  const firmCashIn = (gst.payments || [])
    .filter((p) => (!scopeFirmId || p.firmId === scopeFirmId) && p.direction === "RECEIPT_IN")
    .reduce((a, p) => a + num(p.amount), 0);
  const cashNet = firmCashIn - payrollTotal;

  el.innerHTML = `
    <div class="card" style="padding:20px;border:1px solid var(--border);background:linear-gradient(135deg,var(--surface) 0%,var(--surface-2,var(--surface)) 100%)">
      <div class="row-between" style="flex-wrap:wrap;gap:12px;margin-bottom:14px">
        <div>
          <div class="row" style="gap:7px;font-size:12px;color:var(--muted)"><span class="pulse-dot" style="background:${critCount || overdueQueue.length ? "#f59e0b" : "#10b981"}"></span><span>${ctx.syncText()} • ${esc(monthLabel(ctx.month))}</span></div>
          <div style="font-size:20px;font-weight:800;margin-top:4px;letter-spacing:-0.02em">${greetingPrefix} — ${esc(activeFirm ? activeFirm.companyName : "Owner Cockpit")}</div>
        </div>
        <div class="row" style="gap:8px;flex-wrap:wrap">
          <button type="button" class="btn btn-primary btn-sm" id="cockpit-new-inv">+ Invoice</button>
          <button type="button" class="btn btn-sm" data-nav="payroll_hub">Payroll</button>
          <button type="button" class="btn btn-sm" id="home-add-crew">+ Crew</button>
        </div>
      </div>
      <div class="grid-4" style="margin-bottom:${overdueQueue.length ? "14px" : "0"}">
        <button type="button" class="stat-tile" data-nav="billing_hub" style="text-align:left;border:1px solid var(--border);cursor:pointer;padding:12px">
          <div class="muted" style="font-size:11px;font-weight:700;text-transform:uppercase">Billed (FY)</div>
          <div class="mono bold" style="font-size:20px;margin-top:4px;color:var(--primary)">${formatInr(gk.totalBilled)}</div>
          <div class="muted" style="font-size:11px">${gk.overdueCount ? `${gk.overdueCount} overdue` : `${Math.round(gk.collectionRatio * 100)}% collected`}</div>
        </button>
        <button type="button" class="stat-tile" data-nav="billing_hub" style="text-align:left;border:1px solid var(--border);cursor:pointer;padding:12px">
          <div class="muted" style="font-size:11px;font-weight:700;text-transform:uppercase">Cashflow (In − Payroll)</div>
          <div class="mono bold" style="font-size:20px;margin-top:4px;color:${cashNet >= 0 ? "var(--success)" : "var(--danger)"}">${formatInr(cashNet)}</div>
          <div class="muted" style="font-size:11px">In ${shortInr(firmCashIn)} • Out ${shortInr(payrollTotal)}</div>
        </button>
        ${isTraderScope ? `
        <button type="button" class="stat-tile" data-nav="billing_hub" style="text-align:left;border:1px solid var(--border);cursor:pointer;padding:12px">
          <div class="muted" style="font-size:11px;font-weight:700;text-transform:uppercase">Low Stock Alerts</div>
          <div class="mono bold" style="font-size:20px;margin-top:4px;color:${gk.lowStockCount > 0 ? "var(--danger)" : "var(--success)"}">${gk.lowStockCount}</div>
          <div class="muted" style="font-size:11px">Stock value ${shortInr(gk.inventoryValue || 0)}</div>
        </button>` : `
        <button type="button" class="stat-tile" data-nav="crew" style="text-align:left;border:1px solid var(--border);cursor:pointer;padding:12px">
          <div class="muted" style="font-size:11px;font-weight:700;text-transform:uppercase">Active Crew</div>
          <div class="mono bold" style="font-size:20px;margin-top:4px">${crew.length}</div>
          <div class="muted" style="font-size:11px">${paidCount} paid • ${pendingSlips.length} pending</div>
        </button>`}
        <button type="button" class="stat-tile" id="kpi-jump-alerts" style="text-align:left;border:1px solid var(--border);cursor:pointer;padding:12px">
          <div class="muted" style="font-size:11px;font-weight:700;text-transform:uppercase">Overdue / Alerts</div>
          <div class="mono bold" style="font-size:20px;margin-top:4px;color:${overdueQueue.length || critCount ? "var(--danger)" : "var(--success)"}">${overdueQueue.length} / ${alerts.length}</div>
          <div class="muted" style="font-size:11px">${overdueQueue.length ? formatInr(overdueQueue.reduce((a, r) => a + r.balanceDue, 0)) : "All bills clear"}</div>
        </button>
      </div>
      ${overdueQueue.length ? `
      <div style="border-top:1px solid var(--border);padding-top:10px">
        <div class="row-between" style="margin-bottom:6px">
          <span class="small bold" style="color:var(--danger)">Overdue Follow-Up (WhatsApp + UPI)</span>
          <button type="button" class="btn btn-ghost btn-sm" data-nav="billing_hub">View All</button>
        </div>
        ${overdueQueue.slice(0, 3).map((r) => {
          const d = r.doc;
          const docFirm = firms.find((f) => f.id === d.firmId) || activeFirm;
          const dFs = getFirmSettings(gst.settings, docFirm?.id || "", docFirm?.gstNumber || "");
          const msg = buildWhatsAppOverdueMessage(d, dFs.displayName || docFirm?.companyName || d.firmName || "Our Firm", dFs.upiId || firmSettings.upiId || "", todayIso());
          const waUrl = buildWhatsAppDeepLink(d.partyPhone || "", msg);
          return `<div class="list-row" style="padding:6px 0">
            <div style="min-width:0;flex:1">
              <div class="small bold">${esc(d.partyName || "Client")} <span class="pill danger" style="margin-left:4px">${r.overdueDays}d overdue</span></div>
              <div class="muted mono" style="font-size:11px">${esc(d.docNumber || d.docType)} • Due ${formatInr(r.balanceDue)}</div>
            </div>
            <a class="btn btn-sm btn-success" href="${esc(waUrl)}" target="_blank" rel="noopener">WhatsApp</a>
          </div>`;
        }).join("")}
      </div>` : ""}
    </div>

    ${(() => {
      if (ctx.firmId !== ALL_FIRMS_ID || firms.length < 2) return "";
      const gp = computeGroupPnlRollup({
        firms,
        docs: gst.documents || [],
        payments: gst.payments || [],
        slips: ctx.state.salary_slips || [],
        items: gst.items || [],
        employees: ctx.state.employees || [],
        settingsByFirm: gst.settings?.byFirm || {},
        todayIso: todayIso()
      });
      return `
      <div class="card" style="padding:16px">
        <div class="row-between" style="margin-bottom:10px;flex-wrap:wrap;gap:8px">
          <div>
            <h3 class="card-title" style="margin:0">Group P&amp;L &amp; Cash (${gp.rows.length} Firms)</h3>
            <div class="muted" style="font-size:11px">Click any firm row to isolate its books, stock &amp; payroll</div>
          </div>
          <div class="row" style="gap:8px;flex-wrap:wrap">
            <span class="pill info mono">Billed ${formatInr(gp.totalBilledFy)}</span>
            <span class="pill ok mono">Collected ${formatInr(gp.totalCollected)}</span>
            <span class="pill ${gp.totalNetCash < 0 ? "danger" : "ok"} mono">Net ${formatInr(gp.totalNetCash)}</span>
          </div>
        </div>
        <div class="col" style="gap:6px">
          ${gp.rows.map((r) => {
            const dotColor = r.health === "ROSE" ? "var(--danger)" : r.health === "AMBER" ? "var(--warn)" : "var(--success)";
            return `<button type="button" class="list-row clickable" data-gp-firm="${esc(r.firmId)}" style="width:100%;text-align:left;border:1px solid var(--border);border-radius:10px;padding:10px 12px;background:var(--surface)">
              <div class="row" style="gap:10px;flex:1;min-width:0">
                <span style="width:10px;height:10px;border-radius:99px;background:${dotColor};flex-shrink:0"></span>
                <div style="min-width:0">
                  <div class="small bold">${esc(r.firmName)} <span class="pill ${r.isTrader ? "warn" : "info"}" style="margin-left:6px">${r.isTrader ? "TRADER" : "SERVICE"}</span></div>
                  <div class="muted" style="font-size:11px">${r.isTrader ? `Overdue ${formatInr(r.overdueAmount)} • ${r.lowStockCount} low stock` : `Crew ${r.activeCrewCount} • Payroll ${formatInr(r.payrollOut)} • Overdue ${formatInr(r.overdueAmount)}`}</div>
                </div>
              </div>
              <span class="mono bold small" style="color:var(--primary)">${formatInr(r.billedFy)}</span>
            </button>`;
          }).join("")}
        </div>
      </div>`;
    })()}

    ${(() => {
      let checksMap = {};
      try { checksMap = firmSettings.filingChecksJson ? JSON.parse(firmSettings.filingChecksJson) : {}; } catch { checksMap = {}; }
      const doneArr = Array.isArray(checksMap[ctx.month]) ? checksMap[ctx.month] : [];
      const cal = buildMonthlyOwnerCalendar(ctx.month, new Set(doneArr), todayIso());
      const cycle = computeBillingCycleWindow(ctx.month);
      const doneCount = cal.filter((x) => x.status === "DONE").length;
      return `
      <div class="card" style="padding:14px">
        <div class="row-between" style="margin-bottom:8px;flex-wrap:wrap;gap:6px">
          <div>
            <h3 class="card-title" style="margin:0">Monthly Cycle &amp; Filing • ${esc(monthLabel(ctx.month))}</h3>
            <div class="muted" style="font-size:11px;margin-top:2px">Service cycle: <b>${esc(cycle.label)}</b> · Client pay before 5th · Salary payout 7th</div>
          </div>
          <span class="pill info mono">${doneCount}/${cal.length} done</span>
        </div>
        <div class="grid-5" style="display:grid;grid-template-columns:repeat(auto-fit,minmax(175px,1fr));gap:8px">
          ${cal.map((c) => {
            const cls = c.status === "DONE" ? "ok" : c.status === "OVERDUE" ? "danger" : c.status === "DUE_SOON" ? "warn" : "";
            const lbl = c.status === "DONE" ? "Done ✓" : c.status === "OVERDUE" ? `${-c.daysLeft}d late` : c.status === "DUE_SOON" ? (c.daysLeft === 0 ? "Today" : `In ${c.daysLeft}d`) : `${c.dayOfMonth}th`;
            return `<button type="button" class="stat-tile" data-cal-nav="${esc(c.routeHint)}" style="text-align:left;border:1px solid var(--border);cursor:pointer;padding:10px">
              <div class="row-between"><span class="small bold">${esc(c.dayOfMonth)}th</span><span class="pill ${cls}">${lbl}</span></div>
              <div class="muted" style="font-size:11px;margin-top:4px">${esc(c.title)}</div>
            </button>`;
          }).join("")}
        </div>
      </div>`;
    })()}

    ${(() => {
      const b = ctx.getAiBriefing?.();
      if (!b || (!b.headline && !(Array.isArray(b.bullets) && b.bullets.length))) return "";
      const bullets = Array.isArray(b.bullets) ? b.bullets.slice(0, 5) : [];
      const ts = b.generatedAtMs ? new Date(b.generatedAtMs).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" }) : "";
      return `
      <div class="card ai-briefing-card">
        <div class="card-header" style="margin-bottom:8px">
          <div class="row" style="gap:8px;align-items:center">
            <span class="pill info">AI BRIEFING</span>
            <h3 class="card-title" style="margin:0">${esc(b.headline || "Executive Briefing")}</h3>
          </div>
          <span class="muted" style="font-size:11px">Synced from CrewBook Android${ts ? ` • ${esc(ts)}` : ""}</span>
        </div>
        ${bullets.length ? `<ul style="margin:0 0 8px 18px;padding:0;display:flex;flex-direction:column;gap:4px;font-size:13px">${bullets.map((line) => `<li>${esc(String(line))}</li>`).join("")}</ul>` : ""}
        ${b.topAction ? `<div class="small" style="padding:8px 10px;border-radius:10px;background:var(--primary-soft);color:var(--primary);font-weight:600">Top Action: ${esc(String(b.topAction))}</div>` : ""}
      </div>`;
    })()}

    <div class="grid-4" style="margin-bottom:12px">
      <button type="button" class="kpi-card" data-nav="slips">
        <span class="ico-tile tone-emerald">${icoPaid}</span>
        <div style="min-width:0"><div class="kpi-num" data-count-int="${paidCount}">${paidCount}</div><div class="kpi-lbl">Paid Slips</div><div class="kpi-sub">${esc(monthLabel(ctx.month).slice(0, 3))} cycle</div></div>
      </button>
      <button type="button" class="kpi-card" data-nav="slips">
        <span class="ico-tile tone-amber">${icoPending}</span>
        <div style="min-width:0"><div class="kpi-num" data-count-int="${pendingSlips.length}">${pendingSlips.length}</div><div class="kpi-lbl">Pending Slips</div><div class="kpi-sub mono">${pendingTotal > 0 ? formatInr(pendingTotal) : "All clear"}</div></div>
      </button>
      <button type="button" class="kpi-card" data-nav="advances">
        <span class="ico-tile tone-indigo">${icoSlip}</span>
        <div style="min-width:0"><div class="kpi-num">${Math.round(closeProg * 100)}%</div><div class="kpi-lbl">Month Close</div><div class="kpi-sub">${esc(monthLabel(ctx.month).slice(0, 3))} payroll</div></div>
      </button>
      <button type="button" class="kpi-card" data-nav="hr_letters">
        <span class="ico-tile tone-sky">${icoLetter}</span>
        <div style="min-width:0"><div class="kpi-num">${crew.length}</div><div class="kpi-lbl">HR &amp; Letters</div><div class="kpi-sub">Quick issue</div></div>
      </button>
    </div>

    <div class="grid-2">
      <div class="card">
        <div class="card-header">
          <div class="row" style="gap:9px"><span class="ico-tile sm tone-emerald">${icoTrend}</span><div><h3 class="card-title">Payroll Trend</h3><div class="muted" style="font-size:11px">6-month actual net payout • click bar to jump</div></div></div>
          <span class="mono bold small" style="color:var(--primary)" id="trend-active-readout">${formatInr(trendData[trendData.length - 1]?.total || 0)}</span>
        </div>
        ${hasTrendData ? `<div class="trend-wrap">
          ${trendData.map((t) => {
            const pct = t.total > 0 ? Math.max(12, Math.round((t.total / maxTrend) * 100)) : 5;
            return `<button type="button" class="trend-col ${t.key === ctx.month ? "active" : ""}" data-trend-month="${esc(t.key)}" data-trend-val="${t.total}" title="${esc(t.label)}: ${formatInr(t.total)}">
              <div class="trend-track"><div class="trend-fill" style="height:${pct}%"></div></div>
              <span class="trend-lbl">${esc(t.short)}</span>
            </button>`;
          }).join("")}
        </div>` : `<div class="empty-state" style="padding:18px"><div class="empty-state-title">No slips generated yet</div><div class="empty-state-sub">Generate salary slips to light up your 6-month payroll momentum chart.</div><button type="button" class="btn btn-primary btn-sm" data-nav="slips">Generate First Slip</button></div>`}
      </div>

      <div class="card">
        <div class="card-header">
          <div class="row" style="gap:9px"><span class="ico-tile sm tone-amber">${icoSites}</span><div><h3 class="card-title">Site Breakdown</h3><div class="muted" style="font-size:11px">Click any site to open Command Center</div></div></div>
          <button type="button" class="btn btn-sm" data-nav="site_command">Command Center</button>
        </div>
        ${sortedSites.length ? `<div class="col" style="gap:8px">
          ${sortedSites.slice(0, 5).map((r, i) => {
            const val = usePay ? r.estimatedNet : r.activeCrew;
            const pct = Math.max(6, Math.round((val / maxSiteVal) * 100));
            const color = siteColors[i % siteColors.length];
            return `<button type="button" class="site-bar-item" data-open-site="${esc(r.firmId)}|${esc(r.siteLocation)}">
              <div class="row-between" style="width:100%"><span class="small bold site-bar-name"><span class="pill info" style="margin-right:6px">${esc(r.firmShort)}</span>${esc(r.siteLocation)} <span class="muted" style="font-weight:500">(${r.activeCrew})</span></span><span class="mono bold small">${usePay && r.estimatedNet > 0 ? formatInr(r.estimatedNet) : `${r.activeCrew} crew`}</span></div>
              <div class="site-bar-track"><div class="site-bar-fill" style="width:${pct}%;background:${color}"></div></div>
            </button>`;
          }).join("")}
        </div>` : `<div class="empty-state" style="padding:18px"><div class="empty-state-title">No active sites yet</div><div class="empty-state-sub">Add workers with a contract site to track distribution and site profitability.</div><button type="button" class="btn btn-primary btn-sm" id="empty-add-crew">+ Add Worker</button></div>`}
      </div>
    </div>

    <div class="card">
      <div class="card-header"><h3 class="card-title">Monthly Payroll Flow</h3><span class="muted small">Click any step to jump straight in</span></div>
      <div class="grid-6">
        ${steps.map((s) => {
          const color = s.progress >= 1 ? "var(--success)" : s.progress > 0 ? "var(--primary)" : "var(--danger)";
          return `<button class="stat-tile" data-nav="${s.route}" style="border:1px solid var(--border);cursor:pointer;display:flex;flex-direction:column;align-items:center;gap:6px">
            ${progressRingSvg(s.progress, 48, 4.5, color)}
            <div class="bold small">${esc(s.title)}</div>
            <div class="mono muted" style="font-size:11px">${esc(s.metric)}</div>
          </button>`;
        }).join("")}
      </div>
    </div>

    <div class="grid-2">
      <div class="card" id="home-action-inbox">
        <div class="card-header"><h3 class="card-title">Action Inbox (${alerts.length})</h3><span class="muted small">Click row to view exact workers</span></div>
        ${alerts.length ? alerts.map((a, idx) => `
          <div class="list-row clickable" data-alert="${idx}">
            <div class="row" style="flex:1;min-width:0;flex-wrap:nowrap">
              <span class="dot ${a.severity === "CRITICAL" ? "crit" : a.severity === "WARNING" ? "warn" : "info"}"></span>
              <div style="min-width:0">
                <div class="bold small">${esc(a.title)}</div>
                <div class="muted" style="font-size:11px">${a.affectedWorkers.length ? `Tap to view ${a.affectedWorkers.length} worker${a.affectedWorkers.length === 1 ? "" : "s"} • ` : ""}${esc(a.subtitle)}</div>
              </div>
            </div>
            <button class="btn btn-sm btn-ghost" data-nav-stop="${a.route}">${esc(a.actionLabel)}</button>
          </div>
        `).join("") : `<div class="empty-state" style="background:var(--primary-soft);border-color:rgba(4,120,87,0.2)"><span class="ico-tile tone-emerald">${icoPaid}</span><div class="empty-state-title">Month payroll ready to close</div><div class="empty-state-sub">No missing rates, skill drift, mandays, bank errors, or alerts found.</div></div>`}
      </div>

      <div class="card">
        <div class="card-header"><h3 class="card-title">Quick Find Worker</h3><span class="muted small">Name, code, mobile, UAN, or site</span></div>
        <input id="home-search" class="input" placeholder="Search worker across all firms &amp; sites…" style="width:100%" />
        <div id="home-search-results" style="margin-top:8px"></div>
      </div>
    </div>
  `;

  el.querySelectorAll("[data-nav]").forEach((b) => b.onclick = () => ctx.navigate(b.dataset.nav));
  el.querySelectorAll("[data-nav-stop]").forEach((b) => b.onclick = (ev) => { ev.stopPropagation(); ctx.navigate(b.dataset.navStop); });
  el.querySelector("#kpi-jump-alerts")?.addEventListener("click", () => {
    el.querySelector("#home-action-inbox")?.scrollIntoView({ behavior: "smooth", block: "center" });
  });
  el.querySelectorAll("[data-trend-month]").forEach((btn) => {
    btn.onmouseenter = () => {
      const r = el.querySelector("#trend-active-readout");
      if (r) r.textContent = formatInr(Number(btn.dataset.trendVal) || 0);
    };
    btn.onclick = () => {
      const nextMonth = btn.dataset.trendMonth;
      if (nextMonth && nextMonth !== ctx.month) {
        const mInput = document.querySelector("#global-month");
        if (mInput) {
          mInput.value = nextMonth;
          mInput.dispatchEvent(new Event("change"));
        }
      }
    };
  });
  el.querySelectorAll("[data-alert]").forEach((row) => row.onclick = () => {
    const alert = alerts[Number(row.dataset.alert)];
    if (alert.affectedWorkers.length) ctx.openAffectedWorkers(alert);
    else ctx.navigate(alert.route);
  });
  el.querySelectorAll("[data-open-site]").forEach((row) => row.onclick = () => {
    const [fid, site] = row.dataset.openSite.split("|");
    ctx.setScope(fid, site);
    ctx.navigate("site_command");
  });
  el.querySelector("#cockpit-new-inv")?.addEventListener("click", () => ctx.navigate("billing_hub"));
  el.querySelectorAll("[data-gp-firm]").forEach((b) => {
    b.onclick = () => ctx.setScope(b.dataset.gpFirm, ALL_SITES);
  });
  el.querySelectorAll("[data-cal-nav]").forEach((b) => {
    b.onclick = () => ctx.navigate(b.dataset.calNav);
  });
  el.querySelector("#home-add-crew")?.addEventListener("click", () => openEmployeeModal(ctx, null));
  el.querySelector("#empty-add-crew")?.addEventListener("click", () => openEmployeeModal(ctx, null));
  el.querySelector("#home-search").oninput = (e) => {
    const q = e.target.value;
    const out = el.querySelector("#home-search-results");
    if (!q.trim()) { out.innerHTML = ""; return; }
    const hits = ctx.state.employees.filter((emp) => matchesEmployeeQuery(emp, q)).slice(0, 8);
    out.innerHTML = hits.length ? hits.map((h) => `
      <div class="list-row clickable" data-emp="${esc(h.id)}">
        <div><div class="bold small">${esc(h.fullName)}</div><div class="muted" style="font-size:11px">${esc(h.empCode)} • ${esc(h.firmName)} • ${esc(h.siteLocation)}</div></div>
        <span class="pill ${h.employmentStatus === "ACTIVE" ? "ok" : "warn"}">${esc(h.employmentStatus)}</span>
      </div>`).join("") : `<div class="empty-state" style="padding:14px"><div class="empty-state-title">No match found</div><div class="empty-state-sub">No worker matched "${esc(q)}".</div><button type="button" class="btn btn-sm" id="clear-home-search">Clear Search</button></div>`;
    out.querySelectorAll("[data-emp]").forEach((r) => r.onclick = () => openEmployeeDetail(ctx, r.dataset.emp));
    out.querySelector("#clear-home-search")?.addEventListener("click", () => {
      el.querySelector("#home-search").value = "";
      out.innerHTML = "";
    });
  };
}

export function renderSiteCommand(el, ctx) {
  const firms = ctx.firms();
  const firm = firms.find((f) => f.id === ctx.firmId) || firms[0];
  const sites = sitesForFirm(firm, ctx.state.employees);
  const site = ctx.site !== ALL_SITES && sites.includes(ctx.site) ? ctx.site : (sites[0] || ALL_SITES);
  const crew = ctx.state.employees.filter((e) => e.employmentStatus !== "INACTIVE" && e.firmId === firm.id && (site === ALL_SITES || String(e.siteLocation || "").toLowerCase() === site.toLowerCase()));
  const ids = new Set(crew.map((e) => e.id));
  const attMap = Object.fromEntries(ctx.state.attendance_entries.filter((a) => a.monthYear === ctx.month && ids.has(a.employeeId)).map((a) => [a.employeeId, a]));
  const cfg = ctx.state.deduction_configs.find((c) => c.firmId === firm.id && c.sheetType === "ACTUAL") || defaultDeductionConfig(firm.id, "ACTUAL");
  const advBal = advanceBalancesByEmployee(ctx.state.advances);
  const rows = crew.map((e) => calculateRow(e, attMap[e.id], cfg, "ACTUAL", ctx.month, advBal[e.id] || 0));
  const estNet = rows.reduce((a, r) => a + r.netPay, 0);
  const mandaysFilled = crew.filter((e) => num(attMap[e.id]?.presentDays) > 0).length;
  const slips = ctx.state.salary_slips.filter((s) => s.firmId === firm.id && s.monthYear === ctx.month && (s.sheetType || "ACTUAL") === "ACTUAL" && (site === ALL_SITES || String(s.siteLocation || "").toLowerCase() === site.toLowerCase()));
  const paidCount = slips.filter((s) => s.paymentStatus === "PAID").length;
  const billing = ctx.state.monthly_billing.find((b) => b.firmId === firm.id && b.monthYear === ctx.month && String(b.siteLocation || "").toLowerCase() === site.toLowerCase());
  const expenses = ctx.state.site_expenses.filter((x) => x.firmId === firm.id && x.monthYear === ctx.month && (site === ALL_SITES || String(x.siteLocation || "").toLowerCase() === site.toLowerCase())).reduce((a, x) => a + num(x.amount), 0);
  const billAmt = num(billing?.clientBillAmount);
  const profit = billAmt - estNet - expenses;
  const alerts = detectAllAlerts(ctx.state, firm.id, site, ctx.month, "ACTUAL");

  el.innerHTML = `
    <div class="card">
      <div class="row-between">
        <div>
          <span class="pill info">${esc(firmShort(firm))}</span>
          <h3 style="margin:6px 0 0;font-size:20px">${esc(site)} — Command Center</h3>
          <div class="muted small">${esc(monthLabel(ctx.month))} • ${crew.length} active workers</div>
        </div>
        <div class="row">
          <button class="btn btn-sm" data-nav="sheets">Salary Sheet</button>
          <button class="btn btn-sm" data-nav="uploads">Upload Days/OT</button>
          <button class="btn btn-sm" data-nav="bank">Bank NEFT</button>
          <button class="btn btn-primary btn-sm" id="btn-share-site">Copy WhatsApp Report</button>
        </div>
      </div>
      <div class="grid-3" style="margin-top:14px">
        <div class="stat-tile row">${progressRingSvg(crew.length ? mandaysFilled / crew.length : 0, 56, 5, "var(--primary)", `${mandaysFilled}/${crew.length}`)}<div><div class="stat-label">Mandays Filled</div><div class="stat-value">${fmtNum(rows.reduce((a, r) => a + r.presentDays, 0))} d</div></div></div>
        <div class="stat-tile row">${progressRingSvg(crew.length ? slips.length / crew.length : 0, 56, 5, "var(--warn)", `${slips.length}/${crew.length}`)}<div><div class="stat-label">Slips Generated</div><div class="stat-value">${slips.length}</div></div></div>
        <div class="stat-tile row">${progressRingSvg(slips.length ? paidCount / slips.length : 0, 56, 5, "var(--success)", `${paidCount}/${slips.length}`)}<div><div class="stat-label">Paid Slips</div><div class="stat-value">${paidCount}</div></div></div>
      </div>
      <div class="grid-4" style="margin-top:12px">
        <div class="stat-tile"><div class="stat-label">Est. Net Wages</div><div class="stat-value">${formatInr(estNet)}</div></div>
        <div class="stat-tile"><div class="stat-label">Client RA Bill</div><div class="stat-value">${billAmt ? formatInr(billAmt) : "Pending"}</div></div>
        <div class="stat-tile"><div class="stat-label">Site Expenses</div><div class="stat-value">${formatInr(expenses)}</div></div>
        <div class="stat-tile"><div class="stat-label">Est. Net Profit</div><div class="stat-value" style="color:${profit >= 0 ? "var(--success)" : "var(--danger)"}">${billAmt ? formatInr(profit) : "—"}</div></div>
      </div>
    </div>

    <div class="grid-2">
      <div class="card">
        <h3 class="card-title" style="margin-bottom:10px">Site Alerts (${alerts.length})</h3>
        ${alerts.length ? alerts.map((a, idx) => `
          <div class="list-row clickable" data-sa="${idx}">
            <div><div class="bold small">${esc(a.title)}</div><div class="muted" style="font-size:11px">${a.affectedWorkers.length ? `Click to view ${a.affectedWorkers.length} workers • ` : ""}${esc(a.subtitle)}</div></div>
            <span class="pill ${a.severity === "CRITICAL" ? "err" : "warn"}">${esc(a.actionLabel)}</span>
          </div>`).join("") : `<div class="pill ok">Site looks completely clean!</div>`}
      </div>
      <div class="card">
        <h3 class="card-title" style="margin-bottom:10px">Site Crew (${crew.length})</h3>
        <div style="max-height:360px;overflow-y:auto">
          ${crew.map((e) => {
            const rate = dailyRateFor(e, "ACTUAL");
            return `<div class="list-row clickable" data-emp="${esc(e.id)}">
              <div><div class="bold small">${esc(e.fullName)}</div><div class="muted" style="font-size:11px">${esc(e.empCode)} • ${esc(e.designation || "Worker")}</div></div>
              <span class="mono bold small" style="color:${rate > 0 ? "var(--text)" : "var(--danger)"}">${rate > 0 ? `${formatInr(rate)}/d` : "No rate"}</span>
            </div>`;
          }).join("")}
        </div>
      </div>
    </div>
  `;

  el.querySelectorAll("[data-nav]").forEach((b) => b.onclick = () => ctx.navigate(b.dataset.nav));
  el.querySelectorAll("[data-sa]").forEach((r) => r.onclick = () => {
    const a = alerts[Number(r.dataset.sa)];
    if (a.affectedWorkers.length) ctx.openAffectedWorkers(a); else ctx.navigate(a.route);
  });
  el.querySelectorAll("[data-emp]").forEach((r) => r.onclick = () => openEmployeeDetail(ctx, r.dataset.emp));
  el.querySelector("#btn-share-site").onclick = () => {
    const text = `*${firm.companyName}*\nSite Report: *${site}* (${monthLabel(ctx.month)})\nActive Crew: ${crew.length}\nMandays Filled: ${mandaysFilled}/${crew.length}\nEst. Net Wages: ${formatInr(estNet)}\nClient Bill: ${billAmt ? formatInr(billAmt) : "Pending"}\nExpenses: ${formatInr(expenses)}`;
    ctx.copyText(text, "Site WhatsApp report copied!");
  };
}

export function renderCrew(el, ctx) {
  let search = "";
  let filter = "ACTIVE";
  let skillFilter = "ALL";
  const selectedIds = new Set();

  const openBulkSkillModal = (targetIds) => {
    const firmsList = ctx.firms();
    const targetEmps = targetIds.map((id) => ctx.state.employees.find((e) => e.id === id)).filter(Boolean);
    const distinctFirms = [...new Set(targetEmps.map((e) => e.firmId).filter(Boolean))];
    const distinctSites = [...new Set(targetEmps.map((e) => e.siteLocation).filter(Boolean))];
    const commonFirm = distinctFirms.length === 1 ? distinctFirms[0] : (ctx.firmId !== ALL_FIRMS_ID ? ctx.firmId : "");
    const commonSite = distinctSites.length === 1 ? distinctSites[0] : (ctx.site !== ALL_SITES ? ctx.site : "");
    const allSkills = [...(ctx.state.skill_levels || [])].sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0) || String(a.name || "").localeCompare(String(b.name || "")));
    const filteredSkills = allSkills.filter((s) => skillMatchesScope(s, commonFirm, commonSite));
    const skills = filteredSkills.length ? filteredSkills : allSkills;
    if (!skills.length) {
      ctx.toast("Create a Skill Level first in Skill Levels & Rates.", "warn");
      ctx.navigate("skills");
      return;
    }
    ctx.openModal(`
      <div class="row-between" style="margin-bottom:12px">
        <div>
          <h3 style="margin:0">Assign / Upgrade Skill Level (${targetIds.length} crew)</h3>
          <div class="small muted">Apply a skill tier, sync Designation, and update daily &amp; OT rates in one click</div>
        </div>
        <button type="button" class="btn btn-sm" data-close>Close</button>
      </div>
      <div class="col" style="gap:10px;margin-bottom:14px">
        <div class="field">
          <label>Skill Level</label>
          <select id="bs-skill" class="input">
            ${skills.map((s) => `<option value="${esc(s.id)}">${esc(s.name)} [${esc(skillScopeBadge(s, firmsList))}] — Actual ₹${fmtNum(s.actualDailyRate)}/d • Comp ₹${fmtNum(s.complianceDailyRate)}/d</option>`).join("")}
            <option value="__CLEAR__">— Clear / Unassign Skill Level —</option>
          </select>
        </div>
        <div id="bs-summary" class="banner info small" style="display:none"></div>
        <label class="row small" style="cursor:pointer"><input type="checkbox" id="bs-desig" checked /> Update Designation / Trade from skill</label>
        <label class="row small" style="cursor:pointer"><input type="checkbox" id="bs-actual" checked /> Apply Actual Daily &amp; OT rates from skill</label>
        <label class="row small" style="cursor:pointer"><input type="checkbox" id="bs-comp" checked /> Apply Compliance Daily &amp; OT rates from skill</label>
        <label class="row small" style="cursor:pointer"><input type="checkbox" id="bs-log" checked /> Record dated revision note in worker profile</label>
      </div>
      <div class="row" style="justify-content:flex-end">
        <button type="button" class="btn" data-close>Cancel</button>
        <button type="button" class="btn btn-primary" id="bs-apply">Apply to ${targetIds.length} Worker(s)</button>
      </div>
    `);
    const skSel = document.querySelector("#bs-skill");
    const chkA = document.querySelector("#bs-actual");
    const chkC = document.querySelector("#bs-comp");
    const summaryEl = document.querySelector("#bs-summary");
    const refreshSummary = () => {
      if (!summaryEl) return;
      const sid = skSel.value;
      if (sid === "__CLEAR__") {
        summaryEl.style.display = "block";
        summaryEl.innerHTML = `Clears the assigned Skill Level tag from <strong>${targetEmps.length}</strong> worker(s). Existing rates and designation remain unchanged.`;
        return;
      }
      const sk = skills.find((s) => s.id === sid);
      if (!sk) { summaryEl.style.display = "none"; return; }
      const n = targetEmps.length || 1;
      const oldActAvg = targetEmps.reduce((a, e) => a + num(e.actualDailyRate), 0) / n;
      const oldCompAvg = targetEmps.reduce((a, e) => a + num(e.complianceDailyRate), 0) / n;
      const newAct = num(sk.actualDailyRate);
      const newComp = num(sk.complianceDailyRate);
      const aDelta = computeRateDelta(oldActAvg, newAct);
      const cDelta = computeRateDelta(oldCompAvg, newComp);
      const parts = [];
      if (chkA.checked && newAct > 0) parts.push(`Actual avg ₹${fmtNum(oldActAvg)} → ₹${fmtNum(newAct)}/d (${aDelta.formatted})`);
      if (chkC.checked && newComp > 0) parts.push(`Compliance avg ₹${fmtNum(oldCompAvg)} → ₹${fmtNum(newComp)}/d (${cDelta.formatted})`);
      summaryEl.style.display = "block";
      summaryEl.innerHTML = `<strong>Rate Impact (${targetEmps.length} crew):</strong> ${parts.length ? esc(parts.join(" • ")) : "Skill tag & designation only (rates untouched)."}`;
    };
    skSel.onchange = refreshSummary;
    chkA.onchange = refreshSummary;
    chkC.onchange = refreshSummary;
    refreshSummary();

    const applyBtn = document.querySelector("#bs-apply");
    applyBtn.onclick = async () => {
      const sid = skSel.value;
      const applyDesig = document.querySelector("#bs-desig").checked;
      const applyA = chkA.checked;
      const applyC = chkC.checked;
      const appendLog = document.querySelector("#bs-log").checked;
      applyBtn.disabled = true;
      try {
        if (sid === "__CLEAR__") {
          await ctx.batchSave("employees", targetIds.map((id) => ({ id, data: { skillLevelId: "", skillLevelName: "" } })));
          ctx.toast(`Cleared skill level from ${targetIds.length} worker(s)`, "ok");
          selectedIds.clear();
          ctx.closeModal();
          draw();
        } else {
          const sk = skills.find((s) => s.id === sid);
          if (!sk) return;
          const effDate = todayIso();
          const updatedEmps = [];
          const items = targetEmps.map((emp) => {
            const oldSkill = emp.skillLevelName || emp.designation || "—";
            const oldRate = num(emp.actualDailyRate) || num(emp.complianceDailyRate);
            const data = { skillLevelId: sk.id, skillLevelName: sk.name };
            if (applyDesig) data.designation = sk.name;
            if (applyA) {
              if (num(sk.actualDailyRate) > 0) data.actualDailyRate = num(sk.actualDailyRate);
              if (num(sk.actualOtHourlyRate) > 0) data.actualOtHourlyRate = num(sk.actualOtHourlyRate);
            }
            if (applyC) {
              if (num(sk.complianceDailyRate) > 0) data.complianceDailyRate = num(sk.complianceDailyRate);
              if (num(sk.complianceOtHourlyRate) > 0) data.complianceOtHourlyRate = num(sk.complianceOtHourlyRate);
            }
            const newRate = applyA && num(sk.actualDailyRate) > 0
              ? num(sk.actualDailyRate)
              : (applyC && num(sk.complianceDailyRate) > 0 ? num(sk.complianceDailyRate) : oldRate);
            if (appendLog) {
              const line = formatRevisionLogEntry({
                mode: "PROMOTION",
                effectiveDate: effDate,
                oldSkill,
                newSkill: sk.name,
                oldRate,
                newRate,
                rateBasis: applyA ? "ACTUAL" : "COMPLIANCE"
              });
              data.notes = [String(emp.notes || "").trim(), line].filter(Boolean).join("\n");
            }
            updatedEmps.push({ ...emp, ...data, _prevSkill: oldSkill, _prevRate: oldRate });
            return { id: emp.id, data };
          });
          await ctx.batchSave("employees", items);
          if (applyC && isBreakupConfigured(sk.complianceBreakup || sk) && ctx.saveBulkEmployeeComplianceBreakups) {
            const skBk = normalizeBreakup(sk.complianceBreakup || sk);
            const bkMap = Object.fromEntries(targetIds.map((id) => [id, skBk]));
            await ctx.saveBulkEmployeeComplianceBreakups(bkMap).catch(() => {});
          }
          selectedIds.clear();
          ctx.closeModal();
          draw();
          ctx.toast(`Upgraded ${targetIds.length} worker(s) to "${sk.name}"!`, "ok");
          const wantPrint = updatedEmps.length
            ? await ctx.confirm({
              title: "Print Promotion Letters?",
              message: `Print batch Promotion / Revision Letters for ${updatedEmps.length} upgraded worker(s)?`,
              confirmLabel: "Print Batch",
              cancelLabel: "Later"
            })
            : false;
          if (wantPrint) {
            const firmObj = firmsList.find((f) => f.id === (commonFirm || updatedEmps[0].firmId)) || firmsList[0];
            ctx.printHtml(buildHrLetterHtml("PROMOTION", firmObj, updatedEmps, {
              rateBasis: applyA ? "ACTUAL" : "COMPLIANCE",
              effectiveDate: effDate
            }));
          }
        }
      } catch (err) {
        ctx.toast(`Assign failed: ${err.message}`, "err");
        applyBtn.disabled = false;
      }
    };
  };

  const draw = () => {
    const skills = [...(ctx.state.skill_levels || [])]
      .filter((s) => skillMatchesScope(s, ctx.firmId, ctx.site))
      .sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0) || String(a.name || "").localeCompare(String(b.name || "")));
    const list = ctx.state.employees
      .filter((e) => inScope(ctx, e))
      .filter((e) => filter === "ALL" || (filter === "KYC" ? (!e.aadhaarNumber || !e.bankAccountNumber || !e.ifscCode) : e.employmentStatus === filter))
      .filter((e) => {
        if (skillFilter === "ALL") return true;
        if (skillFilter === "NONE") return !e.skillLevelId && !e.skillLevelName;
        return e.skillLevelId === skillFilter || String(e.skillLevelName || "").toLowerCase() === String(skills.find((s) => s.id === skillFilter)?.name || "").toLowerCase();
      })
      .filter((e) => matchesEmployeeQuery(e, search) || (search.trim() && String(e.skillLevelName || "").toLowerCase().includes(search.trim().toLowerCase())))
      .sort((a, b) => String(a.fullName || "").localeCompare(String(b.fullName || "")));
    const advBal = advanceBalancesByEmployee(ctx.state.advances);
    const visibleSelectedCount = list.filter((e) => selectedIds.has(e.id)).length;
    const allVisibleSelected = list.length > 0 && visibleSelectedCount === list.length;

    el.innerHTML = `
      <div class="card">
        <div class="row-between">
          <div class="row" style="flex-wrap:wrap;gap:8px">
            <input id="crew-search" class="input" value="${esc(search)}" placeholder="Search name, code, skill, site, UAN, ESIC…" style="width:260px" />
            <select id="crew-status-filter" class="select-compact" aria-label="Status Filter">
              ${[["ACTIVE", "Active"], ["ON_LEAVE", "On Leave"], ["INACTIVE", "Exited"], ["KYC", "KYC Pending"], ["ALL", "All Status"]].map(([k, l]) =>
                `<option value="${k}" ${filter === k ? "selected" : ""}>${l}</option>`
              ).join("")}
            </select>
            <select id="crew-skill-filter" class="select-compact" aria-label="Skill Filter">
              <option value="ALL" ${skillFilter === "ALL" ? "selected" : ""}>All Skills</option>
              ${skills.map((s) => `<option value="${esc(s.id)}" ${skillFilter === s.id ? "selected" : ""}>${esc(s.name)}</option>`).join("")}
              <option value="NONE" ${skillFilter === "NONE" ? "selected" : ""}>No Skill Assigned</option>
            </select>
          </div>
          <div class="row">
            <button type="button" class="btn btn-sm" id="crew-skills">Skill Levels (${skills.length})</button>
            <button type="button" class="btn btn-sm" id="crew-importer">Bulk Import / Template</button>
            <button type="button" class="btn btn-sm" id="crew-export">Export Excel</button>
            <button type="button" class="btn btn-primary btn-sm" id="crew-add">+ Add Crew</button>
          </div>
        </div>
        <div class="row-between" style="margin-top:8px">
          <div class="muted small">Showing ${list.length} workers${selectedIds.size ? ` • <strong>${selectedIds.size} selected</strong>` : " • Check workers to bulk-assign Skill Level & rates"}</div>
          ${selectedIds.size ? `
            <div class="row">
              <button type="button" class="btn btn-primary btn-sm" id="crew-assign-skill">Assign Skill &amp; Rates (${selectedIds.size})</button>
              <button type="button" class="btn btn-sm" id="crew-clear-sel">Clear Selection</button>
            </div>` : ""}
        </div>
      </div>
      <div class="table-wrap">
        <table>
          <thead><tr>
            <th style="width:36px"><input type="checkbox" id="crew-sel-all" ${allVisibleSelected ? "checked" : ""} aria-label="Select all visible workers" /></th>
            <th>Worker</th><th>Code</th><th>Firm / Site</th><th>Skill</th><th>Status</th><th class="num">Actual/d</th><th class="num">Comp/d</th><th class="num">Adv Bal</th><th>Bank / IFSC</th><th></th>
          </tr></thead>
          <tbody>
            ${list.map((e) => `
              <tr>
                <td><input type="checkbox" data-csel="${esc(e.id)}" ${selectedIds.has(e.id) ? "checked" : ""} aria-label="Select ${esc(e.fullName)}" /></td>
                <td><div class="bold">${esc(e.fullName)}</div><div class="muted small">${esc(e.designation || "Worker")} • ${esc(e.mobileNumber || "—")}</div></td>
                <td class="mono">${esc(e.empCode || "—")}</td>
                <td><span class="pill info">${esc(firmShort(ctx.firms().find((f) => f.id === e.firmId)))}</span> ${esc(e.siteLocation || "—")}</td>
                <td>${e.skillLevelName ? `<span class="pill info">${esc(e.skillLevelName)}</span>` : `<span class="muted small">—</span>`}</td>
                <td><span class="pill ${e.employmentStatus === "ACTIVE" ? "ok" : e.employmentStatus === "INACTIVE" ? "err" : "warn"}">${esc(e.employmentStatus)}</span></td>
                <td class="num" style="color:${num(e.actualDailyRate) > 0 ? "inherit" : "var(--danger)"}">${num(e.actualDailyRate) > 0 ? formatInr(e.actualDailyRate) : "Missing"}</td>
                <td class="num">${num(e.complianceDailyRate) > 0 ? formatInr(e.complianceDailyRate) : "—"}</td>
                <td class="num">${advBal[e.id] > 0 ? formatInr(advBal[e.id]) : "—"}</td>
                <td class="mono small">${e.bankAccountNumber ? `••${String(e.bankAccountNumber).slice(-4)}` : "<span style='color:var(--danger)'>Missing</span>"} / ${esc(e.ifscCode || "—")}</td>
                <td class="num"><button type="button" class="btn btn-sm" data-open="${esc(e.id)}">Open</button></td>
              </tr>`).join("") || `<tr><td colspan="11" class="muted" style="text-align:center;padding:24px">No workers found.</td></tr>`}
          </tbody>
        </table>
      </div>`;

    el.querySelector("#crew-search").oninput = (e) => {
      const pos = e.target.selectionStart ?? e.target.value.length;
      search = e.target.value;
      draw();
      const s = el.querySelector("#crew-search");
      if (s) { s.focus(); s.setSelectionRange(pos, pos); }
    };
    el.querySelector("#crew-status-filter").onchange = (e) => { filter = e.target.value; draw(); };
    el.querySelector("#crew-skill-filter").onchange = (e) => { skillFilter = e.target.value; draw(); };
    el.querySelector("#crew-sel-all").onchange = (e) => {
      if (e.target.checked) list.forEach((w) => selectedIds.add(w.id));
      else list.forEach((w) => selectedIds.delete(w.id));
      draw();
    };
    el.querySelectorAll("[data-csel]").forEach((chk) => {
      chk.onchange = () => {
        if (chk.checked) selectedIds.add(chk.dataset.csel);
        else selectedIds.delete(chk.dataset.csel);
        draw();
      };
    });
    el.querySelector("#crew-assign-skill")?.addEventListener("click", () => openBulkSkillModal([...selectedIds]));
    el.querySelector("#crew-clear-sel")?.addEventListener("click", () => { selectedIds.clear(); draw(); });
    el.querySelector("#crew-skills").onclick = () => ctx.navigate("skills");
    el.querySelector("#crew-add").onclick = () => openEmployeeModal(ctx, null);
    el.querySelector("#crew-importer").onclick = () => ctx.navigate("importer");
    el.querySelector("#crew-export").onclick = () => {
      exportXlsx("CrewBook_Roster.xlsx", "Roster", [
        ["Emp Code", "Name", "Firm", "Site", "Skill Level", "Designation", "Department", "Status", "Mobile", "Actual Rate", "Comp Rate", "UAN", "ESIC", "Aadhaar", "PAN", "Bank Name", "Bank Account", "IFSC", "DOB", "DOJ", "Address"],
        ...list.map((e) => [e.empCode, e.fullName, e.firmName, e.siteLocation, e.skillLevelName || "", e.designation, e.department, e.employmentStatus, e.mobileNumber, e.actualDailyRate, e.complianceDailyRate, e.uanNumber, e.esiNumber, e.aadhaarNumber, e.panNumber, e.bankName, e.bankAccountNumber, e.ifscCode, normalizeIsoDate(e.dateOfBirth || ""), normalizeIsoDate(e.dateOfJoining || ""), e.address])
      ]);
      ctx.toast("Roster Excel exported", "ok");
    };
    el.querySelectorAll("[data-open]").forEach((b) => b.onclick = () => openEmployeeDetail(ctx, b.dataset.open));
  };
  draw();
}

export function openEmployeeDetail(ctx, empId) {
  const emp = ctx.state.employees.find((e) => e.id === empId);
  if (!emp) return;
  const docs = ctx.state.employee_docs.filter((d) => d.employeeId === empId);
  const docsByType = Object.fromEntries(docs.map((d) => [d.docType, d]));
  const advBal = advanceBalancesByEmployee(ctx.state.advances)[empId] || 0;
  const ppeOut = ctx.state.ppe_issues.filter((p) => p.employeeId === empId && p.status === "ISSUED");
  ctx.openModal(`
    <div class="row-between" style="margin-bottom:12px">
      <div><h3 style="margin:0">${esc(emp.fullName)} ${emp.skillLevelName ? `<span class="pill info" style="vertical-align:middle;margin-left:6px">${esc(emp.skillLevelName)}</span>` : ""}</h3><div class="muted small mono">${esc(emp.empCode)} • ${esc(emp.firmName)} • ${esc(emp.siteLocation)}</div></div>
      <div class="row" style="flex-wrap:wrap;justify-content:flex-end">
        <button type="button" class="btn btn-primary btn-sm" id="det-promote">Promote / Hike</button>
        <button type="button" class="btn btn-sm" id="det-offer">Offer Letter</button>
        <button type="button" class="btn btn-sm" id="det-edit">Edit Worker</button>
        <button type="button" class="btn btn-danger btn-sm" id="det-del">Delete</button>
        <button type="button" class="btn btn-sm" data-close>Close</button>
      </div>
    </div>
    <div class="grid-3" style="margin-bottom:12px">
      <div class="stat-tile"><div class="stat-label">Actual Daily / OT</div><div class="stat-value">${formatInr(emp.actualDailyRate)} / ${formatInr(emp.actualOtHourlyRate)}</div></div>
      <div class="stat-tile"><div class="stat-label">Compliance Daily / OT</div><div class="stat-value">${formatInr(emp.complianceDailyRate)} / ${formatInr(emp.complianceOtHourlyRate)}</div></div>
      <div class="stat-tile"><div class="stat-label">Advance Balance</div><div class="stat-value">${formatInr(advBal)}</div></div>
    </div>
    <div class="form-grid small" style="margin-bottom:14px">
      <div><strong>Mobile:</strong> ${esc(emp.mobileNumber || "—")} ${emp.emergencyContact ? `• Emg: ${esc(emp.emergencyContact)}` : ""}</div>
      <div><strong>Gender / DOB:</strong> ${esc(emp.gender || "—")} / ${esc(emp.dateOfBirth ? formatDisplayDate(emp.dateOfBirth) : "—")}</div>
      <div><strong>Father / Spouse:</strong> ${esc(emp.fatherOrSpouseName || "—")}</div>
      <div><strong>Blood Group / Dept:</strong> ${esc(emp.bloodGroup || "—")} / ${esc(emp.department || "—")}</div>
      <div><strong>DOJ / Exit:</strong> ${esc(emp.dateOfJoining ? formatDisplayDate(emp.dateOfJoining) : "—")} / ${esc(emp.dateOfExit ? formatDisplayDate(emp.dateOfExit) : "—")}</div>
      <div><strong>Designation / Skill:</strong> ${esc(resolveEffectiveDesignation(emp) || "—")}</div>
      <div><strong>Aadhaar:</strong> <span class="mono">${esc(maskAadhaar(emp.aadhaarNumber) || "—")}</span></div>
      <div><strong>PAN:</strong> <span class="mono">${esc(emp.panNumber || "—")}</span></div>
      <div><strong>UAN:</strong> <span class="mono">${esc(emp.uanNumber || "—")}</span> ${emp.epfoExitMarked ? `<span class="pill ok">Exit Marked</span>` : ""}</div>
      <div><strong>ESIC IP:</strong> <span class="mono">${esc(emp.esiNumber || "—")}</span> ${emp.esicExitMarked ? `<span class="pill ok">Exit Marked</span>` : ""}</div>
      <div class="field full"><strong>Bank:</strong> <span class="mono">${esc(emp.bankName || "")} ${esc(emp.bankAccountNumber || "—")} (${esc(emp.ifscCode || "—")})</span></div>
      <div class="field full"><strong>Address:</strong> ${esc(emp.address || "—")}</div>
      <div class="field full"><strong>Unreturned PPE:</strong> ${ppeOut.length ? ppeOut.map((p) => `${esc(p.itemLabel || p.category)} (x${p.quantity})`).join(", ") : "None"}</div>
      ${emp.notes ? `<div class="field full"><strong>Revision &amp; Notes History:</strong><pre class="mono small" style="white-space:pre-wrap;margin:4px 0 0;padding:8px 10px;border:1px solid var(--border);border-radius:8px;background:var(--surface-2)">${esc(emp.notes)}</pre></div>` : ""}
    </div>
    <div class="row-between" style="margin-bottom:8px">
      <h4 style="margin:0">Document Vault (Private Local OCR)</h4>
      <span id="det-ocr-status" class="small muted"></span>
    </div>
    <div class="doc-grid">
      ${["AADHAAR", "PAN", "PASSBOOK"].map((t) => {
        const d = docsByType[t];
        return `<div class="doc-slot">
          <div class="bold small">${t}</div>
          ${d?.imageBase64 ? `<img src="data:image/jpeg;base64,${d.imageBase64}" alt="${t}" />` : `<div class="muted small" style="padding:18px 0">Not uploaded</div>`}
          <div class="row" style="justify-content:center;gap:6px">
            <label class="btn btn-sm" style="margin:0;cursor:pointer">${d?.imageBase64 ? "Replace" : "Upload"}<input type="file" accept="image/*" data-det-up="${t}" hidden /></label>
            ${d?.imageBase64 ? `<button type="button" class="btn btn-primary btn-sm" data-det-scan="${t}">Scan OCR</button>` : ""}
          </div>
        </div>`;
      }).join("")}
    </div>
  `);
  const runDetailScan = async (docType, b64) => {
    const statusEl = document.querySelector("#det-ocr-status");
    try {
      if (statusEl) statusEl.textContent = `Scanning ${docType} locally…`;
      const { rawText, extracted } = await runLocalOcrScan(b64, docType, (pct) => {
        if (statusEl) statusEl.textContent = `Scanning ${docType}: ${pct}%`;
      });
      if (statusEl) statusEl.textContent = "";
      openOcrReviewModal(ctx, {
        docType, rawText, extracted, currentValues: emp,
        title: `Update ${emp.fullName}'s profile from ${docType}`,
        onApply: async (selected) => {
          if (selected.dateOfBirth) selected.dateOfBirth = normalizeIsoDate(selected.dateOfBirth);
          await ctx.saveDoc("employees", emp.id, selected);
          ctx.toast(`Updated ${Object.keys(selected).length} field(s) from ${docType}!`, "ok");
          openEmployeeDetail(ctx, emp.id);
        }
      });
    } catch (err) {
      if (statusEl) statusEl.textContent = "";
      ctx.toast(err.message || "OCR scan failed", "err");
    }
  };
  document.querySelectorAll("[data-det-scan]").forEach((btn) => {
    btn.onclick = () => {
      const t = btn.dataset.detScan;
      const b64 = docsByType[t]?.imageBase64;
      if (b64) runDetailScan(t, b64);
    };
  });
  document.querySelectorAll("[data-det-up]").forEach((inp) => {
    inp.onchange = async () => {
      const file = inp.files?.[0];
      if (!file) return;
      const t = inp.dataset.detUp;
      const b64 = await compressImageToBase64(file, 900, 0.76);
      await ctx.saveDoc("employee_docs", `${emp.id}_${t}`, { employeeId: emp.id, docType: t, imageBase64: b64, note: "" });
      ctx.toast(`${t} uploaded to vault!`, "ok");
      openEmployeeDetail(ctx, emp.id);
      runDetailScan(t, b64);
    };
  });
  document.querySelector("#det-promote").onclick = () => {
    if (ctx.openHrLetterFlow) ctx.openHrLetterFlow(emp, "PROMOTION", { forceDialog: true });
  };
  document.querySelector("#det-offer").onclick = () => {
    if (ctx.openHrLetterFlow) ctx.openHrLetterFlow(emp, "OFFER", { forceDialog: true });
  };
  document.querySelector("#det-edit").onclick = () => openEmployeeModal(ctx, emp);
  document.querySelector("#det-del").onclick = async () => {
    const ok = await ctx.confirm({
      title: `Delete ${emp.fullName}?`,
      message: "This removes the worker profile from your active Crew Directory.",
      detail: emp.empCode ? `Employee Code: ${emp.empCode}` : "",
      confirmLabel: "Delete Worker",
      danger: true
    });
    if (!ok) return;
    try {
      const { id: _id, userId: _u, createdAt: _c, updatedAt: _up, ...rest } = emp;
      await ctx.deleteDoc("employees", emp.id);
      ctx.closeModal();
      if (ctx.toastUndo) {
        ctx.toastUndo(`Deleted ${emp.fullName}`, async () => {
          await ctx.saveDoc("employees", emp.id, rest);
          ctx.toast(`Restored ${emp.fullName}`, "ok");
        });
      } else {
        ctx.toast("Worker deleted", "ok");
      }
    } catch (err) {
      ctx.toast(`Delete failed: ${err.message}`, "err");
    }
  };
}

export function openEmployeeModal(ctx, existing, prefill = null) {
  const firms = ctx.firms();
  const isEdit = !!existing;
  const e = existing || {
    firmId: ctx.firmId === ALL_FIRMS_ID ? firms[0].id : ctx.firmId,
    siteLocation: ctx.site === ALL_SITES ? "" : ctx.site,
    employmentStatus: "ACTIVE", gender: "Male", pfApplicable: true, esicApplicable: true,
    ptrcApplicable: true, mlwfApplicable: true, dateOfJoining: todayIso(),
    ...(prefill || {})
  };
  const initialFirmObj = firms.find((f) => f.id === e.firmId) || firms[0];
  const initialSuggestedCode = isEdit
    ? (e.empCode || "")
    : generateNextEmpCodeForFirm(ctx.state.employees, initialFirmObj?.id, initialFirmObj?.shortCode, initialFirmObj?.companyName);
  const initialSite = canonicalSiteName(e.siteLocation || "");
  const buildSiteOptionsHtml = (firmObj, selected) => {
    const list = sitesForFirm(firmObj, ctx.state.employees);
    if (selected && !list.some((s) => s.toLowerCase() === selected.toLowerCase())) list.push(selected);
    list.sort((a, b) => a.localeCompare(b));
    return `<option value="">— Select Site —</option>` +
      list.map((s) => `<option value="${esc(s)}" ${selected && s.toLowerCase() === selected.toLowerCase() ? "selected" : ""}>${esc(s)}</option>`).join("") +
      `<option value="__ADD_NEW__">+ Add New Site…</option>`;
  };
  let empCodeEditedManually = isEdit;
  const allSkills = [...(ctx.state.skill_levels || [])].sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0) || String(a.name || "").localeCompare(String(b.name || "")));
  const buildSkillOptionsHtml = (fid, st, selectedId) => {
    const matching = allSkills
      .filter((s) => skillMatchesScope(s, fid, st))
      .sort((a, b) => skillScopeRank(b, fid, st) - skillScopeRank(a, fid, st) || (a.sortOrder || 0) - (b.sortOrder || 0));
    const list = matching.length ? matching : [];
    const extras = selectedId && !list.some((s) => s.id === selectedId) ? allSkills.filter((s) => s.id === selectedId) : [];
    return `<option value="">— No Skill Level / Custom Rates —</option>` +
      [...extras, ...list].map((s) => `<option value="${esc(s.id)}" ${s.id === selectedId ? "selected" : ""}>${esc(s.name)} [${esc(skillScopeBadge(s, firms))}] — Actual ₹${fmtNum(s.actualDailyRate)}/d • Comp ₹${fmtNum(s.complianceDailyRate)}/d</option>`).join("");
  };
  const initialSkillId = e.skillLevelId || (e.skillLevelName ? (findSkillLevel(allSkills, e.skillLevelName, e.firmId, initialSite)?.id || "") : "");
  const initialBk = isEdit ? normalizeBreakup(ctx.resolveComplianceBreakup?.(e) || emptyBreakup()) : emptyBreakup();
  const prevAssignedCompDaily = isEdit ? Math.max(0, num(e.complianceDailyRate)) : 0;
  const customDefsForEmpFirm = (fid) => {
    const cfgDoc = ctx.state.deduction_configs?.find((c) => c.firmId === fid && c.sheetType === "COMPLIANCE") || defaultDeductionConfig(fid, "COMPLIANCE");
    return parseCustomComponents(cfgDoc?.customComponentsJson);
  };
  const renderEmpCustomBkInputs = (fid, currentCustom = {}) => {
    const defs = customDefsForEmpFirm(fid);
    if (!defs.length) return "";
    return defs.map((d) => {
      const flags = [d.includeInPf ? "PF" : "", d.includeInEsi !== false ? "ESI" : ""].filter(Boolean).join("/");
      const v = num(currentCustom?.[d.id]);
      return `<div class="field"><label>${esc(d.label)} (₹/d)${flags ? ` <span class="small muted">[${flags}]</span>` : ""}</label><input name="cb_custom_${esc(d.id)}" data-custom-id="${esc(d.id)}" type="number" step="0.01" min="0" class="input mono emp-bk-in emp-bk-custom" value="${v > 0 ? v : ""}" placeholder="0" /></div>`;
    }).join("");
  };
  const existingDocs = isEdit ? Object.fromEntries(ctx.state.employee_docs.filter((d) => d.employeeId === e.id).map((d) => [d.docType, d.imageBase64])) : {};
  const pendingDocs = {};

  ctx.openModal(`
    <div class="row-between" style="margin-bottom:12px">
      <h3 style="margin:0">${isEdit ? "Edit Worker" : "Add New Worker"}</h3>
      <button type="button" class="btn btn-sm" data-close>Close</button>
    </div>
    <form id="emp-form" class="form-grid">
      <div class="field"><label>Full Name *</label><input name="fullName" class="input" required value="${esc(e.fullName || "")}" /></div>
      <div class="field"><label>Emp Code <span id="emp-code-hint" class="small muted">${isEdit ? "" : `• Next for ${esc(firmShort(initialFirmObj))}`}</span></label><input name="empCode" class="input mono" value="${esc(initialSuggestedCode)}" /></div>
      <div class="field"><label>Firm</label><select name="firmId" id="emp-firm-select">${firms.map((f) => `<option value="${esc(f.id)}" ${f.id === e.firmId ? "selected" : ""}>${esc(f.companyName)}</option>`).join("")}</select></div>
      <div class="field"><label>Contract Site</label><select name="siteLocation" id="emp-site-select">${buildSiteOptionsHtml(initialFirmObj, initialSite)}</select></div>
      <div class="field"><label>Designation</label><input name="designation" class="input" value="${esc(e.designation || "")}" /></div>
      <div class="field"><label>Department</label><input name="department" class="input" value="${esc(e.department || "")}" /></div>
      <div class="field"><label>Status</label><select name="employmentStatus">${["ACTIVE", "ON_LEAVE", "INACTIVE"].map((s) => `<option ${s === e.employmentStatus ? "selected" : ""}>${s}</option>`).join("")}</select></div>
      <div class="field"><label>Gender</label><select name="gender">${["Male", "Female", "Other"].map((g) => `<option ${g === e.gender ? "selected" : ""}>${g}</option>`).join("")}</select></div>
      <div class="field"><label>Date of Joining</label><input name="dateOfJoining" type="date" class="input" value="${esc(normalizeIsoDate(e.dateOfJoining || ""))}" /></div>
      <div class="field"><label>Date of Birth</label><input name="dateOfBirth" type="date" class="input" value="${esc(normalizeIsoDate(e.dateOfBirth || ""))}" /></div>
      <div class="field"><label>Father / Spouse Name</label><input name="fatherOrSpouseName" class="input" value="${esc(e.fatherOrSpouseName || "")}" /></div>
      <div class="field"><label>Blood Group</label><input name="bloodGroup" class="input" value="${esc(e.bloodGroup || "")}" placeholder="e.g. O+" /></div>
      <div class="field"><label>Mobile</label><input name="mobileNumber" class="input" value="${esc(e.mobileNumber || "")}" /></div>
      <div class="field"><label>Emergency Contact</label><input name="emergencyContact" class="input" value="${esc(e.emergencyContact || "")}" /></div>
      <div class="field full">
        <label>Skill Level (filtered by Firm &amp; Site — auto-fills rates, still editable below)</label>
        <select name="skillLevelId" id="emp-skill-select">
          ${buildSkillOptionsHtml(e.firmId, initialSite, initialSkillId)}
        </select>
      </div>
      <div class="field"><label>Actual Daily Rate (₹)</label><input name="actualDailyRate" type="number" step="0.01" class="input mono" value="${num(e.actualDailyRate)}" /></div>
      <div class="field"><label>Actual OT Hourly Rate (₹)</label><input name="actualOtHourlyRate" type="number" step="0.01" class="input mono" value="${num(e.actualOtHourlyRate)}" /></div>
      <div class="field"><label>Compliance Daily Rate (₹)</label><input name="complianceDailyRate" id="emp-comp-daily" type="number" step="0.01" class="input mono" value="${num(e.complianceDailyRate)}" /></div>
      <div class="field"><label>Compliance OT Hourly Rate (₹)</label><input name="complianceOtHourlyRate" type="number" step="0.01" class="input mono" value="${num(e.complianceOtHourlyRate)}" /></div>
      <div class="field full" style="padding:12px;border:1px solid var(--border);border-radius:12px;background:var(--surface-2, rgba(37,99,235,0.04))">
        <div class="row-between" style="margin-bottom:8px;flex-wrap:wrap;gap:6px">
          <div>
            <div class="bold small">Compliance Daily Rate Breakup (Compliance Sheet &amp; Slips Only)</div>
            <div class="small muted">Actual sheet never uses Basic/DA/HRA. Leave all blank to use flat Compliance Daily Rate.</div>
          </div>
          <span class="pill info mono" id="emp-bk-total">TOTAL: ₹0/d</span>
        </div>
        <div class="form-grid" style="grid-template-columns:repeat(auto-fit,minmax(145px,1fr));gap:8px">
          <div class="field"><label>BASIC (₹/d)</label><input name="cb_basic" type="number" step="0.01" min="0" class="input mono emp-bk-in" value="${initialBk.basic > 0 ? initialBk.basic : ""}" placeholder="0" /></div>
          <div class="field"><label>DA (₹/d)</label><input name="cb_da" type="number" step="0.01" min="0" class="input mono emp-bk-in" value="${initialBk.da > 0 ? initialBk.da : ""}" placeholder="0" /></div>
          <div class="field"><label>HRA (₹/d)</label><input name="cb_hra" type="number" step="0.01" min="0" class="input mono emp-bk-in" value="${initialBk.hra > 0 ? initialBk.hra : ""}" placeholder="0" /></div>
          <div class="field"><label>TEA/CANTEEN (₹/d)</label><input name="cb_teaCanteen" type="number" step="0.01" min="0" class="input mono emp-bk-in" value="${initialBk.teaCanteen > 0 ? initialBk.teaCanteen : ""}" placeholder="0" /></div>
          <div class="field"><label>CONVEYANCE (₹/d)</label><input name="cb_conveyance" type="number" step="0.01" min="0" class="input mono emp-bk-in" value="${initialBk.conveyance > 0 ? initialBk.conveyance : ""}" placeholder="0" /></div>
          <div class="field"><label>WASHING (₹/d)</label><input name="cb_washing" type="number" step="0.01" min="0" class="input mono emp-bk-in" value="${initialBk.washing > 0 ? initialBk.washing : ""}" placeholder="0" /></div>
          <div class="field"><label>LEAVE W/ WAGES (₹/d)</label><input name="cb_leaveWithWages" type="number" step="0.01" min="0" class="input mono emp-bk-in" value="${initialBk.leaveWithWages > 0 ? initialBk.leaveWithWages : ""}" placeholder="0" /></div>
          <div id="emp-bk-custom-host" style="display:contents">${renderEmpCustomBkInputs(e.firmId, initialBk.customAmounts || {})}</div>
        </div>
        <div id="emp-bk-warn" class="small" style="display:none;margin-top:8px;padding:8px 10px;border-radius:8px;background:rgba(217,119,6,0.12);border:1px solid rgba(217,119,6,0.4);color:#b45309"></div>
      </div>
      <div class="field full">
        <label>Statutory Applicability (Compliance Sheet)</label>
        <div class="row" style="gap:16px;padding:6px 0;flex-wrap:wrap">
          <label class="row small" style="cursor:pointer"><input type="checkbox" name="pfApplicable" ${e.pfApplicable !== false ? "checked" : ""} /> PF Applicable</label>
          <label class="row small" style="cursor:pointer"><input type="checkbox" name="esicApplicable" ${e.esicApplicable !== false ? "checked" : ""} /> ESIC Applicable</label>
          <label class="row small" style="cursor:pointer"><input type="checkbox" name="ptrcApplicable" ${e.ptrcApplicable !== false ? "checked" : ""} /> PTRC (PT) Applicable</label>
          <label class="row small" style="cursor:pointer"><input type="checkbox" name="mlwfApplicable" ${e.mlwfApplicable !== false ? "checked" : ""} /> MLWF Applicable</label>
        </div>
      </div>
      <div class="field"><label>Date of Exit (if left)</label><input name="dateOfExit" type="date" class="input" value="${esc(normalizeIsoDate(e.dateOfExit || ""))}" /></div>
      <div class="field"><label>Exit Reason</label><input name="exitReason" class="input" value="${esc(e.exitReason || "")}" placeholder="Optional (e.g. Resigned, Project End)" /></div>
      <div class="field"><label>UAN Number</label><input name="uanNumber" class="input mono" value="${esc(e.uanNumber || "")}" /></div>
      <div class="field"><label>ESIC IP Number</label><input name="esiNumber" class="input mono" value="${esc(e.esiNumber || "")}" /></div>
      <div class="field"><label>Aadhaar Number</label><input name="aadhaarNumber" class="input mono" value="${esc(e.aadhaarNumber || "")}" /></div>
      <div class="field"><label>PAN Number</label><input name="panNumber" class="input mono" value="${esc(e.panNumber || "")}" /></div>
      <div class="field"><label>Bank Name</label><input name="bankName" class="input" value="${esc(e.bankName || "")}" /></div>
      <div class="field"><label>Bank Account No.</label><input name="bankAccountNumber" class="input mono" value="${esc(e.bankAccountNumber || "")}" /></div>
      <div class="field"><label>IFSC Code</label><input name="ifscCode" class="input mono" value="${esc(e.ifscCode || "")}" /></div>
      <div class="field"><label>Notes</label><input name="notes" class="input" value="${esc(e.notes || "")}" /></div>
      <div class="field full"><label>Address</label><input name="address" class="input" value="${esc(e.address || "")}" /></div>
      <div class="field full">
        <div class="row-between">
          <label>Identity &amp; Bank Documents (auto-scans locally with OCR)</label>
          <span id="form-ocr-status" class="small muted"></span>
        </div>
        <div class="doc-grid" style="margin-top:6px">
          ${["AADHAAR", "PAN", "PASSBOOK"].map((t) => `
            <div class="doc-slot" id="slot-${t}">
              <div class="bold small">${t}</div>
              ${existingDocs[t] ? `<img src="data:image/jpeg;base64,${existingDocs[t]}" alt="${t}" />` : `<div class="muted small">No file</div>`}
              <input type="file" accept="image/*" data-doc-type="${t}" class="small" style="max-width:100%" />
              <button type="button" class="btn btn-sm" data-form-scan="${t}" ${existingDocs[t] ? "" : "disabled"}>Scan OCR</button>
            </div>`).join("")}
        </div>
      </div>
      <div class="field full row" style="justify-content:flex-end;margin-top:6px">
        <button type="button" class="btn" data-close>Cancel</button>
        <button type="submit" class="btn btn-primary">${isEdit ? "Save Changes" : "Register Worker"}</button>
      </div>
    </form>
  `);

  const formEl = document.querySelector("#emp-form");
  const firmSel = document.querySelector("#emp-firm-select");
  const siteSel = document.querySelector("#emp-site-select");
  const codeHint = document.querySelector("#emp-code-hint");
  let lastValidSite = initialSite;

  formEl.elements.empCode.addEventListener("input", () => {
    empCodeEditedManually = true;
    if (codeHint) codeHint.textContent = "• Custom code";
  });

  const skillSel = document.querySelector("#emp-skill-select");
  const refreshSkillDropdown = () => {
    if (!skillSel) return;
    const fid = firmSel?.value || e.firmId;
    const st = siteSel?.value === "__ADD_NEW__" ? lastValidSite : (siteSel?.value || "");
    skillSel.innerHTML = buildSkillOptionsHtml(fid, st, skillSel.value);
  };
  if (firmSel) {
    firmSel.onchange = () => {
      const f = firms.find((x) => x.id === firmSel.value);
      if (!f) return;
      if (!empCodeEditedManually) {
        formEl.elements.empCode.value = generateNextEmpCodeForFirm(ctx.state.employees, f.id, f.shortCode, f.companyName);
        if (codeHint) codeHint.textContent = `• Next for ${firmShort(f)}`;
      }
      if (siteSel) {
        const cur = siteSel.value === "__ADD_NEW__" ? lastValidSite : siteSel.value;
        siteSel.innerHTML = buildSiteOptionsHtml(f, cur);
        lastValidSite = siteSel.value;
      }
      refreshSkillDropdown();
    };
  }
  if (siteSel) {
    siteSel.onchange = async () => {
      if (siteSel.value !== "__ADD_NEW__") {
        lastValidSite = siteSel.value;
        refreshSkillDropdown();
        return;
      }
      const raw = await ctx.prompt({
        title: "Add New Site",
        label: "Site name",
        placeholder: "e.g. Everest",
        helper: "Auto-formatted to Title Case across your firms.",
        confirmLabel: "Add Site"
      });
      const clean = canonicalSiteName(raw || "");
      const f = firms.find((x) => x.id === firmSel?.value) || initialFirmObj;
      if (!clean) {
        siteSel.value = lastValidSite;
        return;
      }
      const existingSites = sitesForFirm(f, ctx.state.employees);
      const match = existingSites.find((s) => s.toLowerCase() === clean.toLowerCase());
      const finalSite = match || clean;
      if (!match && f) {
        const nextCsv = [...new Set([...String(f.sitesCsv || "").split(",").map((s) => canonicalSiteName(s)).filter(Boolean), finalSite])].join(", ");
        try {
          await ctx.saveDoc("profile", f.id, { ...f, sitesCsv: nextCsv });
          f.sitesCsv = nextCsv;
          ctx.toast(`Added site "${finalSite}" to ${firmShort(f)}`, "ok");
        } catch (err) {
          ctx.toast(`Could not save site: ${err.message}`, "err");
        }
      }
      siteSel.innerHTML = buildSiteOptionsHtml(f, finalSite);
      siteSel.value = finalSite;
      lastValidSite = finalSite;
      const host = document.querySelector("#emp-bk-custom-host");
      if (host) {
        host.innerHTML = renderEmpCustomBkInputs(f?.id || "", readEmpBreakup().customAmounts || {});
        host.querySelectorAll(".emp-bk-in").forEach((inp) => inp.addEventListener("input", updateEmpBkSummary));
      }
      refreshSkillDropdown();
    };
  }
  const readEmpBreakup = () => {
    const customAmounts = { ...(initialBk.customAmounts || {}) };
    formEl.querySelectorAll(".emp-bk-custom").forEach((inp) => {
      const cid = inp.dataset.customId;
      if (!cid) return;
      const val = Math.max(0, num(inp.value));
      if (val > 0) customAmounts[cid] = val;
      else delete customAmounts[cid];
    });
    return normalizeBreakup({
      basic: formEl.elements.cb_basic?.value,
      da: formEl.elements.cb_da?.value,
      hra: formEl.elements.cb_hra?.value,
      teaCanteen: formEl.elements.cb_teaCanteen?.value,
      conveyance: formEl.elements.cb_conveyance?.value,
      washing: formEl.elements.cb_washing?.value,
      leaveWithWages: formEl.elements.cb_leaveWithWages?.value,
      customAmounts
    });
  };
  const writeEmpBreakupInputs = (bk) => {
    const b = normalizeBreakup(bk);
    const set = (k, v) => { if (formEl.elements[`cb_${k}`]) formEl.elements[`cb_${k}`].value = v > 0 ? v : ""; };
    set("basic", b.basic); set("da", b.da); set("hra", b.hra); set("teaCanteen", b.teaCanteen);
    set("conveyance", b.conveyance); set("washing", b.washing); set("leaveWithWages", b.leaveWithWages);
    formEl.querySelectorAll(".emp-bk-custom").forEach((inp) => {
      const cid = inp.dataset.customId;
      const val = num(b.customAmounts?.[cid]);
      inp.value = val > 0 ? val : "";
    });
  };
  const updateEmpBkSummary = () => {
    const bk = readEmpBreakup();
    const tot = breakupTotal(bk);
    const totEl = document.querySelector("#emp-bk-total");
    const warnEl = document.querySelector("#emp-bk-warn");
    if (totEl) totEl.textContent = `TOTAL: ₹${fmtNum(tot)}/d`;
    if (tot > 0 && formEl.elements.complianceDailyRate) {
      formEl.elements.complianceDailyRate.value = tot;
    }
    const refRate = prevAssignedCompDaily > 0 ? prevAssignedCompDaily : 0;
    const diff = tot - refRate;
    if (warnEl) {
      if (tot > 0 && refRate > 0 && Math.abs(diff) > 0.01) {
        warnEl.style.display = "block";
        warnEl.textContent = `Note: Breakup TOTAL (₹${fmtNum(tot)}/d) differs from previously assigned Compliance rate (₹${fmtNum(refRate)}/d) by ${diff > 0 ? "+" : "-"}₹${fmtNum(Math.abs(diff))}/d. You will be asked to confirm before saving.`;
      } else {
        warnEl.style.display = "none";
      }
    }
  };
  formEl.querySelectorAll(".emp-bk-in").forEach((inp) => inp.addEventListener("input", updateEmpBkSummary));
  updateEmpBkSummary();
  if (skillSel) {
    skillSel.onchange = () => {
      const sk = allSkills.find((s) => s.id === skillSel.value);
      if (!sk) return;
      if (formEl.elements.designation) formEl.elements.designation.value = sk.name;
      if (num(sk.actualDailyRate) > 0) formEl.elements.actualDailyRate.value = num(sk.actualDailyRate);
      if (num(sk.actualOtHourlyRate) > 0) formEl.elements.actualOtHourlyRate.value = num(sk.actualOtHourlyRate);
      if (num(sk.complianceDailyRate) > 0) formEl.elements.complianceDailyRate.value = num(sk.complianceDailyRate);
      if (num(sk.complianceOtHourlyRate) > 0) formEl.elements.complianceOtHourlyRate.value = num(sk.complianceOtHourlyRate);
      const skBk = normalizeBreakup(sk.complianceBreakup || sk);
      if (isBreakupConfigured(skBk)) {
        writeEmpBreakupInputs(skBk);
        updateEmpBkSummary();
      }
      ctx.toast(`Auto-filled Designation & rates from "${sk.name}"`, "ok");
    };
  }
  const getFormValues = () => {
    const fd = new FormData(formEl);
    return Object.fromEntries(fd.entries());
  };
  const runFormScan = async (docType, b64) => {
    const statusEl = document.querySelector("#form-ocr-status");
    try {
      if (statusEl) statusEl.textContent = `Scanning ${docType} locally…`;
      const { rawText, extracted } = await runLocalOcrScan(b64, docType, (pct) => {
        if (statusEl) statusEl.textContent = `Scanning ${docType}: ${pct}%`;
      });
      if (statusEl) statusEl.textContent = "";
      openOcrReviewModal(ctx, {
        docType, rawText, extracted, currentValues: getFormValues(),
        title: `Check extracted fields before filling the form`,
        onApply: (selected) => {
          for (const [k, v] of Object.entries(selected)) {
            const input = formEl.elements[k];
            if (input) input.value = k === "dateOfBirth" ? normalizeIsoDate(v) : v;
          }
          ctx.toast(`Filled ${Object.keys(selected).length} field(s) from ${docType}`, "ok");
        }
      });
    } catch (err) {
      if (statusEl) statusEl.textContent = "";
      ctx.toast(err.message || "OCR scan failed", "err");
    }
  };

  document.querySelectorAll("[data-doc-type]").forEach((inp) => {
    inp.onchange = async () => {
      const file = inp.files?.[0];
      if (!file) return;
      const t = inp.dataset.docType;
      const b64 = await compressImageToBase64(file, 900, 0.76);
      pendingDocs[t] = b64;
      const slot = document.querySelector(`#slot-${t}`);
      const prev = slot.querySelector("img");
      if (prev) prev.src = `data:image/jpeg;base64,${b64}`;
      else {
        const placeholder = slot.querySelector(".muted.small");
        if (placeholder) placeholder.remove();
        slot.querySelector(".bold.small")?.insertAdjacentHTML("afterend", `<img src="data:image/jpeg;base64,${b64}" alt="${t}" />`);
      }
      const scanBtn = slot.querySelector(`[data-form-scan="${t}"]`);
      if (scanBtn) scanBtn.disabled = false;
      runFormScan(t, b64);
    };
  });

  document.querySelectorAll("[data-form-scan]").forEach((btn) => {
    btn.onclick = () => {
      const t = btn.dataset.formScan;
      const b64 = pendingDocs[t] || existingDocs[t];
      if (b64) runFormScan(t, b64);
    };
  });

  formEl.onsubmit = async (ev) => {
    ev.preventDefault();
    const bk = readEmpBreakup();
    const bkSum = breakupTotal(bk);
    if (bkSum > 0 && prevAssignedCompDaily > 0 && Math.abs(bkSum - prevAssignedCompDaily) > 0.01) {
      const diff = bkSum - prevAssignedCompDaily;
      const ok = await ctx.confirm({
        title: "Compliance Rate Mismatch",
        message: `Previously assigned rate: ₹${fmtNum(prevAssignedCompDaily)}/d vs new breakup total: ₹${fmtNum(bkSum)}/d.`,
        detail: `Difference: ${diff > 0 ? "+" : "-"}₹${fmtNum(Math.abs(diff))}/d. Overwrite Compliance Daily Rate with ₹${fmtNum(bkSum)}/d and save?`,
        confirmLabel: "Overwrite & Save"
      });
      if (!ok) return;
    }
    const submitBtn = formEl.querySelector('button[type="submit"]');
    if (submitBtn) { submitBtn.disabled = true; submitBtn.textContent = "Saving…"; }
    try {
      const fd = new FormData(ev.target);
      const firm = firms.find((f) => f.id === fd.get("firmId"));
      const pickedSkill = allSkills.find((s) => s.id === fd.get("skillLevelId"));
      const compDailyFinal = bkSum > 0 ? bkSum : Math.max(0, num(fd.get("complianceDailyRate")));
      const payload = {
        firmId: fd.get("firmId"), firmName: firm?.companyName || "",
        skillLevelId: pickedSkill ? pickedSkill.id : "",
        skillLevelName: pickedSkill ? pickedSkill.name : "",
        empCode: String(fd.get("empCode") || "").trim(),
        fullName: String(fd.get("fullName") || "").trim(),
        designation: String(fd.get("designation") || "").trim(),
        department: String(fd.get("department") || "").trim(),
        siteLocation: canonicalSiteName(fd.get("siteLocation") === "__ADD_NEW__" ? lastValidSite : String(fd.get("siteLocation") || "")),
        employmentStatus: fd.get("employmentStatus"),
        mobileNumber: String(fd.get("mobileNumber") || "").trim(),
        emergencyContact: String(fd.get("emergencyContact") || "").trim(),
        fatherOrSpouseName: String(fd.get("fatherOrSpouseName") || "").trim(),
        bloodGroup: String(fd.get("bloodGroup") || "").trim(),
        address: String(fd.get("address") || "").trim(),
        gender: fd.get("gender"),
        dateOfJoining: normalizeIsoDate(fd.get("dateOfJoining") || ""),
        dateOfBirth: normalizeIsoDate(fd.get("dateOfBirth") || ""),
        dateOfExit: normalizeIsoDate(fd.get("dateOfExit") || ""),
        exitReason: String(fd.get("exitReason") || "").trim(),
        actualDailyRate: Math.max(0, num(fd.get("actualDailyRate"))),
        actualOtHourlyRate: Math.max(0, num(fd.get("actualOtHourlyRate"))),
        complianceDailyRate: compDailyFinal,
        complianceOtHourlyRate: Math.max(0, num(fd.get("complianceOtHourlyRate"))),
        uanNumber: String(fd.get("uanNumber") || "").trim(),
        esiNumber: String(fd.get("esiNumber") || "").trim(),
        aadhaarNumber: String(fd.get("aadhaarNumber") || "").trim(),
        panNumber: String(fd.get("panNumber") || "").trim().toUpperCase(),
        bankName: String(fd.get("bankName") || "").trim(),
        bankAccountNumber: String(fd.get("bankAccountNumber") || "").trim(),
        ifscCode: String(fd.get("ifscCode") || "").trim().toUpperCase(),
        notes: String(fd.get("notes") || "").trim(),
        pfApplicable: formEl.elements.pfApplicable ? Boolean(formEl.elements.pfApplicable.checked) : (e.pfApplicable !== false),
        esicApplicable: formEl.elements.esicApplicable ? Boolean(formEl.elements.esicApplicable.checked) : (e.esicApplicable !== false),
        ptrcApplicable: formEl.elements.ptrcApplicable ? Boolean(formEl.elements.ptrcApplicable.checked) : (e.ptrcApplicable !== false),
        mlwfApplicable: formEl.elements.mlwfApplicable ? Boolean(formEl.elements.mlwfApplicable.checked) : (e.mlwfApplicable !== false)
      };
      const savedId = await ctx.saveDoc("employees", existing?.id || `emp_${Date.now()}`, payload);
      if (ctx.saveEmployeeComplianceBreakup && (isBreakupConfigured(bk) || isEdit)) {
        await ctx.saveEmployeeComplianceBreakup(savedId, bk).catch(() => {});
      }
      for (const [docType, b64] of Object.entries(pendingDocs)) {
        await ctx.saveDoc("employee_docs", `${savedId}_${docType}`, { employeeId: savedId, docType, imageBase64: b64, note: "" });
      }
      if (!isEdit && prefill?._hiredCandidateId) {
        await ctx.saveDoc("candidates", prefill._hiredCandidateId, { stage: "HIRED", hiredEmployeeId: savedId }).catch(() => {});
      }
      ctx.closeModal();
      ctx.toast(isEdit ? "Worker updated & synced!" : (prefill?._hiredCandidateId ? "Candidate hired & added to Crew!" : "Worker registered & synced!"), "ok");
    } catch (err) {
      ctx.toast(`Could not save worker: ${err.message}`, "err");
      if (submitBtn) { submitBtn.disabled = false; submitBtn.textContent = isEdit ? "Save Changes" : "Register Worker"; }
    }
  };
}

export function renderSalarySheets(el, ctx, initialSheetType = "ACTUAL") {
  let sheetType = initialSheetType === "COMPLIANCE" ? "COMPLIANCE" : "ACTUAL";
  let rowFilter = "ALL";
  let search = "";
  const firms = ctx.firms();
  const effectiveFirmId = ctx.firmId === ALL_FIRMS_ID ? firms[0].id : ctx.firmId;
  const activeFirm = firms.find((f) => f.id === effectiveFirmId);
  const drafts = {};

  const draw = () => {
    const crew = ctx.state.employees
      .filter((e) => e.employmentStatus !== "INACTIVE" && e.firmId === effectiveFirmId && (ctx.site === ALL_SITES || String(e.siteLocation || "").toLowerCase() === ctx.site.toLowerCase()))
      .sort((a, b) => String(a.siteLocation || "").localeCompare(String(b.siteLocation || "")) || String(a.fullName || "").localeCompare(String(b.fullName || "")));
    const savedMap = Object.fromEntries(ctx.state.attendance_entries.filter((a) => a.monthYear === ctx.month).map((a) => [a.employeeId, a]));
    const cfg = ctx.state.deduction_configs.find((c) => c.firmId === effectiveFirmId && c.sheetType === sheetType) || defaultDeductionConfig(effectiveFirmId, sheetType);
    const cfgActual = ctx.state.deduction_configs.find((c) => c.firmId === effectiveFirmId && c.sheetType === "ACTUAL") || defaultDeductionConfig(effectiveFirmId, "ACTUAL");
    const cfgComp = ctx.state.deduction_configs.find((c) => c.firmId === effectiveFirmId && c.sheetType === "COMPLIANCE") || defaultDeductionConfig(effectiveFirmId, "COMPLIANCE");
    const advBal = advanceBalancesByEmployee(ctx.state.advances);
    const entryFor = (emp) => drafts[emp.id] || savedMap[emp.id] || {
      id: `${ctx.month}_${emp.id}`, firmId: emp.firmId, firmName: emp.firmName, siteLocation: emp.siteLocation,
      employeeId: emp.id, employeeName: emp.fullName, empCode: emp.empCode, monthYear: ctx.month,
      totalWorkingDays: 26, presentDays: 0, otDays: 0, otHours: 0, actualAdvance: 0, actualOtherDeduction: 0,
      complianceAdvance: 0, complianceOtherDeduction: 0, advanceCarryForward: 0
    };
    const breakupFor = (emp) => ctx.resolveComplianceBreakup ? ctx.resolveComplianceBreakup(emp) : null;
    const rowFor = (emp, att, st, cObj) => calculateRow(emp, att, cObj, st, ctx.month, advBal[emp.id] || 0, st === "COMPLIANCE" ? breakupFor(emp) : null);
    const rows = crew.map((emp) => rowFor(emp, entryFor(emp), sheetType, cfg));
    const actualNetTotal = crew.reduce((s, emp) => s + rowFor(emp, entryFor(emp), "ACTUAL", cfgActual).netPay, 0);
    const compNetTotal = crew.reduce((s, emp) => s + rowFor(emp, entryFor(emp), "COMPLIANCE", cfgComp).netPay, 0);
    const noRateCount = rows.filter((r) => r.dailyRate <= 0).length;
    const missingCount = rows.filter((r) => r.presentDays <= 0).length;
    const otCount = rows.filter((r) => r.otDays > 0 || r.otHours > 0).length;
    const advCount = rows.filter((r) => r.advanceDeduction > 0).length;
    const visible = rows.filter((r) => {
      if (rowFilter === "NO_RATE" && r.dailyRate > 0) return false;
      if (rowFilter === "MISSING" && r.presentDays > 0) return false;
      if (rowFilter === "OT" && r.otDays <= 0 && r.otHours <= 0) return false;
      if (rowFilter === "ADV" && r.advanceDeduction <= 0) return false;
      return matchesEmployeeQuery(r.employee, search);
    });
    const totGross = rows.reduce((a, r) => a + r.grossEarnings, 0);
    const totDed = rows.reduce((a, r) => a + r.totalDeductions, 0);
    const totNet = rows.reduce((a, r) => a + r.netPay, 0);

    el.innerHTML = `
      <div class="grid-2" style="margin-bottom:12px">
        <button type="button" class="card" data-st="ACTUAL" style="text-align:left;cursor:pointer;margin:0;border:2px solid ${sheetType === "ACTUAL" ? "var(--primary)" : "var(--border)"};background:${sheetType === "ACTUAL" ? "var(--primary-soft, var(--surface))" : "var(--surface)"}">
          <div class="row-between">
            <div>
              <div class="bold" style="font-size:15px">Actual Salary Sheet</div>
              <div class="small muted">Direct Payout • Actual Daily &amp; OT Rates</div>
            </div>
            <span class="pill ${sheetType === "ACTUAL" ? "info" : ""}">${sheetType === "ACTUAL" ? "ACTIVE" : "VIEW"}</span>
          </div>
          <div class="mono bold" id="sh-net-actual" style="font-size:20px;margin-top:6px;color:var(--primary)">${formatInr(actualNetTotal)}</div>
        </button>
        <button type="button" class="card" data-st="COMPLIANCE" style="text-align:left;cursor:pointer;margin:0;border:2px solid ${sheetType === "COMPLIANCE" ? "var(--primary)" : "var(--border)"};background:${sheetType === "COMPLIANCE" ? "var(--primary-soft, var(--surface))" : "var(--surface)"}">
          <div class="row-between">
            <div>
              <div class="bold" style="font-size:15px">Compliance Salary Sheet</div>
              <div class="small muted">PF / ESIC / Statutory • Compliance Daily &amp; OT Rates</div>
            </div>
            <span class="pill ${sheetType === "COMPLIANCE" ? "ok" : ""}">${sheetType === "COMPLIANCE" ? "ACTIVE" : "VIEW"}</span>
          </div>
          <div class="mono bold" id="sh-net-comp" style="font-size:20px;margin-top:6px">${formatInr(compNetTotal)}</div>
        </button>
      </div>
      <div class="card">
        <div class="row-between">
          <div class="row" style="flex-wrap:wrap;gap:6px">
            <span class="pill info">${esc(activeFirm?.companyName || "")}</span>
            <span class="pill ok">Rates carried forward automatically — enter Mandays &amp; OT Days only</span>
            <span class="small muted">Mandays &amp; OT sync across both sheets.</span>
          </div>
          <div class="row">
            <button type="button" class="btn btn-sm" id="sh-up-actual">Actual Rates</button>
            <button type="button" class="btn btn-sm" id="sh-up-comp">Comp. Rates</button>
            <button type="button" class="btn btn-sm" id="sh-export">Export Excel</button>
            <button type="button" class="btn btn-sm" id="sh-print">Print PDF</button>
            <button type="button" class="btn btn-sm" id="sh-bill-client">Bill Client</button>
            <button type="button" class="btn btn-sm" id="sh-save">Save Attendance</button>
            <button type="button" class="btn btn-primary btn-sm" id="sh-slips">Generate ${sheetType === "COMPLIANCE" ? "Compliance" : "Actual"} Slips</button>
          </div>
        </div>
        <div class="row-between" style="margin-top:10px;flex-wrap:wrap;gap:8px">
          <div class="row" style="flex-wrap:wrap;gap:8px">
            <input id="sh-search" class="input" value="${esc(search)}" placeholder="Search crew in sheet…" style="width:220px" />
            <select id="sh-row-filter" class="select-compact" aria-label="Sheet Row Filter">
              ${[["ALL", `All (${rows.length})`], ["NO_RATE", `No Rate (${noRateCount})`], ["MISSING", `Missing Days (${missingCount})`], ["OT", `Has OT (${otCount})`], ["ADV", `Has Advance (${advCount})`]]
                .map(([k, l]) => `<option value="${k}" ${rowFilter === k ? "selected" : ""}>${l}</option>`).join("")}
            </select>
          </div>
          <div class="mono small bold" id="sh-totals">Gross ${formatInr(totGross)} • Ded ${formatInr(totDed)} • Net <span style="color:var(--primary)">${formatInr(totNet)}</span></div>
        </div>
      </div>

      <div class="table-wrap">
        <table>
          <thead><tr><th>Worker</th><th>Site</th><th class="num">${sheetType === "COMPLIANCE" ? "Comp Rate/d" : "Manday Rate"}</th><th class="num">Mandays</th><th class="num">OT Days</th><th class="num">${sheetType === "COMPLIANCE" ? "Breakup / Gross" : "Wage + OT = Gross"}</th><th class="num">PF/ESI/PT/MLWF</th><th class="num">Advance</th><th class="num">Other</th><th class="num">Final Net</th></tr></thead>
          <tbody>
            ${visible.map((r) => {
              const bk = r.complianceBreakupEarned;
              const grossSub = sheetType === "COMPLIANCE" && bk
                ? `B ₹${fmtNum(bk.basic)} • DA ₹${fmtNum(bk.da)} • HRA ₹${fmtNum(bk.hra)} • Tea ₹${fmtNum(bk.teaCanteen)} • Conv ₹${fmtNum(bk.conveyance)} • Wash ₹${fmtNum(bk.washing)} • LWW ₹${fmtNum(bk.leaveWithWages)} • OT ₹${fmtNum(r.otPay)}`
                : `${fmtNum(r.presentDays)}d × ₹${fmtNum(r.dailyRate)} = ${formatInr(r.basicWages)} • OT ${fmtNum(r.otHours)}h × ₹${fmtNum(r.otRate)} = ${formatInr(r.otPay)}`;
              return `
              <tr data-eid="${esc(r.employee.id)}">
                <td><div class="bold">${esc(r.employee.fullName)}</div><div class="muted mono" style="font-size:11px">${esc(r.employee.empCode)}</div></td>
                <td class="small">${esc(r.employee.siteLocation)}</td>
                <td class="num" style="color:${r.dailyRate > 0 ? "inherit" : "var(--danger)"}">${r.dailyRate > 0 ? fmtNum(r.dailyRate) : "No rate"}</td>
                <td class="num"><input class="cell-input" data-fld="presentDays" type="number" step="0.5" min="0" max="31" value="${r.presentDays}" /></td>
                <td class="num"><input class="cell-input" data-fld="otDays" type="number" step="0.5" min="0" max="31" value="${fmtNum(r.otDays)}" /></td>
                <td class="num"><div data-cell="gross">${formatInr(r.grossEarnings)}</div><div class="muted" data-cell="gross-sub" style="font-size:10px;max-width:260px;margin-left:auto">${grossSub}</div></td>
                <td class="num" data-cell="stat">${formatInr(r.pfEmp + r.esicEmp + r.ptrc + r.mlwfEmp)}</td>
                <td class="num"><input class="cell-input" data-fld="${sheetType === "COMPLIANCE" ? "complianceAdvance" : "actualAdvance"}" type="number" min="0" value="${r.advanceDeduction}" /></td>
                <td class="num"><input class="cell-input" data-fld="${sheetType === "COMPLIANCE" ? "complianceOtherDeduction" : "actualOtherDeduction"}" type="number" min="0" value="${r.otherDeduction}" /></td>
                <td class="num bold" data-cell="net" style="color:var(--primary)">${formatInr(r.netPay)}</td>
              </tr>`;
            }).join("") || `<tr><td colspan="10" class="muted" style="text-align:center;padding:24px">No workers match this filter.</td></tr>`}
          </tbody>
        </table>
      </div>`;

    el.querySelectorAll("[data-st]").forEach((b) => b.onclick = () => { sheetType = b.dataset.st; draw(); });
    el.querySelector("#sh-row-filter").onchange = (e) => { rowFilter = e.target.value; draw(); };
    el.querySelector("#sh-up-actual").onclick = () => ctx.navigate("rates_actual");
    el.querySelector("#sh-up-comp").onclick = () => ctx.navigate("rates_compliance");
    el.querySelector("#sh-search").oninput = (e) => {
      const pos = e.target.selectionStart ?? e.target.value.length;
      search = e.target.value;
      draw();
      const s = el.querySelector("#sh-search");
      if (s) { s.focus(); s.setSelectionRange(pos, pos); }
    };
    const computeLiveRows = () => crew.map((emp) => rowFor(emp, entryFor(emp), sheetType, cfg));
    el.querySelectorAll("input.cell-input").forEach((inp) => {
      inp.oninput = () => {
        const tr = inp.closest("tr");
        const eid = tr.dataset.eid;
        const emp = crew.find((c) => c.id === eid);
        const cur = { ...entryFor(emp) };
        const val = Math.max(0, num(inp.value));
        const fld = inp.dataset.fld;
        cur[fld] = fld === "presentDays" || fld === "otDays" ? Math.min(31, val) : val;
        if (fld === "otDays") cur.otHours = Math.round(cur.otDays * num(cfg.hoursPerDay, 8) * 100) / 100;
        drafts[eid] = cur;
        const r = rowFor(emp, cur, sheetType, cfg);
        tr.querySelector('[data-cell="gross"]').textContent = formatInr(r.grossEarnings);
        const subEl = tr.querySelector('[data-cell="gross-sub"]');
        if (subEl) {
          const bk = r.complianceBreakupEarned;
          subEl.textContent = sheetType === "COMPLIANCE" && bk
            ? `B ₹${fmtNum(bk.basic)} • DA ₹${fmtNum(bk.da)} • HRA ₹${fmtNum(bk.hra)} • Tea ₹${fmtNum(bk.teaCanteen)} • Conv ₹${fmtNum(bk.conveyance)} • Wash ₹${fmtNum(bk.washing)} • LWW ₹${fmtNum(bk.leaveWithWages)} • OT ₹${fmtNum(r.otPay)}`
            : `${fmtNum(r.presentDays)}d × ₹${fmtNum(r.dailyRate)} = ${formatInr(r.basicWages)} • OT ${fmtNum(r.otHours)}h × ₹${fmtNum(r.otRate)} = ${formatInr(r.otPay)}`;
        }
        tr.querySelector('[data-cell="stat"]').textContent = formatInr(r.pfEmp + r.esicEmp + r.ptrc + r.mlwfEmp);
        tr.querySelector('[data-cell="net"]').textContent = formatInr(r.netPay);
        const live = computeLiveRows();
        const tg = live.reduce((a, x) => a + x.grossEarnings, 0);
        const td = live.reduce((a, x) => a + x.totalDeductions, 0);
        const tn = live.reduce((a, x) => a + x.netPay, 0);
        const totEl = el.querySelector("#sh-totals");
        if (totEl) totEl.innerHTML = `Gross ${formatInr(tg)} • Ded ${formatInr(td)} • Net <span style="color:var(--primary)">${formatInr(tn)}</span>`;
        const aNetEl = el.querySelector("#sh-net-actual");
        const cNetEl = el.querySelector("#sh-net-comp");
        if (aNetEl) aNetEl.textContent = formatInr(crew.reduce((s, x) => s + rowFor(x, entryFor(x), "ACTUAL", cfgActual).netPay, 0));
        if (cNetEl) cNetEl.textContent = formatInr(crew.reduce((s, x) => s + rowFor(x, entryFor(x), "COMPLIANCE", cfgComp).netPay, 0));
      };
    });
    const saveAll = async () => {
      const items = crew.map((emp) => ({ id: `${ctx.month}_${emp.id}`, data: entryFor(emp) }));
      if (!items.length) { ctx.toast("No active workers in this firm/site", "warn"); return false; }
      await ctx.batchSave("attendance_entries", items);
      ctx.toast(`Saved attendance for ${items.length} workers!`, "ok");
      return true;
    };
    el.querySelector("#sh-save").onclick = async () => {
      const btn = el.querySelector("#sh-save");
      if (btn) btn.disabled = true;
      try { await saveAll(); } catch (err) { ctx.toast(`Save failed: ${err.message}`, "err"); }
      finally { if (btn) btn.disabled = false; }
    };
    el.querySelector("#sh-slips").onclick = async () => {
      const btn = el.querySelector("#sh-slips");
      if (btn) btn.disabled = true;
      try {
        const live = computeLiveRows();
        const slipItems = live.filter((r) => r.presentDays > 0 || r.grossEarnings > 0).map((r) => {
          const slipId = `${ctx.month}_${sheetType}_${r.employee.id}`;
          const existingSlip = ctx.state.salary_slips.find((s) => s.id === slipId);
          const attEntry = ctx.state.attendance_entries.find((a) => a.monthYear === ctx.month && a.employeeId === r.employee.id);
          const isCompSlip = sheetType === "COMPLIANCE";
          const bk = isCompSlip ? r.complianceBreakupEarned : null;
          const slipRemarks = isCompSlip && bk
            ? appendBreakupTag(existingSlip?.remarks || "", bk)
            : stripBreakupTag(existingSlip?.remarks || "");
          return {
            id: slipId,
            data: {
              firmId: r.employee.firmId, firmName: r.employee.firmName, sheetType,
              employeeId: r.employee.id, employeeName: r.employee.fullName, empCode: r.employee.empCode || "",
              designation: r.employee.designation || "", siteLocation: r.employee.siteLocation || "",
              employeeMobile: r.employee.mobileNumber || "", aadhaarMasked: maskAadhaar(r.employee.aadhaarNumber),
              panNumber: r.employee.panNumber || "", bankSummary: r.employee.bankAccountNumber ? `${r.employee.bankName || "Bank"} ••${r.employee.bankAccountNumber.slice(-4)}` : "",
              monthYear: ctx.month, periodLabel: monthLabel(ctx.month),
              totalWorkingDays: num(attEntry?.totalWorkingDays, 26), daysPresent: r.presentDays, otDays: r.otDays, overtimeHours: r.otHours,
              dailyRateUsed: r.dailyRate,
              basicSalary: bk ? bk.basic : r.basicWages,
              hra: bk ? bk.hra : 0,
              conveyanceAllowance: bk ? bk.conveyance : 0,
              overtimePay: r.otPay,
              bonus: 0,
              otherEarnings: bk ? (bk.da + bk.teaCanteen + bk.washing + bk.leaveWithWages + r.pieceEarnings) : r.pieceEarnings,
              pfDeduction: r.pfEmp, esiDeduction: r.esicEmp, ptrcDeduction: r.ptrc, mlwfDeduction: r.mlwfEmp,
              employerPf: r.pfEr, employerEsic: r.esicEr, employerMlwf: r.mlwfEr,
              advanceDeduction: r.advanceDeduction, carryForwardAdvance: r.carryForward,
              otherDeductions: r.otherDeduction, grossEarnings: r.grossEarnings,
              totalDeductions: r.totalDeductions, netPay: r.netPay,
              paymentStatus: existingSlip?.paymentStatus || "PENDING",
              paymentMode: existingSlip?.paymentMode || "Bank Transfer",
              paymentDate: existingSlip?.paymentDate || "",
              languageCode: existingSlip?.languageCode || "en",
              remarks: slipRemarks
            }
          };
        });
        if (!slipItems.length) {
          ctx.toast("Enter Present Days (>0) for at least one worker before generating slips.", "err");
          return;
        }
        await saveAll();
        await ctx.batchSave("salary_slips", slipItems);
        ctx.toast(`Generated ${slipItems.length} ${sheetType} salary slips!`, "ok");
      } catch (err) {
        ctx.toast(`Slip generation failed: ${err.message}`, "err");
      } finally {
        if (btn) btn.disabled = false;
      }
    };
    el.querySelector("#sh-export").onclick = () => {
      if (sheetType === "COMPLIANCE") {
        exportXlsx(`SalarySheet_Compliance_${ctx.site}_${ctx.month}.xlsx`, "Compliance Sheet", [
          ["Code", "Name", "Site", "UAN", "ESI No.", "Present Days", "BASIC", "DA", "HRA", "Tea/Canteen", "Conveyance", "Washing", "Leave w/ Wages", "OT Days", "OT Hours", "OT Pay", "Gross Total", "PF", "ESIC", "PT", "MLWF", "Advance", "Other Ded", "Total Ded", "Final Net Payment", "Bank / Account"],
          ...rows.map((r) => {
            const bk = r.complianceBreakupEarned || { basic: r.basicWages, da: 0, hra: 0, teaCanteen: 0, conveyance: 0, washing: 0, leaveWithWages: 0 };
            const bankStr = [r.employee.bankName, r.employee.bankAccountNumber, r.employee.ifscCode].filter(Boolean).join(" / ");
            return [r.employee.empCode, r.employee.fullName, r.employee.siteLocation, r.employee.uanNumber || "", r.employee.esiNumber || "", r.presentDays, bk.basic, bk.da, bk.hra, bk.teaCanteen, bk.conveyance, bk.washing, bk.leaveWithWages, r.otDays, r.otHours, r.otPay, r.grossEarnings, r.pfEmp, r.esicEmp, r.ptrc, r.mlwfEmp, r.advanceDeduction, r.otherDeduction, r.totalDeductions, r.netPay, bankStr];
          })
        ]);
      } else {
        exportXlsx(`SalarySheet_Actual_${ctx.site}_${ctx.month}.xlsx`, "Actual Sheet", [
          ["Code", "Name", "Site", "Mandays", "Manday Rate", "Manday Wage", "OT Days", "OT Hours", "OT Rate/Hr", "OT Pay", "Gross Total", "PF", "ESIC", "PT", "MLWF", "Advance", "Other Ded", "Total Ded", "Final Net Salary", "Bank Name", "Account No.", "IFSC Code"],
          ...rows.map((r) => [r.employee.empCode, r.employee.fullName, r.employee.siteLocation, r.presentDays, r.dailyRate, r.basicWages, r.otDays, r.otHours, r.otRate, r.otPay, r.grossEarnings, r.pfEmp, r.esicEmp, r.ptrc, r.mlwfEmp, r.advanceDeduction, r.otherDeduction, r.totalDeductions, r.netPay, r.employee.bankName || "", r.employee.bankAccountNumber || "", r.employee.ifscCode || ""])
        ]);
      }
    };
    el.querySelector("#sh-print").onclick = () => {
      if (sheetType === "COMPLIANCE") {
        ctx.printHtml(`
          <div class="print-sheet">
            <h2>${esc(activeFirm?.companyName || "")} — Compliance Salary Sheet (${esc(ctx.site)} • ${esc(monthLabel(ctx.month))})</h2>
            <table style="width:100%;border-collapse:collapse;font-size:10px">
              <thead><tr><th>Code</th><th>Name</th><th>Days</th><th>BASIC</th><th>DA</th><th>HRA</th><th>Tea</th><th>Conv</th><th>Wash</th><th>LWW</th><th>OT Pay</th><th>Gross</th><th>PF</th><th>ESIC</th><th>PT</th><th>MLWF</th><th>Adv</th><th>Other</th><th>Tot Ded</th><th>Net Pay</th></tr></thead>
              <tbody>${rows.map((r) => {
                const bk = r.complianceBreakupEarned || { basic: r.basicWages, da: 0, hra: 0, teaCanteen: 0, conveyance: 0, washing: 0, leaveWithWages: 0 };
                return `<tr><td>${esc(r.employee.empCode)}</td><td>${esc(r.employee.fullName)}</td><td>${r.presentDays}</td><td>${fmtNum(bk.basic)}</td><td>${fmtNum(bk.da)}</td><td>${fmtNum(bk.hra)}</td><td>${fmtNum(bk.teaCanteen)}</td><td>${fmtNum(bk.conveyance)}</td><td>${fmtNum(bk.washing)}</td><td>${fmtNum(bk.leaveWithWages)}</td><td>${fmtNum(r.otPay)}</td><td>${fmtNum(r.grossEarnings)}</td><td>${r.pfEmp}</td><td>${r.esicEmp}</td><td>${r.ptrc}</td><td>${r.mlwfEmp}</td><td>${fmtNum(r.advanceDeduction)}</td><td>${fmtNum(r.otherDeduction)}</td><td>${fmtNum(r.totalDeductions)}</td><td><b>${formatInr(r.netPay)}</b></td></tr>`;
              }).join("")}</tbody>
            </table>
            <p style="text-align:right;font-weight:bold;margin-top:10px">Total Net Payable: ${formatInr(totNet)}</p>
          </div>`);
      } else {
        ctx.printHtml(`
          <div class="print-sheet">
            <h2>${esc(activeFirm?.companyName || "")} — Actual Salary Sheet (${esc(ctx.site)} • ${esc(monthLabel(ctx.month))})</h2>
            <table style="width:100%;border-collapse:collapse;font-size:11px">
              <thead><tr><th>Code</th><th>Name</th><th>Site</th><th>Mandays</th><th>Rate</th><th>Manday Wage</th><th>OT Days/Hrs</th><th>OT Rate</th><th>OT Pay</th><th>Gross</th><th>PF</th><th>ESIC</th><th>PT</th><th>MLWF</th><th>Adv</th><th>Other</th><th>Tot Ded</th><th>Net Salary</th></tr></thead>
              <tbody>${rows.map((r) => `<tr><td>${esc(r.employee.empCode)}</td><td>${esc(r.employee.fullName)}</td><td>${esc(r.employee.siteLocation)}</td><td>${r.presentDays}</td><td>${fmtNum(r.dailyRate)}</td><td>${fmtNum(r.basicWages)}</td><td>${fmtNum(r.otDays)}d / ${fmtNum(r.otHours)}h</td><td>${fmtNum(r.otRate)}</td><td>${fmtNum(r.otPay)}</td><td>${fmtNum(r.grossEarnings)}</td><td>${r.pfEmp}</td><td>${r.esicEmp}</td><td>${r.ptrc}</td><td>${r.mlwfEmp}</td><td>${fmtNum(r.advanceDeduction)}</td><td>${fmtNum(r.otherDeduction)}</td><td>${fmtNum(r.totalDeductions)}</td><td><b>${formatInr(r.netPay)}</b></td></tr>`).join("")}</tbody>
            </table>
            <p style="text-align:right;font-weight:bold;margin-top:10px">Total Net Payable: ${formatInr(totNet)}</p>
          </div>`);
      }
    };
    el.querySelector("#sh-bill-client")?.addEventListener("click", () => {
      const worked = rows.filter((r) => r.presentDays > 0 || r.grossEarnings > 0);
      if (!worked.length) {
        ctx.toast("Enter attendance days (>0) for at least one worker first.", "warn");
        return;
      }
      const wagesTotal = worked.reduce((a, r) => a + r.grossEarnings, 0);
      const statutoryTotal = worked.reduce((a, r) => a + r.pfEr + r.esicEr + r.mlwfEr, 0);
      const totalMandays = worked.reduce((a, r) => a + r.presentDays, 0);
      const gst = ctx.getGstState?.() || { settings: {}, parties: [] };
      const fs = getFirmSettings(gst.settings, activeFirm?.id || "", activeFirm?.gstNumber || "");
      const siteName = ctx.site === ALL_SITES ? (worked[0]?.employee?.siteLocation || "Contract Site") : ctx.site;
      const clientParty = (gst.parties || []).find((p) => (!p.firmId || p.firmId === effectiveFirmId) && String(p.name || "").toLowerCase().includes(siteName.toLowerCase())) || null;
      const draft = buildTaxInvoiceFromSalarySheet({
        firm: activeFirm,
        firmSettings: fs,
        site: siteName,
        monthKey: ctx.month,
        workerCount: worked.length,
        totalMandays,
        wagesTotal,
        statutoryTotal,
        serviceChargePct: 0,
        gstRatePct: 18,
        clientParty,
        todayIso: todayIso(),
        isCompliance: sheetType === "COMPLIANCE"
      });
      ctx.openInvoiceDraft?.(draft);
    });
  };
  draw();
}

export function renderSlips(el, ctx) {
  let search = "";
  let statusFilter = "ALL";
  let sheetFilter = "ALL";
  const selected = new Set();
  const draw = () => {
    const slips = ctx.state.salary_slips
      .filter((s) => s.monthYear === ctx.month && inScope(ctx, s))
      .filter((s) => statusFilter === "ALL" || s.paymentStatus === statusFilter)
      .filter((s) => sheetFilter === "ALL" || (s.sheetType || "ACTUAL") === sheetFilter)
      .filter((s) => !search.trim() || [s.employeeName, s.empCode, s.siteLocation, s.firmName].some((v) => String(v || "").toLowerCase().includes(search.trim().toLowerCase())))
      .sort((a, b) => String(a.employeeName || "").localeCompare(String(b.employeeName || "")));
    const paidSum = slips.filter((s) => s.paymentStatus === "PAID").reduce((a, s) => a + num(s.netPay), 0);
    const pendSum = slips.filter((s) => s.paymentStatus !== "PAID").reduce((a, s) => a + num(s.netPay), 0);

    el.innerHTML = `
      <div class="card">
        <div class="row-between" style="flex-wrap:wrap;gap:8px">
          <div class="row" style="flex-wrap:wrap;gap:8px">
            <input id="sl-search" class="input" value="${esc(search)}" placeholder="Search slips…" style="width:220px" />
            <select id="sl-sheet-filter" class="select-compact" aria-label="Sheet Type Filter">
              ${[["ALL", "All Sheets"], ["ACTUAL", "Actual"], ["COMPLIANCE", "Compliance"]].map(([k, l]) => `<option value="${k}" ${sheetFilter === k ? "selected" : ""}>${l}</option>`).join("")}
            </select>
            <select id="sl-status-filter" class="select-compact" aria-label="Payment Status Filter">
              ${[["ALL", "All Status"], ["PENDING", "Pending"], ["PAID", "Paid"]].map(([k, l]) => `<option value="${k}" ${statusFilter === k ? "selected" : ""}>${l}</option>`).join("")}
            </select>
          </div>
          <div class="row">
            <span class="pill ok">Paid ${formatInr(paidSum)}</span>
            <span class="pill warn">Pending ${formatInr(pendSum)}</span>
            ${selected.size ? `<button class="btn btn-success btn-sm" id="sl-mark-paid">Mark Paid (${selected.size})</button>` : ""}
            <button class="btn btn-primary btn-sm" id="sl-print-all">Print Visible (${slips.length})</button>
          </div>
        </div>
      </div>
      <div class="table-wrap">
        <table>
          <thead><tr><th><input type="checkbox" id="sl-all" /></th><th>Worker</th><th>Type</th><th>Site</th><th class="num">Days</th><th class="num">Gross</th><th class="num">Ded</th><th class="num">Net Pay</th><th>Status</th><th></th></tr></thead>
          <tbody>
            ${slips.map((s) => `
              <tr>
                <td><input type="checkbox" data-chk="${esc(s.id)}" ${selected.has(s.id) ? "checked" : ""} /></td>
                <td><div class="bold">${esc(s.employeeName)}</div><div class="muted mono" style="font-size:11px">${esc(s.empCode)}</div></td>
                <td><span class="pill ${s.sheetType === "COMPLIANCE" ? "ok" : "info"}">${esc(s.sheetType)}</span></td>
                <td class="small">${esc(s.siteLocation)}</td>
                <td class="num">${fmtNum(s.daysPresent)}</td>
                <td class="num">${formatInr(s.grossEarnings)}</td>
                <td class="num">${formatInr(s.totalDeductions)}</td>
                <td class="num bold">${formatInr(s.netPay)}</td>
                <td><span class="pill ${s.paymentStatus === "PAID" ? "ok" : "warn"}">${esc(s.paymentStatus)}</span></td>
                <td class="num row" style="justify-content:flex-end;flex-wrap:nowrap">
                  <button class="btn btn-sm" data-print="${esc(s.id)}">PDF</button>
                  <button class="btn btn-sm" data-toggle="${esc(s.id)}">${s.paymentStatus === "PAID" ? "Unpay" : "Pay"}</button>
                  <button class="btn btn-sm btn-danger" data-del="${esc(s.id)}">Del</button>
                </td>
              </tr>`).join("") || `<tr><td colspan="10" class="muted" style="text-align:center;padding:24px">No salary slips for ${esc(monthLabel(ctx.month))}. Generate them from Salary Sheets!</td></tr>`}
          </tbody>
        </table>
      </div>`;

    el.querySelector("#sl-search").oninput = (e) => {
      const pos = e.target.selectionStart ?? e.target.value.length;
      search = e.target.value;
      draw();
      const s = el.querySelector("#sl-search");
      if (s) { s.focus(); s.setSelectionRange(pos, pos); }
    };
    el.querySelector("#sl-sheet-filter").onchange = (e) => { sheetFilter = e.target.value; draw(); };
    el.querySelector("#sl-status-filter").onchange = (e) => { statusFilter = e.target.value; draw(); };
    el.querySelectorAll("[data-chk]").forEach((c) => c.onchange = () => { c.checked ? selected.add(c.dataset.chk) : selected.delete(c.dataset.chk); draw(); });
    const allBox = el.querySelector("#sl-all");
    if (allBox) allBox.onchange = () => { slips.forEach((s) => allBox.checked ? selected.add(s.id) : selected.delete(s.id)); draw(); };
    const mp = el.querySelector("#sl-mark-paid");
    if (mp) mp.onclick = async () => {
      mp.disabled = true;
      try {
        const items = [...selected].map((id) => ({ id, data: { paymentStatus: "PAID", paymentDate: todayIso() } }));
        await ctx.batchSave("salary_slips", items);
        selected.clear();
        ctx.toast(`Marked ${items.length} slips as PAID!`, "ok");
      } catch (err) {
        ctx.toast(`Update failed: ${err.message}`, "err");
      } finally {
        mp.disabled = false;
      }
    };
    el.querySelectorAll("[data-toggle]").forEach((b) => b.onclick = async () => {
      const s = slips.find((x) => x.id === b.dataset.toggle);
      if (!s) return;
      b.disabled = true;
      try {
        await ctx.saveDoc("salary_slips", s.id, { paymentStatus: s.paymentStatus === "PAID" ? "PENDING" : "PAID", paymentDate: s.paymentStatus === "PAID" ? "" : todayIso() });
        ctx.toast("Slip status updated", "ok");
      } catch (err) {
        ctx.toast(`Update failed: ${err.message}`, "err");
      } finally {
        b.disabled = false;
      }
    });
    el.querySelectorAll("[data-del]").forEach((b) => b.onclick = async () => {
      const s = slips.find((x) => x.id === b.dataset.del);
      if (!s) return;
      const ok = await ctx.confirm({
        title: "Delete Salary Slip?",
        message: `Delete ${s.sheetType || "ACTUAL"} salary slip for ${s.employeeName}?`,
        confirmLabel: "Delete Slip",
        danger: true
      });
      if (!ok) return;
      b.disabled = true;
      try {
        const { id: _id, userId: _u, createdAt: _c, updatedAt: _up, ...rest } = s;
        await ctx.deleteDoc("salary_slips", s.id);
        selected.delete(s.id);
        if (ctx.toastUndo) {
          ctx.toastUndo("Slip deleted", async () => {
            await ctx.saveDoc("salary_slips", s.id, rest);
            ctx.toast("Salary slip restored", "ok");
          });
        } else {
          ctx.toast("Slip deleted", "ok");
        }
      } catch (err) {
        ctx.toast(`Delete failed: ${err.message}`, "err");
        b.disabled = false;
      }
    });
    const slipHtml = (s) => {
      const isComp = (s.sheetType || "ACTUAL") === "COMPLIANCE";
      const emp = ctx.state.employees.find((e) => e.id === s.employeeId);
      const fallbackBk = isComp && emp && ctx.resolveComplianceBreakup ? ctx.resolveComplianceBreakup(emp) : null;
      const earnRows = [];
      if (isComp) {
        const bk = resolveComplianceBreakupForSlip(s, fallbackBk);
        earnRows.push(["BASIC", bk.basic]);
        earnRows.push(["DA", bk.da]);
        earnRows.push(["HRA", bk.hra]);
        earnRows.push(["Tea / Canteen Allowance", bk.teaCanteen]);
        earnRows.push(["Conveyance", bk.conveyance]);
        earnRows.push(["Washing Allowance", bk.washing]);
        earnRows.push(["Leave With Wages", bk.leaveWithWages]);
        if (num(s.overtimePay) > 0) earnRows.push([`Overtime (${fmtNum(s.overtimeHours)}h / ${fmtNum(s.otDays)}d)`, s.overtimePay]);
        if (num(s.bonus) > 0) earnRows.push(["Bonus", s.bonus]);
      } else {
        earnRows.push([`Mandays (${fmtNum(s.daysPresent)}d × ${formatInr(s.dailyRateUsed)})`, s.basicSalary]);
        earnRows.push([`Overtime (${fmtNum(s.overtimeHours)}h / ${fmtNum(s.otDays)}d)`, s.overtimePay]);
        if (num(s.bonus) > 0) earnRows.push(["Bonus", s.bonus]);
        if (num(s.otherEarnings) > 0) earnRows.push(["Piece / Other", s.otherEarnings]);
      }
      const dedRows = [
        ["PF (Employee)", s.pfDeduction],
        ["ESIC (Employee)", s.esiDeduction],
        ["PT (PTRC)", s.ptrcDeduction],
        ["MLWF", s.mlwfDeduction],
        ["Advance Deduction", s.advanceDeduction],
        ["Other Deduction", s.otherDeductions]
      ];
      const maxLen = Math.max(earnRows.length, dedRows.length);
      const cleanRem = stripBreakupTag(s.remarks);
      const bodyRows = Array.from({ length: maxLen }, (_, i) => {
        const er = earnRows[i] || ["", null];
        const dr = dedRows[i] || ["", null];
        return `<tr>
          <td>${esc(er[0])}</td><td style="text-align:right">${er[1] !== null ? formatInr(er[1]) : ""}</td>
          <td>${esc(dr[0])}</td><td style="text-align:right">${dr[1] !== null ? formatInr(dr[1]) : ""}</td>
        </tr>`;
      }).join("");
      return `<div class="print-sheet">
        <div style="display:flex;justify-content:space-between;border-bottom:2px solid #142b47;padding-bottom:8px;margin-bottom:10px">
          <div><h2 style="margin:0">${esc(s.firmName)}</h2><div>${isComp ? "Compliance Salary Slip" : "Actual Salary Slip"} — ${esc(s.periodLabel)}</div></div>
          <div style="text-align:right"><b>${esc(s.employeeName)}</b><br/>Code: ${esc(s.empCode)} • Site: ${esc(s.siteLocation)} • Days: ${fmtNum(s.daysPresent)}</div>
        </div>
        <table style="width:100%;border-collapse:collapse;margin-bottom:10px">
          <tr><th style="text-align:left">Earnings</th><th style="text-align:right">Amount</th><th style="text-align:left">Deductions</th><th style="text-align:right">Amount</th></tr>
          ${bodyRows}
          <tr><th>Gross Earnings</th><th style="text-align:right">${formatInr(s.grossEarnings)}</th><th>Total Deductions</th><th style="text-align:right">${formatInr(s.totalDeductions)}</th></tr>
        </table>
        <div style="font-size:16px;font-weight:bold;text-align:right">Final Net ${isComp ? "Payment" : "Salary"}: ${formatInr(s.netPay)} (${esc(s.paymentStatus)})</div>
        ${cleanRem ? `<div style="margin-top:8px;font-size:11px;color:#475569"><b>Remarks:</b> ${esc(cleanRem)}</div>` : ""}
      </div>`;
    };
    el.querySelectorAll("[data-print]").forEach((b) => b.onclick = () => {
      const s = slips.find((x) => x.id === b.dataset.print);
      ctx.printHtml(slipHtml(s));
    });
    el.querySelector("#sl-print-all").onclick = () => { if (slips.length) ctx.printHtml(slips.map(slipHtml).join("")); };
  };
  draw();
}
