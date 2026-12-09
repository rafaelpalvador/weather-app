# Céu — previsão do tempo pessoal

App de tempo para Android (e Windows), feito com o mesmo esquema do Marginália Notes.

## Stack
- **Tauri 2 + Rust**: o mesmo código serve para o APK de Android e o instalador de Windows.
- **Frontend sem build** (`src/index.html`, HTML + JS puro): é aqui que se mexe no visual e nas secções.
- **Rust** (`src-tauri/src/lib.rs`): faz os pedidos à internet (sem limites de CORS) e usa o GPS do telemóvel (plugin `geolocation`).

## Fontes de dados (todas gratuitas, sem chave)
| O quê | Fonte |
|---|---|
| Previsão principal (automática ou ECMWF IFS 9 km) | Open-Meteo |
| Comparação de modelos (ECMWF, ICON, GFS, Météo-France) | Open-Meteo |
| Chuva a cada 15 min, próximas 2 h | Open-Meteo (`minutely_15`) |
| Qualidade do ar e pólen | Open-Meteo Air Quality |
| Avisos amarelo/laranja/vermelho | IPMA (distrito mais próximo) |
| Nome da cidade a partir do GPS | BigDataCloud (reserva: OpenStreetMap Nominatim) |
| Pesquisa de cidades | Open-Meteo Geocoding |

## Como funciona a compilação
Cada `push` para `main` corre o GitHub Actions (`.github/workflows/compilar.yml`):
1. Compila o APK (assinado com `android-assinatura/ceu-teste.jks`, para as atualizações instalarem por cima) e o instalador de Windows.
2. Publica tudo em **Releases** com a versão `0.1.N` e apaga as versões antigas.

Links fixos (sempre a versão mais nova):
- `https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-Android.apk`
- `https://github.com/rafaelpalvador/weather-app/releases/latest/download/Ceu-Windows-instalador.exe`

No telemóvel, adiciona o endereço do repositório no **Obtainium** para receber as atualizações sozinho.

## Idioma / Language

The app is in **English by default**. Change it in **Settings → Language** (first section): English, Português, Español or Deutsch. The choice is saved in `localStorage` (`ceu.cfg` → `lang`, also mirrored in `ceu.lang`) and applied on the next launch. All interface strings in `src/index.html` are translated — headings, settings, weather conditions, wind/pressure/humidity labels, air quality and pollen, IPMA warnings, model comparison, hourly/daily sections and toasts — with Portuguese kept as the Portuguese translation. The dictionary lives in `src/index.html` (`I18N`, keys are the original Portuguese strings, values are `[English, Portuguese, Spanish, German]`); `t(key)` returns the translation for the current language. Geocoding and reverse-geocoding requests also use the selected language. IPMA warning texts themselves come from the IPMA API in Portuguese and are shown as received; the native Android widgets (`android-widget/`) and the KDE plasmoid now follow the language chosen in the app (see below).

## Widgets do ecrã inicial (Android)
`android-widget/` tem os widgets nativos (Kotlin + layouts + ícones). O workflow copia-os para o projeto Android gerado e regista-os no `AndroidManifest.xml`.
- **Céu · Agora** (2×2), **Céu · Próximas horas** (4×2) e **Céu · Próximos dias** (4×2).
- O app grava a localização em `ceu-widget.json`; o widget vai buscar a previsão ao Open-Meteo a cada 30 min (ou ao tocar no ícone de atualizar).
- Os widgets não têm idioma próprio: espelham sempre o idioma escolhido no app. O app grava `lang` em `ceu-widget.json` e o widget lê-o (inglês se ainda não houver escolha guardada). Condições, "Máx./Mín.", "Sensação", "Hoje" e os dias da semana seguem esse idioma; os nomes dos widgets no seletor do Android são em inglês por serem fixos na instalação.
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
```

## Testar no computador
1. Instala Rust e os pré-requisitos do Tauri 2.
2. `npm install`
3. `npx tauri icon src-tauri/icons/icon.png`
4. `npm run dev`
