// Traduções dos ecrãs de configuração do plasmoide KDE.
// Chaves = texto original em português; valores = [English, Português, Spanish, German, Polski].
// O Qt Linguist (.ts/.po) não está configurado neste repo, por isso o dicionário
// vive aqui e cada página de configuração traduz-se com tr(lang, chave).
// Os nomes próprios (monumentos, cidades, "Klima") não entram no dicionário.
// Sem ".pragma library" de propósito: o ficheiro é JavaScript puro e pode
// ser validado com `node --check`.
var LANGS = ["en", "pt", "es", "de", "pl"];
var DICT = {
    "Idioma:": ["Language:", "Idioma:", "Idioma:", "Sprache:", "Język:"],
    "A procurar…": ["Searching…", "A procurar…", "Buscando…", "Suche läuft…", "Wyszukiwanie…"],
    "Nada encontrado": ["Nothing found", "Nada encontrado", "Nada encontrado", "Nichts gefunden", "Nic nie znaleziono"],
    "Local:": ["Place:", "Local:", "Lugar:", "Ort:", "Miejsce:"],
    "Automático (localização aproximada pela internet)": ["Automatic (approximate location from the internet)", "Automático (localização aproximada pela internet)", "Automático (ubicación aproximada por internet)", "Automatisch (ungefährer Standort aus dem Internet)", "Automatycznie (przybliżona lokalizacja z internetu)"],
    "Procurar cidade:": ["Search city:", "Procurar cidade:", "Buscar ciudad:", "Stadt suchen:", "Szukaj miasta:"],
    "Ex.: Viseu": ["E.g. Viseu", "Ex.: Viseu", "Ej.: Viseu", "Z. B. Viseu", "np. Viseu"],
    "Procurar": ["Search", "Procurar", "Buscar", "Suchen", "Szukaj"],
    "Usar localização automática": ["Use automatic location", "Usar localização automática", "Usar ubicación automática", "Automatischen Standort verwenden", "Użyj automatycznej lokalizacji"],
    "Dados": ["Data", "Dados", "Datos", "Daten", "Dane"],
    "Fonte da previsão:": ["Forecast source:", "Fonte da previsão:", "Fuente de la previsión:", "Vorhersagequelle:", "Źródło prognozy:"],
    "Automático (recomendado)": ["Automatic (recommended)", "Automático (recomendado)", "Automático (recomendado)", "Automatisch (empfohlen)", "Automatycznie (zalecane)"],
    "Atualizar a cada:": ["Update every:", "Atualizar a cada:", "Actualizar cada:", "Aktualisieren alle:", "Odświeżaj co:"],
    "15 minutos": ["15 minutes", "15 minutos", "15 minutos", "15 Minuten", "15 minut"],
    "30 minutos": ["30 minutes", "30 minutos", "30 minutos", "30 Minuten", "30 minut"],
    "1 hora": ["1 hour", "1 hora", "1 hora", "1 Stunde", "1 godzinę"],
    "Clique no widget": ["Click on the widget", "Clique no widget", "Clic en el widget", "Klick auf das Widget", "Kliknięcie widżetu"],
    "Abrir o app Klima ao clicar no widget": ["Open the Klima app when clicking the widget", "Abrir o app Klima ao clicar no widget", "Abrir la app Klima al hacer clic en el widget", "Klima-App beim Klicken auf das Widget öffnen", "Otwieraj aplikację Klima po kliknięciu widżetu"],
    "Comando (opcional):": ["Command (optional):", "Comando (opcional):", "Comando (opcional):", "Befehl (optional):", "Polecenie (opcjonalne):"],
    "Automático (procura o Klima instalado ou o AppImage)": ["Automatic (finds the installed Klima or the AppImage)", "Automático (procura o Klima instalado ou o AppImage)", "Automático (busca Klima instalado o el AppImage)", "Automatisch (sucht das installierte Klima oder das AppImage)", "Automatycznie (wyszukuje zainstalowane Klima lub AppImage)"],
    "Estilo:": ["Style:", "Estilo:", "Estilo:", "Stil:", "Styl:"],
    "Cena animada": ["Animated scene", "Cena animada", "Escena animada", "Animierte Szene", "Animowana scena"],
    "Vidro do Plasma (desfocado, cantos do tema)": ["Plasma glass (blurred, theme corners)", "Vidro do Plasma (desfocado, cantos do tema)", "Cristal de Plasma (desenfocado, esquinas del tema)", "Plasma-Glas (unscharf, Ecken des Designs)", "Szkło Plasmy (rozmycie, narożniki motywu)"],
    "Vidro translúcido (cantos à tua escolha)": ["Translucent glass (corners of your choice)", "Vidro translúcido (cantos à tua escolha)", "Cristal translúcido (esquinas a tu elección)", "Durchscheinendes Glas (Ecken nach Wahl)", "Półprzezroczyste szkło (narożniki do wyboru)"],
    "Escuro": ["Dark", "Escuro", "Oscuro", "Dunkel", "Ciemny"],
    "Arredondamento:": ["Corner radius:", "Arredondamento:", "Redondeo:", "Abrundung:", "Zaokrąglenie narożników:"],
    "Quadrado": ["Square", "Quadrado", "Cuadrado", "Eckig", "Kwadratowe"],
    "Pílula": ["Pill", "Pílula", "Píldora", "Pille", "Kapsuła"],
    "No vidro do Plasma os cantos seguem o tema do KDE.": ["With Plasma glass, the corners follow the KDE theme.", "No vidro do Plasma os cantos seguem o tema do KDE.", "Con el cristal de Plasma, las esquinas siguen el tema de KDE.", "Beim Plasma-Glas folgen die Ecken dem KDE-Design.", "Przy szkle Plasmy narożniki podążają za motywem KDE."],
    "Opacidade do fundo:": ["Background opacity:", "Opacidade do fundo:", "Opacidad del fondo:", "Deckkraft des Hintergrunds:", "Krycie tła:"],
    "Na Cena animada, a opacidade torna a paisagem mais transparente; o texto continua nítido.": ["In the animated scene, opacity makes the landscape more transparent; the text stays sharp.", "Na Cena animada, a opacidade torna a paisagem mais transparente; o texto continua nítido.", "En la escena animada, la opacidad hace el paisaje más transparente; el texto sigue nítido.", "In der animierten Szene macht die Deckkraft die Landschaft transparenter; der Text bleibt scharf.", "W animowanej scenie krycie sprawia, że krajobraz jest bardziej przezroczysty; tekst pozostaje wyraźny."],
    "O conteúdo adapta-se sozinho ao tamanho: pequeno mostra só a temperatura, largo mostra as horas, alto mostra também os próximos dias.": ["The content adapts to the size on its own: small shows only the temperature, wide shows the hours, tall also shows the coming days.", "O conteúdo adapta-se sozinho ao tamanho: pequeno mostra só a temperatura, largo mostra as horas, alto mostra também os próximos dias.", "El contenido se adapta solo al tamaño: pequeño muestra solo la temperatura, ancho muestra las horas, alto también muestra los próximos días.", "Der Inhalt passt sich selbst an die Größe an: klein zeigt nur die Temperatur, breit zeigt die Stunden, hoch zeigt auch die kommenden Tage.", "Treść sama dopasowuje się do rozmiaru: mały widżet pokazuje tylko temperaturę, szeroki pokazuje godziny, a wysoki także kolejne dni."],
    "Mostrar": ["Show", "Mostrar", "Mostrar", "Anzeigen", "Pokaż"],
    "Nome da cidade": ["City name", "Nome da cidade", "Nombre de la ciudad", "Stadtname", "Nazwa miasta"],
    "Hora da última atualização": ["Time of last update", "Hora da última atualização", "Hora de la última actualización", "Zeitpunkt der letzten Aktualisierung", "Godzina ostatniej aktualizacji"],
    "Máxima e mínima": ["High and low", "Máxima e mínima", "Máxima y mínima", "Höchst- und Tiefstwert", "Temperatura maksymalna i minimalna"],
    "Próximas horas": ["Next hours", "Próximas horas", "Próximas horas", "Nächste Stunden", "Najbliższe godziny"],
    "Próximos dias (aparece quando o widget é alto)": ["Next days (shown when the widget is tall)", "Próximos dias (aparece quando o widget é alto)", "Próximos días (aparece cuando el widget es alto)", "Nächste Tage (erscheint, wenn das Widget hoch ist)", "Kolejne dni (widoczne, gdy widżet jest wysoki)"],
    "Número de horas automático pela largura": ["Automatic number of hours by width", "Número de horas automático pela largura", "Número de horas automático según el ancho", "Automatische Stundenanzahl nach Breite", "Automatyczna liczba godzin zależnie od szerokości"],
    "Número de horas:": ["Number of hours:", "Número de horas:", "Número de horas:", "Stundenanzahl:", "Liczba godzin:"],
    "Cena de fundo:": ["Background scene:", "Cena de fundo:", "Escena de fondo:", "Hintergrundszene:", "Scena w tle:"],
    "Monumento:": ["Monument:", "Monumento:", "Monumento:", "Denkmal:", "Zabytek:"],
    "Animação:": ["Animation:", "Animação:", "Animación:", "Animation:", "Animacja:"],
    "Decoração de Natal:": ["Christmas decoration:", "Decoração de Natal:", "Decoración de Navidad:", "Weihnachtsdekoration:", "Dekoracja świąteczna:"],
    "Monumentos do país": ["Monuments of the country", "Monumentos do país", "Monumentos del país", "Denkmäler des Landes", "Zabytki kraju"],
    "Lago e montanhas": ["Lake and mountains", "Lago e montanhas", "Lago y montañas", "See und Berge", "Jezioro i góry"],
    "Mar e farol": ["Sea and lighthouse", "Mar e farol", "Mar y faro", "Meer und Leuchtturm", "Morze i latarnia morska"],
    "Cidade junto ao rio": ["City by the river", "Cidade junto ao rio", "Ciudad junto al río", "Stadt am Fluss", "Miasto nad rzeką"],
    "Campo com moinho": ["Field with a windmill", "Campo com moinho", "Campo con molino", "Feld mit Mühle", "Pole z wiatrakiem"],
    "Aldeia na serra": ["Village in the mountains", "Aldeia na serra", "Aldea en la sierra", "Dorf in den Bergen", "Wioska w górach"],
    "Gótico (Tim Burton)": ["Gothic (Tim Burton)", "Gótico (Tim Burton)", "Gótico (Tim Burton)", "Gotik (Tim Burton)", "Gotycki (Tim Burton)"],
    "Só céu": ["Sky only", "Só céu", "Solo cielo", "Nur Himmel", "Tylko niebo"],
    "Automático (o mais perto do local)": ["Automatic (closest to the place)", "Automático (o mais perto do local)", "Automático (el más cercano al lugar)", "Automatisch (nächstgelegener Ort)", "Automatycznie (najbliższy miejscu)"],
    "Animada": ["Animated", "Animada", "Animada", "Animiert", "Animowana"],
    "Estática (poupa energia)": ["Static (saves energy)", "Estática (poupa energia)", "Estática (ahorra energía)", "Statisch (spart Energie)", "Statyczna (oszczędza energię)"],
    "Desligada": ["Off", "Desligada", "Apagada", "Aus", "Wyłączona"],
    "Automática (1 a 26 de dezembro)": ["Automatic (1 to 26 December)", "Automática (1 a 26 de dezembro)", "Automática (del 1 al 26 de diciembre)", "Automatisch (1. bis 26. Dezember)", "Automatyczna (1–26 grudnia)"],
    "Sempre": ["Always", "Sempre", "Siempre", "Immer", "Zawsze"],
    "Só se vê nos estilos Cena animada.": ["Only visible in the Animated scene styles.", "Só se vê nos estilos Cena animada.", "Solo se ve en los estilos de Escena animada.", "Nur in den Stilen mit animierter Szene sichtbar.", "Widoczne tylko w stylach z animowaną sceną."],
    "Temperatura:": ["Temperature:", "Temperatura:", "Temperatura:", "Temperatur:", "Temperatura:"],
    "Vento:": ["Wind:", "Vento:", "Viento:", "Wind:", "Wiatr:"],
    "Precipitação:": ["Precipitation:", "Precipitação:", "Precipitación:", "Niederschlag:", "Opady:"],
    "Pressão:": ["Pressure:", "Pressão:", "Presión:", "Druck:", "Ciśnienie:"],
    "nós": ["kn", "nós", "nudos", "kn", "węzły"],
    "polegadas": ["inches", "polegadas", "pulgadas", "Zoll", "cale"]
};
function tr(lang, key) {
    var i = LANGS.indexOf(lang);
    if (i < 0) i = 0;
    var e = DICT[key];
    return e ? (e[i] || e[0] || key) : key;
}
