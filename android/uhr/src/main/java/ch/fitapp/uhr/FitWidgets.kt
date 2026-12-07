package ch.fitapp.uhr

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.remote.creation.compose.action.RemoteAction
import androidx.compose.remote.creation.compose.action.rememberPendingIntentAction
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteArrangement
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteColumn
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.layout.RemoteContentScale
import androidx.compose.remote.creation.compose.layout.RemoteImage
import androidx.compose.remote.creation.compose.layout.RemoteRow
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.clickable
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.modifier.size
import androidx.compose.remote.creation.compose.state.RemoteImageBitmap
import androidx.compose.remote.creation.compose.state.rdp
import androidx.compose.remote.creation.compose.state.rs
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.glance.wear.AssociateWithGlanceWearWidget
import androidx.glance.wear.GlanceWearWidget
import androidx.glance.wear.GlanceWearWidgetService
import androidx.glance.wear.WearWidgetData
import androidx.glance.wear.WearWidgetDocument
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min

/*
 * Wear Widgets (ab Wear OS 7, One UI 9 Watch): klein (2x1) und gross (2x2), lassen sich wie die Samsung Widgets
 * zu zweit oder zu viert auf eine Seite stapeln. Gebaut mit Jetpack Glance und Remote Compose.
 * Die Optik wird als Bild in der echten Grösse gezeichnet (WidgetZeichnen.kt), damit sie auf jeder Uhr gleich aussieht.
 * Der Hintergrund kommt laut Google über WearWidgetDocument(background), der Inhalt sitzt im Innenbereich.
 */

/** Alles, was die Widgets anzeigen, aus dem Paket vom Handy */
internal class WStand(ctx: Context) {
    private val d: Daten = Daten.laden(ctx)
    val hatDaten = d.paket != null
    val t = d.trainingHeute()
    val ok = d.erledigt(t)
    val name: String = t?.optString("n") ?: "Frei"
    val minuten = t?.optInt("min") ?: 0
    val saetze = d.saetze(t)
    val spaziergang = t?.optString("id") == "L"
    val streak: Int
    val freezes: Int
    val woche = Array(7) { "-" }
    var geschafft = 0
    val k: Int
    val kz: Int
    val pr: Int
    val prz: Int
    var jetztZeit = ""
    var jetztText = ""
    var jetztArt = ""
    var danachZeit: String? = null
    var danachText: String? = null

    init {
        val st = d.streak()
        streak = st?.optInt("n") ?: 0
        freezes = st?.optInt("frz") ?: 0
        val w = st?.optJSONArray("w")
        val heuteI = Daten.wochentagIndex()
        for (i in 0 until 7) {
            woche[i] = if (w != null && d.frisch()) w.optString(i, "-") else "-"
        }
        woche[heuteI] = if (ok) "o" else "h"
        geschafft = woche.count { it == "o" }
        val e = d.essen()
        k = e[0]; kz = e[1]; pr = e[2]; prz = e[3]
        jetztBerechnen(d.heuteItems())
    }

    private fun jetztBerechnen(items: JSONArray?) {
        if (items == null || items.length() == 0) return
        val c = Calendar.getInstance()
        val jetzt = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        val liste = ArrayList<Triple<Int, String, Array<String>>>()
        var vorher = -1
        for (i in 0 until items.length()) {
            val it = items.optJSONArray(i) ?: continue
            val z = it.optString(0)
            var m = minuten(z)
            if (m < 0) continue
            if (vorher >= 0 && m < vorher) m += 24 * 60
            vorher = m
            liste.add(Triple(m, z, arrayOf(it.optString(1), it.optString(2))))
        }
        if (liste.isEmpty()) return
        var idx = -1
        for (i in liste.indices) if (liste[i].first <= jetzt) idx = i
        if (idx < 0) {
            jetztZeit = "Nacht"; jetztText = "Schlaf weiter"; jetztArt = "schlaf"
            danachZeit = liste[0].second; danachText = liste[0].third[0]
        } else {
            jetztZeit = liste[idx].second; jetztText = liste[idx].third[0]; jetztArt = liste[idx].third[1]
            if (idx + 1 < liste.size) { danachZeit = liste[idx + 1].second; danachText = liste[idx + 1].third[0] }
        }
    }

