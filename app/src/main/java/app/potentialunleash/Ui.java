package app.potentialunleash;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 畫面共用的小工具：尺寸換算、圓角背景、標題列、按鈕。 */
final class Ui {

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static int color(Context c, int res) { return c.getColor(res); }

    static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    static GradientDrawable roundStroke(int fill, int stroke, int strokePx, float radiusPx) {
        GradientDrawable g = round(fill, radiusPx);
        g.setStroke(strokePx, stroke);
        return g;
    }

    static TextView text(Context c, CharSequence s, float sp, int colorRes, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color(c, colorRes));
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    static TextView oneLine(TextView t) {
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    static Drawable selectableBorderless(Context c) {
        TypedValue tv = new TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        return c.getDrawable(tv.resourceId);
    }

    static Drawable selectable(Context c) {
        TypedValue tv = new TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        return c.getDrawable(tv.resourceId);
    }

    /** 48dp 的圖示按鈕 */
    static ImageView iconButton(Context c, int icon, int tintRes, String desc, View.OnClickListener l) {
        ImageView v = new ImageView(c);
        v.setImageResource(icon);
        v.setImageTintList(ColorStateList.valueOf(color(c, tintRes)));
        int p = dp(c, 12);
        v.setPadding(p, p, p, p);
        v.setBackground(selectableBorderless(c));
        v.setContentDescription(desc);
        v.setOnClickListener(l);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 48), dp(c, 48)));
        return v;
    }

    /** 圓角膠囊按鈕 */
    static TextView pill(Context c, String label, boolean filled, View.OnClickListener l) {
        TextView t = text(c, label, 14, filled ? android.R.color.white : R.color.accent, true);
        if (filled) t.setTextColor(0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        int h = dp(c, 16);
        t.setPadding(h, dp(c, 8), h, dp(c, 8));
        t.setBackground(filled
                ? round(color(c, R.color.accent), dp(c, 20))
                : roundStroke(0x00000000, color(c, R.color.accent), dp(c, 1), dp(c, 20)));
        t.setForeground(selectable(c));
        t.setOnClickListener(l);
        return t;
    }

    /** 標籤膠囊 */
    static TextView chip(Context c, String label, boolean selected) {
        TextView t = text(c, label, 13, selected ? android.R.color.white : R.color.accent, false);
        if (selected) t.setTextColor(0xFFFFFFFF);
        t.setPadding(dp(c, 12), dp(c, 6), dp(c, 12), dp(c, 6));
        t.setBackground(round(selected ? color(c, R.color.accent) : color(c, R.color.accent_soft), dp(c, 16)));
        t.setForeground(selectable(c));
        return t;
    }

    static View divider(Context c) {
        View v = new View(c) {
            // 不管放在哪裡都只有 1px 高（避免被撐成大方塊）
            @Override
            protected void onMeasure(int w, int h) {
                setMeasuredDimension(getDefaultSize(0, w), 1);
            }
        };
        v.setBackgroundColor(color(c, R.color.divider));
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return v;
    }

    /** 白色圓角卡片 */
    static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = dp(c, 16);
        l.setPadding(p, p, p, p);
        l.setBackground(round(color(c, R.color.surface), dp(c, 20)));
        l.setElevation(dp(c, 2));
        if (Build.VERSION.SDK_INT >= 28) {           // 帶一點紫色的柔和陰影
            l.setOutlineAmbientShadowColor(0x335B4BDB);
            l.setOutlineSpotShadowColor(0x445B4BDB);
        }
        l.setStateListAnimator(Motion.pressBounce(c));   // 按下縮一下、放開彈回
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 8));
        l.setLayoutParams(lp);
        return l;
    }

    static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams weight1() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    // ------------------------------------------------------------------ 標題列

    static final class TopBar {
        final LinearLayout view;
        final TextView title;
        final LinearLayout actions;

        TopBar(LinearLayout view, TextView title, LinearLayout actions) {
            this.view = view;
            this.title = title;
            this.actions = actions;
        }

        ImageView addAction(int icon, String desc, View.OnClickListener l) {
            ImageView b = iconButton(view.getContext(), icon, R.color.on_top_bar, desc, l);
            actions.addView(b);
            return b;
        }
    }

    /** 56dp 標題列；back 為 true 時左邊有返回鍵 */
    static TopBar topBar(Activity a, String title, boolean back) {
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(color(a, R.color.top_bar));
        bar.setPadding(dp(a, back ? 4 : 16), 0, dp(a, 4), 0);
        bar.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 56)));
        if (back) bar.addView(iconButton(a, R.drawable.ic_back, R.color.on_top_bar, "返回", v -> a.onBackPressed()));
        TextView t = oneLine(text(a, title, 20, R.color.on_top_bar, true));
        LinearLayout.LayoutParams lp = weight1();
        lp.setMarginStart(dp(a, back ? 4 : 0));
        bar.addView(t, lp);
        LinearLayout actions = new LinearLayout(a);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(actions, wrap());
        return new TopBar(bar, t, actions);
    }

    // ------------------------------------------------------------------ 系統列

    /**
     * Android 15 起畫面會畫到狀態列和底部導覽列下面；
     * 這裡把根畫面往內縮，鍵盤打開時也會讓出空間。
     */
    @SuppressWarnings("deprecation")
    static void fitSystemBars(Activity a, View root) {
        Motion.preferHighRefresh(a);
        Motion.noHaptics(root);
        if (Build.VERSION.SDK_INT >= 30) {
            a.getWindow().setDecorFitsSystemWindows(false);
        } else {
            root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | (root.getSystemUiVisibility() & (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                    | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR)));
        }
        a.getWindow().setNavigationBarContrastEnforced(false);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int left, top, right, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                int ime = insets.getInsets(WindowInsets.Type.ime()).bottom;
                left = bars.left;
                top = bars.top;
                right = bars.right;
                bottom = Math.max(bars.bottom, ime);
            } else {
                left = insets.getSystemWindowInsetLeft();
                top = insets.getSystemWindowInsetTop();
                right = insets.getSystemWindowInsetRight();
                bottom = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(left, top, right, bottom);
            return Build.VERSION.SDK_INT >= 30 ? WindowInsets.CONSUMED : insets.consumeSystemWindowInsets();
        });
        root.requestApplyInsets();
    }

    /** 「3 天前」這種相對時間 */
    static String ago(long time) {
        if (time <= 0) return "從未";
        long diff = System.currentTimeMillis() - time;
        long min = diff / 60_000L;
        if (min < 1) return "剛剛";
        if (min < 60) return min + " 分鐘前";
        long hours = min / 60;
        if (hours < 24) return hours + " 小時前";
        long days = hours / 24;
        if (days < 30) return days + " 天前";
        if (days < 365) return (days / 30) + " 個月前";
        return (days / 365) + " 年前";
    }
}
