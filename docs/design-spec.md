# Palma 3 E-Ink Launcher — Design Specification (Slate v2)

*Incorporates hardware/AOSP Android 16 architecture review and e-ink ergonomics refinements.*

## 1. Target Hardware & Platform Realities

Built specifically for the **BOOX Palma 3**:

| Spec | Value | Design Implication |
| :--- | :--- | :--- |
| Display | 6.13" monochrome E Ink Carta, 824 × 1648 (2:1), 300 PPI | High sharpness for ungrouped A–Z rail glyphs (~54 px / ~4.6 mm per slot; verify exact `densityDpi` on device). |
| Connectivity | Wi-Fi + Bluetooth (no cellular data) | Weather and remote data go stale offline—always show an `"as of HH:MM"` timestamp when cached. |
| Refresh | BOOX Super Refresh (BSR) + per-View Onyx EPD modes | Split major UI regions into **separate Android `View` hosts** so fast refresh applies only to the scrub loupe while lists stay crisp. |
| OS | Android 16 (API 36) | `ACTIVITY_TYPE_HOME` is exempt from AOSP's 200dp `systemGestureExclusion` cap—**only when set as default Home**. Test edge scrubbing as the active default launcher; keep a slight edge-inset fallback if BOOX overrides gestures. |
| Physical Controls | Right Volume / Page-Turn keys, Left programmable Function key, optional InkSense Plus stylus | Volume keys drive full focus + launch navigation when silent and release to system volume when audio plays. Left key is BOOX-mapped at the system level, so expose **Quick Note as a standalone launchable Activity**. |

---

## 2. Layout Architecture — Slate Split-Deck

```
┌───────────────────────────────┐
│                   Wi-Fi  84%  │  <- Hide duplicate status clock on Today tab
├───────────────────────────────┤
│  3:25                 54°     │
│  Saturday, Dec 26   as of 2:30│  <- FULL-WIDTH TOP WIDGET DECK (~32%)
│  ───────────────────────────  │     Built-in monochrome widgets +
│  3:00 PM  Dentist · Oak St    │     later Android AppWidgetHost
│  5:30 PM  Pick up groceries   │
│ [ Today | Reading | Audio |Agenda]
├───────────────────────────┬───┤
│                           │ ★ │  <- 28-SLOT RAIL STRICTLY BELOW WIDGET
│   (fixed loupe appears    │ A │     100% inside one-handed thumb reach
│    in calm space above    │ B │     Pure white/black (no grey fills)
│    pins during scrub)     │ · │     Empty letters expand neighbor hitboxes
│                           │ · │
│   THUMB ZONE (~58%)       │ · │
│   Bottom-aligned pins OR  │ · │
│   bottom-aligned letter   │ Z │
│   results + ‹ R | T ›     │ # │
├───────────────────────────┴───┤
│  Search │ Recent │ Quick Note │  <- Configurable dock (Refresh on Fn key)
└───────────────────────────────┘
```

---

## 3. Individual A–Z + `#` Thumb Rail (Below Widget Deck)

