package com.youran.mewiorbit;
import android.content.*;
import android.os.Build;
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context ctx, Intent intent) {
        try {
            boolean on = ctx.getSharedPreferences("mewi-orbit", Context.MODE_PRIVATE)
                    .getBoolean("keepAlive", false);
            if (!on) return;
            Intent i = new Intent(ctx, KeepAliveService.class);
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
            else ctx.startService(i);
        } catch (Throwable ignored) {}
    }
}
