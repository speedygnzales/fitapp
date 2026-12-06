package ch.fitapp.uhr;

import androidx.wear.protolayout.LayoutElementBuilders;
import androidx.wear.protolayout.ModifiersBuilders;
import androidx.wear.protolayout.TimelineBuilders;

import org.json.JSONArray;
import org.json.JSONObject;

import static androidx.wear.protolayout.ColorBuilders.argb;
import static androidx.wear.protolayout.DimensionBuilders.dp;
import static androidx.wear.protolayout.DimensionBuilders.wrap;

/**
 * Woche: Inhalt frei auf Schwarz (nur Information, kein Container), 7 Punkte Mo bis So und die Streak gross.
 * Einziger Container ist der tonale Kantenknopf zur Statistik (Nebenaktion, darum nicht in der Hauptfarbe).
 */
public class KachelWoche extends Kachel {

    private static final String[] KURZ = {"M", "D", "M", "D", "F", "S", "S"};

    @Override
    protected TimelineBuilders.Timeline timeline(Daten d) {
        if (d.paket == null) {
            return TimelineBuilders.Timeline.fromLayoutElement(hinweis("Diese Woche", "Öffne FitApp einmal auf dem Handy."));
        }
        JSONObject st = d.streak();
        JSONArray w7 = st != null ? st.optJSONArray("w") : null;
        int heuteI = Daten.wochentagIndex();
        boolean frisch = d.frisch();
        boolean heuteOk = d.erledigt(d.trainingHeute());
        float punkt = gross ? 22 : 19, luecke = gross ? 5 : 4;
        LayoutElementBuilders.Row.Builder reihe = new LayoutElementBuilders.Row.Builder().setWidth(wrap())
                .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER);
        for (int i = 0; i < 7; i++) {
            String code = w7 != null && frisch ? w7.optString(i, "-") : "-";
            if (i == heuteI) {
                code = heuteOk ? "o" : "h";
            }
            if (i > 0) {
                reihe.addContent(breite(luecke));
            }
            reihe.addContent(tag(KURZ[i], code, i == heuteI, punkt));
        }
        int streak = st != null ? st.optInt("n") : 0, frz = st != null ? st.optInt("frz") : 0;
        LayoutElementBuilders.Column mitte = new LayoutElementBuilders.Column.Builder()
                .setWidth(wrap())
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                .addContent(reihe.build())
                .addContent(abstand(gross ? 10 : 8))
                .addContent(mittig(String.valueOf(streak), gross ? 40 : 34, INK, true, 1))
                .addContent(mittig((streak == 1 ? "Tag Streak" : "Tage Streak") + (frz > 0 ? " · " + frz + " Freeze" + (frz > 1 ? "s" : "") : ""), gross ? 14 : 13, ORANGE, true, 1))
                .build();
        return TimelineBuilders.Timeline.fromLayoutElement(geruest("Diese Woche", INK, mitte, 0.071f,
                kantenKnopf("Statistik", KARTE_HOCH, INK, "woche"), true));
    }

    private LayoutElementBuilders.Column tag(String kurz, String code, boolean heute, float gr) {
        int farbe = "o".equals(code) ? GRUEN : "f".equals(code) ? BLAU : "m".equals(code) ? ROT : KARTE_HOCH;
        ModifiersBuilders.Modifiers.Builder m = new ModifiersBuilders.Modifiers.Builder()
                .setBackground(new ModifiersBuilders.Background.Builder()
                        .setColor(argb("h".equals(code) ? BG : farbe))
                        .setCorner(new ModifiersBuilders.Corner.Builder().setRadius(dp(gr / 2)).build()).build());
        if ("h".equals(code)) {
            m.setBorder(new ModifiersBuilders.Border.Builder().setWidth(dp(2)).setColor(argb(PINK)).build());
        }
        LayoutElementBuilders.Box.Builder p = new LayoutElementBuilders.Box.Builder()
                .setWidth(dp(gr)).setHeight(dp(gr))
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                .setModifiers(m.build());
        if ("o".equals(code)) {
            p.addContent(symbol("check", gr * 0.62f, 0xFF0B2E20));
        }
        return new LayoutElementBuilders.Column.Builder()
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                .addContent(mittig(kurz, gross ? 12 : 11, heute ? PINK : FAINT, true, 1))
                .addContent(abstand(3))
                .addContent(p.build())
                .build();
    }
}
