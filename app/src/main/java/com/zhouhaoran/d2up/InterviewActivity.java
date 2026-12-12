package com.zhouhaoran.d2up;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** 面试问答卡片：先想，再看参考答案，标记是否掌握。 */
public final class InterviewActivity extends BaseActivity {
    private static final String MODE = "mode";
    private static final String KEY = "key";

    static Intent lesson(Context context, String lessonId) {
        return new Intent(context, InterviewActivity.class).putExtra(MODE, "lesson").putExtra(KEY, lessonId);
    }

    static Intent track(Context context, String trackId) {
        return new Intent(context, InterviewActivity.class).putExtra(MODE, "track").putExtra(KEY, trackId);
    }

    static Intent hot(Context context) {
        return new Intent(context, InterviewActivity.class).putExtra(MODE, "hot");
    }

    private final List<String> refs = new ArrayList<>();
    private int position;
    private boolean revealed;
    private LinearLayout body;
    private ScrollView scroll;
    private LinearLayout bottom;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String mode = getIntent().getStringExtra(MODE);
        String key = getIntent().getStringExtra(KEY);
        String title;
        if ("lesson".equals(mode)) {
            Content.Lesson lesson = content.lessonById.get(key);
            title = lesson == null ? "面试问答" : lesson.title;
            if (lesson != null) {
                addAll(lesson, false);
            }
        } else if ("track".equals(mode)) {
            Content.Track track = content.trackById.get(key);
            title = track == null ? "面试问答" : track.title + " · 面试卡";
            if (track != null) {
                for (Content.Lesson lesson : track.lessons) {
                    addAll(lesson, false);
                }
            }
        } else {
            title = "高频面试题";
            for (Content.Lesson lesson : content.allLessons()) {
                addAll(lesson, true);
            }
        }
        LinearLayout root = Ui.vertical(this);
        root.setBackgroundColor(Ui.BG);
        root.setFitsSystemWindows(true);
        root.addView(topBar(title, refs.size() + " 道题"));
        scroll = new ScrollView(this);
        body = Ui.vertical(this);
        body.setPadding(dp(16), dp(4), dp(16), dp(24));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        bottom = Ui.horizontal(this);
        bottom.setPadding(dp(16), dp(10), dp(16), dp(12));
        bottom.setBackgroundColor(Ui.CARD);
        root.addView(bottom);
        setContentView(root);
        if (refs.isEmpty()) {
            body.addView(emptyState("暂无面试题", "换个方向试试"));
            bottom.setVisibility(View.GONE);
            return;
        }
        // 从第一道未掌握的题开始
        Set<String> mastered = store.mastered();
        for (int i = 0; i < refs.size(); i++) {
            if (!mastered.contains(refs.get(i))) {
                position = i;
                break;
            }
        }
        show();
    }

    private void addAll(Content.Lesson lesson, boolean hotOnly) {
        for (int i = 0; i < lesson.interview.size(); i++) {
            if (!hotOnly || "高频".equals(lesson.interview.get(i).level)) {
                refs.add(Content.ref(lesson, i));
            }
        }
    }

    private void show() {
        body.removeAllViews();
        scroll.scrollTo(0, 0);
        String ref = refs.get(position);
        Content.Lesson lesson = content.lessonByRef(ref);
        Content.Interview iv = lesson.interview.get(Content.refIndex(ref));
        int accent = Ui.color(lesson.track.color, 0xFF4F7CFF);
        boolean mastered = store.mastered().contains(ref);

        LinearLayout meta = Ui.horizontal(this);
        meta.addView(Ui.text(this, (position + 1) + " / " + refs.size() + "   已掌握 " + countMastered(), 12,
                Ui.SUB, true), Ui.weight(1));
        int levelColor = "高频".equals(iv.level) ? 0xFFEA580C : "进阶".equals(iv.level) ? 0xFF7C5CFF : 0xFF0EA5E9;
        meta.addView(Ui.chip(this, iv.level, 0xFFFFFFFF, levelColor));
        body.addView(meta, Ui.matchWrap(this, 8));

        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, lesson.track.title + " · " + lesson.title, 12, accent, false));
        card.addView(Ui.text(this, Ui.rich(iv.q, accent), 19, Ui.TEXT, true), Ui.matchWrap(this, 10));
        if (!revealed) {
            TextView hint = Ui.text(this, "先试着用 1 分钟口述你的答案，再看参考", 13, Ui.HINT, false);
            card.addView(hint, Ui.matchWrap(this, 16));
            TextView reveal = Ui.button(this, "显示参考答案", Ui.light(accent, 0.86f), Ui.dark(accent, 0.25f));
            reveal.setOnClickListener(v -> {
                revealed = true;
                show();
            });
            card.addView(reveal, Ui.matchWrap(this, 16));
        } else {
            card.addView(Ui.divider(this), Ui.matchWrap(this, 16));
            card.addView(Ui.text(this, "参考答案", 12, Ui.SUB, true), Ui.matchWrap(this, 12));
            for (String line : iv.a.split("\n")) {
                if (line.trim().isEmpty()) {
                    continue;
                }
                TextView t = Ui.text(this, Ui.rich(line.trim(), accent), 15, 0xFF2B3040, false);
                card.addView(t, Ui.matchWrap(this, 6));
            }
        }
        body.addView(card, Ui.matchWrap(this, 10));

        bottom.removeAllViews();
        TextView prev = Ui.button(this, "‹", 0xFFECEEF3, position > 0 ? Ui.TEXT : Ui.LINE);
        prev.setOnClickListener(v -> move(-1));
        bottom.addView(prev, new LinearLayout.LayoutParams(dp(56), ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView master = Ui.button(this, mastered ? "✓ 已掌握" : "标记掌握", mastered ? Ui.light(Ui.GREEN, 0.82f)
                : 0xFFECEEF3, mastered ? 0xFF15803D : Ui.TEXT);
        master.setOnClickListener(v -> {
            store.setMastered(ref, !mastered);
            if (!mastered && position + 1 < refs.size()) {
                move(1);
            } else {
                show();
            }
        });
        LinearLayout.LayoutParams mp = Ui.weight(1);
        mp.leftMargin = dp(10);
        bottom.addView(master, mp);
        TextView next = Ui.button(this, position + 1 < refs.size() ? "下一题 ›" : "完成", accent, 0xFFFFFFFF);
        next.setOnClickListener(v -> {
            if (position + 1 < refs.size()) {
                move(1);
            } else {
                finish();
            }
        });
        LinearLayout.LayoutParams np = Ui.weight(1);
        np.leftMargin = dp(10);
        bottom.addView(next, np);
    }

    private void move(int delta) {
        int target = position + delta;
        if (target >= 0 && target < refs.size()) {
            position = target;
            revealed = false;
            show();
        }
    }

    private int countMastered() {
        Set<String> mastered = store.mastered();
        int n = 0;
        for (String ref : refs) {
            if (mastered.contains(ref)) {
                n++;
            }
        }
        return n;
    }
}
