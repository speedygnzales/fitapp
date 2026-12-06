package ch.fitapp.uhr;

import androidx.wear.protolayout.LayoutElementBuilders;
import androidx.wear.protolayout.TimelineBuilders;

/** Essen heute: Grafikkarte mit zwei Ringen (Kalorien aussen, Protein innen), grosse Zahl, Knopf zum Eintragen. */
public class KachelEssen extends Kachel {

    @Override
    protected long frischeMs() {
        return 20 * 60 * 1000L;
    }

    @Override
    protected TimelineBuilders.Timeline timeline(Daten d) {
        if (d.paket == null) {
            return TimelineBuilders.Timeline.fromLayoutElement(hinweis("Essen", "Öffne FitApp einmal auf dem Handy, dann kommen deine Ziele hierher."));
        }
        int[] e = d.essen();
        int k = e[0], kz = e[1], pr = e[2], prz = e[3];
        boolean drueber = kz > 0 && k > kz;
        float rand = 0.03f;
        float kb = mittenBreite(rand);
        float g = grafikGroesse(kb, gross ? 76 : 64);
        float dicke = gross ? 6 : 5;
        LayoutElementBuilders.Column rechts = spalte()
                .addContent(links(String.valueOf(k), gross ? 30 : 24, drueber ? ROT : INK, true, 1))
                .addContent(links(kz > 0 ? (drueber ? "+" + (k - kz) + " kcal" : "von " + kz + " kcal") : "kcal", gross ? 14 : 13, drueber ? ROT : MUTED, false, 1))
                .addContent(abstand(3))
                .addContent(links(pr + " g Protein", gross ? 14 : 13, BLAU, true, 1))
                .build();
        LayoutElementBuilders.Box karte = grafikKarte(
                ringGrafik(g, dicke, "essen", MUTED,
                        new float[]{kz > 0 ? k / (float) kz : 0, prz > 0 ? pr / (float) prz : 0},
                        new int[]{drueber ? ROT : ORANGE, BLAU}),
                rechts, "essen", kb);
        return TimelineBuilders.Timeline.fromLayoutElement(geruest("Essen heute", INK, karte, rand,
                kantenKnopf("Eintragen", ORANGE, AUF_ORANGE, "essen"), true));
    }
}
