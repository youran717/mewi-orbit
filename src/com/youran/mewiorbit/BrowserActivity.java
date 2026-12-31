package com.youran.mewiorbit;
import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.*;
import android.widget.*;
public class BrowserActivity extends Activity {
    WebView web; EditText addr; ProgressBar bar;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.parseColor("#0A0D1C"));
        if (android.os.Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        LinearLayout root = new LinearLayout(this);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(0, insets.getSystemWindowInsetTop(), 0, insets.getSystemWindowInsetBottom());
            return insets;
        });
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0A0D1C"));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(12, 18, 12, 10);
        top.setBackgroundColor(Color.parseColor("#141830"));
        Button back = btn("‹"), fwd = btn("›"), reload = btn("↻"), close = btn("✕");
        addr = new EditText(this);
        addr.setSingleLine(true); addr.setTextColor(Color.WHITE);
        addr.setHintTextColor(Color.parseColor("#6E76A0"));
        addr.setHint("输入网址，如 http://127.0.0.1:6185");
        addr.setBackgroundColor(Color.parseColor("#10142B"));
        addr.setPadding(20, 10, 20, 10); addr.setTextSize(13);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ap.setMargins(6, 0, 6, 0);
        top.addView(back); top.addView(fwd); top.addView(addr, ap); top.addView(reload); top.addView(close);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setDatabaseEnabled(true);
        s.setUseWideViewPort(true);
        web.setVerticalScrollBarEnabled(false); web.setHorizontalScrollBarEnabled(false);
        web.setOverScrollMode(android.view.View.OVER_SCROLL_NEVER);
        s.setSupportZoom(true); s.setBuiltInZoomControls(true); s.setDisplayZoomControls(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setMediaPlaybackRequiresUserGesture(false);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) { addr.setText(url); }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                bar.setProgress(p); bar.setVisibility(p >= 100 ? ProgressBar.GONE : ProgressBar.VISIBLE);
            }
        });
        web.setDownloadListener((url, ua, cd, mime, len) ->
            Toast.makeText(this, "下载链接：" + url, Toast.LENGTH_LONG).show());
        root.addView(top); root.addView(bar);
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        back.setOnClickListener(v -> { if (web.canGoBack()) web.goBack(); });
        fwd.setOnClickListener(v -> { if (web.canGoForward()) web.goForward(); });
        reload.setOnClickListener(v -> web.reload());
        close.setOnClickListener(v -> finish());
        addr.setOnEditorActionListener((v, id, e) -> { go(addr.getText().toString()); return true; });
        String url = getIntent().getStringExtra("url");
        go(url == null || url.isEmpty() ? "http://127.0.0.1:6185" : url);
    }
    Button btn(String t) {
        Button b = new Button(this); b.setText(t); b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.TRANSPARENT); b.setTextSize(18);
        b.setPadding(14, 6, 14, 6); b.setMinWidth(0); b.setMinimumWidth(0);
        return b;
    }
    void go(String u) {
        u = u.trim(); if (u.isEmpty()) return;
        if (!u.startsWith("http://") && !u.startsWith("https://")) {
            u = (u.startsWith("127.") || u.startsWith("localhost") || u.contains(":"))
                    ? "http://" + u : "https://" + u;
        }
        addr.setText(u); web.loadUrl(u);
    }
    @Override protected void onPause() { super.onPause(); if (web != null) web.onPause(); }
    @Override protected void onResume() { super.onResume(); if (web != null) web.onResume(); }
    @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }
}
