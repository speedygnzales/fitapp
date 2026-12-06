package ch.fitapp.uhr;

import com.google.android.gms.wearable.DataEvent;
import com.google.android.gms.wearable.DataEventBuffer;
import com.google.android.gms.wearable.DataMapItem;
import com.google.android.gms.wearable.WearableListenerService;

import org.json.JSONObject;

/**
 * Nimmt neue Daten vom Handy auch an, wenn die App auf der Uhr zu ist, und lässt die Kacheln neu zeichnen.
 * Ältere Pakete (kleinerer Zeitstempel) werden ignoriert.
 */
public class PaketEmpfang extends WearableListenerService {

    @Override
    public void onDataChanged(DataEventBuffer events) {
        boolean neu = false;
        for (DataEvent ev : events) {
            try {
                if (ev.getType() != DataEvent.TYPE_CHANGED || !UhrActivity.PAKET.equals(ev.getDataItem().getUri().getPath())) {
                    continue;
                }
                String j = DataMapItem.fromDataItem(ev.getDataItem()).getDataMap().getString("json");
                JSONObject p = Daten.json(j);
                JSONObject alt = Daten.json(getSharedPreferences("uhr", MODE_PRIVATE).getString("paket", null));
                if (p != null && (alt == null || p.optLong("ts") > alt.optLong("ts"))) {
                    getSharedPreferences("uhr", MODE_PRIVATE).edit().putString("paket", j).apply();
                    neu = true;
                }
            } catch (Exception ignored) {
            }
        }
        if (neu) {
            Kachel.aktualisieren(this);
        }
    }
}
