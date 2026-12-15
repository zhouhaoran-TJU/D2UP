package com.zhouhaoran.d2up;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 单课学习页：图文内容 + 完成标记 + 测验 / 面试入口。 */
public final class LessonActivity extends BaseActivity {
    static final String EXTRA_LESSON = "lesson";
    private Content.Lesson lesson;
    private int accent;
    private TextView doneButton;
    private TextView quizEntry;
    private LinearLayout askBox;
    private LinearLayout blocksBox;
    private int noteCount = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        lesson = content.lessonById.get(getIntent().getStringExtra(EXTRA_LESSON));
        if (lesson == null) {
            finish();
            return;
        }
        accent = Ui.color(lesson.track.color, 0xFF4F7CFF);
        store.setLastLesson(lesson.track.id, lesson.id);
        LinearLayout body = scrollScreen(lesson.track.title, lesson.chapter.title);

        LinearLayout tags = Ui.horizontal(this);
        tags.addView(Ui.chip(this, "第 " + (lesson.index + 1) + " 课", 0xFFFFFFFF, accent));
        for (String tag : lesson.tags) {
            TextView chip = Ui.chip(this, tag, Ui.dark(accent, 0.2f), Ui.light(accent, 0.88f));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.leftMargin = dp(6);
            tags.addView(chip, p);
        }
        body.addView(tags, Ui.matchWrap(this, 8));
        body.addView(Ui.text(this, lesson.title, 24, Ui.TEXT, true), Ui.matchWrap(this, 10));
        body.addView(Ui.text(this, lesson.level + " · 约 " + lesson.minutes + " 分钟 · " + lesson.quiz.size()
                + " 道练习 · " + lesson.interview.size() + " 道面试题", 12, Ui.HINT, false), Ui.matchWrap(this, 4));
        TextView summary = Ui.text(this, lesson.summary, 14, Ui.dark(accent, 0.3f), false);
        summary.setBackground(Ui.round(this, Ui.light(accent, 0.9f), 12));
        summary.setPadding(dp(14), dp(10), dp(14), dp(10));
        body.addView(summary, Ui.matchWrap(this, 12));

        if (!lesson.keypoints.isEmpty()) {
            TextView preview = Ui.text(this, "本课你将学到：" + android.text.TextUtils.join("；", lesson.keypoints), 12.5f, Ui.SUB, false);
            preview.setMaxLines(3);
            preview.setEllipsize(android.text.TextUtils.TruncateAt.END);
            body.addView(preview, Ui.matchWrap(this, 8));
        }

        TextView quoteHint = Ui.text(this, "💡 长按任意段落、公式或图，选取原文提问；提过问的原文会加下划线，点开看笔记",
                12, Ui.HINT, false);
        body.addView(quoteHint, Ui.matchWrap(this, 6));
        blocksBox = Ui.vertical(this);
        body.addView(blocksBox, Ui.matchWrap(this, 0));
        renderBlocks();

        if (!lesson.keypoints.isEmpty()) {
            body.addView(QuizActivity.keypoints(this, lesson.keypoints, accent), Ui.matchWrap(this, 28));
        }

        quizEntry = Ui.text(this, "", 12.5f, Ui.SUB, false);
        quizEntry.setGravity(Gravity.CENTER);
        body.addView(quizEntry, Ui.matchWrap(this, 20));
        doneButton = Ui.button(this, "", accent, 0xFFFFFFFF);
        doneButton.setOnClickListener(v -> startActivity(QuizActivity.lesson(this, lesson.id)));
        body.addView(doneButton, Ui.matchWrap(this, 8));

        TextView iv = entry("面试问答练习", lesson.interview.size() + " 道开放题，练习口述表达", 0xFF7C5CFF,
                () -> startActivity(InterviewActivity.lesson(this, lesson.id)));
        body.addView(iv, Ui.matchWrap(this, 10));

        askBox = Ui.card(this);
        body.addView(askBox, Ui.matchWrap(this, 10));

        LinearLayout nav = Ui.horizontal(this);
        Content.Lesson prev = lesson.index > 0 ? lesson.track.lessons.get(lesson.index - 1) : null;
        Content.Lesson next = lesson.index + 1 < lesson.track.lessons.size()
                ? lesson.track.lessons.get(lesson.index + 1) : null;
        nav.addView(navButton(prev, "‹ 上一课"), Ui.weight(1));
        LinearLayout.LayoutParams np = Ui.weight(1);
        np.leftMargin = dp(10);
        nav.addView(navButton(next, "下一课 ›"), np);
        body.addView(nav, Ui.matchWrap(this, 12));
        body.setPadding(body.getPaddingLeft(), body.getPaddingTop(), body.getPaddingRight(), dp(88));

