package app.potentialunleash;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 個人資料頁（右上角頭像進來）：頭像與暱稱、接近大自然打卡、自動備份、版本資訊。 */
public class SettingsActivity extends Activity {

    private static final int REQ_AVATAR = 7301;
    private TextView status, error, nameView;
    private LinearLayout buttons, natureHolder;
    private android.widget.ImageView avatarView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.top_bar));
        root.addView(Ui.topBar(this, "個人資料", true).view);
        root.addView(Ui.divider(this));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.color(this, R.color.bg));
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 24));
        scroll.addView(column);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 頭像與暱稱
        LinearLayout me = Ui.card(this);
        me.setOrientation(LinearLayout.HORIZONTAL);
        me.setGravity(android.view.Gravity.CENTER_VERTICAL);
        avatarView = new android.widget.ImageView(this);
        avatarView.setBackground(Ui.round(Ui.color(this, R.color.accent_soft), Ui.dp(this, 36)));
        avatarView.setContentDescription("更換頭像");
        avatarView.setOnClickListener(v -> startActivityForResult(
                new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), REQ_AVATAR));
        me.addView(avatarView, new LinearLayout.LayoutParams(Ui.dp(this, 72), Ui.dp(this, 72)));
        LinearLayout who = new LinearLayout(this);
        who.setOrientation(LinearLayout.VERTICAL);
        who.setPadding(Ui.dp(this, 16), 0, 0, 0);
        nameView = Ui.text(this, "", 20, R.color.text_primary, true);
        nameView.setOnClickListener(v -> ProjectPicker.prompt(this, "暱稱", Profile.name(this), "你的名字或暱稱", n -> {
            Profile.setName(this, n);
            refreshProfile();
        }));
        who.addView(nameView, Ui.matchWrap());
        who.addView(Ui.text(this, "點頭像換照片、點名字改暱稱", 12, R.color.text_secondary, false), Ui.matchWrap());
        me.addView(who, Ui.weight1());
        column.addView(me);

        // 接近大自然打卡
        natureHolder = new LinearLayout(this);
        natureHolder.setOrientation(LinearLayout.VERTICAL);
        column.addView(natureHolder, Ui.matchWrap());

        // 自動備份
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "自動備份（Google 雲端硬碟）", 17, R.color.text_primary, true));
        TextView desc = Ui.text(this, "筆記、我是誰、圖片會備份到你雲端硬碟裡的 App 專用隱藏資料夾，"
                + "只有這個 App 讀得到。換手機或重裝 App 後，選同一個帳號，資料就會回來。", 14, R.color.text_secondary, false);
        desc.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams dl = Ui.matchWrap();
        dl.topMargin = Ui.dp(this, 6);
        card.addView(desc, dl);
        status = Ui.text(this, "", 15, R.color.text_primary, false);
        LinearLayout.LayoutParams sl = Ui.matchWrap();
        sl.topMargin = Ui.dp(this, 14);
        card.addView(status, sl);
        error = Ui.text(this, "", 13, R.color.error, false);
        LinearLayout.LayoutParams el = Ui.matchWrap();
        el.topMargin = Ui.dp(this, 6);
        card.addView(error, el);
        buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bl = Ui.matchWrap();
        bl.topMargin = Ui.dp(this, 14);
        card.addView(buttons, bl);
        column.addView(card);

        // 關於
        LinearLayout about = Ui.card(this);
        about.addView(Ui.text(this, "關於", 17, R.color.text_primary, true));
        String version = "";
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            version = pi.versionName;
        } catch (Exception ignored) {
        }
        TextView v = Ui.text(this, "潛能解放 v" + version + "\n把學到的觀念存下來、濃縮成精華，讓自己不被設限。",
                14, R.color.text_secondary, false);
        LinearLayout.LayoutParams vl = Ui.matchWrap();
        vl.topMargin = Ui.dp(this, 6);
        about.addView(v, vl);
        column.addView(about);

        setContentView(root);
        Ui.fitSystemBars(this, root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        CloudBackup.onChanged = this::refresh;
        refresh();
        refreshProfile();
    }

    @Override
    protected void onPause() {
        CloudBackup.onChanged = null;
        super.onPause();
    }

    private void refresh() {
        boolean on = CloudBackup.isEnabled(this);
        String email = CloudBackup.email(this);
        if (CloudBackup.isSyncing()) {
            status.setText("同步中…" + (email.isEmpty() ? "" : "\n帳號：" + email));
        } else if (on) {
            status.setText("✓ 已開啟" + (email.isEmpty() ? "" : "\n帳號：" + email)
                    + "\n上次同步：" + Ui.ago(CloudBackup.lastSync(this)));
        } else {
            status.setText("尚未開啟");
        }
        String err = CloudBackup.lastError(this);
        error.setText(err);
        error.setVisibility(err.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);

        buttons.removeAllViews();
        if (on) {
            addButton("立即同步", true, () -> CloudBackup.requestSync(this));
            addButton("切換帳號", false, () -> CloudBackup.startEnable(this));
            addButton("停止", false, () -> new AlertDialog.Builder(this)
                    .setTitle("停止雲端備份？")
                    .setMessage("筆記會留在手機上，雲端已備份的資料也會保留。")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("停止", (d, w) -> CloudBackup.disable(this))
                    .show());
        } else {
            addButton("開啟雲端備份", true, () -> CloudBackup.startEnable(this));
        }
    }

    private void refreshProfile() {
        Profile.applyAvatar(avatarView, R.color.accent);
        String n = Profile.name(this);
        nameView.setText(n.isEmpty() ? "設定暱稱 ✎" : n);
        natureHolder.removeAllViews();
        natureHolder.addView(Nature.card(this, this::refreshProfile));
    }

    private void addButton(String label, boolean filled, Runnable action) {
        TextView b = Ui.pill(this, label, filled, x -> action.run());
        LinearLayout.LayoutParams lp = Ui.wrap();
        lp.setMarginEnd(Ui.dp(this, 8));
        buttons.addView(b, lp);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_AVATAR) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                if (!Profile.saveAvatar(this, data.getData())) {
                    android.widget.Toast.makeText(this, "這張圖片讀不到，換一張試試", android.widget.Toast.LENGTH_SHORT).show();
                }
                refreshProfile();
            }
            return;
        }
        CloudBackup.handleActivityResult(this, requestCode, resultCode, data);
    }
}
