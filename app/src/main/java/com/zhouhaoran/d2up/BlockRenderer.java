package com.zhouhaoran.d2up;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** 把 lesson.blocks 渲染成视图。 */
final class BlockRenderer {
    private final Context context;
    private final int accent;

    interface OnQuote {
        void quote(String snippet);
    }

    private OnQuote onQuote;

    BlockRenderer quote(OnQuote listener) {
        onQuote = listener;
        return this;
    }

    BlockRenderer(Context context, int accent) {
        this.context = context;
        this.accent = accent;
    }

    private int dp(float v) {
        return Ui.dp(context, v);
    }

    void renderAll(LinearLayout parent, JSONArray blocks) {
        for (int i = 0; i < blocks.length(); i++) {
            JSONObject block = blocks.optJSONObject(i);
            if (block == null) {
                continue;
            }
            View view = render(block);
            if (view != null && onQuote != null) {
                String snippet = Ask.snippet(block);
                if (!snippet.isEmpty()) {
                    view.setLongClickable(true);
                    view.setOnLongClickListener(v -> {
                        onQuote.quote(snippet);
                        return true;
                    });
                }
            }
            if (view != null) {
                String type = block.optString("type");
                int top = "heading".equals(type) ? 22 : 12;
                parent.addView(view, Ui.matchWrap(context, i == 0 ? 4 : top));
            }
        }
    }

    View render(JSONObject block) {
        switch (block.optString("type")) {
            case "heading":
                return heading(block.optString("text"));
            case "text":
                return paragraph(block.optString("text"));
            case "bullets":
                return list(block.optJSONArray("items"), false);
            case "steps":
                return list(block.optJSONArray("items"), true);
            case "formula":
                return formula(block);
            case "code":
                return code(block.optString("text"));
            case "tip":
                return tip(block.optString("kind"), block.optString("text"));
            case "table":
                return table(block);
            case "diagram":
                return figure(block, new Figures.DiagramView(context, block, accent));
            case "plot":
                return figure(block, new Figures.PlotView(context, block, accent));
            case "bars":
                return figure(block, new Figures.BarsView(context, block, accent));
            default:
                return null;
        }
    }

