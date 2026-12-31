package com.youran.mewiorbit;
import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import rikka.shizuku.Shizuku;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.*;
import java.util.zip.*;
public class MainActivity extends Activity {
    WebView web;
    volatile IOrbitShell shell;
    volatile boolean binding;
    long lastBack;
    // 异步桥线程池：exec/listDir/readFile 不再堵 JS 线程，执行期间界面可滑动
    final ExecutorService ioPool = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "orbit-io"); t.setDaemon(true); return t;
    });
    void callbackJs(int id, String result) {
        runOnUiThread(() -> web.evaluateJavascript(
                "window.__orbitCb&&window.__orbitCb(" + id + "," + JSONObject.quote(result) + ")", null));
    }
    final ServiceConnection conn = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName n, IBinder b) {
            shell = IOrbitShell.Stub.asInterface(b); binding = false; pushStatus();
        }
        @Override public void onServiceDisconnected(ComponentName n) { shell = null; binding = false; pushStatus(); }
    };
    final Shizuku.OnBinderReceivedListener binderReceived = () -> { maybeBind(); pushStatus(); };
    final Shizuku.OnBinderDeadListener binderDead = () -> { shell = null; pushStatus(); };
    final Shizuku.OnRequestPermissionResultListener permResult = (code, result) -> {
        if (result == PackageManager.PERMISSION_GRANTED) { toast("Shizuku 已授权"); maybeBind(); }
        else toast("Shizuku 授权被拒绝，可到设置里重试");
        pushStatus();
    };
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // 沉浸式：状态栏透明，页面渐变背景延伸到顶部，不再有黑边
        getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);
        getWindow().setNavigationBarColor(0xFF0A0D1C);
        getWindow().getDecorView().setBackgroundColor(0xFF0A0D1C);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE}, 7);
        web = new WebView(this);
        web.setBackgroundColor(0xFF0A0D1C);
        // 把状态栏/手势条高度传给页面做顶部与底部留白
        web.setOnApplyWindowInsetsListener((v, insets) -> {
            float d = getResources().getDisplayMetrics().density;
            int top = Math.round(insets.getSystemWindowInsetTop() / d);
            int bottom = Math.round(insets.getSystemWindowInsetBottom() / d);
            String js = "document.documentElement.style.setProperty('--top-padding','" + top + "px');"
                    + "document.documentElement.style.setProperty('--bottom-padding','" + bottom + "px');";
            web.evaluateJavascript(js, null);
            return insets;
        });
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setDatabaseEnabled(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        web.setVerticalScrollBarEnabled(false); web.setHorizontalScrollBarEnabled(false);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        s.setAllowFileAccess(true); s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(true); s.setAllowUniversalAccessFromFileURLs(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) { v.requestApplyInsets(); }
            // dsh-dafeiyu 本体宿主端点：manifest/frame 直接发 APK 里的本体文件，
            // 与 DSH 服务端 createAssetRoutes 同样路径；config/events/balance 在页面宿主层。
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest req) {
                try {
                    String url = req.getUrl().toString();
                    int i = url.indexOf("/plugins/dsh-dafeiyu/");
                    if (i >= 0) {
                        String rest = url.substring(i + "/plugins/dsh-dafeiyu/".length());
                        if (rest.startsWith("manifest")) {
                            return new WebResourceResponse("application/json", "UTF-8",
                                    getAssets().open("dafeiyu/assets/pet-manifest.json"));
                        }
                        if (rest.startsWith("frame")) {
                            String frame = req.getUrl().getQueryParameter("frame");
                            if (frame != null && frame.matches("[A-Za-z0-9_]+/[A-Za-z0-9_]+\\.webp")) {
                                return new WebResourceResponse("image/webp", null,
                                        getAssets().open("dafeiyu/assets/pet/" + frame));
                            }
                        }
                    }
                } catch (Exception ignored) {}
                return super.shouldInterceptRequest(v, req);
            }
        });
        try { web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false); } catch (Throwable ignored) {}
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onJsPrompt(WebView v, String url, String msg, String def, JsPromptResult r) {
                final android.widget.EditText input = new android.widget.EditText(MainActivity.this);
                input.setText(def == null ? "" : def);
                new AlertDialog.Builder(MainActivity.this).setMessage(msg).setView(input)
                        .setPositiveButton("确定", (d, w) -> r.confirm(input.getText().toString()))
                        .setNegativeButton("取消", (d, w) -> r.cancel())
                        .setOnCancelListener(d -> r.cancel()).show();
                return true;
            }
            @Override public boolean onJsConfirm(WebView v, String url, String msg, JsResult r) {
                new AlertDialog.Builder(MainActivity.this).setMessage(msg)
                        .setPositiveButton("确定", (d, w) -> r.confirm())
                        .setNegativeButton("取消", (d, w) -> r.cancel())
                        .setOnCancelListener(d -> r.cancel()).show();
                return true;
            }
        });
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceived);
            Shizuku.addBinderDeadListener(binderDead);
            Shizuku.addRequestPermissionResultListener(permResult);
        } catch (Throwable ignored) {}
        maybeBind();
        ioPool.execute(() -> { try { ensureRuntimes(); } catch (Throwable ignored) {} });
    }
    boolean shizukuRunning() { try { return Shizuku.pingBinder(); } catch (Throwable e) { return false; } }
    boolean shizukuGranted() {
        try { return shizukuRunning() && !Shizuku.isPreV11()
                && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; }
        catch (Throwable e) { return false; }
    }
    void maybeBind() {
        if (shell != null || binding || !shizukuGranted()) return;
        binding = true;
        try {
            Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(
                    new ComponentName(getPackageName(), OrbitShellService.class.getName()))
                    .daemon(false).processNameSuffix("shell").version(1);
            Shizuku.bindUserService(args, conn);
        } catch (Throwable e) { binding = false; }
    }
    String statusJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("running", shizukuRunning());
            o.put("granted", shizukuGranted());
            o.put("bound", shell != null);
            o.put("uid", shizukuRunning() ? Shizuku.getUid() : -1);
            o.put("version", shizukuRunning() ? Shizuku.getVersion() : -1);
        } catch (Throwable ignored) {}
        return o.toString();
    }
    void pushStatus() {
        runOnUiThread(() -> web.evaluateJavascript(
                "window.onShizukuStatus&&window.onShizukuStatus(" + statusJson() + ")", null));
    }
    void toast(String m) { runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_SHORT).show()); }
    // ---------- 内置运行时：Python 3.14 + Node + npm + pip ----------
    volatile boolean runtimesReady;
    synchronized void ensureRuntimes() throws Exception {
        if (runtimesReady) return;
        extractAssetZip("python-stdlib.zip", new File(getFilesDir(), "python-runtime"), "py3.14.2-1");
        extractAssetZip("npm.zip", new File(getFilesDir(), "npm"), "npm10.9.2-1");
        new File(getFilesDir(), "python-packages").mkdirs();
        new File(getFilesDir(), "node-global").mkdirs();
        runtimesReady = true;
    }
    void extractAssetZip(String asset, File dir, String want) throws Exception {
        File marker = new File(dir, ".orbit-version");
        if (marker.exists()) {
            try (BufferedReader r = new BufferedReader(new FileReader(marker))) {
                if (want.equals(r.readLine())) return;
            } catch (Exception ignored) {}
        }
        dir.mkdirs();
        try (ZipInputStream zin = new ZipInputStream(getAssets().open(asset))) {
            ZipEntry e; byte[] buf = new byte[65536];
            while ((e = zin.getNextEntry()) != null) {
                File out = new File(dir, e.getName());
                if (!out.getCanonicalPath().startsWith(dir.getCanonicalPath())) continue;
                if (e.isDirectory()) { out.mkdirs(); continue; }
                out.getParentFile().mkdirs();
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    int n; while ((n = zin.read(buf)) > 0) fos.write(buf, 0, n);
                }
            }
        }
        try (FileWriter w = new FileWriter(marker)) { w.write(want); }
    }
    synchronized void ensurePip() throws Exception {
        ensureRuntimes();
        File pkgs = new File(getFilesDir(), "python-packages");
        if (new File(pkgs, "pip").isDirectory()) return;
        File bundled = new File(getFilesDir(), "python-runtime/lib/python3.14/ensurepip/_bundled");
        File[] wheels = bundled.listFiles(); File wheel = null;
        if (wheels != null) for (File f : wheels)
            if (f.getName().startsWith("pip-") && f.getName().endsWith(".whl")) wheel = f;
        if (wheel == null) throw new IOException("内置 pip 不见了，请覆盖重装 App");
        try (ZipFile zip = new ZipFile(wheel)) {
            java.util.Enumeration<? extends ZipEntry> en = zip.entries(); byte[] buf = new byte[65536];
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement(); File out = new File(pkgs, e.getName());
                if (!out.getCanonicalPath().startsWith(pkgs.getCanonicalPath()) || e.isDirectory()) continue;
                out.getParentFile().mkdirs();
                try (InputStream in = zip.getInputStream(e); FileOutputStream fos = new FileOutputStream(out)) {
                    int n; while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
                }
            }
        }
    }
    String runtimePrelude() {
        String nd = getApplicationInfo().nativeLibraryDir;
        String fd = getFilesDir().getAbsolutePath();
        return "export MEWI_NODE=" + shQuote(nd + "/libnode_exec.so")
            + " MEWI_PYTHON=" + shQuote(nd + "/liborbitpython.so")
            + " PYTHONHOME=" + shQuote(fd + "/python-runtime")
            + " PYTHONPATH=" + shQuote(fd + "/python-packages")
            + " PYTHONDONTWRITEBYTECODE=1 PYTHONIOENCODING=utf-8"
            + " LD_LIBRARY_PATH=" + shQuote(nd)
            + " SSL_CERT_DIR=/system/etc/security/cacerts LANG=C.UTF-8"
            + " HOME=" + shQuote(fd) + " TMPDIR=" + shQuote(getCacheDir().getAbsolutePath())
            + " npm_config_prefix=" + shQuote(fd + "/node-global")
            + " npm_config_cache=" + shQuote(getCacheDir().getAbsolutePath() + "/npm-cache") + ";"
            + "python(){ \"$MEWI_PYTHON\" -u \"$@\"; };"
            + "python3(){ python \"$@\"; };"
            + "pip(){ if [ \"$1\" = install ]; then shift; python -m pip install --target " + shQuote(fd + "/python-packages") + " \"$@\"; else python -m pip \"$@\"; fi; };"
            + "pip3(){ pip \"$@\"; };"
            + "node(){ \"$MEWI_NODE\" \"$@\"; };"
            + "npm(){ node " + shQuote(fd + "/npm/bin/npm-cli.js") + " \"$@\"; };"
            + "npx(){ node " + shQuote(fd + "/npm/bin/npx-cli.js") + " \"$@\"; };";
    }
    static boolean usesRuntime(String cmd) {
        return java.util.regex.Pattern.compile("(^|[\\s;&|(])(python3?|pip3?|node|npm|npx)\\b").matcher(cmd).find();
    }
    String execLocal(String cmd) {
        StringBuilder out = new StringBuilder(); int code = -1;
        try {
            if (usesRuntime(cmd)) { ensureRuntimes(); if (cmd.contains("pip")) ensurePip(); }
            ProcessBuilder pb = new ProcessBuilder("/system/bin/sh", "-c", runtimePrelude() + cmd)
                    .redirectErrorStream(true);
            pb.environment().put("LD_LIBRARY_PATH", getApplicationInfo().nativeLibraryDir);
            java.lang.Process p = pb.start();
            Thread t = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    char[] buf = new char[8192]; int n;
                    while ((n = r.read(buf)) > 0) synchronized (out) { if (out.length() < 400000) out.append(buf, 0, n); }
                } catch (IOException ignored) {}
            });
            t.start();
            if (p.waitFor(600, TimeUnit.SECONDS)) code = p.exitValue();
            else { p.destroyForcibly(); code = -2; out.append("\n[超时 600 秒，已终止]"); }
            t.join(3000);
        } catch (Exception e) { out.append("执行失败：").append(e.getMessage()); }
        return code + "\n" + out;
    }
    String execAny(String cmd) {
        if (usesRuntime(cmd)) return execLocal(cmd);
        if (shizukuGranted()) {
            maybeBind();
            for (int i = 0; i < 50 && shell == null; i++) {
                try { Thread.sleep(100); } catch (InterruptedException ignored) {}
            }
            if (shell != null) {
                try { return shell.exec(cmd); } catch (RemoteException e) { shell = null; }
            }
        }
        return execLocal(cmd);
    }
    static String shQuote(String s) { return "'" + s.replace("'", "'\\''") + "'"; }

    public class Bridge {
        @JavascriptInterface public String shizukuStatus() { return statusJson(); }
        @JavascriptInterface public void requestShizuku() {
            runOnUiThread(() -> {
                if (!shizukuRunning()) {
                    toast("Shizuku 未运行，请先打开 Shizuku 启动服务");
                    openShizukuApp(); pushStatus(); return;
                }
                if (shizukuGranted()) { maybeBind(); toast("Shizuku 已授权"); pushStatus(); return; }
                try { Shizuku.requestPermission(1001); }
                catch (Throwable e) { toast("申请授权失败：" + e.getMessage()); }
            });
        }
        @JavascriptInterface public void openShizukuApp() {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage("moe.shizuku.privileged.api");
                if (i.resolveActivity(getPackageManager()) == null) i = null;
                if (i != null) startActivity(i);
                else {
                    toast("未安装 Shizuku，正在打开下载页");
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")));
                }
            });
        }
        @JavascriptInterface public String exec(String cmd) { return execAny(cmd); }
        @JavascriptInterface public void execAsync(int id, String cmd) {
            ioPool.execute(() -> callbackJs(id, execAny(cmd)));
        }
        @JavascriptInterface public void listDirAsync(int id, String path) {
            ioPool.execute(() -> callbackJs(id, listDir(path)));
        }
        @JavascriptInterface public void readFileAsync(int id, String path) {
            ioPool.execute(() -> callbackJs(id, readFile(path)));
        }
        @JavascriptInterface public String listDir(String path) {
            JSONObject o = new JSONObject(); JSONArray arr = new JSONArray();
            try {
                o.put("path", path);
                if (shizukuGranted()) {
                    String script = "cd " + shQuote(path) + " 2>/dev/null || exit 3; "
                        + "for f in .* *; do [ \"$f\" = . ] || [ \"$f\" = .. ] && continue; "
                        + "[ -e \"$f\" ] || [ -L \"$f\" ] || continue; "
                        + "if [ -d \"$f\" ]; then t=d; else t=f; fi; "
                        + "s=$(stat -c %s -- \"$f\" 2>/dev/null || echo 0); "
                        + "printf '%s\\t%s\\t%s\\n' \"$t\" \"$s\" \"$f\"; done";
                    String res = execAny(script);
                    int nl = res.indexOf('\n');
                    int code = Integer.parseInt(res.substring(0, nl).trim());
                    if (code != 0) { o.put("error", "无法打开目录（退出码 " + code + "）"); o.put("items", arr); return o.toString(); }
                    for (String line : res.substring(nl + 1).split("\n")) {
                        String[] p = line.split("\t", 3);
                        if (p.length < 3) continue;
                        JSONObject it = new JSONObject();
                        it.put("name", p[2]); it.put("dir", "d".equals(p[0]));
                        try { it.put("size", Long.parseLong(p[1].trim())); } catch (Exception e) { it.put("size", 0); }
                        arr.put(it);
                    }
                } else {
                    File dir = new File(path);
                    File[] fs = dir.listFiles();
                    if (fs == null) { o.put("error", "无法打开目录：权限不足或目录不存在。受限目录请先授权 Shizuku。"); o.put("items", arr); return o.toString(); }
                    Arrays.sort(fs, (a, b2) -> a.getName().compareToIgnoreCase(b2.getName()));
                    for (File f : fs) {
                        JSONObject it = new JSONObject();
                        it.put("name", f.getName()); it.put("dir", f.isDirectory());
                        it.put("size", f.isDirectory() ? 0 : f.length());
                        arr.put(it);
                    }
                }
                o.put("items", arr);
            } catch (Exception e) {
                try { o.put("error", "读取失败：" + e.getMessage()); o.put("items", arr); } catch (Exception ignored) {}
            }
            return o.toString();
        }
        @JavascriptInterface public String readFile(String path) {
            String res = execAny("head -c 204800 -- " + shQuote(path) + " 2>&1");
            int nl = res.indexOf('\n');
            if (nl < 0) return res;
            String body = res.substring(nl + 1);
            if (body.indexOf('\0') >= 0) return "[二进制文件，不展示内容]\n" + path;
            return body;
        }
        @JavascriptInterface public void openBrowser(String url) {
            runOnUiThread(() -> {
                Intent i = new Intent(MainActivity.this, BrowserActivity.class);
                i.putExtra("url", url); startActivity(i);
            });
        }
        @JavascriptInterface public void toast(String m) { MainActivity.this.toast(m); }

        // 原生 HTTP 请求：检查更新走 github.com 的 atom 订阅，不吃 api.github.com 未登录限额，也绕开 WebView 跨域
        @JavascriptInterface public void fetchTextAsync(int id, String url) {
            ioPool.execute(() -> {
                JSONObject o = new JSONObject();
                try {
                    if (url == null || !url.startsWith("https://github.com/"))
                        throw new Exception("只允许请求 github.com");
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                    c.setConnectTimeout(15000); c.setReadTimeout(20000);
                    c.setRequestProperty("User-Agent", "MewiOrbit-Android");
                    c.setRequestProperty("Accept", "application/atom+xml,text/html,*/*");
                    int code = c.getResponseCode();
                    InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
                    String body = "";
                    if (in != null) {
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        byte[] buf = new byte[8192]; int n;
                        while ((n = in.read(buf)) > 0 && out.size() < 1048576) out.write(buf, 0, n);
                        body = out.toString("UTF-8");
                    }
                    o.put("status", code); o.put("url", c.getURL().toString()); o.put("body", body);
                } catch (Exception e) {
                    try { o.put("status", 0); o.put("error", String.valueOf(e.getMessage())); } catch (Exception ignored) {}
                }
                callbackJs(id, o.toString());
            });
        }
        @JavascriptInterface public String appVersion() { return "0.4.3"; }
        @JavascriptInterface public void setKeepAlive(boolean on) {
            getSharedPreferences("mewi-orbit", MODE_PRIVATE).edit().putBoolean("keepAlive", on).apply();
            runOnUiThread(() -> {
                try {
                    Intent i = new Intent(MainActivity.this, KeepAliveService.class);
                    if (on) {
                        if (Build.VERSION.SDK_INT >= 33
                                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
                            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 31);
                        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
                        // 电量优化改由设置里「无视电量优化」独立开关申请，这里不再顺带跳系统页
                    } else stopService(i);
                } catch (Throwable e) { toast("后台保活切换失败：" + e.getMessage()); }
            });
        }
        @JavascriptInterface public boolean keepAliveEnabled() {
            return getSharedPreferences("mewi-orbit", MODE_PRIVATE).getBoolean("keepAlive", false);
        }
        // 无视电量优化：状态以系统实际放行为准，开关开时申请、关时去系统列表手动撤销
        @JavascriptInterface public boolean isIgnoringBatteryOptimizations() {
            try {
                PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
            } catch (Throwable e) { return false; }
        }
        @JavascriptInterface public void requestIgnoreBatteryOptimizations() {
            runOnUiThread(() -> {
                try {
                    if (isIgnoringBatteryOptimizations()) { toast("Mewi Orbit 已不受电量优化限制"); return; }
                    startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:" + getPackageName())));
                } catch (Throwable e) { openBatteryOptimizationSettings(); }
            });
        }
        @JavascriptInterface public void openBatteryOptimizationSettings() {
            runOnUiThread(() -> {
                try {
                    startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                } catch (Throwable e) {
                    try {
                        startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Throwable ignored) { toast("打开系统电池设置失败，请到系统设置里手动改"); }
                }
            });
        }
        // 直读 APK assets 文本（大肥鱼 manifest 用）：fetch(file://) 在 WebView 会被拦
        @JavascriptInterface public String readAssetText(String path) {
            if (path == null || !path.startsWith("dafeiyu/") || path.contains("..")) return "";
            try (InputStream in = getAssets().open(path)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[65536]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return out.toString("UTF-8");
            } catch (Exception e) { return ""; }
        }
        @JavascriptInterface public void runtimeStatusAsync(int id) {
            ioPool.execute(() -> {
                String py = execLocal("python --version 2>&1; python -c \"import sys;print(sys.executable)\"");
                String nd = execLocal("node --version; npm --version");
                JSONObject o = new JSONObject();
                try {
                    o.put("python", py.substring(py.indexOf('\n') + 1).trim());
                    o.put("node", nd.substring(nd.indexOf('\n') + 1).trim());
                    o.put("ready", runtimesReady);
                } catch (Exception ignored) {}
                callbackJs(id, o.toString());
            });
        }
    }
    @Override public void onBackPressed() {
        long now = System.currentTimeMillis();
        if (now - lastBack < 2000) super.onBackPressed();
        else { lastBack = now; toast("再按一次退出 Mewi Orbit"); }
    }
    @Override protected void onPause() {
        super.onPause();
        // 后台保活开启时不暂停 WebView，智能体请求和定时器在后台继续跑
        boolean keep = getSharedPreferences("mewi-orbit", MODE_PRIVATE).getBoolean("keepAlive", false);
        if (web != null && !keep) web.onPause();
    }
    @Override protected void onResume() { super.onResume(); if (web != null) web.onResume(); }
    @Override protected void onDestroy() {
        try {
            Shizuku.removeBinderReceivedListener(binderReceived);
            Shizuku.removeBinderDeadListener(binderDead);
            Shizuku.removeRequestPermissionResultListener(permResult);
        } catch (Throwable ignored) {}
        super.onDestroy();
    }
}
