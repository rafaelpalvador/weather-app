package app.ceu.tempo

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.RemoteViews
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.SimpleTimeZone
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/* Widgets do ecrã inicial do Céu.
 * O app grava a localização e preferências em "ceu-widget.json" e as cenas em PNG;
 * o widget vai buscar a previsão ao Open-Meteo e guarda a última resposta para mostrar sem rede.
 * Idioma: o widget espelha sempre o idioma escolhido no app (cfg.lang, gravado como "lang"
 * em ceu-widget.json); sem escolha guardada, inglês. Não há idioma próprio do widget. */
object CeuWidgetData {
    const val ACTION_REFRESH = "app.ceu.tempo.WIDGET_REFRESH"
    private const val PREFS = "ceu_widget"
    private const val FILE = "ceu-widget.json"
    /* Mantém cada bitmap ARGB_8888 abaixo de ~840 KB para nunca exceder o limite de 1 MB do Binder nos RemoteViews */
    private const val MAX_BITMAP_PIXELS = 210_000f
    private val fetching = AtomicBoolean(false)

    private fun settingsFile(ctx: Context): File? {
        val cands = mutableListOf<File>()
        cands.add(File(ctx.filesDir, FILE))
        cands.add(File(ctx.dataDir, FILE))
        ctx.getExternalFilesDir(null)?.let { cands.add(File(it, FILE)) }
        cands.firstOrNull { it.exists() }?.let { return it }
        return try {
            ctx.dataDir.walkTopDown().maxDepth(3).firstOrNull { it.isFile && it.name == FILE }
        } catch (_: Exception) { null }
    }

    private fun decodeArgb(f: File): Bitmap? = try {
        val o = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        BitmapFactory.decodeFile(f.absolutePath, o)
    } catch (_: Throwable) { null }

    /* Recorta com center-crop exato para a proporção real do widget, aplica cantos arredondados
     * suaves (anti-aliased) e um véu de contraste/vidro diretamente no bitmap ARGB_8888. */
    private fun prepareCardBitmap(src: Bitmap, wDp: Float, hDp: Float, isGlass: Boolean): Bitmap {
        val safeW = wDp.coerceIn(40f, 700f)
        val safeH = hDp.coerceIn(40f, 700f)
        val aspect = (safeW / safeH).coerceIn(0.45f, 4.0f)
        val outW = sqrt(MAX_BITMAP_PIXELS * aspect).roundToInt().coerceIn(220, 720)
        val outH = (outW / aspect).roundToInt().coerceIn(140, 640)
        val radius = (26f / safeW * outW).coerceIn(14f, min(outW, outH) * 0.42f)

        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val rect = RectF(0f, 0f, outW.toFloat(), outH.toFloat())

        val scale = max(outW.toFloat() / src.width.coerceAtLeast(1), outH.toFloat() / src.height.coerceAtLeast(1))
        val dx = (outW - src.width * scale) * 0.5f
        val dy = (outH - src.height * scale) * 0.5f
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        val shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(matrix)
        }
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply {
            this.shader = shader
        }
        canvas.drawRoundRect(rect, radius, radius, bmpPaint)

        val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        if (isGlass) {
            overlayPaint.shader = RadialGradient(
                outW * 0.12f, 0f, max(outW, outH) * 0.85f,
                intArrayOf(0x28FFFFFF, 0x00FFFFFF),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, radius, radius, overlayPaint)

            overlayPaint.shader = LinearGradient(
                0f, 0f, 0f, outH.toFloat(),
                intArrayOf(0x00000000, 0x1E000000),
                floatArrayOf(0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, radius, radius, overlayPaint)
        } else {
            /* Véu equilibrado: protege leitura em cima e em baixo deixando o centro da cena limpo e nítido */
            overlayPaint.shader = LinearGradient(
                0f, 0f, 0f, outH.toFloat(),
                intArrayOf(0x54000000, 0x0A000000, 0x00000000, 0x38000000, 0x9E000000.toInt()),
                floatArrayOf(0f, 0.26f, 0.48f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, radius, radius, overlayPaint)
        }

        val strokeW = max(1.2f, outW / 320f)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            color = if (isGlass) 0x52FFFFFF else 0x2EFFFFFF
        }
        val inset = strokeW * 0.5f
        canvas.drawRoundRect(
            RectF(inset, inset, outW - inset, outH - inset),
            (radius - inset).coerceAtLeast(1f),
            (radius - inset).coerceAtLeast(1f),
            borderPaint
        )

        if (src !== out) src.recycle()
        return out
    }