    private View heading(String text) {
        LinearLayout row = Ui.horizontal(context);
        View bar = new View(context);
        bar.setBackground(Ui.round(context, accent, 2));
        row.addView(bar, new LinearLayout.LayoutParams(dp(4), dp(18)));
        TextView title = Ui.text(context, text, 18, Ui.TEXT, true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = dp(8);
        row.addView(title, params);
        return row;
    }

    private TextView paragraph(String text) {
        TextView view = Ui.text(context, Ui.rich(text, accent), 15.5f, 0xFF2B3040, false);
        view.setLineSpacing(dp(3), 1.15f);
        return view;
    }

    private View list(JSONArray items, boolean ordered) {
        LinearLayout box = Ui.vertical(context);
        for (int i = 0; items != null && i < items.length(); i++) {
            LinearLayout row = Ui.horizontal(context);
            row.setGravity(Gravity.TOP);
            TextView mark;
            if (ordered) {
                mark = Ui.text(context, String.valueOf(i + 1), 11, 0xFFFFFFFF, true);
                mark.setGravity(Gravity.CENTER);
                mark.setBackground(Ui.round(context, accent, 10));
                LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(dp(20), dp(20));
                mp.topMargin = dp(2);
                row.addView(mark, mp);
            } else {
                mark = new TextView(context);
                mark.setBackground(Ui.round(context, accent, 3));
                LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(dp(6), dp(6));
                mp.topMargin = dp(9);
                mp.leftMargin = dp(4);
                mp.rightMargin = dp(6);
                row.addView(mark, mp);
            }
            TextView text = paragraph(items.optString(i));
            LinearLayout.LayoutParams tp = Ui.weight(1);
            tp.leftMargin = dp(8);
            row.addView(text, tp);
            box.addView(row, Ui.matchWrap(context, i == 0 ? 0 : 8));
        }
        return box;
    }

    private View formula(JSONObject block) {
        LinearLayout box = Ui.vertical(context);
        box.setBackground(Ui.round(context, Ui.light(accent, 0.92f), 14));
        box.setPadding(dp(14), dp(14), dp(14), dp(12));
        TextView formula = Ui.text(context, block.optString("text"), 17, Ui.dark(accent, 0.45f), true);
        formula.setTypeface(Typeface.SERIF, Typeface.BOLD_ITALIC);
        formula.setGravity(Gravity.CENTER);
        box.addView(formula, Ui.matchWrap(context, 0));
        JSONArray explain = block.optJSONArray("explain");
        if (explain != null && explain.length() > 0) {
            View line = Ui.divider(context);
            line.setBackgroundColor(Ui.light(accent, 0.75f));
            LinearLayout.LayoutParams lp = Ui.matchWrap(context, 12);
            lp.height = 1;
            box.addView(line, lp);
            for (int i = 0; i < explain.length(); i++) {
                TextView item = Ui.text(context, Ui.rich(explain.optString(i), accent), 13, 0xFF3E4452, false);
                box.addView(item, Ui.matchWrap(context, i == 0 ? 10 : 4));
            }
        }
        return box;
    }

    private View code(String text) {
        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setBackground(Ui.round(context, 0xFF1E2230, 12));
        scroll.setHorizontalScrollBarEnabled(false);
        TextView code = Ui.text(context, text, 12.5f, 0xFFE6E9F2, false);
        code.setTypeface(Typeface.MONOSPACE);
        code.setLineSpacing(0, 1.2f);
        code.setPadding(dp(14), dp(12), dp(14), dp(12));
        scroll.addView(code);
        return scroll;
    }

    private View tip(String kind, String text) {
        int color;
        String label;
        switch (kind) {
            case "interview":
                color = 0xFF7C5CFF;
                label = "面试提示";
                break;
            case "warn":
                color = 0xFFE5484D;
                label = "易错点";
                break;
            default:
                color = 0xFF0EA5E9;
                label = "直觉理解";
                break;
        }
        LinearLayout box = Ui.vertical(context);
        box.setBackground(Ui.round(context, Ui.light(color, 0.9f), 12));
        box.setPadding(dp(14), dp(10), dp(14), dp(12));
        box.addView(Ui.text(context, label, 12, color, true));
        TextView body = Ui.text(context, Ui.rich(text, color), 14, 0xFF2B3040, false);
        box.addView(body, Ui.matchWrap(context, 4));
        return box;
    }

    private View table(JSONObject block) {
        JSONArray headers = block.optJSONArray("headers");
        JSONArray rows = block.optJSONArray("rows");
        LinearLayout box = Ui.vertical(context);
        box.setBackground(Ui.stroke(context, Ui.CARD, Ui.LINE, 12));
        box.setPadding(1, 1, 1, 1);
        box.setClipToOutline(true);
        if (headers != null) {
            box.addView(tableRow(headers, true, Ui.light(accent, 0.88f)));
        }
        for (int r = 0; rows != null && r < rows.length(); r++) {
            JSONArray row = rows.optJSONArray(r);
            if (row != null) {
                box.addView(Ui.divider(context));
                box.addView(tableRow(row, false, r % 2 == 0 ? Ui.CARD : 0xFFFAFBFD));
            }
        }
        return box;
    }

    private View tableRow(JSONArray cells, boolean header, int bg) {
        LinearLayout row = Ui.horizontal(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(bg);
        for (int i = 0; i < cells.length(); i++) {
            TextView cell = Ui.text(context, Ui.rich(cells.optString(i), accent), header ? 13 : 12.5f,
                    header ? Ui.dark(accent, 0.4f) : (i == 0 ? Ui.TEXT : 0xFF454B59), header || i == 0);
            cell.setPadding(dp(10), dp(9), dp(8), dp(9));
            row.addView(cell, Ui.weight(i == 0 ? 0.9f : 1f));
        }
        return row;
    }

    private View figure(JSONObject block, View figure) {
        LinearLayout box = Ui.vertical(context);
        box.setBackground(Ui.stroke(context, Ui.CARD, Ui.LINE, 14));
        box.setPadding(dp(12), dp(12), dp(12), dp(10));
        String title = block.optString("title", "");
        if (!title.isEmpty()) {
            TextView t = Ui.text(context, "图 · " + title, 13, Ui.SUB, true);
            box.addView(t, Ui.matchWrap(context, 0));
        }
        box.addView(figure, Ui.matchWrap(context, 10));
        String caption = block.optString("caption", "");
        if (!caption.isEmpty()) {
            TextView c = Ui.text(context, Ui.rich(caption, accent), 12, Ui.HINT, false);
            c.setGravity(Gravity.CENTER);
            box.addView(c, Ui.matchWrap(context, 8));
        }
        return box;
    }
}
