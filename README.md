# RainyFocus v2 • xCHAMi STUDIO

Official Android repository, Firebase Hosting launch portal, and automated GitHub Actions APK CI/CD pipeline crafted by **Chamidu Harshana** (**xCHAMi STUDIO**).

---

## 1. Repository Structure (Files to Keep in GitHub)

```text
.
├── .github/
│   └── workflows/
│       ├── android-build.yml     # Automated APK build & GitHub Release CI/CD
│       └── firebase-hosting.yml  # Auto-deploy public/ website to Firebase Hosting
├── app/                        # RainyFocus Android (Kotlin / Jetpack Compose) module
├── public/                     # Firebase Hosting launch & multi-app control website
├── gradle/                     # Gradle wrapper & version catalog
├── build.gradle.kts            # Root Gradle config
├── settings.gradle.kts         # Gradle settings
├── firebase.json               # Firebase Hosting & Firestore config
├── firestore.rules             # Zero-trust Firestore security rules (incl. apps/{appId})
├── .env.example                # Safe environment variable template
├── .gitignore                  # Ignores build outputs, keystores & secrets
└── README.md                   # This setup & release guide
```

> **Note (`සරල සිංහල උපදෙස්`):** මෙම repository එක GitHub වෙත push කරන විට `.env`, `*.jks`, `*.keystore`, සහ `app/google-services.json` files `.gitignore` මගින් automatically skip වේ. ඒවා GitHub **Secrets** හරහා ආරක්ෂිතව ලබා දෙන්න.

---

## 2. GitHub Repository Secrets Setup

Go to **GitHub Repository → Settings → Secrets and variables → Actions → New repository secret** and add:

| Secret Name | Required? | Description |
| :--- | :--- | :--- |
| `FIREBASE_JSON` | Recommended | Full JSON contents (or Base64 string) of `app/google-services.json` from Firebase Console. |
| `FIREBASE_SERVICE_ACCOUNT` | Required for Hosting Auto-Deploy | Service account JSON from **Firebase Console → Project Settings → Service accounts → Generate new private key**. |
| `KEYSTORE_BASE64` | Optional (for signed release APK) | Base64-encoded `.jks` release keystore file. |
| `KEYSTORE_PASSWORD` | Optional | Keystore store password. |
| `KEY_ALIAS` | Optional | Key alias inside your `.jks` (defaults to `upload` if omitted). |
| `KEY_PASSWORD` | Optional | Key password for the alias. |

> **Unsigned / Debug Fallback:** If `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, or `KEY_PASSWORD` are not configured yet, the workflow automatically builds a clean **Debug APK** (`RainyFocus-v2-*-debug.apk`) so your CI/CD never gets blocked.

### Encode Your `.jks` Keystore to Base64

- **Linux / macOS:**
  ```bash
  base64 -w 0 my-upload-key.jks
  ```
- **Windows (PowerShell):**
  ```powershell
  [Convert]::ToBase64String([IO.File]::ReadAllBytes("my-upload-key.jks")) | Set-Clipboard
  ```

### Firebase Injection (`සිංහලෙන් කෙටියෙන්`)
1. Firebase Console එකෙන් `google-services.json` download කරගන්න.
2. එහි සම්පූර්ණ JSON text එක copy කර `FIREBASE_JSON` නමින් GitHub Secret එකට paste කරන්න.
3. Release signing සඳහා `.jks` file එක Base64 කර `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` ලෙස secrets 4 add කරන්න.

---

## 3. Triggering an APK Build & `v*` Release

### Option A — Automatic Build on Push (`main`)
Every push to `main` automatically compiles the APK and uploads it under **Actions → Latest Run → Artifacts** (`RainyFocus-v2-release-APK` or `RainyFocus-v2-debug-APK`).

### Option B — Manual Trigger (`workflow_dispatch`)
1. Open **Actions → RainyFocus v2 Android CI/CD** in GitHub.
2. Click **Run workflow**, choose `auto`, `release`, or `debug`, and start the build.

### Option C — Publish a Versioned GitHub Release (`v*` tag)
Push a version tag matching `v*` to build the APK and automatically attach it to a public GitHub Release:

```bash
git tag v2.4.0
git push origin v2.4.0
```

Once finished, open **Releases** in your GitHub repository to download `RainyFocus-v2-v2.4.0-release.apk` (or `-debug.apk`).

---

## 4. Auto-Deploy Website (`public/`) to Firebase Hosting (No PC CLI Needed)

1. Open [Firebase Console](https://console.firebase.google.com/) → **Project Settings (⚙️) → Service accounts → Generate new private key** and download the `.json` file.
2. Open that `.json` file, copy its full contents, and add it as a GitHub Repository Secret named **`FIREBASE_SERVICE_ACCOUNT`**.
3. Push to `main` (or open **Actions → Deploy RainyFocus Website to Firebase Hosting → Run workflow**). Your site deploys live to `https://my-project-1693741678304.web.app`.

---

## 5. Connect the Built APK URL to Firebase Remote Control

1. On your GitHub Release page, right-click the attached `.apk` asset and choose **Copy link address** (example: `https://github.com/<username>/<repo>/releases/download/v2.4.0/RainyFocus-v2-v2.4.0-release.apk`).
2. Open the **RainyFocus Official Website** (`public/index.html`, hosted via `firebase deploy --only hosting`) and click **Control** (`Control Center`).
3. Sign in under **Admin Sign-In** with `chamiduharshana613@gmail.com`.
4. Under **App Editor**, select `rainyfocus-v2` (or register another app ID like `xchami-pastpapers-hub` under `apps/{appId}`):
   - Paste the copied GitHub Release `.apk` URL into **Latest APK / Release Download URL**.
   - Update `versionName`, `versionCode`, `changelog`, `forceUpdate`, `maintenanceMode`, `activeThemePreset`, `featureFlags`, and `announcementText`.
   - Click **Publish Live to Firebase** to update both the launch website and all connected **xCHAMi STUDIO** apps immediately.

---

## 6. Creator & Support

- **Studio:** xCHAMi STUDIO
- **Developer:** Chamidu Harshana (A/L Science Stream — Combined Maths, Physics, and ICT)
- **Email:** chamiduharshana613@gmail.com
- **WhatsApp:** +94 74 177 3522
