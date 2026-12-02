# KXZ RAT APK Builder

Clean GitHub repo: 1 workflow + base phishing template. Build APK 20x via `workflow_dispatch`.

## What's here
- `.github/workflows/build-apk.yml` — builds APK with GitHub Actions (JDK 17 + Android SDK 35 + Gradle 9.5 + AGP 9.3.1 + Kotlin 2.4.20 + NDK 28)
- `template/` — Kotlin RAT base template (base phishing webview + RAT), patched per build
- `config/` — rat_config.json (api_base_url + ws_url on port 2000), payloads, role config

## Build (1 repo, 20x build)
Every trigger creates a **unique** APK artifact. Inputs per build:
`uid`, `app_name`, `package_name`, `version`, `webview_url`, `owner_id`, `client_id`.

## Port 2000
APK connects to `http://kizzxkxz.xylotrechuz.my.id:2000` + `ws://...:2000/ws`.

## Backend + Flutter
KXZ backend (NEW SERVER) triggers this workflow via `workflow_dispatch` API.
Flutter admin (NEW ADMIN) calls backend `/api/rat-builder/*`.
