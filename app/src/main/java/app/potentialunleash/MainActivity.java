package app.potentialunleash;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Outline;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 主畫面：底部五個分頁「精華／生活習慣／靈感／專案／筆記」。 */
public class MainActivity extends Activity {

    static final String EXTRA_TAG = "tag";

    static final int TAB_HOME = 0;
    static final int TAB_HABITS = 1;
    static final int TAB_IDEAS = 2;
    static final int TAB_PROJECTS = 3;
    static final int TAB_NOTES = 4;
    private static final String[] TITLES = {"潛能解放", "生活習慣", "靈感", "專案", "我的筆記"};
    private static final String[] NAV_LABELS = {"精華", "生活習慣", "靈感", "專案", "筆記"};
    private static final int[] NAV_ICONS = {R.drawable.ic_home, R.drawable.ic_habit, R.drawable.ic_idea,
            R.drawable.ic_project, R.drawable.ic_notes};

    private Ui.TopBar topBar;
    private final View[] pages = new View[5];
    private final ImageView[] navIcons = new ImageView[5];
    private final TextView[] navTexts = new TextView[5];
    private ImageView fab;
    private int currentTab = -1;

    HomePage homePage;
    NotesPage notesPage;
    IdeasPage ideasPage;
    HabitsPage habitsPage;
    private ImageView avatarButton;
    ProjectsPage projectsPage;

