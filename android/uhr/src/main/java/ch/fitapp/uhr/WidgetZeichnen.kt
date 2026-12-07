package ch.fitapp.uhr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Optik der Wear Widgets, abgemessen am Samsung Widget auf der Galaxy Watch 8 Classic (One UI Watch):
 * gedämpfter Verlauf (Sättigung etwa 25 %, Helligkeit 37 % links bis 20 % rechts), links ein dunkler Kreis
 * (Helligkeit 13 %, 60 % der Höhe, konzentrisch zur Rundung) mit weissem Symbol, daneben Titel 14 sp halbfett.
 * Alles wird in voller Grösse ins randlose Hintergrundbild gezeichnet. Den Innenbereich legt die Uhr selbst fest
 * und skaliert dort Bilder, darum liegt im Inhalt nur noch eine unsichtbare Tippfläche.
 */

/** Farbwelt eines Widgets aus einem Farbton */
internal class Ton(farbton: Float, saett: Float = 0.26f, akzent: Int? = null) {
    val a: Int = hsl(farbton, saett, 0.37f)
    val b: Int = hsl(farbton, saett, 0.20f)
    val kreis: Int = hsl(farbton, saett * 0.95f, 0.13f)
    val akzent: Int = akzent ?: hsl(farbton, 0.90f, 0.78f)

    companion object {
        fun hsl(h: Float, s: Float, l: Float): Int {
            val c = (1f - abs(2f * l - 1f)) * s
            val hh = (h % 360f) / 60f
            val x = c * (1f - abs(hh % 2f - 1f))
            val (r, g, bl) = when (hh.toInt()) {
                0 -> Triple(c, x, 0f)
                1 -> Triple(x, c, 0f)
                2 -> Triple(0f, c, x)
                3 -> Triple(0f, x, c)
                4 -> Triple(x, 0f, c)
                else -> Triple(c, 0f, x)
            }
            val m = l - c / 2f
            return Color.rgb(((r + m) * 255f).roundToInt(), ((g + m) * 255f).roundToInt(), ((bl + m) * 255f).roundToInt())
        }
    }
}

internal object WFarbe {
    const val WEISS = 0xFFFFFFFF.toInt()
    const val WEISS_72 = 0xB8FFFFFF.toInt()
    const val SPUR = 0x26FFFFFF
    const val GRUEN = 0xFF7BE0B0.toInt()
    const val FLAMME = 0xFFFFA94D.toInt()
    const val BLAU = 0xFF9CC8FF.toInt()
    const val ROT = 0xFFFF8A80.toInt()

    val TRAINING = Ton(328f)
    val ESSEN = Ton(24f, 0.30f, Ton.hsl(28f, 1f, 0.74f))
    val STREAK = Ton(258f, 0.24f)
    val UEBERSICHT = Ton(230f, 0.24f)
    val SCHLAF = Ton(252f, 0.24f)
    val ARBEIT = Ton(214f, 0.18f)
    val PFLEGE = Ton(200f, 0.28f)
    val FREI = Ton(160f, 0.24f)

    fun fuerArt(art: String?): Ton = when (art) {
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

/** Ein umbrochener Textblock und ob er ohne Kürzen passt */
internal class Block(val l: StaticLayout, val passt: Boolean, val hDp: Float)

internal class Leinwand(val ctx: Context, val wDp: Float, val hDp: Float, transparent: Boolean = false) {
    val dichte: Float = ctx.resources.displayMetrics.density
    /* Wie Samsung: grössere Systemschrift vergrössert die Widgets nicht, kleinere verkleinert sie bis 90 % */
    private val schrift: Float = dichte * min(1f, max(0.9f, ctx.resources.configuration.fontScale))
    val bild: Bitmap = Bitmap.createBitmap(px(wDp), px(hDp), Bitmap.Config.ARGB_8888)
    val c = Canvas(bild)

    init {
        if (!transparent) c.drawColor(Color.BLACK)
    }

    fun px(dp: Float): Int = max(1, (dp * dichte).roundToInt())
    fun d(dp: Float): Float = dp * dichte

    /** Vor allem waagrecht, leicht schräg: wie das Samsung Widget */
    fun verlauf(ton: Ton) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, bild.width.toFloat(), bild.height * 0.35f, ton.a, ton.b, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, bild.width.toFloat(), bild.height.toFloat(), p)
    }

    fun kreis(cxDp: Float, cyDp: Float, rDp: Float, farbe: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = farbe
        c.drawCircle(d(cxDp), d(cyDp), d(rDp), p)
    }

