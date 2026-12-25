<p align="center">
  <img src="docs/assets/eurekatv-banner.png" alt="EurekaTV — Live AI TV Trivia & Scene Insights" width="760" />
</p>

<h1 align="center">EurekaTV</h1>

<p align="center">
  <strong>A Google TV background overlay app that identifies what you're watching and sparks live AI fun facts &amp; scene insights—without ever stealing your remote focus.</strong>
</p>

<p align="center">
  <a href="https://github.com/idan-fun/EurekaTV/releases/latest/download/EurekaTV-v1.0.0-debug.apk"><strong>Download APK (v1.0.0)</strong></a>
  &nbsp;·&nbsp;
  <a href="https://idan-fun.github.io/EurekaTV/"><strong>Live Website &amp; Interactive TV Preview →</strong></a>
</p>

---

## Install Directly on Google TV (No ADB Required)

1. Download **`EurekaTV-v1.0.0-debug.apk`** directly from [GitHub Releases](https://github.com/idan-fun/EurekaTV/releases/latest):
   - **Directly on Google TV:** Open the free **Downloader** app (by AFTVnews) on Google TV and paste:
     `https://github.com/idan-fun/EurekaTV/releases/latest/download/EurekaTV-v1.0.0-debug.apk`
   - **From your phone:** Download the APK and send it to your TV using **Send Files to TV**.
2. When prompted, allow **Install unknown apps** and install **EurekaTV**.
3. Open **EurekaTV**, enable the permissions listed in the Control Center with your TV remote, and try **Demo Mode** right away—or paste your Gemini API key using the **Google TV phone app** remote keyboard.

## What EurekaTV Does

EurekaTV runs quietly in the background on **Google TV / Android TV**, figures out what movie, TV episode, documentary, or YouTube video is playing on your screen, and slides a sleek, 10-foot-readable insight card into the corner of your screen—powered directly by the **Gemini Interactions API v1** (`gemini-helium` or `gemini-3.5-flash-lite`).

### Hybrid Video Identification

1. **MediaSession + Artwork (`MediaSessionTracker`)** — Reads real-time title, episode/subtitle, creator/channel, playback position, and poster artwork from active streaming apps (YouTube, Netflix, Disney+, Prime Video, Plex, Kodi, Spotify).
2. **On-Demand Visual Scene Recognition (`ScreenFrameCapturer`)** — Uses `MediaProjection` to snap a single downscaled frame on demand for Gemini multimodal vision on non-DRM apps (YouTube, Plex, Kodi, browsers, pause menus), releasing the virtual display immediately after each snapshot.
3. **Automatic DRM Black-Frame Detection (`FrameAnalyzer`)** — Detects `FLAG_SECURE` black frames on DRM-protected apps and seamlessly falls back to MediaSession metadata + artwork without wasting vision tokens.
4. **Accessibility Fallback & Remote Shortcut (`TvAccessibilityService`)** — Reads visible titles from apps that omit MediaSession metadata and listens for a configurable double-press remote shortcut (default: **Double-press Info**) to fetch a brand-new insight on demand without blocking single-press remote keys.

### Built for 10-Foot Google TV Ergonomics

- **Zero Focus Stealing**: Uses `TYPE_APPLICATION_OVERLAY` with `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCHABLE` inside Google TV's 5% overscan-safe margins so playback and D-pad navigation are never interrupted.
- **No Repeated Trivia**: Tracks previously displayed facts per video fingerprint and instructs Gemini to deliver a completely fresh angle every time you press the remote shortcut.
- **Spoiler-Free Guardrail**: Toggleable prompt protection keeps endings, character deaths, and plot twists out of your trivia cards.
- **Offline Demo Mode**: Test the floating overlay card on your TV immediately before entering a Gemini API key.

## Optional: Build From Source & ADB Setup

Requires JDK 17+, Android SDK (`compileSdk 35`), and Gradle 8.8+:

```bash
gradle testDebugUnitTest assembleDebug
```

Optional ADB commands to sideload and pre-grant permissions from a computer:

```bash
adb connect <TV_IP_ADDRESS>:5555
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell appops set com.eurekatv.app SYSTEM_ALERT_WINDOW allow
adb shell cmd notification allow_listener com.eurekatv.app/com.eurekatv.app.detection.TvMediaNotificationListener
adb shell am start -n com.eurekatv.app/.ui.MainActivity --es gemini_api_key "YOUR_GEMINI_API_KEY"
```

## License

MIT
