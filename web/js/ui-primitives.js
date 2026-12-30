// CrewBook v4.3 Flagship UI Primitives (Desktop Web Companion)
// Zero-dependency Promise-based dialogs, Undo toast queue, and crash-safe error boundary.

const escapeHtml = (s) =>
  String(s ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");

let activeDialogCleanup = null;

export const isDialogOpen = () => {
  const root = document.querySelector("#dialog-root");
  return Boolean(root && !root.classList.contains("hidden"));
};

export const closeTopDialog = (result = false) => {
  if (activeDialogCleanup) {
    const fn = activeDialogCleanup;
    activeDialogCleanup = null;
    fn(result);
    return true;
  }
  return false;
};

const ensureDialogRoot = () => {
  let root = document.querySelector("#dialog-root");
  if (!root) {
    root = document.createElement("div");
    root.id = "dialog-root";
    root.className = "dialog-backdrop hidden";
    root.setAttribute("role", "alertdialog");
    root.setAttribute("aria-modal", "true");
    root.innerHTML = `<div id="dialog-panel" class="dialog-panel"></div>`;
    document.body.appendChild(root);
  }
  return root;
};

/**
 * Flagship in-app confirmation modal. Safely stacks above any open editor modal
 * without discarding form state. Returns Promise<boolean>.
 */
export const showConfirmDialog = ({
  title = "Confirm action",
  message = "Are you sure you want to continue?",
  detail = "",
  confirmLabel = "Confirm",
  cancelLabel = "Cancel",
  danger = false
} = {}) => {
  if (activeDialogCleanup) closeTopDialog(false);
  const root = ensureDialogRoot();
  const panel = root.querySelector("#dialog-panel");
  const prevFocus = document.activeElement;

  return new Promise((resolve) => {
    let settled = false;
    let downOnBackdrop = false;

    const finish = (value) => {
      if (settled) return;
      settled = true;
      activeDialogCleanup = null;
      root.classList.add("hidden");
      panel.innerHTML = "";
      root.onmousedown = null;
      root.onclick = null;
      if (prevFocus && typeof prevFocus.focus === "function") {
        try { prevFocus.focus(); } catch { /* ignore */ }
      }
      resolve(Boolean(value));
    };

    activeDialogCleanup = () => finish(false);

    panel.innerHTML = `
      <div class="dialog-header">
        <div class="dialog-icon ${danger ? "danger" : "primary"}" aria-hidden="true">
          ${danger
            ? `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round"><path d="M10.3 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.7 3.86a2 2 0 0 0-3.4 0z"/><path d="M12 9v4M12 17h.01"/></svg>`
            : `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9"/><path d="M12 8v4M12 16h.01"/></svg>`}
        </div>
        <div class="dialog-copy">
          <h3 class="dialog-title">${escapeHtml(title)}</h3>
          <p class="dialog-message">${escapeHtml(message)}</p>
          ${detail ? `<div class="dialog-detail">${escapeHtml(detail)}</div>` : ""}
        </div>
      </div>
      <div class="dialog-actions">
        <button type="button" class="btn" id="dlg-cancel">${escapeHtml(cancelLabel)}</button>
        <button type="button" class="btn ${danger ? "btn-danger-solid" : "btn-primary"}" id="dlg-confirm">${escapeHtml(confirmLabel)}</button>
      </div>
    `;

    root.classList.remove("hidden");
    root.onmousedown = (e) => { downOnBackdrop = e.target === root; };
    root.onclick = (e) => { if (downOnBackdrop && e.target === root) finish(false); };
    panel.querySelector("#dlg-cancel").onclick = () => finish(false);
    panel.querySelector("#dlg-confirm").onclick = () => finish(true);

    requestAnimationFrame(() => {
      const target = danger ? panel.querySelector("#dlg-cancel") : panel.querySelector("#dlg-confirm");
      target?.focus();
    });
  });
};

/**
 * Flagship in-app text prompt modal replacing window.prompt().
 * Returns trimmed string value, or null when cancelled.
 */
export const showPromptDialog = ({
  title = "Enter value",
  label = "",
  placeholder = "",
  defaultValue = "",
  helper = "",
  confirmLabel = "Save",
  cancelLabel = "Cancel",
  validate = null
} = {}) => {
  if (activeDialogCleanup) closeTopDialog(null);
  const root = ensureDialogRoot();
  const panel = root.querySelector("#dialog-panel");
  const prevFocus = document.activeElement;

  return new Promise((resolve) => {
    let settled = false;
    let downOnBackdrop = false;

    const finish = (value) => {
      if (settled) return;
      settled = true;
      activeDialogCleanup = null;
      root.classList.add("hidden");
      panel.innerHTML = "";
      root.onmousedown = null;
      root.onclick = null;
      if (prevFocus && typeof prevFocus.focus === "function") {
        try { prevFocus.focus(); } catch { /* ignore */ }
      }
      resolve(value);
    };

    activeDialogCleanup = () => finish(null);

    panel.innerHTML = `
      <form id="dlg-prompt-form" class="col" style="gap:14px">
        <div>
          <h3 class="dialog-title">${escapeHtml(title)}</h3>
          ${helper ? `<p class="dialog-message" style="margin-top:4px">${escapeHtml(helper)}</p>` : ""}
        </div>
        <label class="col" style="gap:6px">
          ${label ? `<span class="small bold">${escapeHtml(label)}</span>` : ""}
          <input id="dlg-prompt-input" class="input" type="text" placeholder="${escapeHtml(placeholder)}" value="${escapeHtml(defaultValue)}" autocomplete="off" />
          <span id="dlg-prompt-err" class="small" style="color:var(--danger);display:none"></span>
        </label>
        <div class="dialog-actions">
          <button type="button" class="btn" id="dlg-cancel">${escapeHtml(cancelLabel)}</button>
          <button type="submit" class="btn btn-primary" id="dlg-submit">${escapeHtml(confirmLabel)}</button>
        </div>
      </form>
    `;

    const input = panel.querySelector("#dlg-prompt-input");
    const errEl = panel.querySelector("#dlg-prompt-err");

    root.classList.remove("hidden");
    root.onmousedown = (e) => { downOnBackdrop = e.target === root; };
    root.onclick = (e) => { if (downOnBackdrop && e.target === root) finish(null); };
    panel.querySelector("#dlg-cancel").onclick = () => finish(null);

    panel.querySelector("#dlg-prompt-form").onsubmit = (e) => {
      e.preventDefault();
      const val = String(input.value || "").trim();
      if (typeof validate === "function") {
        const err = validate(val);
        if (err) {
          errEl.textContent = err;
          errEl.style.display = "block";
          input.focus();
          return;
        }
      }
      if (!val) {
        errEl.textContent = "Please enter a value.";
        errEl.style.display = "block";
        input.focus();
        return;
      }
      finish(val);
    };

    requestAnimationFrame(() => {
      input?.focus();
      input?.select();
    });
  });
};

/**
 * Enhanced toast notification with optional Undo action & shrinking progress bar.
 * Timer pauses smoothly while hovered so users never miss the Undo window.
 */
export const showToast = (msg, kind = "", opts = {}) => {
  const root = document.querySelector("#toast-root");
  if (!root) return () => {};
  const { actionLabel = "", onAction = null, durationMs = onAction ? 6000 : 3400 } = opts || {};

  // Replace previous undo toast to prevent confusing stacked Undo bars
  if (onAction) {
    root.querySelectorAll(".toast-undo").forEach((el) => el.remove());
  }

  const div = document.createElement("div");
  div.className = `toast ${kind} ${onAction ? "toast-undo" : ""}`.trim();
  const msgSpan = document.createElement("span");
  msgSpan.className = "toast-msg";
  msgSpan.textContent = String(msg ?? "");
  div.appendChild(msgSpan);

  let timerId = null;
  let remaining = durationMs;
  let startedAt = Date.now();
  let removed = false;

  const dismiss = () => {
    if (removed) return;
    removed = true;
    if (timerId) clearTimeout(timerId);
    div.classList.add("toast-out");
    setTimeout(() => div.remove(), 180);
  };

  let progressBar = null;
  if (onAction && actionLabel) {
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "toast-action";
    btn.textContent = actionLabel;
    btn.onclick = async () => {
      btn.disabled = true;
      dismiss();
      try {
        await onAction();
      } catch (err) {
        showToast(`Undo failed: ${err?.message || err}`, "err");
      }
    };
    div.appendChild(btn);

    progressBar = document.createElement("div");
    progressBar.className = "toast-progress";
    progressBar.style.animationDuration = `${durationMs}ms`;
    div.appendChild(progressBar);
  }

  const startTimer = () => {
    startedAt = Date.now();
    if (progressBar) progressBar.style.animationPlayState = "running";
    timerId = setTimeout(dismiss, remaining);
  };

  const pauseTimer = () => {
    if (timerId) clearTimeout(timerId);
    remaining = Math.max(400, remaining - (Date.now() - startedAt));
    if (progressBar) progressBar.style.animationPlayState = "paused";
  };

  div.addEventListener("mouseenter", pauseTimer);
  div.addEventListener("mouseleave", startTimer);

  root.appendChild(div);
  startTimer();
  return dismiss;
};

/**
 * Friendly inline recovery UI when a module throws during render.
 */
export const renderErrorCard = (container, title, error, { onRetry, onHome } = {}) => {
  if (!container) return;
  const msg = String(error?.message || error || "Unexpected error");
  container.innerHTML = `
    <div class="error-boundary-card">
      <div class="dialog-icon danger" style="width:44px;height:44px" aria-hidden="true">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M10.3 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.7 3.86a2 2 0 0 0-3.4 0z"/><path d="M12 9v4M12 17h.01"/></svg>
      </div>
      <div>
        <h3 style="margin:0 0 4px">${escapeHtml(title || "Something went wrong")}</h3>
        <p class="small muted" style="margin:0 0 10px">CrewBook prevented a blank screen so your data stays safe. Try reloading this view or returning Home.</p>
        <div class="error-boundary-detail mono">${escapeHtml(msg)}</div>
      </div>
      <div class="row" style="gap:8px;flex-wrap:wrap">
        <button type="button" class="btn btn-primary" id="eb-retry">Reload View</button>
        <button type="button" class="btn" id="eb-home">Go to Home</button>
      </div>
    </div>
  `;
  container.querySelector("#eb-retry")?.addEventListener("click", () => onRetry?.());
  container.querySelector("#eb-home")?.addEventListener("click", () => onHome?.());
};

/**
 * Global runtime error guard preventing silent failures or blank pages.
 */
export const installGlobalErrorBoundary = ({ onError } = {}) => {
  const isIgnorable = (msg) => {
    const s = String(msg || "");
    return (
      !s ||
      s.includes("ResizeObserver loop") ||
      s.includes("Script error.") ||
      s.includes("Non-Error promise rejection")
    );
  };

  window.addEventListener("error", (ev) => {
    if (isIgnorable(ev?.message)) return;
    console.error("[CrewBook Global Error]", ev.error || ev.message);
    onError?.(ev.error || new Error(ev.message));
  });

  window.addEventListener("unhandledrejection", (ev) => {
    const reason = ev?.reason;
    const msg = String(reason?.message || reason || "");
    if (isIgnorable(msg)) return;
    console.error("[CrewBook Unhandled Promise]", reason);
    onError?.(reason instanceof Error ? reason : new Error(msg));
  });
};
