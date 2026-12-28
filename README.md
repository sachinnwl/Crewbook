# CrewBook — Manpower, Attendance & Payroll Management

[![Latest Release](https://img.shields.io/github/v/release/sachinnwl/Crewbook?label=Latest%20Release&color=22c55e)](https://github.com/sachinnwl/Crewbook/releases/latest)
[![Web Companion](https://img.shields.io/badge/Web%20Portal-Live-0ea5e9)](https://sachinnwl.github.io/Crewbook/)
![Android Kotlin](https://img.shields.io/badge/Android-Kotlin-7f52ff)
![Firebase](https://img.shields.io/badge/Backend-Firebase%20Firestore-ffca28)
![ML Kit OCR](https://img.shields.io/badge/AI-Google%20ML%20Kit%20OCR-4285f4)

**CrewBook** is a cross-platform **industrial manpower, site operations, and statutory payroll management system** built for contractors and site supervisors. It pairs a native **Android (Kotlin)** field app with a **Web / Desktop PC Companion** backed by real-time **Firebase Firestore** sync.

---

## Key Features & Specialties

### Workforce & Multi-Site Operations
- **Multi-Site Management:** Organize and track deployed manpower across standardized industrial sites with dedicated site-level controls.
- **Worker Skill Levels & Rate Cards:** Categorize personnel by skill grade (skilled, semi-skilled, unskilled) with structured rate cards for accurate daily and monthly billing.
- **Real-Time Attendance & Roster Tracking:** Fast field entry designed for supervisors managing daily shifts and manpower deployment.

### Compliance-Ready Payroll & Salary Slips
- **Compliance Wage Breakup:** Automated salary slip generation with statutory compliance wage breakups built for industrial contracting workflows.
- **Rate-Card-Driven Calculations:** Eliminates manual spreadsheet errors by tying attendance logs directly to worker skill levels and active site rate cards.

### Smart On-Device Scanning (Google ML Kit)
- **Built-In OCR Text Recognition:** Uses **Google ML Kit Text Recognition** on-device to speed up worker onboarding, ID/document capture, and data entry without manual typing.

### Cross-Platform Sync (Android + Desktop Web Portal)
- **PC Access Sync & Management:** Seamlessly sync field data with the desktop web dashboard at **[sachinnwl.github.io/Crewbook](https://sachinnwl.github.io/Crewbook/)** for office billing, reporting, and administration.
- **Cloud-Backed Security:** Powered by **Firebase & Cloud Firestore** with strict `firestore.rules` access control and automated rule tests.
- **In-App Version Awareness:** Tracks live release metadata via `version.json` to keep field devices aligned with the latest build.

---

## Architecture & Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Mobile App** | Native Android (Kotlin, Gradle Kotlin DSL) |
| **On-Device AI** | Google ML Kit Text Recognition |
| **Web / PC Companion** | HTML / JavaScript hosted on GitHub Pages |
| **Database & Sync** | Firebase / Cloud Firestore (`firestore.rules`) |
| **CI/CD & Distribution** | GitHub Actions Automated Releases (`CrewBook.apk`) |

---

## Download & Installation

### Android App
1. Go to the [**Releases**](https://github.com/sachinnwl/Crewbook/releases/latest) page.
2. Download **`CrewBook.apk`** from the latest release assets.
3. Open the downloaded file on your Android device and tap **Install** (or **Update** over an existing installation to preserve local state).

### Desktop / PC Companion
- Open the live web portal directly in your browser: **[https://sachinnwl.github.io/Crewbook/](https://sachinnwl.github.io/Crewbook/)**
- Or double-click **`CrewBook Desktop.url`** on Windows for one-click access.

---

## Release History

Every release is built and published automatically via GitHub Actions with full categorized changelogs and signed APK binaries. Browse all versions on the [**GitHub Releases**](https://github.com/sachinnwl/Crewbook/releases) page.
