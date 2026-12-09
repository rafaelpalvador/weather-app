// Traduções dos ecrãs de configuração do plasmoide KDE.
// Chaves = texto original em português; valores = [English, Português, Spanish, German].
// O Qt Linguist (.ts/.po) não está configurado neste repo, por isso o dicionário
// vive aqui e cada página de configuração traduz-se com tr(lang, chave).
// Os nomes próprios (monumentos, cidades, "Céu") não entram no dicionário.
// Sem ".pragma library" de propósito: o ficheiro é JavaScript puro e pode
// ser validado com `node --check`.
var LANGS = ["en", "pt", "es", "de"];
var DICT = {
    "Idioma:": ["Language:", "Idioma:", "Idioma:", "Sprache:"],
    "A procurar…": ["Searching…", "A procurar…", "Buscando…", "Suche läuft…"],
    "Nada encontrado": ["Nothing found", "Nada encontrado", "Nada encontrado", "Nichts gefunden"],
    "Local:": ["Place:", "Local:", "Lugar:", "Ort:"],
    "Automático (localização aproximada pela internet)": ["Automatic (approximate location from the internet)", "Automático (localização aproximada pela internet)", "Automático (ubicación aproximada por internet)", "Automatisch (ungefährer Standort aus dem Internet)"],
    "Procurar cidade:": ["Search city:", "Procurar cidade:", "Buscar ciudad:", "Stadt suchen:"],
    "Ex.: Viseu": ["E.g. Viseu", "Ex.: Viseu", "Ej.: Viseu", "Z. B. Viseu"],
    "Procurar": ["Search", "Procurar", "Buscar", "Suchen"],
    "Usar localização automática": ["Use automatic location", "Usar localização automática", "Usar ubicación automática", "Automatischen Standort verwenden"],
    "Dados": ["Data", "Dados", "Datos", "Daten"],
    "Fonte da previsão:": ["Forecast source:", "Fonte da previsão:", "Fuente de la previsión:", "Vorhersagequelle:"],
    "Automático (recomendado)": ["Automatic (recommended)", "Automático (recomendado)", "Automático (recomendado)", "Automatisch (empfohlen)"],
    "Atualizar a cada:": ["Update every:", "Atualizar a cada:", "Actualizar cada:", "Aktualisieren alle:"],
    "15 minutos": ["15 minutes", "15 minutos", "15 minutos", "15 Minuten"],
    "30 minutos": ["30 minutes", "30 minutos", "30 minutos", "30 Minuten"],
    "1 hora": ["1 hour", "1 hora", "1 hora", "1 Stunde"],
    "Clique no widget": ["Click on the widget", "Clique no widget", "Clic en el widget", "Klick auf das Widget"],
    "Abrir o app Céu ao clicar no widget": ["Open the Céu app when clicking the widget", "Abrir o app Céu ao clicar no widget", "Abrir la app Céu al hacer clic en el widget", "Céu-App beim Klicken auf das Widget öffnen"],
    "Comando (opcional):": ["Command (optional):", "Comando (opcional):", "Comando (opcional):", "Befehl (optional):"],
    "Automático (procura o Céu instalado ou o AppImage)": ["Automatic (finds the installed Céu or the AppImage)", "Automático (procura o Céu instalado ou o AppImage)", "Automático (busca Céu instalado o el AppImage)", "Automatisch (sucht das installierte Céu oder das AppImage)"],
    "Estilo:": ["Style:", "Estilo:", "Estilo:", "Stil:"],
    "Cena animada": ["Animated scene", "Cena animada", "Escena animada", "Animierte Szene"],
    "Vidro do Plasma (desfocado, cantos do tema)": ["Plasma glass (blurred, theme corners)", "Vidro do Plasma (desfocado, cantos do tema)", "Cristal de Plasma (desenfocado, esquinas del tema)", "Plasma-Glas (unscharf, Ecken des Designs)"],
    "Vidro translúcido (cantos à tua escolha)": ["Translucent glass (corners of your choice)", "Vidro translúcido (cantos à tua escolha)", "Cristal translúcido (esquinas a tu elección)", "Durchscheinendes Glas (Ecken nach Wahl)"],
    "Escuro": ["Dark", "Escuro", "Oscuro", "Dunkel"],
    "Arredondamento:": ["Corner radius:", "Arredondamento:", "Redondeo:", "Abrundung:"],
    "Quadrado": ["Square", "Quadrado", "Cuadrado", "Eckig"],
    "Pílula": ["Pill", "Pílula", "Píldora", "Pille"],
    "No vidro do Plasma os cantos seguem o tema do KDE.": ["With Plasma glass, the corners follow the KDE theme.", "No vidro do Plasma os cantos seguem o tema do KDE.", "Con el cristal de Plasma, las esquinas siguen el tema de KDE.", "Beim Plasma-Glas folgen die Ecken dem KDE-Design."],
    "Opacidade do fundo:": ["Background opacity:", "Opacidade do fundo:", "Opacidad del fondo:", "Deckkraft des Hintergrunds:"],
    "Na Cena animada, a opacidade torna a paisagem mais transparente; o texto continua nítido.": ["In the animated scene, opacity makes the landscape more transparent; the text stays sharp.", "Na Cena animada, a opacidade torna a paisagem mais transparente; o texto continua nítido.", "En la escena animada, la opacidad hace el paisaje más transparente; el texto sigue nítido.", "In der animierten Szene macht die Deckkraft die Landschaft transparenter; der Text bleibt scharf."],
    "O conteúdo adapta-se sozinho ao tamanho: pequeno mostra só a temperatura, largo mostra as horas, alto mostra também os próximos dias.": ["The content adapts to the size on its own: small shows only the temperature, wide shows the hours, tall also shows the coming days.", "O conteúdo adapta-se sozinho ao tamanho: pequeno mostra só a temperatura, largo mostra as horas, alto mostra também os próximos dias.", "El contenido se adapta solo al tamaño: pequeño muestra solo la temperatura, ancho muestra las horas, alto también muestra los próximos días.", "Der Inhalt passt sich selbst an die Größe an: klein zeigt nur die Temperatur, breit zeigt die Stunden, hoch zeigt auch die kommenden Tage."],
    "Mostrar": ["Show", "Mostrar", "Mostrar", "Anzeigen"],
    "Nome da cidade": ["City name", "Nome da cidade", "Nombre de la ciudad", "Stadtname"],
    "Hora da última atualização": ["Time of last update", "Hora da última atualização", "Hora de la última actualización", "Zeitpunkt der letzten Aktualisierung"],
    "Máxima e mínima": ["High and low", "Máxima e mínima", "Máxima y mínima", "Höchst- und Tiefstwert"],
    "Próximas horas": ["Next hours", "Próximas horas", "Próximas horas", "Nächste Stunden"],
    "Próximos dias (aparece quando o widget é alto)": ["Next days (shown when the widget is tall)", "Próximos dias (aparece quando o widget é alto)", "Próximos días (aparece cuando el widget es alto)", "Nächste Tage (erscheint, wenn das Widget hoch ist)"],
    "Número de horas automático pela largura": ["Automatic number of hours by width", "Número de horas automático pela largura", "Número de horas automático según el ancho", "Automatische Stundenanzahl nach Breite"],
    "Número de horas:": ["Number of hours:", "Número de horas:", "Número de horas:", "Stundenanzahl:"],
    "Cena de fundo:": ["Background scene:", "Cena de fundo:", "Escena de fondo:", "Hintergrundszene:"],
    "Monumento:": ["Monument:", "Monumento:", "Monumento:", "Denkmal:"],
    "Animação:": ["Animation:", "Animação:", "Animación:", "Animation:"],
    "Decoração de Natal:": ["Christmas decoration:", "Decoração de Natal:", "Decoración de Navidad:", "Weihnachtsdekoration:"],
    "Monumentos do país": ["Monuments of the country", "Monumentos do país", "Monumentos del país", "Denkmäler des Landes"],
    "Lago e montanhas": ["Lake and mountains", "Lago e montanhas", "Lago y montañas", "See und Berge"],
    "Mar e farol": ["Sea and lighthouse", "Mar e farol", "Mar y faro", "Meer und Leuchtturm"],
    "Cidade junto ao rio": ["City by the river", "Cidade junto ao rio", "Ciudad junto al río", "Stadt am Fluss"],
    "Campo com moinho": ["Field with a windmill", "Campo com moinho", "Campo con molino", "Feld mit Mühle"],
    "Aldeia na serra": ["Village in the mountains", "Aldeia na serra", "Aldea en la sierra", "Dorf in den Bergen"],
    "Gótico (Tim Burton)": ["Gothic (Tim Burton)", "Gótico (Tim Burton)", "Gótico (Tim Burton)", "Gotik (Tim Burton)"],
    "Só céu": ["Sky only", "Só céu", "Solo cielo", "Nur Himmel"],
    "Automático (o mais perto do local)": ["Automatic (closest to the place)", "Automático (o mais perto do local)", "Automático (el más cercano al lugar)", "Automatisch (nächstgelegener Ort)"],
    "Animada": ["Animated", "Animada", "Animada", "Animiert"],
    "Estática (poupa energia)": ["Static (saves energy)", "Estática (poupa energia)", "Estática (ahorra energía)", "Statisch (spart Energie)"],
    "Desligada": ["Off", "Desligada", "Apagada", "Aus"],
    "Automática (1 a 26 de dezembro)": ["Automatic (1 to 26 December)", "Automática (1 a 26 de dezembro)", "Automática (del 1 al 26 de diciembre)", "Automatisch (1. bis 26. Dezember)"],
    "Sempre": ["Always", "Sempre", "Siempre", "Immer"],
    "Só se vê nos estilos Cena animada.": ["Only visible in the Animated scene styles.", "Só se vê nos estilos Cena animada.", "Solo se ve en los estilos de Escena animada.", "Nur in den Stilen mit animierter Szene sichtbar."],
    "Temperatura:": ["Temperature:", "Temperatura:", "Temperatura:", "Temperatur:"],
    "Vento:": ["Wind:", "Vento:", "Viento:", "Wind:"],
    "Precipitação:": ["Precipitation:", "Precipitação:", "Precipitación:", "Niederschlag:"],
    "Pressão:": ["Pressure:", "Pressão:", "Presión:", "Druck:"],
    "nós": ["kn", "nós", "nudos", "kn"],
    "polegadas": ["inches", "polegadas", "pulgadas", "Zoll"]
};
function tr(lang, key) {
    var i = LANGS.indexOf(lang);
    if (i < 0) i = 0;
    var e = DICT[key];
    return e ? (e[i] || e[0] || key) : key;
}
