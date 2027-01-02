# Klima — weather, by climate code

**Klima** is a personal weather app for **Android, Windows and Linux** built around a simple, beautiful idea from 1884: every place on Earth has a climate code, and that code tells you how to live there.

No account, no ads, no tracking. Free data sources only, no API key needed.

## The Köppen idea

In 1884 the German-Russian climatologist **Wladimir Köppen** divided the world's climates into letter codes, A to E, refined ever since as the Köppen-Geiger classification still used by scientists today. The word *klima* itself is Greek for "inclination": the tilt of the sun's rays over latitude bands that Ptolemy already drew as seven *klimata*.

Klima computes the **real Köppen code of the city you are looking at** from 30 years of climate normals (1961–1990 monthly temperature and precipitation from the Open-Meteo archive, the classic reference period behind the Köppen maps) and puts it at the centre of the design. Each letter means something:

- **First letter, the climate family:** A tropical, B arid, C temperate, D continental, E polar.
- **Second letter, the rain pattern:** `f` rain all year, `s` dry summer, `w` dry winter.
- **Third letter, the summer:** `a` hot, `b` warm, `c` cool.

So **Coimbra and Viseu are Csb** (temperate, dry warm summer: Mediterranean), **Bydgoszcz is Cfb** (temperate, rain all year, warm summer: oceanic), and **Joinville is Cfa** (temperate, rain all year, hot summer: humid subtropical). Switch city and the code, the accent colour, the scene and the character's clothes change together. The A–E strip under the temperature shows where your city sits among the world's climate bands, and the whole interface is drawn like a climate atlas: isotherm contours, latitude lines, classification tables, hairlines and mono-spaced codes.

## Clean by day, Night OLED by night

Klima has one identity with two modes. **Clean** is near-white, airy and editorial, with serif temperatures and almost no fills. **Night OLED** is true black, pixel-off on OLED screens, with the climate bands glowing quietly like a night map. The app switches automatically at your city's sunset and sunrise; you can also pin Clean or Night OLED in Settings.

## What makes Klima different

- **Your city's real climate code**, computed from climate normals, explained letter by letter, driving the accent colour of the whole app.
- **A character dressed for the weather.** A customisable 3D character (man or woman, skin tone, hair, beard, clothing colour) walks in when the app opens. The outfit follows **9 temperature bands**, from parka, scarf and snow boots below −5 °C to shorts, sandals and a sun hat above 32 °C, with modifiers for rain (umbrella, wellies), snow, strong wind and night.
- **The monuments of where you are**, chosen by proximity, so Coimbra looks like Coimbra and Bydgoszcz looks like Bydgoszcz, day, sunset and night.
- **Weather intensity that matches reality.** Rain, snow, wind and fog scale with the measured intensity: drizzle is a shimmer, a downpour fills the ground with puddles, heavy snow builds a thick mantle with drifts and footprints.
- **Commemorative dates, automatically.** Holidays and celebration days for 129 countries (330 events), movable feasts and municipal days included, dressing the scene for where you are. One setting, nothing to configure per country.
- **Liquid Glass bottom bar.** A glass selection bubble in the spirit of iOS: it sits inside the bar, rises and inflates when pressed or dragged, letters bend as they cross its rim, and it falls back when you let go. Milky in Clean, smoked with a band-coloured rim in Night OLED.

## Features

- **Now and the days ahead:** current temperature and condition, comparison with yesterday, 14-day forecast, next 48 hours (tap an hour for details), rain in the next 2 hours in 15-minute steps, best window of the day to go out.
- **Detail cards** you can reorder, hide and resize: air quality by pollutant and hour, pollen by species, UV with sun-protection hours, golden hour, wind, pressure trend, visibility and fog, feels-like in sun vs shade, thunderstorm and fire risk, snow, sea and beach, drought and soil moisture, accumulated rain, wellbeing indices, the Moon, starry night, aurora borealis, recent earthquakes.
- **Context:** "normal for the season" against 30 years of data, and a time machine for any past date.
- **Full-screen map** with rain radar, animated wind and temperature; **model comparison** (ECMWF, ICON, GFS, Météo-France) side by side.
- **Optional notifications:** rain soon, orange/red warnings, morning summary.
- **Share** the weather as an image, **back up** places and settings, offline cache per place.
- **Responsive:** phone, tablet and desktop layouts, KDE Plasma widget, Android home-screen widgets.

