# Klima — weather, where you stand

**Klima** (formerly Céu) is a personal weather app for **Android, Windows and Linux** that shows the forecast as a living scene of the place you are in: a character walks in dressed for the weather, local monuments stand in the background, and rain, snow, wind and fog follow the real intensity outside.

No account, no ads, no tracking. Free data sources only, no API key needed.

## What makes Klima different

- **A character dressed for the weather.** When the app opens, a customisable 3D character (man or woman, skin tone, hair style and colour, beard, clothing colour) walks in from the side and settles into the scene. The outfit follows **9 temperature bands**, from parka, scarf and snow boots below −5 °C to shorts, sandals and a sun hat above 32 °C, with modifiers for rain (umbrella, yellow wellies), snow, strong wind and night.
- **The monuments of where you are.** The background scene is built around local landmarks chosen by proximity, so Coimbra looks like Coimbra and Viseu looks like Viseu, with day, sunset and night versions.
- **Weather intensity that matches reality.** Rain, snow, wind and fog are scaled by the actual measured intensity: drizzle is a shimmer in the air, a downpour fills the ground with puddles and rings, heavy snow builds a thick mantle with drifts and footprints.
- **Commemorative dates, automatically.** Klima knows holidays and celebration days for 129 countries (330 events), including movable feasts and municipal days, and dresses the scene for them based on your location. One setting turns it on or off; nothing to configure per country.
- **Liquid Glass bottom bar.** The navigation bar has a glass selection bubble in the spirit of iOS: it sits as a dark pill inside the bar, rises and inflates when you press or drag it, letters bend and stretch as they cross its rim, and it falls back into place when you let go.

## Features

- **Now and the days ahead:** current temperature and condition, comparison with yesterday, 14-day forecast, next 48 hours (tap an hour for its details), rain in the next 2 hours in 15-minute steps, and the best window of the day to go out.
- **Detail cards** you can reorder, hide and resize in Settings: air quality by pollutant and by hour, pollen by species, UV with sun-protection hours, golden hour, wind, pressure with trend, visibility and fog, feels-like in sun vs shade, severe thunderstorm risk, fire risk, snow (on the ground, new snow, snow line), sea and beach, drought and soil moisture, accumulated rain, wellbeing indices (mosquito, migraine, asthma), the Moon, starry night (planets, meteors, the International Space Station), aurora borealis and recent earthquakes.
- **Context:** "normal for the season" against 30 years of data, and a time machine showing the weather on any past date.
- **Full-screen map** with rain radar, animated wind and temperature.
- **Model comparison:** ECMWF, ICON, GFS and Météo-France side by side.
- **Optional notifications:** rain soon, orange/red weather warnings and a morning summary. On Android the widget code posts them even with the app closed; on desktop the app itself does.
- **Share** the weather as an image, **back up** places and settings (export/import a file), and an offline cache per place, so switching cities without a network shows the last data for that city.
- **Looks:** animated monument scenes, a classic drawn style or Liquid Glass cards, temperature in the corner or centred, gothic scene, sky-only scene.

## Download and install

Every push to `main` builds all platforms and publishes them in **Releases** as version `0.1.N` (only the newest release is kept). Fixed links, always the latest version:

- **Android:** https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-Android.apk
- **Windows:** https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-Windows-instalador.exe
- **Linux (any distribution):** https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-Linux.AppImage
- **Linux (Debian/Ubuntu/Mint/Pop!_OS):** https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-Linux.deb
- **KDE Plasma 6 widget:** https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-KDE.plasmoid

Asset names still carry the old name and will follow the Klima rename.

On Android, add this repository in **Komi Store** or **Obtainium** and updates arrive on their own. The APK is signed with the test key in `android-assinatura/` so updates install over the previous version; that key is public in this repository, so it is for personal distribution, not for store publishing.

## Languages

English by default. Change it in **Settings → Language**: English, Português, Español, Deutsch or Polski. The Android widgets mirror the language chosen in the app, the KDE plasmoid has its own language setting, the Windows installer offers a language selector, and the Linux helper script follows the system language. Weather warning texts from IPMA (Portugal) arrive in Portuguese from the API and are shown as received.

## Privacy

Klima has no account, no ads and no analytics or tracking. Settings, places and cached forecasts stay on your device (with export/import backup). To fetch a forecast, the app sends the coordinates of the place you are viewing to the weather and geocoding providers listed below, and nothing else.

## Data sources (all free, no API key)

| What | Source |
|---|---|
| Main forecast (automatic best match or ECMWF IFS 9 km) | Open-Meteo |
| Model comparison (ECMWF, ICON, GFS, Météo-France) | Open-Meteo |
| Rain every 15 min, next 2 h | Open-Meteo (`minutely_15`) |
| Air quality and pollen | Open-Meteo Air Quality |
| Yellow/orange/red warnings | IPMA in Portugal; MeteoAlarm (European network) elsewhere |
| History, "normal for the season", time machine | Open-Meteo Archive (ERA5, since 1940) |
| Sea and beach (waves, water temperature) | Open-Meteo Marine |
| Aurora borealis (Kp index) | NOAA SWPC |
| Recent earthquakes | USGS / EMSC |
| City name from GPS | BigDataCloud (fallback: OpenStreetMap Nominatim) |
| City search | Open-Meteo Geocoding |

## Android home-screen widgets

`android-widget/` holds the native widgets (Kotlin + layouts + icons); the workflow copies them into the generated Android project and registers them in `AndroidManifest.xml`.

- Seven types: **Mini**, **Now** and **Compact** (start at 2×1) and **Scene**, **Next hours**, **Next days** and **Clock** (start at 2×2). All adapt to the size you give them (small/medium/large layout chosen by real size) and shrink down to 1×1.
- The app writes the location and chosen language to `ceu-widget.json`; the widget fetches the forecast from Open-Meteo every 30 minutes, or when you tap the refresh icon.
- Widgets have no language of their own: they always mirror the language chosen in the app (English if none is saved yet). Widget names in the Android picker are fixed at install time.

## How it is built

- **Tauri 2 + Rust:** one codebase produces the Android APK, the Windows installer and the Linux packages (AppImage/.deb).
- **No-build frontend** (`src/index.html`, plain HTML + JS, Three.js embedded for the 3D character): this is where the visuals and sections live.
- **Rust** (`src-tauri/src/lib.rs`): makes the internet requests (no CORS limits) and reads the phone GPS (geolocation plugin).

Each push to `main` runs GitHub Actions (`.github/workflows/compilar.yml`), which builds the signed APK, the Windows installer, the Linux packages and the KDE plasmoid, publishes them in Releases as `0.1.N` and deletes older versions.

### Project structure

```
src/index.html                 # the whole app (visuals, charts, logic, 3D character)
src-tauri/
  tauri.conf.json              # name, identifier, window
  Cargo.toml                   # Rust dependencies
  src/lib.rs                   # http_get + GPS
  capabilities/                # permissions (mobile.json = GPS)
  icons/icon.png               # base icon (the rest are generated in Actions)
android-widget/                # native Android home-screen widgets
android-assinatura/            # APK test signing key
kde-plasmoid/                  # KDE Plasma 6 desktop widget
linux/atualizar-ceu            # installs/updates the AppImage and KDE widget on Linux
```

### Run it on your computer

1. Install Rust and the Tauri 2 prerequisites.
2. `npm install`
3. `npx tauri icon src-tauri/icons/icon.png`
4. `npm run dev`