    /** Kurzform für kleine Flächen: beim Training der Name, sonst der erste Satz, notfalls bis zum ersten Komma */
    fun kurz(text: String?, art: String?): String {
        if (text == null) return ""
        if (art == "training" && t != null && !ok && text.contains(name)) return name
        var k = text.substringBefore(". ").trimEnd('.')
        if (k.length > 30 && k.contains(",")) k = k.substringBefore(",")
        if (k.length < 4) k = text
        return k
    }

    val jetztKurz: String get() = kurz(jetztText, jetztArt)
    val danachKurz: String? get() = danachText?.let { kurz(it, null) }

    private fun minuten(hhmm: String): Int = try {
        val p = hhmm.split(":")
        p[0].toInt() * 60 + p[1].toInt()
    } catch (e: Exception) { -1 }

    val trainingInfo: String
        get() = when {
            t == null -> "Heute frei"
            ok -> "Erledigt"
            spaziergang || saetze == 0 -> t.optString("ti")
            else -> "$minuten Min"
        }
}

/** Grundlage: das ganze Widget ist ein randloses Bild, darüber eine unsichtbare Tippfläche für die passende Seite */
abstract class FitWidget : GlanceWearWidget() {
    internal abstract fun seite(s: WStand): String
    internal abstract fun beschreibung(s: WStand): String
    internal abstract fun klein(ctx: Context, s: WStand, w: Float, h: Float): Bitmap
    internal open fun gross(ctx: Context, s: WStand, w: Float, h: Float): Bitmap = klein(ctx, s, w, h)

    override suspend fun provideWidgetData(context: Context, params: WearWidgetParams): WearWidgetData {
        val s = WStand(context)
        val gross = params.containerType == ContainerInfo.CONTAINER_TYPE_LARGE
        /* widthDp und heightDp gelten nur für den Innenbereich. Der Hintergrund füllt die ganze Fläche inklusive Rand,
           darum wird er in voller Grösse gezeichnet. Sonst zieht die Uhr das Bild hoch (gemessen 30 %), Schrift zu gross und unscharf. */
        val w = vollBreite(params, 188f)
        val h = vollHoehe(params, if (gross) 152f else 73f)
        val bild = when {
            !s.hatDaten -> kleinesBild(context, w, h, WFarbe.UEBERSICHT, symbolGrafik(R.drawable.ic_hantel), "FitApp", "Handy App öffnen")
            gross -> gross(context, s, w, h)
            else -> klein(context, s, w, h)
        }
        val text = if (s.hatDaten) beschreibung(s) else "FitApp. Öffne die App auf dem Handy."
        val ziel = seite(s)
        /* Die Tippfläche liegt im Hintergrund: Er füllt die ganze, an der Rundung abgeschnittene Fläche
           (WearWidgetContainer in Glance Wear). So läuft die Drück Animation über das ganze Widget wie bei Samsung.
           Im Inhalt (eingerückter Innenbereich) lag sie nur im Rechteck. Der Inhalt bleibt leer. */
        return WearWidgetDocument(
            background = { HintergrundKlick(bild, text, ziel) }
        ) {
            Leer()
        }
    }
}

@RemoteComposable
@Composable
internal fun Hintergrund(bild: Bitmap) {
    RemoteImage(
        bitmap = RemoteImageBitmap(bild.asImageBitmap()),
        contentDescription = null,
        modifier = RemoteModifier.fillMaxSize(),
        contentScale = RemoteContentScale.Crop,
    )
}

