# Céu — previsão do tempo pessoal

App de tempo para Android, Windows e Linux, feito com o mesmo esquema do Marginália Notes.

## Stack
- **Tauri 2 + Rust**: o mesmo código serve para o APK de Android, o instalador de Windows e os pacotes de Linux (AppImage/.deb).
- **Frontend sem build** (`src/index.html`, HTML + JS puro): é aqui que se mexe no visual e nas secções.
- **Rust** (`src-tauri/src/lib.rs`): faz os pedidos à internet (sem limites de CORS) e usa o GPS do telemóvel (plugin `geolocation`).

## Fontes de dados (todas gratuitas, sem chave)
| O quê | Fonte |
|---|---|
| Previsão principal (automática ou ECMWF IFS 9 km) | Open-Meteo |
| Comparação de modelos (ECMWF, ICON, GFS, Météo-France) | Open-Meteo |
| Chuva a cada 15 min, próximas 2 h | Open-Meteo (`minutely_15`) |
| Qualidade do ar e pólen | Open-Meteo Air Quality |
| Avisos amarelo/laranja/vermelho | IPMA em Portugal; MeteoAlarm (rede europeia) nos outros países |
| Histórico, "normal pra época" e máquina do tempo | Open-Meteo Archive (ERA5, desde 1940) |
| Mar e praia (ondas, temperatura da água) | Open-Meteo Marine |
| Aurora boreal (índice Kp) | NOAA SWPC |
| Terremotos recentes | USGS / EMSC |
| Nome da cidade a partir do GPS | BigDataCloud (reserva: OpenStreetMap Nominatim) |
| Pesquisa de cidades | Open-Meteo Geocoding |

## O que o app mostra
- **Agora e próximos dias**: temperatura, condição, comparação com ontem, previsão de 14 dias, próximas 48 horas (toca numa hora para ver os detalhes dela), chuva nas próximas 2 horas de 15 em 15 min e a melhor janela do dia para sair.
- **Cartões de detalhe** (dá para reordenar e esconder nas definições, e aumentar o tamanho da letra): qualidade do ar detalhada por poluente e nas próximas horas, pólen por espécie, UV com hora de proteção solar, hora dourada, vento, pressão com tendência, visibilidade/nevoeiro, sensação ao sol vs à sombra, risco de trovoada forte, risco de incêndio, neve (no chão, nova e cota de neve), mar e praia, seca e humidade do solo, chuva acumulada, índices de bem-estar (mosquito, enxaqueca, asma), lua, noite estrelada (planetas, meteoros, Estação Espacial), aurora boreal e terremotos recentes.
- **Contexto**: "normal pra época" (comparação com 30 anos de dados) e máquina do tempo (o tempo em qualquer data passada).
- **Mapa em ecrã inteiro** com radar de chuva, vento animado e temperatura.
- **Comparar modelos** (ECMWF, ICON, GFS, Météo-France) lado a lado.
- **Notificações** (opcionais): chuva em breve, avisos laranja/vermelhos e resumo da manhã. No Android quem publica é o código dos widgets, mesmo com o app fechado; no computador é o próprio app.
- **Partilhar** o tempo como imagem, **backup** dos locais e definições (exportar/importar ficheiro) e cache offline por local (trocar de cidade sem rede mostra os últimos dados dela).
- **Visual**: cenas animadas com monumentos, desenho clássico ou Liquid Glass, temperatura no canto ou centrada.

## Como funciona a compilação
Cada `push` para `main` corre o GitHub Actions (`.github/workflows/compilar.yml`):
1. Compila o APK (assinado com `android-assinatura/ceu-teste.jks`, para as atualizações instalarem por cima), o instalador de Windows e os pacotes de Linux (AppImage e .deb).
2. Publica tudo em **Releases** com a versão `0.1.N` e apaga as versões antigas.

Links fixos (sempre a versão mais nova):
- `https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-Android.apk`
- `https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-Windows-instalador.exe`
- `https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-Linux.AppImage`
- `https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-Linux.deb`
- `https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-KDE.plasmoid`

No telemóvel, adiciona o endereço do repositório no **Obtainium** para receber as atualizações sozinho.

