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

    private static final String[] SUBTITLES = {"", "照顧好自己，才走得遠", "隨手記下，之後再整理", "把想法變成行動", "學到的東西都在這裡"};

    private final View[] pages = new View[5];
    private Pager pager;
    private NavBar nav;
    private TextView title, subtitle;
    private LinearLayout header;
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

        // 版面：漸層頁首 ＋ 可左右滑的分頁 ＋ 懸浮膠囊導覽
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.color(this, R.color.bg));
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        header = makeHeader();
        column.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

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
        pager = new Pager(this);
        for (View p : pages) pager.addView(p);
        column.addView(pager, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        pager.setListener(new Pager.Listener() {
            @Override
            public void onScroll(float position) {
                nav.setPosition(position);
                // 滑動中＋按鈕：滑向生活習慣時淡出
                float d = Math.abs(position - TAB_HABITS);
                fab.setVisibility(d < 0.03f ? View.GONE : View.VISIBLE);
                fab.setAlpha(Math.min(1f, d));
                fab.setScaleX(0.6f + 0.4f * Math.min(1f, d));
                fab.setScaleY(0.6f + 0.4f * Math.min(1f, d));
            }

            @Override
            public void onPageSelected(int page) {
                onTabChanged(page, true);
            }

            @Override
            public void onDragStart() {
                refreshAll();      // 旁邊的分頁先更新好，滑過去就是最新內容
            }
        });

        fab = makeFab();
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56),
                Gravity.BOTTOM | Gravity.END);
        root.addView(fab, flp);

        nav = new NavBar(this, NAV_ICONS, NAV_LABELS);
        nav.setOnTap(tab -> selectTab(tab));
        int np = Ui.dp(this, 6);
        nav.setPadding(np, 0, np, 0);
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(this, 64), Gravity.BOTTOM);
        root.addView(nav, nlp);

        setContentView(root);
        applyInsets(root, nlp, flp);
        Motion.preferHighRefresh(this);

        NoteStore.addListener(onDataChanged);
        currentTab = TAB_HOME;
        onTabChanged(TAB_HOME, false);
        refreshAll();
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

    /** 漸層頁首：大標題、副標題（精華頁是問候語）、右邊頭像 */
    private LinearLayout makeHeader() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF5B4BDB, 0xFF6E5CF2, 0xFF4F86F0});
        float r = Ui.dp(this, 28);
        g.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        h.setBackground(g);
        h.setElevation(Ui.dp(this, 4));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        title = Ui.text(this, TITLES[0], 26, R.color.white, true);
        subtitle = Ui.text(this, "", 13, R.color.white, false);
        subtitle.setAlpha(0.82f);
        texts.addView(title, Ui.matchWrap());
        LinearLayout.LayoutParams sl = Ui.matchWrap();
        sl.topMargin = Ui.dp(this, 2);
        texts.addView(subtitle, sl);
        h.addView(texts, Ui.weight1());
        // 右上角頭像（像 MOJi）：白色外圈，點進個人資料頁
        avatarButton = new ImageView(this);
        int ring = Ui.dp(this, 2);
        avatarButton.setPadding(ring, ring, ring, ring);
        avatarButton.setBackground(Ui.round(0xFFFFFFFF, Ui.dp(this, 24)));
        avatarButton.setContentDescription("個人資料");
        avatarButton.setStateListAnimator(Motion.pressBounce(this));
        avatarButton.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        Profile.applyAvatar(avatarButton, R.color.accent);
        h.addView(avatarButton, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        return h;
    }

    /** 自己處理系統列：頁首延伸到狀態列後面（白色圖示），導覽列浮在手勢列上方 */
    private void applyInsets(FrameLayout root, FrameLayout.LayoutParams nlp, FrameLayout.LayoutParams flp) {
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setNavigationBarContrastEnforced(false);
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars()
                    | android.view.WindowInsets.Type.displayCutout());
            int side = Ui.dp(this, 22);
            header.setPadding(side + bars.left, bars.top + Ui.dp(this, 14), side + bars.right, Ui.dp(this, 22));
            nlp.setMargins(Ui.dp(this, 18) + bars.left, 0, Ui.dp(this, 18) + bars.right, bars.bottom + Ui.dp(this, 12));
            nav.setLayoutParams(nlp);
            flp.setMargins(0, 0, Ui.dp(this, 22) + bars.right, bars.bottom + Ui.dp(this, 12 + 64 + 16));
            fab.setLayoutParams(flp);
            int pad = bars.bottom + Ui.dp(this, 12 + 64 + 12);
            for (View p : pages) Motion.padBottom(p, pad);
            bottomPad = pad;
            return android.view.WindowInsets.CONSUMED;
        });
        root.requestApplyInsets();
        // 狀態列在漸層上：用白色圖示
        android.view.WindowInsetsController c = getWindow().getInsetsController();
        if (c != null) c.setSystemBarsAppearance(0, android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
    }

    private int bottomPad;

    void selectTab(int tab) {
        if (tab == currentTab) {
            refreshCurrent();
            return;
        }
        refreshAll();
        pager.setPage(tab, true);      // 彈簧滑過去；停下後 onPageSelected 會處理其他事
    }

    /** 分頁換了（滑動或點導覽都會到這裡） */
    private void onTabChanged(int tab, boolean animate) {
        if (notesPage != null && notesPage.isSelecting() && tab != TAB_NOTES) notesPage.exitSelection();
        if (ideasPage != null && ideasPage.isSelecting() && tab != TAB_IDEAS) ideasPage.exitSelection();
        currentTab = tab;
        updateHeader(animate);
        fab.setVisibility(tab == TAB_HABITS ? View.GONE : View.VISIBLE);
        refreshCurrent();
        if (animate) Motion.staggerIn(pages[tab]);
    }

    /** 頁首文字換頁時淡入；精華頁顯示問候語 */
    private void updateHeader(boolean animate) {
        title.setText(TITLES[currentTab]);
        String sub = SUBTITLES[currentTab];
        if (currentTab == TAB_HOME) {
            java.util.Calendar c = java.util.Calendar.getInstance();
            int h = c.get(java.util.Calendar.HOUR_OF_DAY);
            String hi = h < 5 ? "夜深了" : h < 11 ? "早安" : h < 14 ? "午安" : h < 18 ? "下午好" : "晚安";
            String name = Profile.name(this);
            String[] wk = {"日", "一", "二", "三", "四", "五", "六"};
            sub = hi + (name.isEmpty() ? "" : "，" + name) + "・" + (c.get(java.util.Calendar.MONTH) + 1) + "月"
                    + c.get(java.util.Calendar.DAY_OF_MONTH) + "日 週" + wk[c.get(java.util.Calendar.DAY_OF_WEEK) - 1];
        }
        subtitle.setText(sub);
        if (animate) {
            for (View v : new View[]{title, subtitle}) {
                v.setAlpha(0f);
                v.setTranslationY(Ui.dp(this, 8));
                v.animate().alpha(v == subtitle ? 0.82f : 1f).translationY(0).setDuration(260)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
            }
        }
    }

    /** 五個分頁都更新（資料量小，左右滑時旁邊的頁才會是最新的） */
    private void refreshAll() {
        homePage.refresh();
        notesPage.refresh();
        ideasPage.refresh();
        habitsPage.refresh();
        projectsPage.refresh();
        if (bottomPad > 0) for (View p : pages) Motion.padBottom(p, bottomPad);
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
        if (bottomPad > 0 && currentTab >= 0) Motion.padBottom(pages[currentTab], bottomPad);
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
        Profile.applyAvatar(avatarButton, R.color.accent);
        updateHeader(false);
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