/** Ganzes Widget als Bild und gleichzeitig als Tippfläche */
@RemoteComposable
@Composable
internal fun HintergrundKlick(bild: Bitmap, text: String, seite: String) {
    val aktion = oeffnen(seite)
    RemoteBox(
        modifier = RemoteModifier.fillMaxSize().clickable(aktion),
        contentAlignment = RemoteAlignment.Center,
    ) {
        RemoteImage(
            bitmap = RemoteImageBitmap(bild.asImageBitmap()),
            contentDescription = text.rs,
            modifier = RemoteModifier.fillMaxSize(),
            contentScale = RemoteContentScale.Crop,
        )
    }
}

/** Leerer Inhalt, nimmt keine Berührungen an */
@RemoteComposable
@Composable
internal fun Leer() {
    RemoteBox(modifier = RemoteModifier.fillMaxSize(), contentAlignment = RemoteAlignment.Center) {}
}

@RemoteComposable
@Composable
internal fun Tippflaeche(text: String, seite: String) {
    val aktion = oeffnen(seite)
    RemoteBox(
        modifier = RemoteModifier.fillMaxSize().clickable(aktion),
        contentAlignment = RemoteAlignment.Center,
    ) {
        RemoteImage(
            bitmap = RemoteImageBitmap(leerBild().asImageBitmap()),
            contentDescription = text.rs,
            modifier = RemoteModifier.fillMaxSize(),
            contentScale = RemoteContentScale.Crop,
        )
    }
}

