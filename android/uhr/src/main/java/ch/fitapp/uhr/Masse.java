package ch.fitapp.uhr;

import android.content.Context;
import android.util.DisplayMetrics;

/**
 * Alle Grössen sind relativ zum Bildschirm. Der Entwurf rechnet mit einem Bildschirm von 240 Einheiten Breite
 * (kurze Seite). Auf jeder Uhr wird daraus die echte Pixelzahl, egal ob 192, 219, 240 oder 260 dp.
 * Schrift folgt zusätzlich der Schriftgrösse aus den Einstellungen, begrenzt, damit nichts zerbricht.
 */
final class Masse {
    private static float einheit = -1f;
    private static float schrift = 1f;

    private Masse() {
    }

    static void setzen(Context c) {
        DisplayMetrics m = c.getResources().getDisplayMetrics();
        einheit = Math.min(m.widthPixels, m.heightPixels) / 240f;
        float fs = c.getResources().getConfiguration().fontScale;
        schrift = Math.max(0.9f, Math.min(1.2f, fs > 0 ? fs : 1f));
    }

    /** Entwurfseinheiten in Pixel */
    static float dp(Context c, float v) {
        if (einheit < 0) {
            setzen(c);
        }
        return v * einheit;
    }

    /** Schrift in Pixel, mit der Schriftgrösse des Systems */
    static float sp(Context c, float v) {
        if (einheit < 0) {
            setzen(c);
        }
        return v * einheit * schrift;
    }

    /** Farbe mit neuer Deckkraft, a von 0 bis 255 */
    static int alpha(int farbe, int a) {
        return (farbe & 0x00FFFFFF) | (a << 24);
    }
}
