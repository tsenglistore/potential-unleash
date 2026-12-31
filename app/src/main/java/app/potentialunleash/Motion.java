package app.potentialunleash;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.StateListAnimator;
import android.app.Activity;
import android.content.Context;
import android.view.Display;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.AbsListView;
import android.widget.ScrollView;

/** 動畫與流暢度的小工具。 */
final class Motion {

    private Motion() {}

    /** 要求螢幕用最高更新率（S24 是 120Hz） */
    static void preferHighRefresh(Activity a) {
        try {
            Display d = a.getWindowManager().getDefaultDisplay();
            Display.Mode cur = d.getMode(), best = cur;
            for (Display.Mode m : d.getSupportedModes()) {
                if (m.getPhysicalWidth() == cur.getPhysicalWidth() && m.getPhysicalHeight() == cur.getPhysicalHeight()
                        && m.getRefreshRate() > best.getRefreshRate()) best = m;
            }
            WindowManager.LayoutParams lp = a.getWindow().getAttributes();
            lp.preferredDisplayModeId = best.getModeId();
            a.getWindow().setAttributes(lp);
        } catch (Exception ignored) {
        }
    }

    /** 不要震動回饋：整個畫面（包含之後才加進來的元件）都關掉長按震動 */
    static void noHaptics(View root) {
        apply(root);
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> apply(root));
    }

    private static void apply(View v) {
        if (v.isHapticFeedbackEnabled()) v.setHapticFeedbackEnabled(false);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) apply(g.getChildAt(i));
        }
    }

    /** 卡片按下縮到 97%，放開用回彈回到原大小 */
    static StateListAnimator pressBounce(Context c) {
        StateListAnimator s = new StateListAnimator();
        AnimatorSet down = new AnimatorSet();
        down.playTogether(ObjectAnimator.ofFloat(null, View.SCALE_X, 0.97f),
                ObjectAnimator.ofFloat(null, View.SCALE_Y, 0.97f));
        down.setDuration(110);
        down.setInterpolator(new DecelerateInterpolator());
        AnimatorSet up = new AnimatorSet();
        up.playTogether(ObjectAnimator.ofFloat(null, View.SCALE_X, 1f),
                ObjectAnimator.ofFloat(null, View.SCALE_Y, 1f));
        up.setDuration(260);
        up.setInterpolator(new OvershootInterpolator(2.2f));
        s.addState(new int[]{android.R.attr.state_pressed}, down);
        s.addState(new int[0], up);
        return s;
    }

    /** 分頁停下來時，畫面裡的卡片由下往上依序浮現 */
    static void staggerIn(View page) {
        ViewGroup box = findItems(page);
        if (box == null) return;
        int shift = Ui.dp(page.getContext(), 28);
        int shown = 0;
        for (int i = 0; i < box.getChildCount() && shown < 9; i++) {
            View v = box.getChildAt(i);
            if (v.getVisibility() != View.VISIBLE) continue;
            v.animate().cancel();
            v.setAlpha(0f);
            v.setTranslationY(shift);
            v.animate().alpha(1f).translationY(0).setStartDelay(shown * 35L).setDuration(340)
                    .setInterpolator(new DecelerateInterpolator(2f)).start();
            shown++;
        }
    }

    /** 找到放卡片的那一層（清單本身，或捲動區裡的那一欄） */
    private static ViewGroup findItems(View v) {
        if (v instanceof AbsListView) return (ViewGroup) v;
        if (v instanceof ScrollView) {
            View c = ((ScrollView) v).getChildAt(0);
            return c instanceof ViewGroup ? (ViewGroup) c : null;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c.getVisibility() != View.VISIBLE) continue;
                ViewGroup r = findItems(c);
                if (r != null) return r;
            }
        }
        return null;
    }

    /** 捲動區底部留空間給懸浮導覽列（內容可以捲到導覽列後面） */
    static void padBottom(View v, int px) {
        boolean isStatic = v.getTag(R.id.pad_static) != null;   // 不能捲動、但要讓出底部空間的頁（四象限）
        if (isStatic || v instanceof ScrollView || v instanceof AbsListView) {
            Object done = v.getTag(R.id.pad_bottom_done);
            if (!(done instanceof Integer) || (Integer) done != px) {
                int base = done instanceof Integer ? v.getPaddingBottom() - (Integer) done : v.getPaddingBottom();
                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), base + px);
                if (!isStatic) ((ViewGroup) v).setClipToPadding(false);
                v.setTag(R.id.pad_bottom_done, px);
            }
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) padBottom(g.getChildAt(i), px);
        }
    }
}
