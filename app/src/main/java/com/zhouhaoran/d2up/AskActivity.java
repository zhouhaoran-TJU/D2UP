package com.zhouhaoran.d2up;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 某一课的 AI 问答：历史记录 + 输入框。问答按课程保存。 */
public final class AskActivity extends BaseActivity {
    static final String EXTRA_LESSON = "lesson";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    static Intent open(Context context, String lessonId) {
        return new Intent(context, AskActivity.class).putExtra(EXTRA_LESSON, lessonId);
    }

    private Content.Lesson lesson;
    private Ask ask;
    private int accent;
    private LinearLayout list;
    private ScrollView scroll;
    private EditText input;
    private TextView send;
    private boolean busy;
    /** 本次提问引用的原文和块下标，发送后清空。 */
    private String quote = "";
    private int quoteBlock = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        lesson = content.lessonById.get(getIntent().getStringExtra(EXTRA_LESSON));
        if (lesson == null) {
            finish();
            return;
        }
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        ask = new Ask(this);
        accent = Ui.color(lesson.track.color, 0xFF4F7CFF);
        LinearLayout root = Ui.vertical(this);
        root.setBackgroundColor(Ui.BG);
        root.setFitsSystemWindows(true);
        LinearLayout bar = (LinearLayout) topBar("问答 · " + lesson.title, "问题和回答保存在本课，方便回顾");
        TextView settings = Ui.text(this, "⚙", 18, Ui.SUB, false);
        settings.setGravity(Gravity.CENTER);
        Ui.clickable(settings, Ui.BG, 18);
        settings.setOnClickListener(v -> Ask.showConfig(this, this::render));
        bar.addView(settings, new LinearLayout.LayoutParams(dp(40), dp(40)));
        root.addView(bar);
        scroll = new ScrollView(this);
        list = Ui.vertical(this);
        list.setPadding(dp(16), dp(4), dp(16), dp(16));
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout inputBar = Ui.horizontal(this);
        inputBar.setBackgroundColor(Ui.CARD);
        inputBar.setPadding(dp(12), dp(8), dp(12), dp(10));
        input = new EditText(this);
        input.setHint("直接问本课的某个点，例如：为什么要除以 √dₖ");
        input.setTextSize(15);
        input.setMaxLines(4);
        input.setBackground(Ui.round(this, 0xFFF1F3F7, 18));
        input.setPadding(dp(14), dp(10), dp(14), dp(10));
        inputBar.addView(input, Ui.weight(1));
        send = Ui.button(this, "发送", accent, 0xFFFFFFFF);
        send.setTextSize(14);
        send.setOnClickListener(v -> submit());
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.leftMargin = dp(8);
        inputBar.addView(send, sp);
        root.addView(inputBar);
        setContentView(root);
        String q = getIntent().getStringExtra("quote");
        if (q != null && !q.isEmpty()) {
            quote = q;
            quoteBlock = getIntent().getIntExtra("block", -1);
            fill("关于「" + Ask.shortQuote(q) + "」：");
        }
        render();
    }

    /** 把文字填进输入框并弹出键盘，方便接着写问题。 */
    private void fill(String text) {
        input.setText(text);
        input.setSelection(text.length());
        input.requestFocus();
        input.postDelayed(() -> ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                .showSoftInput(input, 0), 200);
    }

    private View contextCard() {
        LinearLayout card = Ui.vertical(this);
        card.setBackground(Ui.round(this, Ui.light(accent, 0.9f), 14));
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.addView(Ui.text(this, "📖 已加载本课全部内容（约 " + Ask.lessonText(lesson).length() + " 字）", 13,
                Ui.dark(accent, 0.3f), true));
        card.addView(Ui.text(this, "直接问课程里的某个点即可，不用再交代背景。点下面的小节快速提问：", 12, Ui.SUB, false),
                Ui.matchWrap(this, 4));
        FlowLayout chips = new FlowLayout(this, dp(6), dp(6));
        for (String h : Ask.headings(lesson)) {
            TextView chip = Ui.chip(this, h, Ui.dark(accent, 0.25f), Ui.CARD);
            chip.setTextSize(12.5f);
            chip.setPadding(dp(10), dp(5), dp(10), dp(5));
            chip.setOnClickListener(v -> fill("「" + h + "」这部分我没太懂，帮我讲清楚："));
            chips.addView(chip);
        }
        card.addView(chips, Ui.matchWrap(this, 8));
        return card;
    }

    private void render() {
        list.removeAllViews();
        list.addView(contextCard(), Ui.matchWrap(this, 6));
        if (!ask.configured()) {
            LinearLayout card = Ui.card(this);
            card.addView(Ui.text(this, "先配置大模型 API Key", 16, Ui.TEXT, true));
            card.addView(Ui.text(this, "填一个 OpenAI 兼容接口的 Key 即可，例如 DeepSeek。Key 只保存在本机。",
                    13, Ui.SUB, false), Ui.matchWrap(this, 6));
            TextView set = Ui.button(this, "去设置", accent, 0xFFFFFFFF);
            set.setOnClickListener(v -> Ask.showConfig(this, this::render));
            card.addView(set, Ui.matchWrap(this, 12));
            list.addView(card, Ui.matchWrap(this, 8));
        }
        List<Ask.Item> items = ask.history(lesson.id);
        if (items.isEmpty()) {
            TextView hint = Ui.text(this, "还没有提问。问答会一直保存在这节课里。\n在课程页长按段落，也能引用原文直接提问。",
                    13, Ui.HINT, false);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(dp(16), dp(24), dp(16), 0);
            list.addView(hint);
        }
        for (int i = 0; i < items.size(); i++) {
            list.addView(bubble(items.get(i), i), Ui.matchWrap(this, 12));
        }
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private View bubble(Ask.Item item, int index) {
        LinearLayout box = Ui.vertical(this);
        if (!item.quote.isEmpty()) {
            TextView ref = Ui.text(this, "📝 原文：" + Ask.shortQuote(item.quote), 12, Ui.SUB, false);
            ref.setBackground(Ui.round(this, Ui.light(accent, 0.9f), 8));
            ref.setPadding(dp(10), dp(4), dp(10), dp(4));
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.gravity = Gravity.END;
            rp.leftMargin = dp(48);
            rp.bottomMargin = dp(4);
            box.addView(ref, rp);
        }
        TextView q = Ui.text(this, item.q, 15, 0xFFFFFFFF, false);
        q.setBackground(Ui.round(this, accent, 14));
        q.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qp.gravity = Gravity.END;
        qp.leftMargin = dp(48);
        box.addView(q, qp);
        LinearLayout a = Ui.card(this);
        for (String line : item.a.split("\n")) {
            if (!line.trim().isEmpty()) {
                a.addView(Ui.text(this, Ui.rich(line.replaceFirst("^#+\\s*", ""), accent), 14.5f, 0xFF2B3040, false),
                        Ui.matchWrap(this, 4));
            }
        }
        TextView meta = Ui.text(this, DateFormat.format("M月d日 HH:mm", item.time) + " · 长按删除", 11, Ui.HINT, false);
        a.addView(meta, Ui.matchWrap(this, 8));
        a.setOnLongClickListener(v -> {
            new AlertDialog.Builder(this).setMessage("删除这条问答？")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("删除", (d, w) -> {
                        ask.remove(lesson.id, index);
                        render();
                    }).show();
            return true;
        });
        LinearLayout.LayoutParams ap = Ui.matchWrap(this, 6);
        ap.rightMargin = dp(24);
        box.addView(a, ap);
        return box;
    }

    private void submit() {
        String question = input.getText().toString().trim();
        if (busy || question.isEmpty()) {
            return;
        }
        if (!ask.configured()) {
            Ask.showConfig(this, this::render);
            return;
        }
        busy = true;
        input.setText("");
        send.setText("思考中…");
        TextView pending = Ui.text(this, question + "\n\n正在思考…", 14, Ui.SUB, false);
        pending.setBackground(Ui.round(this, Ui.CARD, 14));
        pending.setPadding(dp(14), dp(10), dp(14), dp(10));
        list.addView(pending, Ui.matchWrap(this, 12));
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        List<Ask.Item> past = ask.history(lesson.id);
        IO.execute(() -> {
            String answer = null;
            String error = null;
            try {
                answer = ask.ask(lesson, past, question);
            } catch (IOException exception) {
                error = exception.getMessage();
            }
            final String a = answer;
            final String e = error;
            runOnUiThread(() -> {
                busy = false;
                send.setText("发送");
                if (isFinishing()) {
                    return;
                }
                if (a != null) {
                    ask.add(lesson.id, question, a, quote, quoteBlock);
                    quote = "";
                    quoteBlock = -1;
                    new Account(this).syncAsync(true, null);
                    render();
                } else {
                    list.removeView(pending);
                    if (input.getText().length() == 0) {
                        input.setText(question);
                        input.setSelection(question.length());
                    }
                    new AlertDialog.Builder(this).setTitle("提问失败")
                            .setMessage((e == null ? "网络错误" : e) + "\n\n请检查网络、接口地址、模型名和 Key。")
                            .setPositiveButton("知道了", null).show();
                }
            });
        });
    }
}
