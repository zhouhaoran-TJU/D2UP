package com.zhouhaoran.d2up;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 纯代码 UI 的小工具。 */
final class Ui {
    static final int BG = 0xFFF5F6FA;
    static final int CARD = 0xFFFFFFFF;
    static final int TEXT = 0xFF1F2330;
    static final int SUB = 0xFF6B7280;
    static final int HINT = 0xFF9AA1AE;
    static final int LINE = 0xFFE7E9F0;
    static final int GREEN = 0xFF16A34A;
    static final int RED = 0xFFDC2626;

    private Ui() {
    }

    static int dp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics()));
    }

    static int color(String hex, int fallback) {
        try {
            return Color.parseColor(hex);
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    static int alpha(int color, float alpha) {
        return (Math.round(alpha * 255) << 24) | (color & 0x00FFFFFF);
    }

    /** 把颜色往白色混合，ratio 越大越浅。 */
    static int light(int color, float ratio) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        return Color.rgb(r + Math.round((255 - r) * ratio), g + Math.round((255 - g) * ratio),
                b + Math.round((255 - b) * ratio));
    }

    static int dark(int color, float ratio) {
        return Color.rgb(Math.round(Color.red(color) * (1 - ratio)),
                Math.round(Color.green(color) * (1 - ratio)), Math.round(Color.blue(color) * (1 - ratio)));
    }

    static GradientDrawable round(Context context, int fill, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(context, radiusDp));
        return drawable;
    }

    static GradientDrawable stroke(Context context, int fill, int stroke, float radiusDp) {
        GradientDrawable drawable = round(context, fill, radiusDp);
        drawable.setStroke(dp(context, 1), stroke);
        return drawable;
    }

    static void clickable(View view, int fill, float radiusDp) {
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000),
                round(view.getContext(), fill, radiusDp), null));
        view.setClickable(true);
        view.setFocusable(true);
    }

    static TextView text(Context context, CharSequence value, float sp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setLineSpacing(0, 1.25f);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return view;
    }

    static LinearLayout vertical(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    static LinearLayout horizontal(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    static LinearLayout card(Context context) {
        LinearLayout card = vertical(context);
        card.setBackground(round(context, CARD, 16));
        int pad = dp(context, 16);
        card.setPadding(pad, pad, pad, pad);
        return card;
    }

    static LinearLayout.LayoutParams matchWrap(Context context, int topDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(context, topDp);
        return params;
    }

    static LinearLayout.LayoutParams weight(float weight) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
    }

    static TextView chip(Context context, String value, int fg, int bg) {
        TextView chip = text(context, value, 11, fg, false);
        chip.setBackground(round(context, bg, 10));
        chip.setPadding(dp(context, 8), dp(context, 2), dp(context, 8), dp(context, 2));
        return chip;
    }

    static TextView button(Context context, String value, int fill, int fg) {
        TextView button = text(context, value, 15, fg, true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12));
        clickable(button, fill, 12);
        return button;
    }

    /** 解析 **加粗** 与 `代码`。 */
    static CharSequence rich(String source, int accent) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        int i = 0;
        while (i < source.length()) {
            if (source.startsWith("**", i)) {
                int end = source.indexOf("**", i + 2);
                if (end > i + 2) {
                    int start = out.length();
                    out.append(source, i + 2, end);
                    out.setSpan(new StyleSpan(Typeface.BOLD), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new ForegroundColorSpan(dark(accent, 0.25f)), start, out.length(),
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 2;
                    continue;
                }
            } else if (source.charAt(i) == '`') {
                int end = source.indexOf('`', i + 1);
                if (end > i + 1) {
                    int start = out.length();
                    out.append(' ').append(source, i + 1, end).append(' ');
                    out.setSpan(new TypefaceSpan("monospace"), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new BackgroundColorSpan(0xFFEEF0F5), start, out.length(),
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 1;
                    continue;
                }
            }
            out.append(source.charAt(i));
            i++;
        }
        return out;
    }

    static View divider(Context context) {
        View line = new View(context);
        line.setBackgroundColor(LINE);
        line.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return line;
    }
}