### Geometry & Hitbox Expansion
- **Strictly Below the Widget Box**: Anchoring the entire rail below the Widget Deck gives top widgets the full `824 px` screen width (crucial for standard Android `AppWidgetHost` sizing) and places every letter from `★` to `#` inside natural one-handed thumb reach (~79 mm vertical span on the 6.13" screen).
- **28 Fixed Slots (`★`, `A`–`Z`, `#`)**: `#` collects digits, symbols, and non-Latin names. Configurable sort rules support ignoring leading articles (e.g., *"The New York Times"* under `N` or `T`).
- **Expanded Neighbor Hitboxes**: Because 28 slots in the lower ~58% average ~2.8 mm each (~33 px at 300 PPI), **all 28 glyphs stay at fixed positions while empty letters delegate their touch area to the nearest populated neighbor**, and an optional **Installed-only** rail setting hides empty letters to enlarge slots to ~4 mm.
- **No Double-Tap-to-Home**: Tapping an already-active letter does *not* bounce back Home (e-ink latency causes accidental double-taps). Use `★`, system Back, or long-press Volume Up to return Home.
- **Clean Reset on Leave**: Reset active selection to `★` in `onStop()` so returning Home paints once instead of flashing the prior letter first.

### Fixed-Position Loupe & Direct 1:1 Scrubbing
- **Zero Ghost Trails**: Pin the **E-Ink Loupe** to a single fixed rectangle in the calm space at the top of the Thumb Zone so every scrub update redraws the exact same pixels without leaving a trail.
- **Finger-Down Activation & 1:1 Tracking**: Show the fixed loupe immediately on pointer-down so any slightly missed tap naturally turns into a gentle corrective slide before release. Because the entire rail already lives below the widget box in comfortable thumb reach, scrubbing uses direct 1:1 finger tracking (no artificial stretch gain needed).
- **150 ms Dwell Preview**: Holding on a letter for ~150 ms expands the fixed loupe to preview matching apps (`K · Keep, Kindle, Kobo, KOReader`). *(Future v1.1 enhancement: slide inward onto a previewed app and release for one-stroke Quickdrawer launch.)*
- **Bottom-Aligned Results + Neighbor Jump**: Filtered letter results stay strictly below the Widget Deck (minimal partial refresh), anchor to the **bottom** of the Thumb Zone, and include `‹ Prev | Next ›` populated-letter buttons in the header so a 1-letter miss costs one easy tap.

---

## 4. Top Switchable Widget Deck

### Switching & Hygiene
- **Tabs by Default**: Up to 4 widgets render as direct-access tabs (`Today`, `Reading`, `Audio`, `Agenda`). Above 4 slots, switch automatically to the compact `‹ Name · 2/5 ›` pager.
- **Touch Safety**: Restrict horizontal flick-to-switch strictly to built-in widgets so hosted third-party Android widgets never lose horizontal touches.
- **Calm, Never Auto-Rotating**: Never auto-cycle widgets and never let Audio hijack the active tab—indicate active playback with a quiet dot (`Audio •`).
- **Battery Hygiene**: Tick the clock only while the launcher is visible; refresh stale calendar/weather data on resume. Verify on-device whether any sleep/screensaver mode leaves the launcher visible (avoid displaying a frozen clock).

### Built-In Monochrome Widgets (Backed Only by Real Android Data)
1. **Today (Default)**:
   - Suppresses duplicate status-bar clock while active.
   - Displays crisp time, date, cached weather + `"as of HH:MM"` timestamp, and up to two upcoming events with **absolute start times** (never stale relative labels like `"in 15m"`).
   - Graceful empty states for missing Calendar/Location permission, no remaining events (rolls over to `"Tomorrow"`), all-day events, and ellipsized long titles.
2. **Reading ("Continue Reading")**:
   - No unavailable Kindle progress APIs. Shows the last-used reading app (`UsageStatsManager` or launcher-tracked launch history) with a `Resume` action and quick launchers for sibling reading apps.
   - Optional future adapter for local-file progress where openly stored (e.g., KOReader `.sdr` metadata).
3. **Audio**:
   - Powered by `MediaSessionManager` (requires Notification Listener permission). Static `−15s`, `Play/Pause`, `+30s` buttons—no animated progress bars or equalizers.
4. **Agenda**:
   - Upcoming `CalendarContract` events plus lightweight local launcher tasks.

### Third-Party Android Widgets (`AppWidgetHost` — Phase 2)
- Ship after built-ins are rock solid; label clearly as *"Third-party widget (may ghost)"*.
- Attach/bind only the currently visible widget slot and coalesce rapid `RemoteViews` updates.
- Pass exact deck pixel dimensions; handle bind consent, configuration activities, and uninstalled providers.
- Per-widget rendering modes: **Original**, **High Contrast**, and **Invert**.

---

## 5. Bottom Thumb Zone, Covers, Hardware Keys & Stylus

### Pinned Apps & Action Launcher Covers (`◢`)
- **Honest Metadata**: Pinned rows stay clean and blank by default—showing badges only where a real Android source exists (e.g., approximate NotificationListener unread count, or active `MediaSession` indicator).
- **Proper 48dp Cover Target**: Each Cover row separates its right ~48dp edge with a vertical rule and `◢` mark (plus long-press anywhere on the row) to snap open the Cover folder cleanly without animation.

### Volume Key Navigation & Audio Safety
- **Zero Idle Focus**: No inverted black focus bar is shown on Home until a hardware key is pressed (avoids visual noise and stale ghosting).
- **Key Map (when no audio is actively playing)**:
  - **Short-press Volume Up / Down**: Step focus up/down; stop at list ends on Home; step across populated letters when browsing A–Z so keys can browse the entire library.
  - **Long-press Volume Down**: Launch the focused app.
  - **Long-press Volume Up**: Return Home and clear focus.
- **Audio Pass-Through**: While media is actively playing, release Volume Up / Down back to Android system volume automatically (configurable toggle).

### Left Function Key, Dock & InkSense Plus Stylus
- **Standalone Quick Note Activity**: Export `QuickNoteActivity` as an explicit launcher/shortcut target so the user can map BOOX's left hardware button directly to Quick Note (or map BOOX's native Full Refresh to the left key).
- **Configurable Dock**: Default `Search | Recent | Quick Note` (`Recent` shows the last 3 launched apps, frozen while Home is visible so targets never shift; `Search` handles forgotten app names; any slot can be swapped for `Refresh` if not bound to the left key).
- **Additive Stylus Experience**: InkSense Plus is sold separately—never require it. When present, detect `MotionEvent.TOOL_TYPE_STYLUS` on empty widget space to start Quick Note on pen-down using Onyx's raw inking path (`TouchHelper` / raw drawing API) with per-stroke autosave and palm rejection.

