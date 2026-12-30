<div align="center">

<img src="docs/icon.svg" width="110" alt="Usage Tracker icon">

# Usage Tracker

**Know where your screen time goes.**

[![Build APK](https://github.com/mepankaja/Android_usage/actions/workflows/build.yml/badge.svg)](https://github.com/mepankaja/Android_usage/actions/workflows/build.yml)
![Android](https://img.shields.io/badge/Android-10%2B-FF7A18)
![Kotlin](https://img.shields.io/badge/Kotlin-1.9-9B6DFF)
![Offline](https://img.shields.io/badge/Internet-not%20required-22D3EE)

</div>

## ✨ Features

| Screen | What you get |
|---|---|
| 🏠 **Home** | Screen time ring, unlocks, opens, data, battery, hourly chart, top apps |
| 📱 **Apps** | Sort by time, opens or data; tap for full details |
| 🛡️ **Limits** | Block apps for 15 minutes to 24 hours, or permanently |
| 🕘 **History** | Recent sessions for today or 7 days |
| ⚙️ **Settings** | Preferences, permissions and device info |

## 🎨 Design

Dark glass-style cards, orange accent, custom two-tone icons and a floating dock.

## 📦 Install

1. Open **[Actions](https://github.com/mepankaja/Android_usage/actions)** and pick the latest successful **Build APK** run.
2. Download `usage-tracker-apk`, unzip it and install the APK.

## 🔐 Setup

| Step | Where |
|---|---|
| Allow **Usage access** | Tap the card on first launch |
| Turn on blocking *(optional)* | Limits → Blocking service |
| If Android 13+ blocks that switch | App info → ⋮ → Allow restricted settings |

Everything stays on your phone. The app has no internet permission.

## 🛠️ Build locally

Needs JDK 17, Android SDK 34 and Gradle 8.7.

```bash
gradle assembleDebug
```

## ⚠️ Limitations

- Blocking stops if the accessibility service is off or the app is force-stopped.
- Android does not give normal apps per-app battery use.
- History comes from Android and only goes back a few days.

## 🗺️ Roadmap

- [ ] Custom block duration
- [ ] Stored long-term history
- [ ] Light theme
- [ ] Jetpack Compose UI

To enable APK builds, copy `docs/build.yml` to `.github/workflows/build.yml`.

Original plan: [docs/PLAN.md](docs/PLAN.md)

---

<div align="center">Made by <a href="https://github.com/mepankaja">Pankaja Meher</a></div>
