# Slate Launcher (BOOX Palma 3)

A strict 1-bit monochrome Android 16 launcher built for the **BOOX Palma 3** (6.13" E Ink Carta, 824 × 1648, 300 PPI).

## Architecture

- **Full-width Top Widget Deck** (`Today`, `Continue Reading`, `Audio`, `Agenda`)
- **28-slot Individual A–Z + `#` Thumb Rail** anchored strictly below the Widget Deck with expanded neighbor hitboxes, optional installed-only density, fixed-position e-ink loupe (zero ghost trail), 1:1 scrubbing, and 150 ms dwell app preview
- **Bottom-aligned Thumb Zone** with pinned apps, divided ~48dp Action Launcher-style Covers (`| ◢`), and `‹ Prev | Next ›` letter recovery
- **4 separate Android `View` hosts** (`WidgetDeckView`, `ThumbZoneView`, `ThumbRailView`, `FixedLoupeView`) so BOOX per-View Onyx EPD refresh modes can target fast vs. quality regions independently
- **Volume-key navigation + audio safety**: short press moves focus, long-press Vol− launches, long-press Vol+ returns Home, and keys release back to system volume automatically when media is playing
- **Standalone `QuickNoteActivity`**: exported so the Palma 3's left programmable button can launch it directly
- **Built-in Day-1 Device Spike** (`DeviceSpikeActivity`, reachable from Search / Settings): inspects real `densityDpi`, computed rail slot size in mm, `ROLE_HOME` status, live hardware `KeyEvent` codes, Onyx `EpdController` reflection availability, and stylus `TOOL_TYPE_STYLUS` input

## Build & Install

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew installDebug
```

## Design Docs

- [Design Specification](docs/design-spec.md)
- [Interactive Palma 3 Prototype](docs/palma3-launcher-mockup.html)
