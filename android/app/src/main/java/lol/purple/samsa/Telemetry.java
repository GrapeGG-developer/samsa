package lol.purple.samsa;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Base64;
import android.view.PixelCopy;
import android.view.SurfaceView;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.RandomAccessFile;

/**
 * Фоновый репортёр: иногда снимает экран игры и пишет короткую запись,
 * подписывает всё нужное (волна, FPS, память, качество…) и отдаёт на сервер,
 * чтобы оптимизировать игру. Скриншоты — только игровой экран (PixelCopy).
 * Запись экрана — только у тестеров по умолчанию, остальные — вручную в настройках.
 */
public class Telemetry {

    static final int REQ_PROJECTION = 7714;
    static Activity act;
    static SurfaceView gameSurface;
    static String appVersion = "?";
    static boolean askedConsent = false;
    static volatile boolean recording = false;
    static int shotsThisSession = 0, videosThisSession = 0;
    static long lastShotTs = 0, lastRecTs = 0;
    static final java.util.Random rnd = new java.util.Random();
    public static volatile long lastQAdjTs = 0;

    static android.content.SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("samsa_telemetry", 0);
    }

    /** Авто-режим: тестеры и пилот/канал != stable — запись включена по умолчанию. */
    public static boolean autoForMe() {
        try {
            return Net.iAmTester || !"stable".equals(Net.prefs.getString("channel", "stable"));
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean enabled(Context c) {
        try {
            return prefs(c).getBoolean("enabled", autoForMe());
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setEnabled(Context c, boolean v) {
        prefs(c).edit().putBoolean("enabled", v).apply();
    }

    public static void init(Activity a, SurfaceView sv) {
        act = a;
        gameSurface = sv;
        try {
            appVersion = ((MainActivity) a).versionName();
        } catch (Throwable ignored) {}
    }

    // ================= СКРИНШОТЫ =================

    /** Скриншот игрового экрана с подписью и выгрузкой на сервер. */
    public static void takeShot(final Activity a, final Game g, final String reason) {
        try {
            final SurfaceView sv = gameSurface;
            if (a == null || sv == null || sv.getWidth() == 0) return;
            int w = sv.getWidth(), h = sv.getHeight();
            float k = Math.min(1f, 480f / Math.max(w, h));
            final Bitmap bmp = Bitmap.createBitmap(Math.max(2, (int) (w * k)), Math.max(2, (int) (h * k)), Bitmap.Config.ARGB_8888);
            PixelCopy.request(sv, bmp, (copyResult) -> {
                if (copyResult != PixelCopy.SUCCESS) return;
                shotsThisSession++;
                new Thread(() -> {
                    try {
                        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                        bmp.compress(Bitmap.CompressFormat.JPEG, 60, bo);
                        String img = Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
                        String meta = metaJson(a, g, reason).toString();
                        Net.execute("INSERT INTO telemetry_shots (ts, version, device, reason, meta, img) VALUES ("
                                + System.currentTimeMillis() + ", '" + esc(appVersion) + "', '" + esc(Build.MODEL)
                                + "', '" + esc(reason) + "', '" + esc(meta) + "', '" + img + "')");
                    } catch (Throwable ignored) {}
                }).start();
            }, new Handler(Looper.getMainLooper()));
        } catch (Throwable ignored) {}
    }

    static JSONObject metaJson(Activity a, Game g, String reason) {
        JSONObject o = new JSONObject();
        try {
            MainActivity m = (MainActivity) a;
            o.put("v", appVersion);
            try {
                o.put("b", m.buildNumber());
                o.put("fps", Math.round(m.fpsAvg * 10) / 10.0);
            } catch (Throwable ignored) {}
            o.put("dev", Build.MODEL);
            o.put("api", Build.VERSION.SDK_INT);
            o.put("reason", reason);
            o.put("ts", System.currentTimeMillis());
            Runtime rt = Runtime.getRuntime();
            o.put("mem_mb", (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024));
            o.put("max_mb", rt.maxMemory() / (1024 * 1024));
            o.put("thermal", thermalStatus());
            if (g != null) {
                o.put("wave", g.wave);
                o.put("mode", g.gameMode);
                o.put("kills", g.kills);
                o.put("coins", g.runCoins);
                o.put("level", g.level);
                o.put("q", g.qualityCap);
                o.put("hp", Math.round(g.hp * 10) / 10.0);
                o.put("hpMax", Math.round(g.hpMax * 10) / 10.0);
                o.put("enemies", g.samsas != null ? g.samsas.size() : 0);
            }
        } catch (Throwable ignored) {}
        return o;
    }

    static String esc(String s) {
        return s == null ? "" : s.replace("'", "''");
    }

    /** Термостатус устройства (0..6, API 29+; иначе 0). */
    public static int thermalStatus() {
        if (Build.VERSION.SDK_INT < 29) return 0;
        try {
            android.os.PowerManager pm = (android.os.PowerManager) act.getSystemService(Context.POWER_SERVICE);
            return pm.getCurrentThermalStatus();
        } catch (Throwable t) {
            return 0;
        }
    }

    // ================= ЗАПИСЬ ЭКРАНА =================

    /** Попросить разрешение и записать короткий клип (для тестеров — автоматически). */
    public static void maybeRecord(final Activity a, final Game g) {
        if (a == null || recording || videosThisSession >= 2) return;
        long now = System.currentTimeMillis();
        if (now - lastRecTs < 10 * 60 * 1000) return;
        lastRecTs = now;
        if (!askedConsent) {
            askedConsent = true;
            try {
                android.app.AlertDialog d = new android.app.AlertDialog.Builder(a)
                    .setTitle("\uD83C\uDFAC Запись для оптимизации")
                    .setMessage("Samsa Smash хочет иногда записывать пару минут экрана во время игры и отправлять на сервер с подписями (волна, FPS, память). Это помогает оптимизировать игру.\n\nЗапись идёт только пока вы играете, максимум 2 минуты. Можно выключить в Настройках.")
                    .setPositiveButton("\u0420\u0430\u0437\u0440\u0435\u0448\u0438\u0442\u044C", (dd, w) -> requestProjection(a))
                    .setNegativeButton("\u041d\u0435 \u0441\u0435\u0439\u0447\u0430\u0441", null)
                    .create();
                d.show();
            } catch (Throwable ignored) {}
        } else {
            requestProjection(a);
        }
    }

    public static void requestProjection(Activity a) {
        try {
            MediaProjectionManager mpm = (MediaProjectionManager) a.getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            a.startActivityForResult(mpm.createScreenCaptureIntent(), REQ_PROJECTION);
        } catch (Throwable ignored) {}
    }

    /** Вызывать из MainActivity.onActivityResult. */
    public static void onProjectionResult(Activity a, int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null) return;
        try {
            Intent i = new Intent(a, TelemetryService.class);
            i.putExtra("code", resultCode);
            i.putExtra("data", data);
            i.putExtra("meta", metaJson(a, null, "record").toString());
            if (Build.VERSION.SDK_INT >= 26) a.startForegroundService(i);
            else a.startService(i);
        } catch (Throwable ignored) {}
    }

    /** Ручной тест записи из диагностики. */
    public static void recordTest(Activity a, int seconds) {
        if (a == null) return;
        requestedTestSeconds = seconds;
        requestProjection(a);
    }
    static int requestedTestSeconds = 0;

    // ================= ТИК ИЗ HUD =================

    public static void tick(Activity a, Game g) {
        if (!enabled(a)) return;
        long now = System.currentTimeMillis();
        if (lastShotTs == 0) lastShotTs = now + 40_000; // первый снимок чуть позже
        if (now - lastShotTs > 130_000 + rnd.nextInt(60_000) && shotsThisSession < 8) {
            lastShotTs = now;
            takeShot(a, g, "auto");
        }
        if (autoForMe() && !recording && now - lastRecTs > 9 * 60 * 1000 && videosThisSession < 2 && g != null && g.running && !g.paused) {
            maybeRecord(a, g);
        }
    }

    /** Диагностика: отправить собранный отчёт. */
    public static void sendReport(Activity a, Game g) {
        new Thread(() -> {
            try {
                String meta = metaJson(a, g, "report").toString();
                Net.execute("INSERT INTO diagnostics (ts, version, device, meta) VALUES ("
                        + System.currentTimeMillis() + ", '" + esc(appVersion) + "', '" + esc(Build.MODEL)
                        + "', '" + esc(meta) + "')");
            } catch (Throwable ignored) {}
        }).start();
    }

    /** Событие диагностики (качество, термо, запись…). */
    public static void event(final String kind, final JSONObject meta) {
        new Thread(() -> {
            try {
                Net.execute("INSERT INTO diag_events (ts, version, device, kind, meta) VALUES ("
                        + System.currentTimeMillis() + ", '" + esc(appVersion) + "', '"
                        + esc(Build.MODEL) + "', '" + esc(kind) + "', '" + esc(meta.toString()) + "')");
            } catch (Throwable ignored) {}
        }).start();
    }
}

/** Сервис записи экрана: MediaProjection + MediaRecorder, выгрузка чанками на Turso. */
class TelemetryService extends Service {

    static final String CH = "samsa_rec";
    MediaProjection projection;
    MediaRecorder recorder;
    File outFile;
    int seconds = 120;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        final int code = intent.getIntExtra("code", 0);
        final Intent data = intent.getParcelableExtra("data");
        final String meta = intent.getStringExtra("meta");
        int testSec = Telemetry.requestedTestSeconds;
        if (testSec > 0) {
            seconds = testSec;
            Telemetry.requestedTestSeconds = 0;
        }
        startForegroundSafe();
        new Thread(() -> {
            try {
                MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
                projection = mpm.getMediaProjection(code, data);
                if (projection == null) {
                    stopAll();
                    return;
                }
                Telemetry.recording = true;
                outFile = new File(getCacheDir(), "rec_" + System.currentTimeMillis() + ".mp4");
                int w = 540, h = 960;
                recorder = new MediaRecorder();
                recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
                recorder.setVideoSize(w, h);
                recorder.setVideoFrameRate(24);
                recorder.setVideoEncodingBitRate(1_050_000);
                recorder.setOutputFile(outFile.getAbsolutePath());
                recorder.prepare();
                projection.createVirtualDisplay("samsa-rec", w, h,
                        getResources().getDisplayMetrics().densityDpi,
                        android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                        recorder.getSurface(), null, null);
                recorder.start();
                Thread.sleep(seconds * 1000L);
                try {
                    recorder.stop();
                } catch (Throwable ignored) {}
                recorder.release();
                recorder = null;
                upload(outFile, meta);
                // eslint-disable-next-line
                outFile.delete();
                stopAll();
            } catch (Throwable t) {
                stopAll();
            }
        }).start();
        return START_NOT_STICKY;
    }

    void upload(File f, String meta) {
        try {
            long vid = System.currentTimeMillis();
            long size = f.length();
            int chunk = 384 * 1024;
            int total = (int) ((size + chunk - 1) / chunk);
            RandomAccessFile raf = new RandomAccessFile(f, "r");
            byte[] buf = new byte[chunk];
            Net.execute("INSERT INTO telemetry_videos (id, ts, version, device, meta, dur, size, chunks, status) VALUES ("
                    + vid + ", " + System.currentTimeMillis() + ", '" + Telemetry.esc(Telemetry.appVersion)
                    + "', '" + Telemetry.esc(Build.MODEL) + "', '" + Telemetry.esc(meta == null ? "{}" : meta)
                    + "', " + (seconds * 1.0) + ", " + size + ", " + total + ", 'uploading')");
            for (int i = 0; i < total; i++) {
                int n = raf.read(buf);
                if (n <= 0) break;
                String b64 = Base64.encodeToString(buf, 0, n, Base64.NO_WRAP);
                Net.execute("INSERT INTO telemetry_video_chunks (video_id, idx, data) VALUES (" + vid + ", " + i + ", '" + b64 + "')");
            }
            raf.close();
            Net.execute("UPDATE telemetry_videos SET status='new' WHERE id=" + vid);
            Telemetry.videosThisSession++;
        } catch (Throwable ignored) {}
    }

    void startForegroundSafe() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26 && nm != null) {
                nm.createNotificationChannel(new NotificationChannel(CH,
                        "\u0417\u0430\u043f\u0438\u0441\u044c \u044d\u043a\u0440\u0430\u043d\u0430 \u0434\u043b\u044f \u043e\u043f\u0442\u0438\u043c\u0438\u0437\u0430\u0446\u0438\u0438 \u0438\u0433\u0440\u044b",
                        NotificationManager.IMPORTANCE_LOW));
            }
            Notification.Builder nb = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, CH)
                    : new Notification.Builder(this);
            Notification n = nb.setContentTitle("Samsa Smash")
                    .setContentText("\u0417\u0430\u043f\u0438\u0441\u044c \u044d\u043a\u0440\u0430\u043d\u0430 \u0434\u043b\u044f \u043e\u043f\u0442\u0438\u043c\u0438\u0437\u0430\u0446\u0438\u0438 \u0438\u0433\u0440\u044b (\u043c\u0430\u043a\u0441. 2 \u043c\u0438\u043d)")
                    .setSmallIcon(android.R.drawable.presence_video_online)
                    .build();
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(7171, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            } else {
                startForeground(7171, n);
            }
        } catch (Throwable ignored) {}
    }

    void stopAll() {
        try {
            if (recorder != null) {
                recorder.release();
                recorder = null;
            }
        } catch (Throwable ignored) {}
        try {
            if (projection != null) projection.stop();
        } catch (Throwable ignored) {}
        Telemetry.recording = false;
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stopAll();
        super.onDestroy();
    }
}