---

## 6. E-Ink Rendering Rules & Android 16 Architecture

### Strict Monochrome Rules
1. **No Grey Fills on Fast Surfaces**: The A–Z rail, scrub highlights, and active taps use **pure white, pure black, and hairline rules only**—zero mid-grey fills that dither or ghost in fast EPD modes.
2. **Zero Motion Everywhere**: Set `LocalIndication = null` (no ripples), `LocalOverscrollConfiguration = null` (no stretch glow), `snap()` animations, and disable focus-ring transitions.
3. **Per-View EPD Refresh Isolation**:
   - Root layout is a lightweight Android `ViewGroup` containing **4 separate `ComposeView` hosts**: `WidgetDeckView`, `ThumbZoneView`, `ThumbRailView`, and `FixedLoupeView`.
   - Wrap BOOX hidden `EpdController` calls behind an `EpdRefreshController` interface with a clean no-op / 120ms negative-flash fallback.
   - Use fast mode on `FixedLoupeView` while scrubbing, quality mode on `ThumbZoneView` on commit, and automatic GC16 cleanup every `N` swaps (tunable) or on idle.
4. **Always Keep Escape Hatches**: Provide permanent access inside launcher settings/search to **BOOX Settings**, **Front Light controls**, **Stock Launcher**, and a **"Missing an app?"** tip explaining BOOX's app-freezing behavior.

---

## 7. Build Plan (Phased)

1. **Phase 0 — Day-1 Palma 3 Device Spike**:
   - Verify Android 16 firmware permits setting & retaining a third-party default Home launcher.
   - Read real `DisplayMetrics` (`densityDpi`, usable insets) and test `ACTIVITY_TYPE_HOME` full-height edge-gesture exclusion.
   - Verify Volume key events, left Function key behavior, BOOX frozen-app visibility via `LauncherApps`, and per-View `EpdController` calls.
2. **Phase 1 — Rail & Navigation Ergonomics**:
   - Implement 28-slot rail with expanded neighbor hitboxes, lowered-rail mode, fixed loupe + 150ms dwell preview, relative scrub gain, and bottom-aligned results with `‹ Prev | Next ›`.
   - Benchmark 50 random one-handed letter targets (goal: ≥ 95% first-release accuracy).
3. **Phase 2 — Core Slate Launcher**:
   - Pinned apps, 48dp divided Covers, hardware-key commit + audio volume release, Search & frozen Recent modal, Today + Continue Reading + Audio + Agenda built-in widgets.
4. **Phase 3 — Quick Note & Third-Party Widgets**:
   - Standalone `QuickNoteActivity` with Onyx raw ink + `TOOL_TYPE_STYLUS` deck capture; optional `AppWidgetHost` slots; optional one-stroke rail launch.
