package ch.fitapp.uhr;

import androidx.wear.protolayout.LayoutElementBuilders;
import androidx.wear.protolayout.TimelineBuilders;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * Jetzt und danach aus dem Tagesplan. Die Kachel bekommt den ganzen Tag als Zeitleiste:
 * jeder Eintrag gilt von seiner Uhrzeit bis zum nächsten, die Uhr wechselt von selbst, ohne Akku zu fressen.
 */
public class KachelJetzt extends Kachel {

    @Override
    protected long frischeMs() {
        return 60 * 60 * 1000L;
    }

    @Override
    protected TimelineBuilders.Timeline timeline(Daten d) {
        JSONArray items = d.heuteItems();
        if (items == null || items.length() == 0) {
            return TimelineBuilders.Timeline.fromLayoutElement(hinweis("Jetzt", "Öffne FitApp einmal auf dem Handy, dann kommt dein Tagesplan hierher."));
        }
        Calendar mitternacht = Calendar.getInstance();
        mitternacht.set(Calendar.HOUR_OF_DAY, 0);
        mitternacht.set(Calendar.MINUTE, 0);
        mitternacht.set(Calendar.SECOND, 0);
        mitternacht.set(Calendar.MILLISECOND, 0);
        long t0 = mitternacht.getTimeInMillis();
        /* Zeiten nach Mitternacht (00:40 am Freitag) gehören zum selben Tag, also plus 24 h */
        List<long[]> zeit = new ArrayList<>();
        List<String[]> eintrag = new ArrayList<>();
        int vorher = -1;
        for (int i = 0; i < items.length(); i++) {
            JSONArray it = items.optJSONArray(i);
            if (it == null) {
                continue;
            }
            int min = minuten(it.optString(0));
            if (min < 0) {
                continue;
            }
            if (vorher >= 0 && min < vorher) {
                min += 24 * 60;
            }
            vorher = min;
            zeit.add(new long[]{t0 + min * 60000L});
            eintrag.add(new String[]{it.optString(0), it.optString(1), it.optString(2)});
        }
        TimelineBuilders.Timeline.Builder tl = new TimelineBuilders.Timeline.Builder();
        if (eintrag.isEmpty()) {
            return TimelineBuilders.Timeline.fromLayoutElement(hinweis("Jetzt", "Heute steht nichts im Plan."));
        }
        /* Vor dem ersten Eintrag: Nacht, mit dem ersten als Ausblick */
        tl.addTimelineEntry(eintrag(t0 - 6 * 3600000L, zeit.get(0)[0], null, eintrag.get(0)));
        for (int i = 0; i < eintrag.size(); i++) {
            long von = zeit.get(i)[0];
            long bis = i + 1 < zeit.size() ? zeit.get(i + 1)[0] : t0 + 30 * 3600000L;
            tl.addTimelineEntry(eintrag(von, bis, eintrag.get(i), i + 1 < eintrag.size() ? eintrag.get(i + 1) : null));
        }
        return tl.build();
    }

    /**
     * Ein Eintrag der Zeitleiste: Titel "Jetzt · 17:00" in der Farbe der Art, die Karte mit dem Eintrag (ganz antippbar),
     * unten als Textzeile was danach kommt.
     */
    private TimelineBuilders.TimelineEntry eintrag(long von, long bis, String[] jetzt, String[] danach) {
        String titel = jetzt == null ? "Nacht" : "Jetzt · " + jetzt[0];
        int f = jetzt == null ? LILA : farbe(jetzt[2]);
        String haupt = jetzt == null ? "Schlaf weiter" : jetzt[1];
        LayoutElementBuilders.Box k = karte(mittig(haupt, gross ? 16 : 15, INK, true, gross ? 4 : 3), "jetzt", KARTE, 26,
                10, gross ? 14 : 12, 10, gross ? 14 : 12);
        /* Unten zwei kurze Zeilen statt einer langen: die Rundung lässt dort nur etwa die halbe Breite */
        LayoutElementBuilders.LayoutElement unten = danach == null ? null
                : new LayoutElementBuilders.Column.Builder()
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                .addContent(mittig("Danach · " + danach[0], gross ? 12 : 11, FAINT, true, 1))
                .addContent(mittig(danach[1], gross ? 13 : 12, MUTED, false, 1))
                .build();
        return new TimelineBuilders.TimelineEntry.Builder()
                .setLayout(new LayoutElementBuilders.Layout.Builder().setRoot(geruest(titel, f, k, 0.12f, unten, false)).build())
                .setValidity(new TimelineBuilders.TimeInterval.Builder().setStartMillis(von).setEndMillis(bis).build())
                .build();
    }

    private static int farbe(String art) {
        switch (art == null ? "" : art) {
            case "training":
                return PINK;
            case "essen":
                return ORANGE;
            case "schlaf":
                return LILA;
            case "arbeit":
                return GRAU_BLAU;
            case "pflege":
                return BLAU;
            default:
                return GRUEN;
        }
    }

    private static int minuten(String hhmm) {
        try {
            String[] p = hhmm.split(":");
            return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
        } catch (Exception e) {
            return -1;
        }
    }
}
