package com.example.util

data class AppReleaseNote(
    val versionName: String,
    val versionCode: Int,
    val date: String,
    val changes: List<String>
)

object AppChangelog {
    val history: List<AppReleaseNote> = listOf(
        AppReleaseNote(
            versionName = "5.6",
            versionCode = 42,
            date = "02 Jan 2027",
            changes = listOf(
                "Auto-Sync Parties & Services from Invoices: Existing and newly saved invoices automatically populate missing Parties and Service/Item catalog entries per firm with zero duplicates (plus 1-tap Sync from Invoices on both Android and Desktop).",
                "24th–23rd Service Cycle & System-Sound Reminders: Removed TDS deposit (auto-deducted by clients) and aligned the monthly calendar & Android high-priority sound alarms to 23rd cycle close, 1st & 3rd PF/ESIC consultant + CA GSTR-1 handoffs, 5th client payment follow-up, 7th salary payout, 11th GSTR-1, 15th EPF/ESIC, and 20th GSTR-3B.",
                "Daily Business Tasks & Billing UI Fixes: Added a synced Tasks & Sound Alerts hub (with Test Sound alert, Today/Upcoming/Done, repeating tasks, and smart alerts), fixed the Billing Hub hero gradient contrast behind 'Paid', and prevented clipping on empty-state buttons."
            )
        ),
        AppReleaseNote(
            versionName = "5.5",
            versionCode = 41,
            date = "02 Jan 2027",
            changes = listOf(
                "Future-Proof GST & Statutory Rule Engine: Editable GST 2.0 slabs (0/5/18/40%, optional legacy 12%/28%, custom rates), configurable E-Way Bill threshold (₹50,000 default) & TDS Sec 194C rates (1%/2%), plus 1-tap state presets (MH, KA, GJ, TN, WB) and live What-If & 50% Wage Code preview — historical invoices and closed payroll remain locked.",
                "Consolidated 3-Firm Group P&L & Cash View: When viewing All Firms, see a read-only rollup across your Trading and Service Provider firms with billed FY, collections, overdue health dots, statutory liability, low-stock alerts, and 1-tap firm switching.",
                "1-Click CA Pack & Monthly Owner Calendar: Export GSTR-1 outward register + GSTR-3B & Purchase ITC reconciliation + EPF/ESIC/PT/MLWF totals in one CSV, and track India's statutory due dates (7th TDS, 11th GSTR-1, 15th EPF/ESIC, 20th GSTR-3B) with live countdowns."
            )
        ),
        AppReleaseNote(
            versionName = "5.4",
            versionCode = 40,
            date = "02 Jan 2027",
            changes = listOf(
                "1-Tap Billing Bridges & Repeat Invoices: Convert any Salary Sheet (Bill Client), Client RA Bill (Tax Invoice), Quotation, or Delivery Challan straight into a pre-filled GST Tax Invoice (SAC 998519), and clone monthly invoices with fresh numbers, preserved credit terms, and automatic month-name bumping.",
                "4-Bucket Aging & WhatsApp + UPI Reminders: Split receivables into 0–30, 31–60, 61–90, and 90+ day buckets with an Overdue Follow-Up Queue featuring 1-tap WhatsApp reminders embedded with firm UPI ID and clickable pay links.",
                "Owner Cockpit & Lean Workspace: Unified Home Owner Cockpit (Billed FY, Cashflow, Active Crew or Trader Low-Stock Alerts, Overdue Follow-Up), slimmed More/Settings from 20+ tiles to 7 crisp rows, Trader stock cost/sale/margin insights, and smart empty-module hiding for PPE/Safety tabs."
            )
        ),
        AppReleaseNote(
            versionName = "5.3",
            versionCode = 39,
            date = "02 Jan 2027",
            changes = listOf(
                "Unified Flagship Hubs (Android & Desktop): Merged overlapping modules into Billing Hub (Invoices & Books, RA Bills, Site Profit), Payroll Hub (Sheets, Slips, Advances, Bank Payout), Compliance Hub (Challan, CLRA, Vault & Calendar, Bonus & Gratuity), Site Ops Hub (Overview, PPE Log, HSE Safety), Skills & Rates Hub, and Import Center.",
                "One-Tap Navigation Upgrade: Promoted Billing & Payroll to the Android bottom bar (Home | Billing | Crew | Payroll | More) and streamlined the Desktop sidebar from 23 flat links down to 10 crisp destinations across 4 clean sections.",
                "Crisp Fintech Light Visual System: Harmonized both Android Material 3 and Desktop CSS around Swipe & Zoho Books aesthetics — electric royal blue accents (#2563EB), pure white cards on cool alabaster (#F6F8FB), hairline borders (#E5EAF2), segmented pill hub tabs, and synced dark mode parity."
            )
        ),
        AppReleaseNote(
            versionName = "5.2",
            versionCode = 38,
            date = "02 Jan 2027",
            changes = listOf(
                "Refined GST Invoice Studio (Android & Desktop): Clean 4-card editor with Document type (Goods / Services / Mixed), Billed To phone auto-lookup, Prices include tax, inline description & discount chips, dashed + Add Item, Received now with Full button, 7/15/30-day due date presets, live XX/16 GST number counter, Print toggles, Customise layout/theme popover, and floating Live Preview zoom bar.",
                "Executive Invoice Layout Polish: Refined column alignment, hairline border on Total Due card, Due Date line, Place of Supply toggle, line discount sub-labels, and crisp tabular numerals across both HTML preview and Android A4 PDF.",
                "PF/ESI Wage Component Matrix & Custom Components: PF strictly on Compliance working by default, selectable PF/ESI components (Basic, DA, HRA, Tea/Canteen, Conveyance, Washing, Leave with Wages, OT, Other), optional 50% Wage Floor Rule (Code on Social Security), and freely addable/editable custom compliance components synced across Crew, Skill Levels, Salary Sheets & Slips."
            )
        ),
        AppReleaseNote(
            versionName = "5.1",
            versionCode = 37,
            date = "02 Jan 2027",
            changes = listOf(
                "Executive (Exact) Invoice Layout: Added as the new default across Android PDF and Desktop live preview/print to match your previous tax invoice format — dark grouped CGST/SGST header (shows 0% / ₹0.00), rounded Bill To & Place of Supply card, italic Rupees Only words, Total Due card, Bank Details with A/C Type & auto-derived PAN, Terms, and Authorized Signatory.",
                "Add Multiple Firms Manager: Create and manage 3+ firms directly from Firms & Settings or GST Billing (Trader vs. Service Provider, GSTIN→PAN auto-fill, bank A/C name/type, IFSC, UPI) with safe removal for custom firms.",
                "Strict Per-Firm Data Isolation: Every document, party, item/catalog, payment, stock movement, PO, purchase bill, and debit note is strictly scoped to its active firm with zero cross-firm leakage, plus a 1-tap Assign banner for any legacy unassigned records."
            )
        ),
        AppReleaseNote(
            versionName = "5.0",
            versionCode = 36,
            date = "01 Jan 2027",
            changes = listOf(
                "Service Provider vs. Trader Firm Mode: Switch each firm independently between clean Service Provider (hides stock, POs, and debit note clutter) and Trader / Material Supply (unlocks full inventory, POs, purchase bills, debit notes, free qty, secondary units, and barcode/SKU lookup).",
                "5 Invoice Layouts × 8 Color Themes: Minimal, Classic, Modern, Boxed Grid, and Tally Style with 8 matched palettes on both Android PDF and Desktop live split preview, plus Copy Stamps and CANCELLED watermarks.",
                "Complete Sharing & Billing Suite: Direct WhatsApp PDF share, Email share, system A4 print, Copy Payment Summary (with UPI link), Tax Invoice / Bill of Supply / Quotation / Delivery Challan always enabled for every firm, Sales Orders, Proforma Invoices, Credit Notes (Good vs. Damaged), whole-bill discounts, round-off modes, and exact CGST/SGST/UTGST/IGST."
            )
        ),
        AppReleaseNote(
            versionName = "4.9",
            versionCode = 35,
            date = "01 Jan 2027",
            changes = listOf(
                "Clean Invoices, Books & Stock: Streamlined billing to match Free-GST-Billing-Software — exact bill numbering (e.g., INV/2026-27/0076), warm-stone Minimalist A4 PDF layout, Work Details bar, per-line descriptions, dd-Mon-yyyy dates, and auto-hidden zero tax/discount/HSN columns.",
                "Desktop Split Live-Preview Invoice Editor: Side-by-side form and real-time A4 preview updating on every keystroke with one-click Save & Print / PDF.",
                "Opening Bank & Cash Books + Non-Destructive Enrichment: Imports opening bank/cash balances, print preferences, and numbering rules from backups; re-importing safely fills missing Work Details and line descriptions without duplicating bills."
            )
        ),
        AppReleaseNote(
            versionName = "4.8",
            versionCode = 34,
            date = "01 Jan 2027",
            changes = listOf(
                "Accurate Skill Sync Status: Rate cards now compare every assigned worker's actual/compliance rates and 7-part breakup against the card — showing a green Synced badge when up to date and only showing Sync N when N workers actually differ.",
                "Zero Scope Reset on Skill Sync & Assign: Syncing, assigning, customizing, or deleting skill cards strictly preserves the selected firm and site tab across live Firestore refreshes."
            )
        ),
        AppReleaseNote(
            versionName = "4.7",
            versionCode = 33,
            date = "01 Jan 2027",
            changes = listOf(
                "Distinct Per-Firm / Per-Site Skill Rate Cards: Removed Shared Defaults reset so every firm and site keeps its own independent skill rate card across saves and live sync.",
                "Smart Fuzzy Attendance Matching: Detects existing workers even with titles (Mr/Mrs/Shri), swapped name order, missing middle names, or 1–2 character typos, with clear preview badges.",
                "Strict Single-Basis OT Calculation: Automatically converts OT hours ↔ OT days based on whether an OT hourly rate is configured, eliminating double-counting and missing-field errors.",
                "Stay-on-Screen Saves: Saving rates, deductions, employees, salary slips, or attendance now keeps you on the active screen until you choose Back.",
                "One-Click Free-GST-Billing Importer: Non-destructive import for freegstbill-backup-*.json with preview counts, HTML/whitespace cleanup, exact GST totals, and invoice sequence continuation on both Android and Desktop."
            )
        ),
        AppReleaseNote(
            versionName = "4.6",
            versionCode = 32,
            date = "31 Dec 2026",
            changes = listOf(
                "Streamlined Google Sign-In & Dual-Key Firebase Sync: Re-synced Firebase OAuth config with both registered signing certificates, prevented startup auto-sign-in races, and added automatic Credential Manager fallback.",
                "Actionable Sign-In Diagnostics: Replaced silent account-picker dismissals with clear Play Services / Firebase error details and a one-tap Copy SHA-1 button when needed (plus build/key badge on the login screen).",
                "GitHub Release SHA-1 Guard: Release builds now print the APK SHA-1 fingerprint and warn immediately if it is missing from app/google-services.json."
            )
        ),
        AppReleaseNote(
            versionName = "4.5",
            versionCode = 31,
            date = "30 Dec 2026",
            changes = listOf(
                "Offline Local Backup & Restore: Save a complete JSON backup (firms, rate cards, workers, attendance, slips, advances, expenses, GST billing & optional KYC photos) straight to your phone with zero storage permissions — works even with zero signal.",
                "Non-Destructive Backup Restore: Preview exact record counts from any CrewBook JSON backup before merging safely back into Cloud Firestore.",
                "Signing-Key-Safe In-App Updater: Verifies APK signing SHA-256 certificate, free storage space, and version code BEFORE launching Android's installer so cryptic 'App not installed' failures can never surprise you again.",
                "Visible Key Fingerprint Parity: Displays installed signing key tag in More → App and records exact APK SHA-256 fingerprint on every GitHub Release; CI now fails loudly instead of silently generating random keys."
            )
        ),
        AppReleaseNote(
            versionName = "4.4",
            versionCode = 30,
            date = "30 Dec 2026",
            changes = listOf(
                "Calm 4-Second Live Sync Indicator: Steady crisp core dot with a slow 4s breathing halo across Android & Desktop (static amber offline, static crimson on error).",
                "Strict Per-Site Skill Levels & Rate Cards: Dedicated site tabs separating Site-Owned Custom Cards from muted Inherited Shared Defaults, 1-tap Customize, and Copy Rate Card from Site A → Site B.",
                "Zero-Duplication Navigation & Version Parity: Streamlined Desktop sidebar (27 → 23 links) and Android Settings with Importer tab deep-links, single Salary Sheets entry, and live version.json parity guard.",
                "GST Billing Pro Audit & Fixes: Per-firm GSTR-1 summary & prefixes, exact calendar aging buckets, focus-preserving invoice editor, 1-click Duplicate Invoice, GST-inclusive rate toggle, GSTIN validator, configurable service charge %, Transport/E-Way fields, UPI QR PDF, Stock Valuation, and Desktop JSON Restore.",
                "CrewBook AI Business Copilot (Zero API Keys): Powered by Firebase AI Logic with App Check — Morning Executive Briefing (synced live to Desktop), Smart Bill/KYC Vision Scanner, English/Hindi/Hinglish WhatsApp & HR Drafter, and Ask CrewBook Advisor."
            )
        ),
        AppReleaseNote(
            versionName = "4.3",
            versionCode = 29,
            date = "29 Dec 2026",
            changes = listOf(
                "Zero Raw Popups & Stacked In-App Modals (Desktop): Replaced all 19 native browser confirm/prompt popups across Operations, Payroll, GST Billing, and Admin with styled, accessible in-app dialogs that stack cleanly above open editors.",
                "In-App Confirmations + Timed Undo (Android & Desktop): Destructive deletes now show impact-aware confirmation dialogs followed by a reversible Undo bar (with automatic stock restoration/re-deduction on GST documents and hover-pause on Desktop).",
                "Live Global Offline & Sync Status Bar (Android & Desktop): Collapsible slim status banner visible on every screen whenever offline, syncing pending changes, recovering back online, or hitting a sync error with 1-tap Retry.",
                "Expanded Cmd/Ctrl+K Quick Jump Palette & Android Search: Instant fuzzy jump across Quick Actions, Modules, Workers, Sites, GST Invoices, Parties, and Items right from the top bar or keyboard.",
                "Flagship Tactile Polish & Crash-Proof Recovery: Added crisp Android haptics, silky shimmer loading skeletons, global Desktop runtime error boundary + inline view recovery card, and reduced-motion accessibility support."
            )
        ),
        AppReleaseNote(
            versionName = "4.2",
            versionCode = 28,
            date = "29 Dec 2026",
            changes = listOf(
                "Native GST Billing & Inventory Module (Android & Desktop): Create Tax Invoices (HSN/SAC + auto intra-state CGST/SGST vs inter-state IGST), Quotations, Bills of Supply, Credit Notes, and Delivery Challans with live cloud sync.",
                "One-Tap Salary Sheet Bridge & Formal A4 GST PDF: Pre-fill GST invoices straight from any CrewBook monthly Salary Sheet (HSN 998519 + Agency Service Charge), and share/print formal A4 PDFs with HSN/SAC summary, Indian Lakh/Crore amount in words, bank & UPI details.",
                "Customer/Vendor Ledgers & Payments: Track opening balances, chronological debit/credit account statements with running balance, WhatsApp payment reminders, partial/full receipts, and overdue aging buckets (0–30 / 31–60 / 60+ days).",
                "Item Catalog & Automatic Stock Tracking: Manage Goods & Services with HSN/SAC codes, GST slabs (0/5/12/18/28%), low-stock alerts, auto stock deduction on Invoices/BOS/Challans, auto return on Credit Notes, and Stock In/Out movement log.",
                "Monthly GST Output Summary & Backup: Monthly Taxable/CGST/SGST/IGST totals + HSN/SAC breakup with CSV export, FY-sharded zero-breakage cloud sync, JSON backup/restore, and Desktop v4.1 blank-page fix."
            )
        ),
        AppReleaseNote(
            versionName = "4.1",
            versionCode = 27,
            date = "28 Dec 2026",
            changes = listOf(
                "Crisp Emerald Fintech + Subtle Warmth Polish (Android & Desktop): Warmer porcelain light surfaces, deep obsidian-emerald dark mode, ambient hero glow, pulsing live sync dot, animated INR & KPI counters, and smooth screen/hover/press transitions.",
                "Executive Home Analytics & Quick Action Dock: Added 6-month Payroll Trend bar chart, animated Site Breakdown bars, KPI summary strip, color-coded Quick Action Dock, and polished empty states with direct action buttons.",
                "Organized Tools Hub vs. Settings (Android) & Global Status Bar (Desktop): Split More into Tools Hub (with live search & color-coded icon tiles) and Settings tabs; added live Global Status & Alert pill and icon-tagged ⌘K Quick Jump on Desktop.",
                "Skill-Driven HR Letters & Auto-Sync: Offer/Appointment, Re-appointment, and Promotion/Salary Hike letters feature a Firm/Site-scoped Skill Level dropdown auto-filling Designation + Wage Rate with Actual vs Compliance toggle and revision history.",
                "Smart Skill-to-Rate Drift Alerts & Bulk Upgrade: Detects active workers drifted > ₹0.50 from their Skill Level card (plus missing-skill workers) with 1-tap Sync All, bulk Crew Skill + Designation upgrade with live rate impact, and Hiring Board skill auto-fill."
            )
        ),
        AppReleaseNote(
            versionName = "4.0",
            versionCode = 26,
            date = "28 Dec 2026",
            changes = listOf(
                "Executive Fintech Design System (Crisp Slate & Emerald): Unified light & dark color tokens, hairline borders, flat tonal cards, Plus Jakarta Sans + JetBrains Mono tabular numerals, and Deep Slate-to-Emerald hero headers across Android & Desktop.",
                "Desktop Collapsible Sidebar & SVG Icon Rail: Collapse the sidebar down to a clean 68px icon rail with hover tooltips (saved locally) and inline SVG navigation icons across every payroll module.",
                "Quick Jump Command Palette (Ctrl+K / Cmd+K): Jump instantaneously to any module or open any worker profile by name, code, site, or mobile from anywhere on Desktop.",
                "High-Density Sticky Payroll Tables: Compact executive table density, sticky column headers, emerald row hover states, and aligned tabular INR figures on Desktop and Android.",
                "GitHub Releases In-App Updater: Checks /releases/latest first with categorized markdown changelogs and private-repo asset support, automatically falling back to main/version.json when needed."
            )
        ),
        AppReleaseNote(
            versionName = "3.7",
            versionCode = 25,
            date = "26 Dec 2026",
            changes = listOf(
                "Clean Dropdown Filters & Active Default: Converted overflowing horizontal filter chips across Crew List (keeping Firm & Site switchers above search untouched), Salary Slips, Skill Levels, Advances, and Slip Generator into clean dropdown menus. Crew List now defaults to Active workers.",
                "Compliance 7-Part Rate Breakup & Mismatch Guard: Added BASIC, DA, HRA, TEA/CANTEEN ALLOWANCE, CONVEYANCE, WASHING ALLOWANCE, LEAVE WITH WAGES, and live auto-sum TOTAL in Skill Levels and Employee forms (synced live with Desktop via cb_skill_registry v3). Shows an inline warning and asks for confirmation before saving whenever TOTAL differs from the previously assigned Compliance rate.",
                "Strict Actual vs Compliance Sheet Separation: Actual Salary Sheets, Slips, Excel, and PDFs show strictly Mandays × Rate, OT Days/Hours × Rate, Gross, individual deductions (PF, ESIC, PT, MLWF, Advance, Other), Final Net Salary, and Bank/Account/IFSC details — zero Basic/DA/HRA breakup fields.",
                "Full Compliance Bifurcation: Compliance Salary Sheets, Slips, Excel, and PDFs bifurcate all 7 wage components, OT Pay, Gross, individual deductions, Total Deductions, and Final Net Payment, with EPFO PF wage base using Basic + DA when configured.",
                "Instant Offer / Appointment Letter & Experience Certificate Flow: Clicking Offer Letter (in New Joiners) or Experience Cert. (in Exits) immediately generates the formal PDF if profile details are complete, or opens a pre-filled popup highlighting only missing fields (Wage Rate, Designation, Site, DOJ/Exit Date, Mobile) that saves to the profile and finalizes the letter. Upgraded both templates with Ref No., boxed terms summary, 5 standard clauses, and dual signature blocks, added HR Letters dropdowns, and synced the New Joiners tab to Desktop Web."
            )
        ),
        AppReleaseNote(
            versionName = "3.6",
            versionCode = 24,
            date = "25 Dec 2026",
            changes = listOf(
                "Firm & Site-Scoped Skill Levels: Skill Levels are now separate per Firm and support selecting a Firm and optional Site (or All Sites in Firm) when creating, editing, or loading starter presets across both Android and Desktop. Assigning and rate auto-overwrite apply strictly to matching Firm & Site workers.",
                "Desktop Payroll & Slip Fixes: Regenerating Salary Slips now preserves existing PAID status, payment mode, and payment date; added All / Actual / Compliance filter chips and slip delete confirmation; Home & Site Command now count Actual slips only to avoid double-counting.",
                "Importer Accuracy & Safety: All-in-One Excel/CSV imports now auto-generate sequential per-firm Employee Codes for blank rows, warn on unrecognized Skill Level names (instead of writing orphan labels), use each firm's hours-per-day for OT hours, and canonicalize site names.",
                "Shortcuts & Form Parity: Restored Statutory Challans shortcut in Android More → Billing & Compliance, added Desktop App Bookmark & Launchers card in Desktop Firms & Settings, and added Statutory Applicability flags plus Exit Date/Reason fields in the Desktop Edit Employee modal.",
                "Compliance & Reliability Hardening: Fixed following-month and month-end statutory due dates (including MH PTRC) in Desktop Compliance Vault, guarded negative/All-Sites entries across billing & site P&L, and wrapped remaining Desktop save/delete actions in error handling."
            )
        ),
        AppReleaseNote(
            versionName = "3.5",
            versionCode = 23,
            date = "25 Dec 2026",
            changes = listOf(
                "Skill Levels Fixed & Cloud Synced: Eliminated the Firestore permission-denied error when creating, editing, or assigning Skill Levels using a transparent cloud-sync fallback (hidden from firm lists). Editing any Skill Level rate now automatically overwrites Actual & Compliance rates for all mapped workers.",
                "Smart Per-Firm Incremental Employee Codes: Adding a worker automatically continues each firm's existing numbering series (prefix, separator, and zero-padding across active & inactive workers) and updates live when switching firms.",
                "Typo-Proof Site Dropdowns & Auto-Cleanup: Replaced free-text site inputs across Android and Desktop with canonical Title Case dropdowns (+ Add New Site), automatically merged duplicate spellings (EVEREST / Everest / everest → Everest), and added a Clean Site Typos & Verify button in Firms & Settings.",
                "Hardcoded Crewbook Repo & Desktop Links: Pinned sachinnwl/Crewbook (main) and https://sachinnwl.github.io/Crewbook/ across the in-app updater, PC Access Hub, bookmarks, and desktop launchers with a 1-tap Reset to Default option.",
                "Permanent Rate Carry-Forward & Payroll Math Hardening: Guarded payroll calculations against NaN, Infinity, negative rates, and stale OT hours carryover, and added a Mandays & OT Days-only monthly banner across Salary Sheets."
            )
        ),
        AppReleaseNote(
            versionName = "3.4",
            versionCode = 22,
            date = "25 Dec 2026",
            changes = listOf(
                "Worker Skill Levels & Rate Cards: Create, edit, and manage custom Skill Levels (with 1-tap Unskilled, Semi-Skilled, Skilled, Highly Skilled presets), each holding separate Actual and Compliance Daily/OT rates plus 1-tap Sync to assigned workers.",
                "Multi-Select Bulk Skill Assignment: Select multiple workers right from the Crew list (or inside Skill Levels) to assign a Skill Level and apply its Actual and/or Compliance rates in one tap.",
                "Auto-Fill on Registration & Skill-Aware Uploaders: Selecting a Skill Level when adding or editing a worker auto-fills Actual & Compliance Daily/OT rates (still editable). Both Bulk Rate Uploaders and the new 6-tab All-in-One Importer support Skill Level auto-fill while honoring custom rates.",
                "Separate Actual & Compliance Salary Sheets & Rate Uploaders: Two unmistakable sheets — Actual Sheet (Direct Payout) and Compliance Sheet (PF/ESIC/Statutory) — sharing synced Mandays & OT with separate rates, live net payout totals, and dedicated Actual & Compliance rate uploaders.",
                "Cleaner URL Readiness: Made 404, install, and bookmark redirects 100% repo-name-agnostic so renaming GitHub repo LABOUR- to crewbook works seamlessly with zero 404 errors."
            )
        ),
        AppReleaseNote(
            versionName = "3.3",
            versionCode = 21,
            date = "25 Dec 2026",
            changes = listOf(
                "Zero-404 Desktop Link & Auto-Redirect: Added root index.html, .nojekyll, and 404.html redirects plus updated GitHub Pages workflow so both /LABOUR-/ and legacy /LABOUR-/web/ links open CrewBook Desktop cleanly with zero 404 errors.",
                "Installable Chrome App & 1-Click Launchers: Added PWA manifest, icons, and offline shell caching plus an Install / Bookmark dialog inside Desktop Web with native Chrome install, Copy Link, netscape Bookmark import, and zero-Python Windows (.url/.bat) & Mac (.command) launchers.",
                "Deep Reliability & UX Audit: Preserved pending PC pairing codes across page refreshes, added signInWithRedirect fallback for standalone Chrome windows, enabled in-place Salary Sheet spreadsheet editing without losing cell focus, hardened calendar-day validation across OCR/imports, fixed Bulk Advance/F&F/HR Letters/RA Payment modals, and prevented duplicate submits & filename re-upload glitches."
            )
        ),
        AppReleaseNote(
            versionName = "3.2",
            versionCode = 20,
            date = "25 Dec 2026",
            changes = listOf(
                "Date of Birth & Joining Date Format Fix: Fixed a bug where dates stored as DD-MM-YYYY (e.g., from Aadhaar OCR or Excel/CSV imports) were misread as YYYY-MM-DD, producing invalid years like 0019 on Android or blank pickers on desktop.",
                "Automatic Date Normalization: All DOB, DOJ, Exit, and Advance dates now normalize strictly to ISO YYYY-MM-DD using UTC across saves, OCR scans, ECR/Excel/CSV imports (including Excel serial numbers and DD/MM/YYYY, DD.MM.YYYY, DD-MMM-YYYY), and display cleanly as DD MMM YYYY.",
                "Consistent Copy & Picker Display: Copying a worker's DOB now copies the readable formatted date, and opening the Edit Employee form always shows the exact saved date on both Android and Web."
            )
        ),
        AppReleaseNote(
            versionName = "3.1",
            versionCode = 19,
            date = "25 Dec 2026",
            changes = listOf(
                "Central All-in-One Data Importer: Export ONE 5-tab Excel workbook (Employee Details, Daily & OT Rates, Mandays & OT, Advances, Bank Details) or individual tab templates in Pre-filled or Blank mode. Re-select Firm, Site & Month when uploading so wrong data can never overwrite another site, with blank cells strictly skipped.",
                "Private On-Device OCR Auto-Scan: Attach or scan Aadhaar Card, PAN Card, and Bank Passbook photos locally (ML Kit on Android, Tesseract.js in browser) to auto-extract Name, DOB, Gender, Father/Spouse Name, Aadhaar, PAN, Bank Name, Account No, IFSC & Address inside an editable confirmation pop-up for both new and existing crew.",
                "Duplicate Firms Auto-Cleanup: Automatically merges legacy Utility & Vedant firm records, remaps all linked employees/attendance/slips/advances, and deletes empty duplicate firm profiles across both mobile and desktop.",
                "Desktop UI Polish: Fixed modal Close/Cancel buttons across Crew, Advances, Hiring, Lifecycle, PPE, RA Bills, Compliance & Safety windows, prevented search focus loss, added Escape & drag-safe backdrop closing, and aligned the live PC URL."
            )
        ),
        AppReleaseNote(
            versionName = "3.0",
            versionCode = 18,
            date = "25 Dec 2026",
            changes = listOf(
                "Owner-Locked PC Access Security: Desktop Web Companion is locked strictly to sachin.nwl@gmail.com and requires either a live Approve/Deny pop-up on your phone (with matching 4-digit code) or a rotating SHA-256 6-digit pairing code.",
                "PC & Desktop Access Hub (More): Master Allow PC Access toggle, large 6-digit pairing code with live countdown, active/pending PC sessions with one-tap Approve/Revoke, and automatic PC URL with Copy & Share buttons.",
                "Zero-Command Launch & Auto-Publishing: Added a GitHub Actions workflow to auto-publish web/ to GitHub Pages plus double-click Windows & Mac launchers, and aligned RA Bills, Compliance & Safety Incident dropdown values on desktop."
            )
        ),
        AppReleaseNote(
            versionName = "2.9",
            versionCode = 17,
            date = "24 Dec 2026",
            changes = listOf(
                "CrewBook Desktop Web Companion: Full browser mirror of every mobile module inside web/ with live two-way Google Sign-In and Firestore sync across laptops and phones.",
                "Wide-Screen Android Layout: Side-by-side Action Inbox and Contract Sites Hub on tablets/desktops plus comfortable centered max-width layouts for Settings and Site Command Center.",
                "Compact Scrollable Changelog: What's New in Settings now starts collapsed by default and opens inside a short 220dp scrollable window so lower settings remain immediately reachable."
            )
        ),
        AppReleaseNote(
            versionName = "2.8",
            versionCode = 16,
            date = "24 Dec 2026",
            changes = listOf(
                "Registration Document Uploads: Attach Aadhaar Card, PAN Card, and Bank Passbook photos right inside new employee registration or edit using the zero-permission Photo Picker; files save automatically to the worker's Document Vault.",
                "Instant Search in Every Worker Picker: Added live search (by Name, Emp Code, Site, Designation, Mobile, Firm, UAN, or ESIC IP) to Log Advance, Bulk Advance, Salary Slip Generator, PPE Log, Worker Transfers, F&F Settlements, HR Letters, Bonus & Gratuity, and Salary Sheets.",
                "Tap Alerts to See Exact Workers: Tapping any Home Action Inbox or Site Command Center warning (missing daily rates, missing mandays, blocked NEFT/IFSC, OT spikes, high advances, duplicate IDs, unpaid slips, unreturned PPE, pending EPFO/ESIC exits, open F&F) now lists exactly which workers are affected with one-tap jump to each profile.",
                "Missing Rate Sheet Audit Filter: Added a No Rate (X) filter chip directly inside Salary Sheets so you can pinpoint unpriced workers in one tap without scrolling through 50+ rows."
            )
        ),
        AppReleaseNote(
            versionName = "2.7",
            versionCode = 15,
            date = "24 Dec 2026",
            changes = listOf(
                "Worker Lifecycle & F&F Hub: Track Joiners, Site/Firm Transfers with history, EPFO/ESIC Exit Pending Tracker with copyable UAN/IP, and Full & Final Settlements auto-deducting pending Advance & unreturned PPE plus No-Dues PDF vouchers.",
                "Client RA Bills & Receivables: Log invoices with Salary Sheet pre-fill, Service Charge/GST/TDS/Retention math, partial/full payment logging, Collection Progress Ring, overdue alerts, compliance toggle, and WhatsApp reminders.",
                "CLRA Audit Registers & HR Letters: Generate & export Forms XIII, XVII, XXII & XXIII (Excel/PDF + 1-tap 4-form Audit Pack), plus branded Offer Letters, Relieving/Experience Certificates, and single/batch Plant Gate Pass PDFs.",
                "Bulk Advance, Compliance Vault, HSE & Bonus/Gratuity: Fast multi-worker bulk advance payout, recurring statutory calendar & Licence/WC policy expiry tracker, Site Safety Incident register, and FY Bonus (8.33%–20%) & Gratuity (15/26) calculators inside a 4-category Unified Manager Hub."
            )
        ),
        AppReleaseNote(
            versionName = "2.6",
            versionCode = 14,
            date = "24 Dec 2026",
            changes = listOf(
                "Redesigned Intelligent Home: New Executive Progress Card with live close ring, 6-Step Monthly Payroll Flow (Rates → Mandays → OT → Sheet → Slips → NEFT), Smart Action Inbox with one-tap fixes, Contract Sites Hub, and collapsible secondary panels.",
                "Site Command Center: Dedicated one-view-per-site workspace with 3 animated Progress Rings, wage vs client RA bill financials, bank-ready/IFSC & PPE stats, site-scoped anomalies, 9 quick actions, and WhatsApp site report export.",
                "Smart Anomaly Detection: Live offline-safe checks for missing daily rates, missing mandays, blocked NEFT slips (missing/invalid IFSC), OT spikes, high advances (>50% wage), duplicate IDs, and unbilled sites.",
                "Ledger Table Views & Theme Switcher: Crisp expandable Table | Cards view toggles for Salary Sheets and Salary Slips plus an instant System | Light | Dark theme picker in More → Appearance (saved locally)."
            )
        ),
        AppReleaseNote(
            versionName = "2.5",
            versionCode = 13,
            date = "23 Dec 2026",
            changes = listOf(
                "Site-Wise Mandays & OT Days Upload: Choose Firm, Contract Site, and Month before exporting templates or importing Excel/CSV sheets, with strict site-scoped matching and cross-site hints ('At <OtherSite>').",
                "Site-Wise Rate Sheets & Bank NEFT Payout: Filter Rate Excel imports/exports and bulk Bank NEFT payout releases by specific contract site to match each client RA bill.",
                "Auto-Load Sheet Attendance in Slip Generator: Added Firm & Site filter chips and automatic Mandays/OT loading from your saved monthly attendance sheet with a one-tap reload button.",
                "Salary Sheets & Slips Productivity Boost: Added live site readiness strip, audit filter chips (Missing Days, Has OT, Has Adv), WhatsApp-ready site summaries, site filter bar on Slips, and Home shortcuts for Mandays | OT Days | Bank NEFT."
            )
        ),
        AppReleaseNote(
            versionName = "2.4",
            versionCode = 12,
            date = "23 Dec 2026",
            changes = listOf(
                "Separate Mandays & OT Days Uploads: Added dedicated Mandays Upload and OT Days Upload buttons in Salary Sheets and inside More → Manager Tools for firm- and month-specific Excel (.xlsx) / CSV imports.",
                "Month & Firm Pre-Fill with Multi-Sheet Support: Select firm and exact month before importing, switch between workbook tabs or paste rows directly, and export a pre-filled firm/month .xlsx template.",
                "Column-Safe Sync & Preview: Shows old → new value previews with auto-matching by Emp Code, UAN, ESI, or Name, ambiguous OT Days/Hours unit toggle, and safe partial updates so Mandays never overwrite OT or advances and OT never overwrites Mandays."
            )
        ),
        AppReleaseNote(
            versionName = "2.3",
            versionCode = 11,
            date = "21 Dec 2026",
            changes = listOf(
                "Manager Tools in More: Added a clean Manager Tools section with live badges for PPE & Uniform Log, Hiring Board, and Bank NEFT Payout.",
                "PPE & Uniform Issue Log: Track helmets, safety shoes, jackets, gloves, uniforms, ID badges, and tools per worker with return, lost, and damaged status plus unreturned badges inside worker profiles.",
                "Client Hiring Board: Track open manpower needs (headcount filled vs needed, urgency, daily rate budget) and candidate pipeline with Call/WhatsApp shortcuts and one-tap Hire to Crew onboarding.",
                "Bulk Bank NEFT Payout Export: Export monthly payouts in Universal Excel (.xlsx), Universal CSV, HDFC Bank NEFT, ICICI Bank NEFT, or SBI Bulk NEFT formats with pre-flight account & IFSC validation.",
                "Bank Details Excel / CSV Import: Export a blank firm-wise template, upload filled Excel/CSV sheets (or paste rows), auto-match by Emp Code/UAN/ESI/Name with old → new preview, and protect existing fields with Only fill blank fields."
            )
        ),
        AppReleaseNote(
            versionName = "2.2",
            versionCode = 10,
            date = "21 Dec 2026",
            changes = listOf(
                "Kept Statutory Rules Section: Restored PF, ESIC, PTRC & MLWF Rules editing in Firms & Settings and Salary Sheets with 2026 default values and a one-tap Reset to 2026 Defaults button.",
                "Cleaner Firms & Settings: Removed the Challan button from Firms & Settings while keeping Rate Excel, Statutory Rules, Advance, and Site Profit.",
                "Renamed Kharchi to Advance Everywhere: Updated all buttons, ledger titles, balance labels, and English/Marathi/Hindi slip & WhatsApp receipt text from Kharchi to Advance.",
                "Kept v2.1 Rate Sync: Direct Sync Rates button in Salary Slip Generator and clean Daily & OT Excel rate import/export remain active."
            )
        ),
        AppReleaseNote(
            versionName = "2.1",
            versionCode = 9,
            date = "21 Dec 2026",
            changes = listOf(
                "Direct Rate Sync in Salary Slip Generator: Added a Sync Rates button right beside the profile rate pill; returning from Excel Rate Sync keeps your selected worker & sheet type and auto-populates the updated Daily & OT rates.",
                "Cleaner Firm-Wise Excel Rate Export & Import: Removed legacy PF/ESIC/PTRC override columns from exported rate templates and rate imports so uploaded Excel files strictly sync Daily Wage Rate & OT Hourly Rate across Employee Profiles, Salary Sheets & Slips.",
                "Smarter Rate Import Preview: Added a zero-match firm warning, live matching when switching firm tabs, and broadened OT hourly column detection."
            )
        ),
        AppReleaseNote(
            versionName = "2.0",
            versionCode = 8,
            date = "21 Dec 2026",
            changes = listOf(
                "2026 Statutory Auto-Deductions (Actual & Compliance): PF 12%+12% with ₹25,000 ceiling (max ₹3,000), ESIC 0.75%+3.25% (≤₹21k cap, ≤₹176/day emp exempt), Maharashtra PTRC (Male/Female + Feb ₹300), and MLWF (₹25+₹75 June & December) — with manual override on every employee & slip.",
                "Advance Ledger: Full date-wise Cash/UPI/Bank payouts & recoveries, live carry-forward balance auto-pulled into Salary Sheets & Slips, and one-tap WhatsApp receipts.",
                "Statutory Challan Summary: Monthly PF, ESIC, PTRC & MLWF employee + employer totals, eligible worker counts, due dates, and PDF/CSV export.",
                "Site Expense & True Net Profit Tracker: Log Transport, Safety/PPE, Tools, Lodging, Food/Tea & Misc expenses for real net profit after wages and employer statutory shares.",
                "Worker Document Photo Vault: Zero-permission photo picker storage for Aadhaar, PAN, and Bank Passbook with thumbnail preview, share, and delete.",
                "Bilingual Slips & WhatsApp Receipts: Switch between English, मराठी, and हिन्दी on Salary Slip PDFs and WhatsApp slip/advance messages."
            )
        ),
        AppReleaseNote(
            versionName = "1.6",
            versionCode = 7,
            date = "21 Dec 2026",
            changes = listOf(
                "Salary Slip Fix: Auto-loads Actual & Compliance Daily Rate and OT Hourly Rate from employee profile, with a live Auto PF/ESI button.",
                "Simplified Attendance & OT: Replaced 3 boxes with just 2 inputs (Present Days & Overtime) plus a flip switch (OT Hours default ↔ OT Days) that auto-converts using hours/day.",
                "Streamlined Add Crew: Single | Bulk CSV tabs let you add one worker or bulk import PF/ESIC CSV with preview checkboxes, filters, and duplicate matching.",
                "Decluttered Home & More: Removed old uploaded PF/ESIC files, seed rosters, Home ECR sync banner, and duplicate Settings ECR card.",
                "Tighter Organized Layouts: Collapsible Home panels, compact 2-line Crew rows, tabbed Employee Profile (Overview | Pay & Bank | PF & Docs), and compact table-style Salary Slips."
            )
        ),
        AppReleaseNote(
            versionName = "1.5",
            versionCode = 6,
            date = "21 Dec 2026",
            changes = listOf(
                "In-App Updater Fix: Instant GitHub API version check (bypasses CDN delay), cache-busted APK download, Cancel button during checks, visible auto-check status/errors, and minSdk-safe APK verification.",
                "Smart Employee Sharing: Share single profile or selected roster via WhatsApp/Text, Copy, Branded PDF, Excel (.xlsx), CSV, or 2×3 ID Card PDF sheet — with Aadhaar/PAN/Bank masking & wage-rate toggles.",
                "Owner Command Center: Live Synced/Offline badge, Home Quick Find search with Call button, Pinned Contacts row, Firm × Site Matrix, and Birthday/Anniversary/Flagged Note alerts.",
                "Employee Details & Bulk Pay: Added Father/Spouse Name & Blood Group fields, Pin/Unpin shortcut, one-tap copy buttons, and multi-select Bulk Mark Paid on Salary Slips."
            )
        ),
        AppReleaseNote(
            versionName = "1.4",
            versionCode = 5,
            date = "21 Dec 2026",
            changes = listOf(
                "Dashboard: Added live Active Crew by Site chips (tap to filter) and Active Crew Readiness bars (UAN, ESIC, DOB/DOJ, Mobile).",
                "Dashboard: Slimmed down synced ECR banner and showed active-only KYC count plus pending payout ₹ total.",
                "Crew List: Added Sort menu (Name, Rate, Site, DOJ), one-tap WhatsApp message button, and Share Roster CSV export.",
                "Salary Slips: Added search bar, Pending/Paid status chips, and Paid vs Pending ₹ breakdown.",
                "Settings: Removed the outdated Future Roadmap card for a cleaner More screen."
            )
        ),
        AppReleaseNote(
            versionName = "1.3",
            versionCode = 4,
            date = "21 Dec 2026",
            changes = listOf(
                "Added clickable version badge (v1.3) in the top bar on every tab for quick update checks.",
                "Added full Changelog / What's New history in the top-bar popup and More → In-App Updates.",
                "Shows bulleted release changes from GitHub before installing future updates."
            )
        ),
        AppReleaseNote(
            versionName = "1.2",
            versionCode = 3,
            date = "21 Dec 2026",
            changes = listOf(
                "OT Days and OT Hours now auto-convert and autofill each other with zero double-counting.",
                "Synced verified EPFO Active Members DOB, DOJ, gender, mobile, and IFSC for Utility (32 Active / 13 Inactive) and Vedant (37 Active / 23 Inactive) with no extra inactive bloat.",
                "Fixed Akhilesh Prajapati's DOB to 13-08-1988, kept 15 Birlanu site DOJs in notes, and flagged Lalesh Sonawane's IFSC (MHAB0000187)."
            )
        ),
        AppReleaseNote(
            versionName = "1.1",
            versionCode = 2,
            date = "21 Dec 2026",
            changes = listOf(
                "Added inbuilt GitHub updater with live download progress, APK verification, and one-tap installer.",
                "Added multi-select bulk site transfer to the Crew list (Select button or long-press any employee)."
            )
        ),
        AppReleaseNote(
            versionName = "1.0",
            versionCode = 1,
            date = "21 Dec 2026",
            changes = listOf(
                "Initial CrewBook release for Utility Engineering & Vedant Engineering with cloud sync.",
                "Salary sheets, PF/ESIC/PTRC rules, Molding piece-rate pay, carry-forward advances, PDF/Excel export, and client billing summary."
            )
        )
    )
}