## Idioma / Language

The app is in **English by default**. Change it in **Settings → Language** (first section): English, Português, Español, Deutsch or Polski. The choice is saved in `localStorage` (`ceu.cfg` → `lang`, also mirrored in `ceu.lang`) and applied on the next launch. All interface strings in `src/index.html` are translated — headings, settings, weather conditions, wind/pressure/humidity labels, air quality and pollen, IPMA warnings, model comparison, hourly/daily sections and toasts — with Portuguese kept as the Portuguese translation. The dictionary lives in `src/index.html` (`I18N`, keys are the original Portuguese strings, values are `[English, Portuguese, Spanish, German, Polish]`); `t(key)` returns the translation for the current language. Geocoding and reverse-geocoding requests also use the selected language. IPMA warning texts themselves come from the IPMA API in Portuguese and are shown as received; the native Android widgets (`android-widget/`) and the KDE plasmoid now follow the language chosen in the app (see below).

**Windows and Linux:** the in-app UI is the same `src/index.html`, so it follows the chosen language on every platform. The parts outside the page are in English by default: the window title (`Céu — Weather forecast`), the package description (`Personal weather forecast`), the Windows tray menu (`Show widget`, `Open Céu`, `Quit`) and the Rust error messages. The Windows NSIS installer (`bundle.windows.nsis` in `src-tauri/tauri.conf.json`) offers a language selector with English, Portuguese, Spanish, German and Polish (English first, so English is the default). On Linux, `linux/atualizar-ceu` prints its messages in the system language (`LANG`, English by default, Portuguese/Spanish/German/Polish supported, or forced with `CEU_LANG=pt|es|de|pl|en`) and writes the applications-menu entry (`GenericName`/`Comment`) in that same language.

## Widgets do ecrã inicial (Android)
`android-widget/` tem os widgets nativos (Kotlin + layouts + ícones). O workflow copia-os para o projeto Android gerado e regista-os no `AndroidManifest.xml`.
- Sete tipos: **Mini**, **Agora** e **Compacto** (nascem 2×1) e **Cena**, **Próximas horas**, **Próximos dias** e **Relógio** (nascem 2×2). Todos se adaptam ao tamanho que lhes deres (layout pequeno/médio/grande escolhido pelo tamanho real) e encolhem até 1×1.
- **Nota**: o **Mini** só aparece no seletor depois de adicionar a linha do receiver (`CeuWidgetMini`) à lista no `.github/workflows/compilar.yml`; a classe, os layouts e o `ceu_widget_mini_info.xml` já estão no repositório.
- O app grava a localização em `ceu-widget.json`; o widget vai buscar a previsão ao Open-Meteo a cada 30 min (ou ao tocar no ícone de atualizar).
- Os widgets não têm idioma próprio: espelham sempre o idioma escolhido no app. O app grava `lang` em `ceu-widget.json` e o widget lê-o (inglês se ainda não houver escolha guardada). Condições, "Máx./Mín.", "Sensação", "Hoje" e os dias da semana seguem esse idioma; os nomes dos widgets no seletor do Android são fixos na instalação (vêm do workflow e estão atualmente em português).
- O plasmoide KDE (`kde-plasmoid/`) tem a sua própria escolha de idioma nas definições, que é passada à página do app (`?lang=`); os ecrãs de configuração usam o dicionário em `kde-plasmoid/contents/ui/i18n.js`.

## Estrutura
```
src/index.html                 # todo o app (visual, gráficos, lógica)
src-tauri/
  tauri.conf.json              # nome, identificador, janela
  Cargo.toml                   # dependências Rust
  src/lib.rs                   # http_get + GPS
  capabilities/                # permissões (mobile.json = GPS)
  icons/icon.png               # ícone base (os outros são gerados no Actions)
android-assinatura/            # chave de teste do APK
linux/atualizar-ceu            # instala/atualiza o AppImage e o widget do KDE no Linux (mensagens no idioma do sistema)
```

## Testar no computador
1. Instala Rust e os pré-requisitos do Tauri 2.
2. `npm install`
3. `npx tauri icon src-tauri/icons/icon.png`
4. `npm run dev`
