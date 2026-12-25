<p align="center">
  <img src="docs/assets/eurekatv-banner.png" alt="EurekaTV — Live AI TV Trivia & Scene Insights" width="760" />
</p>

<h1 align="center">EurekaTV</h1>

<p align="center">
  <strong>A Google TV background overlay app that identifies what you're watching and sparks live AI fun facts &amp; scene insights—automatically when you pause or on your chosen timer, with zero Accessibility setup.</strong>
</p>

<p align="center">
  <a href="https://github.com/idan-fun/EurekaTV/releases/latest/download/EurekaTV-debug.apk"><strong>Download APK (v1.2.0)</strong></a>
  &nbsp;·&nbsp;
  <a href="https://idan-fun.github.io/EurekaTV/"><strong>Live Website &amp; Interactive TV Preview →</strong></a>
</p>

---

## Install Directly on Google TV (No ADB, No Accessibility Required)

1. Download **`EurekaTV-debug.apk`** directly from [GitHub Releases](https://github.com/idan-fun/EurekaTV/releases/latest):
   - **Directly on Google TV:** Open the free **Downloader** app (by AFTVnews) on Google TV and paste:
     `https://github.com/idan-fun/EurekaTV/releases/latest/download/EurekaTV-debug.apk`
   - **From your phone:** Download the APK and beam it to your TV using **Send Files to TV**.
2. When prompted, allow **Install unknown apps** and install **EurekaTV**.
3. Open **EurekaTV**, grant **Display over other apps** and **Notification / Media Access** (optional: **Arm Vision**), and try **Demo Mode** right away—or paste your free Gemini API key (`https://aistudio.google.com/api-keys`) using the **Google TV phone app** remote keyboard.

## How EurekaTV Triggers Exact-Moment Insights

- **Exact Video Timestamp Anchor:** Extrapolates your live second-by-second playback position (`H:MM:SS / Duration` & % progress) so Gemini surfaces trivia about the **exact scene happening right now**, while keeping spoilers strictly after your timestamp hidden.
- **On Pause (default ON):** Press **Pause** on your TV remote anytime while watching a movie, show, or YouTube video to get a fresh, non-repeating trivia card for that moment.
- **Periodic Auto-Insights (configurable):** Choose **Off, Every 1 min, 3 min, 5 min, 10 min, or 15 min** in Settings to surface fresh facts automatically while watching.
- **Netflix / DRM Support:** Reads MediaSession + active notification extras, preserves bright pause-HUD text over dark DRM layers, and includes a **Now Watching Pin** in the Control Center when Netflix firmware hides titles via DRM (still automatically synced with Netflix's exact live timestamp & Pause events!).

## Hybrid Video Identification

1. **MediaSession + Artwork (`MediaSessionTracker`)** — Reads real-time title, episode/subtitle, creator/channel, playback timestamp, play/pause state, and poster artwork from active streaming apps (YouTube, Netflix, Disney+, Prime Video, Plex, Kodi, Spotify).
2. **On-Demand Visual Scene Recognition (`ScreenFrameCapturer`)** — Uses `MediaProjection` to snap a single downscaled frame for Gemini multimodal vision on non-DRM apps (YouTube, Plex, Kodi, browsers), releasing the virtual display immediately after each snapshot.
3. **Automatic DRM Black-Frame Detection (`FrameAnalyzer`)** — Detects `FLAG_SECURE` black frames on DRM-protected apps and seamlessly falls back to MediaSession metadata + artwork.

### Built for 10-Foot Google TV Ergonomics

- **Zero Focus Stealing**: Uses `TYPE_APPLICATION_OVERLAY` with `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCHABLE` inside Google TV's 5% overscan-safe margins so playback and D-pad navigation are never interrupted.
- **No Repeated Trivia**: Tracks previously displayed facts per video fingerprint and instructs Gemini to deliver a completely fresh angle each time.
- **Spoiler-Free Guardrail**: Toggleable prompt protection keeps endings, character deaths, and plot twists out of your trivia cards.
- **Direct Gemini Interactions API v1**: Calls `gemini-helium` or `gemini-3.5-flash-lite` directly from the TV with `store: false`.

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
