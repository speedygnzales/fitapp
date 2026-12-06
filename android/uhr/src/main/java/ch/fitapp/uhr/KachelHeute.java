package ch.fitapp.uhr;

import androidx.wear.protolayout.TimelineBuilders;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Training heute. Wie die Ziel Kachel von Google (Goal): Grafikkarte mit Ring (Tage dieser Woche geschafft),
 * rechts das Training, unten der Kantenknopf als einzige Hauptaktion: direkt starten.
 */
public class KachelHeute extends Kachel {

    @Override
    protected TimelineBuilders.Timeline timeline(Daten d) {
        if (d.paket == null) {
            return TimelineBuilders.Timeline.fromLayoutElement(hinweis("Training", "Öffne FitApp einmal auf dem Handy, dann kommt dein Plan hierher."));
        }
        JSONObject t = d.trainingHeute();
        boolean ok = d.erledigt(t);
        JSONObject st = d.streak();
        int streak = st != null ? st.optInt("n") : 0;
        int geschafft = 0;
        JSONArray w7 = st != null && d.frisch() ? st.optJSONArray("w") : null;
        for (int i = 0; w7 != null && i < w7.length(); i++) {
            if ("o".equals(w7.optString(i))) {
                geschafft++;
            }
        }
        if (ok && (w7 == null || !"o".equals(w7.optString(Daten.wochentagIndex())))) {
            geschafft++;
        }
        float rand = 0.03f;
        float kb = mittenBreite(rand);
        float g = grafikGroesse(kb, gross ? 76 : 64);
        float dicke = gross ? 7 : 6;
        String name = t != null ? t.optString("n") : "Frei";
        String info;
        if (t == null) {
            info = "Heute kein Training";
        } else if (ok) {
            info = "Erledigt";
        } else {
            /* Kurz halten: in der Karte haben auf kleinen Uhren nur etwa 13 Zeichen Platz */
            int sz = d.saetze(t);
            info = "L".equals(t.optString("id")) || sz == 0 ? t.optString("ti") : "etwa " + t.optInt("min") + " Min";
        }
        androidx.wear.protolayout.LayoutElementBuilders.Column rechts = spalte()
                .addContent(links(name, gross ? 18 : 16, INK, true, 2))
                .addContent(abstand(2))
                .addContent(links(info, gross ? 14 : 13, ok ? GRUEN : MUTED, false, 1))
                .addContent(abstand(2))
                .addContent(links("Streak " + streak, gross ? 14 : 13, ORANGE, true, 1))
                .build();
        androidx.wear.protolayout.LayoutElementBuilders.Box karte = grafikKarte(
                ringGrafik(g, dicke, ok ? "check" : "flamme", ok ? GRUEN : ORANGE, new float[]{geschafft / 7f}, new int[]{ok ? GRUEN : PINK}),
                rechts, "heute", kb);
        androidx.wear.protolayout.LayoutElementBuilders.LayoutElement knopf = t == null ? null
                : ok ? kantenKnopf("Ansehen", KARTE_HOCH, INK, "training") : kantenKnopf("Starten", PINK, AUF_PINK, "starten");
        return TimelineBuilders.Timeline.fromLayoutElement(geruest("Training heute", INK, karte, rand, knopf, true));
    }
}