/** Öffnet die Uhr App auf einer Seite (heute, jetzt, training, starten, essen, woche) */
@RemoteComposable
@Composable
internal fun oeffnen(seite: String): RemoteAction = rememberPendingIntentAction { ctx ->
    val intent = Intent(ctx, UhrActivity::class.java)
    intent.putExtra("seite", seite)
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    PendingIntent.getActivity(ctx, 700 + (seite.hashCode() and 0xFF), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

/** Volle Breite der Widget Fläche in dp: Innenbereich plus Rand links und rechts */
internal fun vollBreite(p: WearWidgetParams, ersatz: Float): Float =
    if (p.widthDp > 0f) p.widthDp + 2f * max(0f, p.horizontalPaddingDp) else ersatz

/** Volle Höhe der Widget Fläche in dp: Innenbereich plus Rand oben und unten */
internal fun vollHoehe(p: WearWidgetParams, ersatz: Float): Float =
    if (p.heightDp > 0f) p.heightDp + 2f * max(0f, p.verticalPaddingDp) else ersatz

/** Grosses Widget: gedämpfter Verlauf in voller Grösse */
internal fun grundGross(ctx: Context, w: Float, h: Float, ton: Ton): Leinwand {
    val l = Leinwand(ctx, w, h)
    l.verlauf(ton)
    return l
}

// ------------------------------------------------------------------ Training

class TrainingWidget : FitWidget() {
    override fun seite(s: WStand) = if (s.ok || s.t == null) "training" else "starten"
    override fun beschreibung(s: WStand) = "Training heute: ${s.name}. ${s.trainingInfo}. Streak ${s.streak}."

    private fun symbol(s: WStand) = when {
        s.t == null -> R.drawable.ic_frei
        s.ok -> R.drawable.ic_check
        else -> R.drawable.ic_hantel
    }
    private fun farbe(s: WStand) = if (s.ok) WFarbe.GRUEN else WFarbe.WEISS

    override fun klein(ctx: Context, s: WStand, w: Float, h: Float): Bitmap =
        kleinesBild(ctx, w, h, WFarbe.TRAINING, symbolGrafik(symbol(s), farbe(s)), s.name, s.trainingInfo)

    override fun gross(ctx: Context, s: WStand, w: Float, h: Float): Bitmap {
        val ton = WFarbe.TRAINING
        val l = grundGross(ctx, w, h, ton)
        val br = w - 36f
        val d = min(h * 0.40f, 60f)
        val tb = l.titel(s.name, br, 40f, true)
        val ub = l.zeilen(s.trainingInfo, 13f, 400, WFarbe.WEISS_72, br, 1, true)
        var y = (h - (d + 10f + tb.hDp + 2f + ub.hDp)) / 2f
        l.kreis(w / 2f, y + d / 2f, d / 2f, ton.kreis)
        l.symbol(symbol(s), w / 2f, y + d / 2f, d * 0.6f, farbe(s))
        y += d + 10f
        y = l.zeichne(tb, 18f, y) + 2f
        l.zeichne(ub, 18f, y)
        return l.bild
    }
}

// ------------------------------------------------------------------ Essen

class EssenWidget : FitWidget() {
    override fun seite(s: WStand) = "essen"
    override fun beschreibung(s: WStand) = "Essen heute: ${s.k} von ${s.kz} kcal, ${s.pr} Gramm Protein."

    private fun kcalAnteil(s: WStand) = if (s.kz > 0) s.k / s.kz.toFloat() else 0f
    private fun proteinAnteil(s: WStand) = if (s.prz > 0) s.pr / s.prz.toFloat() else 0f

    override fun klein(ctx: Context, s: WStand, w: Float, h: Float): Bitmap =
        kleinesBild(ctx, w, h, WFarbe.ESSEN, ringGrafik(R.drawable.ic_essen, kcalAnteil(s), WFarbe.ESSEN.akzent),
            "${s.k} kcal", "${s.pr} g Protein")

    override fun gross(ctx: Context, s: WStand, w: Float, h: Float): Bitmap {
        val ton = WFarbe.ESSEN
        val l = grundGross(ctx, w, h, ton)
        val br = w - 36f
        val d = min(h * 0.56f, 88f)
        val ziel = if (s.kz <= 0) "kcal heute" else if (s.k > s.kz) "${s.k - s.kz} kcal über Ziel" else "Ziel ${s.kz} kcal"
        val pb = l.zeilen("${s.pr} g Protein", 14f, 600, WFarbe.WEISS, br, 1, true)
        val zb = l.zeilen(ziel, 12f, 400, WFarbe.WEISS_72, br, 1, true)
        var y = (h - (d + 8f + pb.hDp + zb.hDp)) / 2f
        val cy = y + d / 2f
        l.kreis(w / 2f, cy, d / 2f, ton.kreis)
        l.ring(w / 2f, cy, d / 2f - 5f, 5f, kcalAnteil(s), ton.akzent)
        l.ring(w / 2f, cy, d / 2f - 12.5f, 4f, proteinAnteil(s), WFarbe.BLAU)
        val nb = l.zeilen("${s.k}", 19f, 700, WFarbe.WEISS, d, 1, true)
        val kb = l.zeilen("kcal", 11f, 500, WFarbe.WEISS_72, d, 1, true)
        var yy = cy - (nb.hDp + kb.hDp - 2f) / 2f
        yy = l.zeichne(nb, w / 2f - d / 2f, yy) - 2f
        l.zeichne(kb, w / 2f - d / 2f, yy)
        y += d + 8f
        y = l.zeichne(pb, 18f, y)
        l.zeichne(zb, 18f, y)
        return l.bild
    }
}

// ------------------------------------------------------------------ Streak und Woche

class StreakWidget : FitWidget() {
    override fun seite(s: WStand) = "woche"
    override fun beschreibung(s: WStand) = "${s.streak} Tage Streak, diese Woche ${s.geschafft} von 7 Tagen."

    override fun klein(ctx: Context, s: WStand, w: Float, h: Float): Bitmap =
        kleinesBild(ctx, w, h, WFarbe.STREAK, symbolGrafik(R.drawable.ic_flamme, WFarbe.FLAMME),
            if (s.streak == 1) "1 Tag Streak" else "${s.streak} Tage Streak", "Woche ${s.geschafft} von 7")

    override fun gross(ctx: Context, s: WStand, w: Float, h: Float): Bitmap {
        val ton = WFarbe.STREAK
        val l = grundGross(ctx, w, h, ton)
        val zahl = "${s.streak}"
        val zb = l.zeilen(zahl, 34f, 700, WFarbe.WEISS, w, 1)
        val tb = l.zeilen(if (s.streak == 1) "Tag Streak" else "Tage Streak", 13f, 500, WFarbe.WEISS_72, w, 1, true)
        val p = min(16f, (w - 44f - 6 * 6f) / 7f)
        val reihe = 12f + 4f + p
        val fl = 26f
        var y = (h - (zb.hDp + tb.hDp + 12f + reihe)) / 2f
        val zw = l.textBreiteDp(zahl, 34f, 700)
        val gx = (w - (fl + 4f + zw)) / 2f
        l.symbol(R.drawable.ic_flamme, gx + fl / 2f, y + zb.hDp / 2f + 1f, fl, WFarbe.FLAMME)
        l.zeichne(zb, gx + fl + 4f, y)
        y += zb.hDp
        y = l.zeichne(tb, 0f, y - 2f) + 12f
        val kurz = arrayOf("M", "D", "M", "D", "F", "S", "S")
        val x0 = (w - (7 * p + 6 * 6f)) / 2f
        val heuteI = Daten.wochentagIndex()
        for (i in 0 until 7) {
            val cx = x0 + i * (p + 6f) + p / 2f
            l.zeichne(l.zeilen(kurz[i], 10f, 600, if (i == heuteI) WFarbe.WEISS else WFarbe.WEISS_72, 20f, 1, true), cx - 10f, y)
            val cy = y + 16f + p / 2f
            when (s.woche[i]) {
                "o" -> { l.kreis(cx, cy, p / 2f, WFarbe.GRUEN); l.symbol(R.drawable.ic_check, cx, cy, p * 0.7f, ton.kreis) }
                "f" -> l.kreis(cx, cy, p / 2f, WFarbe.BLAU)
                "m" -> l.kreis(cx, cy, p / 2f, WFarbe.ROT)
                "h" -> { l.kreis(cx, cy, p / 2f, WFarbe.WEISS); l.kreis(cx, cy, p / 2f - 2f, ton.kreis) }
                else -> l.kreis(cx, cy, p / 2f, ton.kreis)
            }
        }
        return l.bild
    }
}

// ------------------------------------------------------------------ Jetzt

class JetztWidget : FitWidget() {
    override fun seite(s: WStand) = "jetzt"
    override fun beschreibung(s: WStand) = "Jetzt ${s.jetztZeit}: ${s.jetztText}." + (s.danachZeit?.let { " Danach $it: ${s.danachText}." } ?: "")

    override fun klein(ctx: Context, s: WStand, w: Float, h: Float): Bitmap {
        if (s.jetztText.isEmpty()) {
            return kleinesBild(ctx, w, h, WFarbe.FREI, symbolGrafik(R.drawable.ic_uhrzeit), "Kein Tagesplan", "Handy App öffnen")
        }
        val unter = s.danachZeit?.let { "Bis $it" } ?: "Seit ${s.jetztZeit}"
        return kleinesBild(ctx, w, h, WFarbe.fuerArt(s.jetztArt), symbolGrafik(WFarbe.symbolFuerArt(s.jetztArt)), s.jetztKurz, unter)
    }

    override fun gross(ctx: Context, s: WStand, w: Float, h: Float): Bitmap {
        if (s.jetztText.isEmpty()) return klein(ctx, s, w, h)
        val ton = WFarbe.fuerArt(s.jetztArt)
        val l = grundGross(ctx, w, h, ton)
        val x = 20f
        val br = w - 2 * x
        var y = 18f
        val d = 32f
        l.kreis(x + d / 2f, y + d / 2f, d / 2f, ton.kreis)
        l.symbol(WFarbe.symbolFuerArt(s.jetztArt), x + d / 2f, y + d / 2f, d * 0.6f, WFarbe.WEISS)
        val ob = l.zeilen("Jetzt · ${s.jetztZeit}", 12f, 600, ton.akzent, br - d - 10f, 1)
        l.zeichne(ob, x + d + 10f, y + (d - ob.hDp) / 2f)
        y += d + 8f
        val d1 = s.danachZeit?.let { l.zeilen("Danach · $it", 11f, 600, WFarbe.WEISS_72, br, 1) }
        val d2 = s.danachKurz?.let { l.zeilen(it, 13f, 400, WFarbe.WEISS_72, br, 1) }
        val rest = if (d1 != null && d2 != null) 8f + d1.hDp + d2.hDp else 0f
        val platz = h - 14f - y - rest
        var haupt = l.zeilen(s.jetztText, 15f, 600, WFarbe.WEISS, br, 3)
        var z = 3
        while (z > 1 && haupt.hDp > platz) {
            z--
            haupt = l.zeilen(s.jetztText, 15f, 600, WFarbe.WEISS, br, z)
        }
        y = l.zeichne(haupt, x, y)
        if (d1 != null && d2 != null) {
            y = l.zeichne(d1, x, y + 8f)
            l.zeichne(d2, x, y)
        }
        return l.bild
    }
}

// ------------------------------------------------------------------ Übersicht (gross, wie Samsung Health)

/** Vier runde Felder, jedes öffnet seine eigene Seite. Die Felder haben feste dp Grössen, darum skaliert hier nichts. */
class UebersichtWidget : GlanceWearWidget() {
    override suspend fun provideWidgetData(context: Context, params: WearWidgetParams): WearWidgetData {
        val s = WStand(context)
        val w = vollBreite(params, 188f)
        val h = vollHoehe(params, 152f)
        val iw = max(40f, if (params.widthDp > 0f) params.widthDp else w - 24f)
        val ih = max(40f, if (params.heightDp > 0f) params.heightDp else h - 24f)
        val luecke = 8
        val zelle = max(30, ((min(iw, ih) - luecke) / 2f).toInt())
        val hinter = grundGross(context, w, h, WFarbe.UEBERSICHT).bild
        val z = zelle.toFloat()
        val felder = listOf(
            Feld(feldBild(context, z, if (s.ok) R.drawable.ic_check else R.drawable.ic_hantel, if (s.ok) WFarbe.GRUEN else WFarbe.TRAINING.akzent,
                if (s.t == null) "Frei" else if (s.ok) "Erledigt" else s.name.substringBefore(' ')), "Training: ${s.name}, ${s.trainingInfo}", "training"),
            Feld(feldBild(context, z, R.drawable.ic_essen, WFarbe.ESSEN.akzent, "${s.k}"), "${s.k} kcal heute", "essen"),
            Feld(feldBild(context, z, R.drawable.ic_flamme, WFarbe.FLAMME, "${s.streak}"), "${s.streak} Tage Streak", "woche"),
            Feld(feldBild(context, z, R.drawable.ic_uhrzeit, WFarbe.BLAU, s.danachZeit ?: s.jetztZeit.ifEmpty { "Plan" }),
                "Als Nächstes ${s.danachZeit ?: ""}: ${s.danachKurz ?: s.jetztKurz}", "jetzt"),
        )
        return WearWidgetDocument(
            background = { Hintergrund(hinter) }
        ) {
            Raster(felder, zelle, luecke)
        }
    }
}

internal class Feld(val bild: Bitmap, val text: String, val seite: String)

internal fun feldBild(ctx: Context, d: Float, symbol: Int, farbe: Int, wert: String): Bitmap {
    val l = Leinwand(ctx, d, d, transparent = true)
    l.kreis(d / 2f, d / 2f, d / 2f, WFarbe.UEBERSICHT.kreis)
    val sym = d * 0.34f
    var sp = 16f
    while (sp > 11f && l.textBreiteDp(wert, sp, 700) > d * 0.78f) sp -= 1f
    val wb = l.zeilen(wert, sp, 700, WFarbe.WEISS, d * 0.84f, 1, true)
    val y = (d - (sym + 3f + wb.hDp)) / 2f
    l.symbol(symbol, d / 2f, y + sym / 2f, sym, farbe)
    l.zeichne(wb, d * 0.08f, y + sym + 3f)
    return l.bild
}

@RemoteComposable
@Composable
internal fun Raster(felder: List<Feld>, zelle: Int, luecke: Int) {
    RemoteBox(
        modifier = RemoteModifier.fillMaxSize(),
        contentAlignment = RemoteAlignment.Center,
    ) {
        RemoteColumn(
            verticalArrangement = RemoteArrangement.spacedBy(luecke.rdp),
            horizontalAlignment = RemoteAlignment.CenterHorizontally,
        ) {
            RemoteRow(
                horizontalArrangement = RemoteArrangement.spacedBy(luecke.rdp),
                verticalAlignment = RemoteAlignment.CenterVertically,
            ) {
                FeldBox(felder[0], zelle)
                FeldBox(felder[1], zelle)
            }
            RemoteRow(
                horizontalArrangement = RemoteArrangement.spacedBy(luecke.rdp),
                verticalAlignment = RemoteAlignment.CenterVertically,
            ) {
                FeldBox(felder[2], zelle)
                FeldBox(felder[3], zelle)
            }
        }
    }
}

@RemoteComposable
@Composable
internal fun FeldBox(f: Feld, zelle: Int) {
    val aktion = oeffnen(f.seite)
    RemoteBox(
        modifier = RemoteModifier.size(zelle.rdp).clickable(aktion),
        contentAlignment = RemoteAlignment.Center,
    ) {
        RemoteImage(
            bitmap = RemoteImageBitmap(f.bild.asImageBitmap()),
            contentDescription = f.text.rs,
            modifier = RemoteModifier.fillMaxSize(),
            contentScale = RemoteContentScale.Fit,
        )
    }
}

// ------------------------------------------------------------------ Dienste und Aktualisieren

@AssociateWithGlanceWearWidget(TrainingWidget::class)
class TrainingWidgetService : GlanceWearWidgetService() {
    override val widget: GlanceWearWidget = TrainingWidget()
}

@AssociateWithGlanceWearWidget(EssenWidget::class)
class EssenWidgetService : GlanceWearWidgetService() {
    override val widget: GlanceWearWidget = EssenWidget()
}

@AssociateWithGlanceWearWidget(StreakWidget::class)
class StreakWidgetService : GlanceWearWidgetService() {
    override val widget: GlanceWearWidget = StreakWidget()
}

@AssociateWithGlanceWearWidget(JetztWidget::class)
class JetztWidgetService : GlanceWearWidgetService() {
    override val widget: GlanceWearWidget = JetztWidget()
}

@AssociateWithGlanceWearWidget(UebersichtWidget::class)
class UebersichtWidgetService : GlanceWearWidgetService() {
    override val widget: GlanceWearWidget = UebersichtWidget()
}

/** Von Java aus aufrufbar: alle Widgets neu zeichnen. Auf Uhren ohne Widgets passiert einfach nichts. */
object FitWidgets {
    @JvmStatic
    fun aktualisieren(ctx: Context) {
        val app = ctx.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            val alle: List<GlanceWearWidget> = listOf(TrainingWidget(), EssenWidget(), StreakWidget(), JetztWidget(), UebersichtWidget())
            for (w in alle) {
                try {
                    w.triggerUpdateAll(app)
                } catch (e: Throwable) {
                    Log.w("FitWidgets", "Aktualisieren fehlgeschlagen", e)
                }
            }
        }
    }
}