    private final Runnable onDataChanged = this::refreshCurrent;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.top_bar));

        topBar = Ui.topBar(this, TITLES[0], false);
        // 右上角頭像（像 MOJi）：點進個人資料頁（打卡、自動備份）
        avatarButton = topBar.addAction(R.drawable.ic_person, "個人資料",
                v -> startActivity(new Intent(this, SettingsActivity.class)));
        int ap = Ui.dp(this, 8);
        avatarButton.setPadding(ap, ap, ap, ap);
        Profile.applyAvatar(avatarButton, R.color.icon);
        root.addView(topBar.view);
        root.addView(Ui.divider(this));

        FrameLayout content = new FrameLayout(this);
        content.setBackgroundColor(Ui.color(this, R.color.bg));
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        homePage = new HomePage(this);
        notesPage = new NotesPage(this);
        ideasPage = new IdeasPage(this);
        habitsPage = new HabitsPage(this);
        projectsPage = new ProjectsPage(this);
        pages[TAB_PROJECTS] = projectsPage.view;
        pages[TAB_HOME] = homePage.view;
        pages[TAB_NOTES] = notesPage.view;
        pages[TAB_IDEAS] = ideasPage.view;
        pages[TAB_HABITS] = habitsPage.view;
        for (View p : pages) content.addView(p, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        fab = makeFab();
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56),
                Gravity.BOTTOM | Gravity.END);
        flp.setMargins(0, 0, Ui.dp(this, 20), Ui.dp(this, 20));
        content.addView(fab, flp);

        root.addView(Ui.divider(this));
        root.addView(makeBottomNav());

        setContentView(root);
        Ui.fitSystemBars(this, root);

        NoteStore.addListener(onDataChanged);
        selectTab(TAB_HOME);
        handleIntent(getIntent());
    }

    private ImageView makeFab() {
        ImageView f = new ImageView(this);
        f.setImageResource(R.drawable.ic_add);
        f.setImageTintList(ColorStateList.valueOf(0xFFFFFFFF));
        int p = Ui.dp(this, 16);
        f.setPadding(p, p, p, p);
        f.setBackground(Ui.round(Ui.color(this, R.color.accent), Ui.dp(this, 28)));
        f.setForeground(Ui.selectable(this));
        f.setElevation(Ui.dp(this, 6));
        f.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        f.setClipToOutline(true);
        f.setContentDescription("新增");
        // 筆記頁的＋：寫新筆記；專案頁的＋：新增專案；精華、靈感頁的＋：快速記下靈感
        f.setOnClickListener(v -> {
            if (currentTab == TAB_NOTES) startActivity(new Intent(this, EditorActivity.class));
            else if (currentTab == TAB_PROJECTS) ProjectPicker.edit(this, null, np -> ProjectActivity.open(this, np.id));
            else IdeaActivity.open(this, null);
        });
        return f;
    }

    private LinearLayout makeBottomNav() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(Ui.color(this, R.color.nav_bg));
        for (int i = 0; i < NAV_LABELS.length; i++) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setBackground(Ui.selectable(this));
            ImageView icon = new ImageView(this);
            icon.setImageResource(NAV_ICONS[i]);
            item.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
            TextView label = Ui.text(this, NAV_LABELS[i], 12, R.color.nav_item, false);
            LinearLayout.LayoutParams lp = Ui.wrap();
            lp.topMargin = Ui.dp(this, 2);
            item.addView(label, lp);
            navIcons[i] = icon;
            navTexts[i] = label;
            int tab = i;
            item.setOnClickListener(v -> selectTab(tab));
            nav.addView(item, new LinearLayout.LayoutParams(0, Ui.dp(this, 60), 1f));
        }
        return nav;
    }

    void selectTab(int tab) {
        if (tab != currentTab) {
            if (notesPage != null && notesPage.isSelecting()) notesPage.exitSelection();
            if (ideasPage != null && ideasPage.isSelecting()) ideasPage.exitSelection();
            currentTab = tab;
            for (int i = 0; i < pages.length; i++) {
                pages[i].setVisibility(i == tab ? View.VISIBLE : View.GONE);
                int c = Ui.color(this, i == tab ? R.color.accent : R.color.nav_item);
                navIcons[i].setImageTintList(ColorStateList.valueOf(c));
                navTexts[i].setTextColor(c);
            }
            topBar.title.setText(TITLES[tab]);
            // 生活習慣頁有自己的「新增步驟」，不需要右下角的＋
            fab.setVisibility(tab == TAB_HABITS ? View.GONE : View.VISIBLE);
        }
        refreshCurrent();
    }

    void setFabVisible(boolean visible) {
        fab.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    /** 從筆記裡點 #標籤 時，回到這裡顯示那個標籤的筆記 */
    void showTag(String tag) {
        notesPage.setTag(tag);
        selectTab(TAB_NOTES);
    }

    private void refreshCurrent() {
        if (currentTab == TAB_HOME) homePage.refresh();
        else if (currentTab == TAB_NOTES) notesPage.refresh();
        else if (currentTab == TAB_IDEAS) ideasPage.refresh();
        else if (currentTab == TAB_HABITS) habitsPage.refresh();
        else if (currentTab == TAB_PROJECTS) projectsPage.refresh();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String tag = intent.getStringExtra(EXTRA_TAG);
        if (tag != null) {
            intent.removeExtra(EXTRA_TAG);
            showTag(tag);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshCurrent();
        Profile.applyAvatar(avatarButton, R.color.icon);
        Nature.maybeWarn(this, this::refreshCurrent);
        CloudBackup.syncIfStale(this, 10);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (currentTab == TAB_NOTES && notesPage.isSelecting()) {
            notesPage.exitSelection();
            return;
        }
        if (currentTab == TAB_NOTES && notesPage.clearFilter()) return;
        if (currentTab == TAB_IDEAS && ideasPage.isSelecting()) {
            ideasPage.exitSelection();
            return;
        }
        if (currentTab == TAB_IDEAS && ideasPage.clearSearch()) return;
        if (currentTab != TAB_HOME) {
            selectTab(TAB_HOME);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        NoteStore.removeListener(onDataChanged);
        super.onDestroy();
    }

    /** 從任何畫面開啟某個標籤的筆記列表 */
    static void openTag(Activity from, String tag) {
        Intent i = new Intent(from, MainActivity.class);
        i.putExtra(EXTRA_TAG, tag);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        from.startActivity(i);
    }
}
