package ch.fitapp.uhr;

import android.content.Context;

import androidx.concurrent.futures.CallbackToFutureAdapter;
import androidx.wear.protolayout.ActionBuilders;
import androidx.wear.protolayout.DeviceParametersBuilders;
import androidx.wear.protolayout.LayoutElementBuilders;
import androidx.wear.protolayout.ModifiersBuilders;
import androidx.wear.protolayout.ResourceBuilders;
import androidx.wear.protolayout.TimelineBuilders;
import androidx.wear.protolayout.expression.VersionBuilders;
import androidx.wear.tiles.RequestBuilders;
import androidx.wear.tiles.TileBuilders;
import androidx.wear.tiles.TileService;

import com.google.common.util.concurrent.ListenableFuture;

import static androidx.wear.protolayout.ColorBuilders.argb;
import static androidx.wear.protolayout.DimensionBuilders.degrees;
import static androidx.wear.protolayout.DimensionBuilders.dp;
import static androidx.wear.protolayout.DimensionBuilders.expand;
import static androidx.wear.protolayout.DimensionBuilders.sp;
import static androidx.wear.protolayout.DimensionBuilders.wrap;

/**
 * Grundlage für alle FitApp Widgets (Tiles). Aufbau nach Material 3 Expressive für Wear OS, Masse aus dem
 * Quellcode der offiziellen Bibliothek (PrimaryLayout, EdgeButton, GraphicDataCard):
 * oben Platz für das App Symbol (zeichnet die Uhr selbst) und ein kurzer Titel, in der Mitte der Inhalt,
 * unten ein Knopf, der der Rundung folgt. Schwarzer Grund, eine Hauptaktion in der Hauptfarbe.
 * Bruchstelle bei 225 dp: grössere Uhren bekommen grössere Schrift und Grafik, nie weniger Inhalt.
 */
public abstract class Kachel extends TileService {

    /* Farben: dunkles Schema. Flächen tonal, Akzente hell genug für 4.5:1 Kontrast, Text auf Knöpfen dunkel. */
    static final int BG = 0xFF000000, KARTE = 0xFF26262A, KARTE_HOCH = 0xFF323238, INK = 0xFFFFFFFF, MUTED = 0xFFC6C6CC, FAINT = 0xFF9A9AA2,
            SPUR = 0x2EFFFFFF,
            PINK = 0xFFF58CB2, AUF_PINK = 0xFF3B0A20,
            ORANGE = 0xFFFFA36E, AUF_ORANGE = 0xFF4A1A00,
            BLAU = 0xFF8AB8FF, GRUEN = 0xFF6FD8A8, ROT = 0xFFFF8A80, LILA = 0xFFB9B0FF, GRAU_BLAU = 0xFFA9B6C8;
    static final String VERSION = "2";

    protected int w = 225, h = 225;
    /** Ab 225 dp (Ultra und grosse Uhren) mehr Platz */
    protected boolean gross = true;
    /** Renderer kann unterschiedliche Ecken (Kantenknopf). Sonst ein runder Knopf als Ersatz. */
    protected boolean kante = true;

    protected abstract TimelineBuilders.Timeline timeline(Daten d);

    protected long frischeMs() {
        return 30 * 60 * 1000L;
    }

    @Override
    protected ListenableFuture<TileBuilders.Tile> onTileRequest(RequestBuilders.TileRequest req) {
        return CallbackToFutureAdapter.getFuture(c -> {
            try {
                DeviceParametersBuilders.DeviceParameters dev = req.getDeviceConfiguration();
                if (dev.getScreenWidthDp() > 0) {
                    w = dev.getScreenWidthDp();
                    h = dev.getScreenHeightDp() > 0 ? dev.getScreenHeightDp() : w;
                }
                gross = Math.min(w, h) >= 225;
                VersionBuilders.VersionInfo v = dev.getRendererSchemaVersion();
                kante = v.getMajor() > 1 || (v.getMajor() == 1 && v.getMinor() >= 400);
            } catch (Exception ignored) {
            }
            TimelineBuilders.Timeline tl;
            try {
                tl = timeline(Daten.laden(this));
            } catch (Exception e) {
                tl = TimelineBuilders.Timeline.fromLayoutElement(hinweis("FitApp", "Öffne FitApp auf dem Handy"));
            }
            c.set(new TileBuilders.Tile.Builder()
                    .setResourcesVersion(VERSION)
                    .setFreshnessIntervalMillis(frischeMs())
                    .setTileTimeline(tl)
                    .build());
            return "kachel";
        });
    }

