# Reel Monster

A cute monster bubble that floats over Instagram and YouTube, counts every Reel or Short you watch, and grows and cracks jokes as the count rises. Open the app to see today's count, the time you lost, and the last 7 days.

Java 21, no Kotlin, no network access, no third-party libraries beyond AndroidX and Material.

## Features

- Floating monster bubble. Drag it, and it snaps to the nearest screen edge.
- Counts each new Reel (Instagram) or Short (YouTube) automatically.
- The monster grows and changes its face as the count rises, and says funny lines in a speech bubble.
- Dashboard: today's count, time lost (an estimate), and a 7-day bar chart.
- The monster appears only while Instagram or YouTube is on screen. A setting can show it everywhere.
- Counts survive app restarts and reboots, and a new day starts at zero.
- Everything stays on your phone.

### Monster stages

| Reels today | Stage | Look |
|---|---|---|
| 0 to 9 | Snack | violet, smiling |
| 10 to 24 | Chubby | orchid, rosy cheeks, grin |
| 25 to 49 | Tired | magenta, droopy eyes, flat mouth |
| 50 to 99 | Frantic | red, wide eyes, open mouth |
| 100+ | The Scroll | dark body, glowing eyes, wavy mouth |

## Requirements

- Android 8.0 (API 26) or newer.
- Instagram and/or YouTube installed.
- Permissions you grant yourself: display over other apps, an accessibility service, and (Android 13+) notifications.

## Install

The app is not on the Play Store, so you install the APK yourself.

