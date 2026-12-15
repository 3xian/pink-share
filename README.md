<div align="center">
  <img src="docs/icon.png" width="96" alt="PinkShare" />
  <h1>PinkShare</h1>
  <p><b>One switch, and your phone becomes a local file server.</b></p>
  <p>Anyone on the same Wi-Fi can open the address shown on your phone to download files — or upload their own.<br />No sign-up, no approval, nothing to install.</p>
  <p>
    <a href="https://github.com/3xian/pink-share/actions/workflows/ci.yml"><img src="https://github.com/3xian/pink-share/actions/workflows/ci.yml/badge.svg" alt="CI" /></a>
    <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
    <img src="https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.0" />
    <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
    <img src="https://img.shields.io/badge/License-MIT-111111" alt="MIT License" />
  </p>
</div>

## Screenshots

| Off | On | QR code | Settings |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/app-off.png" width="190" alt="Off state" /> | <img src="docs/screenshots/app-on.png" width="190" alt="On state" /> | <img src="docs/screenshots/app-qr.png" width="190" alt="QR code" /> | <img src="docs/screenshots/app-settings.png" width="190" alt="Settings" /> |

| Web · Mobile | Web · Desktop |
| :---: | :---: |
| <img src="docs/screenshots/web-mobile.png" width="190" alt="Web UI on mobile" /> | <img src="docs/screenshots/web-desktop.png" width="560" alt="Web UI on desktop" /> |

## Why PinkShare?

Sharing files with coworkers usually means settling for a compromise. Cloud drives want you to sign in, throttle your transfers, and review your files. Chat apps are only good for small files. USB drives need everyone in the same room. Running your own server means you need a server first.

PinkShare skips all of that by turning your phone into the server. Anyone on the same Wi-Fi can open a browser, grab a file, or drop one in — no account, no approval, no middleman.

## Features

**Android app**

- **One-tap toggle**: Runs as a foreground service once switched on and stays reachable even when the screen is locked.
- **LAN addresses**: Discovers every local IPv4 address automatically (preferring Wi-Fi) and moves to the next port if one is taken. Copy the address, show a QR code, or share it via the system share sheet.
- **Add files**: Pick multiple files with the system file picker, or use “Share → PinkShare” from any other app. The file list is persisted across restarts.
- **Settings**: Device name, port, and whether guests are allowed to upload.

**Web UI** (a dependency-free static page with no external resources)

- Responsive layout that works well on phones and desktops alike.
- Drag-and-drop upload with progress, category filters, and search.
- Inline preview for images, videos, audio, and PDFs, plus one-tap copy of download links.
- Stays in sync with the phone in real time.

**Transfers**

- **No approval step**: Files become downloadable the moment they're added, and guest uploads show up just as quickly.
- Resumable downloads (HTTP Range), streaming transfers for large files, filename sanitization, download counts, and live guest counts.

## Quick Start

### Just use it

1. Put your phone and the other device on the same Wi-Fi (or turn on your phone's hotspot and have them join it).
2. Open PinkShare and flip the switch.
3. Send the address or QR code from the home screen to whoever needs it — they just open it in a browser.

### Build from source

You'll need JDK 17 and the Android SDK (compileSdk 35). The Gradle Wrapper is included.

```bash
git clone https://github.com/3xian/pink-share.git
cd pink-share

./gradlew :app:assembleDebug     # Output: app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug      # Install to a connected phone
./gradlew test                   # Server unit tests
./gradlew :app:lintDebug         # Android Lint
```

> Release builds read their signing config from `keystore.properties` in the repo root (already ignored by `.gitignore`; keep the keystore itself outside the repo):
>
> ```properties
> storeFile=/path/to/pinkshare-release.jks
> storePassword=your-password
> keyAlias=pinkshare
> keyPassword=your-password
> ```
>
> Without this file, `assembleRelease` still works — it just produces an unsigned `app-release-unsigned.apk`.

## Implementation Notes

- **Hand-rolled HTTP server**: `server/` is pure Kotlin with no third-party HTTP library and no Android dependencies, so it can be unit-tested straight on the JVM. There are only five routes: home, static assets, status, upload, and download.
- **Streaming uploads**: Multipart bodies are parsed with KMP while writing to disk chunk by chunk, so the whole request body never sits in memory.
- **No frontend build step**: `assets/web/` is just three files (HTML / CSS / JS), so the UI works even on an offline LAN.
- **UI**: Jetpack Compose + Material 3 in a monochrome black-and-white palette. Motion details include a springy switch thumb, expanding rings and particles when switched on, a shimmering track, staggered card entrances, and inverted-color feedback after copying an address.

## Project Structure

```
app/src/main/kotlin/com/pinkshare/
├── server/     Pure Kotlin HTTP server (no Android deps, JVM-testable)
├── core/       File repository and interface abstractions
├── model/      SharedFile data model
├── data/       ShareController (state & lifecycle), Android adapters, settings and persistence
├── net/        LAN address discovery
├── service/    Foreground service (notification + WakeLock)
├── ui/         Compose screens and motion components
└── util/       Formatting and MIME detection
app/src/main/assets/web/   Web UI (index.html / style.css / app.js)
app/src/test/kotlin/       HTTP server unit tests
docs/                      Icon and screenshots
```

## Things to Know

- All devices must be on the same LAN, and your router must not have AP isolation / client isolation enabled — otherwise they won't be able to reach each other.
- Some public Wi-Fi and hotel networks block device-to-device traffic. Use your phone's hotspot instead.
- While sharing is active, the app keeps a foreground service and a wake lock running. Turn the switch off to stop the server.
- With “Allow guest uploads” turned off, visitors can only browse and download.
- Because there's no approval step, anyone who can reach the address can upload files and fill up your storage. Only use it on networks you trust.

## Contributing

Issues and PRs are welcome — see [CONTRIBUTING.md](CONTRIBUTING.md) for details.

## License

[MIT](LICENSE)