    /** Symbole aus der App, einfarbig, werden je nach Stelle eingefärbt */
    @Override
    protected ListenableFuture<ResourceBuilders.Resources> onTileResourcesRequest(RequestBuilders.ResourcesRequest req) {
        return CallbackToFutureAdapter.getFuture(c -> {
            ResourceBuilders.Resources.Builder r = new ResourceBuilders.Resources.Builder().setVersion(VERSION);
            bild(r, "flamme", R.drawable.ic_flamme);
            bild(r, "hantel", R.drawable.ic_hantel);
            bild(r, "essen", R.drawable.ic_essen);
            bild(r, "check", R.drawable.ic_check);
            bild(r, "schlaf", R.drawable.ic_schlaf);
            c.set(r.build());
            return "res";
        });
    }

    private static void bild(ResourceBuilders.Resources.Builder r, String id, int res) {
        r.addIdToImageMapping(id, new ResourceBuilders.ImageResource.Builder()
                .setAndroidResourceByResId(new ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(res).build())
                .build());
    }

    static void aktualisieren(Context c) {
        try {
            TileService.getUpdater(c).requestUpdate(KachelHeute.class);
            TileService.getUpdater(c).requestUpdate(KachelEssen.class);
            TileService.getUpdater(c).requestUpdate(KachelJetzt.class);
            TileService.getUpdater(c).requestUpdate(KachelWoche.class);
        } catch (Exception ignored) {
        }
        /* Wear Widgets (ab Wear OS 7) ebenfalls neu zeichnen */
        try {
            FitWidgets.aktualisieren(c);
        } catch (Throwable ignored) {
        }
        /* Nächsten Neuzeichnen Zeitpunkt stellen (Mitternacht oder nächster Punkt im Tagesplan) */
        WidgetWecker.planen(c);
    }

    // ------------------------------------------------------------------ Grundgerüst (PrimaryLayout)