1. Download the APK from the GitHub Actions run (see [Build](#build)). Artifacts arrive as a zip, so **extract it first** and install the `.apk` inside.
2. Allow "Install unknown apps" for the app you open the file from.
3. If Google Play Protect or your phone's scanner blocks the install ("This app uses sensitive data", or "App not installed"), see [Troubleshooting](#troubleshooting).

### First-time setup

Open Reel Monster. The **Setup** card shows what is missing, and each row has a button to fix it.

1. **Display over other apps**: tap Fix and allow it for Reel Monster.
2. **Accessibility**: tap Open settings, find **Reel Monster** under installed apps, and turn it on.
   - On Android 13 and newer the toggle may be greyed out for sideloaded apps. Go to Settings → Apps → Reel Monster → ⋮ (top right) → **Allow restricted settings**, then try again.
3. **Monster bubble**: tap Start monster.
4. **Battery optimization** (recommended): tap Fix and allow it. Some phones (Xiaomi, Oppo, Vivo, OnePlus, Huawei, Samsung) stop background apps aggressively. Set the app's battery mode to "Unrestricted" or "No restrictions" and enable "Autostart" if your phone has it. Steps for many phones are at https://dontkillmyapp.com

Then open Instagram Reels or YouTube Shorts and start swiping.

## Using the app

- **Tap** the monster for a playful line. **Drag** it anywhere, and it snaps to an edge. **Long-press** it to write a screen dump to the debug log (useful after an app update).
- **Settings** screen:
  - Show or hide the monster. Reels are still counted while it is hidden.
  - Show the monster everywhere, not just over Instagram and YouTube.
  - Reset today's count.
  - Battery optimization status.
- The **Stop** button in the notification turns the monster off until you switch it on again in the app.

## How it works

| Need | Mechanism |
|---|---|
| Floating bubble | `SYSTEM_ALERT_WINDOW` overlay (`TYPE_APPLICATION_OVERLAY`) owned by a foreground service |
| Knowing which app is in front | An `AccessibilityService`, in two modes: idle (window changes only) and active (scroll, select, content events while Instagram or YouTube is open) |
| Counting a new reel | `ReelDetector`: checks that a Reels or Shorts screen is visible, then counts when the reel's identity changes or, as a fallback, on a swipe-sized scroll with a debounce |
| Storage | Room (SQLite), one row per day |
| Dashboard | `LiveData` from Room, a custom `WeekChartView` |

### Time lost

Each reel gets a provisional 25 seconds when it appears. When the next reel arrives within 5 minutes, the previous credit is corrected to the real gap, capped at 120 seconds so a paused reel does not inflate the total. This is an estimate, not a stopwatch.

### Privacy

- The app reads only the screen structure of Instagram and YouTube: view IDs, class names and hashes. It never stores or sends captions, usernames or messages.
- Window-change events from other apps reach the accessibility service, but only the package name is read, to know when you left Instagram or YouTube.
- No network permission. Data lives only in the app's local database.

## Project layout

```
ReelMonster/
├── settings.gradle, build.gradle, gradle.properties
├── .github/workflows/build-apk.yml
└── app/
    ├── build.gradle
    └── src/main/
        ├── AndroidManifest.xml
        ├── res/ (layouts, strings, colors, themes, xml/accessibility_service_config.xml, drawables)
        └── java/com/example/reelmonster/
            ├── App.java
            ├── ui/        MainActivity, DashboardViewModel, WeekChartView,
            │              SettingsActivity, DebugLogActivity
            ├── overlay/   OverlayService, OverlayLauncher, BootReceiver,
            │              MonsterView, MonsterStage, SpeechBubble
            ├── tracking/  ReelAccessibilityService, ReelDetector, DetectorRules,
            │              ReelCounter, SessionTracker, ForegroundTracker
            ├── data/      AppDatabase, DailyStats, StatsDao
            └── util/      FunnyLines, TimeFormat, DiscoveryLog, Prefs, BatteryHelper
```

## Build

### With GitHub Actions

Push to `main` (or run the workflow by hand from the Actions tab). Each run uploads two artifacts:

| Artifact | Installs on a phone? |
|---|---|
| `ReelMonster-debug` (`app-debug.apk`) | Yes |
| `ReelMonster-release-unsigned` | No. Android refuses unsigned APKs |

Debug builds from GitHub get a different signing key on every run, so you cannot install a new build over an old one. **Uninstall the old app first**, which clears its stats. A fixed release keystore removes this limitation.

### Locally

1. Android Studio (Ladybug or newer), with Settings → Build Tools → Gradle → Gradle JDK set to 21.
2. Open the project folder and let Gradle sync.
3. Run on a real phone with USB debugging on. Emulators don't have a usable Instagram or YouTube.

From the command line: `gradle assembleDebug` (Gradle 8.9), and the APK appears in `app/build/outputs/apk/debug/`.

If the Java 21 language level causes trouble, change both `VERSION_21` lines in `app/build.gradle` to `VERSION_17`. Nothing in the project needs Java 21 features.

## Keeping detection working

Instagram and YouTube change their view IDs with app updates. All IDs and thresholds live in one file, `tracking/DetectorRules.java`.

If the counter stops working after an update:

1. In `DetectorRules.java`, set `DISCOVERY_LOGGING = true` and install the new build.
2. Open the debug log (button on the dashboard) and tap **Clear**.
3. Open Reels or Shorts, swipe about 5 reels, and **long-press the monster** once while a reel is on screen.
4. Tap **Copy** in the debug log. The first line shows your Instagram and YouTube versions, and the `TREE(MANUAL)` block lists the visible view IDs.
5. Update `DetectorRules`:
   - `surfaceIds`: IDs visible on Reels or Shorts but nowhere else.
   - `identityIds`: IDs whose text changes from reel to reel (author, caption).
   - `excludeIds`: IDs visible only on non-reel screens. Leave it empty if unsure. An ID that also appears on Shorts blocks all counting.
6. Set `DISCOVERY_LOGGING` back to `false`.

How to read the `EVAL` lines:

| You see | Meaning |
|---|---|
| No `EVAL` lines after a swipe | The swipe produced no event the detector reacts to. Try `contentChangeTriggers = true` for that app |
| `surface=false` on a Reels screen | The `surfaceIds` are wrong |
| `excluded=true` on a Reels screen | An exclude ID is too broad |
| `identityNodes=0` | Counting falls back to swipe detection. It works, but is less precise |

## Troubleshooting

| Problem | Fix |
|---|---|
| "App not installed" or "package appears to be invalid" | Install the debug APK, not the unsigned one. Extract the zip first. Uninstall any older copy with a different signature |
| "This app uses sensitive data" block, then "App not installed" | Play Protect or a phone-maker scanner is blocking it. In the Play Store open Play Protect → settings and turn off app scanning for the install. Samsung: turn off Auto Blocker. Xiaomi: turn on "Install via USB". Or install over USB with `adb install -r app-debug.apk` |
| Accessibility toggle is greyed out | Settings → Apps → Reel Monster → ⋮ → Allow restricted settings |
| Monster never appears | Check Accessibility is on and the monster is switched on. Try Settings → Show everywhere to separate overlay problems from foreground-detection problems |
| Counter stays at 0 | Follow [Keeping detection working](#keeping-detection-working) |
| Normal videos or the home feed add to the count | An ID in `surfaceIds` is too broad. Use the debug log to find a more specific one, or add an `excludeIds` entry |
| Monster disappears after a while | The phone is killing the app. Apply the battery settings above |
| Dashboard crashes on open | Make sure the layout's `ScrollView` has exactly one direct child |

## Known limitations

- **Instagram rules are unverified.** They were written without testing on a real Instagram install. YouTube Shorts is the tested path. Run the steps in [Keeping detection working](#keeping-detection-working) for Instagram to get it working.
- Swiping to a previous reel counts as a new reel.
- A reel flicked past in under about 350 ms may not be counted.
- Force-stopping the app turns the accessibility service off on most phones, and you re-enable it in Settings.
- Starting the bubble from the background can be refused by Android 12 and newer unless the app is exempt from battery optimization.
- The overlay and accessibility permissions make the app unsuitable for Google Play. It is meant to be sideloaded.

## License

Add the license of your choice here.