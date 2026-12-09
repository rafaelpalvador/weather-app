import QtQuick
import QtQuick.Controls as QQC2
import QtQuick.Layouts
import org.kde.kirigami as Kirigami
import org.kde.kcmutils as KCM
import "monuments.js" as Mon
import "i18n.js" as I18n

KCM.SimpleKCM {
    id: page
    property string cfg_lang
    property string cfg_scene
    property string cfg_monument
    property string cfg_anim
    property string cfg_xmas

    Kirigami.FormLayout {
        Pick {
            Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Cena de fundo:")
            value: page.cfg_scene
            options: Mon.scenes.map(function(s) { return { t: I18n.tr(page.cfg_lang, s.t), v: s.v } })
            onPicked: v => page.cfg_scene = v
        }
        Pick {
            Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Monumento:")
            visible: page.cfg_scene === "monument"
            value: page.cfg_monument
            options: Mon.list.map(function(m) { return { t: m.v === "auto" ? I18n.tr(page.cfg_lang, "Automático (o mais perto do local)") : m.t, v: m.v } })
            Layout.preferredWidth: Kirigami.Units.gridUnit * 22
            onPicked: v => page.cfg_monument = v
        }
        Pick {
            Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Animação:")
            value: page.cfg_anim
            options: [ { t: I18n.tr(page.cfg_lang, "Animada"), v: "on" }, { t: I18n.tr(page.cfg_lang, "Estática (poupa energia)"), v: "static" }, { t: I18n.tr(page.cfg_lang, "Desligada"), v: "off" } ]
            onPicked: v => page.cfg_anim = v
        }
        Pick {
            Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Decoração de Natal:")
            value: page.cfg_xmas
            options: [ { t: I18n.tr(page.cfg_lang, "Automática (1 a 26 de dezembro)"), v: "auto" }, { t: I18n.tr(page.cfg_lang, "Sempre"), v: "on" }, { t: I18n.tr(page.cfg_lang, "Desligada"), v: "off" } ]
            onPicked: v => page.cfg_xmas = v
        }
        QQC2.Label {
            text: I18n.tr(page.cfg_lang, "Só se vê nos estilos Cena animada.")
            opacity: 0.7
        }
    }
}