    /** Geschlossener Ring ab 12 Uhr im Uhrzeigersinn, mit Spur (wie Samsung Health) */
    fun ring(cxDp: Float, cyDp: Float, rDp: Float, dickeDp: Float, wert: Float, farbe: Int) {
        val box = RectF(d(cxDp - rDp), d(cyDp - rDp), d(cxDp + rDp), d(cyDp + rDp))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.style = Paint.Style.STROKE
        p.strokeWidth = d(dickeDp)
        p.color = WFarbe.SPUR
        c.drawCircle(box.centerX(), box.centerY(), d(rDp), p)
        val w = min(1f, max(0f, wert))
        p.color = farbe
        if (w >= 0.999f) {
            c.drawCircle(box.centerX(), box.centerY(), d(rDp), p)
        } else if (w > 0.005f) {
            p.strokeCap = Paint.Cap.ROUND
            c.drawArc(box, -90f, max(4f, 360f * w), false, p)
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

    fun textBreiteDp(text: String, sp: Float, gewicht: Int): Float = stift(sp, gewicht, WFarbe.WEISS).measureText(text) / dichte

    /** Umbrechen auf höchstens [zeilen] Zeilen, am Ende "…". passt = ohne Kürzen und ohne getrenntes Wort */
    fun zeilen(text: String, sp: Float, gewicht: Int, farbe: Int, breiteDp: Float, zeilen: Int, mittig: Boolean = false): Block {
        val st = stift(sp, gewicht, farbe)
        val b = max(1, d(breiteDp).roundToInt())
        val frei = StaticLayout.Builder.obtain(text, 0, text.length, st, b).setIncludePad(false).build()
        val woerterPassen = text.split(' ').all { st.measureText(it) <= b }
        val passt = frei.lineCount <= zeilen && woerterPassen
        val l = StaticLayout.Builder.obtain(text, 0, text.length, st, b)
            .setAlignment(if (mittig) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(zeilen)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setIncludePad(false)
            .build()
        return Block(l, passt, l.height / dichte)
    }

    /** Zeichnet den Block, gibt die Unterkante in dp zurück */
    fun zeichne(b: Block, xDp: Float, yDp: Float): Float {
        c.save()
        c.translate(d(xDp), d(yDp))
        b.l.draw(c)
        c.restore()
        return yDp + b.hDp
    }

    /** Titel: 15 sp eine Zeile (Samsung Kalender Widget gemessen: Grossbuchstaben 10,5 dp hoch), sonst 14 sp, sonst 14 sp zwei Zeilen, sonst gekürzt */
    fun titel(text: String, breiteDp: Float, maxHDp: Float, mittig: Boolean = false): Block {
        for ((sp, z) in listOf(15f to 1, 14f to 1, 14f to 2)) {
            val b = zeilen(text, sp, 600, WFarbe.WEISS, breiteDp, z, mittig)
            if (b.passt && b.hDp <= maxHDp) return b
        }
        val zwei = zeilen(text, 14f, 600, WFarbe.WEISS, breiteDp, 2, mittig)
        if (zwei.hDp <= maxHDp) return zwei
        return zeilen(text, 14f, 600, WFarbe.WEISS, breiteDp, 1, mittig)
    }
}

/** Kleines Widget (2x1): Kreis konzentrisch zur linken Rundung, daneben Titel und Untertitel, vertikal mittig */
internal fun kleinesBild(
    ctx: Context, wDp: Float, hDp: Float, ton: Ton,
    grafik: (Leinwand, Float, Float, Float) -> Unit,
    titel: String, unter: String?,
): Bitmap {
    val l = Leinwand(ctx, wDp, hDp)
    l.verlauf(ton)
    val d = min(44f, hDp * 0.6f)
    val cx = hDp / 2f
    val cy = hDp / 2f
    l.kreis(cx, cy, d / 2f, ton.kreis)
    grafik(l, cx, cy, d)
    val x = cx + d / 2f + 13f
    val breite = max(30f, wDp - x - hDp * 0.22f)
    val ub = unter?.let { l.zeilen(it, 13f, 400, WFarbe.WEISS_72, breite, 1) }
    val unterH = if (ub != null) ub.hDp + 1f else 0f
    val tb = l.titel(titel, breite, hDp - 20f - unterH)
    var y = cy - (tb.hDp + unterH) / 2f
    y = l.zeichne(tb, x, y) + 1f
    if (ub != null) l.zeichne(ub, x, y)
    return l.bild
}

/** Symbol im Kreis, 60 % des Kreises wie beim Samsung Widget */
internal fun symbolGrafik(res: Int, farbe: Int = WFarbe.WEISS): (Leinwand, Float, Float, Float) -> Unit =
    { l, cx, cy, d -> l.symbol(res, cx, cy, d * 0.6f, farbe) }

/** Fortschrittsring innen am Kreisrand, Symbol in der Mitte */
internal fun ringGrafik(res: Int, wert: Float, farbe: Int): (Leinwand, Float, Float, Float) -> Unit =
    { l, cx, cy, d ->
        l.ring(cx, cy, d / 2f - 3.5f, 3f, wert, farbe)
        l.symbol(res, cx, cy, d * 0.5f, WFarbe.WEISS)
    }

/** Leeres, durchsichtiges Bild für die unsichtbare Tippfläche */
internal fun leerBild(): Bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
