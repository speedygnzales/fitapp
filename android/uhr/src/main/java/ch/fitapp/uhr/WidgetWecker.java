package ch.fitapp.uhr;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import org.json.JSONArray;

import java.util.Calendar;

/**
 * Zeichnet Kacheln und Widgets zu den richtigen Zeiten neu: kurz nach Mitternacht (neuer Tag, neues Training)
 * und zu jedem Zeitpunkt im Tagesplan (Widget "Jetzt"). Ohne diesen Wecker blieb das Bild vom Vortag stehen,
 * bis das Handy ein neues Paket schickte.
 */
public class WidgetWecker extends BroadcastReceiver {
    static final String AKTION = "ch.fitapp.uhr.WIDGETS_NEU";

    @Override
    public void onReceive(Context c, Intent i) {
        Kachel.aktualisieren(c);
    }

    /** Stellt den nächsten Wecker. Wird bei jedem Aktualisieren aufgerufen, ein alter Wecker wird ersetzt. */
    static void planen(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent in = new Intent(c, WidgetWecker.class);
            in.setAction(AKTION);
            PendingIntent pi = PendingIntent.getBroadcast(c, 4711, in, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, naechsterZeitpunkt(c), pi);
        } catch (Exception ignored) {
        }
    }

    /** Nächster Plan Zeitpunkt von heute, sonst 30 Sekunden nach Mitternacht */
    static long naechsterZeitpunkt(Context c) {
        long jetzt = System.currentTimeMillis();
        Calendar m = Calendar.getInstance();
        m.add(Calendar.DAY_OF_MONTH, 1);
        m.set(Calendar.HOUR_OF_DAY, 0);
        m.set(Calendar.MINUTE, 0);
        m.set(Calendar.SECOND, 30);
        m.set(Calendar.MILLISECOND, 0);
        long beste = m.getTimeInMillis();
        JSONArray items = Daten.laden(c).heuteItems();
        for (int i = 0; items != null && i < items.length(); i++) {
            JSONArray it = items.optJSONArray(i);
            String z = it != null ? it.optString(0) : "";
            int p = z.indexOf(':');
            if (p < 1) {
                continue;
            }
            try {
                int h = Integer.parseInt(z.substring(0, p).trim());
                int mi = Integer.parseInt(z.substring(p + 1, Math.min(z.length(), p + 3)).trim());
                if (h > 23 || mi > 59) {
                    continue;
                }
                Calendar k = Calendar.getInstance();
                k.set(Calendar.HOUR_OF_DAY, h);
                k.set(Calendar.MINUTE, mi);
                k.set(Calendar.SECOND, 5);
                k.set(Calendar.MILLISECOND, 0);
                long t = k.getTimeInMillis();
                if (t > jetzt + 1000 && t < beste) {
                    beste = t;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return beste;
    }
}
