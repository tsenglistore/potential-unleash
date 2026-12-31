package app.potentialunleash;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;

/**
 * 懸浮膠囊底部導覽（跟十點睡一樣）：
 * 選取的底色跟著分頁滑動，移動時前緣先走、後緣再跟上，看起來會被拉長；圖示與文字顏色同步漸變。
 */
final class NavBar extends View {

    interface OnTap { void onTap(int index); }

    private final Drawable[] icons;
    private final String[] labels;
    private final Paint pill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int colorOn, colorOff;
    private float position;
    private OnTap onTap;
    private int downIndex = -1;

    NavBar(Context c, int[] iconRes, String[] labels) {
        super(c);
        this.labels = labels;
        icons = new Drawable[iconRes.length];
        for (int i = 0; i < iconRes.length; i++) icons[i] = c.getDrawable(iconRes[i]).mutate();
        colorOn = Ui.color(c, R.color.accent);
        colorOff = Ui.color(c, R.color.nav_item);
        pill.setColor(Ui.color(c, R.color.accent_soft));
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(Ui.dp(c, 11));
        text.setFakeBoldText(true);
        setBackground(Ui.round(Ui.color(c, R.color.surface), Ui.dp(c, 32)));
        setElevation(Ui.dp(c, 10));
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            setOutlineAmbientShadowColor(0x665B4BDB);
            setOutlineSpotShadowColor(0x885B4BDB);
        }
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), v.getHeight() / 2f);
            }
        });
    }

    void setOnTap(OnTap t) { onTap = t; }

    /** 0～4 之間的小數位置（跟著分頁滑動） */
    void setPosition(float p) {
        position = Math.max(0, Math.min(icons.length - 1, p));
        invalidate();
    }

    private float itemWidth() {
        return (getWidth() - getPaddingLeft() - getPaddingRight()) / (float) icons.length;
    }

    private float itemCenter(float i) {
        return getPaddingLeft() + itemWidth() * (i + 0.5f);
    }

    @Override
    protected void onDraw(Canvas c) {
        float iw = itemWidth();
        int pad = Ui.dp(getContext(), 6);
        // 底色：前緣先走、後緣後到（拉長效果）
        int i = (int) Math.floor(position);
        float f = position - i;
        float lead = Math.min(1f, f * 1.6f);
        float trail = Math.max(0f, (f - 0.375f) * 1.6f);
        float left = getPaddingLeft() + iw * (i + trail) + pad;
        float right = getPaddingLeft() + iw * (i + 1 + lead) - pad;
        if (i >= icons.length - 1) {
            left = getPaddingLeft() + iw * i + pad;
            right = left + iw - pad * 2;
        }
        float top = pad, bottom = getHeight() - pad;
        rect.set(left, top, right, bottom);
        float r = (bottom - top) / 2f;
        c.drawRoundRect(rect, r, r, pill);

        int size = Ui.dp(getContext(), 24);
        float iconTop = getHeight() / 2f - Ui.dp(getContext(), 15);
        for (int k = 0; k < icons.length; k++) {
            float closeness = Math.max(0f, 1f - Math.abs(position - k));
            int col = blend(colorOff, colorOn, closeness);
            float cx = itemCenter(k);
            float scale = 1f + 0.08f * closeness;
            int s = Math.round(size * scale);
            Drawable d = icons[k];
            d.setTint(col);
            d.setBounds(Math.round(cx - s / 2f), Math.round(iconTop), Math.round(cx + s / 2f), Math.round(iconTop + s));
            d.draw(c);
            text.setColor(col);
            c.drawText(labels[k], cx, iconTop + size + Ui.dp(getContext(), 15), text);
        }
    }

    private static int blend(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000 | (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8)
                | Math.round(ab + (bb - ab) * t);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int idx = (int) Math.max(0, Math.min(icons.length - 1, (e.getX() - getPaddingLeft()) / itemWidth()));
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downIndex = idx;
                return true;
            case MotionEvent.ACTION_UP:
                if (idx == downIndex && onTap != null) {
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    onTap.onTap(idx);
                }
                downIndex = -1;
                return true;
            case MotionEvent.ACTION_CANCEL:
                downIndex = -1;
                return true;
        }
        return true;
    }
}
