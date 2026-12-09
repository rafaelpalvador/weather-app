import QtQuick
import QtQuick.Controls as QQC2
import QtQuick.Layouts
import org.kde.kirigami as Kirigami
import org.kde.kcmutils as KCM
import "i18n.js" as I18n

KCM.SimpleKCM {
    id: page
    property string cfg_lang
    property string cfg_style
    property int cfg_radius
    property int cfg_opacity
    property bool cfg_showCity
    property bool cfg_showUpd
    property bool cfg_showHilo
    property bool cfg_showHours
    property int cfg_nHours
    property bool cfg_nhAuto
    property bool cfg_showDays

    Kirigami.FormLayout {
        Pick {
            Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Estilo:")
            value: page.cfg_style
            options: [
                { t: I18n.tr(page.cfg_lang, "Cena animada"), v: "scene" },
                { t: I18n.tr(page.cfg_lang, "Vidro do Plasma (desfocado, cantos do tema)"), v: "glass" },
                { t: I18n.tr(page.cfg_lang, "Vidro translúcido (cantos à tua escolha)"), v: "clear" },
                { t: I18n.tr(page.cfg_lang, "Escuro"), v: "dark" }
            ]
            onPicked: v => page.cfg_style = v
        }
        RowLayout {
            Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Arredondamento:")
            enabled: page.cfg_style !== "glass"
            QQC2.Slider { from: 0; to: 100; stepSize: 5; value: page.cfg_radius; Layout.preferredWidth: Kirigami.Units.gridUnit * 12; onMoved: page.cfg_radius = value }
            QQC2.Label { text: page.cfg_radius === 0 ? I18n.tr(page.cfg_lang, "Quadrado") : page.cfg_radius >= 100 ? I18n.tr(page.cfg_lang, "Pílula") : page.cfg_radius + "%" }
        }
        QQC2.Label {
            visible: page.cfg_style === "glass"
            text: I18n.tr(page.cfg_lang, "No vidro do Plasma os cantos seguem o tema do KDE.")
            opacity: 0.7
            wrapMode: Text.Wrap
            Layout.maximumWidth: Kirigami.Units.gridUnit * 20
        }
        RowLayout {
            Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Opacidade do fundo:")
            enabled: page.cfg_style !== "glass"
            QQC2.Slider { from: 10; to: 100; stepSize: 5; value: page.cfg_opacity; Layout.preferredWidth: Kirigami.Units.gridUnit * 12; onMoved: page.cfg_opacity = value }
            QQC2.Label { text: page.cfg_opacity + "%" }
        }

        QQC2.Label {
            text: I18n.tr(page.cfg_lang, "Na Cena animada, a opacidade torna a paisagem mais transparente; o texto continua nítido.")
            opacity: 0.7
            wrapMode: Text.Wrap
            Layout.maximumWidth: Kirigami.Units.gridUnit * 20
        }
        QQC2.Label {
            text: I18n.tr(page.cfg_lang, "O conteúdo adapta-se sozinho ao tamanho: pequeno mostra só a temperatura, largo mostra as horas, alto mostra também os próximos dias.")
            opacity: 0.7
            wrapMode: Text.Wrap
            Layout.maximumWidth: Kirigami.Units.gridUnit * 20
        }

        Kirigami.Separator { Kirigami.FormData.isSection: true; Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Mostrar") }
        QQC2.CheckBox { text: I18n.tr(page.cfg_lang, "Nome da cidade"); checked: page.cfg_showCity; onToggled: page.cfg_showCity = checked }
        QQC2.CheckBox { text: I18n.tr(page.cfg_lang, "Hora da última atualização"); checked: page.cfg_showUpd; onToggled: page.cfg_showUpd = checked }
        QQC2.CheckBox { text: I18n.tr(page.cfg_lang, "Máxima e mínima"); checked: page.cfg_showHilo; onToggled: page.cfg_showHilo = checked }
        QQC2.CheckBox { text: I18n.tr(page.cfg_lang, "Próximas horas"); checked: page.cfg_showHours; onToggled: page.cfg_showHours = checked }
        QQC2.CheckBox { text: I18n.tr(page.cfg_lang, "Próximos dias (aparece quando o widget é alto)"); checked: page.cfg_showDays; onToggled: page.cfg_showDays = checked }
        QQC2.CheckBox { text: I18n.tr(page.cfg_lang, "Número de horas automático pela largura"); enabled: page.cfg_showHours; checked: page.cfg_nhAuto; onToggled: page.cfg_nhAuto = checked }
        QQC2.SpinBox {
            Kirigami.FormData.label: I18n.tr(page.cfg_lang, "Número de horas:")
            enabled: page.cfg_showHours && !page.cfg_nhAuto
            from: 3; to: 8
            value: page.cfg_nHours
            onValueModified: page.cfg_nHours = value
        }
    }
}
