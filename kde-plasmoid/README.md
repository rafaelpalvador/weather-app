# Klima — KDE Plasma 6 widget

The desktop widget of **Klima**, the weather app built around your city's real Köppen climate code (Coimbra Csb, Bydgoszcz Cfb, Joinville Cfa), with a character dressed for the day, local monuments, and Clean by day / Night OLED after sunset.

The `Ceu-KDE.plasmoid` file is generated on every build (see Releases); the asset name still carries the old name while the build workflow catches up with the rename.

Install: right-click the desktop → **Add Widgets** → **Get New Widgets** → **Install from Local File** → choose `Ceu-KDE.plasmoid`.
Or in a terminal: `kpackagetool6 -t Plasma/Applet -i Ceu-KDE.plasmoid` (to update, use `-u` instead of `-i`).

Requires the QtWebEngine QML module (Arch/CachyOS: `qt6-webengine`; Debian/Ubuntu: `qml6-module-qtwebengine`).

The plasmoid has its own language setting, passed to the app page (`?lang=`); English, Português, Español, Deutsch and Polski are supported.