        TextView fab = Ui.text(this, "💬 提问", 15, 0xFFFFFFFF, true);
        fab.setGravity(Gravity.CENTER);
        fab.setPadding(dp(18), dp(12), dp(18), dp(12));
        Ui.clickable(fab, accent, 24);
        fab.setElevation(dp(6));
        fab.setOnClickListener(v -> startActivity(AskActivity.open(this, lesson.id)));
        android.widget.FrameLayout.LayoutParams fp = new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
        fp.setMargins(0, 0, dp(18), dp(28));
        ((ViewGroup) findViewById(android.R.id.content)).addView(fab, fp);
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (lesson != null) {
            refresh();
        }
    }

    /** 重新渲染正文，带上最新的笔记下划线。 */
    private void renderBlocks() {
        java.util.List<Ask.Item> items = new Ask(this).history(lesson.id);
        noteCount = items.size();
        blocksBox.removeAllViews();
        new BlockRenderer(this, accent)
                .quote(this::pickQuote)
                .notes(items, this::openNote)
                .renderAll(blocksBox, lesson.blocks);
    }

    /** 长按内容块：弹出原文，可选中一部分或整段引用提问。 */
    private void pickQuote(int blockIndex, org.json.JSONObject block) {
        String full = Ask.blockText(block);
        if (full.isEmpty()) {
            return;
        }
        TextView text = Ui.text(this, full, 15, Ui.TEXT, false);
        text.setTextIsSelectable(true);
        text.setPadding(dp(22), dp(8), dp(22), dp(8));
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        LinearLayout box = Ui.vertical(this);
        box.addView(Ui.text(this, "拖动选中想问的部分；不选则引用整段", 12, Ui.HINT, false));
        box.addView(text, Ui.matchWrap(this, 6));
        box.setPadding(dp(4), 0, dp(4), 0);
        scroll.addView(box);
        new android.app.AlertDialog.Builder(this)
                .setTitle("引用原文提问")
                .setView(scroll)
                .setNegativeButton("取消", null)
                .setPositiveButton("提问", (d, w) -> {
                    int s = Math.max(0, Math.min(text.getSelectionStart(), text.getSelectionEnd()));
                    int e = Math.max(text.getSelectionStart(), text.getSelectionEnd());
                    String quote = e > s ? full.substring(s, e).trim() : full;
                    if (quote.length() > 300) {
                        quote = quote.substring(0, 300);
                    }
                    startActivity(AskActivity.open(this, lesson.id).putExtra("quote", quote).putExtra("block", blockIndex));
                })
                .show();
    }

    /** 点下划线：查看这段原文关联的问答笔记。 */
    private void openNote(int blockIndex, String quote) {
        java.util.List<Ask.Item> items = new Ask(this).history(lesson.id);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        LinearLayout box = Ui.vertical(this);
        box.setPadding(dp(22), dp(4), dp(22), dp(8));
        TextView ref = Ui.text(this, "「" + Ask.shortQuote(quote) + "」", 13, Ui.SUB, false);
        ref.setBackground(Ui.round(this, Ui.light(accent, 0.9f), 8));
        ref.setPadding(dp(10), dp(6), dp(10), dp(6));
        box.addView(ref);
        for (Ask.Item item : items) {
            if (item.block != blockIndex || !item.quote.equals(quote)) {
                continue;
            }
            box.addView(Ui.text(this, "Q：" + item.q, 14.5f, Ui.TEXT, true), Ui.matchWrap(this, 14));
            for (String line : item.a.split("\n")) {
                if (!line.trim().isEmpty()) {
                    box.addView(Ui.text(this, Ui.rich(line.replaceFirst("^#+\\s*", ""), accent), 14, 0xFF2B3040, false),
                            Ui.matchWrap(this, 4));
                }
            }
            box.addView(Ui.text(this, android.text.format.DateFormat.format("M月d日 HH:mm", item.time), 11, Ui.HINT,
                    false), Ui.matchWrap(this, 4));
        }
        scroll.addView(box);
        new android.app.AlertDialog.Builder(this)
                .setTitle("📝 笔记")
                .setView(scroll)
                .setNegativeButton("关闭", null)
                .setPositiveButton("继续追问", (d, w) -> startActivity(AskActivity.open(this, lesson.id)
                        .putExtra("quote", quote).putExtra("block", blockIndex)))
                .show();
    }

    private void refreshAsk() {
        askBox.removeAllViews();
        java.util.List<Ask.Item> items = new Ask(this).history(lesson.id);
        LinearLayout head = Ui.horizontal(this);
        head.addView(Ui.text(this, "我的提问（" + items.size() + "）", 15, Ui.TEXT, true), Ui.weight(1));
        head.addView(Ui.text(this, items.isEmpty() ? "去提问 ›" : "全部 ›", 13, accent, false));
        askBox.addView(head);
        if (items.isEmpty()) {
            askBox.addView(Ui.text(this, "学习中有疑惑，点右下角「提问」，AI 会结合本课内容回答，问答会留在这节课里。",
                    12.5f, Ui.SUB, false), Ui.matchWrap(this, 6));
        }
        for (int i = Math.max(0, items.size() - 3); i < items.size(); i++) {
            Ask.Item item = items.get(i);
            TextView q = Ui.text(this, "Q：" + item.q, 13.5f, Ui.TEXT, true);
            q.setMaxLines(2);
            q.setEllipsize(android.text.TextUtils.TruncateAt.END);
            askBox.addView(q, Ui.matchWrap(this, 10));
            TextView a = Ui.text(this, Ui.rich(item.a.replace("\n", " "), accent), 12.5f, Ui.SUB, false);
            a.setMaxLines(2);
            a.setEllipsize(android.text.TextUtils.TruncateAt.END);
            askBox.addView(a, Ui.matchWrap(this, 2));
        }
        Ui.clickable(askBox, Ui.CARD, 16);
        askBox.setOnClickListener(v -> startActivity(AskActivity.open(this, lesson.id)));
    }

    private void refresh() {
        refreshAsk();
        if (noteCount >= 0 && noteCount != new Ask(this).history(lesson.id).size()) {
            renderBlocks();
        }
        boolean done = store.isDone(lesson.id);
        int best = store.bestScore(lesson.id);
        doneButton.setText(done ? "重新考试（" + lesson.quiz.size() + " 题）" : "学完了，开始课后考试");
        Ui.clickable(doneButton, done ? Ui.light(accent, 0.85f) : accent, 12);
        doneButton.setTextColor(done ? Ui.dark(accent, 0.2f) : 0xFFFFFFFF);
        quizEntry.setText(done ? "✓ 已完成本课 · 考试最佳 " + Math.max(best, 0) + "%"
                : "考完 " + lesson.quiz.size() + " 道题即完成本课，题目都来自上面的内容");
        quizEntry.setTextColor(done ? Ui.GREEN : Ui.SUB);
    }

    private CharSequence entryText(String title, String subtitle) {
        android.text.SpannableStringBuilder s = new android.text.SpannableStringBuilder(title + "\n" + subtitle);
        s.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, title.length(), 0);
        s.setSpan(new android.text.style.RelativeSizeSpan(0.8f), title.length() + 1, s.length(), 0);
        s.setSpan(new android.text.style.ForegroundColorSpan(Ui.SUB), title.length() + 1, s.length(), 0);
        return s;
    }

    private TextView entry(String title, String subtitle, int color, Runnable onClick) {
        TextView view = Ui.text(this, entryText(title, subtitle), 15, color, false);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(12), dp(14), dp(12), dp(14));
        Ui.clickable(view, Ui.CARD, 14);
        view.setOnClickListener(v -> onClick.run());
        return view;
    }

    private View navButton(Content.Lesson target, String label) {
        TextView view = Ui.text(this, target == null ? label : label + "\n" + target.title, 13,
                target == null ? Ui.LINE : Ui.SUB, false);
        view.setGravity(Gravity.CENTER);
        view.setMaxLines(2);
        view.setEllipsize(android.text.TextUtils.TruncateAt.END);
        view.setPadding(dp(10), dp(10), dp(10), dp(10));
        if (target != null) {
            Ui.clickable(view, 0xFFECEEF3, 12);
            view.setOnClickListener(v -> {
                startActivity(new Intent(this, LessonActivity.class).putExtra(EXTRA_LESSON, target.id));
                finish();
            });
        } else {
            view.setBackground(Ui.round(this, 0xFFF0F1F5, 12));
        }
        return view;
    }
}