    /* imagem da cena gerada pelo app (uma por tipo de tempo, de dia e de noite; prefere PNG sem compressão) */
    private fun sceneBitmap(ctx: Context, wDp: Float, hDp: Float, c: Int, day: Boolean): Bitmap? = try {
        val dir = settingsFile(ctx)?.parentFile
        val sz = if (wDp / hDp.coerceAtLeast(1f) < 1.35f) "s" else "w"
        val altSz = if (sz == "s") "w" else "s"
        val k = kind(c)
        val dn = if (day) "d" else "n"
        val candidates = listOf(
            "ceu-scn-$sz-$k-$dn.png", "ceu-scn-$sz-$k-$dn.jpg",
            "ceu-scn-$altSz-$k-$dn.png", "ceu-scn-$altSz-$k-$dn.jpg",
            "ceu-scn-$sz-cloudy-$dn.png", "ceu-scn-$sz-cloudy-$dn.jpg",
            "ceu-scn-$sz-clear-$dn.png", "ceu-scn-$sz-clear-$dn.jpg"
        )
        val f = dir?.let { d -> candidates.map { File(d, it) }.firstOrNull { it.exists() && it.length() > 0L } }
        f?.let { decodeArgb(it) }?.let { prepareCardBitmap(it, wDp, hDp, isGlass = false) }
    } catch (_: Throwable) { null }

    /* fundo de vidro gerado pelo app a partir da captura do ecrã inicial */
    private fun glassBitmap(ctx: Context, type: String, wDp: Float, hDp: Float): Bitmap? = try {
        val dir = settingsFile(ctx)?.parentFile
        val f = dir?.let { d ->
            listOf("ceu-glass-$type.png", "ceu-glass-$type.jpg")
                .map { File(d, it) }
                .firstOrNull { it.exists() && it.length() > 0L }
        }
        f?.let { decodeArgb(it) }?.let { prepareCardBitmap(it, wDp, hDp, isGlass = true) }
    } catch (_: Throwable) { null }

    fun settings(ctx: Context): JSONObject? = try {
        settingsFile(ctx)?.readText()?.let { JSONObject(it) }
    } catch (_: Exception) { null }

    fun cached(ctx: Context): JSONObject? = try {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("fc", null)?.let { JSONObject(it) }
    } catch (_: Exception) { null }

