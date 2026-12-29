# Klima — KDE Plasma 6 widget

The `Ceu-KDE.plasmoid` file is generated on every build (see Releases); the asset name will follow the Klima rename.

Install: right-click the desktop → **Add Widgets** → **Get New Widgets** → **Install from Local File** → choose `Ceu-KDE.plasmoid`.
Or in a terminal: `kpackagetool6 -t Plasma/Applet -i Ceu-KDE.plasmoid` (to update, use `-u` instead of `-i`).

Requires the QtWebEngine QML module (Arch/CachyOS: `qt6-webengine`; Debian/Ubuntu: `qml6-module-qtwebengine`).

The plasmoid has its own language setting, which is passed to the app page (`?lang=`); its configuration screens use the dictionary in `contents/ui/i18n.js`.
