package ch.fitapp.uhr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Zeichnet die Bausteine der Wear Widgets als Bild in der echten Pixelgrösse der Uhr:
 * Verlauf als Hintergrund (wie die Samsung Widgets, oben links heller, unten rechts dunkler),
 * Fortschrittsringe wie Material 3 (200 bis 520 Grad, unten offen), Symbole aus der App, Text in der Systemschrift.
 */
internal class Leinwand(val ctx: Context, val wDp: Float, val hDp: Float) {
    val dichte: Float = ctx.resources.displayMetrics.density
    private val schrift: Float = dichte * min(1.15f, max(0.9f, ctx.resources.configuration.fontScale))
    val bild: Bitmap = Bitmap.createBitmap(px(wDp), px(hDp), Bitmap.Config.ARGB_8888)
    val c = Canvas(bild)

    fun px(dp: Float): Int = max(1, (dp * dichte).roundToInt())
    fun d(dp: Float): Float = dp * dichte

    fun verlauf(von: Int, bis: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, bild.width.toFloat(), bild.height.toFloat(), von, bis, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, bild.width.toFloat(), bild.height.toFloat(), p)
    }

    fun kreis(cxDp: Float, cyDp: Float, rDp: Float, farbe: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = farbe
        c.drawCircle(d(cxDp), d(cyDp), d(rDp), p)
    }

    /** Ring mit Spur und Fortschritt, mehrere Werte nach innen versetzt */
    fun ring(cxDp: Float, cyDp: Float, groesseDp: Float, dickeDp: Float, werte: FloatArray, farben: IntArray, spur: Int) {
        for (i in werte.indices) {
            val r = groesseDp / 2f - dickeDp / 2f - i * (dickeDp + 3f)
            val box = RectF(d(cxDp - r), d(cyDp - r), d(cxDp + r), d(cyDp + r))
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.style = Paint.Style.STROKE
            p.strokeWidth = d(dickeDp)
            p.strokeCap = Paint.Cap.ROUND
            p.color = spur
            /* Android zählt ab 3 Uhr, Material ab 12 Uhr: 200 Grad wird 110 */
            c.drawArc(box, 110f, 320f, false, p)
            val w = min(1f, max(0f, werte[i]))
            if (w > 0.005f) {
                p.color = farben[i]
                c.drawArc(box, 110f, max(6f, 320f * w), false, p)
            }
        }
    }

    fun symbol(res: Int, cxDp: Float, cyDp: Float, groesseDp: Float, farbe: Int) {
        val dr = ctx.getDrawable(res) ?: return
        val m = dr.mutate()
        m.setTint(farbe)
        val h = d(groesseDp) / 2f
        m.setBounds((d(cxDp) - h).roundToInt(), (d(cyDp) - h).roundToInt(), (d(cxDp) + h).roundToInt(), (d(cyDp) + h).roundToInt())
        m.draw(c)
    }

    fun stift(sp: Float, gewicht: Int, farbe: Int): TextPaint {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
        p.textSize = sp * schrift
        p.color = farbe
        p.typeface = Typeface.create(Typeface.DEFAULT, gewicht, false)
        return p
    }

    /** Textblock: umbrechen, höchstens [zeilen] Zeilen, am Ende "…". Gibt die Höhe in dp zurück. */
    fun block(text: String, stift: TextPaint, breiteDp: Float, zeilen: Int, mittig: Boolean): StaticLayout {
        val b = max(1, d(breiteDp).roundToInt())
        return StaticLayout.Builder.obtain(text, 0, text.length, stift, b)
            .setAlignment(if (mittig) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(zeilen)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setIncludePad(false)
            .build()
    }

    fun zeichne(l: StaticLayout, xDp: Float, yDp: Float) {
        c.save()
        c.translate(d(xDp), d(yDp))
        l.draw(c)
        c.restore()
    }

    fun hoeheDp(l: StaticLayout): Float = l.height / dichte
}

/** Farben der Widgets: satter Verlauf, darauf weisse Schrift (Kontrast über 4.5:1) */
internal object WFarbe {
    const val WEISS = 0xFFFFFFFF.toInt()
    const val WEISS_85 = 0xD9FFFFFF.toInt()
    const val WEISS_70 = 0xB3FFFFFF.toInt()
    const val SPUR = 0x40FFFFFF
    const val ZELLE = 0x38000000

