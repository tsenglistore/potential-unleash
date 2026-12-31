package app.potentialunleash;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 所有筆記與「我是誰」都存在手機的 files/notes.json。
 * 刪除的筆記會留下「刪除紀錄」，雲端同步時才知道另一邊也要刪。
 */
final class NoteStore {

    private static final String FILE = "notes.json";
    static final Pattern TAG = Pattern.compile("#([\\p{L}\\p{N}_\\-]+)");
    static final Pattern LINK = Pattern.compile("\\[\\[([^\\[\\]\\n]+)\\]\\]");
    private static final Pattern URL = Pattern.compile("https?://\\S+");

    private static final Object lock = new Object();
    private static List<Note> notes;
    private static List<Idea> ideas;
    private static List<Task> tasks;
    private static List<Reframe> reframes;
    private static List<Project> projects;
    private static List<Todo> todos;
    private static List<WisdomFolder> wisdomFolders;
    private static List<Wisdom> wisdoms;
    private static boolean reframeHideAll;          // 一鍵隱藏所有負面想法
    private static long reframeSettingsUpdated;
    /** 核心原則的手動順序（整份以修改時間較新的為準） */
    private static final List<String> principleOrder = new ArrayList<>();
    /** 小型設定資料（個人資料、接近大自然打卡…），每份各自以 updated 較新的為準 */
    private static final Map<String, JSONObject> docs = new LinkedHashMap<>();
    private static long principleOrderUpdated;
    private static final List<RecoveryStep> recovery = new ArrayList<>();
    /** 寫過的所有活動（包含已從流程刪掉的），新增步驟時可以直接挑 */
    private static final List<RecoveryStep> recoveryHistory = new ArrayList<>();
    private static long recoveryUpdated;
    private static String whoami = "";
    private static long whoamiUpdated;
    private static final Map<String, Long> deleted = new HashMap<>();

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    private NoteStore() {}

    // ------------------------------------------------------------------ 讀取

    private static void ensureLoaded(Context ctx) {
        if (notes != null) return;
        notes = new ArrayList<>();
        ideas = new ArrayList<>();
        tasks = new ArrayList<>();
        reframes = new ArrayList<>();
        projects = new ArrayList<>();
        todos = new ArrayList<>();
        wisdomFolders = new ArrayList<>();
        wisdoms = new ArrayList<>();
        File f = new File(ctx.getFilesDir(), FILE);
        if (f.exists()) {
            try {
                readState(new JSONObject(new String(readAll(new FileInputStream(f)), StandardCharsets.UTF_8)));
            } catch (Exception e) {
                // 檔案壞掉時保留一份，避免被空資料覆蓋
                //noinspection ResultOfMethodCallIgnored
                f.renameTo(new File(ctx.getFilesDir(), "notes.broken." + System.currentTimeMillis() + ".json"));
            }
        }
        boolean seeded = seedProjects();
        if (seedWisdomFolder()) seeded = true;
        if (migrateProjectIdeas()) seeded = true;
        if (seeded) persist(ctx);
    }

    /** 預設專案：固定 id、修改時間很早，所以雲端或手機上改過的版本一定優先；刪掉後不會再出現 */
    private static final String[][] SEEDS = {
            {"seed-comfyui", "ComfyUI 優化"},
            {"seed-app-dev", "App 開發"},
            {"seed-shopee", "蝦皮工作流程"},
    };

    /** 預設心法資料夾（規則同預設專案） */
    private static boolean seedWisdomFolder() {
        String id = "seed-contest";
        if (deleted.containsKey(id)) return false;
        for (WisdomFolder f : wisdomFolders) if (f.id.equals(id)) return false;
        WisdomFolder f = new WisdomFolder();
        f.id = id;
        f.name = "比賽心法";
        f.created = 1;
        f.updated = 1;
        wisdomFolders.add(f);
        return true;
    }

    private static boolean seedProjects() {
        boolean added = false;
        for (int k = 0; k < SEEDS.length; k++) {
            String id = SEEDS[k][0];
            if (deleted.containsKey(id)) continue;
            boolean exists = false;
            for (Project p : projects) if (p.id.equals(id)) exists = true;
            if (exists) continue;
            Project p = new Project();
            p.id = id;
            p.name = SEEDS[k][1];
            p.created = k + 1;
            p.updated = k + 1;
            projects.add(p);
            added = true;
        }
        return added;
    }

