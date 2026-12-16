package com.zhouhaoran.d2up;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Calendar;
import java.util.Set;

/** 首页：学习 / 刷题 / 打卡 三个页签。 */
public final class MainActivity extends BaseActivity {
    private static final String[] TABS = {"学习", "考试", "我的"};
    private FrameLayout page;
    private LinearLayout nav;
    private int tab = 0;
    private int calendarOffset = 0;
    private ScrollView currentScroll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            tab = savedInstanceState.getInt("tab", 0);
        }
        LinearLayout root = Ui.vertical(this);
        root.setBackgroundColor(Ui.BG);
        root.setFitsSystemWindows(true);
        page = new FrameLayout(this);
        root.addView(page, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        nav = Ui.horizontal(this);
        nav.setBackgroundColor(Ui.CARD);
        nav.setPadding(dp(8), dp(4), dp(8), dp(4));
        nav.setElevation(dp(8));
        root.addView(nav, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58)));
        setContentView(root);
        if (store.shouldAutoCheckUpdate()) {
            Updater.check(this, false);
        }
        if (content.tracks.isEmpty()) {
            page.addView(emptyState("内容加载失败", "assets/content 下没有可用的学习内容"));
            nav.setVisibility(View.GONE);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!content.tracks.isEmpty()) {
            render(true);
        }
        new Account(this).syncAsync(false, error -> runOnUiThread(() -> {
            if (error == null && !isFinishing() && !content.tracks.isEmpty()) {
                render(true);
            } else if (error != null) {
                Toast.makeText(this, "同步失败：" + error, Toast.LENGTH_SHORT).show();
            }
        }));
    }

    @Override
    public void onBackPressed() {
        if (tab != 0) {
            tab = 0;
            render(false);
        } else {
            super.onBackPressed();
        }
    }

    private Content.Track selected() {
        return content.track(store.selectedTrack());
    }

    private int accent() {
        return Ui.color(selected().color, 0xFF4F7CFF);
    }

    private void render(boolean keepScroll) {
        int scrollY = keepScroll && currentScroll != null ? currentScroll.getScrollY() : 0;
        page.removeAllViews();
        if (!store.onboarded()) {
            nav.setVisibility(View.GONE);
            page.addView(onboarding());
            return;
        }
        nav.setVisibility(View.VISIBLE);
        renderNav();
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout body = Ui.vertical(this);
        body.setPadding(dp(16), dp(12), dp(16), dp(24));
        scroll.addView(body);
        if (tab == 0) {
            buildLearn(body);
        } else if (tab == 1) {
            buildPractice(body);
        } else {
            buildCheckin(body);
        }
        page.addView(scroll);
        currentScroll = scroll;
        final int y = scrollY;
        if (y > 0) {
            scroll.post(() -> scroll.scrollTo(0, y));
        }
    }

    private void renderNav() {
        nav.removeAllViews();
        int accent = accent();
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            TextView item = Ui.text(this, TABS[i], 14, i == tab ? accent : Ui.HINT, i == tab);
            item.setGravity(Gravity.CENTER);
            if (i == tab) {
                item.setBackground(Ui.round(this, Ui.light(accent, 0.88f), 14));
            }
            item.setOnClickListener(v -> {
                if (tab != index) {
                    tab = index;
                    render(false);
                }
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(40), 1);
            params.leftMargin = dp(6);
            params.rightMargin = dp(6);
            nav.addView(item, params);
        }
    }

    // ------------------------------------------------------------------ 首次进入：选方向

    private View onboarding() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = Ui.vertical(this);
        body.setPadding(dp(20), dp(40), dp(20), dp(24));
        TextView logo = Ui.text(this, "D2UP", 34, 0xFF4F46E5, true);
        body.addView(logo);
        body.addView(Ui.text(this, "每天进步一点点。选择你想主攻的方向：", 15, Ui.SUB, false), Ui.matchWrap(this, 6));
        for (Content.Track track : content.tracks) {
            body.addView(trackCard(track, () -> {
                store.setSelectedTrack(track.id);
                store.setOnboarded();
                tab = 0;
                render(false);
            }), Ui.matchWrap(this, 14));
        }
        TextView hint = Ui.text(this, "之后可在首页随时切换方向", 12, Ui.HINT, false);
        hint.setGravity(Gravity.CENTER);
        body.addView(hint, Ui.matchWrap(this, 18));
        scroll.addView(body);
        return scroll;
    }

    private View trackCard(Content.Track track, Runnable onClick) {
        int color = Ui.color(track.color, 0xFF4F7CFF);
        LinearLayout card = Ui.horizontal(this);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        Ui.clickable(card, Ui.CARD, 16);
        TextView badge = Ui.text(this, track.title.substring(0, 1), 20, 0xFFFFFFFF, true);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(Ui.round(this, color, 14));
        card.addView(badge, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout text = Ui.vertical(this);
        text.addView(Ui.text(this, track.title, 17, Ui.TEXT, true));
        text.addView(Ui.text(this, track.subtitle, 13, Ui.SUB, false));
        TextView count = Ui.text(this, track.lessons.size() + " 课 · " + countQuiz(track) + " 道题", 12, color, false);
        text.addView(count, Ui.matchWrap(this, 2));
        LinearLayout.LayoutParams tp = Ui.weight(1);
        tp.leftMargin = dp(14);
        card.addView(text, tp);
        card.setOnClickListener(v -> onClick.run());
        return card;
    }

    private static int countQuiz(Content.Track track) {
        int n = 0;
        for (Content.Lesson lesson : track.lessons) {
            n += lesson.quiz.size();
        }
        return n;
    }

    private static int countInterview(Content.Track track) {
        int n = 0;
        for (Content.Lesson lesson : track.lessons) {
            n += lesson.interview.size();
        }
        return n;
    }

    // ------------------------------------------------------------------ 学习页

    private void buildLearn(LinearLayout body) {
        Content.Track track = selected();
        int accent = accent();
        LinearLayout header = Ui.horizontal(this);
        LinearLayout titles = Ui.vertical(this);
        titles.addView(Ui.text(this, "D2UP", 26, accent, true));
        titles.addView(Ui.text(this, greeting(), 13, Ui.SUB, false));
        header.addView(titles, Ui.weight(1));
        TextView streak = Ui.text(this, "🔥 " + store.streak() + " 天", 14, 0xFFEA580C, true);
        streak.setPadding(dp(12), dp(6), dp(12), dp(6));
        Ui.clickable(streak, 0xFFFFEDD5, 16);
        streak.setOnClickListener(v -> {
            tab = 2;
            render(false);
        });
        header.addView(streak);
        body.addView(header);

        body.addView(todayCard(track, accent), Ui.matchWrap(this, 14));
        body.addView(checkinCard(accent, true), Ui.matchWrap(this, 12));
        body.addView(sectionTitle("选择方向"), Ui.matchWrap(this, 20));
        body.addView(trackChips(), Ui.matchWrap(this, 8));
        body.addView(hero(track, accent), Ui.matchWrap(this, 12));

        Set<String> done = store.doneLessons();
        Content.Lesson next = nextLesson(track, done);
        for (Content.Chapter chapter : track.chapters) {
            int chapterDone = 0;
            for (Content.Lesson lesson : chapter.lessons) {
                if (done.contains(lesson.id)) {
                    chapterDone++;
                }
            }
            LinearLayout title = Ui.horizontal(this);
            title.addView(Ui.text(this, chapter.title, 16, Ui.TEXT, true), Ui.weight(1));
            title.addView(Ui.text(this, chapterDone + "/" + chapter.lessons.size(), 12, Ui.HINT, false));
            body.addView(title, Ui.matchWrap(this, 22));
            LinearLayout list = Ui.vertical(this);
            list.setBackground(Ui.round(this, Ui.CARD, 16));
            for (int i = 0; i < chapter.lessons.size(); i++) {
                if (i > 0) {
                    View line = Ui.divider(this);
                    LinearLayout.LayoutParams lp = Ui.matchWrap(this, 0);
                    lp.height = 1;
                    lp.leftMargin = dp(60);
                    list.addView(line, lp);
                }
                Content.Lesson lesson = chapter.lessons.get(i);
                list.addView(lessonRow(lesson, done.contains(lesson.id), lesson == next, accent));
            }
            body.addView(list, Ui.matchWrap(this, 8));
        }
    }

    /** 今天给当前方向推荐的课，同一天固定。 */
    private Content.Lesson todayLesson(Content.Track track) {
        Content.Lesson rec = content.lessonById.get(store.recommendation(track.id));
        if (rec == null || rec.track != track) {
            rec = Planner.recommend(track, store.doneLessons(), store.lastLesson(track.id), store::bestScore);
            if (rec != null) {
                store.setRecommendation(track.id, rec.id);
            }
        }
        return rec;
    }

    private int learnedCount() {
        return store.doneLessons().size();
    }

    private View todayCard(Content.Track track, int accent) {
        Content.Lesson rec = todayLesson(track);
        LinearLayout card = Ui.card(this);
        if (rec == null) {
            card.addView(Ui.text(this, "这个方向还没有课程", 15, Ui.SUB, false));
            return card;
        }
        boolean studied = store.isDone(rec.id);
        boolean reviewed = store.todayReviews() > 0;
        boolean checked = store.checkedInToday();
        LinearLayout head = Ui.horizontal(this);
        head.addView(Ui.text(this, "今日推荐 · " + track.title, 12, accent, true), Ui.weight(1));
        head.addView(Ui.text(this, "约 " + rec.minutes + " 分钟", 12, Ui.HINT, false));
        card.addView(head);
        TextView title = Ui.text(this, rec.title, 20, Ui.TEXT, true);
        card.addView(title, Ui.matchWrap(this, 6));
        card.addView(Ui.text(this, rec.summary, 13, Ui.SUB, false), Ui.matchWrap(this, 2));
        for (int i = 0; i < Math.min(3, rec.keypoints.size()); i++) {
            TextView kp = Ui.text(this, "· " + rec.keypoints.get(i), 12.5f, 0xFF454B59, false);
            kp.setMaxLines(1);
            kp.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.addView(kp, Ui.matchWrap(this, i == 0 ? 8 : 2));
        }

        LinearLayout steps = Ui.horizontal(this);
        steps.addView(step("1", "学习+考试", studied, accent), Ui.weight(1));
        steps.addView(step("2", "复习考试", reviewed, accent), Ui.weight(1));
        steps.addView(step("3", "打卡", checked, accent), Ui.weight(1));
        card.addView(steps, Ui.matchWrap(this, 14));

        TextView go;
        if (!studied) {
            go = Ui.button(this, rec.id.equals(store.lastLesson(track.id)) ? "继续学习" : "开始学习", accent, 0xFFFFFFFF);
            go.setOnClickListener(v -> openLesson(rec));
        } else if (!reviewed && learnedCount() > 0) {
            go = Ui.button(this, "开始复习考试（10 题）", accent, 0xFFFFFFFF);
            go.setOnClickListener(v -> startActivity(QuizActivity.review(this, 10)));
        } else {
            Content.Lesson next = nextLesson(track, store.doneLessons());
            go = Ui.button(this, next == null ? "再来一组复习" : "今日任务完成 · 再学一课", Ui.light(accent, 0.86f),
                    Ui.dark(accent, 0.25f));
            go.setOnClickListener(v -> {
                if (next == null) {
                    startActivity(QuizActivity.review(this, 10));
                } else {
                    openLesson(next);
                }
            });
        }
        card.addView(go, Ui.matchWrap(this, 14));
        return card;
    }

    private View step(String number, String label, boolean done, int accent) {
        LinearLayout box = Ui.horizontal(this);
        box.setGravity(Gravity.CENTER);
        TextView dot = Ui.text(this, done ? "✓" : number, 11, done ? 0xFFFFFFFF : accent, true);
        dot.setGravity(Gravity.CENTER);
        dot.setBackground(done ? Ui.round(this, accent, 10) : Ui.stroke(this, Ui.CARD, accent, 10));
        box.addView(dot, new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView t = Ui.text(this, label, 12, done ? accent : Ui.SUB, done);
        t.setPadding(dp(5), 0, 0, 0);
        box.addView(t);
        return box;
    }

    /** 「我的」页里的设置列表。 */
    private View settingsCard() {
        LinearLayout card = Ui.vertical(this);
        card.setBackground(Ui.round(this, Ui.CARD, 16));
        Account account = new Account(this);
        Ask ask = new Ask(this);
        Object[][] rows = {
                {"账号与同步", account.loggedIn() ? account.username() + " · 多设备同步已开启"
                        : "未登录，登录后笔记和进度可在多设备共享", (Runnable) this::showAccount},
                {"AI 问答设置", ask.configured() ? "已配置 · " + ask.model() : "未配置，学习时提问需要 API Key",
                        (Runnable) () -> Ask.showConfig(this, () -> render(true))},
                {"主攻方向", "当前：" + selected().title + " · 点击重新选择", (Runnable) () -> {
                    store.resetOnboarding();
                    render(false);
                }},
                {"检查更新", "当前 v" + Updater.versionName(this), (Runnable) () -> Updater.check(this, true)},
                {"网页版", "浏览器里也能学，登录同一账号即可同步", (Runnable) () -> startActivity(
                        new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Updater.WEB_URL)))},
        };
        for (int i = 0; i < rows.length; i++) {
            if (i > 0) {
                View line = Ui.divider(this);
                LinearLayout.LayoutParams lp = Ui.matchWrap(this, 0);
                lp.height = 1;
                lp.leftMargin = dp(16);
                card.addView(line, lp);
            }
            Runnable action = (Runnable) rows[i][2];
            LinearLayout row = Ui.horizontal(this);
            row.setPadding(dp(16), dp(12), dp(16), dp(12));
            Ui.clickable(row, Ui.CARD, 16);
            LinearLayout text = Ui.vertical(this);
            text.addView(Ui.text(this, (String) rows[i][0], 15, Ui.TEXT, false));
            text.addView(Ui.text(this, (String) rows[i][1], 12, Ui.HINT, false));
            row.addView(text, Ui.weight(1));
            row.addView(Ui.text(this, "›", 20, Ui.HINT, false));
            row.setOnClickListener(v -> action.run());
            card.addView(row);
        }
        return card;
    }

    /** 「我的」页顶部：账号头像和同步状态。 */
    private View accountCard(int accent) {
        Account account = new Account(this);
        LinearLayout card = Ui.horizontal(this);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        Ui.clickable(card, Ui.CARD, 16);
        String name = account.loggedIn() ? account.username() : "未登录";
        TextView avatar = Ui.text(this, account.loggedIn() ? name.substring(0, 1).toUpperCase(java.util.Locale.US) : "?",
                22, 0xFFFFFFFF, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(Ui.round(this, account.loggedIn() ? accent : 0xFFC5CAD4, 26));
        card.addView(avatar, new LinearLayout.LayoutParams(dp(52), dp(52)));
        LinearLayout text = Ui.vertical(this);
        text.addView(Ui.text(this, name, 18, Ui.TEXT, true));
        long t = account.lastSyncTime();
        String sub = !account.loggedIn() ? "登录后，笔记和进度可在多设备共享"
                : t == 0 ? "还没同步过" : "已同步 · " + android.text.format.DateFormat.format("M月d日 HH:mm", t);
        text.addView(Ui.text(this, sub, 12.5f, Ui.SUB, false), Ui.matchWrap(this, 2));
        LinearLayout.LayoutParams tp = Ui.weight(1);
        tp.leftMargin = dp(14);
        card.addView(text, tp);
        TextView go = Ui.chip(this, account.loggedIn() ? "管理" : "登录 / 注册", 0xFFFFFFFF, accent);
        go.setTextSize(13);
        go.setPadding(dp(12), dp(6), dp(12), dp(6));
        card.addView(go);
        card.setOnClickListener(v -> showAccount());
        return card;
    }

    private void showAccount() {
        Account account = new Account(this);
        LinearLayout box = Ui.vertical(this);
        int pad = dp(22);
        box.setPadding(pad, dp(4), pad, 0);
        AlertDialog.Builder builder = new AlertDialog.Builder(this).setTitle("账号与同步").setView(box);
        if (account.loggedIn()) {
            box.addView(Ui.text(this, "用户名：" + account.username(), 16, Ui.TEXT, true));
            long t = account.lastSyncTime();
            box.addView(Ui.text(this, t == 0 ? "还没同步过" : "上次同步：" + android.text.format.DateFormat.format(
                    "M月d日 HH:mm", t), 12.5f, Ui.SUB, false), Ui.matchWrap(this, 4));
            box.addView(Ui.text(this, "同步内容：学习进度、考试分数、错题、打卡、问答笔记。API Key 不上传。", 12,
                    Ui.HINT, false), Ui.matchWrap(this, 8));
            builder.setNegativeButton("退出登录", (d, w) -> new AlertDialog.Builder(this)
                    .setMessage("退出后本机数据保留，不再同步。确定退出？")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("退出", (d2, w2) -> {
                        account.logout();
                        render(true);
                    }).show());
            builder.setPositiveButton("立即同步", (d, w) -> {
                Toast.makeText(this, "正在同步", Toast.LENGTH_SHORT).show();
                account.syncAsync(true, error -> runOnUiThread(() -> {
                    Toast.makeText(this, error == null ? "同步完成" : "同步失败：" + error, Toast.LENGTH_LONG).show();
                    render(true);
                }));
            });
            builder.show();
            return;
        }
        box.addView(Ui.text(this, "登录后，问答笔记、学习进度和打卡会保存到账号，换设备登录即可继续。本机已有的数据会自动合并上去。没有邮箱绑定，密码忘了无法找回，请记好。",
                12.5f, Ui.SUB, false));
        android.widget.EditText email = new android.widget.EditText(this);
        email.setHint("用户名（字母、数字、下划线，3-20 位）");
        email.setSingleLine(true);
        email.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        box.addView(email, Ui.matchWrap(this, 10));
        android.widget.EditText password = new android.widget.EditText(this);
        password.setHint("密码（至少 6 位）");
        password.setSingleLine(true);
        password.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(password, Ui.matchWrap(this, 4));
        AlertDialog dialog = builder.setNeutralButton("取消", null)
                .setNegativeButton("注册", null)
                .setPositiveButton("登录", null)
                .create();
        dialog.setOnShowListener(d -> {
            View.OnClickListener submit = v -> {
                boolean signUp = v == dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
                String e = email.getText().toString().trim();
                String p = password.getText().toString();
                if (Account.normalize(e) == null || p.length() < 6) {
                    Toast.makeText(this, "用户名需 3-20 位字母、数字或下划线，密码至少 6 位", Toast.LENGTH_LONG).show();
                    return;
                }
                Toast.makeText(this, signUp ? "正在注册" : "正在登录", Toast.LENGTH_SHORT).show();
                new Thread(() -> {
                    String error = account.signIn(e, p, signUp);
                    String syncError = error == null ? account.sync() : null;
                    runOnUiThread(() -> {
                        if (error == null) {
                            dialog.dismiss();
                            Toast.makeText(this, syncError == null ? "登录成功，已同步" : "已登录，同步失败：" + syncError,
                                    Toast.LENGTH_LONG).show();
                            render(true);
                        } else {
                            Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                        }
                    });
                }).start();
            };
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(submit);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(submit);
        });
        dialog.show();
    }

    private View settingRow(String title, String subtitle, Runnable onClick) {
        LinearLayout row = Ui.vertical(this);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        Ui.clickable(row, Ui.CARD, 12);
        row.addView(Ui.text(this, title, 16, Ui.TEXT, false));
        row.addView(Ui.text(this, subtitle, 12, Ui.HINT, false));
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private String greeting() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String part = hour < 6 ? "夜深了" : hour < 12 ? "早上好" : hour < 18 ? "下午好" : "晚上好";
        return part + "，今天也来进步一点";
    }

    private TextView sectionTitle(String text) {
        return Ui.text(this, text, 13, Ui.SUB, true);
    }

    private View trackChips() {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = Ui.horizontal(this);
        String current = selected().id;
        for (Content.Track track : content.tracks) {
            int color = Ui.color(track.color, 0xFF4F7CFF);
            boolean on = track.id.equals(current);
            TextView chip = Ui.text(this, track.title, 14, on ? 0xFFFFFFFF : Ui.TEXT, on);
            chip.setPadding(dp(14), dp(8), dp(14), dp(8));
            if (on) {
                Ui.clickable(chip, color, 18);
            } else {
                chip.setBackground(Ui.stroke(this, Ui.CARD, Ui.LINE, 18));
                chip.setClickable(true);
            }
            chip.setOnClickListener(v -> {
                store.setSelectedTrack(track.id);
                render(false);
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.rightMargin = dp(8);
            row.addView(chip, params);
        }
        scroll.addView(row);
        return scroll;
    }

    private Content.Lesson nextLesson(Content.Track track, Set<String> done) {
        Content.Lesson last = content.lessonById.get(store.lastLesson(track.id));
        if (last != null && !done.contains(last.id)) {
            return last;
        }
        for (Content.Lesson lesson : track.lessons) {
            if (!done.contains(lesson.id)) {
                return lesson;
            }
        }
        return null;
    }

    private View hero(Content.Track track, int accent) {
        LinearLayout card = Ui.vertical(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{accent, Ui.dark(accent, 0.3f)});
        bg.setCornerRadius(dp(18));
        card.setBackground(bg);
        card.setPadding(dp(18), dp(18), dp(18), dp(16));
        card.addView(Ui.text(this, track.title, 22, 0xFFFFFFFF, true));
        card.addView(Ui.text(this, track.subtitle, 13, 0xDDFFFFFF, false), Ui.matchWrap(this, 2));
        Set<String> done = store.doneLessons();
        int finished = 0;
        for (Content.Lesson lesson : track.lessons) {
            if (done.contains(lesson.id)) {
                finished++;
            }
        }
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(Math.max(1, track.lessons.size()));
        bar.setProgress(finished);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF));
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x55FFFFFF));
        LinearLayout.LayoutParams bp = Ui.matchWrap(this, 14);
        bp.height = dp(6);
        card.addView(bar, bp);
        card.addView(Ui.text(this, "已学 " + finished + "/" + track.lessons.size() + " 课 · "
                + countQuiz(track) + " 道练习 · " + countInterview(track) + " 道面试题", 12, 0xEEFFFFFF, false),
                Ui.matchWrap(this, 8));
        LinearLayout actions = Ui.horizontal(this);
        TextView jd = Ui.button(this, "岗位要求", 0x33FFFFFF, 0xFFFFFFFF);
        jd.setTextSize(14);
        jd.setOnClickListener(v -> showJd(track));
        actions.addView(jd, Ui.weight(1));
        Content.Lesson next = nextLesson(track, done);
        TextView go = Ui.button(this, next == null ? "全部学完 · 去刷题" : (finished == 0 ? "开始学习" : "继续学习"),
                0xFFFFFFFF, Ui.dark(accent, 0.1f));
        go.setTextSize(14);
        go.setOnClickListener(v -> {
            if (next == null) {
                tab = 1;
                render(false);
            } else {
                openLesson(next);
            }
        });
        LinearLayout.LayoutParams gp = Ui.weight(1.4f);
        gp.leftMargin = dp(10);
        actions.addView(go, gp);
        card.addView(actions, Ui.matchWrap(this, 14));
        if (next != null) {
            TextView nextText = Ui.text(this, "下一课：" + next.title, 12, 0xCCFFFFFF, false);
            card.addView(nextText, Ui.matchWrap(this, 8));
        }
        return card;
    }

    private View lessonRow(Content.Lesson lesson, boolean done, boolean isNext, int accent) {
        LinearLayout row = Ui.horizontal(this);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        Ui.clickable(row, Ui.CARD, 16);
        TextView mark = Ui.text(this, done ? "✓" : String.valueOf(lesson.index + 1), 13,
                done ? 0xFFFFFFFF : accent, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(done ? Ui.round(this, accent, 16) : Ui.round(this, Ui.light(accent, 0.88f), 16));
        row.addView(mark, new LinearLayout.LayoutParams(dp(32), dp(32)));
        LinearLayout text = Ui.vertical(this);
        TextView title = Ui.text(this, lesson.title, 15, Ui.TEXT, true);
        text.addView(title);
        TextView summary = Ui.text(this, lesson.summary, 12.5f, Ui.SUB, false);
        summary.setMaxLines(2);
        summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(summary, Ui.matchWrap(this, 2));
        LinearLayout meta = Ui.horizontal(this);
        meta.addView(Ui.text(this, lesson.level + " · " + lesson.minutes + " 分钟", 11, Ui.HINT, false));
        for (int i = 0; i < Math.min(2, lesson.tags.size()); i++) {
            TextView chip = Ui.chip(this, lesson.tags.get(i), Ui.dark(accent, 0.2f), Ui.light(accent, 0.9f));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.leftMargin = dp(6);
            meta.addView(chip, cp);
        }
        int best = store.bestScore(lesson.id);
        if (best >= 0) {
            TextView score = Ui.text(this, "测验 " + best + "%", 11, best >= 80 ? Ui.GREEN : 0xFFEA580C, false);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sp.leftMargin = dp(6);
            meta.addView(score, sp);
        }
        text.addView(meta, Ui.matchWrap(this, 6));
        LinearLayout.LayoutParams tp = Ui.weight(1);
        tp.leftMargin = dp(14);
        row.addView(text, tp);
        if (isNext) {
            TextView next = Ui.chip(this, "下一课", 0xFFFFFFFF, accent);
            row.addView(next);
        }
        row.setOnClickListener(v -> openLesson(lesson));
        return row;
    }

    private void openLesson(Content.Lesson lesson) {
        startActivity(new Intent(this, LessonActivity.class).putExtra(LessonActivity.EXTRA_LESSON, lesson.id));
    }

    private void showJd(Content.Track track) {
        int accent = Ui.color(track.color, 0xFF4F7CFF);
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = Ui.vertical(this);
        body.setPadding(dp(22), dp(8), dp(22), dp(8));
        body.addView(Ui.text(this, track.intro, 14, Ui.SUB, false));
        for (Content.Jd jd : track.jd) {
            body.addView(Ui.text(this, jd.role, 16, accent, true), Ui.matchWrap(this, 16));
            for (String point : jd.points) {
                body.addView(Ui.text(this, "• " + point, 14, Ui.TEXT, false), Ui.matchWrap(this, 4));
            }
        }
        scroll.addView(body);
        new AlertDialog.Builder(this)
                .setTitle(track.title + " · 岗位要求")
                .setView(scroll)
                .setPositiveButton("知道了", null)
                .show();
    }

    // ------------------------------------------------------------------ 打卡卡片

    private View checkinCard(int accent, boolean compact) {
        LinearLayout card = Ui.card(this);
        LinearLayout top = Ui.horizontal(this);
        LinearLayout text = Ui.vertical(this);
        boolean checked = store.checkedInToday();
        text.addView(Ui.text(this, checked ? "今日已打卡 ✓" : "今日打卡", 16, checked ? Ui.GREEN : Ui.TEXT, true));
        String detail = "今天学完 " + store.todayLessons() + " 课 · 复习 " + store.todayReviews() + " 次 · 答题 "
                + store.todayAnswers() + " 道";
        text.addView(Ui.text(this, detail, 12.5f, Ui.SUB, false), Ui.matchWrap(this, 2));
        top.addView(text, Ui.weight(1));
        if (!checked) {
            boolean can = store.canCheckIn();
            TextView button = Ui.button(this, can ? "立即打卡" : "未解锁", can ? accent : 0xFFE5E7EB,
                    can ? 0xFFFFFFFF : Ui.HINT);
            button.setTextSize(14);
            button.setOnClickListener(v -> {
                if (store.canCheckIn()) {
                    store.checkIn();
                    Toast.makeText(this, "打卡成功！已连续 " + store.streak() + " 天", Toast.LENGTH_SHORT).show();
                    render(true);
                } else {
                    Toast.makeText(this, "完成一次课后考试或复习考试后可打卡",
                            Toast.LENGTH_SHORT).show();
                }
            });
            top.addView(button);
        }
        card.addView(top);
        if (!checked && !store.canCheckIn()) {
            card.addView(Ui.text(this, "完成今日推荐的考试、做一次复习考试，或答 " + Store.CHECKIN_MIN_ANSWERS + " 道题，即可打卡",
                    12, Ui.HINT, false), Ui.matchWrap(this, 6));
        }
        if (compact) {
            card.addView(weekRow(accent), Ui.matchWrap(this, 14));
        }
        return card;
    }

    /** 本周一到周日的打卡点。 */
    private View weekRow(int accent) {
        LinearLayout row = Ui.horizontal(this);
        Set<String> checkins = store.checkins();
        Calendar day = Calendar.getInstance();
        int dow = day.get(Calendar.DAY_OF_WEEK);
        int fromMonday = (dow + 5) % 7;
        day.add(Calendar.DAY_OF_MONTH, -fromMonday);
        String today = Streaks.today();
        String[] names = {"一", "二", "三", "四", "五", "六", "日"};
        for (int i = 0; i < 7; i++) {
            String date = Streaks.format(day);
            boolean on = checkins.contains(date);
            boolean isToday = date.equals(today);
            LinearLayout cell = Ui.vertical(this);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.addView(Ui.text(this, names[i], 11, isToday ? accent : Ui.HINT, isToday));
            TextView dot = Ui.text(this, on ? "✓" : String.valueOf(day.get(Calendar.DAY_OF_MONTH)), 12,
                    on ? 0xFFFFFFFF : (isToday ? accent : Ui.SUB), on || isToday);
            dot.setGravity(Gravity.CENTER);
            if (on) {
                dot.setBackground(Ui.round(this, accent, 14));
            } else if (isToday) {
                dot.setBackground(Ui.stroke(this, Ui.CARD, accent, 14));
            } else {
                dot.setBackground(Ui.round(this, 0xFFF1F3F7, 14));
            }
            LinearLayout.LayoutParams dp28 = new LinearLayout.LayoutParams(dp(28), dp(28));
            dp28.topMargin = dp(4);
            cell.addView(dot, dp28);
            row.addView(cell, Ui.weight(1));
            day.add(Calendar.DAY_OF_MONTH, 1);
        }
        return row;
    }

    // ------------------------------------------------------------------ 刷题页

    private void buildPractice(LinearLayout body) {
        Content.Track track = selected();
        int accent = accent();
        body.addView(Ui.text(this, "考试", 26, Ui.TEXT, true));
        body.addView(Ui.text(this, "学完就考，定期复习，把知识记牢", 13, Ui.SUB, false));
        body.addView(trackChips(), Ui.matchWrap(this, 14));

        LinearLayout stats = Ui.card(this);
        LinearLayout row = Ui.horizontal(this);
        int answered = store.answered();
        int rate = answered == 0 ? 0 : Math.round(store.correct() * 100f / answered);
        row.addView(stat(String.valueOf(answered), "累计答题", accent), Ui.weight(1));
        row.addView(stat(rate + "%", "正确率", accent), Ui.weight(1));
        row.addView(stat(String.valueOf(store.wrong().size()), "错题", 0xFFE5484D), Ui.weight(1));
        row.addView(stat(String.valueOf(store.mastered().size()), "已掌握面试题", Ui.GREEN), Ui.weight(1));
        stats.addView(row);
        body.addView(stats, Ui.matchWrap(this, 14));

        body.addView(sectionTitle("复习考试"), Ui.matchWrap(this, 20));
        int learned = learnedCount();
        body.addView(actionCard("复习考试 · 10 题", learned == 0 ? "学完第一课后开放"
                : "从已学的 " + learned + " 课里抽题，错题和久未复习的优先", 0xFF16A34A,
                () -> startActivity(QuizActivity.review(this, 10))), Ui.matchWrap(this, 8));
        if (learned >= 3) {
            body.addView(actionCard("综合复习 · 20 题", "覆盖更多已学内容，适合周末回顾", 0xFF0D9488,
                    () -> startActivity(QuizActivity.review(this, 20))), Ui.matchWrap(this, 8));
        }

        body.addView(sectionTitle("自由练习 · " + track.title), Ui.matchWrap(this, 20));
        body.addView(actionCard("随机 10 题", "从「" + track.title + "」全部 " + countQuiz(track) + " 道题中抽取",
                accent, () -> startActivity(QuizActivity.random(this, track.id, 10))), Ui.matchWrap(this, 8));
        body.addView(actionCard("全方向混合 20 题", "五个方向一起练，模拟综合笔试", 0xFF0EA5E9,
                () -> startActivity(QuizActivity.random(this, "", 20))), Ui.matchWrap(this, 8));
        body.addView(actionCard("错题本 (" + store.wrong().size() + ")", "答错的题自动收录，答对后移出",
                0xFFE5484D, () -> startActivity(QuizActivity.wrong(this))), Ui.matchWrap(this, 8));

        body.addView(sectionTitle("面试问答"), Ui.matchWrap(this, 20));
        body.addView(actionCard("面试卡 · " + track.title, countInterview(track) + " 道题，先自己说，再看参考答案",
                0xFF7C5CFF, () -> startActivity(InterviewActivity.track(this, track.id))), Ui.matchWrap(this, 8));
        body.addView(actionCard("高频面试题 · 全方向", "汇总所有标记为「高频」的问题", 0xFFF59E0B,
                () -> startActivity(InterviewActivity.hot(this))), Ui.matchWrap(this, 8));

        body.addView(sectionTitle("课后考试 · 按课程"), Ui.matchWrap(this, 20));
        LinearLayout list = Ui.vertical(this);
        list.setBackground(Ui.round(this, Ui.CARD, 16));
        for (Content.Lesson lesson : track.lessons) {
            LinearLayout item = Ui.horizontal(this);
            item.setPadding(dp(14), dp(12), dp(14), dp(12));
            Ui.clickable(item, Ui.CARD, 16);
            boolean done = store.isDone(lesson.id);
            item.addView(Ui.text(this, (done ? "✓ " : "") + lesson.title, 14, done ? Ui.TEXT : Ui.SUB, false),
                    Ui.weight(1));
            int best = store.bestScore(lesson.id);
            item.addView(Ui.text(this, best >= 0 ? best + "%" : lesson.quiz.size() + " 题", 12,
                    best >= 80 ? Ui.GREEN : Ui.HINT, false));
            item.setOnClickListener(v -> startActivity(QuizActivity.lesson(this, lesson.id)));
            list.addView(item);
        }
        body.addView(list, Ui.matchWrap(this, 8));
    }

    private View stat(String value, String label, int color) {
        LinearLayout box = Ui.vertical(this);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(Ui.text(this, value, 20, color, true));
        TextView l = Ui.text(this, label, 11, Ui.SUB, false);
        l.setGravity(Gravity.CENTER);
        box.addView(l);
        return box;
    }

    private View actionCard(String title, String subtitle, int color, Runnable onClick) {
        LinearLayout card = Ui.horizontal(this);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        Ui.clickable(card, Ui.CARD, 16);
        View bar = new View(this);
        bar.setBackground(Ui.round(this, color, 3));
        card.addView(bar, new LinearLayout.LayoutParams(dp(5), dp(36)));
        LinearLayout text = Ui.vertical(this);
        text.addView(Ui.text(this, title, 15, Ui.TEXT, true));
        text.addView(Ui.text(this, subtitle, 12, Ui.SUB, false), Ui.matchWrap(this, 2));
        LinearLayout.LayoutParams tp = Ui.weight(1);
        tp.leftMargin = dp(12);
        card.addView(text, tp);
        card.addView(Ui.text(this, "›", 22, Ui.HINT, false));
        card.setOnClickListener(v -> onClick.run());
        return card;
    }

    // ------------------------------------------------------------------ 我的页（账号、打卡、统计、设置）

    private void buildCheckin(LinearLayout body) {
        int accent = accent();
        body.addView(Ui.text(this, "我的", 26, Ui.TEXT, true));
        body.addView(accountCard(accent), Ui.matchWrap(this, 14));
        Set<String> checkins = store.checkins();

        LinearLayout streak = Ui.vertical(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFFF8A3D, 0xFFEF4444});
        bg.setCornerRadius(dp(18));
        streak.setBackground(bg);
        streak.setPadding(dp(18), dp(18), dp(18), dp(18));
        streak.addView(Ui.text(this, "当前连续", 13, 0xDDFFFFFF, false));
        TextView big = Ui.text(this, store.streak() + " 天", 36, 0xFFFFFFFF, true);
        streak.addView(big);
        streak.addView(Ui.text(this, "最长连续 " + Streaks.longest(checkins) + " 天 · 累计打卡 " + checkins.size() + " 天",
                13, 0xEEFFFFFF, false));
        body.addView(streak, Ui.matchWrap(this, 14));

        body.addView(checkinCard(accent, false), Ui.matchWrap(this, 12));
        body.addView(calendar(accent, checkins), Ui.matchWrap(this, 12));

        LinearLayout stats = Ui.card(this);
        stats.addView(Ui.text(this, "学习统计", 15, Ui.TEXT, true));
        LinearLayout row = Ui.horizontal(this);
        int answered = store.answered();
        int total = content.allLessons().size();
        row.addView(stat(store.doneLessons().size() + "/" + total, "已学课程", accent), Ui.weight(1));
        row.addView(stat(String.valueOf(answered), "答题", accent), Ui.weight(1));
        row.addView(stat((answered == 0 ? 0 : Math.round(store.correct() * 100f / answered)) + "%", "正确率", accent),
                Ui.weight(1));
        stats.addView(row, Ui.matchWrap(this, 12));
        for (Content.Track track : content.tracks) {
            int done = 0;
            for (Content.Lesson lesson : track.lessons) {
                if (store.isDone(lesson.id)) {
                    done++;
                }
            }
            LinearLayout line = Ui.horizontal(this);
            TextView name = Ui.text(this, track.title, 13, Ui.TEXT, false);
            line.addView(name, new LinearLayout.LayoutParams(dp(96), ViewGroup.LayoutParams.WRAP_CONTENT));
            ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(Math.max(1, track.lessons.size()));
            bar.setProgress(done);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.color(track.color, accent)));
            line.addView(bar, new LinearLayout.LayoutParams(0, dp(6), 1));
            TextView count = Ui.text(this, done + "/" + track.lessons.size(), 12, Ui.SUB, false);
            count.setGravity(Gravity.END);
            line.addView(count, new LinearLayout.LayoutParams(dp(44), ViewGroup.LayoutParams.WRAP_CONTENT));
            stats.addView(line, Ui.matchWrap(this, 10));
        }
        body.addView(stats, Ui.matchWrap(this, 12));

        body.addView(Ui.text(this, "设置", 13, Ui.SUB, true), Ui.matchWrap(this, 22));
        body.addView(settingsCard(), Ui.matchWrap(this, 8));
    }

    private View calendar(int accent, Set<String> checkins) {
        LinearLayout card = Ui.card(this);
        Calendar month = Calendar.getInstance();
        month.set(Calendar.DAY_OF_MONTH, 1);
        month.add(Calendar.MONTH, calendarOffset);
        LinearLayout header = Ui.horizontal(this);
        TextView prev = Ui.text(this, "‹", 22, Ui.SUB, false);
        prev.setPadding(dp(10), 0, dp(10), 0);
        prev.setOnClickListener(v -> {
            calendarOffset--;
            render(true);
        });
        header.addView(prev);
        TextView title = Ui.text(this, month.get(Calendar.YEAR) + " 年 " + (month.get(Calendar.MONTH) + 1) + " 月",
                15, Ui.TEXT, true);
        title.setGravity(Gravity.CENTER);
        header.addView(title, Ui.weight(1));
        TextView next = Ui.text(this, "›", 22, calendarOffset < 0 ? Ui.SUB : Ui.LINE, false);
        next.setPadding(dp(10), 0, dp(10), 0);
        next.setOnClickListener(v -> {
            if (calendarOffset < 0) {
                calendarOffset++;
                render(true);
            }
        });
        header.addView(next);
        card.addView(header);

        LinearLayout names = Ui.horizontal(this);
        for (String n : new String[]{"一", "二", "三", "四", "五", "六", "日"}) {
            TextView t = Ui.text(this, n, 11, Ui.HINT, false);
            t.setGravity(Gravity.CENTER);
            names.addView(t, Ui.weight(1));
        }
        card.addView(names, Ui.matchWrap(this, 10));

        int lead = (month.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        int days = month.getActualMaximum(Calendar.DAY_OF_MONTH);
        String today = Streaks.today();
        Calendar cursor = (Calendar) month.clone();
        int cell = 0;
        LinearLayout week = null;
        int total = ((lead + days + 6) / 7) * 7;
        for (int i = 0; i < total; i++) {
            if (cell % 7 == 0) {
                week = Ui.horizontal(this);
                card.addView(week, Ui.matchWrap(this, 6));
            }
            FrameLayout slot = new FrameLayout(this);
            int day = i - lead + 1;
            if (day >= 1 && day <= days) {
                cursor.set(Calendar.DAY_OF_MONTH, day);
                String date = Streaks.format(cursor);
                boolean on = checkins.contains(date);
                boolean active = store.lessonsOn(date) > 0 || store.answersOn(date) > 0;
                boolean isToday = date.equals(today);
                TextView t = Ui.text(this, String.valueOf(day), 13, on ? 0xFFFFFFFF : (isToday ? accent : Ui.TEXT),
                        on || isToday);
                t.setGravity(Gravity.CENTER);
                if (on) {
                    t.setBackground(Ui.round(this, accent, 16));
                } else if (isToday) {
                    t.setBackground(Ui.stroke(this, Ui.CARD, accent, 16));
                } else if (active) {
                    t.setBackground(Ui.round(this, Ui.light(accent, 0.85f), 16));
                }
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER);
                slot.addView(t, lp);
            }
            week.addView(slot, new LinearLayout.LayoutParams(0, dp(36), 1));
            cell++;
        }
        LinearLayout legend = Ui.horizontal(this);
        legend.setGravity(Gravity.CENTER);
        legend.addView(legendDot(accent, "已打卡"));
        legend.addView(legendDot(Ui.light(accent, 0.85f), "有学习未打卡"));
        card.addView(legend, Ui.matchWrap(this, 10));
        return card;
    }

    private View legendDot(int color, String label) {
        LinearLayout row = Ui.horizontal(this);
        View dot = new View(this);
        dot.setBackground(Ui.round(this, color, 5));
        row.addView(dot, new LinearLayout.LayoutParams(dp(10), dp(10)));
        TextView t = Ui.text(this, label, 11, Ui.SUB, false);
        t.setPadding(dp(4), 0, dp(14), 0);
        row.addView(t);
        return row;
    }
}
