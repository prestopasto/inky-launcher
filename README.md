# Inky Launcher (BOOX Palma 3)

A strict 1-bit monochrome Android 16 launcher built for the **BOOX Palma 3** (6.13" E Ink Carta, 824 × 1648, 300 PPI).

## Architecture

- **Top Widget Deck** with Today, Reading, Audio, Agenda and two optional weather layouts
- **28-slot Individual A–Z + `#` Thumb Rail** anchored strictly below the Widget Deck with expanded neighbor hitboxes, optional installed-only density, fixed-position e-ink loupe (zero ghost trail), 1:1 scrubbing, and 150 ms dwell app preview
- **Bottom-aligned Thumb Zone** with pinned apps, divided ~48dp Action Launcher-style Covers (`| ◢`), and `‹ Prev | Next ›` letter recovery
- **4 separate Android `View` hosts** (`WidgetDeckView`, `ThumbZoneView`, `ThumbRailView`, `FixedLoupeView`) so BOOX per-View Onyx EPD refresh modes can target fast vs. quality regions independently
- **Volume-key navigation + audio safety**: short press moves focus, long-press Vol− launches, long-press Vol+ returns Home, and keys release back to system volume automatically when media is playing
- **Standalone `QuickNoteActivity`**: exported so the Palma 3's left programmable button can launch it directly
- **Built-in Day-1 Device Spike** (`DeviceSpikeActivity`, reachable from Search / Settings): inspects real `densityDpi`, computed rail slot size in mm, `ROLE_HOME` status, live hardware `KeyEvent` codes, Onyx `EpdController` reflection availability, and stylus `TOOL_TYPE_STYLUS` input

## Time and weather

In **Manage Widgets**, choose **Add Widget** and select **Desk clock** or **Next six hours**. Tap the widget to set a city and temperature unit. Both layouts share the same location. Times follow the device time zone.

Weather comes from [MET Norway Locationforecast](https://api.met.no/weatherapi/locationforecast/2.0/documentation) under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Inky rounds temperatures, optionally converts to Fahrenheit and draws its own weather symbols. City lookup uses the device geocoding service. Direct forecast requests disclose the selected coordinates and IP address to MET Norway. No GPS permission is needed.

Before using the service, the person responsible for the app must read and accept [MET Norway’s terms](https://api.met.no/doc/TermsOfService). The weather request User-Agent links to this repository. Please use [GitHub Issues](https://github.com/prestopasto/inky-launcher/issues) to contact the maintainer. Plan for a caching proxy as usage grows. The provider limit applies across installations.

## Build & Install

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew installDebug
```

## Design Docs

- [Design Specification](docs/design-spec.md)
- [Interactive Palma 3 Prototype](docs/palma3-launcher-mockup.html)
