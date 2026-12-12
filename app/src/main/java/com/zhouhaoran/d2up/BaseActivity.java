package com.zhouhaoran.d2up;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 公共：内容仓库、进度存储、浅色状态栏、顶部返回栏。 */
abstract class BaseActivity extends Activity {
    Content content;
    Store store;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        content = Repo.get(this);
        store = new Store(this);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                | (android.os.Build.VERSION.SDK_INT >= 26 ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0));
    }

    int dp(float value) {
        return Ui.dp(this, value);
    }

    /** 顶部栏：返回键 + 标题。 */
    View topBar(String title, String subtitle) {
        LinearLayout bar = Ui.horizontal(this);
        bar.setPadding(dp(4), dp(6), dp(16), dp(6));
        bar.setBackgroundColor(Ui.BG);
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back);
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setContentDescription("返回");
        Ui.clickable(back, Ui.BG, 22);
        back.setOnClickListener(v -> finish());
        bar.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout titles = Ui.vertical(this);
        TextView t = Ui.text(this, title, 17, Ui.TEXT, true);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titles.addView(t);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = Ui.text(this, subtitle, 12, Ui.SUB, false);
            s.setSingleLine(true);
            s.setEllipsize(android.text.TextUtils.TruncateAt.END);
            titles.addView(s);
        }
        LinearLayout.LayoutParams params = Ui.weight(1);
        params.leftMargin = dp(4);
        bar.addView(titles, params);
        return bar;
    }

    /** 根布局：顶部栏 + 可滚动内容。返回内容容器。 */
    LinearLayout scrollScreen(String title, String subtitle) {
        LinearLayout root = Ui.vertical(this);
        root.setBackgroundColor(Ui.BG);
        root.setFitsSystemWindows(true);
        root.addView(topBar(title, subtitle));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout body = Ui.vertical(this);
        body.setPadding(dp(16), dp(4), dp(16), dp(32));
        scroll.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        return body;
    }

    View emptyState(String title, String hint) {
        LinearLayout box = Ui.vertical(this);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(24), dp(80), dp(24), dp(24));
        box.addView(Ui.text(this, title, 17, Ui.TEXT, true));
        TextView h = Ui.text(this, hint, 13, Ui.SUB, false);
        h.setGravity(Gravity.CENTER);
        box.addView(h, Ui.matchWrap(this, 8));
        return box;
    }
}