## Download and install

Every push to `main` builds all platforms and publishes them in **Releases** as version `0.1.N` (only the newest is kept). Fixed links, always the latest:

- **Android:** https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-Android.apk
- **Windows:** https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-Windows-instalador.exe
- **Linux (any distribution):** https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-Linux.AppImage
- **Linux (Debian/Ubuntu/Mint/Pop!_OS):** https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-Linux.deb
- **KDE Plasma 6 widget:** https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-KDE.plasmoid

Release asset names still carry the old name while the build workflow catches up with the rename; the app itself is Klima, with the new identifier `app.klima.weather`, so it installs fresh next to any older version. On Android, add this repository in **Komi Store** or **Obtainium** and updates arrive on their own. The APK is signed with the test key in `android-assinatura/` for personal distribution, not store publishing.

## Languages

English by default; Português, Español, Deutsch and Polski in **Settings → Language**, including the Köppen code names. Android widgets mirror the app language, the KDE plasmoid has its own setting, and IPMA warning texts arrive in Portuguese from the API.

## Privacy

No account, no ads, no analytics. Settings, places, cached forecasts and cached climate codes stay on your device. To fetch weather, the app sends only the coordinates of the place you are viewing to the providers below.

## Data sources (all free, no API key)

| What | Source |
|---|---|
| Main forecast (best match or ECMWF IFS 9 km) | Open-Meteo |
| Köppen climate normals (30 years) | Open-Meteo Archive |
| Model comparison | Open-Meteo |
| Rain every 15 min, next 2 h | Open-Meteo (`minutely_15`) |
| Air quality and pollen | Open-Meteo Air Quality |
| Warnings | IPMA in Portugal; MeteoAlarm elsewhere |
| History and time machine | Open-Meteo Archive (ERA5, since 1940) |
| Sea and beach | Open-Meteo Marine |
| Aurora (Kp index) | NOAA SWPC |
| Earthquakes | USGS / EMSC |
| City name from GPS | BigDataCloud (fallback OpenStreetMap Nominatim) |
| City search | Open-Meteo Geocoding |

## Android home-screen widgets

`android-widget/` holds the native widgets (Kotlin), copied into the generated Android project by the workflow. Seven types (Mini, Now, Compact, Scene, Next hours, Next days, Clock), adaptive from 1×1 up, mirroring the app language, refreshing every 30 minutes.

## How it is built

- **Tauri 2 + Rust:** one codebase for the Android APK, Windows installer and Linux packages.
- **No-build frontend** (`src/index.html`, plain HTML + JS, Three.js embedded): visuals, charts, 3D character, Köppen classifier.
- **Rust** (`src-tauri/src/lib.rs`): internet requests without CORS limits, phone GPS.

Each push to `main` runs GitHub Actions, builds and publishes all packages in Releases as `0.1.N`, and deletes older versions.

```
src/index.html                 # the whole app
src-tauri/                     # Tauri config, Rust, icons (K of five climate bands)
android-widget/                # native Android widgets
android-assinatura/            # APK test signing key
kde-plasmoid/                  # KDE Plasma 6 widget
linux/atualizar-ceu            # Linux install/update helper
```

Run locally: install Rust and Tauri 2 prerequisites, `npm install`, `npm run dev`.

The character's outfit always follows the feels-like temperature band: rain
only adds an umbrella over that outfit, and snow effects appear only when it
is actually snowing in cold weather.
