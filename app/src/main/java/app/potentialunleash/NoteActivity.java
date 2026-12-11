package app.potentialunleash;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.util.Linkify;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;

/** 看一則筆記：可點 #標籤、[[連結]]、網址；右上角可升級成核心原則、編輯、刪除。 */
public class NoteActivity extends Activity {

    static final String EXTRA_ID = "id";
    private static final SimpleDateFormat DATE = new SimpleDateFormat("yyyy/M/d HH:mm", Locale.TAIWAN);

    private String noteId;
    private Note note;
    private ImageView starButton;
    private LinearLayout column;

    static void open(Context c, String id) {
        c.startActivity(new Intent(c, NoteActivity.class).putExtra(EXTRA_ID, id));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        noteId = getIntent().getStringExtra(EXTRA_ID);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.top_bar));
        Ui.TopBar bar = Ui.topBar(this, "筆記", true);
        starButton = bar.addAction(R.drawable.ic_star_outline, "升級成核心原則", v -> togglePrinciple());
        bar.addAction(R.drawable.ic_edit, "編輯", v -> startActivity(
                new Intent(this, EditorActivity.class).putExtra(EditorActivity.EXTRA_ID, noteId)));
        bar.addAction(R.drawable.ic_delete, "刪除", v -> confirmDelete());
        root.addView(bar.view);
        root.addView(Ui.divider(this));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.color(this, R.color.surface));
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20), Ui.dp(this, 40));
        scroll.addView(column);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        Ui.fitSystemBars(this, root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        note = NoteStore.get(this, noteId);
        if (note == null) {
            finish();
            return;
        }
        render();
    }

    /** 轉向時重新排版（單張圖片的寬度跟著螢幕變） */
    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (note != null) render();
    }

    private void render() {
        column.removeAllViews();
        updateStar();

        if (note.principle) {
            TextView badge = Ui.text(this, "★ 核心原則", 12, R.color.gold, true);
            badge.setPadding(Ui.dp(this, 10), Ui.dp(this, 3), Ui.dp(this, 10), Ui.dp(this, 3));
            badge.setBackground(Ui.round(Ui.color(this, R.color.gold_soft), Ui.dp(this, 12)));
            LinearLayout.LayoutParams bl = Ui.wrap();
            bl.bottomMargin = Ui.dp(this, 10);
            column.addView(badge, bl);
        }

        TextView title = Ui.text(this, note.displayTitle(), 22, R.color.text_primary, true);
        title.setTextIsSelectable(true);
        column.addView(title, Ui.matchWrap());

        TextView date = Ui.text(this, "建立 " + DATE.format(new Date(note.created))
                + (note.updated - note.created > 60_000 ? "　·　修改 " + DATE.format(new Date(note.updated)) : ""),
                12, R.color.text_secondary, false);
        LinearLayout.LayoutParams dl = Ui.matchWrap();
        dl.topMargin = Ui.dp(this, 6);
        column.addView(date, dl);

        if (note.hasUrl()) column.addView(linkCard(), spaced(16));
        if (!note.images.isEmpty()) column.addView(imageStrip(), spaced(16));

        if (!note.body.trim().isEmpty()) {
            TextView body = Ui.text(this, richBody(note.body), 16, R.color.text_primary, false);
            body.setLineSpacing(0, 1.35f);
            body.setMovementMethod(LinkMovementMethod.getInstance());
            body.setHighlightColor(Color.TRANSPARENT);
            column.addView(body, spaced(16));
        }

        Set<String> tags = NoteStore.tagsOf(note);
        if (!tags.isEmpty()) {
            FlowLayout flow = new FlowLayout(this);
            for (String t : tags) {
                TextView chip = Ui.chip(this, "#" + t, false);
                chip.setOnClickListener(v -> MainActivity.openTag(this, t));
                flow.addView(chip);
            }
            column.addView(flow, spaced(20));
        }

        List<Note> back = NoteStore.backlinks(this, note);
        if (!back.isEmpty()) {
            column.addView(Ui.text(this, "連到這則筆記的", 14, R.color.text_secondary, true), spaced(28));
            for (Note b : back) {
                TextView row = Ui.oneLine(Ui.text(this, "↩ " + b.displayTitle(), 15, R.color.accent, false));
                row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
                row.setBackground(Ui.selectable(this));
                row.setOnClickListener(v -> open(this, b.id));
                column.addView(row, Ui.matchWrap());
            }
        }
    }

    private LinearLayout.LayoutParams spaced(int topDp) {
        LinearLayout.LayoutParams lp = Ui.matchWrap();
        lp.topMargin = Ui.dp(this, topDp);
        return lp;
    }

    private void updateStar() {
        starButton.setImageResource(note.principle ? R.drawable.ic_star : R.drawable.ic_star_outline);
        starButton.setImageTintList(ColorStateList.valueOf(
                Ui.color(this, note.principle ? R.color.gold : R.color.on_top_bar)));
        starButton.setContentDescription(note.principle ? "取消核心原則" : "升級成核心原則");
    }

    private void togglePrinciple() {
        note.principle = !note.principle;
        note.principleAt = note.principle ? System.currentTimeMillis() : 0;
        NoteStore.save(this, note);
        Toast.makeText(this, note.principle ? "已升級成核心原則，會出現在首頁" : "已取消核心原則",
                Toast.LENGTH_SHORT).show();
        render();
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle("刪除這則筆記？")
                .setMessage("「" + note.displayTitle() + "」會從手機和雲端備份中刪除。")
                .setNegativeButton("取消", null)
                .setPositiveButton("刪除", (d, w) -> {
                    NoteStore.delete(this, note.id);
                    finish();
                })
                .show();
    }

    // ------------------------------------------------------------------ 連結卡片

    private View linkCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.dp(this, 12);
        card.setPadding(p, p, p, p);
        card.setBackground(Ui.round(Ui.color(this, R.color.accent_soft), Ui.dp(this, 12)));
        card.setForeground(Ui.selectable(this));

        ImageView icon = new ImageView(this);
        icon.setImageResource(note.isVideo() ? R.drawable.ic_play : R.drawable.ic_link);
        icon.setImageTintList(ColorStateList.valueOf(Ui.color(this, R.color.accent)));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24));
        il.setMarginEnd(Ui.dp(this, 12));
        card.addView(icon, il);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.text(this, note.isVideo() ? "觀看影片" : "開啟連結", 14, R.color.accent, true));
        texts.addView(Ui.oneLine(Ui.text(this, note.url.trim(), 12, R.color.text_secondary, false)));
        card.addView(texts, Ui.weight1());

        card.setOnClickListener(v -> openUrl(note.url.trim()));
        return card;
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "找不到可以開啟這個連結的 App", Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------------ 圖片

    private View imageStrip() {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        boolean single = note.images.size() == 1;
        // 橫向時單張圖片不要大到佔滿整個畫面
        int size = single ? Math.min(getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 40), Ui.dp(this, 420))
                : Ui.dp(this, 160);
        for (String name : note.images) {
            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setBackground(Ui.round(Ui.color(this, R.color.divider), Ui.dp(this, 12)));
            img.setClipToOutline(true);
            ImageUtil.load(img, name, size);
            img.setOnClickListener(v -> showGallery(note.images.indexOf(name)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, single ? size * 3 / 4 : size);
            lp.setMarginEnd(Ui.dp(this, 8));
            row.addView(img, lp);
        }
        scroll.addView(row);
        return scroll;
    }

    /** 全螢幕看圖：兩指縮放、點兩下放大、左右滑換圖、往下滑關閉 */
    private void showGallery(int start) {
        Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        ZoomGalleryView gallery = new ZoomGalleryView(this);
        root.addView(gallery, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        TextView counter = Ui.text(this, "", 14, android.R.color.white, true);
        counter.setTextColor(0xFFFFFFFF);
        counter.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        counter.setBackground(Ui.round(0x66000000, Ui.dp(this, 14)));
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        cl.topMargin = Ui.dp(this, 40);
        root.addView(counter, cl);

        ImageView close = Ui.iconButton(this, R.drawable.ic_close, android.R.color.white, "關閉", v -> d.dismiss());
        close.setImageTintList(ColorStateList.valueOf(0xFFFFFFFF));
        close.setBackground(Ui.round(0x66000000, Ui.dp(this, 24)));
        FrameLayout.LayoutParams xl = new FrameLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48),
                Gravity.TOP | Gravity.END);
        xl.setMargins(0, Ui.dp(this, 32), Ui.dp(this, 12), 0);
        root.addView(close, xl);

        gallery.listener = new ZoomGalleryView.Listener() {
            @Override
            public void onPageChanged(int index, int count) {
                counter.setText((index + 1) + " / " + count);
                counter.setVisibility(count > 1 ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onDismiss() { d.dismiss(); }

            @Override
            public void onDismissProgress(float p) {
                int alpha = Math.round(255 * (1f - p * 0.85f));
                root.setBackgroundColor(Color.argb(alpha, 0, 0, 0));
                counter.setAlpha(1f - p);
                close.setAlpha(1f - p);
            }
        };
        gallery.setImages(note.images, Math.max(0, start));

        d.setContentView(root);
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        d.show();
    }

    // ------------------------------------------------------------------ 內文

    /** 網址、#標籤、[[連結]] 都可以點 */
    private CharSequence richBody(String body) {
        SpannableString s = new SpannableString(body);
        Linkify.addLinks(s, Linkify.WEB_URLS);
        int accent = Ui.color(this, R.color.accent);

        Matcher m = NoteStore.LINK.matcher(body);
        while (m.find()) {
            String target = m.group(1).trim();
            boolean exists = NoteStore.findByTitle(this, target) != null;
            s.setSpan(new ClickableSpan() {
                @Override
                public void onClick(View widget) { openLink(target); }

                @Override
                public void updateDrawState(TextPaint ds) {
                    ds.setColor(exists ? accent : Ui.color(NoteActivity.this, R.color.text_secondary));
                    ds.setUnderlineText(true);
                    ds.setFakeBoldText(exists);
                }
            }, m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        Matcher t = NoteStore.TAG.matcher(body);
        while (t.find()) {
            // 網址裡的 # 不算標籤
            if (insideUrl(s, t.start())) continue;
            String tag = t.group(1);
            s.setSpan(new ClickableSpan() {
                @Override
                public void onClick(View widget) { MainActivity.openTag(NoteActivity.this, tag); }

                @Override
                public void updateDrawState(TextPaint ds) {
                    ds.setColor(accent);
                    ds.setUnderlineText(false);
                }
            }, t.start(), t.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return s;
    }

    private static boolean insideUrl(SpannableString s, int pos) {
        return s.getSpans(pos, pos + 1, android.text.style.URLSpan.class).length > 0;
    }

    private void openLink(String title) {
        Note target = NoteStore.findByTitle(this, title);
        if (target != null) {
            open(this, target.id);
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("還沒有這則筆記")
                .setMessage("找不到標題是「" + title + "」的筆記，要現在新增嗎？")
                .setNegativeButton("取消", null)
                .setPositiveButton("新增", (d, w) -> startActivity(new Intent(this, EditorActivity.class)
                        .putExtra(EditorActivity.EXTRA_TITLE, title)))
                .show();
    }
}
