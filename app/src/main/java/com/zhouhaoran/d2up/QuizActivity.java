package com.zhouhaoran.d2up;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** 选择题练习：单课测验 / 随机抽题 / 错题本。 */
public final class QuizActivity extends BaseActivity {
    private static final String MODE = "mode";
    private static final String LESSON = "lesson";
    private static final String TRACK = "track";
    private static final String COUNT = "count";

    static Intent lesson(Context context, String lessonId) {
        return new Intent(context, QuizActivity.class).putExtra(MODE, "lesson").putExtra(LESSON, lessonId);
    }

    static Intent random(Context context, String trackId, int count) {
        return new Intent(context, QuizActivity.class).putExtra(MODE, "random").putExtra(TRACK, trackId)
                .putExtra(COUNT, count);
    }

    static Intent review(Context context, int count) {
        return new Intent(context, QuizActivity.class).putExtra(MODE, "review").putExtra(COUNT, count);
    }

    static Intent wrong(Context context) {
        return new Intent(context, QuizActivity.class).putExtra(MODE, "wrong");
    }

    private final List<String> refs = new ArrayList<>();
    private final List<String> missed = new ArrayList<>();
    private String mode;
    private String title;
    private int position;
    private int correctCount;
    private LinearLayout body;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mode = getIntent().getStringExtra(MODE);
        if (mode == null) {
            mode = "random";
        }
        buildRefs();
        LinearLayout root = Ui.vertical(this);
        root.setBackgroundColor(Ui.BG);
        root.setFitsSystemWindows(true);
        root.addView(topBar(title, refs.isEmpty() ? "" : refs.size() + " 道题"));
        scroll = new ScrollView(this);
        body = Ui.vertical(this);
        body.setPadding(dp(16), dp(4), dp(16), dp(32));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        if (refs.isEmpty()) {
            String emptyTitle = "wrong".equals(mode) ? "错题本是空的" : "review".equals(mode) ? "还没有学完的课" : "暂无题目";
            String emptyHint = "wrong".equals(mode) ? "答错的题会自动收录到这里"
                    : "review".equals(mode) ? "先学完一课并通过课后考试，再来复习" : "换个方向试试";
            body.addView(emptyState(emptyTitle, emptyHint));
            return;
        }
        showQuestion();
    }

    private void buildRefs() {
        refs.clear();
        if ("lesson".equals(mode)) {
            Content.Lesson lesson = content.lessonById.get(getIntent().getStringExtra(LESSON));
            title = lesson == null ? "课后考试" : "课后考试 · " + lesson.title;
            if (lesson != null) {
                for (int i = 0; i < lesson.quiz.size(); i++) {
                    refs.add(Content.ref(lesson, i));
                }
            }
        } else if ("review".equals(mode)) {
            title = "复习考试";
            List<Content.Lesson> learned = new ArrayList<>();
            java.util.Set<String> done = store.doneLessons();
            for (Content.Lesson lesson : content.allLessons()) {
                if (done.contains(lesson.id)) {
                    learned.add(lesson);
                }
            }
            refs.addAll(Planner.reviewRefs(learned, store.wrong(), store::lastSeenDay,
                    getIntent().getIntExtra(COUNT, 10), new Random()));
        } else if ("wrong".equals(mode)) {
            title = "错题本";
            for (String ref : store.wrong()) {
                Content.Lesson lesson = content.lessonByRef(ref);
                int index = Content.refIndex(ref);
                if (lesson != null && index >= 0 && index < lesson.quiz.size()) {
                    refs.add(ref);
                } else {
                    store.removeWrong(ref);
                }
            }
            Collections.shuffle(refs, new Random());
        } else {
            String trackId = getIntent().getStringExtra(TRACK);
            Content.Track only = trackId == null || trackId.isEmpty() ? null : content.trackById.get(trackId);
            title = only == null ? "全方向混合练习" : only.title + " · 随机练习";
            for (Content.Lesson lesson : only == null ? content.allLessons() : only.lessons) {
                for (int i = 0; i < lesson.quiz.size(); i++) {
                    refs.add(Content.ref(lesson, i));
                }
            }
            Collections.shuffle(refs, new Random());
            int count = getIntent().getIntExtra(COUNT, 10);
            while (refs.size() > count) {
                refs.remove(refs.size() - 1);
            }
        }
    }

    private void showQuestion() {
        body.removeAllViews();
        scroll.scrollTo(0, 0);
        String ref = refs.get(position);
        Content.Lesson lesson = content.lessonByRef(ref);
        Content.Quiz quiz = lesson.quiz.get(Content.refIndex(ref));
        int accent = Ui.color(lesson.track.color, 0xFF4F7CFF);

        LinearLayout progressRow = Ui.horizontal(this);
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(refs.size());
        bar.setProgress(position + 1);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        progressRow.addView(bar, new LinearLayout.LayoutParams(0, dp(6), 1));
        TextView counter = Ui.text(this, (position + 1) + " / " + refs.size(), 12, Ui.SUB, true);
        counter.setPadding(dp(10), 0, 0, 0);
        progressRow.addView(counter);
        body.addView(progressRow, Ui.matchWrap(this, 6));

        TextView source = Ui.chip(this, lesson.track.title + " · " + lesson.title, Ui.dark(accent, 0.2f),
                Ui.light(accent, 0.88f));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = dp(18);
        body.addView(source, sp);
        body.addView(Ui.text(this, Ui.rich(quiz.q, accent), 18, Ui.TEXT, true), Ui.matchWrap(this, 12));

        List<TextView> options = new ArrayList<>();
        LinearLayout explainBox = Ui.vertical(this);
        TextView next = Ui.button(this, position + 1 < refs.size() ? "下一题" : "查看结果", accent, 0xFFFFFFFF);
        next.setVisibility(View.GONE);
        for (int i = 0; i < quiz.options.size(); i++) {
            final int choice = i;
            TextView option = Ui.text(this, Ui.rich((char) ('A' + i) + ".  " + quiz.options.get(i), accent), 15,
                    Ui.TEXT, false);
            option.setPadding(dp(16), dp(14), dp(16), dp(14));
            option.setBackground(Ui.stroke(this, Ui.CARD, Ui.LINE, 12));
            option.setClickable(true);
            option.setOnClickListener(v -> {
                if (next.getVisibility() == View.VISIBLE) {
                    return;
                }
                boolean right = choice == quiz.answer;
                store.recordAnswer(ref, right);
                if (right) {
                    correctCount++;
                } else {
                    missed.add(ref);
                }
                for (int j = 0; j < options.size(); j++) {
                    TextView o = options.get(j);
                    if (j == quiz.answer) {
                        o.setBackground(Ui.stroke(this, 0xFFEAF8EF, Ui.GREEN, 12));
                    } else if (j == choice) {
                        o.setBackground(Ui.stroke(this, 0xFFFDECEC, Ui.RED, 12));
                    }
                }
                explainBox.setVisibility(View.VISIBLE);
                TextView verdict = (TextView) explainBox.getChildAt(0);
                verdict.setText(right ? "✓ 回答正确" : "✗ 正确答案是 " + (char) ('A' + quiz.answer));
                verdict.setTextColor(right ? Ui.GREEN : Ui.RED);
                next.setVisibility(View.VISIBLE);
                scroll.post(() -> scroll.smoothScrollTo(0, body.getBottom()));
            });
            options.add(option);
            body.addView(option, Ui.matchWrap(this, 10));
        }

        explainBox.setBackground(Ui.round(this, 0xFFF1F3F8, 12));
        explainBox.setPadding(dp(14), dp(12), dp(14), dp(12));
        explainBox.addView(Ui.text(this, "", 14, Ui.GREEN, true));
        explainBox.addView(Ui.text(this, Ui.rich(quiz.explain, accent), 14, 0xFF3E4452, false), Ui.matchWrap(this, 4));
        explainBox.setVisibility(View.GONE);
        body.addView(explainBox, Ui.matchWrap(this, 16));

        next.setOnClickListener(v -> {
            position++;
            if (position < refs.size()) {
                showQuestion();
            } else {
                showResult();
            }
        });
        body.addView(next, Ui.matchWrap(this, 16));
    }

    private void showResult() {
        body.removeAllViews();
        scroll.scrollTo(0, 0);
        int percent = Math.round(correctCount * 100f / refs.size());
        Content.Lesson examLesson = "lesson".equals(mode)
                ? content.lessonById.get(getIntent().getStringExtra(LESSON)) : null;
        boolean firstFinish = false;
        if (examLesson != null) {
            firstFinish = !store.isDone(examLesson.id);
            store.recordQuizScore(examLesson.id, percent);
            store.markDone(examLesson.id);
            new Account(this).syncAsync(true, null);
        } else if ("review".equals(mode)) {
            store.recordReview();
            new Account(this).syncAsync(true, null);
        }
        int color = percent >= 80 ? Ui.GREEN : percent >= 60 ? 0xFFF59E0B : Ui.RED;
        LinearLayout card = Ui.card(this);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(Ui.text(this, percent + "%", 48, color, true));
        card.addView(Ui.text(this, "答对 " + correctCount + " / " + refs.size(), 15, Ui.TEXT, false));
        String comment = percent == 100 ? "全对，太强了！" : percent >= 80 ? "掌握得不错" : percent >= 60
                ? "还差一点，回看错题" : "建议回到课程再学一遍";
        card.addView(Ui.text(this, comment, 13, Ui.SUB, false), Ui.matchWrap(this, 6));
        if (!store.checkedInToday() && store.canCheckIn()) {
            card.addView(Ui.text(this, "今日打卡已解锁，回首页打卡吧", 13, 0xFFEA580C, true), Ui.matchWrap(this, 10));
        }
        if (firstFinish) {
            card.addView(Ui.text(this, "本课已完成，已计入学习进度", 13, Ui.GREEN, true), Ui.matchWrap(this, 6));
        }
        body.addView(card, Ui.matchWrap(this, 24));

        if (examLesson != null && !examLesson.keypoints.isEmpty()) {
            int accent = Ui.color(examLesson.track.color, 0xFF4F7CFF);
            body.addView(keypointsCard(examLesson.keypoints, accent), Ui.matchWrap(this, 12));
        }
        if (examLesson != null && percent < 60) {
            TextView reread = Ui.button(this, "回看课程，再考一次", 0xFFFFEDD5, 0xFFC2410C);
            reread.setOnClickListener(v -> {
                startActivity(new Intent(this, LessonActivity.class)
                        .putExtra(LessonActivity.EXTRA_LESSON, examLesson.id));
                finish();
            });
            body.addView(reread, Ui.matchWrap(this, 12));
        }

        if (!missed.isEmpty()) {
            body.addView(Ui.text(this, "本次错题（已加入错题本）", 13, Ui.SUB, true), Ui.matchWrap(this, 20));
            for (String ref : missed) {
                Content.Lesson lesson = content.lessonByRef(ref);
                Content.Quiz quiz = lesson.quiz.get(Content.refIndex(ref));
                LinearLayout item = Ui.card(this);
                item.addView(Ui.text(this, quiz.q, 14, Ui.TEXT, true));
                item.addView(Ui.text(this, "答案：" + quiz.options.get(quiz.answer), 13, Ui.GREEN, false),
                        Ui.matchWrap(this, 6));
                item.addView(Ui.text(this, quiz.explain, 12.5f, Ui.SUB, false), Ui.matchWrap(this, 4));
                body.addView(item, Ui.matchWrap(this, 8));
            }
        }

        TextView again = Ui.button(this, "review".equals(mode) ? "再抽一组" : "再考一次", Ui.color("#4F7CFF", 0), 0xFFFFFFFF);
        again.setOnClickListener(v -> {
            position = 0;
            correctCount = 0;
            missed.clear();
            buildRefs();
            if (refs.isEmpty()) {
                finish();
            } else {
                showQuestion();
            }
        });
        body.addView(again, Ui.matchWrap(this, 24));
        TextView back = Ui.button(this, "返回", 0xFFE9ECF2, Ui.TEXT);
        back.setOnClickListener(v -> finish());
        body.addView(back, Ui.matchWrap(this, 10));
    }

    /** 本课要点卡片，课程页和考试结果页共用。 */
    View keypointsCard(List<String> keypoints, int accent) {
        return keypoints(this, keypoints, accent);
    }

    static View keypoints(Context context, List<String> keypoints, int accent) {
        LinearLayout box = Ui.vertical(context);
        box.setBackground(Ui.round(context, Ui.light(accent, 0.9f), 14));
        int pad = Ui.dp(context, 14);
        box.setPadding(pad, pad, pad, pad);
        box.addView(Ui.text(context, "本课要点", 14, Ui.dark(accent, 0.3f), true));
        for (int i = 0; i < keypoints.size(); i++) {
            TextView item = Ui.text(context, Ui.rich((i + 1) + ". " + keypoints.get(i), accent), 14,
                    0xFF2B3040, false);
            box.addView(item, Ui.matchWrap(context, 6));
        }
        return box;
    }
}
