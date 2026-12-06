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
    val d: Daten = Daten.laden(ctx)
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

/** Grundlage: Hintergrund als Verlauf, Inhalt als ein Bild, ein Tipp öffnet die passende Seite der App */
abstract class FitWidget : GlanceWearWidget() {
    internal abstract fun farben(s: WStand): IntArray
    internal abstract fun seite(s: WStand): String
    internal abstract fun beschreibung(s: WStand): String
    internal abstract fun klein(ctx: Context, s: WStand, w: Float, h: Float): Bitmap
    internal open fun gross(ctx: Context, s: WStand, w: Float, h: Float): Bitmap = klein(ctx, s, w, h)

    override suspend fun provideWidgetData(context: Context, params: WearWidgetParams): WearWidgetData {
        val s = WStand(context)
        val gross = params.containerType == ContainerInfo.CONTAINER_TYPE_LARGE
        val w = if (params.widthDp > 0f) params.widthDp else if (gross) 190f else 190f
        val h = if (params.heightDp > 0f) params.heightDp else if (gross) 190f else 78f
        val rh = if (params.horizontalPaddingDp > 0f) params.horizontalPaddingDp else 14f
        val rv = if (params.verticalPaddingDp > 0f) params.verticalPaddingDp else 10f
        /* Innenbereich: dort zeichnet die Uhr den Inhalt, den Rand gibt sie selbst vor */
        val iw = max(40f, w - 2 * rh)
        val ih = max(30f, h - 2 * rv)
        val hinter = verlaufBild(context, w, h, if (s.hatDaten) farben(s) else WFarbe.UEBERSICHT)
        val bild = when {
            !s.hatDaten -> kleinesBild(context, iw, ih, 0f, 0f, { l, cx, cy, g -> l.symbol(R.drawable.ic_hantel, cx, cy, g * 0.6f, WFarbe.WEISS) },
                null, "FitApp", "Öffne die App auf dem Handy", WFarbe.WEISS_85)
            gross -> gross(context, s, iw, ih)
            else -> klein(context, s, iw, ih)
        }
        val text = if (s.hatDaten) beschreibung(s) else "FitApp. Öffne die App auf dem Handy."
        val ziel = seite(s)
        return WearWidgetDocument(
            background = { Hintergrund(hinter) }
        ) {
            BildInhalt(bild, text, ziel)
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

@RemoteComposable
@Composable
internal fun BildInhalt(bild: Bitmap, text: String, seite: String) {
    val aktion = oeffnen(seite)
    RemoteBox(
        modifier = RemoteModifier.fillMaxSize().clickable(aktion),
        contentAlignment = RemoteAlignment.Center,
    ) {
        RemoteImage(
            bitmap = RemoteImageBitmap(bild.asImageBitmap()),
            contentDescription = text.rs,
            modifier = RemoteModifier.fillMaxSize(),
            contentScale = RemoteContentScale.Fit,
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

// ------------------------------------------------------------------ Training

class TrainingWidget : FitWidget() {
    override fun farben(s: WStand) = WFarbe.TRAINING
    override fun seite(s: WStand) = if (s.ok || s.t == null) "training" else "starten"
    override fun beschreibung(s: WStand) = "Training heute: ${s.name}. ${s.trainingInfo}. Streak ${s.streak}."

    override fun klein(ctx: Context, s: WStand, w: Float, h: Float): Bitmap = kleinesBild(ctx, w, h, 0f, 0f,
        { l, cx, cy, g ->
            l.ring(cx, cy, g, 5f, floatArrayOf(s.geschafft / 7f), intArrayOf(WFarbe.WEISS), WFarbe.SPUR)
            l.symbol(if (s.ok) R.drawable.ic_check else R.drawable.ic_hantel, cx, cy, g * 0.42f, WFarbe.WEISS)
        },
        null, s.name, s.trainingInfo, WFarbe.WEISS_85)

    override fun gross(ctx: Context, s: WStand, w: Float, h: Float): Bitmap {
        val l = Leinwand(ctx, w, h)
        val g = min(w, h) * 0.46f
        val nameH = l.mittigHoehe(s.name, 17f, 700, w, 2)
        val infoH = l.mittigHoehe(s.trainingInfo, 14f, 400, w, 1)
        val streakH = l.mittigHoehe("Streak ${s.streak}", 13f, 700, w, 1)
        val gesamt = g + 8f + nameH + 2f + infoH + 4f + streakH
        var y = (h - gesamt) / 2f
        l.ring(w / 2f, y + g / 2f, g, 7f, floatArrayOf(s.geschafft / 7f), intArrayOf(WFarbe.WEISS), WFarbe.SPUR)
        l.symbol(if (s.ok) R.drawable.ic_check else R.drawable.ic_hantel, w / 2f, y + g / 2f, g * 0.4f, WFarbe.WEISS)
        y += g + 8f
        y = l.mittigText(s.name, 17f, 700, WFarbe.WEISS, 0f, w, y, 2) + 2f
        y = l.mittigText(s.trainingInfo, 14f, 400, WFarbe.WEISS_85, 0f, w, y, 1) + 4f
        l.mittigText("Streak ${s.streak}", 13f, 700, WFarbe.WEISS_70, 0f, w, y, 1)
        return l.bild
    }
}

// ------------------------------------------------------------------ Essen

class EssenWidget : FitWidget() {
    override fun farben(s: WStand) = WFarbe.ESSEN
    override fun seite(s: WStand) = "essen"
    override fun beschreibung(s: WStand) = "Essen heute: ${s.k} von ${s.kz} kcal, ${s.pr} Gramm Protein."

    private fun werte(s: WStand) = floatArrayOf(if (s.kz > 0) s.k / s.kz.toFloat() else 0f, if (s.prz > 0) s.pr / s.prz.toFloat() else 0f)

    override fun klein(ctx: Context, s: WStand, w: Float, h: Float): Bitmap = kleinesBild(ctx, w, h, 0f, 0f,
        { l, cx, cy, g ->
            l.ring(cx, cy, g, 4f, werte(s), intArrayOf(WFarbe.WEISS, WFarbe.BLAU), WFarbe.SPUR)
            l.symbol(R.drawable.ic_essen, cx, cy, g * 0.34f, WFarbe.WEISS)
        },
        null, "${s.k} kcal", "${s.pr} g Protein", WFarbe.WEISS_85)

    override fun gross(ctx: Context, s: WStand, w: Float, h: Float): Bitmap {
        val l = Leinwand(ctx, w, h)
        val g = min(w, h) * 0.6f
        val zielText = if (s.kz > 0) (if (s.k > s.kz) "${s.k - s.kz} kcal über dem Ziel" else "Ziel ${s.kz} kcal") else "kcal heute"
        val unten = l.mittigHoehe("${s.pr} g Protein", 15f, 700, w, 1) + 2f + l.mittigHoehe(zielText, 13f, 400, w, 1)
        val gesamt = g + 8f + unten
        var y = (h - gesamt) / 2f
        val cy = y + g / 2f
        l.ring(w / 2f, cy, g, 6f, werte(s), intArrayOf(WFarbe.WEISS, WFarbe.BLAU), WFarbe.SPUR)
        val zahlH = l.mittigHoehe("${s.k}", 20f, 700, g, 1)
        val y2 = l.mittigText("${s.k}", 20f, 700, WFarbe.WEISS, w / 2f - g / 2f, g, cy - zahlH / 2f - 5f, 1)
        l.mittigText("kcal", 11f, 500, WFarbe.WEISS_85, w / 2f - g / 2f, g, y2 - 2f, 1)
        y += g + 8f
        y = l.mittigText("${s.pr} g Protein", 15f, 700, WFarbe.WEISS, 0f, w, y, 1) + 2f
        l.mittigText(zielText, 13f, 400, WFarbe.WEISS_85, 0f, w, y, 1)
        return l.bild
    }
}

// ------------------------------------------------------------------ Streak und Woche

class StreakWidget : FitWidget() {
    override fun farben(s: WStand) = WFarbe.STREAK
    override fun seite(s: WStand) = "woche"
    override fun beschreibung(s: WStand) = "${s.streak} Tage Streak, diese Woche ${s.geschafft} von 7 Tagen."

    override fun klein(ctx: Context, s: WStand, w: Float, h: Float): Bitmap = kleinesBild(ctx, w, h, 0f, 0f,
        { l, cx, cy, g ->
            l.kreis(cx, cy, g / 2f, WFarbe.ZELLE)
            l.symbol(R.drawable.ic_flamme, cx, cy, g * 0.56f, WFarbe.FLAMME)
        },
        null, if (s.streak == 1) "1 Tag Streak" else "${s.streak} Tage Streak",
        "Woche ${s.geschafft} von 7", WFarbe.WEISS_85)

    override fun gross(ctx: Context, s: WStand, w: Float, h: Float): Bitmap {
        val l = Leinwand(ctx, w, h)
        val flamme = 28f
        val zahlH = l.mittigHoehe("${s.streak}", 40f, 700, w, 1)
        val textH = l.mittigHoehe("Tage Streak", 14f, 500, w, 1)
        val punkt = min(18f, (w - 6 * 5f) / 7f)
        val reiheH = 12f + 3f + punkt
        val gesamt = flamme + 2f + zahlH + textH + 12f + reiheH
        var y = (h - gesamt) / 2f
        l.symbol(R.drawable.ic_flamme, w / 2f, y + flamme / 2f, flamme, WFarbe.FLAMME)
        y += flamme + 2f
        y = l.mittigText("${s.streak}", 40f, 700, WFarbe.WEISS, 0f, w, y, 1)
        y = l.mittigText(if (s.streak == 1) "Tag Streak" else "Tage Streak", 14f, 500, WFarbe.WEISS_85, 0f, w, y, 1) + 12f
        val kurz = arrayOf("M", "D", "M", "D", "F", "S", "S")
        val reiheB = 7 * punkt + 6 * 5f
        val x0 = (w - reiheB) / 2f
        val heuteI = Daten.wochentagIndex()
        for (i in 0 until 7) {
            val cx = x0 + i * (punkt + 5f) + punkt / 2f
            l.mittigText(kurz[i], 10f, 700, if (i == heuteI) WFarbe.WEISS else WFarbe.WEISS_70, cx - 10f, 20f, y, 1)
            val cy = y + 15f + punkt / 2f
            when (s.woche[i]) {
                "o" -> { l.kreis(cx, cy, punkt / 2f, WFarbe.GRUEN); l.symbol(R.drawable.ic_check, cx, cy, punkt * 0.66f, WFarbe.DUNKEL_HAKEN) }
                "f" -> l.kreis(cx, cy, punkt / 2f, WFarbe.BLAU)
                "m" -> l.kreis(cx, cy, punkt / 2f, WFarbe.ROT)
                "h" -> { l.kreis(cx, cy, punkt / 2f, WFarbe.WEISS); l.kreis(cx, cy, punkt / 2f - 2f, WFarbe.STREAK[1]) }
                else -> l.kreis(cx, cy, punkt / 2f, WFarbe.ZELLE)
            }
        }
        return l.bild
    }
}

// ------------------------------------------------------------------ Jetzt

class JetztWidget : FitWidget() {
    override fun farben(s: WStand) = WFarbe.fuerArt(s.jetztArt)
    override fun seite(s: WStand) = "jetzt"
    override fun beschreibung(s: WStand) = "Jetzt ${s.jetztZeit}: ${s.jetztText}." + (s.danachZeit?.let { " Danach $it: ${s.danachText}." } ?: "")

    override fun klein(ctx: Context, s: WStand, w: Float, h: Float): Bitmap = kleinesBild(ctx, w, h, 0f, 0f,
        { l, cx, cy, g ->
            l.kreis(cx, cy, g / 2f, WFarbe.ZELLE)
            l.symbol(WFarbe.symbolFuerArt(s.jetztArt), cx, cy, g * 0.5f, WFarbe.WEISS)
        },
        "JETZT · ${s.jetztZeit}", s.jetztKurz, null, WFarbe.WEISS_85)

    override fun gross(ctx: Context, s: WStand, w: Float, h: Float): Bitmap {
        val l = Leinwand(ctx, w, h)
        val sym = 26f
        val oben = l.block("JETZT · ${s.jetztZeit}", l.stift(12f, 700, WFarbe.WEISS_70), w, 1, false)
        val d1 = s.danachZeit?.let { l.block("DANACH · $it", l.stift(11f, 700, WFarbe.WEISS_70), w, 1, false) }
        val d2 = s.danachKurz?.let { l.block(it, l.stift(13f, 400, WFarbe.WEISS_85), w, 1, false) }
        val rest = if (d1 != null && d2 != null) 10f + l.hoeheDp(d1) + 1f + l.hoeheDp(d2) else 0f
        /* Haupttext bekommt die Zeilen, die übrig bleiben (2 bis 3). Oben ausgerichtet: unten schneidet die Rundung */
        var zeilen = 3
        var haupt = l.block(s.jetztText, l.stift(15f, 700, WFarbe.WEISS), w, zeilen, false)
        while (zeilen > 2 && sym + 8f + l.hoeheDp(oben) + 2f + l.hoeheDp(haupt) + rest > h) {
            zeilen--
            haupt = l.block(s.jetztText, l.stift(15f, 700, WFarbe.WEISS), w, zeilen, false)
        }
        var y = 4f
        l.kreis(sym / 2f, y + sym / 2f, sym / 2f, WFarbe.ZELLE)
        l.symbol(WFarbe.symbolFuerArt(s.jetztArt), sym / 2f, y + sym / 2f, sym * 0.56f, WFarbe.WEISS)
        y += sym + 8f
        l.zeichne(oben, 0f, y); y += l.hoeheDp(oben) + 2f
        l.zeichne(haupt, 0f, y); y += l.hoeheDp(haupt)
        if (d1 != null && d2 != null) {
            y += 10f
            l.zeichne(d1, 0f, y); y += l.hoeheDp(d1) + 1f
            l.zeichne(d2, 0f, y)
        }
        return l.bild
    }
}

// ------------------------------------------------------------------ Übersicht (gross, wie Samsung Health)

/** Vier runde Felder, jedes öffnet seine eigene Seite: Training, Kalorien, Streak, Jetzt */
class UebersichtWidget : GlanceWearWidget() {
    override suspend fun provideWidgetData(context: Context, params: WearWidgetParams): WearWidgetData {
        val s = WStand(context)
        val w = if (params.widthDp > 0f) params.widthDp else 190f
        val h = if (params.heightDp > 0f) params.heightDp else 190f
        val rh = if (params.horizontalPaddingDp > 0f) params.horizontalPaddingDp else 14f
        val rv = if (params.verticalPaddingDp > 0f) params.verticalPaddingDp else 10f
        val iw = max(40f, w - 2 * rh)
        val ih = max(40f, h - 2 * rv)
        val luecke = 8
        val zelle = max(30, ((min(iw, ih) - luecke) / 2f).toInt())
        val hinter = verlaufBild(context, w, h, WFarbe.UEBERSICHT)
        val felder = listOf(
            Feld(feldBild(context, zelle.toFloat(), if (s.ok) R.drawable.ic_check else R.drawable.ic_hantel, if (s.ok) WFarbe.GRUEN else WFarbe.PINK,
                if (s.t == null) "Frei" else if (s.ok) "Erledigt" else s.name.substringBefore(' ')), "Training: ${s.name}, ${s.trainingInfo}", "training"),
            Feld(feldBild(context, zelle.toFloat(), R.drawable.ic_essen, WFarbe.ORANGE, "${s.k}"), "${s.k} kcal heute", "essen"),
            Feld(feldBild(context, zelle.toFloat(), R.drawable.ic_flamme, WFarbe.FLAMME, "${s.streak}"), "${s.streak} Tage Streak", "woche"),
            Feld(feldBild(context, zelle.toFloat(), R.drawable.ic_uhrzeit, WFarbe.BLAU, s.danachZeit ?: s.jetztZeit), "Als Nächstes ${s.danachZeit ?: ""}: ${s.danachKurz ?: s.jetztKurz}", "jetzt"),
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
    val l = Leinwand(ctx, d, d)
    l.kreis(d / 2f, d / 2f, d / 2f, WFarbe.ZELLE)
    val sym = d * 0.3f
    var sp = 16f
    while (sp > 11f && l.stift(sp, 700, WFarbe.WEISS).measureText(wert) > l.d(d * 0.8f)) sp -= 1f
    val wertH = l.mittigHoehe(wert, sp, 700, d * 0.84f, 1)
    val gesamt = sym + 4f + wertH
    val y = (d - gesamt) / 2f
    l.symbol(symbol, d / 2f, y + sym / 2f, sym, farbe)
    l.mittigText(wert, sp, 700, WFarbe.WEISS, d * 0.08f, d * 0.84f, y + sym + 4f, 1)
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