    private static void readState(JSONObject o) {
        notes.clear();
        ideas.clear();
        tasks.clear();
        reframes.clear();
        projects.clear();
        todos.clear();
        wisdomFolders.clear();
        wisdoms.clear();
        JSONArray wfa = o.optJSONArray("wisdomFolders");
        if (wfa != null) {
            for (int i = 0; i < wfa.length(); i++) {
                JSONObject j = wfa.optJSONObject(i);
                if (j != null) wisdomFolders.add(WisdomFolder.fromJson(j));
            }
        }
        JSONArray wa = o.optJSONArray("wisdoms");
        if (wa != null) {
            for (int i = 0; i < wa.length(); i++) {
                JSONObject j = wa.optJSONObject(i);
                if (j != null) wisdoms.add(Wisdom.fromJson(j));
            }
        }
        JSONArray pa = o.optJSONArray("projects");
        if (pa != null) {
            for (int i = 0; i < pa.length(); i++) {
                JSONObject j = pa.optJSONObject(i);
                if (j != null) projects.add(Project.fromJson(j));
            }
        }
        JSONArray toa = o.optJSONArray("todos");
        if (toa != null) {
            for (int i = 0; i < toa.length(); i++) {
                JSONObject j = toa.optJSONObject(i);
                if (j != null) todos.add(Todo.fromJson(j));
            }
        }
        JSONArray rf = o.optJSONArray("reframes");
        if (rf != null) {
            for (int i = 0; i < rf.length(); i++) {
                JSONObject j = rf.optJSONObject(i);
                if (j != null) reframes.add(Reframe.fromJson(j));
            }
        }
        docs.clear();
        JSONObject dz = o.optJSONObject("docs");
        if (dz != null) {
            for (java.util.Iterator<String> it = dz.keys(); it.hasNext(); ) {
                String k = it.next();
                JSONObject d = dz.optJSONObject(k);
                if (d != null) docs.put(k, d);
            }
        }
        principleOrder.clear();
        JSONObject po = o.optJSONObject("principleOrder");
        principleOrderUpdated = po == null ? 0 : po.optLong("updated", 0);
        JSONArray poi = po == null ? null : po.optJSONArray("ids");
        if (poi != null) for (int i = 0; i < poi.length(); i++) principleOrder.add(poi.optString(i));
        JSONObject rs = o.optJSONObject("reframeSettings");
        reframeHideAll = rs != null && rs.optBoolean("hideAll", false);
        reframeSettingsUpdated = rs == null ? 0 : rs.optLong("updated", 0);
        JSONArray ta = o.optJSONArray("tasks");
        if (ta != null) {
            for (int i = 0; i < ta.length(); i++) {
                JSONObject j = ta.optJSONObject(i);
                if (j != null) tasks.add(Task.fromJson(j));
            }
        }
        JSONArray ia = o.optJSONArray("ideas");
        if (ia != null) {
            for (int i = 0; i < ia.length(); i++) {
                JSONObject j = ia.optJSONObject(i);
                if (j != null) ideas.add(Idea.fromJson(j));
            }
        }
        deleted.clear();
        JSONArray arr = o.optJSONArray("notes");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject n = arr.optJSONObject(i);
                if (n != null) notes.add(Note.fromJson(n));
            }
        }
        JSONObject w = o.optJSONObject("whoami");
        if (w != null) {
            whoami = w.optString("text", "");
            whoamiUpdated = w.optLong("updated", 0);
        }
        readRecovery(o.optJSONObject("recovery"));
        JSONObject d = o.optJSONObject("deleted");
        if (d != null) {
            Iterator<String> it = d.keys();
            while (it.hasNext()) {
                String k = it.next();
                deleted.put(k, d.optLong(k, 0));
            }
        }
    }

    /** 全部筆記（最近修改的在前） */
    static List<Note> all(Context ctx) {
        synchronized (lock) {
            ensureLoaded(ctx);
            List<Note> out = new ArrayList<>();
            for (Note n : notes) out.add(n.copy());
            Collections.sort(out, (a, b) -> Long.compare(b.updated, a.updated));
            return out;
        }
    }

    static Note get(Context ctx, String id) {
        synchronized (lock) {
            ensureLoaded(ctx);
            for (Note n : notes) if (n.id.equals(id)) return n.copy();
            return null;
        }
    }

    /** 用標題找筆記（[[連結]] 用），不分大小寫 */
    static Note findByTitle(Context ctx, String title) {
        String t = title.trim();
        if (t.isEmpty()) return null;
        for (Note n : all(ctx)) {
            if (n.displayTitle().equalsIgnoreCase(t) || n.title.trim().equalsIgnoreCase(t)) return n;
        }
        return null;
    }

    /** 核心原則（依升級成原則的時間排） */
    static List<Note> principles(Context ctx) {
        List<Note> out = new ArrayList<>();
        for (Note n : all(ctx)) if (n.principle) out.add(n);
        List<String> order;
        synchronized (lock) {
            order = new ArrayList<>(principleOrder);
        }
        // 手動排過的照手動順序；還沒排過的（新升級的）照升級時間接在後面
        Collections.sort(out, (a, b) -> {
            int ia = order.indexOf(a.id), ib = order.indexOf(b.id);
            if (ia >= 0 && ib >= 0) return Integer.compare(ia, ib);
            if (ia >= 0) return -1;
            if (ib >= 0) return 1;
            return Long.compare(a.principleAt, b.principleAt);
        });
        return out;
    }

    static String whoami(Context ctx) {
        synchronized (lock) {
            ensureLoaded(ctx);
            return whoami;
        }
    }

    static long whoamiUpdated(Context ctx) {
        synchronized (lock) {
            ensureLoaded(ctx);
            return whoamiUpdated;
        }
    }

    // ------------------------------------------------------------------ 標籤與連結

    /** 筆記的標籤 */
    static Set<String> tagsOf(Note n) {
        return new LinkedHashSet<>(n.tags);
    }

    /** 內文裡的 [[筆記標題]] */
    static List<String> linksOf(Note n) {
        List<String> out = new ArrayList<>();
        Matcher m = LINK.matcher(n.body);
        while (m.find()) {
            String t = m.group(1).trim();
            if (!t.isEmpty() && !out.contains(t)) out.add(t);
        }
        return out;
    }

    /** 每個標籤用了幾次（多的在前） */
    static LinkedHashMap<String, Integer> tagCounts(Context ctx) {
        Map<String, Integer> counts = new HashMap<>();
        for (Note n : all(ctx)) {
            for (String t : tagsOf(n)) {
                Integer c = counts.get(t);
                counts.put(t, c == null ? 1 : c + 1);
            }
        }
        List<Map.Entry<String, Integer>> list = new ArrayList<>(counts.entrySet());
        Collections.sort(list, (a, b) -> {
            int c = Integer.compare(b.getValue(), a.getValue());
            return c != 0 ? c : a.getKey().compareTo(b.getKey());
        });
        LinkedHashMap<String, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : list) out.put(e.getKey(), e.getValue());
        return out;
    }

    /** 有連到這則筆記的其他筆記 */
    static List<Note> backlinks(Context ctx, Note target) {
        List<Note> out = new ArrayList<>();
        String a = target.displayTitle().toLowerCase(Locale.ROOT);
        String b = target.title.trim().toLowerCase(Locale.ROOT);
        for (Note n : all(ctx)) {
            if (n.id.equals(target.id)) continue;
            for (String l : linksOf(n)) {
                String x = l.toLowerCase(Locale.ROOT);
                if (x.equals(a) || (!b.isEmpty() && x.equals(b))) {
                    out.add(n);
                    break;
                }
            }
        }
        return out;
    }

    /** 能找到目標筆記的 [[連結]] 總數 */
    static int linkCount(Context ctx) {
        List<Note> list = all(ctx);
        Set<String> titles = new HashSet<>();
        for (Note n : list) {
            titles.add(n.displayTitle().toLowerCase(Locale.ROOT));
            if (!n.title.trim().isEmpty()) titles.add(n.title.trim().toLowerCase(Locale.ROOT));
        }
        int count = 0;
        for (Note n : list) for (String l : linksOf(n)) if (titles.contains(l.toLowerCase(Locale.ROOT))) count++;
        return count;
    }

    // ------------------------------------------------------------------ 寫入

    static void save(Context ctx, Note note) {
        synchronized (lock) {
            ensureLoaded(ctx);
            note.updated = System.currentTimeMillis();
            Note copy = note.copy();
            boolean found = false;
            for (int i = 0; i < notes.size(); i++) {
                if (notes.get(i).id.equals(copy.id)) {
                    notes.set(i, copy);
                    found = true;
                    break;
                }
            }
            if (!found) notes.add(copy);
            deleted.remove(copy.id);
            persist(ctx);
        }
        changed(ctx);
    }

    // ------------------------------------------------------------------ 四象限任務

    /** 全部任務（未完成在前；有截止日的依日期，沒設的排後面；完成的排最後） */
    static List<Task> tasks(Context ctx) {
        synchronized (lock) {
            ensureLoaded(ctx);
            List<Task> out = new ArrayList<>();
            for (Task t : tasks) out.add(t.copy());
            Collections.sort(out, (a, b) -> {
                if (a.done != b.done) return a.done ? 1 : -1;
                if (a.done) return Long.compare(b.updated, a.updated);
                long da = a.due == 0 ? Long.MAX_VALUE : a.due, db = b.due == 0 ? Long.MAX_VALUE : b.due;
                if (da != db) return Long.compare(da, db);
                return Long.compare(a.created, b.created);
            });
            return out;
        }
    }

    static void saveTask(Context ctx, Task task) {
        synchronized (lock) {
            ensureLoaded(ctx);
            task.updated = System.currentTimeMillis();
            Task copy = task.copy();
            boolean found = false;
            for (int i = 0; i < tasks.size(); i++) {
                if (tasks.get(i).id.equals(copy.id)) {
                    tasks.set(i, copy);
                    found = true;
                    break;
                }
            }
            if (!found) tasks.add(copy);
            deleted.remove(copy.id);
            persist(ctx);
        }
        changed(ctx);
    }

    /** 重要不緊急的任務，到期前幾天自動移到重要且緊急 */
    static final int PROMOTE_DAYS = 14;

    /** 到期日在 PROMOTE_DAYS 天內、還沒處理過的「重要不緊急」任務 → 移到「重要且緊急」（每個任務只移一次） */
    static void promoteDueTasks(Context ctx, long todayStart) {
        boolean moved = false;
        synchronized (lock) {
            ensureLoaded(ctx);
            long now = System.currentTimeMillis();
            for (Task t : tasks) {
                if (t.done || t.quadrant != 1 || t.due <= 0 || t.autoMoved) continue;
                if (t.due - todayStart <= PROMOTE_DAYS * 86_400_000L) {
                    t.quadrant = 0;
                    t.autoMoved = true;
                    t.updated = now;
                    moved = true;
                }
            }
            if (moved) persist(ctx);
        }
        if (moved) changed(ctx);
    }

    static void deleteTasks(Context ctx, List<String> ids) {
        synchronized (lock) {
            ensureLoaded(ctx);
            long now = System.currentTimeMillis();
            for (Iterator<Task> it = tasks.iterator(); it.hasNext(); ) {
                Task t = it.next();
                if (ids.contains(t.id)) {
                    it.remove();
                    deleted.put(t.id, now);
                }
            }
            persist(ctx);
        }
        changed(ctx);
    }

    // ------------------------------------------------------------------ 專案

    /** 專案（archived = true 只要已封存的，false 只要進行中的），依建立順序 */
    static List<Project> projects(Context ctx, boolean archived) {
        synchronized (lock) {
            ensureLoaded(ctx);
            List<Project> out = new ArrayList<>();
            for (Project p : projects) if (p.archived == archived) out.add(p.copy());
            Collections.sort(out, (a, b) -> Long.compare(a.created, b.created));
            return out;
        }
    }

    static Project project(Context ctx, String id) {
        if (id == null || id.isEmpty()) return null;
        synchronized (lock) {
            ensureLoaded(ctx);
            for (Project p : projects) if (p.id.equals(id)) return p.copy();
            return null;
        }
    }

    static void saveProject(Context ctx, Project project) {
        synchronized (lock) {
            ensureLoaded(ctx);
            project.updated = System.currentTimeMillis();
            Project copy = project.copy();
            boolean found = false;
            for (int i = 0; i < projects.size(); i++) {
                if (projects.get(i).id.equals(copy.id)) {
                    projects.set(i, copy);
                    found = true;
                    break;
                }
            }
            if (!found) projects.add(copy);
            deleted.remove(copy.id);
            persist(ctx);
        }
        changed(ctx);
    }

    /** 刪除專案：裡面的靈感回到靈感頁、筆記取消歸屬（都不會刪掉），待辦一起刪除 */
    static void deleteProject(Context ctx, String id) {
        synchronized (lock) {
            ensureLoaded(ctx);
            long now = System.currentTimeMillis();
            for (Iterator<Project> it = projects.iterator(); it.hasNext(); ) {
                if (it.next().id.equals(id)) it.remove();
            }
            deleted.put(id, now);
            for (Idea i : ideas) if (id.equals(i.project)) { i.project = ""; i.updated = now; }
            for (Note n : notes) if (id.equals(n.project)) { n.project = ""; n.updated = now; }
            for (Iterator<Todo> it = todos.iterator(); it.hasNext(); ) {
                Todo t = it.next();
                if (id.equals(t.project)) {
                    it.remove();
                    deleted.put(t.id, now);
                }
            }
            persist(ctx);
        }
        changed(ctx);
    }

    /** 把幾則靈感移到某個專案（projectId 空白 = 移回靈感頁） */
    static void moveIdeas(Context ctx, java.util.Collection<String> ids, String projectId) {
        synchronized (lock) {
            ensureLoaded(ctx);
            long now = System.currentTimeMillis();
            for (Idea i : ideas) {
                if (ids.contains(i.id)) {
                    i.project = projectId == null ? "" : projectId;
                    i.updated = now;
                }
            }
            persist(ctx);
        }
        changed(ctx);
    }

    /** 某個專案的靈感（最新的在前） */
    static List<Idea> ideasOf(Context ctx, String projectId) {
        List<Idea> out = new ArrayList<>();
        for (Idea i : ideas(ctx)) if (projectId.equals(i.project)) out.add(i);
        return out;
    }

    /** 某個專案的筆記（最近修改的在前） */
    static List<Note> notesOf(Context ctx, String projectId) {
        List<Note> out = new ArrayList<>();
        for (Note n : all(ctx)) if (projectId.equals(n.project)) out.add(n);
        return out;
    }

    /** 某個專案的待辦（未完成在前，依建立順序；完成的在後） */
    static List<Todo> todosOf(Context ctx, String projectId) {
        synchronized (lock) {
            ensureLoaded(ctx);
            List<Todo> out = new ArrayList<>();
            for (Todo t : todos) if (projectId.equals(t.project)) out.add(t.copy());
            // 未完成在前；同一組裡手動排過的照順序，新加的接在後面
            Collections.sort(out, (a, b) -> {
                if (a.done != b.done) return a.done ? 1 : -1;
                return Long.compare(a.order != 0 ? a.order : a.created + ORDER_BASE,
                        b.order != 0 ? b.order : b.created + ORDER_BASE);
            });
            return out;
        }
    }

    static void saveTodo(Context ctx, Todo todo) {
        synchronized (lock) {
            ensureLoaded(ctx);
            todo.updated = System.currentTimeMillis();
            Todo copy = todo.copy();
            boolean found = false;
            for (int i = 0; i < todos.size(); i++) {
                if (todos.get(i).id.equals(copy.id)) {
                    todos.set(i, copy);
                    found = true;
                    break;
                }
            }
            if (!found) todos.add(copy);
            deleted.remove(copy.id);
            persist(ctx);
        }
        changed(ctx);
    }

    static void deleteTodo(Context ctx, String id) {
        synchronized (lock) {
            ensureLoaded(ctx);
            for (Iterator<Todo> it = todos.iterator(); it.hasNext(); ) {
                if (it.next().id.equals(id)) it.remove();
            }
            deleted.put(id, System.currentTimeMillis());
            persist(ctx);
        }
        changed(ctx);
    }

    /** 靈感移到專案 = 直接變成那個專案的待辦（靈感本身刪除，保留當初記下的時間當排序） */
    static void ideasToTodos(Context ctx, java.util.Collection<String> ideaIds, String projectId) {
        synchronized (lock) {
            ensureLoaded(ctx);
            long now = System.currentTimeMillis();
            for (Iterator<Idea> it = ideas.iterator(); it.hasNext(); ) {
                Idea i = it.next();
                if (!ideaIds.contains(i.id)) continue;
                // 靈感有分行：每一行各變成一項待辦（照原本順序）
                List<String> lines = splitTasks(i.text);
                for (int k = 0; k < lines.size(); k++) {
                    Todo t = Todo.create(projectId, lines.get(k));
                    t.created = now + k;
                    t.updated = now;
                    todos.add(t);
                }
                it.remove();
                deleted.put(i.id, now);
            }
            persist(ctx);
        }
        changed(ctx);
    }

    private static final Pattern LIST_MARK = Pattern.compile("^\\s*(?:\\d{1,3}[.．、)）](?!\\d)|[-•・*＊●○▪■□☐✓✔])\\s*");

    /** 把一段文字拆成一行一項；拿掉行首的「1.」「2、」「-」「•」這類清單符號，空行略過 */
    static List<String> splitTasks(String text) {
        List<String> out = new ArrayList<>();
        for (String line : text.split("\\r?\\n")) {
            String t = LIST_MARK.matcher(line).replaceFirst("").trim();
            if (!t.isEmpty()) out.add(t);
        }
        if (out.isEmpty() && !text.trim().isEmpty()) out.add(text.trim());
        return out;
    }

    /** 舊版歸入專案的靈感（專案頁已經沒有靈感區）→ 轉成該專案的待辦，內容不會不見 */
    private static boolean migrateProjectIdeas() {
        boolean changedAny = false;
        long now = System.currentTimeMillis();
        for (Iterator<Idea> it = ideas.iterator(); it.hasNext(); ) {
            Idea i = it.next();
            if (i.project == null || i.project.isEmpty()) continue;
            boolean projectExists = false;
            for (Project p : projects) if (p.id.equals(i.project)) projectExists = true;
            if (!projectExists) {          // 專案已經不在：回到靈感頁
                i.project = "";
                i.updated = now;
            } else {
                List<String> lines = splitTasks(i.text);
                for (int k = 0; k < lines.size(); k++) {
                    Todo t = Todo.create(i.project, lines.get(k));
                    t.created = now + k;
                    todos.add(t);
                }
                it.remove();
                deleted.put(i.id, now);
            }
            changedAny = true;
        }
        return changedAny;
    }

    /** 靈感一鍵轉成待辦：新增待辦、刪掉原本的靈感（同一次存檔） */
    static void ideaToTodo(Context ctx, Idea idea, String projectId) {
        synchronized (lock) {
            ensureLoaded(ctx);
            long now = System.currentTimeMillis();
            Todo t = Todo.create(projectId, idea.text.trim());
            todos.add(t);
            for (Iterator<Idea> it = ideas.iterator(); it.hasNext(); ) {
                if (it.next().id.equals(idea.id)) it.remove();
            }
            deleted.put(idea.id, now);
            persist(ctx);
        }
        changed(ctx);
    }

    // ------------------------------------------------------------------ 心法

    /** 心法資料夾（依建立順序） */
    static List<WisdomFolder> wisdomFolders(Context ctx) {
        synchronized (lock) {
            ensureLoaded(ctx);
            List<WisdomFolder> out = new ArrayList<>();
            for (WisdomFolder f : wisdomFolders) out.add(f.copy());
            // 手動排過的在前（照順序），新建的資料夾接在最後
            Collections.sort(out, (a, b) -> Long.compare(a.order != 0 ? a.order : a.created + ORDER_BASE,
                    b.order != 0 ? b.order : b.created + ORDER_BASE));
            return out;
        }
    }

    /** 未排序項目的排序值偏移（比任何手動順序都大） */
    private static final long ORDER_BASE = 1L << 40;

    static WisdomFolder wisdomFolder(Context ctx, String id) {
        synchronized (lock) {
            ensureLoaded(ctx);
            for (WisdomFolder f : wisdomFolders) if (f.id.equals(id)) return f.copy();
            return null;
        }
    }

    static void saveWisdomFolder(Context ctx, WisdomFolder folder) {
        synchronized (lock) {
            ensureLoaded(ctx);
            folder.updated = System.currentTimeMillis();
            WisdomFolder copy = folder.copy();
            boolean found = false;
            for (int i = 0; i < wisdomFolders.size(); i++) {
                if (wisdomFolders.get(i).id.equals(copy.id)) {
                    wisdomFolders.set(i, copy);
                    found = true;
                    break;
                }
            }
            if (!found) wisdomFolders.add(copy);
            deleted.remove(copy.id);
            persist(ctx);
        }
        changed(ctx);
    }

    /** 刪除資料夾，連同裡面的心法 */
    static void deleteWisdomFolder(Context ctx, String id) {
        synchronized (lock) {
            ensureLoaded(ctx);
            long now = System.currentTimeMillis();
            for (Iterator<WisdomFolder> it = wisdomFolders.iterator(); it.hasNext(); ) {
                if (it.next().id.equals(id)) it.remove();
            }
            deleted.put(id, now);
            for (Iterator<Wisdom> it = wisdoms.iterator(); it.hasNext(); ) {
                Wisdom w = it.next();
                if (id.equals(w.folder)) {
                    it.remove();
                    deleted.put(w.id, now);
                }
            }
            persist(ctx);
        }
        changed(ctx);
    }

    /** 某個資料夾的心法（最新的在前） */
    static List<Wisdom> wisdomsOf(Context ctx, String folderId) {
        synchronized (lock) {
            ensureLoaded(ctx);
            List<Wisdom> out = new ArrayList<>();
            for (Wisdom w : wisdoms) if (folderId.equals(w.folder)) out.add(w.copy());
            // 新存進來、還沒排過的在最上面（最新的在前），排過的照手動順序接在後面
            Collections.sort(out, (a, b) -> {
                if ((a.order == 0) != (b.order == 0)) return a.order == 0 ? -1 : 1;
                if (a.order == 0) return Long.compare(b.created, a.created);
                return Long.compare(a.order, b.order);
            });
            return out;
        }
    }

    static void saveWisdom(Context ctx, Wisdom w) {
        synchronized (lock) {
            ensureLoaded(ctx);
            w.updated = System.currentTimeMillis();
            Wisdom copy = w.copy();
            boolean found = false;
            for (int i = 0; i < wisdoms.size(); i++) {
                if (wisdoms.get(i).id.equals(copy.id)) {
                    wisdoms.set(i, copy);
                    found = true;
                    break;
                }
            }
            if (!found) wisdoms.add(copy);
            deleted.remove(copy.id);
            persist(ctx);
        }
        changed(ctx);
    }

    static void deleteWisdom(Context ctx, String id) {
        synchronized (lock) {
            ensureLoaded(ctx);
            for (Iterator<Wisdom> it = wisdoms.iterator(); it.hasNext(); ) {
                if (it.next().id.equals(id)) it.remove();
            }
            deleted.put(id, System.currentTimeMillis());
            persist(ctx);
        }
        changed(ctx);
    }

    // ------------------------------------------------------------------ 小型設定資料

    /** 取一份設定資料的副本（沒有就是空的） */
    static JSONObject doc(Context ctx, String key) {
        synchronized (lock) {
            ensureLoaded(ctx);
            JSONObject d = docs.get(key);
            try {
                return d == null ? new JSONObject() : new JSONObject(d.toString());
            } catch (JSONException e) {
                return new JSONObject();
            }
        }
    }

    static void saveDoc(Context ctx, String key, JSONObject value) {
        synchronized (lock) {
            ensureLoaded(ctx);
            try {
                JSONObject copy = new JSONObject(value.toString());
                copy.put("updated", System.currentTimeMillis());
                docs.put(key, copy);
            } catch (JSONException e) {
                return;
            }
            persist(ctx);
        }
        changed(ctx);
    }

    /** 手動調整某個專案的待辦順序 */
    static void setTodoOrder(Context ctx, List<String> ids) {
        synchronized (lock) {
            ensureLoaded(ctx);
            long now = System.currentTimeMillis();
            for (Todo t : todos) {
                int i = ids.indexOf(t.id);
                if (i >= 0 && t.order != i + 1) {
                    t.order = i + 1;
                    t.updated = now;
                }
            }
            persist(ctx);
        }
        changed(ctx);
    }

    /** 手動調整心法資料夾順序 */
    static void setWisdomFolderOrder(Context ctx, List<String> ids) {
        synchronized (lock) {
            ensureLoaded(ctx);
            long now = System.currentTimeMillis();
            for (WisdomFolder f : wisdomFolders) {
                int i = ids.indexOf(f.id);
                if (i >= 0 && f.order != i + 1) {
                    f.order = i + 1;
                    f.updated = now;
                }
            }
            persist(ctx);
        }
        changed(ctx);
    }

    /** 手動調整某個資料夾裡心法的順序 */
    static void setWisdomOrder(Context ctx, List<String> ids) {
        synchronized (lock) {
            ensureLoaded(ctx);
            long now = System.currentTimeMillis();
            for (Wisdom w : wisdoms) {
                int i = ids.indexOf(w.id);
                if (i >= 0 && w.order != i + 1) {
                    w.order = i + 1;
                    w.updated = now;
                }
            }
            persist(ctx);
        }
        changed(ctx);
    }

    /** 手動調整核心原則順序 */
    static void setPrincipleOrder(Context ctx, List<String> ids) {
        synchronized (lock) {
            ensureLoaded(ctx);
            principleOrder.clear();
            principleOrder.addAll(ids);
            principleOrderUpdated = System.currentTimeMillis();
            persist(ctx);
        }
        changed(ctx);
    }

    /** 靈感存成心法：原文照搬（保留當初的時間），靈感頁就不再顯示 */
    static void ideasToWisdom(Context ctx, java.util.Collection<String> ideaIds, String folderId) {
        synchronized (lock) {
            ensureLoaded(ctx);
            long now = System.currentTimeMillis();
            for (Iterator<Idea> it = ideas.iterator(); it.hasNext(); ) {
                Idea i = it.next();
                if (!ideaIds.contains(i.id)) continue;
                Wisdom w = Wisdom.create(folderId, i.text.trim());
                w.created = i.created;
                w.updated = now;
                wisdoms.add(w);
                it.remove();
                deleted.put(i.id, now);
            }
            persist(ctx);
        }
        changed(ctx);
    }

    /** 心法移回靈感頁 */
    static void wisdomToIdea(Context ctx, Wisdom w) {
        synchronized (lock) {
            ensureLoaded(ctx);
            long now = System.currentTimeMillis();
            for (Iterator<Wisdom> it = wisdoms.iterator(); it.hasNext(); ) {
                if (it.next().id.equals(w.id)) it.remove();
            }
            deleted.put(w.id, now);
            Idea i = Idea.create();
            i.text = w.text;
            i.created = w.created;
            i.updated = now;
            ideas.add(i);
            persist(ctx);
        }
        changed(ctx);
    }

    // ------------------------------------------------------------------ 轉念程序

    /** 全部轉念（最新的在前） */
    static List<Reframe> reframes(Context ctx) {
        synchronized (lock) {
            ensureLoaded(ctx);
            List<Reframe> out = new ArrayList<>();
            for (Reframe r : reframes) out.add(r.copy());
            Collections.sort(out, (x, y) -> Long.compare(y.created, x.created));
            return out;
        }
    }

    static void saveReframe(Context ctx, Reframe r) {
        synchronized (lock) {
            ensureLoaded(ctx);
            r.updated = System.currentTimeMillis();
            Reframe copy = r.copy();
            boolean found = false;
            for (int i = 0; i < reframes.size(); i++) {
                if (reframes.get(i).id.equals(copy.id)) {
                    reframes.set(i, copy);
                    found = true;
                    break;
                }
            }
            if (!found) reframes.add(copy);
            deleted.remove(copy.id);
            persist(ctx);
        }
        changed(ctx);
    }

    static void deleteReframe(Context ctx, String id) {
        synchronized (lock) {
            ensureLoaded(ctx);
            for (Iterator<Reframe> it = reframes.iterator(); it.hasNext(); ) {
                if (it.next().id.equals(id)) it.remove();
            }
            deleted.put(id, System.currentTimeMillis());
            persist(ctx);
        }
        changed(ctx);
    }

    /**
     * 一鍵隱藏／顯示：直接改每一筆的小眼睛狀態（hidden），兩者永遠同步。
     * 舊版的「一鍵隱藏」總開關一併關掉，之後只看每一筆自己的狀態。
     */
    static void setAllReframesHidden(Context ctx, boolean hide) {
        synchronized (lock) {
            ensureLoaded(ctx);
            long now = System.currentTimeMillis();
            reframeHideAll = false;
            reframeSettingsUpdated = now;
            for (Reframe r : reframes) {
                if (r.hidden != hide) {
                    r.hidden = hide;
                    r.updated = now;
                }
            }
            persist(ctx);
        }
        changed(ctx);
    }

    static boolean reframeHideAll(Context ctx) {
        synchronized (lock) {
            ensureLoaded(ctx);
            return reframeHideAll;
        }
    }

    static void setReframeHideAll(Context ctx, boolean hide) {
        synchronized (lock) {
            ensureLoaded(ctx);
            reframeHideAll = hide;
            reframeSettingsUpdated = System.currentTimeMillis();
            persist(ctx);
        }
        changed(ctx);
    }

    // ------------------------------------------------------------------ 復原流程

    private static void readRecovery(JSONObject rc) {
        recovery.clear();
        recoveryHistory.clear();
        recoveryUpdated = 0;
        if (rc == null) return;
        recoveryUpdated = rc.optLong("updated", 0);
        JSONArray steps = rc.optJSONArray("steps");
        if (steps != null) {
            for (int i = 0; i < steps.length(); i++) {
                JSONObject j = steps.optJSONObject(i);
                if (j != null) recovery.add(RecoveryStep.fromJson(j));
            }
        }
        JSONArray hist = rc.optJSONArray("history");
        if (hist != null) {
            for (int i = 0; i < hist.length(); i++) {
                JSONObject j = hist.optJSONObject(i);
                if (j != null) recoveryHistory.add(RecoveryStep.fromJson(j));
            }
        }
        // 舊版沒有歷史：目前的步驟就是第一批舊活動
        for (RecoveryStep st : recovery) rememberActivity(st);
    }

    /** 記進舊活動清單（同樣文字只留一筆，小提醒用最新的） */
    private static void rememberActivity(RecoveryStep st) {
        String key = st.text.trim();
        if (key.isEmpty()) return;
        for (RecoveryStep h : recoveryHistory) {
            if (h.text.trim().equals(key)) {
                h.note = st.note;
                return;
            }
        }
        recoveryHistory.add(RecoveryStep.create(key, st.note));
    }

    /** 舊活動清單（最近加的在前） */
    static List<RecoveryStep> recoveryHistory(Context ctx) {
        synchronized (lock) {
            ensureLoaded(ctx);
            List<RecoveryStep> out = new ArrayList<>();
            for (int i = recoveryHistory.size() - 1; i >= 0; i--) out.add(RecoveryStep.fromJson(safeJson(recoveryHistory.get(i))));
            return out;
        }
    }

    /** 從舊活動清單移除（不影響目前流程裡的步驟） */
    static void forgetActivity(Context ctx, String text) {
        synchronized (lock) {
            ensureLoaded(ctx);
            for (Iterator<RecoveryStep> it = recoveryHistory.iterator(); it.hasNext(); ) {
                if (it.next().text.trim().equals(text.trim())) it.remove();
            }
            recoveryUpdated = System.currentTimeMillis();
            persist(ctx);
        }
        changed(ctx);
    }

    /** 復原流程的步驟（依順序） */
    static List<RecoveryStep> recoverySteps(Context ctx) {
        synchronized (lock) {
            ensureLoaded(ctx);
            List<RecoveryStep> out = new ArrayList<>();
            for (RecoveryStep st : recovery) out.add(RecoveryStep.fromJson(safeJson(st)));
            return out;
        }
    }

    /** 整份流程一次存回去（新增、編輯、刪除、排序都用這個） */
    static void saveRecoverySteps(Context ctx, List<RecoveryStep> steps) {
        synchronized (lock) {
            ensureLoaded(ctx);
            recovery.clear();
            for (RecoveryStep st : steps) {
                recovery.add(RecoveryStep.fromJson(safeJson(st)));
                rememberActivity(st);
            }
            recoveryUpdated = System.currentTimeMillis();
            persist(ctx);
        }
        changed(ctx);
    }

    private static JSONObject safeJson(RecoveryStep st) {
        try {
            return st.toJson();
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    // ------------------------------------------------------------------ 靈感

    /** 全部靈感（最新的在前） */
    static List<Idea> ideas(Context ctx) {
        synchronized (lock) {
            ensureLoaded(ctx);
            List<Idea> out = new ArrayList<>();
            for (Idea i : ideas) out.add(i.copy());
            Collections.sort(out, (a, b) -> Long.compare(b.created, a.created));
            return out;
        }
    }

    static Idea idea(Context ctx, String id) {
        synchronized (lock) {
            ensureLoaded(ctx);
            for (Idea i : ideas) if (i.id.equals(id)) return i.copy();
            return null;
        }
    }

    static void saveIdea(Context ctx, Idea idea) {
        synchronized (lock) {
            ensureLoaded(ctx);
            idea.updated = System.currentTimeMillis();
            Idea copy = idea.copy();
            boolean found = false;
            for (int i = 0; i < ideas.size(); i++) {
                if (ideas.get(i).id.equals(copy.id)) {
                    ideas.set(i, copy);
                    found = true;
                    break;
                }
            }
            if (!found) ideas.add(copy);
            deleted.remove(copy.id);
            persist(ctx);
        }
        changed(ctx);
    }

    static void deleteIdea(Context ctx, String id) {
        synchronized (lock) {
            ensureLoaded(ctx);
            boolean removed = false;
            for (Iterator<Idea> it = ideas.iterator(); it.hasNext(); ) {
                if (it.next().id.equals(id)) {
                    it.remove();
                    removed = true;
                }
            }
            if (!removed) return;
            deleted.put(id, System.currentTimeMillis());
            persist(ctx);
        }
        changed(ctx);
    }

    static void delete(Context ctx, String id) {
        Note removed = null;
        synchronized (lock) {
            ensureLoaded(ctx);
            for (Iterator<Note> it = notes.iterator(); it.hasNext(); ) {
                Note n = it.next();
                if (n.id.equals(id)) {
                    removed = n;
                    it.remove();
                }
            }
            deleted.put(id, System.currentTimeMillis());
            persist(ctx);
        }
        if (removed != null) for (String img : removed.images) ImageUtil.deleteImage(ctx, img);
        changed(ctx);
    }

    static void setWhoami(Context ctx, String text) {
        synchronized (lock) {
            ensureLoaded(ctx);
            whoami = text;
            whoamiUpdated = System.currentTimeMillis();
            persist(ctx);
        }
        changed(ctx);
    }

    // ------------------------------------------------------------------ 雲端同步用

    /** 目前所有資料（上傳到雲端用） */
    static byte[] exportState(Context ctx) throws JSONException {
        synchronized (lock) {
            ensureLoaded(ctx);
            return stateJson().toString().getBytes(StandardCharsets.UTF_8);
        }
    }

    /** 所有筆記用到的圖片檔名 */
    static Set<String> referencedImages(Context ctx) {
        Set<String> out = new HashSet<>();
        synchronized (lock) {
            ensureLoaded(ctx);
            for (Note n : notes) out.addAll(n.images);
            // 大頭貼也跟著雲端備份
            JSONObject prof = docs.get("profile");
            String av = prof == null ? "" : prof.optString("avatar", "");
            if (!av.isEmpty()) out.add(av);
        }
        return out;
    }

    /**
     * 把雲端那份資料合併進手機：同一則筆記以「最後修改時間」較新的為準，
     * 雙方的刪除紀錄都會套用，兩邊都不會掉資料。回傳手機資料有沒有改變。
     */
    static boolean mergeIn(Context ctx, byte[] remoteJson) throws JSONException {
        JSONObject o = new JSONObject(new String(remoteJson, StandardCharsets.UTF_8));
        List<String> orphanImages = new ArrayList<>();
        boolean changed = false;
        synchronized (lock) {
            ensureLoaded(ctx);
            // 1. 刪除紀錄聯集
            JSONObject d = o.optJSONObject("deleted");
            if (d != null) {
                Iterator<String> it = d.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    long t = d.optLong(k, 0);
                    Long cur = deleted.get(k);
                    if (cur == null || cur < t) deleted.put(k, t);
                }
            }
            // 2. 筆記
            Map<String, Note> byId = new HashMap<>();
            for (Note n : notes) byId.put(n.id, n);
            JSONArray arr = o.optJSONArray("notes");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject j = arr.optJSONObject(i);
                    if (j == null) continue;
                    Note r = Note.fromJson(j);
                    Long del = deleted.get(r.id);
                    if (del != null && del >= r.updated) continue;
                    Note l = byId.get(r.id);
                    if (l == null) {
                        byId.put(r.id, r);
                        changed = true;
                    } else if (r.updated > l.updated) {
                        for (String img : l.images) if (!r.images.contains(img)) orphanImages.add(img);
                        byId.put(r.id, r);
                        changed = true;
                    }
                }
            }
            // 3. 套用刪除紀錄（刪除之後沒有再修改過的才刪）
            for (Iterator<Map.Entry<String, Note>> it = byId.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<String, Note> e = it.next();
                Long del = deleted.get(e.getKey());
                if (del != null && del >= e.getValue().updated) {
                    orphanImages.addAll(e.getValue().images);
                    it.remove();
                    changed = true;
                } else if (del != null) {
                    deleted.remove(e.getKey());
                }
            }
            notes = new ArrayList<>(byId.values());
            // 3b. 靈感（規則和筆記一樣：新的為準、刪除紀錄都套用）
            Map<String, Idea> ideaById = new HashMap<>();
            for (Idea i : ideas) ideaById.put(i.id, i);
            JSONArray ia = o.optJSONArray("ideas");
            if (ia != null) {
                for (int k = 0; k < ia.length(); k++) {
                    JSONObject j = ia.optJSONObject(k);
                    if (j == null) continue;
                    Idea r = Idea.fromJson(j);
                    Long del = deleted.get(r.id);
                    if (del != null && del >= r.updated) continue;
                    Idea l = ideaById.get(r.id);
                    if (l == null || r.updated > l.updated) {
                        ideaById.put(r.id, r);
                        changed = true;
                    }
                }
            }
            for (Iterator<Map.Entry<String, Idea>> it = ideaById.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<String, Idea> e = it.next();
                Long del = deleted.get(e.getKey());
                if (del != null && del >= e.getValue().updated) {
                    it.remove();
                    changed = true;
                } else if (del != null) {
                    deleted.remove(e.getKey());
                }
            }
            ideas = new ArrayList<>(ideaById.values());
            // 3b2. 四象限任務（規則同靈感）
            Map<String, Task> taskById = new HashMap<>();
            for (Task t : tasks) taskById.put(t.id, t);
            JSONArray rt = o.optJSONArray("tasks");
            if (rt != null) {
                for (int k = 0; k < rt.length(); k++) {
                    JSONObject j = rt.optJSONObject(k);
                    if (j == null) continue;
                    Task r = Task.fromJson(j);
                    Long del = deleted.get(r.id);
                    if (del != null && del >= r.updated) continue;
                    Task l = taskById.get(r.id);
                    if (l == null || r.updated > l.updated) {
                        taskById.put(r.id, r);
                        changed = true;
                    }
                }
            }
            for (Iterator<Map.Entry<String, Task>> it = taskById.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<String, Task> e = it.next();
                Long del = deleted.get(e.getKey());
                if (del != null && del >= e.getValue().updated) {
                    it.remove();
                    changed = true;
                } else if (del != null) {
                    deleted.remove(e.getKey());
                }
            }
            tasks = new ArrayList<>(taskById.values());
            // 3b3. 轉念程序（規則同靈感）＋一鍵隱藏設定（較新的為準）
            Map<String, Reframe> rfById = new HashMap<>();
            for (Reframe r : reframes) rfById.put(r.id, r);
            JSONArray rrf = o.optJSONArray("reframes");
            if (rrf != null) {
                for (int k = 0; k < rrf.length(); k++) {
                    JSONObject j = rrf.optJSONObject(k);
                    if (j == null) continue;
                    Reframe r = Reframe.fromJson(j);
                    Long del = deleted.get(r.id);
                    if (del != null && del >= r.updated) continue;
                    Reframe l = rfById.get(r.id);
                    if (l == null || r.updated > l.updated) {
                        rfById.put(r.id, r);
                        changed = true;
                    }
                }
            }
            for (Iterator<Map.Entry<String, Reframe>> it = rfById.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<String, Reframe> e = it.next();
                Long del = deleted.get(e.getKey());
                if (del != null && del >= e.getValue().updated) {
                    it.remove();
                    changed = true;
                } else if (del != null) {
                    deleted.remove(e.getKey());
                }
            }
            reframes = new ArrayList<>(rfById.values());
            JSONObject rdz = o.optJSONObject("docs");
            if (rdz != null) {
                for (java.util.Iterator<String> it = rdz.keys(); it.hasNext(); ) {
                    String k = it.next();
                    JSONObject r = rdz.optJSONObject(k);
                    if (r == null) continue;
                    JSONObject l = docs.get(k);
                    if (l == null || r.optLong("updated", 0) > l.optLong("updated", 0)) {
                        docs.put(k, r);
                        changed = true;
                    }
                }
            }
            JSONObject rpo = o.optJSONObject("principleOrder");
            if (rpo != null && rpo.optLong("updated", 0) > principleOrderUpdated) {
                principleOrder.clear();
                JSONArray ids = rpo.optJSONArray("ids");
                if (ids != null) for (int i = 0; i < ids.length(); i++) principleOrder.add(ids.optString(i));
                principleOrderUpdated = rpo.optLong("updated", 0);
                changed = true;
            }
            JSONObject rrs = o.optJSONObject("reframeSettings");
            if (rrs != null && rrs.optLong("updated", 0) > reframeSettingsUpdated) {
                reframeHideAll = rrs.optBoolean("hideAll", false);
                reframeSettingsUpdated = rrs.optLong("updated", 0);
                changed = true;
            }
            // 3b4. 專案、待辦（規則同靈感）
            if (mergeList(projects, o.optJSONArray("projects"), Project::fromJson, x -> x.id, x -> x.updated)) changed = true;
            if (mergeList(todos, o.optJSONArray("todos"), Todo::fromJson, x -> x.id, x -> x.updated)) changed = true;
            if (mergeList(wisdomFolders, o.optJSONArray("wisdomFolders"), WisdomFolder::fromJson, x -> x.id, x -> x.updated)) changed = true;
            if (mergeList(wisdoms, o.optJSONArray("wisdoms"), Wisdom::fromJson, x -> x.id, x -> x.updated)) changed = true;
            // 3c. 復原流程：整份以最後修改較新的為準
            JSONObject rc = o.optJSONObject("recovery");
            if (rc != null && rc.optLong("updated", 0) > recoveryUpdated) {
                readRecovery(rc);
                changed = true;
            }
            // 4. 我是誰
            JSONObject w = o.optJSONObject("whoami");
            if (w != null && w.optLong("updated", 0) > whoamiUpdated) {
                whoami = w.optString("text", "");
                whoamiUpdated = w.optLong("updated", 0);
                changed = true;
            }
            if (changed) persist(ctx);
        }
        for (String img : orphanImages) ImageUtil.deleteImage(ctx, img);
        if (changed) notifyListeners();
        return changed;
    }

    /** 通用合併：同 id 以修改時間較新的為準，刪除紀錄（刪除之後沒再改過的）套用。回傳有沒有改變 */
    private static <T> boolean mergeList(List<T> local, JSONArray remote,
                                         java.util.function.Function<JSONObject, T> parse,
                                         java.util.function.Function<T, String> idOf,
                                         java.util.function.ToLongFunction<T> updatedOf) {
        boolean changed = false;
        Map<String, T> byId = new LinkedHashMap<>();
        for (T t : local) byId.put(idOf.apply(t), t);
        if (remote != null) {
            for (int k = 0; k < remote.length(); k++) {
                JSONObject j = remote.optJSONObject(k);
                if (j == null) continue;
                T r = parse.apply(j);
                String id = idOf.apply(r);
                Long del = deleted.get(id);
                if (del != null && del >= updatedOf.applyAsLong(r)) continue;
                T l = byId.get(id);
                if (l == null || updatedOf.applyAsLong(r) > updatedOf.applyAsLong(l)) {
                    byId.put(id, r);
                    changed = true;
                }
            }
        }
        for (Iterator<Map.Entry<String, T>> it = byId.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, T> e = it.next();
            Long del = deleted.get(e.getKey());
            if (del != null && del >= updatedOf.applyAsLong(e.getValue())) {
                it.remove();
                changed = true;
            } else if (del != null) {
                deleted.remove(e.getKey());
            }
        }
        local.clear();
        local.addAll(byId.values());
        return changed;
    }

    // ------------------------------------------------------------------ 變動通知

    static void addListener(Runnable r) { listeners.add(r); }

    static void removeListener(Runnable r) { listeners.remove(r); }

    private static void changed(Context ctx) {
        notifyListeners();
        CloudBackup.requestSyncSoon(ctx);
    }

    private static void notifyListeners() {
        main.post(() -> {
            for (Runnable r : listeners) r.run();
        });
    }

    // ------------------------------------------------------------------ 檔案

    private static JSONObject stateJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("version", 1);
        JSONArray arr = new JSONArray();
        for (Note n : notes) arr.put(n.toJson());
        o.put("notes", arr);
        JSONArray ia = new JSONArray();
        for (Idea i : ideas) ia.put(i.toJson());
        o.put("ideas", ia);
        JSONArray ta = new JSONArray();
        for (Task t : tasks) ta.put(t.toJson());
        o.put("tasks", ta);
        JSONArray rf = new JSONArray();
        for (Reframe r : reframes) rf.put(r.toJson());
        o.put("reframes", rf);
        JSONArray pa = new JSONArray();
        for (Project p : projects) pa.put(p.toJson());
        o.put("projects", pa);
        JSONArray toa = new JSONArray();
        for (Todo t : todos) toa.put(t.toJson());
        o.put("todos", toa);
        JSONArray wfa = new JSONArray();
        for (WisdomFolder f : wisdomFolders) wfa.put(f.toJson());
        o.put("wisdomFolders", wfa);
        JSONArray wa = new JSONArray();
        for (Wisdom w : wisdoms) wa.put(w.toJson());
        o.put("wisdoms", wa);
        JSONObject rs = new JSONObject();
        rs.put("hideAll", reframeHideAll);
        rs.put("updated", reframeSettingsUpdated);
        o.put("reframeSettings", rs);
        JSONObject dz = new JSONObject();
        for (Map.Entry<String, JSONObject> e : docs.entrySet()) dz.put(e.getKey(), e.getValue());
        o.put("docs", dz);
        JSONObject po = new JSONObject();
        po.put("ids", new JSONArray(principleOrder));
        po.put("updated", principleOrderUpdated);
        o.put("principleOrder", po);
        JSONObject w = new JSONObject();
        w.put("text", whoami);
        w.put("updated", whoamiUpdated);
        o.put("whoami", w);
        JSONObject rc = new JSONObject();
        JSONArray steps = new JSONArray();
        for (RecoveryStep st : recovery) steps.put(st.toJson());
        rc.put("steps", steps);
        JSONArray hist = new JSONArray();
        for (RecoveryStep st : recoveryHistory) hist.put(st.toJson());
        rc.put("history", hist);
        rc.put("updated", recoveryUpdated);
        o.put("recovery", rc);
        JSONObject d = new JSONObject();
        for (Map.Entry<String, Long> e : deleted.entrySet()) d.put(e.getKey(), (long) e.getValue());
        o.put("deleted", d);
        return o;
    }

    /** 先寫暫存檔再改名，寫到一半當機也不會壞掉 */
    private static void persist(Context ctx) {
        try {
            byte[] data = stateJson().toString().getBytes(StandardCharsets.UTF_8);
            File tmp = new File(ctx.getFilesDir(), FILE + ".tmp");
            try (OutputStream out = new FileOutputStream(tmp)) {
                out.write(data);
            }
            File f = new File(ctx.getFilesDir(), FILE);
            if (!tmp.renameTo(f)) {
                try (OutputStream out = new FileOutputStream(f)) {
                    out.write(data);
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        } catch (Exception ignored) {
        }
    }

    static byte[] readAll(InputStream in) throws IOException {
        try (InputStream is = in) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        }
    }
}
