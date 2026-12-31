package com.youran.mewiorbit;
import android.content.Context;
import android.os.RemoteException;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
// Runs in Shizuku-spawned process as shell (uid 2000) or root.
public class OrbitShellService extends IOrbitShell.Stub {
    public OrbitShellService() {}
    public OrbitShellService(Context context) {}
    @Override public String exec(String cmd) throws RemoteException {
        StringBuilder out = new StringBuilder();
        int code = -1;
        try {
            Process p = new ProcessBuilder("/system/bin/sh", "-c", cmd)
                    .redirectErrorStream(true).start();
            Thread reader = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    char[] buf = new char[8192]; int n;
                    while ((n = r.read(buf)) > 0) {
                        synchronized (out) { if (out.length() < 400000) out.append(buf, 0, n); }
                    }
                } catch (IOException ignored) {}
            });
            reader.start();
            if (p.waitFor(120, TimeUnit.SECONDS)) code = p.exitValue();
            else { p.destroyForcibly(); code = -2; out.append("\n[超时 120 秒，已终止]"); }
            reader.join(3000);
        } catch (Exception e) {
            out.append("执行失败：").append(e.getMessage());
        }
        return code + "\n" + out;
    }
    @Override public void destroy() { System.exit(0); }
}
