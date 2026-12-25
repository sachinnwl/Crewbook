# CrewBook Desktop Web Companion (v3.0)

Live two-way browser mirror of the **CrewBook Android app**, protected by **three layers of security**:
1. **Owner-Only Google Sign-In:** Locked strictly to `sachin.nwl@gmail.com` — every other Google account is immediately signed out.
2. **Phone Approval Pop-Up / 6-Digit Code:** Every new PC browser must be approved from your CrewBook Android app (either by tapping **Approve PC** on the live pop-up matching the 4-digit code, or by entering the rotating SHA-256 hashed **6-digit code** under **More → PC & Desktop Access**).
3. **Zero Data in GitHub:** Only the blank app interface lives here. All workers, salaries, bank accounts, and documents stay private in Cloud Firestore under your personal Google account ID.

## Easy Ways to Open on PC

### Option 1 — Auto-Published Live Link (GitHub Pages)
1. Push this repo to GitHub (the included workflow auto-publishes `web/` on every push).
2. One-time in GitHub: **Settings → Pages → Source: GitHub Actions**.
3. One-time in Firebase Console (`gen-lang-client-0509040970`): **Authentication → Settings → Authorized domains** → add `<your-username>.github.io`.
4. Open the live URL shown inside CrewBook Android (**More → PC & Desktop Access**), sign in with Google, and approve on your phone.

### Option 2 — Double-Click on Your PC (No Commands)
- **Windows:** Unzip the repo and double-click **`web/Open CrewBook PC.bat`**.
- **Mac:** Double-click **`web/Open CrewBook PC.command`**.
- Your browser opens straight to `http://localhost:8080`. Sign in with Google and approve on your phone.