    val TRAINING = intArrayOf(0xFFD9468A.toInt(), 0xFF7A1D52.toInt())
    val ESSEN = intArrayOf(0xFFE07A33.toInt(), 0xFF8E3A12.toInt())
    val STREAK = intArrayOf(0xFF5257B8.toInt(), 0xFF252A62.toInt())
    val UEBERSICHT = intArrayOf(0xFF3F4776.toInt(), 0xFF1D2140.toInt())
    val FREI = intArrayOf(0xFF2E9C7C.toInt(), 0xFF155444.toInt())
    val ARBEIT = intArrayOf(0xFF5D6B82.toInt(), 0xFF2C3441.toInt())
    val PFLEGE = intArrayOf(0xFF3D7FD1.toInt(), 0xFF1B3F73.toInt())
    val SCHLAF = intArrayOf(0xFF6A5BC4.toInt(), 0xFF2D2563.toInt())

    const val PINK = 0xFFFF8DBA.toInt()
    const val ORANGE = 0xFFFFB074.toInt()
    const val BLAU = 0xFF9CC8FF.toInt()
    const val GRUEN = 0xFF7BE0B0.toInt()
    const val ROT = 0xFFFF8A80.toInt()
    const val FLAMME = 0xFFFFA94D.toInt()
    const val DUNKEL_HAKEN = 0xFF0B2E20.toInt()

    fun fuerArt(art: String?): IntArray = when (art) {
        "training" -> TRAINING
        "essen" -> ESSEN
        "schlaf" -> SCHLAF
        "arbeit" -> ARBEIT
        "pflege" -> PFLEGE
        else -> FREI
    }

    fun symbolFuerArt(art: String?): Int = when (art) {
        "training" -> R.drawable.ic_hantel
        "essen" -> R.drawable.ic_essen
        "schlaf" -> R.drawable.ic_schlaf
        "arbeit" -> R.drawable.ic_arbeit
        "pflege" -> R.drawable.ic_pflege
        else -> R.drawable.ic_frei
    }
}

/**
 * Inhalt eines kleinen Widgets (2x1): links eine runde Grafik, rechts zwei Zeilen Text, linksbündig,
 * vertikal mittig. Masse wie die Samsung Widgets (Wetter, Kalender).
 */
internal fun kleinesBild(
    ctx: Context, wDp: Float, hDp: Float, randH: Float, randV: Float,
    grafik: (Leinwand, Float, Float, Float) -> Unit,
    oben: String?, titel: String, unter: String?, unterFarbe: Int,
): Bitmap {
    val l = Leinwand(ctx, wDp, hDp)
    val g = min(hDp - 2 * randV, 52f)
    val cx = randH + g / 2f
    val cy = hDp / 2f
    grafik(l, cx, cy, g)
    val x = randH + g + 12f
    val breite = wDp - x - randH
    /* Titel bekommt so viele Zeilen, wie in die Höhe passen (höchstens 3), nie wird etwas abgeschnitten */
    var bloecke = ArrayList<Pair<StaticLayout, Float>>()
    var gesamt = Float.MAX_VALUE
    var titelZeilen = if (unter == null && oben == null) 3 else 2
    while (titelZeilen >= 1) {
        bloecke = ArrayList()
        if (oben != null) bloecke.add(l.block(oben, l.stift(12f, 700, WFarbe.WEISS_70), breite, 1, false) to 1f)
        bloecke.add(l.block(titel, l.stift(15f, 700, WFarbe.WEISS), breite, titelZeilen, false) to 2f)
        if (unter != null) bloecke.add(l.block(unter, l.stift(13f, 400, unterFarbe), breite, 1, false) to 0f)
        gesamt = 0f
        bloecke.forEach { gesamt += l.hoeheDp(it.first) + it.second }
        if (gesamt <= hDp) break
        titelZeilen--
    }
    var y = cy - gesamt / 2f
    for ((b, abstand) in bloecke) {
        l.zeichne(b, x, y)
        y += l.hoeheDp(b) + abstand
    }
    return l.bild
}

internal fun verlaufBild(ctx: Context, wDp: Float, hDp: Float, farben: IntArray): Bitmap {
    val l = Leinwand(ctx, wDp, hDp)
    l.verlauf(farben[0], farben[1])
    return l.bild
}

/** Zentrierter Text auf einer Leinwand, gibt die Unterkante in dp zurück */
internal fun Leinwand.mittigText(text: String, sp: Float, gewicht: Int, farbe: Int, xDp: Float, breiteDp: Float, yDp: Float, zeilen: Int): Float {
    val b = block(text, stift(sp, gewicht, farbe), breiteDp, zeilen, true)
    zeichne(b, xDp, yDp)
    return yDp + hoeheDp(b)
}

internal fun Leinwand.mittigHoehe(text: String, sp: Float, gewicht: Int, breiteDp: Float, zeilen: Int): Float =
    hoeheDp(block(text, stift(sp, gewicht, WFarbe.WEISS), breiteDp, zeilen, true))