    private fun fetchUrl(url: String): JSONObject? {
        var con: HttpURLConnection? = null
        return try {
            con = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "Ceu-Tempo-Widget/0.2")
                setRequestProperty("Accept", "application/json")
            }
            if (con.responseCode !in 200..299) return null
            val txt = con.inputStream.bufferedReader().use { it.readText() }
            val j = JSONObject(txt)
            if (j.optBoolean("error", false) || !j.has("hourly")) null else j
        } catch (_: Exception) {
            null
        } finally {
            try { con?.disconnect() } catch (_: Exception) {}
        }
    }

    fun fetch(ctx: Context): Boolean {
        val s = settings(ctx) ?: return false
        val lat = s.optDouble("lat", Double.NaN)
        val lon = s.optDouble("lon", Double.NaN)
        if (lat.isNaN() || lon.isNaN()) return false
        val model = s.optString("source", "auto")
        val base = StringBuilder("https://api.open-meteo.com/v1/forecast?latitude=")
            .append(String.format(Locale.US, "%.4f", lat)).append("&longitude=").append(String.format(Locale.US, "%.4f", lon))
            .append("&timezone=auto&forecast_days=7")
            .append("&current=temperature_2m,apparent_temperature,is_day,weather_code")
            .append("&hourly=temperature_2m,weather_code,is_day,precipitation_probability")
            .append("&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max")
        if (s.optString("tu", "c") == "f") base.append("&temperature_unit=fahrenheit")

        val modelsToTry = when {
            model == "ecmwf_ifs" -> listOf("ecmwf_ifs", "ecmwf_ifs025", "")
            model.isNotEmpty() && model != "auto" -> listOf(model, "")
            else -> listOf("")
        }
        var j: JSONObject? = null
        for (m in modelsToTry) {
            val url = if (m.isEmpty()) base.toString() else "$base&models=$m"
            j = fetchUrl(url)
            if (j != null) break
        }
        if (j == null) return false
        j.put("_name", s.optString("name", ""))
        j.put("_sts", s.optLong("ts", 0))
        j.put("_ts", System.currentTimeMillis())
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("fc", j.toString()).apply()
        return true
    }

    /* Só vai à internet se a última atualização for mais antiga que o intervalo escolhido no app
     * (ou se a localização/unidades/modelo mudaram desde então). */
    fun needsFetch(ctx: Context): Boolean {
        val s = settings(ctx) ?: return false
        val c = cached(ctx) ?: return true
        if (s.optLong("ts", 0) > c.optLong("_sts", 0)) return true
        val wmin = s.optInt("wmin", 30).coerceAtLeast(30)
        return System.currentTimeMillis() - c.optLong("_ts", 0) >= wmin * 60_000L - 120_000L
    }

    /* Chamado quando o utilizador sai do app: redesenha logo os widgets com novas imagens/estilos
     * e atualiza a previsão em segundo plano se necessário. */
    fun onAppPaused(ctx: Context) {
        val app = ctx.applicationContext
        thread {
            try {
                drawAll(app)
                if (needsFetch(app) && fetching.compareAndSet(false, true)) {
                    try {
                        if (fetch(app)) drawAll(app)
                    } finally {
                        fetching.set(false)
                    }
                }
            } catch (_: Throwable) {}
        }
    }

    /* ---------- idioma: espelha sempre o idioma escolhido no app ----------
     * O app grava "lang" em ceu-widget.json (cfg.lang); sem escolha guardada, inglês.
     * As chaves são as mesmas do dicionário I18N do app (src/index.html) e os valores
     * [en, pt, es, de] foram copiados de lá, para o widget e o app concordarem. */
    private val LANGS = arrayOf("en", "pt", "es", "de")

    private fun widgetLang(ctx: Context): String {
        val l = settings(ctx)?.optString("lang", "en") ?: "en"
        return if (l in LANGS) l else "en"
    }

    private fun widgetLocale(lang: String): Locale = when (lang) {
        "pt" -> Locale("pt", "PT")
        "es" -> Locale("es", "ES")
        "de" -> Locale("de", "DE")
        else -> Locale.ENGLISH
    }

    private val TR = mapOf(
        "Céu limpo" to arrayOf("Clear sky", "Céu limpo", "Cielo despejado", "Klarer Himmel"),
        "Noite limpa" to arrayOf("Clear night", "Noite limpa", "Noche despejada", "Klare Nacht"),
        "Pouco nublado" to arrayOf("Mostly clear", "Pouco nublado", "Poco nuboso", "Wenig bewölkt"),
        "Noite pouco nublada" to arrayOf("Mostly clear night", "Noite pouco nublada", "Noche poco nubosa", "Wenig bewölkte Nacht"),
        "Parcialmente nublado" to arrayOf("Partly cloudy", "Parcialmente nublado", "Parcialmente nublado", "Teilweise bewölkt"),
        "Nublado" to arrayOf("Cloudy", "Nublado", "Nublado", "Bewölkt"),
        "Nevoeiro" to arrayOf("Fog", "Nevoeiro", "Niebla", "Nebel"),
        "Chuvisco" to arrayOf("Drizzle", "Chuvisco", "Llovizna", "Nieselregen"),
        "Chuva fraca" to arrayOf("Light rain", "Chuva fraca", "Lluvia ligera", "Leichter Regen"),
        "Chuva" to arrayOf("Rain", "Chuva", "Lluvia", "Regen"),
        "Chuva forte" to arrayOf("Heavy rain", "Chuva forte", "Lluvia intensa", "Starker Regen"),
        "Neve" to arrayOf("Snow", "Neve", "Nieve", "Schnee"),
        "Aguaceiros" to arrayOf("Showers", "Aguaceiros", "Chubascos", "Schauer"),
        "Aguaceiros fortes" to arrayOf("Heavy showers", "Aguaceiros fortes", "Chubascos intensos", "Starke Schauer"),
        "Aguaceiros de neve" to arrayOf("Snow showers", "Aguaceiros de neve", "Chubascos de nieve", "Schneeschauer"),
        "Trovoada" to arrayOf("Thunderstorm", "Trovoada", "Tormenta", "Gewitter"),
        "Trovoada com granizo" to arrayOf("Thunderstorm with hail", "Trovoada com granizo", "Tormenta con granizo", "Gewitter mit Hagel"),
        "Hoje" to arrayOf("Today", "Hoje", "Hoy", "Heute"),
        "Máx." to arrayOf("Max.", "Máx.", "Máx.", "Max."),
        "Mín." to arrayOf("Min.", "Mín.", "Mín.", "Min."),
        "Sensação" to arrayOf("Feels like", "Sensação", "Sensación térmica", "Gefühlt"),
        "Abre o app para definir o local" to arrayOf("Open the app to set the place", "Abre o app para definir o local", "Abre la app para definir el lugar", "Öffne die App, um den Ort festzulegen"),
        "A obter a previsão…" to arrayOf("Getting the forecast…", "A obter a previsão…", "Obteniendo la previsión…", "Vorhersage wird abgerufen…")
    )

    private fun tr(lang: String, key: String): String {
        val idx = LANGS.indexOf(lang).coerceAtLeast(0)
        return TR[key]?.getOrNull(idx) ?: key
    }

    /* ---------- textos e ícones ---------- */
    private fun kind(c: Int): String = when {
        c == 0 || c == 1 -> "clear"
        c == 2 -> "partly"
        c == 3 -> "cloudy"
        c == 45 || c == 48 -> "fog"
        c in 51..67 || c in 80..82 -> "rain"
        c in 71..77 || c == 85 || c == 86 -> "snow"
        c >= 95 -> "storm"
        else -> "cloudy"
    }

    fun cond(c: Int, day: Boolean, lang: String = "en"): String {
        val key = when (c) {
            0 -> if (day) "Céu limpo" else "Noite limpa"
            1 -> if (day) "Pouco nublado" else "Noite pouco nublada"
            2 -> "Parcialmente nublado"
            3 -> "Nublado"
            45, 48 -> "Nevoeiro"
            51, 53, 55, 56, 57 -> "Chuvisco"
            61 -> "Chuva fraca"
            63 -> "Chuva"
            65, 66, 67 -> "Chuva forte"
            71, 73, 75, 77 -> "Neve"
            80, 81 -> "Aguaceiros"
            82 -> "Aguaceiros fortes"
            85, 86 -> "Aguaceiros de neve"
            95 -> "Trovoada"
            96, 99 -> "Trovoada com granizo"
            else -> return "—"
        }
        return tr(lang, key)
    }

    private fun isMonoIcon(c: Int, day: Boolean): Boolean = when (kind(c)) {
        "clear", "partly" -> !day
        "rain", "storm" -> false
        else -> true
    }

    fun icon(c: Int, day: Boolean, light: Boolean = false): Int = when (kind(c)) {
        "clear" -> if (day) (if (light) R.drawable.wi_clear_day_light else R.drawable.wi_clear_day) else R.drawable.wi_clear_night
        "partly" -> if (day) (if (light) R.drawable.wi_partly_day_light else R.drawable.wi_partly_day) else R.drawable.wi_partly_night
        "fog" -> R.drawable.wi_fog
        "rain" -> if (light) R.drawable.wi_rain_light else R.drawable.wi_rain
        "snow" -> R.drawable.wi_snow
        "storm" -> if (light) R.drawable.wi_storm_light else R.drawable.wi_storm
        else -> R.drawable.wi_cloudy
    }

    private fun bg(c: Int, day: Boolean): Int = when (kind(c)) {
        "clear", "partly" -> if (day) R.drawable.wbg_clear else R.drawable.wbg_night
        "rain" -> R.drawable.wbg_rain
        "storm" -> R.drawable.wbg_storm
        "snow" -> R.drawable.wbg_snow
        "fog" -> R.drawable.wbg_fog
        else -> if (day) R.drawable.wbg_cloudy else R.drawable.wbg_night_cloudy
    }

    private fun deg(v: Double): String = if (v.isNaN()) "–" else "${v.roundToInt()}°"
    /* Abreviatura do dia da semana no idioma do widget, via Locale
     * (ex.: "Sun" / "dom" / "So"), sem abreviaturas fixas em português. */
    private fun weekdayShort(lang: String, cal: Calendar): String =
        SimpleDateFormat("EEE", widgetLocale(lang)).format(cal.time).trimEnd('.')

    private fun tzFor(j: JSONObject): TimeZone =
        if (j.has("utc_offset_seconds")) SimpleTimeZone(j.optInt("utc_offset_seconds", 0) * 1000, "LOC")
        else TimeZone.getDefault()

    private fun nowIndex(times: JSONArray, tz: TimeZone): Int {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH", Locale.US).apply { timeZone = tz }
        val key = sdf.format(Date())
        for (i in 0 until times.length()) if (times.optString(i).startsWith(key)) return i
        return 0
    }

    private fun safeSub(s: String, start: Int, end: Int): String =
        if (s.length >= end && start >= 0) s.substring(start, end) else ""

    /* ---------- desenhar ---------- */
    private val CELLS = arrayOf(
        intArrayOf(R.id.c0t, R.id.c0i, R.id.c0v, R.id.c0p), intArrayOf(R.id.c1t, R.id.c1i, R.id.c1v, R.id.c1p),
        intArrayOf(R.id.c2t, R.id.c2i, R.id.c2v, R.id.c2p), intArrayOf(R.id.c3t, R.id.c3i, R.id.c3v, R.id.c3p),
        intArrayOf(R.id.c4t, R.id.c4i, R.id.c4v, R.id.c4p), intArrayOf(R.id.c5t, R.id.c5i, R.id.c5v, R.id.c5p)
    )

    /* ---------- tamanhos adaptativos: pequeno / médio / grande ----------
     * O layout é escolhido pelo tamanho real (dp) que o launcher deu ao widget,
     * para o mesmo widget caber de 1x1 até 4x3 sem cortar texto:
     *  - SMALL: só o essencial (temperatura + ícone; variantes "_s" estreitas
     *    para 1 célula de largura e "_sw" baixas e largas para 2x1 / 2x2);
     *  - MEDIUM ("_m"): acrescenta cidade/condição (e parte da faixa de previsão);
     *  - LARGE: o layout completo original.
     * 1 célula ≈ 40dp no mínimo do Android (70*n-30), 2 ≈ 110dp, 4 ≈ 250dp;
     * os limiares abaixo ficam entre células para absorver launchers diferentes. */
    private enum class WidgetTier { SMALL, MEDIUM, LARGE }

    private fun tierFor(type: String, wDp: Float, hDp: Float): WidgetTier = when (type) {
        "hours", "days" -> when {
            wDp < 150f || hDp < 82f -> WidgetTier.SMALL
            wDp < 242f || hDp < 105f -> WidgetTier.MEDIUM
            else -> WidgetTier.LARGE
        }
        "clock" -> when {
            wDp < 150f || hDp < 82f -> WidgetTier.SMALL
            wDp < 242f || hDp < 108f -> WidgetTier.MEDIUM
            else -> WidgetTier.LARGE
        }
        "compact" -> when {
            wDp < 150f || hDp < 78f -> WidgetTier.SMALL
            wDp < 242f || hDp < 105f -> WidgetTier.MEDIUM
            else -> WidgetTier.LARGE
        }
        /* mini, small (Agora) e scene partilham os mesmos limiares */
        else -> when {
            wDp < 155f || hDp < 88f -> WidgetTier.SMALL
            wDp < 235f || hDp < 130f -> WidgetTier.MEDIUM
            else -> WidgetTier.LARGE
        }
    }

    private fun layoutFor(type: String, wDp: Float, hDp: Float): Int {
        val tier = tierFor(type, wDp, hDp)
        /* Dentro do SMALL: estreito (1 célula) empilha ícone+temperatura;
         * largo e baixo (2x1, ou 2x2) usa a variante horizontal. */
        val narrow = wDp < 105f
        return when (type) {
            "scene" -> when (tier) {
                WidgetTier.SMALL -> if (narrow) R.layout.ceu_widget_scene_s else R.layout.ceu_widget_scene_sw
                WidgetTier.MEDIUM -> R.layout.ceu_widget_scene_m
                WidgetTier.LARGE -> R.layout.ceu_widget_scene
            }
            "clock" -> when (tier) {
                WidgetTier.SMALL -> if (narrow) R.layout.ceu_widget_clock_s else R.layout.ceu_widget_clock_sw
                WidgetTier.MEDIUM -> R.layout.ceu_widget_clock_m
                WidgetTier.LARGE -> R.layout.ceu_widget_clock
            }
            "compact" -> when (tier) {
                WidgetTier.SMALL -> if (narrow) R.layout.ceu_widget_compact_s else R.layout.ceu_widget_compact_sw
                WidgetTier.MEDIUM -> R.layout.ceu_widget_compact_m
                WidgetTier.LARGE -> R.layout.ceu_widget_compact
            }
            "hours", "days" -> when (tier) {
                WidgetTier.SMALL -> if (narrow) R.layout.ceu_widget_wide_s else R.layout.ceu_widget_wide_sw
                WidgetTier.MEDIUM -> R.layout.ceu_widget_wide_m
                WidgetTier.LARGE -> R.layout.ceu_widget_wide
            }
            /* "small" (Agora) e "mini" partilham a mesma família de layouts */
            else -> when (tier) {
                WidgetTier.SMALL -> if (narrow) R.layout.ceu_widget_small_s else R.layout.ceu_widget_small_sw
                WidgetTier.MEDIUM -> R.layout.ceu_widget_small_m
                WidgetTier.LARGE -> R.layout.ceu_widget_small
            }
        }
    }

    private fun widgetSizeDp(ctx: Context, opts: Bundle?, type: String): Pair<Float, Float> {
        /* Sem opções do launcher, assume o tamanho padrão (pequeno) de cada tipo */
        val defW = 110f
        val defH = when (type) {
            "mini", "small", "compact" -> 55f
            else -> 110f
        }
        if (opts == null) return defW to defH
        val land = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val w = opts.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val h = opts.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        return (if (w > 0) w.toFloat() else defW) to (if (h > 0) h.toFloat() else defH)
    }

    /* aplica o estilo escolhido no app: clássico, vidro fosco escuro, vidro fosco claro ou imagem da cena */
    private fun applyStyle(
        ctx: Context,
        v: RemoteViews,
        type: String,
        style: String,
        code: Int,
        day: Boolean,
        wDp: Float,
        hDp: Float,
        forceClassic: Boolean = false
    ): Boolean {
        var st = if (forceClassic) "classic" else if (type == "scene") "scene" else style
        var bmp: Bitmap? = null
        if (st == "scene") {
            bmp = sceneBitmap(ctx, wDp, hDp, code, day)
            if (bmp == null) st = "classic"
        }
        /* O mini partilha o fundo de vidro do Agora (o app só gera um por tipo conhecido) */
        if (st == "glass") bmp = glassBitmap(ctx, if (type == "mini") "small" else type, wDp, hDp)
        val light = st == "frost"
        if (bmp != null) {
            /* Bitmap já tem cantos arredondados anti-aliased, véu e borda: fundo transparente evita rebarbas */
            v.setInt(R.id.w_root, "setBackgroundResource", 0)
            v.setImageViewBitmap(R.id.w_bg, bmp)
            v.setViewVisibility(R.id.w_bg, View.VISIBLE)
            v.setViewVisibility(R.id.w_scrim, View.GONE)
        } else {
            v.setViewVisibility(R.id.w_bg, View.GONE)
            v.setViewVisibility(R.id.w_scrim, View.GONE)
            when (st) {
                "glass" -> v.setInt(R.id.w_root, "setBackgroundResource", R.drawable.wbg_glass)
                "frost" -> v.setInt(R.id.w_root, "setBackgroundResource", R.drawable.wbg_frost)
                else -> v.setInt(R.id.w_root, "setBackgroundResource", bg(code, day))
            }
        }
        val c1 = if (light) Color.parseColor("#FF18202E") else Color.WHITE
        val c2 = if (light) Color.parseColor("#D918202E") else Color.parseColor("#F0FFFFFF")
        val c3 = if (light) Color.parseColor("#A618202E") else Color.parseColor("#CCFFFFFF")
        v.setTextColor(R.id.w_city, c1)
        v.setTextColor(R.id.w_temp, c1)
        v.setTextColor(R.id.w_cond, c2)
        v.setTextColor(R.id.w_hilo, c3)
        if (type == "clock") {
            v.setTextColor(R.id.w_clock, c1)
            v.setTextColor(R.id.w_date, c2)
        }
        val tint = if (light) Color.parseColor("#FF2C3648") else Color.TRANSPARENT
        v.setInt(R.id.w_refresh, "setColorFilter", tint)
        if (type == "compact") {
            v.setInt(R.id.w_pin, "setColorFilter", tint)
            v.setTextColor(R.id.w_hilo, c1)
            for (k in 0 until 5) {
                v.setTextColor(CELLS[k][0], c2)
                v.setTextColor(CELLS[k][2], c1)
            }
        }
        if (type == "hours" || type == "days") {
            for (cell in CELLS) {
                v.setTextColor(cell[0], c3)
                v.setTextColor(cell[2], c1)
                v.setTextColor(cell[3], if (light) Color.parseColor("#FF2366C9") else Color.parseColor("#FF8CC8FF"))
            }
        }
        return light
    }

    private fun setWeatherIcon(v: RemoteViews, id: Int, code: Int, day: Boolean, light: Boolean) {
        v.setImageViewResource(id, icon(code, day, light))
        val tint = if (light && isMonoIcon(code, day)) Color.parseColor("#FF2C3648") else Color.TRANSPARENT
        v.setInt(id, "setColorFilter", tint)
    }

    fun render(ctx: Context, type: String, opts: Bundle? = null): RemoteViews {
        val style = settings(ctx)?.optString("wstyle", "classic") ?: "classic"
        val lang = widgetLang(ctx)
        val (wDp, hDp) = widgetSizeDp(ctx, opts, type)
        val v = RemoteViews(ctx.packageName, layoutFor(type, wDp, hDp))
        val open = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
        if (open != null) {
            v.setOnClickPendingIntent(
                R.id.w_root,
                PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
        }
        val cls = when (type) {
            "mini" -> CeuWidgetMini::class.java
            "small" -> CeuWidgetSmall::class.java
            "hours" -> CeuWidgetHours::class.java
            "scene" -> CeuWidgetScene::class.java
            "clock" -> CeuWidgetClock::class.java
            "compact" -> CeuWidgetCompact::class.java
            else -> CeuWidgetDays::class.java
        }
        val rf = Intent(ctx, cls).setAction(ACTION_REFRESH)
        v.setOnClickPendingIntent(
            R.id.w_refresh,
            PendingIntent.getBroadcast(ctx, type.hashCode(), rf, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        )

        val j = cached(ctx)
        val h = j?.optJSONObject("hourly")
        val d = j?.optJSONObject("daily")
        val ht = h?.optJSONArray("time")
        val dt = d?.optJSONArray("time")
        if (j == null || h == null || d == null || ht == null || dt == null || ht.length() == 0 || dt.length() == 0) {
            val light = applyStyle(ctx, v, type, style, 3, true, wDp, hDp, forceClassic = (style == "scene" || type == "scene"))
            v.setTextViewText(R.id.w_city, "Céu")
            v.setTextViewText(R.id.w_temp, "–")
            setWeatherIcon(v, R.id.w_icon, 3, true, light)
            v.setTextViewText(R.id.w_cond, if (settings(ctx) == null) tr(lang, "Abre o app para definir o local") else tr(lang, "A obter a previsão…"))
            v.setTextViewText(R.id.w_hilo, "")
            return v
        }

        val tz = tzFor(j)
        val cur = j.optJSONObject("current")
        val i0 = nowIndex(ht, tz)
        val age = System.currentTimeMillis() - j.optLong("_ts", 0)
        val fresh = cur != null && age < 60 * 60 * 1000
        val hTemp = h.optJSONArray("temperature_2m")
        val hCode = h.optJSONArray("weather_code")
        val hDay = h.optJSONArray("is_day")
        val hProb = h.optJSONArray("precipitation_probability")

        val temp = if (fresh && !cur!!.optDouble("temperature_2m", Double.NaN).isNaN()) {
            cur.optDouble("temperature_2m")
        } else {
            hTemp?.optDouble(i0, Double.NaN) ?: Double.NaN
        }
        val feel = if (fresh) cur!!.optDouble("apparent_temperature", Double.NaN) else Double.NaN
        val code = if (fresh) cur!!.optInt("weather_code", 3) else (hCode?.optInt(i0, 3) ?: 3)
        val day = (if (fresh) cur!!.optInt("is_day", 1) else (hDay?.optInt(i0, 1) ?: 1)) == 1

        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }.format(Date())
        var d0 = 0
        for (k in 0 until dt.length()) if (dt.optString(k) == todayKey) { d0 = k; break }
        val tmax = d.optJSONArray("temperature_2m_max")
        val tmin = d.optJSONArray("temperature_2m_min")
        val hiToday = tmax?.optDouble(d0, Double.NaN) ?: Double.NaN
        val loToday = tmin?.optDouble(d0, Double.NaN) ?: Double.NaN

        val light = applyStyle(ctx, v, type, style, code, day, wDp, hDp)
        v.setTextViewText(R.id.w_city, j.optString("_name", "").ifEmpty { "Céu" })
        v.setTextViewText(R.id.w_temp, deg(temp))
        setWeatherIcon(v, R.id.w_icon, code, day, light)
        v.setTextViewText(R.id.w_cond, cond(code, day, lang))

        val feelSuffix = if (!feel.isNaN() && !temp.isNaN() && abs(feel - temp) >= 2.0) " · ${tr(lang, "Sensação")} ${deg(feel)}" else ""
        val hiloTxt = when (type) {
            "clock" -> "↑${deg(hiToday)} ↓${deg(loToday)}$feelSuffix"
            "small", "mini" -> "↑${deg(hiToday)} ↓${deg(loToday)}$feelSuffix"
            "scene" -> "${tr(lang, "Máx.")} ${deg(hiToday)}  ${tr(lang, "Mín.")} ${deg(loToday)}$feelSuffix"
            else -> "${tr(lang, "Máx.")} ${deg(hiToday)}  ${tr(lang, "Mín.")} ${deg(loToday)}"
        }
        v.setTextViewText(R.id.w_hilo, hiloTxt)

        val mutedColor = if (light) Color.parseColor("#8C18202E") else Color.parseColor("#B3FFFFFF")

        if (type == "compact") {
            val lo = deg(loToday)
            val hi = deg(hiToday)
            val sp = SpannableString("$lo $hi")
            sp.setSpan(ForegroundColorSpan(mutedColor), 0, lo.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            v.setTextViewText(R.id.w_hilo, sp)
            for (k in 0 until 5) {
                val i = i0 + k
                if (i >= ht.length()) {
                    v.setTextViewText(CELLS[k][0], "")
                    v.setTextViewText(CELLS[k][2], "")
                    continue
                }
                v.setTextViewText(CELLS[k][0], safeSub(ht.optString(i), 11, 16))
                val hc = hCode?.optInt(i, 3) ?: 3
                val hd = (hDay?.optInt(i, 1) ?: 1) == 1
                setWeatherIcon(v, CELLS[k][1], hc, hd, light)
                v.setTextViewText(CELLS[k][2], deg(hTemp?.optDouble(i, Double.NaN) ?: Double.NaN))
            }
        } else if (type == "hours") {
            for (k in CELLS.indices) {
                val i = i0 + 1 + k
                if (i >= ht.length()) {
                    v.setTextViewText(CELLS[k][0], "")
                    v.setTextViewText(CELLS[k][2], "")
                    v.setTextViewText(CELLS[k][3], "")
                    continue
                }
                val hr = safeSub(ht.optString(i), 11, 13)
                v.setTextViewText(CELLS[k][0], if (hr.isNotEmpty()) "${hr}h" else "")
                val hc = hCode?.optInt(i, 3) ?: 3
                val hd = (hDay?.optInt(i, 1) ?: 1) == 1
                setWeatherIcon(v, CELLS[k][1], hc, hd, light)
                v.setTextViewText(CELLS[k][2], deg(hTemp?.optDouble(i, Double.NaN) ?: Double.NaN))
                val p = hProb?.optInt(i, 0) ?: 0
                v.setTextViewText(CELLS[k][3], if (p >= 20) "$p%" else "")
            }
        } else if (type == "days") {
            val dC = d.optJSONArray("weather_code")
            val dP = d.optJSONArray("precipitation_probability_max")
            val cal = Calendar.getInstance(tz)
            for (k in CELLS.indices) {
                val i = d0 + k
                if (i >= dt.length()) {
                    v.setTextViewText(CELLS[k][0], "")
                    v.setTextViewText(CELLS[k][2], "")
                    v.setTextViewText(CELLS[k][3], "")
                    continue
                }
                val parts = dt.optString(i).split("-")
                var label = tr(lang, "Hoje")
                if (k > 0 && parts.size == 3) {
                    val y = parts[0].toIntOrNull()
                    val m = parts[1].toIntOrNull()
                    val dd = parts[2].toIntOrNull()
                    if (y != null && m != null && dd != null) {
                        cal.set(y, m - 1, dd)
                        label = weekdayShort(lang, cal)
                    }
                }
                v.setTextViewText(CELLS[k][0], label)
                setWeatherIcon(v, CELLS[k][1], dC?.optInt(i, 3) ?: 3, true, light)
                val hiStr = deg(tmax?.optDouble(i, Double.NaN) ?: Double.NaN)
                val loStr = deg(tmin?.optDouble(i, Double.NaN) ?: Double.NaN)
                val sp = SpannableString("$hiStr $loStr")
                sp.setSpan(ForegroundColorSpan(mutedColor), hiStr.length + 1, sp.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                v.setTextViewText(CELLS[k][2], sp)
                val p = dP?.optInt(i, 0) ?: 0
                v.setTextViewText(CELLS[k][3], if (p >= 20) "$p%" else "")
            }
        }
        return v
    }

    fun drawOne(ctx: Context, mgr: AppWidgetManager, widgetId: Int, type: String) {
        try {
            val opts = mgr.getAppWidgetOptions(widgetId)
            val views = render(ctx, type, opts)
            mgr.updateAppWidget(widgetId, views)
        } catch (_: Throwable) {}
    }

    fun drawAll(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val all = listOf(
            Pair(CeuWidgetMini::class.java, "mini"),
            Pair(CeuWidgetSmall::class.java, "small"),
            Pair(CeuWidgetHours::class.java, "hours"),
            Pair(CeuWidgetDays::class.java, "days"),
            Pair(CeuWidgetScene::class.java, "scene"),
            Pair(CeuWidgetClock::class.java, "clock"),
            Pair(CeuWidgetCompact::class.java, "compact")
        )
        for ((cls, type) in all) {
            val ids = try { mgr.getAppWidgetIds(ComponentName(ctx, cls)) } catch (_: Throwable) { IntArray(0) }
            for (id in ids) drawOne(ctx, mgr, id, type)
        }
    }
}

abstract class CeuWidgetBase(private val widgetType: String) : AppWidgetProvider() {
    private fun refreshAsync(ctx: Context) {
        val app = ctx.applicationContext
        val pending = goAsync()
        thread {
            try {
                CeuWidgetData.fetch(app)
                CeuWidgetData.drawAll(app)
            } catch (_: Throwable) {
            } finally {
                pending.finish()
            }
        }
    }

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) CeuWidgetData.drawOne(ctx, mgr, id, widgetType)
        if (CeuWidgetData.needsFetch(ctx)) refreshAsync(ctx)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        super.onAppWidgetOptionsChanged(ctx, mgr, appWidgetId, newOptions)
        CeuWidgetData.drawOne(ctx, mgr, appWidgetId, widgetType)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == CeuWidgetData.ACTION_REFRESH) refreshAsync(ctx)
    }
}

class CeuWidgetMini : CeuWidgetBase("mini")
class CeuWidgetSmall : CeuWidgetBase("small")
class CeuWidgetHours : CeuWidgetBase("hours")
class CeuWidgetDays : CeuWidgetBase("days")
class CeuWidgetScene : CeuWidgetBase("scene")
class CeuWidgetClock : CeuWidgetBase("clock")
class CeuWidgetCompact : CeuWidgetBase("compact")
