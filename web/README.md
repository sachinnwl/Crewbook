# CrewBook Desktop Web Companion (v3.6)

Live two-way browser mirror of the **CrewBook Android app**, protected by **three layers of security**:
1. **Owner-Only Google Sign-In:** Locked strictly to `sachin.nwl@gmail.com` — every other Google account is immediately signed out.
2. **Phone Approval Pop-Up / 6-Digit Code:** Every new PC browser must be approved from your CrewBook Android app (either by tapping **Approve PC** on the live pop-up matching the 4-digit code, or by entering the rotating SHA-256 hashed **6-digit code** under **More → PC & Desktop Access**).
3. **Zero Data in GitHub:** Only the blank app interface lives here. All workers, salaries, bank accounts, and documents stay private in Cloud Firestore under your personal Google account ID.

## Fastest Way to Open & Bookmark on PC

1. Open **`https://sachinnwl.github.io/Crewbook/`** in Google Chrome.
2. Click **Install / Bookmark** (top right or on the Sign-In screen) — or press **`Ctrl+D`** (`⌘+D` on Mac) to save it to your Chrome bookmarks bar.
3. Click **Sign in with Google**, tap **Approve PC** on your phone, and you're straight in.

## Double-Click Desktop Launchers (No Python Needed)
- **Windows shortcut:** Double-click **`CrewBook Desktop.url`** or **`web/Open CrewBook PC.bat`** (opens as a clean standalone Chrome window).
- **Mac shortcut:** Double-click **`web/Open CrewBook PC.command`**.
- **Chrome Bookmark import:** Import **`web/CrewBook Bookmark.html`** via Chrome → Bookmarks Manager → Import.