    /**
     * Ganze Kachel: oben 24 dp frei für das App Symbol, darunter der Titel (Title Small), Mitte mit Rand in Prozent
     * der Breite, unten Kantenknopf, Textzeile oder nur Rand.
     */
    protected LayoutElementBuilders.LayoutElement geruest(String titel, int titelFarbe, LayoutElementBuilders.LayoutElement mitte,
                                                         float randProzent, LayoutElementBuilders.LayoutElement unten, boolean untenIstKnopf) {
        LayoutElementBuilders.Column.Builder kopf = new LayoutElementBuilders.Column.Builder()
                .setWidth(wrap()).setHeight(wrap())
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                .setModifiers(new ModifiersBuilders.Modifiers.Builder().setPadding(new ModifiersBuilders.Padding.Builder()
                        .setTop(dp(3)).setBottom(dp(titel != null && !gross ? 4 : 6))
                        .setStart(dp(0.145f * w)).setEnd(dp(0.145f * w)).build()).build())
                .addContent(new LayoutElementBuilders.Spacer.Builder().setWidth(dp(24)).setHeight(dp(24)).build());
        if (titel != null) {
            kopf.addContent(new LayoutElementBuilders.Spacer.Builder().setHeight(dp(gross ? 4 : 2)).build())
                    .addContent(text(titel, gross ? 16 : 14, titelFarbe, LayoutElementBuilders.FONT_WEIGHT_MEDIUM, 1, LayoutElementBuilders.TEXT_ALIGN_CENTER));
        }
        LayoutElementBuilders.Box mitteBox = new LayoutElementBuilders.Box.Builder()
                .setWidth(expand()).setHeight(expand())
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                .setModifiers(new ModifiersBuilders.Modifiers.Builder().setPadding(new ModifiersBuilders.Padding.Builder()
                        .setStart(dp(randProzent * w)).setEnd(dp(randProzent * w)).build()).build())
                .addContent(mitte)
                .build();
        LayoutElementBuilders.Box.Builder fuss = new LayoutElementBuilders.Box.Builder()
                .setWidth(expand()).setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER);
        if (unten == null) {
            fuss.setHeight(dp(0.10f * h));
        } else if (untenIstKnopf) {
            fuss.setHeight(wrap()).setModifiers(new ModifiersBuilders.Modifiers.Builder()
                    .setPadding(new ModifiersBuilders.Padding.Builder().setTop(dp(4)).build()).build()).addContent(unten);
        } else {
            fuss.setHeight(wrap()).setModifiers(new ModifiersBuilders.Modifiers.Builder()
                    .setPadding(new ModifiersBuilders.Padding.Builder().setTop(dp(6)).setBottom(dp((float) Math.ceil(0.052f * h)))
                            .setStart(dp(0.26f * w)).setEnd(dp(0.26f * w)).build()).build()).addContent(unten);
        }
        return new LayoutElementBuilders.Column.Builder()
                .setWidth(dp(w)).setHeight(dp(h))
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                .addContent(kopf.build())
                .addContent(mitteBox)
                .addContent(fuss.build())
                .build();
    }

    /**
     * Kantenknopf: 46 dp hoch, Breite 52 % (48 % ab 225 dp) des Bildschirms, oben 17 dp Ecken, unten elliptisch
     * wie die Rundung des Glases. Text oben, weil unten die Kurve ist.
     */
    protected LayoutElementBuilders.LayoutElement kantenKnopf(String t, int bg, int fg, String seite) {
        float breite = (100f - 2f * (gross ? 26f : 24f)) * w / 100f;
        float hoehe = kante ? 46f : 40f, unten = kante ? 3f : 7f;
        ModifiersBuilders.Corner ecke = kante
                ? new ModifiersBuilders.Corner.Builder()
                .setTopLeftRadius(new ModifiersBuilders.CornerRadius.Builder(dp(17), dp(17)).build())
                .setTopRightRadius(new ModifiersBuilders.CornerRadius.Builder(dp(17), dp(17)).build())
                .setBottomLeftRadius(new ModifiersBuilders.CornerRadius.Builder(dp(breite / 2f), dp(hoehe - 17f)).build())
                .setBottomRightRadius(new ModifiersBuilders.CornerRadius.Builder(dp(breite / 2f), dp(hoehe - 17f)).build())
                .build()
                : new ModifiersBuilders.Corner.Builder().setRadius(dp(hoehe / 2f)).build();
        LayoutElementBuilders.Box knopf = new LayoutElementBuilders.Box.Builder()
                .setWidth(dp(breite)).setHeight(dp(hoehe))
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                .setVerticalAlignment(kante ? LayoutElementBuilders.VERTICAL_ALIGN_TOP : LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                .setModifiers(new ModifiersBuilders.Modifiers.Builder()
                        .setBackground(new ModifiersBuilders.Background.Builder().setColor(argb(bg)).setCorner(ecke).build())
                        .setPadding(new ModifiersBuilders.Padding.Builder().setTop(dp(kante ? 12 : 0)).setStart(dp(8)).setEnd(dp(8)).build())
                        .setClickable(oeffnen(seite))
                        .build())
                .addContent(text(t, 15, fg, LayoutElementBuilders.FONT_WEIGHT_BOLD, 1, LayoutElementBuilders.TEXT_ALIGN_CENTER))
                .build();
        return new LayoutElementBuilders.Box.Builder()
                .setWidth(dp(w)).setHeight(dp(hoehe + unten))
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_TOP)
                .addContent(knopf)
                .build();
    }

    // ------------------------------------------------------------------ Karten

    /** Fläche als Container: voll gerundet (Pille) oder gross gerundet, ganz antippbar */
    protected LayoutElementBuilders.Box karte(LayoutElementBuilders.LayoutElement inhalt, String seite, int bg, float radius,
                                              float oben, float seite1, float unten, float seite2) {
        return new LayoutElementBuilders.Box.Builder()
                .setWidth(expand()).setHeight(expand())
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                .setModifiers(new ModifiersBuilders.Modifiers.Builder()
                        .setBackground(new ModifiersBuilders.Background.Builder().setColor(argb(bg))
                                .setCorner(new ModifiersBuilders.Corner.Builder().setRadius(dp(radius)).build()).build())
                        .setPadding(new ModifiersBuilders.Padding.Builder().setTop(dp(oben)).setBottom(dp(unten))
                                .setStart(dp(seite1)).setEnd(dp(seite2)).build())
                        .setClickable(oeffnen(seite))
                        .build())
                .addContent(inhalt)
                .build();
    }

    /** Breite der Mitte in dp bei einem Rand in Prozent */
    protected float mittenBreite(float randProzent) {
        return w * (1f - 2f * randProzent);
    }

    /**
     * Grafik Datenkarte (GraphicDataCard): Pille, links eine Ring Grafik (32 % der Breite, 40 % ab 225 dp),
     * 12 dp Abstand, rechts die Zahlen. Innenabstand 6,67 % auf der Grafikseite, 10 % auf der Textseite.
     */
    protected LayoutElementBuilders.Box grafikKarte(LayoutElementBuilders.LayoutElement grafik, LayoutElementBuilders.LayoutElement spalte,
                                                    String seite, float kartenBreite) {
        LayoutElementBuilders.Row zeile = new LayoutElementBuilders.Row.Builder()
                .setWidth(expand())
                .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                .addContent(grafik)
                .addContent(new LayoutElementBuilders.Spacer.Builder().setWidth(dp(gross ? 12 : 10)).build())
                .addContent(spalte)
                .build();
        return karte(zeile, seite, KARTE, 999, 8, 0.0667f * kartenBreite, 8, 0.10f * kartenBreite);
    }

    protected float grafikGroesse(float kartenBreite, float maxHoehe) {
        /* 32 % wie die Standardgrösse. Die grosse Variante (40 %) würde die Texte rechts abschneiden. */
        return Math.min(kartenBreite * 0.32f, maxHoehe);
    }

    /**
     * Fortschrittsring wie CircularProgressIndicator: Bogen von 200 bis 520 Grad, unten offen.
     * Mehrere Ringe nach innen versetzt, in der Mitte ein Symbol (40 % der Grösse).
     */
    protected LayoutElementBuilders.Box ringGrafik(float groesse, float dicke, String symbol, int symbolFarbe, float[] werte, int[] farben) {
        LayoutElementBuilders.Box.Builder b = new LayoutElementBuilders.Box.Builder()
                .setWidth(dp(groesse)).setHeight(dp(groesse))
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER);
        for (int i = 0; i < werte.length; i++) {
            float einzug = i * (dicke + 3f);
            LayoutElementBuilders.Box.Builder ring = new LayoutElementBuilders.Box.Builder()
                    .setWidth(expand()).setHeight(expand())
                    .setModifiers(new ModifiersBuilders.Modifiers.Builder()
                            .setPadding(new ModifiersBuilders.Padding.Builder().setAll(dp(einzug)).build()).build())
                    .addContent(bogen(320f, dicke, SPUR, false));
            float wert = Math.max(0f, Math.min(1f, werte[i]));
            if (wert > 0.005f) {
                ring.addContent(bogen(Math.max(6f, 320f * wert), dicke, farben[i], true));
            }
            b.addContent(ring.build());
        }
        if (symbol != null) {
            float innen = groesse - 2 * werte.length * (dicke + 3f);
            b.addContent(symbol(symbol, Math.max(14f, Math.min(groesse * 0.4f, innen * 0.62f)), symbolFarbe));
        }
        return b.build();
    }

    private LayoutElementBuilders.Arc bogen(float laenge, float dicke, int farbe, boolean rund) {
        LayoutElementBuilders.ArcLine.Builder l = new LayoutElementBuilders.ArcLine.Builder()
                .setLength(degrees(laenge))
                .setThickness(dp(dicke))
                .setColor(argb(farbe));
        if (rund) {
            l.setStrokeCap(LayoutElementBuilders.STROKE_CAP_ROUND);
        }
        return new LayoutElementBuilders.Arc.Builder()
                .setAnchorAngle(degrees(200))
                .setAnchorType(LayoutElementBuilders.ARC_ANCHOR_START)
                .addContent(l.build())
                .build();
    }

    protected LayoutElementBuilders.Image symbol(String id, float groesse, int farbe) {
        return new LayoutElementBuilders.Image.Builder()
                .setResourceId(id)
                .setWidth(dp(groesse)).setHeight(dp(groesse))
                .setColorFilter(new LayoutElementBuilders.ColorFilter.Builder().setTint(argb(farbe)).build())
                .build();
    }

    // ------------------------------------------------------------------ Text und Aktionen

    protected LayoutElementBuilders.Text text(String t, float groesse, int farbe, int gewicht, int zeilen, int ausrichtung) {
        return new LayoutElementBuilders.Text.Builder()
                .setText(t == null ? "" : t)
                .setFontStyle(new LayoutElementBuilders.FontStyle.Builder()
                        .setSize(sp(groesse))
                        .setColor(argb(farbe))
                        .setWeight(gewicht)
                        .build())
                .setMaxLines(zeilen)
                .setMultilineAlignment(ausrichtung)
                .setOverflow(LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE_END)
                .build();
    }

    protected LayoutElementBuilders.Text links(String t, float groesse, int farbe, boolean fett, int zeilen) {
        return text(t, groesse, farbe, fett ? LayoutElementBuilders.FONT_WEIGHT_BOLD : LayoutElementBuilders.FONT_WEIGHT_NORMAL, zeilen, LayoutElementBuilders.TEXT_ALIGN_START);
    }

    protected LayoutElementBuilders.Text mittig(String t, float groesse, int farbe, boolean fett, int zeilen) {
        return text(t, groesse, farbe, fett ? LayoutElementBuilders.FONT_WEIGHT_BOLD : LayoutElementBuilders.FONT_WEIGHT_NORMAL, zeilen, LayoutElementBuilders.TEXT_ALIGN_CENTER);
    }

    protected LayoutElementBuilders.Spacer abstand(float hoehe) {
        return new LayoutElementBuilders.Spacer.Builder().setHeight(dp(hoehe)).build();
    }

    protected LayoutElementBuilders.Spacer breite(float b) {
        return new LayoutElementBuilders.Spacer.Builder().setWidth(dp(b)).build();
    }

    /** Spalte rechts in einer Grafikkarte, linksbündig */
    protected LayoutElementBuilders.Column.Builder spalte() {
        return new LayoutElementBuilders.Column.Builder()
                .setWidth(expand())
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_START);
    }

    /** App öffnen, optional direkt auf einer Seite (heute, jetzt, training, starten, essen, woche) */
    protected ModifiersBuilders.Clickable oeffnen(String seite) {
        ActionBuilders.AndroidActivity.Builder a = new ActionBuilders.AndroidActivity.Builder()
                .setPackageName(getPackageName())
                .setClassName(UhrActivity.class.getName());
        if (seite != null) {
            a.addKeyToExtraMapping("seite", new ActionBuilders.AndroidStringExtra.Builder().setValue(seite).build());
        }
        return new ModifiersBuilders.Clickable.Builder()
                .setId("oeffnen_" + (seite == null ? "app" : seite))
                .setOnClick(new ActionBuilders.LaunchAction.Builder().setAndroidActivity(a.build()).build())
                .build();
    }

    /** Ohne Daten: Titel, eine Karte mit dem Hinweis, Knopf öffnet die App */
    protected LayoutElementBuilders.LayoutElement hinweis(String titel, String t) {
        LayoutElementBuilders.Box k = karte(mittig(t, 14, MUTED, false, 4), null, KARTE, 26, 10, 14, 10, 14);
        return geruest(titel, INK, k, 0.052f, kantenKnopf("Öffnen", KARTE_HOCH, INK, null), true);
    }

    protected static String tageText(int n) {
        return n == 1 ? "1 Tag Streak" : n + " Tage Streak";
    }
}
