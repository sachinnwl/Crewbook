# CrewBook Desktop Web Companion

Live two-way browser mirror of the **CrewBook Android app** backed by the exact same Google Sign-In and Cloud Firestore named database (`ai-studio-android-crewbook-453c6b64-bf31-4ad2-b2ea-5475a4f3fb7a`). Every edit on your laptop syncs to your phone in real time, and vice versa.

## Quick Setup (One-Time)

1. **Allow your web domain in Firebase:**
   Open **Firebase Console → Authentication → Settings → Authorized domains** and add the domain where you host this `web/` folder (e.g. `YOUR_USERNAME.github.io` or `localhost`).
2. **Host or open the `web/` folder:**
   - **GitHub Pages:** Enable Pages for this repo and visit `https://YOUR_USERNAME.github.io/YOUR_REPO/web/`.
   - **Firebase Hosting / Netlify:** Deploy the `web/` folder directly (zero build step needed).
   - **Local laptop preview:** Run `python3 -m http.server 8080` inside `web/` and open `http://localhost:8080`.
3. **Sign in with Google:** Use the exact same Google account as CrewBook on Android. All 17 cloud collections sync live automatically.

## Included Modules
Executive Home • Site Command Center • Crew Directory (with Aadhaar/PAN/Passbook uploads) • Salary Sheets & Slips • Worker Lifecycle & F&F • HR Letters & Gate Passes • Hiring Board • PPE Log • Advances & Bulk Payout • Bank NEFT Payout • Rate & Mandays/OT Excel Sync • Client RA Bills • Expenses & Profit • 2026 Statutory Rules • Challan Summary • CLRA Forms XIII/XVII/XXII/XXIII • Compliance Vault & Calendar • HSE Safety Register • Bonus & Gratuity • Firms & Settings (with compact scrollable changelog).
