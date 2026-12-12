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
            body.addView(emptyState("wrong".equals(mode) ? "错题本是空的" : "暂无题目",
                    "wrong".equals(mode) ? "答错的题会自动收录到这里" : "换个方向试试"));
            return;
        }
        showQuestion();
    }

    private void buildRefs() {
        refs.clear();
        if ("lesson".equals(mode)) {
            Content.Lesson lesson = content.lessonById.get(getIntent().getStringExtra(LESSON));
            title = lesson == null ? "课后测验" : lesson.title;
            if (lesson != null) {
                for (int i = 0; i < lesson.quiz.size(); i++) {
                    refs.add(Content.ref(lesson, i));
                }
            }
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
        if ("lesson".equals(mode)) {
            store.recordQuizScore(getIntent().getStringExtra(LESSON), percent);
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
        body.addView(card, Ui.matchWrap(this, 24));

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

        TextView again = Ui.button(this, "再练一次", Ui.color("#4F7CFF", 0), 0xFFFFFFFF);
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
}
