package ch.fitapp.uhr;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Sorgt dafür, dass der Inhalt immer ganz auf den Bildschirm passt: Ist er höher als der Platz,
 * wird er gleichmässig verkleinert statt abgeschnitten. Knöpfe bleiben dabei antippbar.
 * oben: Inhalt oben ausrichten (Training), sonst in der Mitte.
 */
public class PassRahmen extends FrameLayout {

    private final boolean oben;

    public PassRahmen(Context c, boolean oben) {
        super(c);
        this.oben = oben;
    }

    @Override
    protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        int iw = Math.max(0, w - getPaddingLeft() - getPaddingRight());
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(iw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        }
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int avail = Math.max(1, (b - t) - getPaddingTop() - getPaddingBottom());
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            int ch = v.getMeasuredHeight(), cw = v.getMeasuredWidth();
            float s = ch > avail ? avail / (float) ch : 1f;
            int top = oben ? getPaddingTop() : getPaddingTop() + (avail - ch) / 2;
            v.layout(getPaddingLeft(), top, getPaddingLeft() + cw, top + ch);
            v.setPivotX(cw / 2f);
            v.setPivotY(oben ? 0f : ch / 2f);
            v.setScaleX(s);
            v.setScaleY(s);
        }
    }
}
