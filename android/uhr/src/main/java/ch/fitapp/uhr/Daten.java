package ch.fitapp.uhr;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.Locale;

/**
 * Liest den Stand, den das Handy geschickt hat (Paket), für die Kacheln. Gleiche Regeln wie in der App:
 * Ist das Paket von heute, gelten seine Zahlen. Sonst rechnet die Uhr selbst aus dem Wochenplan.
 */
final class Daten {
    final JSONObject paket;
    final SharedPreferences prefs;

    private Daten(Context c) {
        prefs = c.getSharedPreferences("uhr", Context.MODE_PRIVATE);
        paket = json(prefs.getString("paket", null));
    }

    static Daten laden(Context c) {
        return new Daten(c);
    }

    static JSONObject json(String s) {
        try {
            return s == null ? null : new JSONObject(s);
        } catch (Exception e) {
            return null;
        }
    }

    static String heute() {
        Calendar c = Calendar.getInstance();
        return String.format(Locale.ROOT, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    /** Montag 0 bis Sonntag 6 */
    static int wochentagIndex() {
        return (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7;
    }

    boolean frisch() {
        return paket != null && heute().equals(paket.optString("tag"));
    }

    JSONObject trainingVon(String id) {
        JSONArray ts = paket != null ? paket.optJSONArray("trainings") : null;
        for (int i = 0; ts != null && i < ts.length(); i++) {
            JSONObject t = ts.optJSONObject(i);
            if (t != null && id != null && id.equals(t.optString("id"))) {
                return t;
            }
        }
        return null;
    }

    JSONObject trainingHeute() {
        if (paket == null) {
            return null;
        }
        if (frisch()) {
            JSONObject t = trainingVon(paket.optString("pid"));
            if (t != null) {
                return t;
            }
        }
        int wd = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1;
        JSONArray ts = paket.optJSONArray("trainings");
        for (int i = 0; ts != null && i < ts.length(); i++) {
            JSONObject t = ts.optJSONObject(i);
            JSONArray w = t != null ? t.optJSONArray("wds") : null;
            for (int k = 0; w != null && k < w.length(); k++) {
                if (w.optInt(k) == wd) {
                    return t;
                }
            }
        }
        return null;
    }

    boolean erledigt(JSONObject t) {
        if (t == null) {
            return false;
        }
        if (frisch() && t.optBoolean("ok")) {
            return true;
        }
        String e = prefs.getString("erledigt", "");
        if (e.contains(heute() + ":" + t.optString("id") + ";")) {
            return true;
        }
        JSONObject er = trainingVon(t.optString("er"));
        return er != null && (e.contains(heute() + ":" + er.optString("id") + ";") || (frisch() && er.optBoolean("ok")));
    }

    int saetze(JSONObject t) {
        JSONArray ex = t != null ? t.optJSONArray("ex") : null;
        int n = 0;
        for (int i = 0; ex != null && i < ex.length(); i++) {
            JSONObject x = ex.optJSONObject(i);
            if (x != null && !"Min".equals(x.optString("e"))) {
                n += x.optInt("s");
            }
        }
        return n;
    }

    /** Kalorien und Protein heute: Stand vom Handy plus was seither auf der Uhr eingetragen wurde */
    int[] essen() {
        JSONObject es = paket != null ? paket.optJSONObject("essen") : null;
        boolean f = frisch();
        int k = f && es != null ? es.optInt("k") : 0, pr = f && es != null ? es.optInt("pr") : 0;
        long ts = f ? paket.optLong("ts") : 0;
        JSONObject o = json(prefs.getString("offen", null));
        JSONArray l = o != null && heute().equals(o.optString("tag")) ? o.optJSONArray("l") : null;
        for (int i = 0; l != null && i < l.length(); i++) {
            JSONObject e = l.optJSONObject(i);
            if (e != null && e.optLong("t") > ts) {
                k += e.optInt("kc");
                pr += e.optInt("pr");
            }
        }
        int kz = es != null ? es.optInt("kz") : 0, prz = es != null ? es.optInt("prz") : 0;
        return new int[]{k, kz, pr, prz};
    }

    /** Tagesplan von heute: [Zeit, Text, Art] */
    JSONArray heuteItems() {
        JSONArray plan = paket != null ? paket.optJSONArray("plan") : null;
        JSONObject tag = plan != null ? plan.optJSONObject(wochentagIndex()) : null;
        return tag != null ? tag.optJSONArray("items") : null;
    }

    JSONObject streak() {
        return paket != null ? paket.optJSONObject("streak") : null;
    }
}
