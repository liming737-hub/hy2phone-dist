package com.hy2phone.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * 前台服务：拉起 hysteria2 服务端进程并守护。
 */
public class Hy2Service extends Service {

    public static volatile boolean running = false;
    public static volatile long startTime = 0;

    private Process proc;
    private Thread watcher;
    private PowerManager.WakeLock wakeLock;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "stop".equals(intent.getAction())) {
            stopServer();
            return START_NOT_STICKY;
        }
        startServer();
        return START_STICKY;
    }

    private void startForegroundNotif() {
        String chId = "hy2svc";
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(
                    chId, "Hy2 代理服务", NotificationManager.IMPORTANCE_LOW));
        }
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_IMMUTABLE);
        Notification n = null;
        if (Build.VERSION.SDK_INT >= 26) {
            n = new Notification.Builder(this, chId)
                    .setContentTitle("Hy2Phone 运行中")
                    .setContentText("hysteria2 代理服务已启动")
                    .setSmallIcon(R.drawable.ic_icon)
                    .setContentIntent(pi)
                    .build();
        }
        startForeground(1, n);
    }

    private synchronized void startServer() {
        if (running) return;
        try {
            startForegroundNotif();

            File conf = Hy2.writeConfig(this);
            File log = Hy2.logFile(this);
            String bin = Hy2.binaryPath(this);

            String[] cmd = {bin, "server", "-c", conf.getAbsolutePath()};
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            pb.directory(getFilesDir());
            proc = pb.start();

            // 输出写入日志文件
            final Process p = proc;
            final File logF = log;
            new Thread(() -> {
                try (InputStream in = p.getInputStream();
                     FileOutputStream fos = new FileOutputStream(logF, true)) {
                    byte[] buf = new byte[4096];
                    int r;
                    while ((r = in.read(buf)) != -1) fos.write(buf, 0, r);
                } catch (Exception ignored) {
                }
            }).start();

            running = true;
            startTime = System.currentTimeMillis();

            try {
                PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hy2phone:svc");
                wakeLock.acquire();
            } catch (Exception e) {
                logErr(e);
            }

            watcher = new Thread(() -> {
                try {
                    p.waitFor();
                } catch (InterruptedException ignored) {
                }
                running = false;
                stopSelf();
            });
            watcher.start();
        } catch (Exception e) {
            logErr(e);
            running = false;
            stopSelf();
        }
    }

    private void logErr(Exception e) {
        try (FileOutputStream fos = new FileOutputStream(Hy2.logFile(this), true)) {
            fos.write(("\n[service error] " + e + "\n").getBytes());
        } catch (Exception ignored) {
        }
    }

    private synchronized void stopServer() {
        if (proc != null) {
            proc.destroy();
            proc = null;
        }
        running = false;
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (proc != null) {
            proc.destroy();
            proc = null;
        }
        running = false;
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }
}
