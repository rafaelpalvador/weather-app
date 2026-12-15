package app.ceu.tempo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.location.Location
import android.os.Build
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
 * em ceu-widget.json); sem escolha guardada, inglês. Não há idioma próprio do widget.
 * Notificações: no mesmo ciclo de atualização, publica avisos de chuva em breve,
 * mau tempo (IPMA/MeteoAlarm) e o resumo da manhã, se ligados nas definições. */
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

    private fun cardDims(wDp: Float, hDp: Float): Triple<Int, Int, Float> {
        val safeW = wDp.coerceIn(40f, 700f)
        val safeH = hDp.coerceIn(40f, 700f)
        val aspect = (safeW / safeH).coerceIn(0.45f, 4.0f)
        val outW = sqrt(MAX_BITMAP_PIXELS * aspect).roundToInt().coerceIn(220, 720)
        val outH = (outW / aspect).roundToInt().coerceIn(140, 640)
        val radius = (28f / safeW * outW).coerceIn(16f, min(outW, outH) * 0.44f)
        return Triple(outW, outH, radius)
    }

    private fun weatherAccentColor(code: Int, day: Boolean): Int = when (kind(code)) {
        "clear" -> if (day) 0xFF56A8FF.toInt() else 0xFF6B7CFF.toInt()
        "partly" -> if (day) 0xFF6BB2FF.toInt() else 0xFF6E7EE8.toInt()
        "rain" -> 0xFF52A8FF.toInt()
        "storm" -> 0xFFA68BFF.toInt()
        "snow" -> 0xFF9AD8FF.toInt()
        "fog" -> 0xFF9FB0C4.toInt()
        else -> if (day) 0xFF7EA2CC.toInt() else 0xFF5E73A4.toInt()
    }

    private fun drawGlassBezel(canvas: Canvas, outW: Int, outH: Int, radius: Float, topCol: Int, botCol: Int, innerCol: Int = 0) {
        val strokeW = max(1.4f, outW / 270f)
        val inset = strokeW * 0.5f
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            shader = LinearGradient(
                0f, 0f, outW.toFloat(), outH.toFloat(),
                intArrayOf(topCol, botCol),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(
            RectF(inset, inset, outW - inset, outH - inset),
            (radius - inset).coerceAtLeast(1f),
            (radius - inset).coerceAtLeast(1f),
            borderPaint
        )
        if (innerCol != 0) {
            val inOff = strokeW + 0.6f
            val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(0.8f, strokeW * 0.55f)
                color = innerCol
            }
            canvas.drawRoundRect(
                RectF(inOff, inOff, outW - inOff, outH - inOff),
                (radius - inOff).coerceAtLeast(1f),
                (radius - inOff).coerceAtLeast(1f),
                innerPaint
            )
        }
    }

    /* Recorta com center-crop exato para a proporção real do widget, aplica cantos arredondados
     * suaves (28dp anti-aliased) e acabamento de Liquid Glass, Frost Glass ou cena. */
    private fun prepareCardBitmap(src: Bitmap, wDp: Float, hDp: Float, style: String): Bitmap {
        val (outW, outH, radius) = cardDims(wDp, hDp)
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
        when (style) {
            "liquid" -> {
                overlayPaint.shader = LinearGradient(
                    0f, 0f, outW * 0.85f, outH.toFloat(),
                    intArrayOf(0x36FFFFFF, 0x0CFFFFFF, 0x22101A2C),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, overlayPaint)
                overlayPaint.shader = RadialGradient(
                    outW * 0.14f, 0f, max(outW, outH) * 0.78f,
                    intArrayOf(0x42FFFFFF, 0x00FFFFFF),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, overlayPaint)
                drawGlassBezel(canvas, outW, outH, radius, 0xB8FFFFFF.toInt(), 0x45B8DCFF, 0x220A1222)
            }
            "frost" -> {
                overlayPaint.shader = LinearGradient(
                    0f, 0f, outW * 0.5f, outH.toFloat(),
                    intArrayOf(0xB8F8FBFF.toInt(), 0xA8E9F0FA.toInt(), 0xB2DDE7F5.toInt()),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, overlayPaint)
                overlayPaint.shader = RadialGradient(
                    outW * 0.16f, 0f, max(outW, outH) * 0.75f,
                    intArrayOf(0x66FFFFFF, 0x00FFFFFF),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, overlayPaint)
                drawGlassBezel(canvas, outW, outH, radius, 0xF0FFFFFF.toInt(), 0x7AFFFFFF, 0x1A18202E)
            }
            "frost_dark" -> {
                overlayPaint.shader = LinearGradient(
                    0f, 0f, 0f, outH.toFloat(),
                    intArrayOf(0x9C182133.toInt(), 0xAD101726.toInt(), 0xBA0A0F1A.toInt()),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, overlayPaint)
                overlayPaint.shader = RadialGradient(
                    outW * 0.14f, 0f, max(outW, outH) * 0.72f,
                    intArrayOf(0x28FFFFFF, 0x00FFFFFF),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, overlayPaint)
                drawGlassBezel(canvas, outW, outH, radius, 0x5CFFFFFF, 0x22FFFFFF)
            }
            else -> {
                /* Cena: véu equilibrado protege texto em cima/em baixo mantendo o centro vivo e nítido */
                overlayPaint.shader = LinearGradient(
                    0f, 0f, 0f, outH.toFloat(),
                    intArrayOf(0x52000000, 0x08000000, 0x00000000, 0x36000000, 0x9C000000.toInt()),
                    floatArrayOf(0f, 0.25f, 0.48f, 0.73f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, overlayPaint)
                drawGlassBezel(canvas, outW, outH, radius, 0x4CFFFFFF, 0x20FFFFFF)
            }
        }

        if (src !== out) src.recycle()
        return out
    }

    /* Superfícies procedurais de alta qualidade (Liquid Glass, Frost Glass claro/escuro,
     * Sem cena escuro e Clássico) com cantos 28dp anti-aliased e brilho especular real. */
    private fun renderProceduralCard(style: String, code: Int, day: Boolean, wDp: Float, hDp: Float): Bitmap? = try {
        val (outW, outH, radius) = cardDims(wDp, hDp)
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val rect = RectF(0f, 0f, outW.toFloat(), outH.toFloat())
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        val acc = weatherAccentColor(code, day)
        val accR = Color.red(acc)
        val accG = Color.green(acc)
        val accB = Color.blue(acc)

        when (style) {
            "liquid" -> {
                /* Translúcido cristalino: deixa o papel de parede real aparecer através do vidro
                 * com refração diagonal, brilho especular superior e contorno luminoso de 2 camadas. */
                p.shader = LinearGradient(
                    0f, 0f, outW.toFloat(), outH.toFloat(),
                    intArrayOf(
                        Color.argb(92, 224, 238, 255),
                        Color.argb(58, (150 + accR) / 2, (176 + accG) / 2, (214 + accB) / 2),
                        Color.argb(82, 34, 48, 76)
                    ),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, p)

                /* Faixa diagonal de refração luminosa */
                p.shader = LinearGradient(
                    outW * 0.05f, 0f, outW * 0.65f, outH.toFloat(),
                    intArrayOf(0x00FFFFFF, 0x36FFFFFF, 0x0AFFFFFF, 0x00FFFFFF),
                    floatArrayOf(0f, 0.24f, 0.48f, 0.78f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, p)

                /* Brilho especular suave no topo esquerdo */
                p.shader = RadialGradient(
                    outW * 0.16f, outH * 0.02f, max(outW, outH) * 0.75f,
                    intArrayOf(0x52FFFFFF, 0x16FFFFFF, 0x00FFFFFF),
                    floatArrayOf(0f, 0.42f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, p)

                /* Reflexo cáustico colorido no canto inferior direito */
                p.shader = RadialGradient(
                    outW * 0.88f, outH * 0.96f, max(outW, outH) * 0.68f,
                    intArrayOf(Color.argb(56, accR, accG, accB), 0x00FFFFFF),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, p)

                drawGlassBezel(canvas, outW, outH, radius, 0xCCFFFFFF.toInt(), 0x56B8DCFF, 0x240C1628)
            }
            "frost" -> {
                /* Frost Glass claro: cristal leitoso acetinado com leve transparência */
                p.shader = LinearGradient(
                    0f, 0f, outW * 0.75f, outH.toFloat(),
                    intArrayOf(0xE0FAFCFF.toInt(), 0xD4ECF2FA.toInt(), 0xDBDCE6F4.toInt()),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, p)

                p.shader = RadialGradient(
                    outW * 0.18f, 0f, max(outW, outH) * 0.76f,
                    intArrayOf(0x88FFFFFF.toInt(), 0x1EFFFFFF, 0x00FFFFFF),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, p)

                p.shader = RadialGradient(
                    outW * 0.9f, outH * 0.95f, max(outW, outH) * 0.65f,
                    intArrayOf(Color.argb(30, accR, accG, accB), 0x00FFFFFF),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, p)

                drawGlassBezel(canvas, outW, outH, radius, 0xF5FFFFFF.toInt(), 0x85FFFFFF.toInt(), 0x1A18202E)
            }
            "frost_dark" -> {
                /* Frost Glass escuro: vidro fumado acetinado, ótimo contraste sobre qualquer fundo */
                p.shader = LinearGradient(
                    0f, 0f, outW * 0.8f, outH.toFloat(),
                    intArrayOf(0xD21C2538.toInt(), 0xCC131B2A.toInt(), 0xDA0B101B.toInt()),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, p)

                p.shader = RadialGradient(
                    outW * 0.12f, 0f, max(outW, outH) * 0.78f,
                    intArrayOf(Color.argb(48, accR, accG, accB), 0x00FFFFFF),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, p)

                p.shader = LinearGradient(
                    0f, 0f, 0f, outH * 0.36f,
                    intArrayOf(0x28FFFFFF, 0x00FFFFFF),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, p)

                drawGlassBezel(canvas, outW, outH, radius, 0x62FFFFFF, 0x24FFFFFF)
            }
            "minimal" -> {
                /* Sem cena (cartão escuro): combina com os novos cartões do app Céu */
                p.shader = LinearGradient(
                    0f, 0f, outW * 0.65f, outH.toFloat(),
                    intArrayOf(0xF221293C.toInt(), 0xF5151B2A.toInt(), 0xFA0E131E.toInt()),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, p)

                p.shader = RadialGradient(
                    outW * 0.08f, outH * 0.04f, max(outW, outH) * 0.72f,
                    intArrayOf(Color.argb(56, accR, accG, accB), 0x00000000),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, p)

                drawGlassBezel(canvas, outW, outH, radius, 0x38FFFFFF, 0x16FFFFFF)
            }
            else -> {
                /* Clássico: gradiente atmosférico do céu com brilho subtil no topo */
                val stops = when (kind(code)) {
                    "clear", "partly" -> if (day) intArrayOf(0xFF1950B6.toInt(), 0xFF2D74D6.toInt(), 0xFF539DE8.toInt())
                                         else intArrayOf(0xFF09112A.toInt(), 0xFF131F44.toInt(), 0xFF20305E.toInt())
                    "rain" -> intArrayOf(0xFF1D2E45.toInt(), 0xFF2D4361.toInt(), 0xFF435D7E.toInt())
                    "storm" -> intArrayOf(0xFF1D1833.toInt(), 0xFF2F284E.toInt(), 0xFF453C6B.toInt())
                    "snow" -> intArrayOf(0xFF425874.toInt(), 0xFF5C7594.toInt(), 0xFF7F99B6.toInt())
                    "fog" -> intArrayOf(0xFF454F5E.toInt(), 0xFF5A6575.toInt(), 0xFF758191.toInt())
                    else -> if (day) intArrayOf(0xFF39465C.toInt(), 0xFF4F5F76.toInt(), 0xFF6B7B91.toInt())
                            else intArrayOf(0xFF101724.toInt(), 0xFF1B2435.toInt(), 0xFF2A3448.toInt())
                }
                p.shader = LinearGradient(
                    0f, 0f, outW * 0.5f, outH.toFloat(),
                    stops, floatArrayOf(0f, 0.52f, 1f), Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, p)
                p.shader = RadialGradient(
                    outW * 0.16f, 0f, max(outW, outH) * 0.8f,
                    intArrayOf(0x2EFFFFFF, 0x00FFFFFF),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, p)
                drawGlassBezel(canvas, outW, outH, radius, 0x45FFFFFF, 0x1CFFFFFF)
            }
        }
        out
    } catch (_: Throwable) { null }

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
        f?.let { decodeArgb(it) }?.let { prepareCardBitmap(it, wDp, hDp, style = "scene") }
    } catch (_: Throwable) { null }

    /* fundo de vidro gerado pelo app a partir da captura do ecrã inicial (opcional para Liquid/Frost Glass) */
    private fun glassBitmap(ctx: Context, type: String, style: String, wDp: Float, hDp: Float): Bitmap? = try {
        val dir = settingsFile(ctx)?.parentFile
        val f = dir?.let { d ->
            listOf("ceu-glass-$type.png", "ceu-glass-$type.jpg")
                .map { File(d, it) }
                .firstOrNull { it.exists() && it.length() > 0L }
        }
        f?.let { decodeArgb(it) }?.let { prepareCardBitmap(it, wDp, hDp, style = style) }
    } catch (_: Throwable) { null }

    fun settings(ctx: Context): JSONObject? = try {
        settingsFile(ctx)?.readText()?.let { JSONObject(it) }
    } catch (_: Exception) { null }

    fun cached(ctx: Context): JSONObject? = try {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("fc", null)?.let { JSONObject(it) }
    } catch (_: Exception) { null }

    private fun httpGetText(url: String): String? {
        var con: HttpURLConnection? = null
        return try {
            con = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "Ceu-Tempo-Widget/0.2")
                setRequestProperty("Accept", "application/json")
            }
            if (con.responseCode !in 200..299) return null
            con.inputStream.bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            try { con?.disconnect() } catch (_: Exception) {}
        }
    }

    private fun fetchUrl(url: String): JSONObject? {
        val txt = httpGetText(url) ?: return null
        return try {
            val j = JSONObject(txt)
            if (j.optBoolean("error", false) || !j.has("hourly")) null else j
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchJsonAny(url: String): JSONObject? =
        try { httpGetText(url)?.let { JSONObject(it) } } catch (_: Exception) { null }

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
            .append("&hourly=temperature_2m,weather_code,is_day,precipitation_probability,precipitation")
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
                notifyCheck(app)
            } catch (_: Throwable) {}
        }
    }

    /* ---------- idioma: espelha sempre o idioma escolhido no app ----------
     * O app grava "lang" em ceu-widget.json (cfg.lang); sem escolha guardada, inglês.
     * As chaves são as mesmas do dicionário I18N do app (src/index.html) e os valores
     * [en, pt, es, de, pl] foram copiados de lá, para o widget e o app concordarem. */
    private val LANGS = arrayOf("en", "pt", "es", "de", "pl")

    private fun widgetLang(ctx: Context): String {
        val l = settings(ctx)?.optString("lang", "en") ?: "en"
        return if (l in LANGS) l else "en"
    }

    private fun widgetLocale(lang: String): Locale = when (lang) {
        "pt" -> Locale("pt", "PT")
        "es" -> Locale("es", "ES")
        "de" -> Locale("de", "DE")
        "pl" -> Locale("pl", "PL")
        else -> Locale.ENGLISH
    }

    private val TR = mapOf(
        "Céu limpo" to arrayOf("Clear sky", "Céu limpo", "Cielo despejado", "Klarer Himmel", "Bezchmurnie"),
        "Noite limpa" to arrayOf("Clear night", "Noite limpa", "Noche despejada", "Klare Nacht", "Bezchmurna noc"),
        "Pouco nublado" to arrayOf("Mostly clear", "Pouco nublado", "Poco nuboso", "Wenig bewölkt", "Małe zachmurzenie"),
        "Noite pouco nublada" to arrayOf("Mostly clear night", "Noite pouco nublada", "Noche poco nubosa", "Wenig bewölkte Nacht", "Noc z małym zachmurzeniem"),
        "Parcialmente nublado" to arrayOf("Partly cloudy", "Parcialmente nublado", "Parcialmente nublado", "Teilweise bewölkt", "Częściowe zachmurzenie"),
        "Nublado" to arrayOf("Cloudy", "Nublado", "Nublado", "Bewölkt", "Pochmurno"),
        "Nevoeiro" to arrayOf("Fog", "Nevoeiro", "Niebla", "Nebel", "Mgła"),
        "Chuvisco" to arrayOf("Drizzle", "Chuvisco", "Llovizna", "Nieselregen", "Mżawka"),
        "Chuva fraca" to arrayOf("Light rain", "Chuva fraca", "Lluvia ligera", "Leichter Regen", "Słaby deszcz"),
        "Chuva" to arrayOf("Rain", "Chuva", "Lluvia", "Regen", "Deszcz"),
        "Chuva forte" to arrayOf("Heavy rain", "Chuva forte", "Lluvia intensa", "Starker Regen", "Silny deszcz"),
        "Neve" to arrayOf("Snow", "Neve", "Nieve", "Schnee", "Śnieg"),
        "Aguaceiros" to arrayOf("Showers", "Aguaceiros", "Chubascos", "Schauer", "Przelotny deszcz"),
        "Aguaceiros fortes" to arrayOf("Heavy showers", "Aguaceiros fortes", "Chubascos intensos", "Starke Schauer", "Silne przelotne opady deszczu"),
        "Aguaceiros de neve" to arrayOf("Snow showers", "Aguaceiros de neve", "Chubascos de nieve", "Schneeschauer", "Przelotne opady śniegu"),
        "Trovoada" to arrayOf("Thunderstorm", "Trovoada", "Tormenta", "Gewitter", "Burza"),
        "Trovoada com granizo" to arrayOf("Thunderstorm with hail", "Trovoada com granizo", "Tormenta con granizo", "Gewitter mit Hagel", "Burza z gradem"),
        "Hoje" to arrayOf("Today", "Hoje", "Hoy", "Heute", "Dziś"),
        "Máx." to arrayOf("Max.", "Máx.", "Máx.", "Max.", "Maks."),
        "Mín." to arrayOf("Min.", "Mín.", "Mín.", "Min.", "Min."),
        "Sensação" to arrayOf("Feels like", "Sensação", "Sensación térmica", "Gefühlt", "Odczuwalna"),
        "Abre o app para definir o local" to arrayOf("Open the app to set the place", "Abre o app para definir o local", "Abre la app para definir el lugar", "Öffne die App, um den Ort festzulegen", "Otwórz aplikację, aby ustawić miejsce"),
        "A obter a previsão…" to arrayOf("Getting the forecast…", "A obter a previsão…", "Obteniendo la previsión…", "Vorhersage wird abgerufen…", "Pobieranie prognozy…"),
        /* notificações: nomes de canais, modelos de texto e tipos de aviso
           (chaves e valores iguais aos do dicionário I18N do app) */
        "Amarelo" to arrayOf("Yellow", "Amarelo", "Amarillo", "Gelb", "Żółty"),
        "Laranja" to arrayOf("Orange", "Laranja", "Naranja", "Orange", "Pomarańczowy"),
        "Vermelho" to arrayOf("Red", "Vermelho", "Rojo", "Rot", "Czerwony"),
        "Aviso" to arrayOf("Warning", "Aviso", "Aviso", "Warnung", "Ostrzeżenie"),
        "Precipitação" to arrayOf("Precipitation", "Precipitação", "Precipitación", "Niederschlag", "Opady"),
        "Vento" to arrayOf("Wind", "Vento", "Viento", "Wind", "Wiatr"),
        "Agitação Marítima" to arrayOf("Rough seas", "Agitação Marítima", "Mar gruesa", "Starker Seegang", "Wzburzone morze"),
        "Tempo Quente" to arrayOf("Hot weather", "Tempo Quente", "Tiempo caluroso", "Heißes Wetter", "Upał"),
        "Tempo Frio" to arrayOf("Cold weather", "Tempo Frio", "Tiempo frío", "Kaltes Wetter", "Mróz"),
        "Neve e gelo" to arrayOf("Snow and ice", "Neve e gelo", "Nieve y hielo", "Schnee und Eis", "Śnieg i lód"),
        "Inundação" to arrayOf("Flooding", "Inundação", "Inundación", "Überschwemmung", "Powódź"),
        "Chuva e inundação" to arrayOf("Rain and flooding", "Chuva e inundação", "Lluvia e inundación", "Regen und Überschwemmung", "Deszcz i powódź"),
        "Avalanches" to arrayOf("Avalanches", "Avalanches", "Aludes", "Lawinen", "Lawiny"),
        "Incêndio florestal" to arrayOf("Forest fire", "Incêndio florestal", "Incendio forestal", "Waldbrand", "Pożar lasu"),
        "Calor extremo" to arrayOf("Extreme heat", "Calor extremo", "Calor extremo", "Extreme Hitze", "Ekstremalny upał"),
        "Frio extremo" to arrayOf("Extreme cold", "Frio extremo", "Frío extremo", "Extreme Kälte", "Ekstremalny mróz"),
        "Evento costeiro" to arrayOf("Coastal event", "Evento costeiro", "Evento costero", "Küstenereignis", "Zdarzenie przybrzeżne"),
        "Chuva em breve" to arrayOf("Rain soon", "Chuva em breve", "Lluvia pronto", "Bald Regen", "Wkrótce deszcz"),
        "Avisos de mau tempo" to arrayOf("Severe weather warnings", "Avisos de mau tempo", "Avisos de mal tiempo", "Unwetterwarnungen", "Ostrzeżenia pogodowe"),
        "Resumo da manhã" to arrayOf("Morning summary", "Resumo da manhã", "Resumen de la mañana", "Morgenübersicht", "Poranne podsumowanie"),
        "ntf.rain.title" to arrayOf("Rain on the way", "Chuva a caminho", "Lluvia en camino", "Regen im Anmarsch", "Nadchodzi deszcz"),
        "ntf.rain.body" to arrayOf("Rain in {place} around {t}.", "Chuva em {place} por volta das {t}.", "Lluvia en {place} hacia las {t}.", "Regen in {place} gegen {t} Uhr.", "Deszcz: {place}, około {t}."),
        "ntf.warn.title" to arrayOf("Weather warning · {place}", "Aviso de mau tempo · {place}", "Aviso de mal tiempo · {place}", "Unwetterwarnung · {place}", "Ostrzeżenie pogodowe · {place}"),
        "ntf.warn.body" to arrayOf("{level} · {type} · until {t}", "{level} · {type} · até {t}", "{level} · {type} · hasta {t}", "{level} · {type} · bis {t} Uhr", "{level} · {type} · do {t}"),
        "ntf.warn.many" to arrayOf("{n} warnings: {types}", "{n} avisos: {types}", "{n} avisos: {types}", "{n} Warnungen: {types}", "{n} ostrzeżeń: {types}"),
        "ntf.morn.title" to arrayOf("Today in {place}", "Hoje em {place}", "Hoy en {place}", "Heute in {place}", "Dziś: {place}"),
        "ntf.morn.rain" to arrayOf("rain around {t} — take an umbrella", "chuva por volta das {t} — leva guarda-chuva", "lluvia hacia las {t}: lleva paraguas", "Regen gegen {t} Uhr — Regenschirm mitnehmen", "deszcz około {t} — weź parasol"),
        "ntf.morn.dry" to arrayOf("no rain expected", "sem chuva prevista", "sin lluvia prevista", "kein Regen erwartet", "bez deszczu")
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

    /* Aplica o estilo escolhido no app:
     * liquid (Liquid Glass), frost (Frost Glass claro), frost_dark (Frost Glass escuro),
     * clean (Sem cena · transparente), minimal (Sem cena · escuro), classic (Clássico) ou scene (Com cena). */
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
        val norm = when (style) {
            "glass", "liquid" -> "liquid"
            "frost" -> "frost"
            "frost_dark" -> "frost_dark"
            "clean", "transparent" -> "clean"
            "minimal", "dark" -> "minimal"
            "scene" -> "scene"
            else -> "classic"
        }
        /* O widget "Cena" usa cena por padrão quando o estilo global é Clássico/Cena,
         * mas respeita explicitamente Liquid Glass, Frost Glass ou Sem cena se o utilizador os escolher. */
        var st = when {
            forceClassic -> "classic"
            type == "scene" && (norm == "classic" || norm == "scene") -> "scene"
            else -> norm
        }
        val useWall = settings(ctx)?.optBoolean("wblur", false) ?: false
        var bmp: Bitmap? = null
        if (st == "scene") {
            bmp = sceneBitmap(ctx, wDp, hDp, code, day)
            if (bmp == null) st = "classic"
        }
        if (st == "liquid" || st == "frost" || st == "frost_dark") {
            if (useWall) {
                bmp = glassBitmap(ctx, if (type == "mini") "small" else type, st, wDp, hDp)
            }
            if (bmp == null) bmp = renderProceduralCard(st, code, day, wDp, hDp)
        } else if (st == "minimal" || st == "classic") {
            bmp = renderProceduralCard(st, code, day, wDp, hDp)
        }
        val light = st == "frost"
        if (st == "clean") {
            v.setInt(R.id.w_root, "setBackgroundResource", 0)
            v.setViewVisibility(R.id.w_bg, View.GONE)
            v.setViewVisibility(R.id.w_scrim, View.GONE)
        } else if (bmp != null) {
            /* Bitmap já tem cantos arredondados 28dp anti-aliased, brilho e borda: fundo transparente evita rebarbas */
            v.setInt(R.id.w_root, "setBackgroundResource", 0)
            v.setImageViewBitmap(R.id.w_bg, bmp)
            v.setViewVisibility(R.id.w_bg, View.VISIBLE)
            v.setViewVisibility(R.id.w_scrim, View.GONE)
        } else {
            v.setViewVisibility(R.id.w_bg, View.GONE)
            v.setViewVisibility(R.id.w_scrim, View.GONE)
            when (st) {
                "liquid" -> v.setInt(R.id.w_root, "setBackgroundResource", R.drawable.wbg_liquid)
                "frost" -> v.setInt(R.id.w_root, "setBackgroundResource", R.drawable.wbg_frost)
                "frost_dark" -> v.setInt(R.id.w_root, "setBackgroundResource", R.drawable.wbg_frost_dark)
                "minimal" -> v.setInt(R.id.w_root, "setBackgroundResource", R.drawable.wbg_minimal)
                else -> v.setInt(R.id.w_root, "setBackgroundResource", bg(code, day))
            }
        }
        /* Bandeja interior da faixa de previsão adaptada ao estilo */
        if (type == "compact" || type == "hours" || type == "days") {
            val trayBg = when (st) {
                "clean" -> 0
                "frost" -> R.drawable.wbg_tray_light
                "liquid" -> R.drawable.wbg_tray_liquid
                else -> R.drawable.wbg_tray_dark
            }
            v.setInt(R.id.w_tray, "setBackgroundResource", trayBg)
        }

        val c1 = if (light) Color.parseColor("#FF111827") else Color.WHITE
        val c2 = if (light) Color.parseColor("#D918202E") else Color.parseColor("#F2FFFFFF")
        val c3 = if (light) Color.parseColor("#A618202E") else Color.parseColor("#CCFFFFFF")
        v.setTextColor(R.id.w_city, c1)
        v.setTextColor(R.id.w_temp, c1)
        v.setTextColor(R.id.w_cond, c2)
        v.setTextColor(R.id.w_hilo, c3)
        if (type == "clock") {
            v.setTextColor(R.id.w_clock, c1)
            v.setTextColor(R.id.w_date, c2)
        }
        val tint = if (light) Color.parseColor("#FF263042") else Color.TRANSPARENT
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
                v.setTextColor(cell[3], if (light) Color.parseColor("#FF1E5EC2") else Color.parseColor("#FF8CC8FF"))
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
        val style = settings(ctx)?.optString("wstyle", "liquid") ?: "liquid"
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

    /* ---------- notificações: chuva em breve, avisos laranja/vermelho, resumo da manhã ----------
     * Publicadas daqui, no ciclo de atualização dos widgets (30 min), mesmo com o
     * app fechado. As preferências vêm de ceu-widget.json ("ntf"), gravadas pelo app;
     * a permissão POST_NOTIFICATIONS é declarada pela biblioteca do plugin de
     * notificações do Tauri e pedida no app quando o utilizador liga um aviso.
     * Sem permissão, nada é publicado nem marcado como avisado. O estado anti-spam
     * vive nas SharedPreferences "ceu_notify". */
    private val notifying = AtomicBoolean(false)

    private fun tpl(s: String, vararg vars: Pair<String, String>): String {
        var out = s
        for ((k, v) in vars) out = out.replace("{$k}", v)
        return out
    }

    private fun placeName(s: JSONObject): String = s.optString("name", "").ifEmpty { "Céu" }

    private fun postNtf(
        ctx: Context, channelId: String, channelName: String, importance: Int,
        id: Int, title: String, body: String
    ): Boolean {
        return try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
            if (!nm.areNotificationsEnabled()) return false
            if (Build.VERSION.SDK_INT >= 33 &&
                ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED
            ) return false
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(NotificationChannel(channelId, channelName, importance))
            }
            val open = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
            val pi = if (open != null) PendingIntent.getActivity(
                ctx, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            ) else null
            val icon = ctx.resources.getIdentifier("ic_launcher", "mipmap", ctx.packageName)
            @Suppress("DEPRECATION")
            val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(ctx, channelId) else Notification.Builder(ctx)
            b.setSmallIcon(if (icon != 0) icon else android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setAutoCancel(true)
            if (pi != null) b.setContentIntent(pi)
            if (Build.VERSION.SDK_INT < 26) {
                b.setPriority(
                    if (importance >= NotificationManager.IMPORTANCE_HIGH) Notification.PRIORITY_HIGH
                    else Notification.PRIORITY_DEFAULT
                )
            }
            nm.notify(id, b.build())
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun notifyCheck(ctx: Context) {
        val s = settings(ctx) ?: return
        val ntf = s.optJSONObject("ntf") ?: return
        val rain = ntf.optBoolean("rain", false)
        val warn = ntf.optBoolean("warn", false)
        val morn = ntf.optBoolean("morn", false)
        if (!rain && !warn && !morn) return
        if (!notifying.compareAndSet(false, true)) return
        try {
            val lang = widgetLang(ctx)
            val prefs = ctx.getSharedPreferences("ceu_notify", Context.MODE_PRIVATE)
            if (morn) try { checkMorning(ctx, s, lang, prefs) } catch (_: Throwable) {}
            if (rain) try { checkRain(ctx, s, lang, prefs) } catch (_: Throwable) {}
            if (warn) try { checkWarnings(ctx, s, lang, prefs) } catch (_: Throwable) {}
        } catch (_: Throwable) {
        } finally {
            notifying.set(false)
        }
    }

    /* chuva a começar nos próximos 45 min (dados de 15 em 15 min, modelo automático);
       um aviso por episódio: a chave é a hora prevista de início */
    private fun checkRain(ctx: Context, s: JSONObject, lang: String, prefs: SharedPreferences) {
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("rainFetchTs", 0) < 20 * 60_000L) return
        val lat = s.optDouble("lat", Double.NaN)
        val lon = s.optDouble("lon", Double.NaN)
        if (lat.isNaN() || lon.isNaN()) return
        val url = "https://api.open-meteo.com/v1/forecast?latitude=" + String.format(Locale.US, "%.4f", lat) +
            "&longitude=" + String.format(Locale.US, "%.4f", lon) +
            "&timezone=auto&current=precipitation&minutely_15=precipitation&forecast_minutely_15=8"
        val j = fetchJsonAny(url)
        prefs.edit().putLong("rainFetchTs", now).apply()
        if (j == null) return
        val cur = j.optJSONObject("current") ?: return
        val m = j.optJSONObject("minutely_15") ?: return
        val times = m.optJSONArray("time") ?: return
        val prec = m.optJSONArray("precipitation") ?: return
        if (times.length() == 0) return
        val curT = cur.optString("time")
        var i0 = 0
        for (i in 0 until times.length()) {
            if (times.optString(i) > curT) { i0 = max(0, i - 1); break }
        }
        fun wet(idx: Int): Boolean {
            if (idx !in 0 until prec.length()) return false
            val v = prec.optDouble(idx, Double.NaN)
            return !v.isNaN() && v >= 0.1
        }
        val raining = cur.optDouble("precipitation", 0.0) >= 0.1 || wet(i0)
        var k = -1
        for (i in i0 until min(times.length(), i0 + 8)) if (wet(i)) { k = i - i0; break }
        if (!raining && k in 1..3) {
            val key = times.optString(i0 + k)
            if (prefs.getString("rainKey", "") != key) {
                val body = tpl(tr(lang, "ntf.rain.body"), "place" to placeName(s), "t" to safeSub(key, 11, 16))
                if (postNtf(ctx, "ceu_rain", tr(lang, "Chuva em breve"),
                        NotificationManager.IMPORTANCE_DEFAULT, 1001, tr(lang, "ntf.rain.title"), body)
                ) {
                    prefs.edit().putString("rainKey", key).apply()
                }
            }
        } else if (k < 0 && !prefs.getString("rainKey", "").isNullOrEmpty()) {
            prefs.edit().putString("rainKey", "").apply() /* episódio acabou: próximo pode avisar */
        }
    }

    /* resumo da manhã: uma vez por dia, na hora escolhida (janela de 3 h),
       a partir da previsão já guardada pelos widgets */
    private fun checkMorning(ctx: Context, s: JSONObject, lang: String, prefs: SharedPreferences) {
        val j = cached(ctx) ?: return
        if (System.currentTimeMillis() - j.optLong("_ts", 0) > 18 * 3600_000L) return
        val tz = tzFor(j)
        val hour = Calendar.getInstance(tz).get(Calendar.HOUR_OF_DAY)
        val mornH = s.optJSONObject("ntf")?.optInt("mornH", 7) ?: 7
        if (hour < mornH || hour > mornH + 3) return
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }.format(Date())
        if (prefs.getString("mornDate", "") == todayKey) return
        val d = j.optJSONObject("daily") ?: return
        val dt = d.optJSONArray("time") ?: return
        var di = -1
        for (i in 0 until dt.length()) if (dt.optString(i) == todayKey) { di = i; break }
        if (di < 0) return
        val lo = d.optJSONArray("temperature_2m_min")?.optDouble(di, Double.NaN) ?: Double.NaN
        val hi = d.optJSONArray("temperature_2m_max")?.optDouble(di, Double.NaN) ?: Double.NaN
        val code = d.optJSONArray("weather_code")?.optInt(di, 3) ?: 3
        var rainT = ""
        val h = j.optJSONObject("hourly")
        val ht = h?.optJSONArray("time")
        val hp = h?.optJSONArray("precipitation_probability")
        val hpr = h?.optJSONArray("precipitation")
        if (ht != null) {
            for (i in 0 until ht.length()) {
                val ts = ht.optString(i)
                if (!ts.startsWith(todayKey)) continue
                val prob = hp?.optInt(i, 0) ?: 0
                val mm = hpr?.optDouble(i, 0.0) ?: 0.0
                if (prob >= 50 || mm >= 0.3) { rainT = safeSub(ts, 11, 16); break }
            }
        }
        val body = "${deg(lo)}–${deg(hi)} · ${cond(code, true, lang)} · " +
            if (rainT.isNotEmpty()) tpl(tr(lang, "ntf.morn.rain"), "t" to rainT) else tr(lang, "ntf.morn.dry")
        val title = tpl(tr(lang, "ntf.morn.title"), "place" to placeName(s))
        if (postNtf(ctx, "ceu_morn", tr(lang, "Resumo da manhã"),
                NotificationManager.IMPORTANCE_DEFAULT, 1003, title, body)
        ) {
            prefs.edit().putString("mornDate", todayKey).apply()
        }
    }

    /* ---------- avisos de mau tempo (IPMA em Portugal, MeteoAlarm fora) ---------- */
    private data class Warn(val level: String, val type: String, val endMs: Long, val key: String)

    private fun parseTimeMs(str: String, tz: TimeZone): Long {
        if (str.isEmpty()) return 0
        val s = if (str.endsWith("Z")) str.dropLast(1) + "+00:00" else str
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd'T'HH:mm"
        )
        for (p in patterns) {
            try {
                val f = SimpleDateFormat(p, Locale.US)
                if (!p.contains("XXX")) f.timeZone = tz
                val d = f.parse(s)
                if (d != null) return d.time
            } catch (_: Exception) {}
        }
        return 0
    }

    private fun untilTxt(ms: Long, tz: TimeZone, lang: String): String {
        val cal = Calendar.getInstance(tz).apply { timeInMillis = ms }
        val today = Calendar.getInstance(tz)
        val hm = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }.format(Date(ms))
        val sameDay = cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
        return if (sameDay) hm else "${weekdayShort(lang, cal)} $hm"
    }

    private fun loadSeen(prefs: SharedPreferences, now: Long): MutableList<Pair<String, Long>> {
        val out = mutableListOf<Pair<String, Long>>()
        try {
            val arr = JSONArray(prefs.getString("warnSeen", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val e = o.optLong("e", 0)
                if (e > now) out.add(o.optString("k") to e)
            }
        } catch (_: Exception) {}
        return out
    }

    private fun saveSeen(prefs: SharedPreferences, seen: List<Pair<String, Long>>) {
        val arr = JSONArray()
        for ((k, e) in seen) arr.put(JSONObject().put("k", k).put("e", e))
        prefs.edit().putString("warnSeen", arr.toString()).apply()
    }

    private fun checkWarnings(ctx: Context, s: JSONObject, lang: String, prefs: SharedPreferences) {
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("warnFetchTs", 0) < 20 * 60_000L) return
        val lat = s.optDouble("lat", Double.NaN)
        val lon = s.optDouble("lon", Double.NaN)
        if (lat.isNaN() || lon.isNaN()) return
        val tz = cached(ctx)?.let { tzFor(it) } ?: TimeZone.getDefault()
        val cc = s.optString("cc", "")
        val inPt = if (cc.isNotEmpty()) cc == "PT" else (lat > 32 && lat < 42.3 && lon > -31.5 && lon < -6.1)
        val list = if (inPt) ipmaWarnings(lat, lon, tz, lang, prefs)
                   else meteoAlarmWarnings(s, cc, tz, lang)
        prefs.edit().putLong("warnFetchTs", now).apply()
        if (list == null) return /* falha de rede: tenta no próximo ciclo */
        val seen = loadSeen(prefs, now)
        val news = list.filter { w -> seen.none { it.first == w.key } }
        if (news.isEmpty()) {
            saveSeen(prefs, seen)
            return
        }
        val rank = mapOf("orange" to 2, "red" to 3)
        val top = news.maxByOrNull { rank[it.level] ?: 0 } ?: return
        val levelWord = tr(lang, if (top.level == "red") "Vermelho" else "Laranja")
        val types = news.map { it.type }.distinct().joinToString(", ")
        val body = if (news.size == 1) {
            tpl(tr(lang, "ntf.warn.body"), "level" to levelWord, "type" to top.type, "t" to untilTxt(top.endMs, tz, lang))
        } else if (lang == "pl") {
            val n = news.size
            val form = if (n == 1) "ostrzeżenie"
                       else if (n % 10 in 2..4 && n % 100 !in 12..14) "ostrzeżenia" else "ostrzeżeń"
            "$n $form: $types"
        } else {
            tpl(tr(lang, "ntf.warn.many"), "n" to news.size.toString(), "types" to types)
        }
        val title = tpl(tr(lang, "ntf.warn.title"), "place" to placeName(s))
        if (postNtf(ctx, "ceu_warn", tr(lang, "Avisos de mau tempo"),
                NotificationManager.IMPORTANCE_HIGH, 1002, title, body)
        ) {
            news.forEach { seen.add(it.key to it.endMs) }
            saveSeen(prefs, seen)
        }
    }

    private fun ipmaWarnings(
        lat: Double, lon: Double, tz: TimeZone, lang: String, prefs: SharedPreferences
    ): List<Warn>? {
        /* distritos e ilhas (cache de 7 dias, como no app) */
        var districts: JSONArray? = null
        val cachedD = prefs.getString("ipmaDistricts", null)
        if (cachedD != null && System.currentTimeMillis() - prefs.getLong("ipmaDistrictsTs", 0) < 7 * 86400_000L) {
            districts = try { JSONArray(cachedD) } catch (_: Exception) { null }
        }
        if (districts == null) {
            val j = fetchJsonAny("https://api.ipma.pt/open-data/distrits-islands.json") ?: return null
            districts = j.optJSONArray("data") ?: return null
            prefs.edit().putString("ipmaDistricts", districts.toString())
                .putLong("ipmaDistrictsTs", System.currentTimeMillis()).apply()
        }
        var bestId: String? = null
        var bestKm = Double.MAX_VALUE
        val res = FloatArray(1)
        for (i in 0 until districts.length()) {
            val x = districts.optJSONObject(i) ?: continue
            val dLat = x.optDouble("latitude", Double.NaN)
            val dLon = x.optDouble("longitude", Double.NaN)
            if (dLat.isNaN() || dLon.isNaN()) continue
            Location.distanceBetween(lat, lon, dLat, dLon, res)
            val km = res[0] / 1000.0
            if (km < bestKm) {
                bestKm = km
                bestId = x.optString("idAreaAviso")
            }
        }
        if (bestId == null || bestKm > 150) return emptyList()
        val txt = httpGetText("https://api.ipma.pt/open-data/forecast/warnings/warnings_www.json") ?: return null
        val arr: JSONArray = try {
            JSONArray(txt)
        } catch (_: Exception) {
            try { JSONObject(txt).optJSONArray("data") } catch (_: Exception) { null }
        } ?: return null
        val now = System.currentTimeMillis()
        val out = mutableListOf<Warn>()
        for (i in 0 until arr.length()) {
            val x = arr.optJSONObject(i) ?: continue
            if (x.optString("idAreaAviso") != bestId) continue
            val level = x.optString("awarenessLevelID")
            if (level != "orange" && level != "red") continue
            val end = x.optString("endTime")
            val endMs = parseTimeMs(end, tz)
            if (endMs <= now) continue
            val typeRaw = x.optString("awarenessTypeName")
            val start = x.optString("startTime")
            out.add(Warn(level, tr(lang, typeRaw), endMs, "ipma|$bestId|$typeRaw|$level|$start|$end"))
        }
        return out.distinctBy { it.key }
    }

    /* MeteoAlarm: mesmos países e tipos que o app (feed Atom, leve e sem chave) */
    private val MA_SLUG = mapOf(
        "AT" to listOf("austria"), "BE" to listOf("belgium"), "BA" to listOf("bosnia-herzegovina"),
        "BG" to listOf("bulgaria"), "HR" to listOf("croatia"), "CY" to listOf("cyprus"),
        "CZ" to listOf("czechia", "czech-republic"), "DK" to listOf("denmark"), "EE" to listOf("estonia"),
        "FI" to listOf("finland"), "FR" to listOf("france"), "DE" to listOf("germany"),
        "GR" to listOf("greece"), "HU" to listOf("hungary"), "IS" to listOf("iceland"),
        "IE" to listOf("ireland"), "IL" to listOf("israel"), "IT" to listOf("italy"),
        "LV" to listOf("latvia"), "LT" to listOf("lithuania"), "LU" to listOf("luxembourg"),
        "MT" to listOf("malta"), "MD" to listOf("moldova"), "ME" to listOf("montenegro"),
        "NL" to listOf("netherlands"), "MK" to listOf("north-macedonia"), "NO" to listOf("norway"),
        "PL" to listOf("poland"), "RO" to listOf("romania"), "RS" to listOf("serbia"),
        "SK" to listOf("slovakia"), "SI" to listOf("slovenia"), "ES" to listOf("spain"),
        "SE" to listOf("sweden"), "CH" to listOf("switzerland"), "UA" to listOf("ukraine"),
        "GB" to listOf("united-kingdom")
    )
    private val MA_TYPES = mapOf(
        "wind" to "Vento", "rain" to "Chuva", "snow-ice" to "Neve e gelo",
        "thunderstorm" to "Trovoada", "fog" to "Nevoeiro",
        "extreme high temperature" to "Calor extremo", "extreme low temperature" to "Frio extremo",
        "coastal event" to "Evento costeiro", "forest fire" to "Incêndio florestal",
        "avalanches" to "Avalanches", "rain-flood" to "Chuva e inundação", "flooding" to "Inundação"
    )

    private fun normTxt(str: String): String =
        java.text.Normalizer.normalize(str.lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("[\\u0300-\\u036f]"), "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun xmlUn(str: String): String = str
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&apos;", "'").replace("&amp;", "&")

    private fun maTypeName(event: String, lang: String): String {
        val k = event.lowercase()
            .replace(Regex("^(yellow|orange|red|moderate|severe|extreme)\\s+"), "")
            .replace(Regex("\\s+warning$"), "")
            .trim()
        val pt = MA_TYPES[k]
        return when {
            pt != null -> tr(lang, pt)
            k.isNotEmpty() -> k.replaceFirstChar { it.uppercase() }
            else -> tr(lang, "Aviso")
        }
    }

    private fun meteoAlarmWarnings(s: JSONObject, cc: String, tz: TimeZone, lang: String): List<Warn>? {
        val slugs = MA_SLUG[cc] ?: return emptyList() /* país fora da rede: sem avisos */
        var text: String? = null
        for (slug in slugs) {
            text = httpGetText("https://feeds.meteoalarm.org/feeds/meteoalarm-legacy-atom-$slug")
            if (text != null) break
        }
        if (text == null) return null
        data class Raw(val level: String, val event: String, val area: String, val onset: String, val expires: String, val endMs: Long)
        val now = System.currentTimeMillis()
        val raws = mutableListOf<Raw>()
        fun tag(e: String, n: String): String {
            val m = Regex("<cap:$n>([^<]*)</cap:$n>").find(e) ?: return ""
            return xmlUn(m.groupValues[1].trim())
        }
        for (m in Regex("<entry>[\\s\\S]*?</entry>").findAll(text)) {
            val e = m.value
            val expires = tag(e, "expires")
            val endMs = parseTimeMs(expires, tz)
            if (endMs <= now) continue
            val level = when (tag(e, "severity")) {
                "Extreme" -> "red"
                "Severe" -> "orange"
                "Moderate" -> "yellow"
                else -> continue
            }
            val onset = tag(e, "onset").ifEmpty { tag(e, "effective") }
            raws.add(Raw(level, tag(e, "event"), tag(e, "areaDesc"), onset, expires, endMs))
        }
        /* avisos da região do local; sem correspondência, só laranja/vermelho
           ao nível do país, para não fazer ruído (como no app) */
        val keys = listOf(s.optString("region", ""), s.optString("name", ""))
            .map { normTxt(it) }.filter { it.length >= 3 }
        val mine = raws.filter { r ->
            val a = normTxt(r.area)
            a.isNotEmpty() && keys.any { k -> a.contains(k) || k.contains(a) }
        }
        val use = if (mine.isNotEmpty()) mine else raws.filter { it.level != "yellow" }
        return use.filter { it.level == "orange" || it.level == "red" }
            .map { r ->
                Warn(r.level, maTypeName(r.event, lang), r.endMs,
                    "ma|${r.level}|${r.event}|${r.area}|${r.onset}|${r.expires}")
            }
            .distinctBy { it.key }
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
                CeuWidgetData.notifyCheck(app)
            } catch (_: Throwable) {
            } finally {
                pending.finish()
            }
        }
    }

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) CeuWidgetData.drawOne(ctx, mgr, id, widgetType)
        if (CeuWidgetData.needsFetch(ctx)) {
            refreshAsync(ctx)
        } else {
            /* sem ir buscar previsão nova, mas as notificações verificam na mesma
               (resumo da manhã à hora certa, avisos novos); os limites internos
               de 20 min e o estado anti-spam evitam repetições */
            val app = ctx.applicationContext
            val pending = goAsync()
            thread {
                try {
                    CeuWidgetData.notifyCheck(app)
                } catch (_: Throwable) {
                } finally {
                    pending.finish()
                }
            }
        }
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
