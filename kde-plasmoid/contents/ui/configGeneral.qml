import QtQuick
import QtQuick.Controls as QQC2
import QtQuick.Layouts
import org.kde.kirigami as Kirigami
import org.kde.kcmutils as KCM
import "i18n.js" as I18n

KCM.SimpleKCM {
    id: page
    property string cfg_lang
    property string cfg_place
    property real cfg_lat
    property real cfg_lon
    property string cfg_cc
    property string cfg_source
    property int cfg_sync
    property bool cfg_clickOpen
    property string cfg_openCmd
    property var results: []

    function search() {
        if (!query.text.trim()) return
        status.text = I18n.tr(page.cfg_lang, "A procurar…")
        var x = new XMLHttpRequest()
        x.open("GET", "https://geocoding-api.open-meteo.com/v1/search?count=8&language=" + (page.cfg_lang || "en") + "&format=json&name=" + encodeURIComponent(query.text.trim()))
        x.onreadystatechange = function () {
            if (x.readyState !== XMLHttpRequest.DONE) return
            try { page.results = JSON.parse(x.responseText).results || [] } catch (e) { page.results = [] }
            status.text = page.results.length ? "" : I18n.tr(page.cfg_lang, "Nada encontrado")
        }
        x.send()
    }

    Kirigami.FormLayout {
        Pick {
            Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Idioma:")
            value: page.cfg_lang
            options: [ { t: "English", v: "en" }, { t: "Português", v: "pt" }, { t: "Español", v: "es" }, { t: "Deutsch", v: "de" }, { t: "Polski", v: "pl" } ]
            onPicked: v => page.cfg_lang = v
        }
        QQC2.Label {
            Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Local:")
            text: page.cfg_place ? page.cfg_place : I18n.tr(page.cfg_lang, "Automático (localização aproximada pela internet)")
            wrapMode: Text.Wrap
        }
        RowLayout {
            Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Procurar cidade:")
            QQC2.TextField { id: query; placeholderText: I18n.tr(page.cfg_lang, "Ex.: Viseu"); Layout.preferredWidth: Kirigami.Units.gridUnit * 14; onAccepted: page.search() }
            QQC2.Button { text: I18n.tr(page.cfg_lang, "Procurar"); icon.name: "search"; onClicked: page.search() }
        }
        QQC2.Label { id: status; visible: text.length > 0; opacity: 0.7 }
        ColumnLayout {
            visible: page.results.length > 0
            Repeater {
                model: page.results
                QQC2.Button {
                    Layout.fillWidth: true
                    flat: true
                    text: modelData.name + (modelData.admin1 ? ", " + modelData.admin1 : "") + (modelData.country ? " · " + modelData.country : "")
                    onClicked: { page.cfg_place = modelData.name; page.cfg_lat = modelData.latitude; page.cfg_lon = modelData.longitude; page.cfg_cc = modelData.country_code || ""; page.results = []; query.text = "" }
                }
            }
        }
        QQC2.Button {
            text: I18n.tr(page.cfg_lang, "Usar localização automática")
            icon.name: "find-location"
            visible: page.cfg_place.length > 0
            onClicked: { page.cfg_place = ""; page.cfg_lat = 0; page.cfg_lon = 0; page.cfg_cc = "" }
        }

        Kirigami.Separator { Kirigami.FormData.isSection: true; Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Dados") }
        Pick {
            Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Fonte da previsão:")
            value: page.cfg_source
            options: [ { t: I18n.tr(page.cfg_lang, "Automático (recomendado)"), v: "auto" }, { t: "ECMWF IFS 9 km", v: "ecmwf_ifs" } ]
            onPicked: v => page.cfg_source = v
        }
        Pick {
            Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Atualizar a cada:")
            value: page.cfg_sync
            options: [ { t: I18n.tr(page.cfg_lang, "15 minutos"), v: 15 }, { t: I18n.tr(page.cfg_lang, "30 minutos"), v: 30 }, { t: I18n.tr(page.cfg_lang, "1 hora"), v: 60 } ]
            onPicked: v => page.cfg_sync = v
        }

        Kirigami.Separator { Kirigami.FormData.isSection: true; Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Clique no widget") }
        QQC2.CheckBox { text: I18n.tr(page.cfg_lang, "Abrir o app Klima ao clicar no widget"); checked: page.cfg_clickOpen; onToggled: page.cfg_clickOpen = checked }
        QQC2.TextField {
            Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Comando (opcional):")
            enabled: page.cfg_clickOpen
            text: page.cfg_openCmd
            placeholderText: I18n.tr(page.cfg_lang, "Automático (procura o Klima instalado ou o AppImage)")
            Layout.preferredWidth: Kirigami.Units.gridUnit * 20
            onTextEdited: page.cfg_openCmd = text
        }
        QQC2.Label {
            text: "Ex.: /home/rafa/Applications/Ceu-Linux.AppImage"
            opacity: 0.6
        }
    }
}
