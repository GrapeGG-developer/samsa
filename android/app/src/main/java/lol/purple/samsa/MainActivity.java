package lol.purple.samsa;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class MainActivity extends Activity {

    static final int BG1 = 0xFF16101F, BG2 = 0xFF251B31;
    static final int ACCENT = 0xFFFFA02E, GREEN = 0xFF66BC59, GOLD = 0xFFFFC94A;
    static final int TXT = 0xFFFFF6EA, SUB = 0xFFB8A99A;

    static final String REPO = "GrapeGG-developer/samsa";
    static final String GH_TOKEN = ""; // репозиторий публичный — токен в коде не нужен

    Prefs prefs;
    Audio audio;
    Game game;
    GameView gameView;
    FrameLayout overlay;
    LinearLayout scrMenu, scrMap, scrHud, scrLevel, scrDeath, scrShop, scrFriends, scrSettings, scrProfile, scrChat;
    LinearLayout chatList;
    EditText chatInput;
    TextView mpChip;
    long chatPartnerId = 0;
    String chatPartnerName = "";
    long profileId = 0;
    String profileNick = "";
    int profileColor = 0;
    int mpTick = 0;
    Runnable chatPoll;
    static final int REQ_PICK_AVATAR = 777;
    volatile boolean voiceRec = false;
    volatile boolean voiceCancel = false;
    Thread voiceRecThread;
    ByteArrayOutputStream voiceRecBuf;
    long voiceRecStart;
    TextView voiceRecPill;
    android.media.AudioRecord voiceRecDevice;
    static android.media.AudioTrack voicePlayTrack;
    final Runnable voicePillTick = new Runnable() {
        @Override public void run() {
            if (!voiceRec || voiceRecPill == null) return;
            long sec = (System.currentTimeMillis() - voiceRecStart) / 1000;
            voiceRecPill.setText((voiceCancel ? "\u21A9 \u041e\u0442\u043c\u0435\u043d\u044f\u044e \u00b7 " : "\uD83D\uDD34 \u0417\u0430\u043f\u0438\u0441\u044c ")
                    + (sec / 60) + ":" + String.format(java.util.Locale.ROOT, "%02d", sec % 60)
                    + (voiceCancel ? " \u2014 \u0432\u0435\u0440\u043d\u0438 \u0432\u043f\u0440\u0430\u0432\u043e" : " \u2014 \u043e\u0442\u043f\u0443\u0441\u0442\u0438, \u0447\u0442\u043e\u0431\u044b \u043e\u0442\u043f\u0440\u0430\u0432\u0438\u0442\u044c"));
            overlay.postDelayed(this, 500);
        }
    };
    LinearLayout scrAdmin, adminList, scrBlock, scrPause;
    volatile int myRole = 0;
    volatile boolean adminBuffs = true;
    volatile boolean blockedNow = false;
    String offeredVersion = "";
    TextView menuCoins, shopCoins;
    View damageVignette;
    float lastHpShown = 0;
    long lastVigilAt = 0;
    TextView netBadge;
    boolean netOk = false;
    TextView updatePill;
    String updUrl = "", updVer = "", updNotes = "", updMirrors = "";
    String myFcode = "";
    int menuMode = 0; // 0 — волны, 1 — выживание, 2 — забег
    int menuClass = 0; // 0 новобранец..4 инженер
    int menuChapter = 1;
    int menuHat = 0; // 0 нет, 1 тюбетейка, 2 каляпуш, 3 калфак
    volatile TextView eventTxt;
    boolean campaignSkip = false;

    final java.util.HashMap<Long, Integer> notifiedMsg = new java.util.HashMap<>();
    final java.util.ArrayList<Long> notifiedCalls = new java.util.ArrayList<>();
    AlertDialog currentCallDlg;
    Runnable msgNotifPoll = new Runnable() {
        @Override public void run() {
            if (isFinishing()) return;
            new Thread(() -> {
                try {
                    final org.json.JSONArray rows = Net.unreadSummary();
                    runOnUiThread(() -> {
                        for (int i = 0; i < rows.length(); i++) {
                            try {
                                org.json.JSONObject o = rows.getJSONObject(i);
                                long fid = Long.parseLong(o.optString("from_id", "0"));
                                int n = Integer.parseInt(o.optString("n", "0"));
                                Integer prev = notifiedMsg.get(fid);
                                if (prev != null && n > prev && chatPartnerId != fid) {
                                    Notify.show(MainActivity.this,
                                            o.optString("nickname", "\u0421\u043E\u043E\u0431\u0449\u0435\u043D\u0438\u0435"),
                                            "\u041D\u043E\u0432\u043E\u0435 \u0441\u043E\u043E\u0431\u0449\u0435\u043D\u0438\u0435 (" + n + ")");
                                }
                                notifiedMsg.put(fid, n);
                            } catch (Exception ignored) {}
                        }
                    });
                } catch (Exception ignored) {}
            }).start();
            new Thread(() -> {
                try {
                    final org.json.JSONArray calls = Net.callPoll();
                    runOnUiThread(() -> {
                        for (int i = 0; i < calls.length(); i++) {
                            try {
                                org.json.JSONObject cc = calls.getJSONObject(i);
                                String state = cc.optString("state", "");
                                long to = Long.parseLong(cc.optString("to_id", "0"));
                                long from = Long.parseLong(cc.optString("from_id", "0"));
                                long cid = Long.parseLong(cc.optString("id", "0"));
                                if (!betaAccess() && state.equals("ringing") && to == Net.myId) {
                                    CallManager.declineCall(cid);
                                    continue;
                                }
                                if (state.equals("ringing") && to == Net.myId && from != Net.myId
                                        && !CallManager.active && !notifiedCalls.contains(cid)
                                        && (currentCallDlg == null || !currentCallDlg.isShowing())) {
                                    notifiedCalls.add(cid);
                                    incomingCallDialog(cid, from, cc.optString("nickname", "\u0418\u0433\u0440\u043E\u043A"));
                                }
                            } catch (Exception ignored) {}
                        }
                    });
                } catch (Exception ignored) {}
            }).start();
            overlay.postDelayed(this, 4000);
        }
    };

    void incomingCallDialog(final long cid, final long fromId, final String nick) {
        try {
            LinearLayout body = dialogBody(" \u0412\u0445\u043E\u0434\u044F\u0449\u0438\u0439 \u0437\u0432\u043E\u043D\u043E\u043A", nick + " \u0437\u0432\u043E\u043D\u0438\u0442 \u0442\u0435\u0431\u0435");
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView acc = shopBtn(" \u041E\u0442\u0432\u0435\u0442\u0438\u0442\u044C ", GREEN, 0xFF1B1226, v -> {
                audio.play("click");
                CallManager.acceptCall(cid, fromId, nick);
                Notify.show(this, "\u0417\u0432\u043E\u043D\u043E\u043A", "\u041D\u0430 \u0441\u0432\u044F\u0437\u0438 \u0441 " + nick);
                toast("\u041D\u0430 \u0441\u0432\u044F\u0437\u0438 \u0441 " + nick);
                if (currentCallDlg != null) currentCallDlg.dismiss();
            });
            row.addView(acc);
            TextView dec = shopBtn(" \u041E\u0442\u043A\u043B\u043E\u043D\u0438\u0442\u044C ", 0x33FF6B7A, 0xFFFF6B7A, v -> {
                audio.play("click");
                CallManager.declineCall(cid);
                if (currentCallDlg != null) currentCallDlg.dismiss();
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.leftMargin = dp(8);
            row.addView(dec, dlp);
            body.addView(row);
            currentCallDlg = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
            currentCallDlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            currentCallDlg.show();
            audio.play("level");
        } catch (Exception ignored) {}
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        try {
            if (requestCode == Telemetry.REQ_PROJECTION) Telemetry.onProjectionResult(this, resultCode, data);
            if (requestCode == REQ_PICK_AVATAR && resultCode == RESULT_OK && data != null && data.getData() != null) {
                android.graphics.Bitmap src = android.graphics.BitmapFactory.decodeStream(
                        getContentResolver().openInputStream(data.getData()));
                if (src != null) {
                    int sz = Math.min(src.getWidth(), src.getHeight());
                    android.graphics.Bitmap sq = android.graphics.Bitmap.createBitmap(src,
                            (src.getWidth() - sz) / 2, (src.getHeight() - sz) / 2, sz, sz);
                    android.graphics.Bitmap small = android.graphics.Bitmap.createScaledBitmap(sq, 96, 96, true);
                    java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                    small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 72, bos);
                    final String b64 = android.util.Base64.encodeToString(bos.toByteArray(), android.util.Base64.NO_WRAP);
                    prefs.setCustomAvatar(b64);
                    new Thread(() -> {
                        try { Net.execute("UPDATE players SET avatar = ? WHERE id = ?", "img:" + b64, Net.myId); } catch (Exception ignored) {}
                    }).start();
                    toast("Аватарка обновлена!");
                }
            }
        } catch (Throwable ignored) {}
    }

    void openDiagnostics() {
        LinearLayout body = dialogBody("📊 Диагностика", "Данные помогают оптимизировать игру");
        Runtime rt = Runtime.getRuntime();
        long used = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        long max = rt.maxMemory() / (1024 * 1024);
        StringBuilder sb = new StringBuilder();
        sb.append("Версия: ").append(versionLabel()).append("\n");
        sb.append("Устройство: ").append(android.os.Build.MODEL).append(" · API ").append(android.os.Build.VERSION.SDK_INT).append("\n");
        sb.append("FPS: ").append(String.format(java.util.Locale.US, "%.1f", fpsAvg)).append("\n");
        sb.append("Память: ").append(used).append(" / ").append(max).append(" МБ\n");
        sb.append("Качество: ").append(game != null ? game.qualityCap : 0).append("\n");
        sb.append("Термостатус: ").append(Telemetry.thermalStatus()).append(" (0-6)\n");
        sb.append("Запись: ").append(Telemetry.enabled(this) ? "включена" : "выключена");
        if (Telemetry.recording) sb.append(" · ИДЁТ ЗАПИСЬ");
        sb.append("\nСкриншотов за сессию: ").append(Telemetry.shotsThisSession)
          .append(", записей: ").append(Telemetry.videosThisSession);
        body.addView(tx(sb.toString(), 12.5f, TXT, false));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rp.topMargin = dp(14);
        LinearLayout.LayoutParams rp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rp2.topMargin = dp(14);
        rp2.leftMargin = dp(6);
        LinearLayout.LayoutParams rp3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rp3.topMargin = dp(14);
        rp3.leftMargin = dp(6);
        row.addView(shopBtn(" 📤 Отчёт ", GOLD, 0xFF1B1226, v -> {
            audio.play("click");
            Telemetry.sendReport(this, game);
            toast("Отчёт отправлен");
        }), rp);
        row.addView(shopBtn(" 📷 Скриншот ", ACCENT, 0xFF1B1226, v -> {
            audio.play("click");
            Telemetry.takeShot(this, game, "manual");
            toast("Скриншот отправлен");
        }), rp2);
        row.addView(shopBtn(" 🎬 30 сек ", 0x33FFFFFF, TXT, v -> {
            audio.play("click");
            Telemetry.recordTest(this, 30);
            toast("Запись 30 секунд");
        }), rp3);
        body.addView(row);
        AlertDialog dd = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        dd.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        showDlg(dd);
    }

    void applyOrientation() {
        try {
            boolean land = prefs.landscape() && prefs.channel().equals("pilot");
            setRequestedOrientation(land
                    ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        } catch (Exception ignored) {}
    }

    void startNotifPoll() {
        overlay.removeCallbacks(msgNotifPoll);
        overlay.post(msgNotifPoll);
    }
    volatile String serverWhatsNew = "";
    TextView hudHp, hudXp, hudWave, hudCoins, hudLevel, hudWeapon;
    View hpFill, xpFill;
    int lastHpState = -1;
    static boolean showFps = false;
    LinearLayout levelCards, deathStats, shopList, friendsList;
    TextView deathTitle;
    TextView waveBanner;
    Typeface fontReg, fontBold;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = getWindow();
        w.setStatusBarColor(BG1);
        w.setNavigationBarColor(BG1);
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        fontReg = Typeface.createFromAsset(getAssets(), "fonts/glyde_sans_regular.ttf");
        fontBold = Typeface.createFromAsset(getAssets(), "fonts/glyde_sans_semibold.ttf");

        prefs = new Prefs(this);
        applyFullscreen();
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        audio = new Audio(this);
        if (game != null) game.audio = audio;
        audio.setVolumes(prefs.volSfx() / 100f, prefs.volMus() / 100f);
        audio.enabled = prefs.sound();
        game = new Game();
        game.audio = audio;
        game.weapon = prefs.weapon();
        game.wskin = prefs.wskin();
        game.qualityCap = prefs.quality() == 1 ? 500 : 180;
        game.listener = new Game.Listener() {
            @Override public void onLevelUp(final List<Integer> offers) {
                runOnUiThread(() -> showLevelUp(offers));
            }
            @Override public void onDeath() {
                runOnUiThread(MainActivity.this::showDeath);
            }
            @Override public void onWave(final int wave) {
                runOnUiThread(() -> {
                    String bn;
                    if (game.gameMode == 3 && wave == game.chapterWaves()) {
                        bn = "⚠ " + (game.chapter == 1 ? "КРУАСАН-ТИРАН!" : "ХАЧАПУРИ-ХОЗЯИН!");
                    } else if (game.gameMode == 3) {
                        bn = "Волна " + wave;
                    } else {
                        bn = wave % 20 == 15 ? "⚠ Волна " + wave + " — ХАЧАПУРИ-ХОЗЯИН!"
                                : wave % 10 == 5 ? "⚠ Волна " + wave + " — КРУАСАН-ТИРАН!"
                                : wave % 10 == 0 ? "⚠ Волна " + wave + " — МЕГА-БОСС!"
                                : wave % 5 == 0 ? "⚠ Волна " + wave + " — САМСА-БОСС!"
                                : "Волна " + wave + " · бонус за пройденную";
                    }
                    showBanner(bn);
                });
            }
            @Override public void onWaveCleared(final int wave) {
                try {
                    long todayQ = System.currentTimeMillis() / 86400000L;
                    if (prefs.lastQuestDay() != todayQ) { prefs.setWavesToday(0); prefs.setLastQuestDay(todayQ); }
                    prefs.setWavesToday(prefs.wavesToday() + 1);
                    if (prefs.wavesToday() == 3) {
                        prefs.setCoins(prefs.coins() + 250);
                        runOnUiThread(() -> toast(" \u0415\u0436\u0435\u0434\u043D\u0435\u0432\u043A\u0430: 3 \u0432\u043E\u043B\u043D\u044B \u0437\u0430 \u0434\u0435\u043D\u044C \u2014 +250 \u043C\u043E\u043D\u0435\u0442!"));
                    }
                } catch (Exception ignored) {}
                runOnUiThread(() -> {
                    if (game.gameMode == 2) {
                        if (game.runWon) showVictory();
                        else showBanner("✅ Волна " + wave + " пройдена!");
                    } else if (game.gameMode == 3) {
                        if (game.runWon) showCampaignWin();
                        else showBanner("✅ Волна " + wave + " пройдена!");
                    } else {
                        showBanner("✅ Волна " + wave + " пройдена! Торговец прибыл · бонус монет");
                    }
                });
            }
            @Override public void onHurt() {
                runOnUiThread(() -> {
                    if (prefs.vibra()) {
                        Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                        if (v != null) {
                            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(45, 120));
                            else v.vibrate(45);
                        }
                    }
                });
            }
            @Override public void onSound(final String name) {
                if (audio.enabled) audio.play(name);
            }
        };

        Net.init(this);
        new Thread(() -> {
            try { Net.registerSync(this); Net.refreshFromServer(); } catch (Exception ignored) {}
        }).start();
        new Thread(() -> {
            while (true) {
                try { Thread.sleep(15000); } catch (Exception e) { return; }
                try {
                    Net.registerSync(MainActivity.this);
                    Net.pushClientState(prefs.coins(), versionName() + " (" + buildNumber() + ")");
                    pullMyState();
                } catch (Exception ignored) {}
            }
        }).start();
        gameView = new GameView(this, game);
        Telemetry.init(this, gameView);

        // === автодетектор вылетов + серверные таблицы ===
        new Thread(() -> {
            try {
                Net.execute("CREATE TABLE IF NOT EXISTS crashes (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, version TEXT, device TEXT, error TEXT, stack TEXT)");
                Net.execute("CREATE TABLE IF NOT EXISTS telemetry (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, version TEXT, device TEXT, fps REAL, mem_mb INTEGER, quality INTEGER)");
                Net.execute("CREATE TABLE IF NOT EXISTS broadcasts (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, type TEXT, content TEXT, url TEXT)");
                Net.execute("CREATE TABLE IF NOT EXISTS config (keyy TEXT PRIMARY KEY, value TEXT)");
                try { Net.execute("ALTER TABLE players ADD COLUMN avatar TEXT"); } catch (Exception ignored) {}
            } catch (Exception ignored) {}
        }).start();
        Thread.setDefaultUncaughtExceptionHandler((thr, ex) -> {
            try {
                java.io.StringWriter sw = new java.io.StringWriter();
                ex.printStackTrace(new java.io.PrintWriter(sw));
                String st = sw.toString();
                if (st.length() > 1400) st = st.substring(0, 1400);
                final String e1 = (ex.getClass().getName() + ": " + String.valueOf(ex.getMessage())).replace("'", "").replace("\"", "");
                final String e2 = st.replace("'", "").replace("\"", "");
                final String vv = versionName() + " (" + buildNumber() + ")";
                Thread t2 = new Thread(() -> {
                    try {
                        Net.execute("CREATE TABLE IF NOT EXISTS crashes (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, version TEXT, device TEXT, error TEXT, stack TEXT)");
                        Net.execute("INSERT INTO crashes (ts, version, device, error, stack) VALUES (" + System.currentTimeMillis() + ", '" + vv + "', '" + android.os.Build.MODEL.replace("'", "") + "', '" + e1 + "', '" + e2 + "')");
                    } catch (Exception ignored) {}
                });
                t2.start();
                t2.join(2500);
            } catch (Exception ignored) {}
            try { android.os.Process.killProcess(android.os.Process.myPid()); } catch (Exception ignored) {}
            System.exit(1);
        });

        demoGame = new Game();
        game.spawnMult = prefs.cfgSpawnMult();
        demoGame.spawnMult = prefs.cfgSpawnMult();
        demoGame.demo = true;
        demoGame.weapon = "fork";
        demoGame.wskin = "classic";
        demoGame.start(0);
        gameView.renderer.game = demoGame;
        lol.purple.samsa.Renderer.assets = getAssets();
        FrameLayout root = new FrameLayout(this);
        root.addView(gameView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay = new FrameLayout(this);
        joyView = new JoystickView(this, game);
        root.addView(joyView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        damageVignette = new View(this);
        damageVignette.setBackground(new android.graphics.drawable.BitmapDrawable(getResources(), vignetteBitmap()));
        damageVignette.setAlpha(0f);
        addContentView(damageVignette, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        buildScreens();
        showMenu();
        if (!prefs.eulaAccepted()) showEula();
        checkUpdates(true);
        if (!versionName().equals(prefs.lastSeenVer())) {
            try {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS",
                        "android.permission.RECORD_AUDIO"}, 777);
            } else if (android.os.Build.VERSION.SDK_INT >= 23) {
                requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, 777);
            }
        } catch (Exception ignored) {}
        Notify.init(this);
        applyOrientation();
        prefetchWhatsNew();
            getWindow().getDecorView().postDelayed(this::showWhatsNew, 1000);
        }
    }

    // ---------- экраны ----------

    void buildScreens() {
        scrMenu = screen();
        scrMap = screen();
        scrHud = screen();
        scrLevel = screen();
        scrDeath = screen();
        scrShop = screen();
        scrFriends = screen();
        scrProfile = screen();
        scrChat = screen();
        scrAdmin = screen();
        scrBlock = screen();
        scrPause = screen();
        scrSettings = screen();

        buildMenu();
        buildMapSelect();
        buildHud();
        buildLevel();
        buildDeath();
        buildShop();
        buildFriends();
        buildAdmin();
        buildBlock();
        buildPause();
        buildSettings();

        waveBanner = tx("", 26, GOLD, true);
        waveBanner.setGravity(Gravity.CENTER);
        waveBanner.setAlpha(0f);
        overlay.addView(waveBanner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(120), Gravity.CENTER));
    }

    LinearLayout screen() {
        LinearLayout s = new LinearLayout(this);
        s.setOrientation(LinearLayout.VERTICAL);
        s.setVisibility(View.GONE);
        overlay.addView(s, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return s;
    }

    String curScrName = "menu";
    final java.util.ArrayList<String> navHist = new java.util.ArrayList<>();
    boolean navSuppress = false;

    String scrNameOf(LinearLayout v) {
        if (v == scrMap) return "map";
        if (v == scrShop) return "shop";
        if (v == scrFriends) return "friends";
        if (v == scrSettings) return "settings";
        if (v == scrProfile) return "profile";
        if (v == scrChat) return "chat";
        if (v == scrAdmin) return "admin";
        if (v == scrHud) return "hud";
        if (v == scrPause) return "pause";
        if (v == scrLevel) return "level";
        if (v == scrDeath) return "death";
        if (v == scrBlock) return "block";
        return "menu";
    }

    boolean isMenuScr(String n) {
        return n.equals("menu") || n.equals("map") || n.equals("shop") || n.equals("friends")
                || n.equals("settings") || n.equals("profile") || n.equals("chat") || n.equals("admin");
    }

    LinearLayout screenByName(String n) {
        switch (n) {
            case "map": return scrMap;
            case "shop": return scrShop;
            case "friends": return scrFriends;
            case "settings": return scrSettings;
            case "profile": return scrProfile;
            case "chat": return scrChat;
            case "admin": return scrAdmin;
            default: return scrMenu;
        }
    }

    void showOnly(LinearLayout target) {
        try {
            String nx = scrNameOf(target);
            boolean wasMenu = isMenuScr(curScrName);
            if (!navSuppress && isMenuScr(nx) && wasMenu && !nx.equals(curScrName) && !nx.equals("menu")) {
                if (!navHist.isEmpty() && navHist.get(navHist.size() - 1).equals(curScrName)) {
                    // уже записано
                } else {
                    navHist.add(curScrName);
                }
            }
            if (nx.equals("menu")) navHist.clear();
            curScrName = nx;
        } catch (Exception ignored) {}
        try {
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null && getCurrentFocus() != null) imm.hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
        } catch (Exception ignored) {}
        if (gameView != null && gameView.renderer != null) {
            boolean menuMode = (target == scrMenu || target == scrMap);
            gameView.renderer.game = menuMode ? demoGame : game;
            try {
                android.view.SurfaceHolder hh = gameView.getHolder();
                if (menuMode && !menuBlurOn) {
                    menuBlurOn = true;
                    hh.setFixedSize(getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? 750 : 420, getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? 420 : 750);
                } else if (!menuMode && menuBlurOn) {
                    menuBlurOn = false;
                    hh.setFixedSize(Math.max(getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? 1280 : 720, gameView.getWidth()), Math.max(getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? 720 : 1280, gameView.getHeight()));
                }
            } catch (Exception ignored) {}
        }
        LinearLayout[] all = {scrMenu, scrMap, scrHud, scrLevel, scrDeath, scrShop, scrFriends, scrSettings, scrProfile, scrChat, scrAdmin, scrBlock, scrPause};
        for (LinearLayout s : all) s.setVisibility(s == target ? View.VISIBLE : View.GONE);
        if (target != scrHud) game.firing = false;
        // анимация появления экрана
        target.setAlpha(0f);
        target.setTranslationY(dp(18));
        if (target == scrLevel) target.setRotationX(12f);
        target.animate().alpha(1f).translationY(0f).rotationX(0f).setDuration(161).start();
        // стаггер-анимация элементов меню и паузы
        try {
            if ((target == scrMenu || target == scrPause) && target.getChildCount() > 0) {
                ViewGroup col = (ViewGroup) (target.getChildAt(0) instanceof ViewGroup ? target.getChildAt(0) : target);
                for (int ci2 = 0; ci2 < col.getChildCount(); ci2++) {
                    View ch = col.getChildAt(ci2);
                    ch.setAlpha(0f);
                    ch.setTranslationY(dp(22));
                    ch.animate().alpha(1f).translationY(0f).setStartDelay(40 + ci2 * 55L).setDuration(173).start();
                }
            }
        } catch (Exception ignored) {}
        // демо за меню / кино-режим: скрываем весь игровой UI
        if (gameView != null && gameView.renderer != null) {
            boolean menuMode2 = (target == scrMenu || target == scrMap);
            gameView.renderer.cleanHud3D = menuMode2 || cinemaMode;
        }
        if (joyView != null) {
            joyView.setVisibility((target == scrHud && !cinemaMode) ? View.VISIBLE : View.GONE);
        }
        if (cinemaMode && target == scrHud) scrHud.setVisibility(View.GONE);
        ensureCinemaRestore();
        if (cinemaRestore != null) cinemaRestore.setVisibility(cinemaMode ? View.VISIBLE : View.GONE);
    }

    void ensureCinemaRestore() {
        if (cinemaRestore != null) return;
        try {
            cinemaRestore = new View(this);
            cinemaRestore.setOnClickListener(v2 -> {
                cinemaMode = false;
                cinemaRestore.setVisibility(View.GONE);
                if (joyView != null && game != null && game.running) joyView.setVisibility(View.VISIBLE);
                if (scrHud != null && game != null && game.running) scrHud.setVisibility(View.VISIBLE);
                if (gameView != null && gameView.renderer != null) gameView.renderer.cleanHud3D = false;
                toast("\u0418\u043D\u0442\u0435\u0440\u0444\u0435\u0439\u0441 \u0432\u043E\u0437\u0432\u0440\u0430\u0449\u0451\u043D");
            });
            FrameLayout.LayoutParams flp2 = new FrameLayout.LayoutParams(dp(110), dp(110));
            ((ViewGroup) getWindow().getDecorView()).addView(cinemaRestore, flp2);
        } catch (Exception ignored) {}
    }

    void openDonate() {
        try {
            startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://pay.cloudtips.ru/p/c9e9cb6d")));
        } catch (Exception e) {
            toast("pay.cloudtips.ru/p/c9e9cb6d");
        }
    }

    void buildMenu() {
        android.graphics.drawable.GradientDrawable scrim = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xA6140C24, 0xC8140C24});
        android.graphics.Bitmap mbb = texBmp("ui_bg");
        if (mbb != null) {
            TexBg tbg = new TexBg(mbb, 0, 0, 0, 0, 0);
            tbg.setAlpha(64);
            scrMenu.setBackground(new android.graphics.drawable.LayerDrawable(
                    new android.graphics.drawable.Drawable[]{scrim, tbg}));
        } else {
            scrMenu.setBackground(scrim);
        }
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(20), dp(18), dp(20), dp(12));
        scrMenu.addView(c, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        {
            LinearLayout evTop = new LinearLayout(this);
            evTop.setOrientation(LinearLayout.HORIZONTAL);
            evTop.setGravity(Gravity.END);
            TextView evBtn = shopBtn(iconIco("icon_flag.png", " ГОЛОСОВАНИЕ"), GOLD, 0xFF1B1226, v -> {
                audio.play("click");
                voteDialog();
            });
            evBtn.setShadowLayer(14, 0, 0, 0x88FFC24B);
            evTop.addView(evBtn);
            LinearLayout.LayoutParams etlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            etlp.bottomMargin = dp(4);
            c.addView(evTop, 0, etlp);
        }

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.logo);
        logo.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) {
                o.setOval(0, 0, v.getWidth(), v.getHeight());
            }
        });
        logo.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(76), dp(76));
        lp.bottomMargin = dp(6);
        c.addView(logo, lp);
        logo.setOnClickListener(v -> onLogoTap(logo));

        c.addView(center("SAMSA SMASH", 26, TXT, true));
        TextView sub = tx("Powered by GrapeScript", 14.5f, SUB, false);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        slp.bottomMargin = dp(8);
        c.addView(sub, slp);

        LinearLayout verRow = new LinearLayout(this);
        verRow.setOrientation(LinearLayout.HORIZONTAL);
        verRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView vBig = tx(versionLabel(), 13f, TXT, true);
        vBig.setShadowLayer(12, 0, 0, 0x66FFB347);
        verRow.addView(vBig);
        vBig.setOnClickListener(v -> onVersionTap());
        verRow.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.bottomMargin = dp(2);
        c.addView(verRow, 2, vlp);

        TextView meta = tx("лучшая волна: " + prefs.bestWave(), 11.5f, SUB, false);
        meta.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.bottomMargin = dp(8);
        c.addView(meta, mlp);

        TextView aiTip = tx(aiTipOfTheDay(), 11.5f, SUB, false);
        aiTip.setGravity(Gravity.CENTER);
        aiTip.setPadding(dp(12), dp(4), dp(12), dp(4));
        LinearLayout.LayoutParams ailp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ailp.bottomMargin = dp(6);
        c.addView(aiTip, ailp);

        menuCoins = tx(coinText("@c  Самса: " + prefs.coins() + "   ·   \u25C6 " + prefs.gems()), 13.5f, GOLD, true);
        menuCoins.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp2.bottomMargin = dp(8);
        c.addView(menuCoins, clp2);
        updatePill = tx("⬆ Доступно обновление!", 12.5f, 0xFF1B1226, true);
        updatePill.setGravity(Gravity.CENTER);
        updatePill.setBackground(solidTex(GOLD, dp(14)));
        updatePill.setPadding(dp(18), dp(10), dp(18), dp(10));
        updatePill.setVisibility(View.GONE);
        LinearLayout.LayoutParams uplp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        uplp.bottomMargin = dp(6);
        c.addView(updatePill, uplp);
        updatePill.setOnClickListener(v -> {
            audio.play("click");
            if (!updVer.isEmpty()) showUpdateDialog(updVer, updNotes, updUrl);
        });

        // === ИВЕНТ-КАРТОЧКА: голосование за обнову + что нового + топ ===
        {
            LinearLayout ev = card();
            ev.setOrientation(LinearLayout.VERTICAL);
            ev.addView(tx("\u26C1 \u0418\u0412\u0415\u041D\u0422 \u00B7 \u0413\u041E\u041B\u041E\u0421\u041E\u0412\u0410\u041D\u0418\u0415 \u0417\u0410 \u041E\u0411\u041D\u041E\u0412\u0423", 11.5f, GOLD, true));
            eventTxt = tx("Голосование открыто! Твой голос решает, что появится в игре следующим.", 12f, TXT, false);
            LinearLayout.LayoutParams etlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            etlp.topMargin = dp(4); etlp.bottomMargin = dp(8);
            ev.addView(eventTxt, etlp);
            LinearLayout evRow = new LinearLayout(this);
            evRow.setOrientation(LinearLayout.HORIZONTAL);
            TextView voteB = shopBtn("  Голосовать  ", GOLD, 0xFF1B1226, v -> {
                audio.play("click");
                voteDialog();
            });
            evRow.addView(voteB, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView newsB = shopBtn("  Что нового  ", 0x2A6FB7FF, 0xFF9FC4FF, v -> {
                audio.play("click");
                changelogDialog();
            });
            evRow.addView(newsB, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            ev.addView(evRow);
            TextView topB = shopBtn(iconIco("icon_crown.png", " Топ игроков"), 0x2AFFFFFF, TXT, v -> {
                audio.play("click");
                openLeaderboard();
            });
            LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tblp.topMargin = dp(7);
            ev.addView(topB, tblp);
            LinearLayout.LayoutParams evlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            evlp.bottomMargin = dp(8);
            c.addView(ev, evlp);
        }

        // === фидбек (только пилот/тестер) ===
        if (!prefs.channel().equals("stable")) {
            LinearLayout fb = card();
            fb.setOrientation(LinearLayout.VERTICAL);
            fb.addView(tx("ФИДБЕК РАЗРАБОТЧИКАМ  ·  " + channelLabel().toUpperCase(), 11.5f, ACCENT, true));
            final EditText fbIn = new EditText(this);
            fbIn.setHint("баги, идеи, доработки по этой версии\u2026");
            fbIn.setHintTextColor(0x55FFFFFF);
            fbIn.setTextColor(TXT);
            fbIn.setTextSize(13);
            fbIn.setSingleLine(false);
            fbIn.setMaxLines(3);
            fbIn.setPadding(dp(14), dp(8), dp(14), dp(8));
            fbIn.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
            fb.addView(fbIn, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView fbSend = shopBtn("Отправить фидбек", ACCENT, 0xFF1B1226, v -> {
                audio.play("click");
                final String txt = fbIn.getText().toString().trim();
                if (txt.isEmpty()) { toast("Напиши что-нибудь"); return; }
                fbIn.setText("");
                new Thread(() -> {
                    try {
                        Net.sendFeedback(versionName(), txt);
                        runOnUiThread(() -> toast("Спасибо! Фидбек отправлен"));
                    } catch (Exception e) {
                        runOnUiThread(() -> toast("Не отправилось — нет сети"));
                    }
                }).start();
            });
            LinearLayout.LayoutParams fbp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            fbp.topMargin = dp(8);
            fb.addView(fbSend, fbp);
            LinearLayout.LayoutParams fblp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            fblp.leftMargin = dp(26); fblp.rightMargin = dp(26); fblp.bottomMargin = dp(8);
            c.addView(fb, fblp);
        }

        if (betaAccess()) {
            TextView tchip = tx(" \u0422\u0415\u0421\u0422\u0415\u0420-\u0421\u0411\u041E\u0420\u041A\u0410 ", 10.5f, 0xFF1B1226, true);
            tchip.setBackground(solidTex(GOLD, dp(10)));
            tchip.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tcp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tcp.bottomMargin = dp(6);
            c.addView(tchip, tcp);
        }
        // === игровой расклад как в Archero: В БОЙ по центру снизу ===
        View menuSpacer = new View(this);
        c.addView(menuSpacer, new LinearLayout.LayoutParams(1, 0, 1f));

        LinearLayout rowTop = new LinearLayout(this);
        rowTop.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(8);
                rowTop.addView(menuBtnSm(iconIco("icon_shop.png", "Магазин"), 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            refreshShop();
            refreshCoinsLabels();
            showOnly(scrShop);
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        rowTop.addView(menuBtnSm(iconIco("icon_players.png", "Друзья"), 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            refreshFriends();
            showOnly(scrFriends);
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        c.addView(rowTop, rlp);

        TextView playBtn = tx(iconIco("icon_play.png", "В БОЙ"), 19f, 0xFFFFFFFF, true);
        playBtn.setGravity(Gravity.CENTER);
        GradientDrawable pgb = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFFFFB347, 0xFFFF8A3D});
        pgb.setCornerRadius(dp(26));
        playBtn.setBackground(pgb);
        liveGradient(pgb, 0xFFFFB347, 0xFFFF8A3D);
        playBtn.setPadding(dp(26), dp(15), dp(26), dp(15));
        playBtn.setOnClickListener(v -> {
            audio.play("click");
            startGame();
        });
        pressFx(playBtn);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.leftMargin = dp(26);
        plp.rightMargin = dp(26);
        plp.topMargin = dp(6);
        plp.bottomMargin = dp(12);
        c.addView(playBtn, plp);
        try {
            android.animation.ValueAnimator pulse = android.animation.ValueAnimator.ofFloat(1f, 1.045f);
            pulse.setDuration(558);
            pulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            pulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            pulse.addUpdateListener(a2 -> {
                float v2 = (float) a2.getAnimatedValue();
                playBtn.setScaleX(v2);
                playBtn.setScaleY(v2);
            });
            pulse.start();
        } catch (Exception ignored) {}

        LinearLayout rowBottom = new LinearLayout(this);
        rowBottom.setOrientation(LinearLayout.HORIZONTAL);
        rowBottom.addView(menuBtnSm(iconIco("icon_load.png", "Загрузка"), 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            loadSlotDialog();
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        rowBottom.addView(menuBtnSm(iconIco("icon_settings.png", "Настройки"), 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            showOnly(scrSettings);
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        rowBottom.addView(menuBtnSm(iconIco("icon_support.png", "Поддержать"), 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            openDonate();
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        c.addView(rowBottom);
    }

    void buildMapSelect() {
        scrMap.setBackground(orbsBg());
        LinearLayout head = header("\u25B6 Выбор карты");
        scrMap.addView(head);
        final TextView modeBtn = shopBtn(menuMode == 1 ? " Режим: ВЫЖИВАНИЕ " : menuMode == 2 ? " Режим: ЗАБЕГ " : menuMode == 3 ? " Режим: КАМПАНИЯ " : " Режим: ВОЛНЫ ",
                menuMode == 3 ? 0xFFB48CFF : menuMode == 2 ? 0xFFFF8C42 : menuMode == 1 ? GOLD : ACCENT, 0xFF1B1226, v -> {
            audio.play("click");
            menuMode = (menuMode + 1) % 4;
            scrMap.removeAllViews();
            buildMapSelect();
            showOnly(scrMap);
        });
        final TextView classBtn = shopBtn("  Класс: " + Game.CLASS_NAMES[menuClass] + " ",
                0xFF6FB7FF, 0xFF1B1226, v -> {
            audio.play("click");
            menuClass = (menuClass + 1) % 5;
            scrMap.removeAllViews();
            buildMapSelect();
            showOnly(scrMap);
        });
        LinearLayout.LayoutParams cblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cblp.leftMargin = dp(18); cblp.rightMargin = dp(18); cblp.bottomMargin = dp(4);
        scrMap.addView(classBtn, cblp);
        TextView clsDesc = tx("  " + Game.CLASS_DESCS[menuClass], 12, SUB, false);
        LinearLayout.LayoutParams cdlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cdlp.leftMargin = dp(22); cdlp.bottomMargin = dp(8);
        scrMap.addView(clsDesc, cdlp);
        LinearLayout.LayoutParams mblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mblp.leftMargin = dp(18); mblp.rightMargin = dp(18); mblp.topMargin = dp(4); mblp.bottomMargin = dp(6);
        scrMap.addView(modeBtn, mblp);
        final TextView diffBtn = shopBtn("  Сложность: " + (prefs.diff() == 0 ? "ЛЁГКИЙ" : prefs.diff() == 2 ? "СЛОЖНЫЙ" : "ОБЫЧНЫЙ") + "  ",
                prefs.diff() == 0 ? 0xFF7FE07F : prefs.diff() == 2 ? 0xFFFF7B7B : ACCENT, 0xFF1B1226, v -> {
            audio.play("click");
            prefs.setDiff((prefs.diff() + 1) % 3);
            buildMapSelect();
        });
        LinearLayout.LayoutParams dbp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dbp.topMargin = dp(8);
        scrMap.addView(diffBtn, dbp);
        final TextView hatBtn = shopBtn("  Шляпа: " + (menuHat == 1 ? "ТЮБЕТЕЙКА" : menuHat == 2 ? "КАЛЯПУШ" : menuHat == 3 ? "КАЛФАК" : "НЕТ") + "  ",
                0x2AFFC24B, GOLD, v -> {
            audio.play("click");
            menuHat = (menuHat + 1) % 4;
            buildMapSelect();
        });
        LinearLayout.LayoutParams hbp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hbp.topMargin = dp(8);
        scrMap.addView(hatBtn, hbp);
        if (betaAccess()) {
            TextView mpBtn = shopBtn(" \uD83D\uDC65 \u0421\u043E\u0432\u043C\u0435\u0441\u0442\u043D\u0430\u044F \u0438\u0433\u0440\u0430 (\u0431\u0435\u0442\u0430) ", 0x33FFFFFF, TXT, v -> {
                audio.play("click");
                mpJoinDialog();
            });
            LinearLayout.LayoutParams mplp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mplp.leftMargin = dp(18); mplp.rightMargin = dp(18); mplp.bottomMargin = dp(6);
            scrMap.addView(mpBtn, mplp);
        }
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(18), dp(8), dp(18), dp(40));
        sv.addView(list);
        scrMap.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final String[][] MAPS = {
                {"\u25CF  Кухня", "Тёплый кафель, столы-препятствия"},
                {"\u25CF  Подвал", "Мрачный камень, ящики"},
                {"\u25CF  Зал", "Паркет и колонны"},
                {"\u25CF  Космос", "Звёздный пол, тёмная бездна"},
                {"\u25CF  Пустыня", "Тёплый песок, горы вокруг"},
                {"\u25CF  Парк", "Зелёная трава, деревья вокруг"},
                {"\u25CF  Лава", "Раскалённый пол, огненные горы"},
        };
        for (int i = 0; i < MAPS.length; i++) {
            final int mapId = i;
            LinearLayout card = card();
            list.addView(card);
            card.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout mid = new LinearLayout(this);
            mid.setOrientation(LinearLayout.VERTICAL);
            mid.addView(tx(MAPS[i][0], 16, TXT, true));
            TextView d = tx(MAPS[i][1], 12.5f, SUB, false);
            d.setPadding(0, dp(4), 0, 0);
            mid.addView(d);
            card.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView go = shopBtn("Играть", ACCENT, 0xFF1B1226, v -> {
                audio.play("click");
                startGame(mapId);
            });
            card.addView(go);
        }
    }

    boolean bgPaused = false;

    void buildHud() {
        scrHud.setPadding(dp(14), dp(12), dp(14), dp(14));

        // верх: волна, монеты, меню
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout wavePill = new LinearLayout(this);
        wavePill.setBackground(pillTex2("ui_chip_wave", 0xB320162F, dp(999)));
        wavePill.setPadding(dp(14), dp(7), dp(14), dp(7));
        hudWave = tx("Волна 1", 14.5f, GOLD, true);
        wavePill.addView(hudWave);
        top.addView(wavePill);
        mpChip = tx("", 12, ACCENT, true);
        mpChip.setVisibility(View.GONE);
        LinearLayout.LayoutParams mcp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mcp.leftMargin = dp(8);
        top.addView(mpChip, mcp);
        top.addView(new LinearLayout(this), new LinearLayout.LayoutParams(0, 1, 1f));
        LinearLayout coinPill = new LinearLayout(this);
        coinPill.setBackground(pillTex2("ui_chip_dots", 0xB34A3410, dp(999)));
        coinPill.setPadding(dp(14), dp(7), dp(14), dp(7));
        hudCoins = tx("\u2666 0", 17f, GOLD, true);
        coinPill.addView(hudCoins);
        top.addView(coinPill);
        TextView menu = tx("   \u2630", 19, TXT, true);
        menu.setOnClickListener(v -> {
            audio.play("click");
            game.paused = true;
            showOnly(scrPause);
        });
        top.addView(menu);
        scrHud.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));

        // кнопка не нужна — торговец открывается сам при подходе

        // здоровье в стеклянной карточке
        LinearLayout hpCard = new LinearLayout(this);
        hpCard.setOrientation(LinearLayout.HORIZONTAL);
        hpCard.setGravity(Gravity.CENTER_VERTICAL);
        hpCard.setBackground(pillTex2("ui_chip_glass", 0xC2221733, dp(20)));
        hpCard.setPadding(dp(12), dp(8), dp(12), dp(8));
        hpCard.addView(tx("\u2764", 13, 0xFFFF6B7A, true));
        FrameLayout hpBar = new FrameLayout(this);
        hpBar.setBackground(pillTex(0x8C2A1D3F, 0x55FFFFFF));
        hpFill = new View(this);
        android.graphics.drawable.GradientDrawable hpGrad = new android.graphics.drawable.GradientDrawable();
        hpGrad.setColors(new int[]{0xFFFF8A93, 0xFFFF4D5E});
        hpGrad.setCornerRadius(dp(999));
        hpFill.setBackground(hpGrad);
        hpFill.setPivotX(0);
        hpFill.setScaleX(0.02f);
        hpBar.addView(hpFill, new FrameLayout.LayoutParams(dp(158), dp(16)));
        hpCard.addView(hpBar, new LinearLayout.LayoutParams(dp(164), dp(16)));
        hudHp = tx(" 100/100", 11.5f, SUB, true);
        hpCard.addView(hudHp);
        scrHud.addView(hpCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(46)));

        // опыт — крупный и без наложений
        LinearLayout xpRow = new LinearLayout(this);
        xpRow.setOrientation(LinearLayout.HORIZONTAL);
        xpRow.setGravity(Gravity.CENTER_VERTICAL);
        hudXp = tx("\u0423\u0440. 1", 13f, ACCENT, true);
        xpRow.addView(hudXp);
        FrameLayout xpBar = new FrameLayout(this);
        GradientDrawable xpBg2 = new GradientDrawable();
        xpBg2.setColor(0xB3241A36);
        xpBg2.setCornerRadius(dp(999));
        xpBar.setBackground(xpBg2);
        xpFill = new View(this);
        android.graphics.drawable.GradientDrawable xpGrad = new android.graphics.drawable.GradientDrawable();
        xpGrad.setColors(new int[]{0xFFB44CFF, 0xFF7A2BE0});
        xpGrad.setCornerRadius(dp(999));
        xpFill.setBackground(xpGrad);
        xpFill.setPivotX(0);
        xpFill.setScaleX(0.02f);
        xpBar.addView(xpFill, new FrameLayout.LayoutParams(dp(130), dp(11)));
        LinearLayout.LayoutParams xbLp = new LinearLayout.LayoutParams(dp(138), dp(11));
        xbLp.leftMargin = dp(8);
        xbLp.rightMargin = dp(8);
        xpRow.addView(xpBar, xbLp);
        hudLevel = tx("0/14", 12.5f, SUB, true);
        xpRow.addView(hudLevel);
        scrHud.addView(xpRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)));

        // оружие
        LinearLayout wpPill = new LinearLayout(this);
        wpPill.setOrientation(LinearLayout.HORIZONTAL);
        wpPill.setGravity(Gravity.CENTER_VERTICAL);
        wpPill.setBackground(pillTex2("ui_chip_wave", 0xB320162F, dp(999)));
        wpPill.setPadding(dp(13), dp(6), dp(13), dp(6));
        hudWeapon = tx("Вилка · Классика", 11.5f, SUB, true);
        wpPill.addView(hudWeapon);
        scrHud.addView(wpPill, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)));
    }

    void buildLevel() {
        // прокачка вылезает ОСТРОВКОМ в центре — игра остаётся видна
        scrLevel.setBackground(dimBg());
        scrLevel.setGravity(Gravity.CENTER);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        GradientDrawable isl = new GradientDrawable();
        isl.setColors(new int[]{0xF2221733, 0xF2181028});
        isl.setCornerRadius(dp(26));
        isl.setStroke(dp(1), 0x55FFB347);
        c.setBackground(isl);
        scrLevel.addView(c, new LinearLayout.LayoutParams(dp(330), ViewGroup.LayoutParams.WRAP_CONTENT));
        c.addView(center("\u2B06 \u041D\u041E\u0412\u042B\u0419 \u0423\u0420\u041E\u0412\u0415\u041D\u042C!", 19, GOLD, true));
        TextView sub = tx("\u0412\u044B\u0431\u0435\u0440\u0438 \u0443\u043B\u0443\u0447\u0448\u0435\u043D\u0438\u0435", 12.5f, SUB, false);
        sub.setGravity(Gravity.CENTER);
        c.addView(sub);
        levelCards = new LinearLayout(this);
        levelCards.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        c.addView(levelCards, lp);
    }

    void buildDeath() {
        scrDeath.setBackground(dimBg());
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setPadding(dp(24), 0, dp(24), 0);
        scrDeath.addView(c, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        deathTitle = center("САМСЫ ПОБЕДИЛИ", 23, 0xFFFF6B7A, true);
        c.addView(deathTitle);
        deathStats = new LinearLayout(this);
        deathStats.setOrientation(LinearLayout.VERTICAL);
        deathStats.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16);
        lp.bottomMargin = dp(20);
        c.addView(deathStats, lp);
        c.addView(menuBtn(iconIco("icon_play.png", "Ещё раз"), ACCENT, 0xFF1B1226, v -> {
            audio.play("click");
            startGame();
        }));
        c.addView(menuBtn("\u2190  В меню", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            showMenu();
        }));
    }

    TextView merchantBtn;
    AlertDialog merchDialog;
    boolean merchNear = false;
    JoystickView joyView;
    boolean cinemaMode = false;
    View cinemaRestore;
    int lastFrames = 0;
    long lastFpsTs = 0;
    float fpsAvg = 60f;
    Game demoGame;
    boolean menuBlurOn = false;
    boolean restoredOnce = false;
    int logoTaps = 0, verTaps = 0, balTaps = 0;

    void onLogoTap(ImageView logo) {
        audio.play("click");
        logoTaps++;
        if (logoTaps >= 7) {
            logoTaps = 0;
            audio.play("win");
            logo.animate().rotationBy(720f).scaleX(1.4f).scaleY(1.4f).setDuration(465)
                    .withEndAction(() -> logo.animate().rotation(0f).scaleX(1f).scaleY(1f).setDuration(186).start()).start();
            if (!prefs.egg("logo")) {
                prefs.setEgg("logo");
                prefs.setCoins(prefs.coins() + 100);
                refreshCoinsLabels();
                showBanner("\uD83C\uDF89 \u041F\u0410\u0421\u0425\u0410\u041B\u041A\u0410! \u0420\u0430\u0434\u0443\u0436\u043D\u0430\u044F \u0441\u0430\u043C\u0441\u0430 \u043F\u0440\u0438\u043D\u0435\u0441\u043B\u0430 +100 Самса!");
            } else {
                showBanner("\uD83C\uDF89 \u0420\u0430\u0434\u0443\u0436\u043D\u0430\u044F \u0441\u0430\u043C\u0441\u0430 \u0441\u043D\u043E\u0432\u0430 \u0442\u0430\u043D\u0446\u0443\u0435\u0442!");
            }
        } else if (logoTaps >= 4) {
            toast("\u0425\u043C... \u0438\u043A\u043E\u043D\u043A\u0430 \u0447\u0442\u043E-\u0442\u043E \u0437\u0430\u043C\u044B\u0441\u043B\u0438\u043B\u0430...");
        }
    }

    @Override public void onBackPressed() {
        try {
            if (curScrName.equals("hud") || curScrName.equals("level")) {
                game.paused = true;
                audio.play("click");
                showOnly(scrPause);
                return;
            }
            if (curScrName.equals("pause")) {
                game.paused = false;
                audio.play("click");
                showOnly(scrHud);
                return;
            }
            if (curScrName.equals("block")) return;
            if (!navHist.isEmpty()) {
                String prev = navHist.remove(navHist.size() - 1);
                navSuppress = true;
                showOnly(screenByName(prev));
                navSuppress = false;
                return;
            }
            if (!curScrName.equals("menu")) {
                showMenu();
                return;
            }
            confirmDialog("\u0412\u044B\u0439\u0442\u0438 \u0438\u0437 \u0438\u0433\u0440\u044B?", "\u041F\u0440\u043E\u0433\u0440\u0435\u0441\u0441 \u0441\u043E\u0445\u0440\u0430\u043D\u0451\u043D \u2014 \u043C\u043E\u0436\u043D\u043E \u0432\u0435\u0440\u043D\u0443\u0442\u044C\u0441\u044F \u0432 \u043B\u044E\u0431\u043E\u0439 \u043C\u043E\u043C\u0435\u043D\u0442.", "\u0412\u044B\u0439\u0442\u0438", new Runnable() {
                @Override public void run() {
                    finish();
                }
            });
        } catch (Exception ignored) {}
    }

    void confirmDialog(String title, String msg, final String yesLabel, final Runnable onYes) {
        LinearLayout body = dialogBody(title, msg);
        LinearLayout hrow = new LinearLayout(this);
        hrow.setOrientation(LinearLayout.HORIZONTAL);
        TextView yes = tx("  " + yesLabel + "  ", 13, 0xFF1B1226, true);
        yes.setGravity(Gravity.CENTER);
        yes.setBackground(solidTex(0xFFFF5C5C, dp(15)));
        yes.setPadding(dp(18), dp(11), dp(18), dp(11));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        glp.topMargin = dp(18);
        hrow.addView(yes, glp);
        TextView no = tx("  \u041E\u0441\u0442\u0430\u0442\u044C\u0441\u044F  ", 12.5f, SUB, true);
        no.setGravity(Gravity.CENTER);
        no.setBackground(pillTex(0x22FFFFFF, 0x33FFFFFF));
        no.setPadding(dp(14), dp(11), dp(14), dp(11));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.55f);
        llp.topMargin = dp(18);
        llp.leftMargin = dp(8);
        hrow.addView(no, llp);
        body.addView(hrow);
        final AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        blurify(d);
        no.setOnClickListener(v -> { audio.play("click"); d.dismiss(); });
        yes.setOnClickListener(v -> {
            audio.play("click");
            d.dismiss();
            if (onYes != null) onYes.run();
        });
        showDlg(d);
    }

    void onVersionTap() {
        audio.play("click");
        verTaps++;
        if (verTaps >= 5) {
            verTaps = 0;
            showBanner("\uD83D\uDD0E \u0421\u0435\u043A\u0440\u0435\u0442: \u0442\u043E\u0440\u0433\u043E\u0432\u0435\u0446 \u043B\u044E\u0431\u0438\u0442 \u043A\u0443\u043D\u0436\u0443\u0442!");
        }
    }

    void onBalanceTap() {
        audio.play("click");
        balTaps++;
        if (balTaps >= 10) {
            balTaps = 0;
            if (!prefs.egg("bal")) {
                prefs.setEgg("bal");
                prefs.setCoins(prefs.coins() + 50);
                refreshShop();
                refreshCoinsLabels();
                audio.play("coin");
                showBanner("\uD83C\uDF89 \u041F\u0430\u0441\u0445\u0430\u043B\u043A\u0430: +50 Самса!");
            } else {
                toast("\u0411\u0430\u043D\u043A \u043A\u0443\u043D\u0436\u0443\u0442\u0430 \u043F\u043E\u043C\u043D\u0438\u0442 \u0442\u0435\u0431\u044F!");
            }
        }
    }

    android.graphics.Bitmap itemIcon(String kind) {
        int S = 96;
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(S, S, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(b);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF241A38);
        cv.drawRoundRect(0, 0, S, S, 22, 22, p);
        if (kind.equals("coin")) {
            p.setColor(0xFFB08D3F);
            cv.drawCircle(48, 50, 27, p);
            p.setColor(0xFFF3C449);
            cv.drawCircle(48, 47, 27, p);
            p.setColor(0xFFB08D3F);
            android.graphics.Path d = new android.graphics.Path();
            d.moveTo(48, 32); d.lineTo(60, 47); d.lineTo(48, 62); d.lineTo(36, 47); d.close();
            cv.drawPath(d, p);
        } else if (kind.equals("gem")) {
            p.setColor(0xFF3FD9FF);
            android.graphics.Path d = new android.graphics.Path();
            d.moveTo(30, 40); d.lineTo(48, 22); d.lineTo(66, 40); d.lineTo(48, 78); d.close();
            cv.drawPath(d, p);
            p.setColor(0xFF8FEAFF);
            android.graphics.Path d2 = new android.graphics.Path();
            d2.moveTo(30, 40); d2.lineTo(48, 22); d2.lineTo(48, 78); d2.close();
            cv.drawPath(d2, p);
        } else if (kind.equals("sword")) {
            p.setColor(0xFFC9D4E6);
            android.graphics.Path d = new android.graphics.Path();
            d.moveTo(68, 14); d.lineTo(80, 26); d.lineTo(42, 64); d.lineTo(36, 58); d.close();
            cv.drawPath(d, p);
            p.setColor(0xFFB08D3F);
            cv.drawRoundRect(24, 52, 46, 62, 6, 6, p);
            p.setColor(0xFF6E4B2F);
            cv.drawRoundRect(16, 62, 32, 82, 6, 6, p);
        } else if (kind.equals("heart")) {
            p.setColor(0xFFFF5A6E);
            cv.drawCircle(36, 38, 16, p);
            cv.drawCircle(60, 38, 16, p);
            android.graphics.Path d = new android.graphics.Path();
            d.moveTo(21, 46); d.lineTo(75, 46); d.lineTo(48, 78); d.close();
            cv.drawPath(d, p);
        } else if (kind.equals("star")) {
            p.setColor(0xFFF3C449);
            android.graphics.Path d = new android.graphics.Path();
            for (int i = 0; i < 10; i++) {
                double a = -Math.PI / 2 + i * Math.PI / 5;
                float rr = (i % 2 == 0) ? 30 : 13;
                float x = 48 + (float) Math.cos(a) * rr, y = 50 + (float) Math.sin(a) * rr;
                if (i == 0) d.moveTo(x, y); else d.lineTo(x, y);
            }
            d.close();
            cv.drawPath(d, p);
        } else if (kind.equals("potion")) {
            p.setColor(0xFFB9A8D9);
            cv.drawRoundRect(40, 18, 56, 30, 5, 5, p);
            p.setColor(0xFFFF5AC8);
            cv.drawCircle(48, 56, 24, p);
            p.setColor(0xFFB06CFF);
            cv.drawCircle(40, 48, 8, p);
        } else if (kind.equals("crown")) {
            p.setColor(0xFFF3C449);
            android.graphics.Path d = new android.graphics.Path();
            d.moveTo(18, 68); d.lineTo(24, 30); d.lineTo(42, 50); d.lineTo(48, 24); d.lineTo(54, 50); d.lineTo(72, 30); d.lineTo(78, 68); d.close();
            cv.drawPath(d, p);
        } else if (kind.startsWith("glow")) {
            int col = 0xFF3FA9FF;
            if (kind.equals("glow-gold")) col = 0xFFF3C449;
            else if (kind.equals("glow-ice")) col = 0xFF8FD9FF;
            else if (kind.equals("glow-rainbow")) col = 0xFFB06CFF;
            else if (kind.equals("glow-neon")) col = 0xFF26E6FF;
            android.graphics.RadialGradient rg = new android.graphics.RadialGradient(48, 48, 30,
                    new int[]{col, (col & 0x00FFFFFF)}, null, android.graphics.Shader.TileMode.CLAMP);
            p.setShader(rg);
            cv.drawCircle(48, 48, 32, p);
            p.setShader(null);
        } else if (kind.equals("bolt")) {
            p.setColor(0xFFF3C449);
            android.graphics.Path d = new android.graphics.Path();
            d.moveTo(54, 14); d.lineTo(30, 52); d.lineTo(46, 52); d.lineTo(40, 82); d.lineTo(66, 42); d.lineTo(50, 42); d.close();
            cv.drawPath(d, p);
        } else if (kind.equals("boot")) {
            p.setColor(0xFFB08D3F);
            cv.drawRoundRect(30, 18, 52, 62, 8, 8, p);
            cv.drawRoundRect(30, 54, 78, 80, 10, 10, p);
            p.setColor(0xFF6E4B2F);
            cv.drawRoundRect(30, 70, 78, 80, 8, 8, p);
        } else if (kind.equals("fang")) {
            p.setColor(0xFFE8E4F0);
            android.graphics.Path d = new android.graphics.Path();
            d.moveTo(24, 22); d.lineTo(44, 74); d.lineTo(52, 30); d.close();
            cv.drawPath(d, p);
            android.graphics.Path d2 = new android.graphics.Path();
            d2.moveTo(72, 22); d2.lineTo(52, 74); d2.lineTo(44, 30); d2.close();
            cv.drawPath(d2, p);
            p.setColor(0xFFE74C3C);
            cv.drawCircle(48, 82, 6, p);
        } else if (kind.equals("spiral")) {
            p.setColor(0xFF4BC8FF);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(9);
            cv.drawArc(new android.graphics.RectF(22, 18, 74, 78), 150, 240, false, p);
            p.setStyle(android.graphics.Paint.Style.FILL);
            p.setColor(0xFF4BC8FF);
            cv.drawRoundRect(18, 62, 34, 82, 5, 5, p);
            cv.drawRoundRect(62, 62, 78, 82, 5, 5, p);
        } else if (kind.equals("shield")) {
            p.setColor(0xFF4BC8FF);
            android.graphics.Path d = new android.graphics.Path();
            d.moveTo(48, 14); d.lineTo(78, 26); d.lineTo(74, 56); d.lineTo(48, 82); d.lineTo(22, 56); d.lineTo(18, 26); d.close();
            cv.drawPath(d, p);
            p.setColor(0xFF8FEAFF);
            android.graphics.Path d2 = new android.graphics.Path();
            d2.moveTo(48, 14); d2.lineTo(78, 26); d2.lineTo(74, 56); d2.lineTo(48, 82); d2.close();
            cv.drawPath(d2, p);
        } else if (kind.equals("ball")) {
            p.setColor(0xFF3A2E52);
            cv.drawCircle(48, 50, 26, p);
            p.setColor(0xFF8E6FD8);
            cv.drawCircle(42, 44, 10, p);
            p.setColor(0xFFFFB347);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(5);
            cv.drawCircle(48, 50, 33, p);
            p.setStyle(android.graphics.Paint.Style.FILL);
        } else if (kind.equals("book")) {
            p.setColor(0xFFB44CFF);
            cv.drawRoundRect(22, 20, 74, 78, 6, 6, p);
            p.setColor(0xFF7A2BE0);
            cv.drawRoundRect(22, 20, 34, 78, 6, 6, p);
            p.setColor(0xFFF3C449);
            cv.drawRoundRect(42, 34, 66, 40, 3, 3, p);
            cv.drawRoundRect(42, 50, 60, 55, 3, 3, p);
        } else if (kind.equals("phoenix")) {
            p.setColor(0xFFFF6B7A);
            cv.drawCircle(38, 40, 15, p);
            cv.drawCircle(58, 40, 15, p);
            android.graphics.Path d = new android.graphics.Path();
            d.moveTo(24, 47); d.lineTo(72, 47); d.lineTo(48, 74); d.close();
            cv.drawPath(d, p);
            p.setColor(0xFFF3C449);
            cv.drawCircle(48, 24, 6, p);
        } else if (kind.startsWith("theme")) {
            int[] cols = {0xFFFFB347, 0xFF3FA9FF, 0xFFF3C449, 0xFF2ECC71};
            if (kind.equals("theme-sunset")) cols = new int[]{0xFFFFB347, 0xFFFF5E62, 0xFFB84A39, 0xFF7A2E2E};
            else if (kind.equals("theme-neon")) cols = new int[]{0xFF00E5FF, 0xFF4DD8FF, 0xFFB24DFF, 0xFF00FFC8};
            else if (kind.equals("theme-mint")) cols = new int[]{0xFF2ECC71, 0xFF7DFFB2, 0xFF16A085, 0xFFB2FFE2};
            else if (kind.equals("theme-dark")) cols = new int[]{0xFFE74C3C, 0xFF8E44AD, 0xFF34495E, 0xFF2C3E50};
            android.graphics.RectF rf = new android.graphics.RectF(18, 18, 78, 78);
            for (int i = 0; i < 4; i++) {
                p.setColor(cols[i]);
                cv.drawArc(rf, i * 90 + 3, 84, true, p);
            }
        }
        return b;
    }

    LinearLayout shopCardI(String icon, String title, String desc, String price) {
        LinearLayout card = shopCard(title, desc, price);
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(itemIcon(icon));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(40));
        lp.rightMargin = dp(10);
        card.addView(iv, 0, lp);
        return card;
    }

    static final String[][] GLOWS = {
            {"none", "Без ауры", "Чистый вид — на старте именно так", "0"},
            {"fire", "Огненная цепь", "3D-цепь с искрами взлетает вокруг героя", "600"},
            {"neon", "Неоновая цепь", "Голубая цепь с разрядами-стробами", "500"},
            {"gold", "Золотая цепь", "Царская цепь, кружится и блестит", "800"},
            {"ice", "Ледяная цепь", "Морозная цепь с снежными искрами", "800"},
            {"rainbow", "Радужная цепь", "Переливается всеми цветами", "1400"},
    };

    static final String[][] THEMES = {
            {"classic", "\u041A\u043B\u0430\u0441\u0441\u0438\u043A\u0430", "\u0424\u0438\u043E\u043B\u0435\u0442\u043E\u0432\u044B\u0439 \u0432\u0435\u0447\u0435\u0440", "0", "#3FA9FF", "#FF7043", "1.0,1.0,1.0"},
            {"sunset", "\u0417\u0430\u043A\u0430\u0442", "\u0422\u0451\u043F\u043B\u044B\u0435 \u043E\u0433\u043D\u0438", "700", "#FFB347", "#FF5E62", "1.12,0.92,0.82"},
            {"neon", "\u041D\u0435\u043E\u043D-\u0433\u043E\u0440\u043E\u0434", "\u0413\u043E\u043B\u0443\u0431\u043E\u0439 \u0440\u0430\u0437\u0440\u044F\u0434", "700", "#00E5FF", "#FF4DD8", "0.85,1.0,1.18"},
            {"mint", "\u041C\u044F\u0442\u0430", "\u0421\u0432\u0435\u0436\u0430\u044F \u0437\u0435\u043B\u0435\u043D\u044C", "700", "#2ECC71", "#16A085", "0.88,1.12,0.95"},
            {"dark", "\u0422\u044C\u043C\u0430", "\u041A\u0440\u0430\u0441\u043D\u044B\u0435 \u0442\u0435\u043D\u0438", "1000", "#E74C3C", "#8E44AD", "0.82,0.76,0.88"},
    };

    void applyThemeAndGlow() {
        int gi = 0;
        String g = prefs.glow();
        if (g.equals("neon")) gi = 1;
        else if (g.equals("gold")) gi = 2;
        else if (g.equals("ice")) gi = 3;
        else if (g.equals("rainbow")) gi = 4;
        else if (g.equals("fire")) gi = 5;
        else gi = 0; // none — без ауры
        Renderer.glowType = gi;
        String th = prefs.theme();
        String[] cfg = null;
        for (String[] s : THEMES) if (s[0].equals(th)) cfg = s;
        if (cfg != null) {
            JoystickView.leftColor = android.graphics.Color.parseColor(cfg[4]);
            JoystickView.rightColor = android.graphics.Color.parseColor(cfg[5]);
            String[] m = cfg[6].split(",");
            Renderer.mapTintR = Float.parseFloat(m[0]);
            Renderer.mapTintG = Float.parseFloat(m[1]);
            Renderer.mapTintB = Float.parseFloat(m[2]);
        }
    }

    void onMerchantTap() {
        Game.Merchant mch = game == null ? null : game.merchant;
        if (mch == null) return;
        float dx = game.px - mch.x, dz = game.pz - mch.z;
        if (Math.sqrt(dx * dx + dz * dz) < 6.5f) {
            showMerchant();
        } else {
            audio.play("click");
            toast("\u0422\u043E\u0440\u0433\u043E\u0432\u0435\u0446 \u0436\u0434\u0451\u0442 \u0443 \u043F\u0440\u0438\u043B\u0430\u0432\u043A\u0430 \u2014 \u043F\u043E\u0434\u043E\u0439\u0434\u0438 \u0431\u043B\u0438\u0436\u0435!");
        }
    }

    void showMerchant() {
        try {
            Game.Merchant mch = game == null ? null : game.merchant;
            if (mch == null || merchDialog != null) return;
            audio.play("click");
            game.paused = true;
            mch.used = true;
            final java.util.Random r = new java.util.Random(mch.seed);
            final List<String[]> off = new java.util.ArrayList<>();
            final List<String> bought = new java.util.ArrayList<>();
            // ВСЕ офферы одинаковой формы: {тип, ид, название, описание, цена}
            final String[] w = Game.WEAPONS[1 + r.nextInt(Game.WEAPONS.length - 1)];
            off.add(new String[]{"weapon", w[0], "\u2694 " + w[1], w[2],
                    String.valueOf(Math.max(60, Integer.parseInt(w[3]) * (70 + r.nextInt(41)) / 100))});
            int i1 = r.nextInt(4), i2 = (i1 + 1 + r.nextInt(3)) % 4;
            String[][] stPool = {
                    {"hp", "hp", "\u2764 \u041A\u0440\u0435\u043F\u043A\u0438\u0439 \u043F\u0438\u0440\u043E\u0436\u043E\u043A", "+20 \u043A \u0437\u0434\u043E\u0440\u043E\u0432\u044C\u044E", String.valueOf(200 + r.nextInt(160))},
                    {"dmg", "dmg", "\u2694 \u041E\u0441\u0442\u0440\u0430\u044F \u0432\u0438\u043B\u043A\u0430", "+12% \u043A \u0443\u0440\u043E\u043D\u0443", String.valueOf(280 + r.nextInt(180))},
                    {"rate", "rate", "\u26A1 \u041B\u043E\u0432\u043A\u0438\u0435 \u043F\u0430\u043B\u044C\u0446\u044B", "+10% \u0442\u0435\u043C\u043F\u0430", String.valueOf(280 + r.nextInt(180))},
                    {"speed", "speed", "\uD83D\uDC5F \u0428\u0443\u0441\u0442\u0440\u044B\u0435 \u043D\u043E\u0433\u0438", "+8% \u043A \u0441\u043A\u043E\u0440\u043E\u0441\u0442\u0438", String.valueOf(220 + r.nextInt(150))},
            };
            off.add(stPool[i1]);
            off.add(stPool[i2]);
            off.add(new String[]{"heal", "heal", "\u2757 \u041B\u0435\u0447\u0435\u0431\u043D\u044B\u0439 \u043F\u0438\u0440\u043E\u0433", "\u041F\u043E\u043B\u043D\u043E\u0435 \u043B\u0435\u0447\u0435\u043D\u0438\u0435", String.valueOf(110 + r.nextInt(90))});
            off.add(new String[]{"gems", "gems", "\u25C6 \u041E\u0431\u043C\u0435\u043D \u0432\u0430\u043B\u044E\u0442\u044B", "250 \u043C\u043E\u043D\u0435\u0442 \u2192 1 \u043A\u0440\u0438\u0441\u0442\u0430\u043B\u043B", "250"});
            off.add(new String[]{"xp", "xp", "\uD83C\uDFCB \u0422\u0440\u0435\u043D\u0438\u0440\u043E\u0432\u043A\u0430", "+5% \u0443\u0440\u043E\u043D\u0430 \u0437\u0430 3 \u043E\u043F\u044B\u0442\u0430", "3"});

            LinearLayout lay = new LinearLayout(this);
            lay.setOrientation(LinearLayout.VERTICAL);
            lay.setPadding(dp(22), dp(18), dp(22), dp(18));
            android.graphics.Bitmap wdb = texBmp("ui_panel_wood");
            if (wdb != null) lay.setBackground(new TexBg(wdb, dp(22), 0x332A1608, 55, 0x33FFD9A0, dp(1)));
            lay.addView(tx("\uD83D\uDED2 \u0422\u043E\u0440\u0433\u043E\u0432\u0435\u0446 \u0432\u043E\u043B\u043D\u044B " + game.wave, 19f, GOLD, true));
            TextView sub = tx("\u0410\u0441\u0441\u043E\u0440\u0442\u0438\u043C\u0435\u043D\u0442 \u0441\u043B\u0443\u0447\u0430\u0439\u043D\u044B\u0439 \u0438 \u043C\u0435\u043D\u044F\u0435\u0442\u0441\u044F \u043A\u0430\u0436\u0434\u0443\u044E \u0432\u043E\u043B\u043D\u0443", 11.5f, SUB, false);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.bottomMargin = dp(10);
            lay.addView(sub, slp);
            lay.addView(tx("Самса: " + prefs.coins() + "   ·   \u25C6 " + prefs.gems() + "   ·   \u2605 \u043E\u043F\u044B\u0442: " + game.xp, 12.5f, ACCENT, true));

            for (final String[] o : off) {
                LinearLayout card = dialogCard(o[2], o[3], o[0].equals("xp") ? o[4] + " \u043E\u043F\u044B\u0442\u0430" : o[4] + " Самса");
                String ik = "star";
                if (o[0].equals("weapon")) ik = "sword";
                else if (o[0].equals("hp")) ik = "heart";
                else if (o[0].equals("heal")) ik = "potion";
                else if (o[0].equals("gems")) ik = "gem";
                else if (o[0].equals("dmg")) ik = "sword";
                else if (o[0].equals("rate")) ik = "crown";
                ImageView iv = new ImageView(this);
                iv.setImageBitmap(itemIcon(ik));
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(38), dp(38));
                ilp.rightMargin = dp(9);
                card.addView(iv, 0, ilp);
                card.addView(shopBtn("\u041A\u0443\u043F\u0438\u0442\u044C", GOLD, 0xFF1B1226, v -> {
                    try {
                        if (bought.contains(o[1])) { toast("\u0423\u0436\u0435 \u043A\u0443\u043F\u043B\u0435\u043D\u043E"); return; }
                        if (o[0].equals("xp")) {
                            if (game.xp >= 3) {
                                game.xp -= 3;
                                game.dmgMul *= 1.05f;
                                bought.add(o[1]);
                                audio.play("coin");
                                toast("\u0422\u0440\u0435\u043D\u0438\u0440\u043E\u0432\u043A\u0430: +5% \u0443\u0440\u043E\u043D\u0430");
                                closeMerchant();
                            } else {
                                audio.play("hurt");
                                toast("\u041D\u0443\u0436\u043D\u043E 3 \u043E\u043F\u044B\u0442\u0430, \u0441\u0435\u0439\u0447\u0430\u0441 " + game.xp);
                            }
                            return;
                        }
                        int price = Integer.parseInt(o[4]);
                        if (prefs.coins() < price) {
                            audio.play("hurt");
                            toast("\u041D\u0435 \u0445\u0432\u0430\u0442\u0430\u0435\u0442 \u043C\u043E\u043D\u0435\u0442");
                            return;
                        }
                        prefs.setCoins(prefs.coins() - price);
                        refreshCoinsLabels();
                        if (o[0].equals("weapon")) {
                            prefs.ownWeapon(o[1]);
                            prefs.setWeapon(o[1]);
                            game.weapon = o[1];
                            game.wskin = prefs.wskin();
                            toast("\u041A\u0443\u043F\u043B\u0435\u043D\u043E: " + o[2]);
                        } else if (o[0].equals("hp")) {
                            game.hpMax += 20; game.hp += 20;
                            toast("\u0417\u0434\u043E\u0440\u043E\u0432\u044C\u0435 +20");
                        } else if (o[0].equals("dmg")) {
                            game.dmgMul *= 1.12f;
                            toast("\u0423\u0440\u043E\u043D +12%");
                        } else if (o[0].equals("rate")) {
                            game.rateMul *= 1.12f;
                            toast("\u0422\u0435\u043C\u043F +10%");
                        } else if (o[0].equals("speed")) {
                            game.speed *= 1.08f;
                            toast("\u0421\u043A\u043E\u0440\u043E\u0441\u0442\u044C +8%");
                        } else if (o[0].equals("heal")) {
                            game.hp = game.hpMax;
                            toast("\u0417\u0434\u043E\u0440\u043E\u0432\u044C\u0435 \u0432\u043E\u0441\u0441\u0442\u0430\u043D\u043E\u0432\u043B\u0435\u043D\u043E!");
                        } else if (o[0].equals("gems")) {
                            prefs.setGems(prefs.gems() + 1);
                            toast("\u041E\u0431\u043C\u0435\u043D: +1 \u043A\u0440\u0438\u0441\u0442\u0430\u043B\u043B");
                        }
                        bought.add(o[1]);
                        audio.play("coin");
                        closeMerchant();
                    } catch (Exception ignored) {}
                }));
                lay.addView(card);
            }

            lay.addView(shopBtn("\u0417\u0430\u043A\u0440\u044B\u0442\u044C \u043B\u0430\u0432\u043A\u0443", 0x22FFFFFF, TXT, v -> closeMerchant()));
            merchDialog = new AlertDialog.Builder(this).setView(scrollWrap(lay)).create();
            merchDialog.setOnDismissListener(dialog -> closeMerchant());
            showDlg(merchDialog);
            if (merchDialog.getWindow() != null) {
                merchDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            }
        } catch (Exception e) {
            merchDialog = null;
            if (game != null) game.paused = false;
            try {
                final String es = (e.getClass().getName() + ": " + String.valueOf(e.getMessage())).replace("'", "").replace("\"", "");
                new Thread(() -> {
                    try {
                        Net.execute("INSERT INTO crashes (ts, version, device, error, stack) VALUES (" + System.currentTimeMillis() + ", '" + versionName() + "', '" + android.os.Build.MODEL.replace("'", "") + "', 'merchant_dialog', '" + es + "')");
                    } catch (Exception ignored) {}
                }).start();
            } catch (Exception ignored) {}
            toast("\u0422\u043E\u0440\u0433\u043E\u0432\u0435\u0446 \u0443\u0448\u0451\u043B \u043F\u043E \u0434\u0435\u043B\u0430\u043C");
        }
    }

    void closeMerchant() {
        if (game != null) game.paused = false;
        if (merchDialog != null) {
            AlertDialog d2 = merchDialog;
            merchDialog = null;
            d2.dismiss();
        }
    }

    void buildShop() {
        scrShop.setBackground(orbsBg());
        LinearLayout head = header("\uD83D\uDED2 Магазин");
        scrShop.addView(head);
        LinearLayout shopTop = new LinearLayout(this);
        shopTop.setOrientation(LinearLayout.HORIZONTAL);
        shopTop.setGravity(Gravity.CENTER_VERTICAL);
        shopTop.setPadding(dp(20), dp(12), dp(20), dp(12));
        GradientDrawable balBg = new GradientDrawable();
        balBg.setColors(new int[]{0xC2241A38, 0xB32A1D44});
        balBg.setCornerRadius(dp(18));
        balBg.setStroke(dp(1), 0x55FFB347);
        shopTop.setBackground(balBg);
        LinearLayout.LayoutParams balLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        balLp.leftMargin = dp(18);
        balLp.rightMargin = dp(18);
        balLp.bottomMargin = dp(10);
        TextView balIcon = tx(coinText("@c"), 18f, GOLD, true);
        shopTop.addView(balIcon);
        shopCoins = tx("  Баланс: " + prefs.coins() + " Самса", 15.5f, GOLD, true);
        shopTop.addView(shopCoins, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView balTag = tx("\u2726 магазин", 11f, 0xFFB9A8D9, true);
        shopTop.addView(balTag);
        shopTop.setOnClickListener(v -> onBalanceTap());
        scrShop.addView(shopTop, balLp);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        shopList = new LinearLayout(this);
        shopList.setOrientation(LinearLayout.VERTICAL);
        shopList.setPadding(dp(18), dp(8), dp(18), dp(40));
        sv.addView(shopList);
        scrShop.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    void buildFriends() {
        scrFriends.setBackground(orbsBg());
        LinearLayout head = header("\uD83D\uDC65 Игроки");
        netBadge = makeBadge("Сеть");
        LinearLayout.LayoutParams nbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nbLp.leftMargin = dp(12);
        head.addView(netBadge, nbLp);
        setBadge(netBadge, netOk);
        scrFriends.addView(head);
        {
            LinearLayout evTopF = new LinearLayout(this);
            evTopF.setOrientation(LinearLayout.HORIZONTAL);
            evTopF.setGravity(Gravity.END);
            evTopF.setPadding(dp(18), 0, dp(18), dp(2));
            TextView evBtnF = shopBtn(iconIco("icon_flag.png", " ГОЛОСОВАНИЕ"), GOLD, 0xFF1B1226, v -> {
                audio.play("click");
                voteDialog();
            });
            evBtnF.setShadowLayer(14, 0, 0, 0x88FFC24B);
            evTopF.addView(evBtnF);
            scrFriends.addView(evTopF, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        friendsList = new LinearLayout(this);
        friendsList.setOrientation(LinearLayout.VERTICAL);
        friendsList.setPadding(dp(18), dp(8), dp(18), dp(40));
        sv.addView(friendsList);
        scrFriends.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    void mpJoinDialog() {
        LinearLayout body = dialogBody(" \u0421\u043E\u0432\u043C\u0435\u0441\u0442\u043D\u0430\u044F \u0438\u0433\u0440\u0430",
                "\u0421\u043E\u0437\u0434\u0430\u0439 \u043A\u043E\u043C\u043D\u0430\u0442\u0443 \u0438\u043B\u0438 \u0432\u0432\u0435\u0434\u0438 \u043A\u043E\u0434 \u0434\u0440\u0443\u0433\u0430");
        final EditText in = new EditText(this);
        in.setHint("\u043A\u043E\u0434 \u043A\u043E\u043C\u043D\u0430\u0442\u044B (4-6 \u0437\u043D\u0430\u043A\u0430)");
        in.setHintTextColor(0x55FFFFFF);
        in.setTextColor(TXT);
        in.setTextSize(15);
        in.setAllCaps(true);
        in.setFilters(new android.text.InputFilter[]{
                new android.text.InputFilter.AllCaps(), new android.text.InputFilter.LengthFilter(6)});
        in.setSingleLine(true);
        in.setPadding(dp(14), 0, dp(14), 0);
        in.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        body.addView(in, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(shopBtn(" \u0421\u043E\u0437\u0434\u0430\u0442\u044C \u043A\u043E\u043C\u043D\u0430\u0442\u0443 ", ACCENT, 0xFF1B1226, v -> {
            audio.play("click");
            String code = "" + (char) ('A' + new java.util.Random().nextInt(26))
                    + (char) ('A' + new java.util.Random().nextInt(26))
                    + (char) ('A' + new java.util.Random().nextInt(26))
                    + (char) ('A' + new java.util.Random().nextInt(26));
            toast("\u041A\u043E\u043C\u043D\u0430\u0442\u0430: " + code + " \u2014 \u0441\u043A\u0430\u0436\u0438 \u043A\u043E\u0434 \u0434\u0440\u0443\u0433\u0443");
            MpSync.join(game, code);
            startGame(game.mapId);
        }));
        row.addView(shopBtn(" \u0412\u043E\u0439\u0442\u0438 ", GREEN, 0xFF1B1226, v -> {
            audio.play("click");
            String code = in.getText().toString().trim();
            if (code.length() < 4) { toast("\u041A\u043E\u0434 \u2014 \u043E\u0442 4 \u0437\u043D\u0430\u043A\u043E\u0432"); return; }
            MpSync.join(game, code);
            startGame(game.mapId);
        }));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(10);
        body.addView(row, rlp);
        AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        showDlg(d);
    }

    void feedbackComposeDialog() {
        LinearLayout body = dialogBody(" \u0424\u0438\u0434\u0431\u0435\u043A \u0440\u0430\u0437\u0440\u0430\u0431\u043E\u0442\u0447\u0438\u043A\u0430\u043C",
                "\u0411\u0430\u0433\u0438, \u0438\u0434\u0435\u0438, \u0434\u043E\u0440\u0430\u0431\u043E\u0442\u043A\u0438 \u2014 \u044F \u0432\u0438\u0436\u0443 \u0432\u0441\u0451");
        final EditText in = new EditText(this);
        in.setHint("\u043D\u0430\u043F\u0438\u0448\u0438 \u0447\u0442\u043E-\u043D\u0438\u0431\u0443\u0434\u044C\u2026");
        in.setHintTextColor(0x55FFFFFF);
        in.setTextColor(TXT);
        in.setTextSize(13.5f);
        in.setSingleLine(false);
        in.setMaxLines(5);
        in.setPadding(dp(14), dp(10), dp(14), dp(10));
        in.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        body.addView(in, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView send = shopBtn(" \u041E\u0442\u043F\u0440\u0430\u0432\u0438\u0442\u044C ", ACCENT, 0xFF1B1226, v -> {
            audio.play("click");
            final String txt = in.getText().toString().trim();
            if (txt.isEmpty()) { toast("\u041D\u0430\u043F\u0438\u0448\u0438 \u0447\u0442\u043E-\u043D\u0438\u0431\u0443\u0434\u044C"); return; }
            new Thread(() -> {
                try {
                    Net.sendFeedback(versionName(), txt);
                    runOnUiThread(() -> toast("\u0421\u043F\u0430\u0441\u0438\u0431\u043E! \u0424\u0438\u0434\u0431\u0435\u043A \u043E\u0442\u043F\u0440\u0430\u0432\u043B\u0435\u043D"));
                } catch (Exception e) {
                    runOnUiThread(() -> toast("\u041D\u0435 \u043E\u0442\u043F\u0440\u0430\u0432\u0438\u043B\u043E\u0441\u044C \u2014 \u043D\u0435\u0442 \u0441\u0435\u0442\u0438"));
                }
            }).start();
            in.setText("");
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(10);
        body.addView(send, slp);
        AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        showDlg(d);
    }

    void buildSettings() {
        scrSettings.setBackground(orbsBg());
        LinearLayout head = header("\u2699 Настройки");
        scrSettings.addView(head);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(8), dp(18), dp(40));
        sv.addView(c);
        scrSettings.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        c.addView(toggleRow(iconIco("icon_bell.png", "Звук"), prefs.sound(), v -> {
            prefs.setSound(v);
            audio.enabled = v;
        }));
        c.addView(toggleRow(iconIco("icon_bolt.png", "Вибрация"), prefs.vibra(), v -> prefs.setVibra(v)));
        c.addView(toggleRow(iconIco("icon_gear.png", "Музыка"), prefs.musicOn(), v -> {
            prefs.setMusicOn(v);
            if (!v) audio.music(""); else audio.music("menu");
        }));
        c.addView(actionRow(iconIco("icon_joystick.png", "Чувствительность джойстика: " + prefs.joySens() + "%"), v -> {
            audio.play("click");
            Integer[] steps = {70, 85, 100, 115, 130};
            int idx = java.util.Arrays.asList(steps).indexOf(prefs.joySens());
            int nxt = steps[(idx + 1) % steps.length];
            prefs.setJoySens(nxt);
            JoystickView.sensMul = nxt / 100f;
            rebuildSettings();
        }));
        c.addView(toggleRow(iconIco("icon_chart.png", "FPS-счётчик"), showFps, v -> showFps = v));
        c.addView(toggleRow(iconIco("icon_bolt.png", "Автоогонь (стреляет сам)"), prefs.autoFire(), v -> {
            prefs.setAutoFire(v);
            Game.autoFire = v;
        }));
        c.addView(toggleRow(iconIco("icon_shield.png", "Прицел-помощь"), prefs.aimAssist(), v -> {
            prefs.setAimAssist(v);
            Game.aimAssist = v;
        }));
        c.addView(actionRow(iconIco("icon_chart.png", "Диагностика и отчёт"), v -> {
            audio.play("click");
            openDiagnostics();
        }));

        c.addView(sectionLabel("\uD83D\uDD0A ЗВУК"));
        c.addView(volRow("Громкость SFX", prefs.volSfx(), true));
        c.addView(volRow("Громкость музыки", prefs.volMus(), false));

        c.addView(sectionLabel("\uD83D\uDC64 ПРОФИЛЬ"));
        final EditText nickInput = new EditText(this);
        nickInput.setHint("никнейм");
        nickInput.setHintTextColor(0x55FFFFFF);
        nickInput.setTextColor(TXT);
        nickInput.setTextSize(14);
        nickInput.setSingleLine(true);
        nickInput.setPadding(dp(16), 0, dp(16), 0);
        nickInput.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        nickInput.setText(Net.myNick);
        LinearLayout.LayoutParams nickLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        nickLp.topMargin = dp(6);
        c.addView(nickInput, nickLp);

        LinearLayout avRow = new LinearLayout(this);
        avRow.setOrientation(LinearLayout.HORIZONTAL);
        avRow.setGravity(Gravity.CENTER_VERTICAL);
        final View[] avSel = new View[1];
        for (int i = 0; i < Net.AV_COLORS.length; i++) {
            final int ci = i;
            View dot = new View(this);
            android.graphics.drawable.GradientDrawable gd2 = new android.graphics.drawable.GradientDrawable();
            gd2.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            gd2.setColor(Net.AV_COLORS[i]);
            dot.setBackground(gd2);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(44), dp(44));
            dlp.rightMargin = dp(10);
            avRow.addView(dot, dlp);
            dot.setOnClickListener(v -> {
                Net.myColor = ci;
                if (avSel[0] != null) {
                    try { ((android.graphics.drawable.GradientDrawable) avSel[0].getBackground()).setStroke(0, 0x00000000); } catch (Exception ignored) {}
                }
                try { ((android.graphics.drawable.GradientDrawable) v.getBackground()).setStroke(dp(4), 0xFFFFFFFF); } catch (Exception ignored) {}
                avSel[0] = v;
                audio.play("click");
            });
            if (Net.myColor == ci) {
                gd2.setStroke(dp(4), 0xFFFFFFFF);
                avSel[0] = dot;
            }
        }
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        avLp.topMargin = dp(10);
        c.addView(avRow, avLp);
        TextView avHint = tx("Аватарка — просто нажми на кружок", 11.5f, SUB, false);
        avHint.setPadding(dp(2), dp(2), 0, dp(6));
        c.addView(avHint);

        TextView saveProf = shopBtn("\uD83D\uDCBE Сохранить профиль", GREEN, 0xFF1B1226, v -> {
            audio.play("click");
            String nk = nickInput.getText().toString().trim();
            if (nk.isEmpty()) nk = "Игрок";
            final String nk2 = nk;
            new Thread(() -> {
                try {
                    Net.registerSync(this);
                    Net.execute("UPDATE players SET avatar_color = ? WHERE id = ?", Net.myColor, Net.myId);
                    final String res = Net.claimNick(nk2);
                    runOnUiThread(() -> {
                        if (res.equals("1")) {
                            audio.play("hurt");
                            toast("Ник уже занят другим игроком");
                        } else if (res.equals("2")) {
                            audio.play("hurt");
                            toast("Ник Grape уже активирован");
                        } else {
                            Net.myNick = nk2;
                            Net.persist();
                            audio.play("level");
                            if (res.equals("3")) {
                                myRole = 2;
                                toast("Ник Grape активирован! Вы администратор. Код панели: grp");
                            } else {
                                toast("Профиль сохранён");
                            }
                        }
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> toast("Нет соединения — ник не сохранён"));
                }
            }).start();
        });
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        saveLp.topMargin = dp(12);
        c.addView(saveProf, saveLp);

        // Админ-панель — ТОЛЬКО для аккаунта Grape
        if (myRole == 2 || (Net.myNick != null && Net.myNick.equalsIgnoreCase("Grape"))) {
            c.addView(sectionLabel("\uD83D\uDEE1 \u0410\u0414\u041C\u0418\u041D"));
            c.addView(actionRow(iconIco("icon_shield.png", "Админ-панель"), v -> {
                audio.play("level");
                refreshAdmin();
                showOnly(scrAdmin);
            }));
        }

        c.addView(sectionLabel("  ОБНОВЛЕНИЯ"));
        c.addView(actionRow(iconIco("icon_flag.png", "Проверить обновления"), v -> {
            audio.play("click");
            checkUpdates(false);
        }));
        c.addView(actionRow(iconIco("icon_star.png", "Что нового в версии"), v -> {
            audio.play("click");
            showWhatsNew();
        }));
        c.addView(actionRow(iconIco("icon_gift.png", "Активировать промо-код"), v -> {
            audio.play("click");
            promoRedeemDialog();
        }));
        c.addView(actionRow(iconIco("icon_mic.png", "Фидбек разработчикам"), v -> {
            audio.play("click");
            feedbackComposeDialog();
        }));
        c.addView(actionRow(iconIco("icon_gear.png", "Полная версия: " + versionFull()), v -> onVersionTap()));
        c.addView(actionRow(iconIco("icon_trash.png", "Сбросить прогресс"), v -> {
            confirmDialog("Сбросить прогресс?", "Монеты, оружие и волны обнулятся. Это необратимо.", "Сбросить", new Runnable() {
                @Override public void run() {
                    prefs.reset();
                    game.weapon = "fork";
                    game.wskin = "classic";
                    toast("Прогресс сброшен");
                    showMenu();
                }
            });
        }));
        if (betaAccess()) {
            c.addView(sectionLabel("  ТЕСТЕРСКИЕ ИНСТРУМЕНТЫ"));
            c.addView(toggleRow(iconIco("icon_wrench.png", "Чистый HUD (для видео)"), gameView != null && gameView.renderer.cleanHud3D, v -> {
                if (gameView != null) gameView.renderer.cleanHud3D = v;
            }));
            c.addView(actionRow(iconIco("icon_gift.png", "+1000 Самса (тест)"), v -> {
                prefs.setCoins(prefs.coins() + 1000);
                refreshCoinsLabels();
                toast("+1000 Самса (тест)");
            }));
            c.addView(actionRow(iconIco("icon_heart.png", "Полное здоровье"), v -> {
                game.hp = game.hpMax;
                toast("HP восстановлено");
            }));
            c.addView(actionRow(iconIco("icon_bolt.png", "Пропустить волну"), v -> {
                game.samsas.clear();
                game.spawned = game.waveQuota;
                toast("  Волна будет пропущена");
            }));
            if (prefs.channel().equals("pilot")) {
                c.addView(actionRow(iconIco("icon_shield.png", (prefs.landscape() ? "✅ " : "⚪ ") + "Альбомный режим (бета)"), v -> {
                    audio.play("click");
                    prefs.setLandscape(!prefs.landscape());
                    recreate();
                }));
            }
        }
        c.addView(sectionLabel("\u2139\uFE0F О ПРИЛОЖЕНИИ"));
        TextView about = tx("Samsa Smash " + versionLabel() + "\nGrapeScript: https://grapegg-developer.github.io/GRAPESCRIPT/\nИсходники: https://github.com/GrapeGG-developer/samsa\n© 2026 GrapeScript", 13, SUB, false);
        about.setLineSpacing(dp(5), 1f);
        LinearLayout.LayoutParams alp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp2.topMargin = dp(8);
        c.addView(about, alp2);
    }

    // ---------- магазин: оружие, скины оружия, донат ----------

    void refreshShop() {
        refreshCoinsLabels();
        shopList.removeAllViews();
        boolean dev = prefs.dev();
        List<String> ownW = prefs.ownedWeapons();
        List<String> ownS = prefs.ownedWSkins();

        shopList.addView(sectionLabel("АУРЫ  ·  сияние и цветное кольцо вокруг героя"));
        for (final String[] s : GLOWS) {
            LinearLayout card = shopCardI("glow-" + s[0], s[1], s[2], dev || prefs.ownedGlows().contains(s[0]) ? "Открыто" : (s[3].equals("0") ? "Бесплатно" : s[3] + " Самса"));
            boolean isOwned = dev || prefs.ownedGlows().contains(s[0]) || s[3].equals("0");
            if (prefs.glow().equals(s[0])) {
                card.addView(shopBtn("Выбран", 0x33FFFFFF, SUB, null));
            } else if (isOwned) {
                card.addView(shopBtn("Выбрать", ACCENT, 0xFF1B1226, v -> {
                    prefs.setGlow(s[0]);
                    applyThemeAndGlow();
                    audio.play("click");
                    refreshShop();
                }));
            } else {
                card.addView(shopBtn("Купить", GREEN, 0xFF1B1226, v -> {
                    if (prefs.coins() >= Integer.parseInt(s[3])) {
                        prefs.setCoins(prefs.coins() - Integer.parseInt(s[3]));
                        prefs.ownGlow(s[0]);
                        prefs.setGlow(s[0]);
                        applyThemeAndGlow();
                        audio.play("coin");
                        toast("Куплено: " + s[1]);
                        refreshShop();
                    } else {
                        audio.play("hurt");
                        toast("Не хватает монет (нужно " + s[3] + ", есть " + prefs.coins() + ")");
                    }
                }));
            }
        }

        shopList.addView(sectionLabel("ЦВЕТА ИГРЫ  ·  джойстики и оттенок карты"));
        for (final String[] s : THEMES) {
            LinearLayout card = shopCardI("theme-" + s[0], s[1], s[2], dev || prefs.ownedThemes().contains(s[0]) ? "Открыто" : (s[3].equals("0") ? "Бесплатно" : s[3] + " Самса"));
            boolean isOwned = dev || prefs.ownedThemes().contains(s[0]) || s[3].equals("0");
            if (prefs.theme().equals(s[0])) {
                card.addView(shopBtn("Выбран", 0x33FFFFFF, SUB, null));
            } else if (isOwned) {
                card.addView(shopBtn("Выбрать", ACCENT, 0xFF1B1226, v -> {
                    prefs.setTheme(s[0]);
                    applyThemeAndGlow();
                    audio.play("click");
                    refreshShop();
                }));
            } else {
                card.addView(shopBtn("Купить", GOLD, 0xFF1B1226, v -> {
                    if (prefs.coins() >= Integer.parseInt(s[3])) {
                        prefs.setCoins(prefs.coins() - Integer.parseInt(s[3]));
                        prefs.ownTheme(s[0]);
                        prefs.setTheme(s[0]);
                        applyThemeAndGlow();
                        audio.play("coin");
                        toast("Куплено: " + s[1]);
                        refreshShop();
                    } else {
                        audio.play("hurt");
                        toast("Не хватает монет (нужно " + s[3] + ", есть " + prefs.coins() + ")");
                    }
                }));
            }
        }

        shopList.addView(sectionLabel("СКИНЫ САМСЫ  ·  герой и питомец"));
        {
            String ownS2 = prefs.ownSSkins();
            for (final String[] s : Game.SKINS) {
                LinearLayout card = shopCard(s[1], "Окрас героя и питомца", dev || ownS2.contains(s[0]) ? "Открыто" : (s[3].equals("0") ? "Бесплатно" : s[3] + " монет"));
                View dot = new View(this);
                GradientDrawable dd = new GradientDrawable();
                dd.setShape(GradientDrawable.OVAL);
                dd.setColor(android.graphics.Color.parseColor(s[2]));
                dot.setBackground(dd);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(34), dp(34));
                dlp.rightMargin = dp(12);
                card.addView(dot, 0, dlp);
                boolean isOwned = dev || ownS2.contains(s[0]) || s[3].equals("0");
                if (prefs.sskin().equals(s[0])) {
                    card.addView(shopBtn("Выбран", 0x33FFFFFF, SUB, null));
                } else if (isOwned) {
                    card.addView(shopBtn("Выбрать", ACCENT, 0xFF1B1226, v -> {
                        prefs.setSskin(s[0]);
                        game.sskin = s[0];
                        audio.play("click");
                        toast("Скин надет: " + s[1]);
                        refreshShop();
                    }));
                } else {
                    card.addView(shopBtn("Купить", GOLD, 0xFF1B1226, v -> {
                        if (prefs.coins() >= Integer.parseInt(s[3])) {
                            prefs.setCoins(prefs.coins() - Integer.parseInt(s[3]));
                            prefs.ownSSkin(s[0]);
                            prefs.setSskin(s[0]);
                            game.sskin = s[0];
                            audio.play("coin");
                            toast("Куплено: " + s[1]);
                            refreshShop();
                        } else {
                            audio.play("hurt");
                            toast("Не хватает монет (нужно " + s[3] + ", есть " + prefs.coins() + ")");
                        }
                    }));
                }
            }
        }

        shopList.addView(sectionLabel("СКИНЫ ОРУЖИЯ"));
        for (final String[] s : Game.WSKINS) {
            LinearLayout card = shopCard(s[1], "Внешний вид оружия", dev || ownS.contains(s[0]) ? "Открыто" : (s[3].equals("0") ? "Бесплатно" : s[3] + " монет"));
            ImageView sic = new ImageView(this);
            sic.setImageBitmap(itemIcon("sword"));
            LinearLayout.LayoutParams silp = new LinearLayout.LayoutParams(dp(36), dp(36));
            silp.rightMargin = dp(10);
            card.addView(sic, 0, silp);
            View dot = new View(this);
            GradientDrawable dd = new GradientDrawable();
            dd.setShape(GradientDrawable.OVAL);
            dd.setColor(android.graphics.Color.parseColor(s[2]));
            dot.setBackground(dd);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(34), dp(34));
            dlp.rightMargin = dp(12);
            card.addView(dot, 1, dlp);
            boolean isOwned = dev || ownS.contains(s[0]) || s[3].equals("0");
            if (prefs.wskin().equals(s[0])) {
                card.addView(shopBtn("Выбран", 0x33FFFFFF, SUB, null));
            } else if (isOwned) {
                card.addView(shopBtn("Выбрать", ACCENT, 0xFF1B1226, v -> {
                    prefs.setWskin(s[0]);
                    game.wskin = s[0];
                    audio.play("click");
                    refreshShop();
                }));
            } else {
                card.addView(shopBtn("Купить", GOLD, 0xFF1B1226, v -> {
                    if (prefs.coins() >= Integer.parseInt(s[3])) {
                        prefs.setCoins(prefs.coins() - Integer.parseInt(s[3]));
                        prefs.ownWSkin(s[0]);
                        prefs.setWskin(s[0]);
                        game.wskin = s[0];
                        audio.play("coin");
                        toast("Куплено: " + s[1]);
                        refreshShop();
                    } else {
                        audio.play("hurt");
                        toast("Не хватает монет (нужно " + s[3] + ", есть " + prefs.coins() + ")");
                    }
                }));
            }
        }

        shopList.addView(sectionLabel("ДОНАТ"));
        String[][] DONATE = {
                {"Пакет 1000 Самса", "Быстрый старт", "99\u20BD"},
                {"Пакет 5000 Самса", "Золотой запас", "299\u20BD"},
                {"Пакет 15000 Самса", "Гора кунжута", "599\u20BD"},
        };
        for (final String[] d : DONATE) {
            LinearLayout card = shopCardI("coin", d[0], d[1], d[2]);
            card.addView(shopBtn("Купить", GOLD, 0xFF1B1226, v -> buyCoinsDialog(d[0], d[0].contains("15000") ? 15000 : d[0].contains("5000") ? 5000 : 1000, d[0].contains("15000") ? 599 : d[0].contains("5000") ? 299 : 99)));
        }

        TextView note = tx("Монеты зарабатываются в бою. поддержать игру можно через кнопку «Поддержать» ❤", 11.5f, SUB, false);
        note.setPadding(dp(6), dp(12), dp(6), 0);
        shopList.addView(note);
    }

    LinearLayout shopCard(String title, String desc, String price) {
        LinearLayout card = card();
        shopList.addView(card);
        card.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.addView(tx(title, 15, TXT, true));
        TextView d = tx(desc, 12, SUB, false);
        d.setPadding(0, dp(2), 0, 0);
        mid.addView(d);
        TextView p = tx(price, 11.5f, GOLD, true);
        p.setPadding(0, dp(4), 0, 0);
        mid.addView(p);
        card.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return card;
    }

    LinearLayout dialogCard(String title, String desc, String price) {
        LinearLayout card = card();
        card.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.addView(tx(title, 15, TXT, true));
        TextView d = tx(desc, 12, SUB, false);
        d.setPadding(0, dp(2), 0, 0);
        mid.addView(d);
        TextView p = tx(price, 11.5f, GOLD, true);
        p.setPadding(0, dp(4), 0, 0);
        mid.addView(p);
        card.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return card;
    }

    TextView shopBtn(CharSequence text, int fill, int textColor, View.OnClickListener clk) {
        TextView b = tx(text, 12, textColor, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(pillTex(fill, 0x44FFFFFF));
        b.setPadding(dp(15), dp(8), dp(15), dp(8));
        if (clk != null) {
            b.setOnClickListener(clk);
            pressFx(b);
        }
        return b;
    }

    void showBuyError() {
        LinearLayout body = dialogBody("Покупка недоступна", "Оплата временно недоступна. Попробуй позже — или поддержи игру через «Поддержать» ❤");
        AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        showDlg(d);
        audio.play("hurt");
    }

    void refreshFriends() {
        friendsList.removeAllViews();
        TextView loading = tx("Загружаю игроков\u2026", 13, SUB, false);
        loading.setGravity(Gravity.CENTER);
        friendsList.addView(loading);
        new Thread(() -> {
            try {
                Net.registerSync(this);
                Net.execute("UPDATE players SET last_seen = ? WHERE id = ?",
                        System.currentTimeMillis(), Net.myId);
                myFcode = Net.ensureFcode();
                final org.json.JSONArray rows = Net.listFriends();
                Net.execute("UPDATE gifts SET claimed = 1 WHERE to_id = ? AND claimed = 0", Net.myId);
                runOnUiThread(() -> refreshFriendsUi(rows));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    friendsList.removeAllViews();
                    TextView err = tx("Нет соединения с сервером игроков", 13, 0xFFFF6B7A, false);
                    err.setGravity(Gravity.CENTER);
                    friendsList.addView(err);
                });
            }
        }).start();
    }

    void refreshFriendsUi(org.json.JSONArray rows) {
        friendsList.removeAllViews();
        // === мой код друга ===
        LinearLayout my = card();
        my.setOrientation(LinearLayout.VERTICAL);
        my.addView(tx("МОЙ КОД ДРУГА", 11.5f, ACCENT, true));
        TextView code = tx(myFcode.isEmpty() ? "——————" : myFcode, 30, GOLD, true);
        code.setLetterSpacing(0.22f);
        my.addView(code);
        my.addView(tx("Покажи код другу — он введёт его у себя в этом меню", 11, SUB, false));
        friendsList.addView(my);
        // === добавить по коду ===
        LinearLayout addRow = card();
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        addRow.setGravity(Gravity.CENTER_VERTICAL);
        final EditText codeIn = new EditText(this);
        codeIn.setHint("код друга (6 знаков)");
        codeIn.setHintTextColor(0x55FFFFFF);
        codeIn.setTextColor(TXT);
        codeIn.setTextSize(15);
        codeIn.setFilters(new android.text.InputFilter[]{
                new android.text.InputFilter.AllCaps(), new android.text.InputFilter.LengthFilter(6)});
        codeIn.setSingleLine(true);
        codeIn.setPadding(dp(16), 0, dp(16), 0);
        codeIn.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        addRow.addView(codeIn, new LinearLayout.LayoutParams(0, dp(48), 1f));
        TextView addB = shopBtn("Добавить", GREEN, 0xFF1B1226, v -> {
            audio.play("click");
            final String codeStr = codeIn.getText().toString().trim();
            if (codeStr.length() != 6) { toast("Код — 6 знаков"); return; }
            new Thread(() -> {
                try {
                    final String r = Net.addFriendByCode(codeStr);
                    runOnUiThread(() -> {
                        if (r.equals("ok")) { toast("Друг добавлен!"); refreshFriends(); }
                        else if (r.equals("self")) toast("Это твой собственный код!");
                        else if (r.equals("exists")) toast("Он уже у тебя в друзьях");
                        else toast("Игрок с таким кодом не найден");
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> toast("Нет соединения с сервером"));
                }
            }).start();
        });
        LinearLayout.LayoutParams abp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
        abp.leftMargin = dp(8);
        addRow.addView(addB, abp);
        friendsList.addView(addRow);
        TextView inviteBtn = shopBtn(iconIco("icon_gift.png", " Позвать друзей"), ACCENT, 0xFF1B1226, v -> {
            audio.play("click");
            try {
                android.content.Intent sh = new android.content.Intent(android.content.Intent.ACTION_SEND);
                sh.setType("text/plain");
                sh.putExtra(android.content.Intent.EXTRA_TEXT, "Играем в Samsa Smash! Скачай: https://github.com/GrapeGG-developer/samsa/releases/download/files/Samsa-v1.6.6.15.0-release.apk");
                startActivity(android.content.Intent.createChooser(sh, "Поделиться"));
            } catch (Exception ignored) {}
        });
        friendsList.addView(inviteBtn);
        if (rows.length() == 0) {
            TextView empty = tx("Пока нет друзей — добавь по коду!", 13, SUB, false);
            empty.setGravity(Gravity.CENTER);
            friendsList.addView(empty);
        }
        long now = System.currentTimeMillis();
        for (int i = 0; i < rows.length(); i++) {
            try {
                org.json.JSONObject o = rows.getJSONObject(i);
                final long pid = Long.parseLong(o.getString("id"));
                final String nick0 = o.optString("nickname", "Игрок");
                final String nick = "Grape".equalsIgnoreCase(nick0) ? nick0 + "  \u2605 \u0420\u0430\u0437\u0440\u0430\u0431\u043E\u0442\u0447\u0438\u043A" : nick0;
                final int color = Integer.parseInt(o.optString("avatar_color", "0"));
                long seen = Long.parseLong(o.optString("last_seen", "0"));
                boolean online = now - seen < 90000;
                LinearLayout card = card();
                card.setOrientation(LinearLayout.VERTICAL);
                friendsList.addView(card);
                LinearLayout topRow = new LinearLayout(this);
                topRow.setOrientation(LinearLayout.HORIZONTAL);
                topRow.setGravity(Gravity.CENTER_VERTICAL);
                View av = avatarOrCustom(nick, color, dp(46));
                LinearLayout.LayoutParams avl = new LinearLayout.LayoutParams(dp(46), dp(46));
                avl.rightMargin = dp(12);
                topRow.addView(av, avl);
                LinearLayout mid = new LinearLayout(this);
                mid.setOrientation(LinearLayout.VERTICAL);
                mid.addView(tx(nick, 15, TXT, true));
                String when = online ? "онлайн" : "был(а) " + agoText(now - seen);
                TextView st = tx(when + "  \u00B7  волна " + o.optString("waves", "0") + "  \u00B7  побед " + o.optString("wins", "0"),
                        11.5f, online ? GREEN : SUB, false);
                st.setPadding(0, dp(3), 0, 0);
                mid.addView(st);
                topRow.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView rm = shopBtn("\u2715", 0x22FFFFFF, SUB, v -> {
                    audio.play("click");
                    confirmDialog("Удалить друга?", nick0 + " пропадёт из списка. Можно добавить снова по коду.", "Удалить", new Runnable() {
                        @Override public void run() {
                            new Thread(() -> {
                                try { Net.removeFriend(pid); } catch (Exception ignored) {}
                                runOnUiThread(() -> refreshFriends());
                            }).start();
                        }
                    });
                });
                topRow.addView(rm);
                card.addView(topRow);
                LinearLayout btns = new LinearLayout(this);
                btns.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                blp.rightMargin = dp(7);
                TextView chatB = shopBtn(iconIco("icon_profile.png", " Чат"), 0x2AFF7AD9, 0xFFFF7AD9, v -> {
                    audio.play("click");
                    openChat(pid, nick0);
                });
                chatB.setMinHeight(dp(46));
                btns.addView(chatB, blp);
                TextView giftB = shopBtn(iconIco("icon_gift.png", " Подарок"), 0x2AFFC24B, 0xFFFFC24B, v -> sendGift(pid, nick));
                giftB.setMinHeight(dp(46));
                btns.addView(giftB, blp);
                TextView open = shopBtn(iconIco("icon_players.png", " Профиль"), 0x2A6FB7FF, 0xFF9FC4FF, v -> {
                    audio.play("click");
                    openProfile(pid, nick, color);
                });
                open.setMinHeight(dp(46));
                btns.addView(open, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                LinearLayout.LayoutParams btnsLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                btnsLp.topMargin = dp(10);
                card.addView(btns, btnsLp);
            } catch (Exception ignored) {}
        }
    }

    String agoText(long ms) {
        long m = ms / 60000;
        if (m < 1) return "только что";
        if (m < 60) return m + " мин назад";
        long h = m / 60;
        if (h < 24) return h + " ч назад";
        return (h / 24) + " дн назад";
    }

    // аватарка: своя картинка (если есть) или цветной кружок с буквой
    View avatarOrCustom(String nick, int color, int size) {
        try {
            String cav = prefs.customAvatar();
            boolean self = Net.myNick == null || nick == null || nick.equalsIgnoreCase(Net.myNick);
            if (cav != null && !cav.isEmpty() && self) {
                byte[] b = android.util.Base64.decode(cav, android.util.Base64.DEFAULT);
                android.graphics.Bitmap src = android.graphics.BitmapFactory.decodeByteArray(b, 0, b.length);
                if (src != null) {
                    int sz = Math.min(src.getWidth(), src.getHeight());
                    android.graphics.Bitmap sq = android.graphics.Bitmap.createBitmap(src,
                            (src.getWidth() - sz) / 2, (src.getHeight() - sz) / 2, sz, sz);
                    android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
                    android.graphics.Canvas cv = new android.graphics.Canvas(out);
                    android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                    android.graphics.RectF rf = new android.graphics.RectF(0, 0, size, size);
                    cv.drawOval(rf, pt);
                    pt.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN));
                    cv.drawBitmap(sq, null, rf, pt);
                    ImageView iv = new ImageView(this);
                    iv.setImageBitmap(out);
                    iv.setLayoutParams(new LinearLayout.LayoutParams(size, size));
                    return iv;
                }
            }
        } catch (Throwable ignored) {}
        return avatarView(nick, color, size);
    }

    TextView avatarView(String nick, int color, int size) {
        TextView av = tx(nick.isEmpty() ? "?" : nick.substring(0, 1).toUpperCase(), size * 0.5f / getResources().getDisplayMetrics().density, 0xFF1B1226, true);
        av.setGravity(Gravity.CENTER);
        av.setMinWidth(size);
        av.setMaxWidth(size);
        av.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
        gd.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        gd.setColor(Net.AV_COLORS[Math.abs(color) % Net.AV_COLORS.length]);
        av.setBackground(gd);
        return av;
    }

    void openProfile(final long pid, final String nick, final int color) {
        profileId = pid;
        profileNick = nick;
        profileColor = color;
        scrProfile.removeAllViews();
        if (pid == Net.myId) {
            TextView editB = shopBtn(iconIco("icon_wrench.png", " Сменить аватарку и ник"), 0x2AFFA94D, 0xFFFFC24B, v -> {
                audio.play("click");
                showOnly(scrSettings);
            });
            LinearLayout.LayoutParams ebp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ebp.bottomMargin = dp(12);
            scrProfile.addView(editB, ebp);
        }
        if (pid != Net.myId) {
            LinearLayout irow = card();
            irow.setOrientation(LinearLayout.HORIZONTAL);
            irow.setGravity(Gravity.CENTER_VERTICAL);
            irow.addView(tx("Взаимодействия:", 12.5f, SUB, false));
            TextView likeB = shopBtn(iconIco("icon_heart.png", " Лайк"), 0x33FF6B9A, 0xFFFF6B9A, v -> {
                audio.play("click");
                new Thread(() -> {
                    try {
                        Net.execute("CREATE TABLE IF NOT EXISTS likes (id INTEGER PRIMARY KEY, ts INTEGER, from_id INTEGER, to_id INTEGER, kind TEXT)");
                        Net.execute("INSERT INTO likes (ts, from_id, to_id, kind) VALUES (" + System.currentTimeMillis() + ", " + Net.myId + ", " + pid + ", 'like')");
                    } catch (Exception ignored) {}
                }).start();
                toast("Лайк отправлен!");
            });
            irow.addView(likeB, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView pokeB = shopBtn(iconIco("icon_bolt.png", " Тык"), 0x33FFB347, 0xFFFFB347, v -> {
                audio.play("click");
                new Thread(() -> {
                    try {
                        Net.execute("CREATE TABLE IF NOT EXISTS likes (id INTEGER PRIMARY KEY, ts INTEGER, from_id INTEGER, to_id INTEGER, kind TEXT)");
                        Net.execute("INSERT INTO likes (ts, from_id, to_id, kind) VALUES (" + System.currentTimeMillis() + ", " + Net.myId + ", " + pid + ", 'poke')");
                    } catch (Exception ignored) {}
                }).start();
                toast("Тык отправлен!");
            });
            irow.addView(pokeB, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams irlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            irlp.bottomMargin = dp(8);
            scrProfile.addView(irow, irlp);
        }
        // === ВЫБОР АВАТАРКИ (только свой профиль) ===
        try {
            boolean ownProfile = (pid == Net.myId)
                    || (Net.myNick != null && nick != null && nick.equalsIgnoreCase(Net.myNick));
            if (ownProfile) {
            LinearLayout avRow = card();
            avRow.setOrientation(LinearLayout.VERTICAL);
            avRow.addView(tx(" \u0410\u0432\u0430\u0442\u0430\u0440\u043A\u0430", 13f, ACCENT, true));
            final LinearLayout avGrid = new LinearLayout(this);
            avGrid.setOrientation(LinearLayout.HORIZONTAL);
            for (int ai = 0; ai < 8; ai++) {
                final int avId = ai;
                ImageView av = new ImageView(this);
                android.graphics.Bitmap abm = texBmp("av" + ai);
                if (abm != null) av.setImageBitmap(abm);
                av.setScaleType(ImageView.ScaleType.CENTER_CROP);
                LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(54), dp(54));
                alp.setMargins(dp(3), dp(5), dp(3), dp(5));
                av.setLayoutParams(alp);
                av.setAlpha(prefs.avatar() == ai ? 1f : 0.5f);
                av.setOnClickListener(v -> {
                    audio.play("click");
                    prefs.setAvatar(avId);
                    for (int k2 = 0; k2 < avGrid.getChildCount(); k2++) {
                        avGrid.getChildAt(k2).setAlpha(k2 == avId ? 1f : 0.5f);
                    }
                    toast("\u0410\u0432\u0430\u0442\u0430\u0440\u043A\u0430 \u0432\u044B\u0431\u0440\u0430\u043D\u0430!");
                    final String avs = "av" + avId;
                    new Thread(() -> {
                        try { Net.execute("UPDATE players SET avatar = ? WHERE id = ?", avs, Net.myId); } catch (Exception ignored) {}
                    }).start();
                });
                avGrid.addView(av);
            }
            TextView ownAv = tx("  Своя  ", 11.5f, 0xFF1B1226, true);
            ownAv.setGravity(Gravity.CENTER);
            ownAv.setBackground(pillTex(GOLD, 0x66FFC24B));
            LinearLayout.LayoutParams oalp = new LinearLayout.LayoutParams(dp(54), dp(54));
            oalp.setMargins(dp(3), dp(5), dp(3), dp(5));
            avGrid.addView(ownAv, oalp);
            ownAv.setOnClickListener(v -> {
                audio.play("click");
                try {
                    Intent pick = new Intent(Intent.ACTION_PICK);
                    pick.setType("image/*");
                    startActivityForResult(pick, REQ_PICK_AVATAR);
                } catch (Throwable e) {
                    toast("Не удалось открыть галерею");
                }
            });
            avRow.addView(avGrid);
            scrProfile.addView(avRow);
            }
        } catch (Throwable ignored) {}
        scrProfile.setBackground(orbsBg());
        scrProfile.addView(header(nick));
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(20), dp(12), dp(20), dp(30));
        scrProfile.addView(c, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        View bigAv = avatarOrCustom(nick, color, dp(100));
        LinearLayout.LayoutParams bavlp = new LinearLayout.LayoutParams(dp(100), dp(100));
        c.addView(bigAv, bavlp);
        TextView nm = tx(nick, 23, TXT, true);
        nm.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(12);
        c.addView(nm, nlp);
        final TextView stats = tx("Загружаю профиль\u2026", 13, SUB, false);
        stats.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        c.addView(stats, slp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(22);
        row.addView(shopBtn("  \u2709 Чат  ", 0x33FFFFFF, TXT, v -> {
            audio.play("click");
            openChat(pid, nick);
        }));
        TextView sp = tx(" ", 8, TXT, false);
        row.addView(sp);
        row.addView(shopBtn("  \u2661 Подарок  ", 0x33FFC24B, TXT, v -> {
            audio.play("click");
            giftDialog(pid, nick);
        }));
        sp = tx(" ", 8, TXT, false);
        row.addView(sp);
        row.addView(shopBtn("  \u25B6 Вместе  ", GREEN, 0xFF1B1226, v -> {
            audio.play("click");
            joinMp(pid, nick);
        }));
        c.addView(row, rlp);

        showOnly(scrProfile);
        new Thread(() -> {
            try {
                org.json.JSONArray rows = Net.query(
                        "SELECT kills, waves, gifts_got, last_seen, in_game FROM players WHERE id = ?", pid);
                if (rows.length() > 0) {
                    org.json.JSONObject o = rows.getJSONObject(0);
                    long seen = Long.parseLong(o.optString("last_seen", "0"));
                    boolean online = System.currentTimeMillis() - seen < 90000;
                    final String s = (online ? "сейчас в игре" : "был(а) недавно")
                            + "  \u00B7  волны: " + o.optString("waves", "0")
                            + "  \u00B7  победы: " + o.optString("kills", "0")
                            + "  \u00B7  подарков: " + o.optString("gifts_got", "0");
                    runOnUiThread(() -> stats.setText(s));
                }
            } catch (Exception e) {
                runOnUiThread(() -> stats.setText("Профиль недоступен"));
            }
        }).start();
    }

    void giftDialog(final long toId, String nick) {
        LinearLayout body = dialogBody("Подарок для " + nick, "Выбери подарок — он придёт игроку");
        String[] kinds = {"\u2661 Сердечко  +HP", "\u2666 Монетки", "\u2728 Сюрприз"};
        for (final String k : kinds) {
            TextView b = shopBtn(k, 0x33FFFFFF, TXT, v -> {
                audio.play("coin");
                new Thread(() -> {
                    try {
                        Net.execute("INSERT INTO gifts (from_id, to_id, kind, ts, claimed) VALUES (?, ?, ?, ?, 0)",
                                Net.myId, toId, k, System.currentTimeMillis());
                    } catch (Exception ignored) {}
                }).start();
                toast("Подарок отправлен: " + nick);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
            lp.topMargin = dp(8);
            body.addView(b, lp);
        }
        AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        showDlg(d);
    }

    void joinMp(long pid, String nick) {
        long a = Math.min(Net.myId, pid), b = Math.max(Net.myId, pid);
        game.mpSession = "s" + a + "_" + b;
        game.mpPartnerName = nick;
        chatPartnerId = pid;
        chatPartnerName = nick;
        toast("Мультиплеер с " + nick + " — играем вместе!");
        startGame();
    }

    void openChat(long pid, String nick) {
        chatPartnerId = pid;
        chatPartnerName = nick;
        chatInput = null;
        scrChat.removeAllViews();
        scrChat.setBackground(orbsBg());
        scrChat.addView(header("Чат \u00B7 " + nick));
        chatList = new LinearLayout(this);
        chatList.setOrientation(LinearLayout.VERTICAL);
        chatList.setPadding(dp(14), dp(6), dp(14), dp(10));
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(chatList, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scrChat.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setPadding(dp(14), dp(8), dp(14), dp(14));
        chatInput = new EditText(this);
        chatInput.setHint("сообщение\u2026");
        chatInput.setHintTextColor(0x55FFFFFF);
        chatInput.setTextColor(TXT);
        chatInput.setTextSize(14);
        chatInput.setSingleLine(true);
        chatInput.setPadding(dp(16), 0, dp(16), 0);
        chatInput.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        inputRow.addView(chatInput, new LinearLayout.LayoutParams(0, dp(50), 1f));
        TextView send = tx("  \u27A4  ", 18, 0xFF1B1226, true);
        send.setGravity(Gravity.CENTER);
        send.setBackground(solidTex(ACCENT, dp(16)));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(56), dp(50));
        slp.leftMargin = dp(8);
        inputRow.addView(send, slp);
        final long fpid = pid;
        send.setOnClickListener(v -> {
            audio.play("click");
            String msg = chatInput.getText().toString().trim();
            if (msg.isEmpty()) return;
            chatInput.setText("");
            final String m = msg;
            new Thread(() -> {
                try {
                    boolean muted = false;
                    try {
                        org.json.JSONArray mq = Net.query("SELECT muted FROM players WHERE id = ?", Net.myId);
                        muted = mq.length() > 0 && mq.getJSONObject(0).optString("muted", "0").equals("1");
                    } catch (Exception ignored) {}
                    if (muted) {
                        runOnUiThread(() -> toast("  Чат ограничен администратором"));
                        return;
                    }
                    Net.execute("INSERT INTO messages (from_id, to_id, text, ts) VALUES (?, ?, ?, ?)",
                            Net.myId, fpid, m, System.currentTimeMillis());
                } catch (Exception ignored) {}
            }).start();
            loadChat();
        });
        scrChat.addView(inputRow);
        showOnly(scrChat);

        if (chatPoll != null) overlay.removeCallbacks(chatPoll);
        chatPoll = new Runnable() {
            @Override
            public void run() {
                if (chatList == null || scrChat.getVisibility() != View.VISIBLE) return;
                loadChat();
                overlay.postDelayed(this, 2500);
            }
        };
        overlay.post(chatPoll);
        loadChat();
    }

    void loadChat() {
        if (chatPartnerId == 0) return;
        final long partner = chatPartnerId;
        new Thread(() -> {
            try {
                Net.markRead(partner);
                try { Net.markReadVoice(partner); } catch (Exception ignored) {}
                final org.json.JSONArray rows = Net.listMessagesAll(partner);
                final org.json.JSONArray vrows = Net.listVoiceAll(partner);
                final java.util.ArrayList<org.json.JSONObject> items = new java.util.ArrayList<>();
                for (int vi = 0; vi < rows.length(); vi++) {
                    try { org.json.JSONObject o = rows.getJSONObject(vi); o.put("kind", "text"); items.add(o); } catch (Exception ignored) {}
                }
                for (int vi = 0; vi < vrows.length(); vi++) {
                    try { org.json.JSONObject o = vrows.getJSONObject(vi); o.put("kind", "voice"); items.add(o); } catch (Exception ignored) {}
                }
                java.util.Collections.sort(items, new java.util.Comparator<org.json.JSONObject>() {
                    @Override public int compare(org.json.JSONObject a, org.json.JSONObject b) {
                        long ta = 0, tb = 0;
                        try { ta = Long.parseLong(a.optString("ts", "0")); } catch (Exception ignored) {}
                        try { tb = Long.parseLong(b.optString("ts", "0")); } catch (Exception ignored) {}
                        return Long.compare(ta, tb);
                    }
                });
                runOnUiThread(() -> {
                    if (chatList == null || chatPartnerId != partner) return;
                    chatList.removeAllViews();
                    java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT);
                    for (int i = 0; i < items.size(); i++) {
                        try {
                            org.json.JSONObject o = items.get(i);
                            boolean mine = o.optString("from_id", "").equals(String.valueOf(Net.myId));
                            LinearLayout cell = new LinearLayout(this);
                            cell.setOrientation(LinearLayout.VERTICAL);
                            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                            clp.topMargin = dp(5);
                            clp.gravity = mine ? Gravity.RIGHT : Gravity.LEFT;
                            final TextView bubble;
                            if (o.optString("kind", "text").equals("voice")) {
                                final double vdur = o.optDouble("dur", 0);
                                String vmm = ((int) vdur / 60) + ":" + String.format(java.util.Locale.ROOT, "%02d", (int) vdur % 60);
                                bubble = tx(" \u25B6  \u0413\u043e\u043b\u043e\u0441\u043e\u0432\u043e\u0435 \u00b7 " + vmm, 13.5f, mine ? 0xFF1B1226 : TXT, true);
                                final String audioB64 = o.optString("audio", "");
                                bubble.setOnClickListener(v -> {
                                    audio.play("click");
                                    playVoice(audioB64, bubble);
                                });
                            } else {
                                bubble = tx(o.optString("text", ""), 13.5f, mine ? 0xFF1B1226 : TXT, false);
                            }
                            bubble.setBackground(pillTex(mine ? ACCENT : 0x22FFFFFF, dp(16)));
                            bubble.setPadding(dp(14), dp(9), dp(14), dp(9));
                            cell.addView(bubble);
                            long ts = 0, readAt = 0;
                            try { ts = Long.parseLong(o.optString("ts", "0")); } catch (Exception ignored) {}
                            try { readAt = Long.parseLong(o.optString("read_at", "0")); } catch (Exception ignored) {}
                            String meta = (ts > 0 ? fmt.format(new java.util.Date(ts)) : "")
                                    + (mine ? (readAt > 0 ? "  \u2713\u2713" : "  \u2713") : "");
                            TextView mt = tx(meta, 9.5f, SUB, false);
                            mt.setPadding(dp(6), dp(2), dp(6), 0);
                            cell.addView(mt);
                            chatList.addView(cell, clp);
                        } catch (Exception ignored) {}
                    }
                    try { ScrollView sv = (ScrollView) (chatList.getParent()); if (sv != null) sv.post(() -> sv.fullScroll(View.FOCUS_DOWN)); } catch (Exception ignored) {}
                });
            } catch (Exception ignored) {}
        }).start();
    }

    // ---------- голосовые сообщения ----------

    void startVoiceRec() {
        if (voiceRec) return;
        if (CallManager.active) { toast("\u0412\u043e \u0432\u0440\u0435\u043c\u044f \u0437\u0432\u043e\u043d\u043a\u0430 \u0433\u043e\u043b\u043e\u0441\u043e\u0432\u044b\u0435 \u043d\u0435\u0434\u043e\u0441\u0442\u0443\u043f\u043d\u044b"); return; }
        try {
            int min = android.media.AudioRecord.getMinBufferSize(8000,
                    android.media.AudioFormat.CHANNEL_IN_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT);
            voiceRecDevice = new android.media.AudioRecord(android.media.MediaRecorder.AudioSource.MIC, 8000,
                    android.media.AudioFormat.CHANNEL_IN_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(min, 8192));
            voiceRecBuf = new ByteArrayOutputStream();
            voiceRecStart = System.currentTimeMillis();
            voiceRec = true;
            voiceCancel = false;
            audio.play("click");
            voiceRecDevice.startRecording();
            showVoicePill();
            voiceRecThread = new Thread(() -> {
                byte[] b = new byte[4000];
                while (voiceRec) {
                    try {
                        int n = voiceRecDevice.read(b, 0, b.length);
                        if (n > 0) voiceRecBuf.write(b, 0, n);
                        if (System.currentTimeMillis() - voiceRecStart > 30000) {
                            runOnUiThread(() -> stopVoiceRec(false));
                            break;
                        }
                    } catch (Exception e) { break; }
                }
            });
            voiceRecThread.start();
        } catch (Exception e) {
            voiceRec = false;
            toast("\u041c\u0438\u043a\u0440\u043e\u0444\u043e\u043d \u043d\u0435\u0434\u043e\u0441\u0442\u0443\u043f\u0435\u043d");
        }
    }

    void stopVoiceRec(boolean cancelled) {
        if (!voiceRec) return;
        voiceRec = false;
        try { voiceRecDevice.stop(); voiceRecDevice.release(); } catch (Exception ignored) {}
        hideVoicePill();
        final boolean drop = cancelled || voiceCancel;
        voiceCancel = false;
        final byte[] pcm = voiceRecBuf == null ? null : voiceRecBuf.toByteArray();
        final long durMs = System.currentTimeMillis() - voiceRecStart;
        if (drop) { toast("\u0417\u0430\u043f\u0438\u0441\u044c \u043e\u0442\u043c\u0435\u043d\u0435\u043d\u0430"); return; }
        if (pcm == null || durMs < 600) { audio.play("hurt"); toast("\u0421\u043b\u0438\u0448\u043a\u043e\u043c \u043a\u043e\u0440\u043e\u0442\u043a\u043e"); return; }
        final long fpid = chatPartnerId;
        audio.play("click");
        new Thread(() -> {
            try {
                String b64 = android.util.Base64.encodeToString(pcm, android.util.Base64.NO_WRAP);
                Net.execute("INSERT INTO voice_msgs (from_id, to_id, audio, dur, ts, read_at) VALUES (?, ?, ?, ?, ?, 0)",
                        Net.myId, fpid, b64, durMs / 1000.0, System.currentTimeMillis());
                runOnUiThread(() -> { if (scrChat.getVisibility() == View.VISIBLE) loadChat(); });
            } catch (Exception e) {
                runOnUiThread(() -> toast("\u041d\u0435 \u043e\u0442\u043f\u0440\u0430\u0432\u0438\u043b\u043e\u0441\u044c \u2014 \u043d\u0435\u0442 \u0441\u0435\u0442\u0438"));
            }
        }).start();
    }

    void showVoicePill() {
        hideVoicePill();
        voiceRecPill = tx(" \uD83D\uDD34 \u0417\u0430\u043f\u0438\u0441\u044c 0:00 \u2014 \u043e\u0442\u043f\u0443\u0441\u0442\u0438, \u0447\u0442\u043e\u0431\u044b \u043e\u0442\u043f\u0440\u0430\u0432\u0438\u0442\u044c", 12.5f, TXT, true);
        voiceRecPill.setBackground(solidTex(0xE62A1B3D, dp(18)));
        voiceRecPill.setPadding(dp(18), dp(10), dp(18), dp(10));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.topMargin = dp(86);
        overlay.addView(voiceRecPill, lp);
        overlay.post(voicePillTick);
    }

    void hideVoicePill() {
        overlay.removeCallbacks(voicePillTick);
        if (voiceRecPill != null) { overlay.removeView(voiceRecPill); voiceRecPill = null; }
    }

    void playVoice(final String b64, final TextView btn) {
        if (voicePlayTrack != null) {
            try { android.media.AudioTrack t = voicePlayTrack; voicePlayTrack = null; t.stop(); t.release(); } catch (Exception ignored) {}
            btn.setText(" \u25B6  \u0413\u043e\u043b\u043e\u0441\u043e\u0432\u043e\u0435");
            return;
        }
        final byte[] pcm;
        try { pcm = android.util.Base64.decode(b64, android.util.Base64.NO_WRAP); } catch (Exception e) { return; }
        if (pcm == null || pcm.length == 0) return;
        btn.setText(" \u25B6  \u0418\u0433\u0440\u0430\u0435\u0442\u2026");
        new Thread(() -> {
            try {
                int min = android.media.AudioTrack.getMinBufferSize(8000,
                        android.media.AudioFormat.CHANNEL_OUT_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT);
                android.media.AudioTrack t = new android.media.AudioTrack.Builder()
                        .setAudioAttributes(new android.media.AudioAttributes.Builder()
                                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        .setAudioFormat(new android.media.AudioFormat.Builder()
                                .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(8000)
                                .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build())
                        .setBufferSizeInBytes(Math.max(min, 8192))
                        .setTransferMode(android.media.AudioTrack.MODE_STREAM).build();
                voicePlayTrack = t;
                t.play();
                t.write(pcm, 0, pcm.length);
                while (voicePlayTrack == t && t.getPlaybackHeadPosition() < pcm.length / 2) Thread.sleep(60);
                if (voicePlayTrack == t) { voicePlayTrack = null; t.stop(); t.release(); }
            } catch (Exception ignored) {}
            runOnUiThread(() -> btn.setText(" \u25B6  \u0413\u043e\u043b\u043e\u0441\u043e\u0432\u043e\u0435"));
        }).start();
    }

    // ---------- покупка Самса ----------

    void grantCoins(final long uid, final int coins, final String note) {
        new Thread(() -> {
            try {
                Net.execute("UPDATE players SET coins = COALESCE(coins, 0) + ?, coins_lock = 1 WHERE id = ?", coins, uid);
                Net.execute("INSERT INTO messages (from_id, to_id, text, ts) VALUES (0, ?, ?, ?)",
                        uid, "\u2705 \u041d\u0430\u0447\u0438\u0441\u043b\u0435\u043d\u043e " + coins + " \u0421-\u043a\u043e\u0438\u043d\u043e\u0432 (" + note + ")", System.currentTimeMillis());
            } catch (Exception ignored) {}
        }).start();
    }

    void buyCoinsDialog(final String pack, final int coins, final int amountRub) {
        final String code = "SC-" + Integer.toString(new java.util.Random().nextInt(0xFFFFF) + 0x100000, 36).toUpperCase();
        final AlertDialog[] dd = new AlertDialog[1];
        LinearLayout body = dialogBody(" \uD83D\uDCB0 " + pack, "\u041e\u043f\u043b\u0430\u0442\u0430 " + amountRub + "\u20BD \u2014 \u043c\u043e\u043d\u0435\u0442\u044b \u043f\u0440\u0438\u0434\u0443\u0442 \u0441\u0440\u0430\u0437\u0443 \u043f\u043e\u0441\u043b\u0435 \u043e\u043f\u043b\u0430\u0442\u044b");
        TextView codeT = tx(" \u041a\u043e\u0434 \u043e\u043f\u043b\u0430\u0442\u044b:  " + code, 17, GOLD, true);
        codeT.setGravity(Gravity.CENTER);
        codeT.setPadding(0, dp(10), 0, dp(6));
        body.addView(codeT);
        TextView how = tx("1. \u041d\u0430\u0436\u043c\u0438 \u00ab\u041e\u043f\u043b\u0430\u0442\u0438\u0442\u044c\u00bb \u0438 \u0432\u0432\u0435\u0434\u0438 " + amountRub + "\u20BD\n2. \u0412 \u043a\u043e\u043c\u043c\u0435\u043d\u0442\u0430\u0440\u0438\u0438 \u043e\u0431\u044f\u0437\u0430\u0442\u0435\u043b\u044c\u043d\u043e \u0443\u043a\u0430\u0436\u0438 \u043a\u043e\u0434: " + code + "\n3. \u041e\u043f\u043b\u0430\u0442\u0438 \u043a\u0430\u0440\u0442\u043e\u0439 \u0438 \u043d\u0430\u0436\u043c\u0438 \u00ab\u042f \u043e\u043f\u043b\u0430\u0442\u0438\u043b\u00bb", 12.5f, SUB, false);
        how.setLineSpacing(dp(4), 1f);
        how.setPadding(dp(6), dp(2), dp(6), dp(10));
        body.addView(how);
        body.addView(menuBtn(" \uD83D\uDCB3  \u041e\u043f\u043b\u0430\u0442\u0438\u0442\u044c " + amountRub + "\u20BD", GOLD, 0xFF1B1226, v -> {
            audio.play("click");
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://pay.cloudtips.ru/p/c9e9cb6d")));
            } catch (Exception ignored) {}
        }));
        body.addView(menuBtn(" \u2705  \u042f \u043e\u043f\u043b\u0430\u0442\u0438\u043b \u2014 \u043e\u0442\u043f\u0440\u0430\u0432\u0438\u0442\u044c \u0437\u0430\u044f\u0432\u043a\u0443", ACCENT, 0xFF1B1226, v -> {
            audio.play("coin");
            new Thread(() -> {
                try {
                    Net.execute("INSERT INTO purchases (user_id, nick, pack, coins, amount, code, status, ts) VALUES (?, ?, ?, ?, ?, ?, 'pending', ?)",
                            Net.myId, Net.myNick, pack, coins, amountRub, code, System.currentTimeMillis());
                } catch (Exception ignored) {}
            }).start();
            toast(" \u0417\u0430\u044f\u0432\u043a\u0430 " + code + " \u043e\u0442\u043f\u0440\u0430\u0432\u043b\u0435\u043d\u0430! \u041c\u043e\u043d\u0435\u0442\u044b \u043f\u0440\u0438\u0434\u0443\u0442 \u043f\u043e\u0441\u043b\u0435 \u043e\u043f\u043b\u0430\u0442\u044b");
            if (dd[0] != null) dd[0].dismiss();
        }));
        if (isGrapeAcct()) {
            body.addView(menuBtn(" \uD83C\uDF81  \u0412\u044b\u0434\u0430\u0442\u044c \u0441\u0435\u0431\u0435 (\u0442\u0435\u0441\u0442)", 0x22FFFFFF, SUB, v -> {
                audio.play("coin");
                grantCoins(Net.myId, coins, "\u0442\u0435\u0441\u0442");
                toast("+" + coins + " \u0421-\u043a\u043e\u0438\u043d\u043e\u0432 \u2014 \u043f\u0440\u0438\u0434\u0443\u0442 \u0432 \u0442\u0435\u0447\u0435\u043d\u0438\u0435 15 \u0441\u0435\u043a");
                if (dd[0] != null) dd[0].dismiss();
            }));
        }
        body.addView(menuBtn("\u041e\u0442\u043c\u0435\u043d\u0430", 0x22FFFFFF, SUB, v -> {
            audio.play("click");
            if (dd[0] != null) dd[0].dismiss();
        }));
        dd[0] = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        dd[0].getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        showDlg(dd[0]);
    }

    void purchasesAdmin() {
        final AlertDialog[] dd = new AlertDialog[1];
        LinearLayout body = dialogBody(" \uD83D\uDCB3 \u0417\u0430\u044f\u0432\u043a\u0438 \u043d\u0430 \u0421-\u043a\u043e\u0438\u043d\u044b", "\u041f\u0440\u043e\u0432\u0435\u0440\u044c \u043e\u043f\u043b\u0430\u0442\u0443 \u0438 \u0432\u044b\u0434\u0430\u0439 \u043c\u043e\u043d\u0435\u0442\u044b");
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        body.addView(list);
        final TextView loading = tx("\u0417\u0430\u0433\u0440\u0443\u0436\u0430\u044e\u2026", 12, SUB, false);
        list.addView(loading);
        dd[0] = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        dd[0].getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        showDlg(dd[0]);
        new Thread(() -> {
            try {
                final org.json.JSONArray rows = Net.query("SELECT id, user_id, nick, pack, coins, amount, code, ts FROM purchases WHERE status = 'pending' ORDER BY id ASC LIMIT 30");
                runOnUiThread(() -> {
                    list.removeView(loading);
                    if (rows.length() == 0) {
                        TextView none = tx(" \u0417\u0430\u044f\u0432\u043e\u043a \u043d\u0435\u0442", 12.5f, SUB, false);
                        none.setGravity(Gravity.CENTER);
                        list.addView(none);
                        return;
                    }
                    for (int i = 0; i < rows.length(); i++) {
                        try {
                            final org.json.JSONObject o = rows.getJSONObject(i);
                            LinearLayout row = new LinearLayout(this);
                            row.setOrientation(LinearLayout.VERTICAL);
                            row.setPadding(0, dp(8), 0, dp(4));
                            row.addView(tx(o.optString("nick", "?") + " \u00b7 " + o.optString("pack", "?"), 13, TXT, true));
                            row.addView(tx("\u043a\u043e\u0434 " + o.optString("code", "?") + " \u00b7 " + o.optString("amount", "?") + "\u20BD \u00b7 id" + o.optString("id", "?"), 11, SUB, false));
                            LinearLayout bb = new LinearLayout(this);
                            bb.setOrientation(LinearLayout.HORIZONTAL);
                            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                            blp.topMargin = dp(6);
                            bb.addView(menuBtn(" \u0412\u044b\u0434\u0430\u0442\u044c " + o.optString("coins", "?"), GOLD, 0xFF1B1226, v -> {
                                audio.play("coin");
                                final long uid = Long.parseLong(o.optString("user_id", "0"));
                                final int cn = Integer.parseInt(o.optString("coins", "0"));
                                final long pid = Long.parseLong(o.optString("id", "0"));
                                grantCoins(uid, cn, "\u043e\u043f\u043b\u0430\u0442\u0430 " + o.optString("code", ""));
                                new Thread(() -> {
                                    try { Net.execute("UPDATE purchases SET status = 'done', processed_at = ? WHERE id = ?", System.currentTimeMillis(), pid); } catch (Exception ignored) {}
                                }).start();
                                toast(" \u041d\u0430\u0447\u0438\u0441\u043b\u0435\u043d\u043e " + cn + " \u2192 " + o.optString("nick", "?"));
                                list.removeView(row);
                            }), blp);
                            bb.addView(menuBtn("\uD83D\uDDD1 \u041e\u0442\u043a\u043b\u043e\u043d\u0438\u0442\u044c", 0x22FFFFFF, SUB, v -> {
                                audio.play("click");
                                final long uid = Long.parseLong(o.optString("user_id", "0"));
                                final long pid = Long.parseLong(o.optString("id", "0"));
                                new Thread(() -> {
                                    try {
                                        Net.execute("UPDATE purchases SET status = 'rejected', processed_at = ? WHERE id = ?", System.currentTimeMillis(), pid);
                                        Net.execute("INSERT INTO messages (from_id, to_id, text, ts) VALUES (0, ?, ?, ?)",
                                                uid, "\u274C \u0417\u0430\u044f\u0432\u043a\u0430 " + o.optString("code", "") + " \u043e\u0442\u043a\u043b\u043e\u043d\u0435\u043d\u0430 \u2014 \u043e\u043f\u043b\u0430\u0442\u0430 \u043d\u0435 \u043d\u0430\u0439\u0434\u0435\u043d\u0430", System.currentTimeMillis());
                                    } catch (Exception ignored) {}
                                }).start();
                                toast(" \u0417\u0430\u044f\u0432\u043a\u0430 \u043e\u0442\u043a\u043b\u043e\u043d\u0435\u043d\u0430");
                                list.removeView(row);
                            }));
                            row.addView(bb);
                            list.addView(row);
                        } catch (Exception ignored) {}
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    list.removeView(loading);
                    TextView err = tx(" \u041e\u0448\u0438\u0431\u043a\u0430 \u0437\u0430\u0433\u0440\u0443\u0437\u043a\u0438 \u0437\u0430\u044f\u0432\u043e\u043a", 12, 0xFFFF6B7A, false);
                    list.addView(err);
                });
            }
        }).start();
    }

    volatile boolean netSyncBusy = false;

    void sendGift(final long pid, final String nick) {
        audio.play("click");
        if (pid == Net.myId) { toast("\u042D\u0442\u043E \u0442\u044B!"); return; }
        if (prefs.coins() < 100) { audio.play("hurt"); toast("\u041D\u0443\u0436\u043D\u043E 100 Самса \u0434\u043B\u044F \u043F\u043E\u0434\u0430\u0440\u043A\u0430"); return; }
        prefs.setCoins(prefs.coins() - 100);
        refreshCoinsLabels();
        audio.play("coin");
        toast("\u041F\u043E\u0434\u0430\u0440\u043E\u043A \u0434\u043B\u044F " + nick + ": 100 Самса!");
        new Thread(() -> {
            try {
                Net.execute("INSERT INTO gifts (from_id, to_id, kind, claimed) VALUES (?, ?, 'coins:100', 0)", Net.myId, pid);
            } catch (Exception e) {
                try {
                    Net.execute("INSERT INTO gifts (from_id, to_id, kind, claimed, ts) VALUES (?, ?, 'coins:100', 0, ?)", Net.myId, pid, System.currentTimeMillis());
                } catch (Exception ignored) {}
            }
        }).start();
    }

    void openLeaderboard() {
        audio.play("click");
        friendsList.removeAllViews();
        TextView loading = tx("\u0417\u0430\u0433\u0440\u0443\u0436\u0430\u044E \u0442\u043E\u043F...", 13, SUB, false);
        loading.setGravity(Gravity.CENTER);
        friendsList.addView(loading);
        new Thread(() -> {
            try {
                final org.json.JSONArray rows = Net.query(
                        "SELECT id, nickname, avatar_color, waves, kills FROM players WHERE nickname NOT IN ('\u0421\u0430\u043C\u0441\u0430','\u0441\u0430\u043C\u0441\u0430','\u0422\u0435\u0441\u0442','\u0442\u0435\u0441\u0442','Test','test','Samsa','samsa') ORDER BY CAST(waves AS INTEGER) DESC, CAST(kills AS INTEGER) DESC LIMIT 20");
                runOnUiThread(() -> {
                    friendsList.removeAllViews();
                    friendsList.addView(shopBtn("\u2190 \u041D\u0430\u0437\u0430\u0434", 0x22FFFFFF, TXT, v -> refreshFriends()));
                    TextView h = center("\uD83C\uDFC6 \u0422\u043E\u043F \u043F\u043E \u0432\u043E\u043B\u043D\u0430\u043C", 18, GOLD, true);
                    friendsList.addView(h);
                    for (int i = 0; i < rows.length(); i++) {
                        try {
                            org.json.JSONObject o = rows.getJSONObject(i);
                            String nick = o.optString("nickname", "\u0418\u0433\u0440\u043E\u043A");
                            if (fakeNick(nick)) continue;
                            int color = Integer.parseInt(o.optString("avatar_color", "0"));
                            LinearLayout card = card();
                            card.setGravity(Gravity.CENTER_VERTICAL);
                            TextView place = tx("#" + (i + 1), 15, GOLD, true);
                            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(42), ViewGroup.LayoutParams.WRAP_CONTENT);
                            plp.rightMargin = dp(6);
                            card.addView(place, plp);
                            TextView av = avatarView(nick, color, dp(38));
                            LinearLayout.LayoutParams avl = new LinearLayout.LayoutParams(dp(38), dp(38));
                            avl.rightMargin = dp(10);
                            card.addView(av, avl);
                            LinearLayout mid = new LinearLayout(this);
                            mid.setOrientation(LinearLayout.VERTICAL);
                            mid.addView(tx(nick, 14, TXT, true));
                            TextView st = tx("\u0432\u043E\u043B\u043D\u0430 " + o.optString("waves", "0") + "  \u00B7  \u0443\u0431\u0438\u0439\u0441\u0442\u0432 " + o.optString("kills", "0"), 11.5f, SUB, false);
                            st.setPadding(0, dp(3), 0, 0);
                            mid.addView(st);
                            card.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                            friendsList.addView(card);
                        } catch (Exception ignored) {}
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    friendsList.removeAllViews();
                    TextView err = tx("\u041D\u0435\u0442 \u0441\u043E\u0435\u0434\u0438\u043D\u0435\u043D\u0438\u044F \u0441 \u0441\u0435\u0440\u0432\u0435\u0440\u043E\u043C", 13, 0xFFFF6B7A, false);
                    err.setGravity(Gravity.CENTER);
                    friendsList.addView(err);
                    friendsList.addView(shopBtn("\u2190 \u041D\u0430\u0437\u0430\u0434", 0x22FFFFFF, TXT, v -> refreshFriends()));
                });
            }
        }).start();
    }

    void netSync() {
        if (netSyncBusy) return;
        netSyncBusy = true;
        new Thread(() -> {
            try {
                Net.registerSync(this);
                Net.pushClientState(prefs.coins(), versionName() + " (" + buildNumber() + ")");
                pullMyState();
                Net.execute("UPDATE players SET last_seen = ?, in_game = ?, x = ?, z = ?, wave = ?, hp = ?, session = ? WHERE id = ?",
                        System.currentTimeMillis(), game.running && !game.paused ? 1 : 0,
                        (double) game.px, (double) game.pz, game.wave, (double) game.hp,
                        game.mpSession == null ? "" : game.mpSession, Net.myId);
                if (game.mpSession != null && !game.mpSession.isEmpty()) {
                    final org.json.JSONArray rows = Net.query(
                            "SELECT id, nickname, avatar_color, x, z, wave FROM players WHERE session = ? AND id != ? AND last_seen > ? AND nickname NOT IN ('\u0421\u0430\u043C\u0441\u0430','\u0441\u0430\u043C\u0441\u0430','\u0422\u0435\u0441\u0442','\u0442\u0435\u0441\u0442','Test','test','Samsa','samsa')",
                            game.mpSession, Net.myId, System.currentTimeMillis() - 30000);
                    java.util.List<Game.Ally> list = new java.util.ArrayList<>();
                    for (int i = 0; i < rows.length(); i++) {
                        org.json.JSONObject o = rows.getJSONObject(i);
                        Game.Ally al = new Game.Ally();
                        al.name = o.optString("nickname", "");
                        if (fakeNick(al.name)) continue;
                        try {
                            al.x = Float.parseFloat(o.optString("x", "0"));
                            al.z = Float.parseFloat(o.optString("z", "0"));
                            al.wave = Integer.parseInt(o.optString("wave", "0"));
                            al.color = Integer.parseInt(o.optString("avatar_color", "0"));
                        } catch (Exception ignored) {}
            netSyncBusy = false;
                        list.add(al);
                    }
                    game.allies = list;
                    if ((mpTick & 7) == 0) {
                        org.json.JSONArray gifts = Net.query(
                                "SELECT id, kind FROM gifts WHERE to_id = ? AND claimed = 0", Net.myId);
                        for (int i = 0; i < gifts.length(); i++) {
                            org.json.JSONObject g = gifts.getJSONObject(i);
                            Net.execute("UPDATE gifts SET claimed = 1 WHERE id = ?", Long.parseLong(g.getString("id")));
                            final String kind = g.optString("kind", "подарок");
                            if (kind.startsWith("coins:")) {
                                final int gcn = Integer.parseInt(kind.substring(6));
                                prefs.setCoins(prefs.coins() + gcn);
                                runOnUiThread(() -> {
                                    toast("\u041F\u043E\u0434\u0430\u0440\u043E\u043A! +" + gcn + " Самса");
                                    refreshCoinsLabels();
                                });
                            } else {
                                game.hp = Math.min(game.hpMax, game.hp + 25);
                                runOnUiThread(() -> toast("Подарок! " + kind + "  \u00B7  +25 HP"));
                            }
                        }
                    }
                    final java.util.List<Game.Ally> alSnap = game.allies;
                    final String chipTxt = alSnap.isEmpty()
                            ? ("\u2666 " + game.mpPartnerName)
                            : ("\u2666 " + alSnap.get(0).name + " \u00B7 волна " + alSnap.get(0).wave);
                    final long fpid = chatPartnerId;
                    final String fpn = chatPartnerName;
                    runOnUiThread(() -> {
                        if (mpChip != null) {
                            mpChip.setText(chipTxt);
                            mpChip.setVisibility(View.VISIBLE);
                            mpChip.setOnClickListener(v -> {
                                audio.play("click");
                                game.paused = true;
                                openChat(fpid, fpn);
                            });
                        }
                    });
                }
            } catch (Exception ignored) {}
        }).start();
    }

    void startGame() {
        game.diffMult = prefs.diff() == 0 ? 1.28f : prefs.diff() == 2 ? 0.76f : 1f;
        game.diffHpMult = prefs.diff() == 0 ? 0.75f : prefs.diff() == 2 ? 1.5f : 1f;
        game.diffCoinMult = prefs.diff() == 0 ? 0.5f : prefs.diff() == 2 ? 1.25f : 1f;
        game.hatId = menuHat;
        game.sskin = prefs.sskin();
        JoystickView.sensMul = prefs.joySens() / 100f;
        startGame(game.mapId);
    }

    void startGame(int mapId) {
        if (menuMode == 3 && !campaignSkip) {
            showCampaignDialog(mapId);
            return;
        }
        campaignSkip = false;
        game.gameMode = menuMode;
        game.classId = menuClass;
        game.chapter = menuChapter;
        Game.autoFire = prefs.autoFire();
        Game.aimAssist = prefs.aimAssist();
        game.weapon = prefs.weapon();
        game.wskin = prefs.wskin();
        game.start(mapId);
        applyThemeAndGlow();
        hudWeapon.setText(weaponTitle() + " · " + skinTitle());
        showOnly(scrHud);
        audio.music("battle");
        Telemetry.onGameStart(this, game);
        if (game.gameMode == 2) showBanner("Забег · " + Game.CLASS_NAMES[game.classId] + " · " + Game.runModName(game.runMod));
        else if (game.gameMode == 3) showBanner("Глава " + game.chapter + (game.chapter == 1 ? " · Крошки бунта" : " · Сырный дворец"));
        else showBanner(Game.CLASS_NAMES[game.classId] + " · Волна 1");
    }

    String weaponTitle() {
        for (String[] w : Game.WEAPONS) if (w[0].equals(game.weapon)) return w[1];
        return "";
    }

    String skinTitle() {
        for (String[] s : Game.WSKINS) if (s[0].equals(game.wskin)) return s[1];
        return "";
    }

    // ===== АДМИН v2: голосования =====
    void adminPollsDialog() {
        toast("Загружаю опросы…");
        new Thread(() -> {
            try {
                final org.json.JSONArray rows = Net.listPollsAll();
                runOnUiThread(() -> {
                    LinearLayout body = dialogBody("  Голосования", "Создание, включение, сброс");
                    body.addView(menuBtn("  Новый опрос", GOLD, 0xFF1B1226, v -> {
                        audio.play("click");
                        adminPollCreateDialog();
                    }));
                    for (int i = 0; i < rows.length(); i++) {
                        try {
                            final org.json.JSONObject o = rows.getJSONObject(i);
                            final long pid = Long.parseLong(o.optString("id", "0"));
                            final boolean act = !o.optString("active", "1").equals("0");
                            body.addView(tx((act ? "\u25CF " : "\u25CB ") + o.optString("question", "?")
                                    + "   [" + o.optString("counts", "") + "]", 11.5f, act ? TXT : SUB, false));
                            LinearLayout row = new LinearLayout(this);
                            row.setOrientation(LinearLayout.HORIZONTAL);
                            row.addView(menuBtnSm(act ? "Выключить" : "Включить", 0x22FFFFFF, TXT, v2 -> {
                                audio.play("click");
                                new Thread(() -> {
                                    try {
                                        Net.execute("UPDATE votes SET active = ? WHERE id = ?", act ? 0 : 1, pid);
                                        Net.adminLog("poll toggle " + pid);
                                    } catch (Exception ignored) {}
                                }).start();
                                toast("Готово");
                            }));
                            row.addView(menuBtnSm("Сброс голосов", 0x22FFFFFF, TXT, v2 -> {
                                audio.play("click");
                                new Thread(() -> {
                                    try {
                                        Net.execute("UPDATE votes SET counts = '0|0|0|0' WHERE id = ?", pid);
                                        Net.adminLog("poll reset " + pid);
                                    } catch (Exception ignored) {}
                                }).start();
                                toast("Голоса сброшены");
                            }));
                            body.addView(row);
                        } catch (Exception ignored) {}
                    }
                    showDlgFrom(body);
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Ошибка загрузки"));
            }
        }).start();
    }

    void adminPollCreateDialog() {
        LinearLayout body = dialogBody("  Новый опрос", "Вопрос и три варианта ответа");
        final EditText q = new EditText(this);
        q.setHint("вопрос…");
        q.setTextColor(TXT);
        q.setSingleLine(true);
        q.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        body.addView(q);
        final EditText o1 = new EditText(this); o1.setHint("вариант 1"); o1.setTextColor(TXT); o1.setSingleLine(true); o1.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        final EditText o2 = new EditText(this); o2.setHint("вариант 2"); o2.setTextColor(TXT); o2.setSingleLine(true); o2.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        final EditText o3 = new EditText(this); o3.setHint("вариант 3"); o3.setTextColor(TXT); o3.setSingleLine(true); o3.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        body.addView(o1); body.addView(o2); body.addView(o3);
        body.addView(menuBtn("  Создать опрос", GOLD, 0xFF1B1226, v -> {
            audio.play("click");
            final String qq = q.getText().toString().trim();
            final String os = o1.getText().toString().trim() + "|" + o2.getText().toString().trim() + "|" + o3.getText().toString().trim();
            if (qq.isEmpty()) { toast("Нужен вопрос"); return; }
            new Thread(() -> {
                try {
                    Net.execute("INSERT INTO votes (question, options, counts, active) VALUES (?, ?, '0|0|0', 1)", qq, os);
                    Net.adminLog("poll create: " + qq);
                } catch (Exception ignored) {}
            }).start();
            toast("Опрос создан");
        }));
        showDlgFrom(body);
    }

    // ===== АДМИН v2: ивенты и экономика =====
    void adminEventsDialog() {
        LinearLayout body = dialogBody("  Ивенты и экономика", "Игра читает события при входе в меню");
        body.addView(menuBtn("  Монеты ×1.5", 0x22FFFFFF, TXT, v -> setCoinEvent("1.5")));
        body.addView(menuBtn("  Монеты ×2", 0x22FFFFFF, TXT, v -> setCoinEvent("2")));
        body.addView(menuBtn("  Монеты ×3", 0x22FFFFFF, TXT, v -> setCoinEvent("3")));
        body.addView(menuBtn("\u2716 Выключить множитель монет", 0x22FFFFFF, TXT, v -> setCoinEvent("1")));
        body.addView(menuBtn("  Хаос-уикенд (все забеги с мутатором «Хаос»)", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            toggleOp("chaos");
        }));
        body.addView(menuBtn("  Техработы (предупреждение в меню)", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            toggleOp("maintenance");
        }));
        body.addView(menuBtn("  Текст ивент-карточки в меню", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            eventTextDialog();
        }));
        showDlgFrom(body);
    }

    void setCoinEvent(final String v) {
        audio.play("click");
        new Thread(() -> {
            try { Net.setOp("coin_mult", v); Net.adminLog("coin_mult=" + v); } catch (Exception ignored) {}
        }).start();
        try { Game.eventCoinMult = Math.max(1f, Float.parseFloat(v)); } catch (Exception ignored) {}
        toast("Монеты ×" + v);
    }

    void toggleOp(final String key) {
        new Thread(() -> {
            try {
                String nv = "1".equals(Net.getOp(key)) ? "0" : "1";
                Net.setOp(key, nv);
                Net.adminLog(key + "=" + nv);
            } catch (Exception ignored) {}
        }).start();
        if ("chaos".equals(key)) Game.eventChaos = !Game.eventChaos;
        toast("Переключено");
    }

    void eventTextDialog() {
        LinearLayout body = dialogBody("  Текст ивент-карточки", "Показывается в главном меню");
        final EditText t1 = new EditText(this);
        t1.setHint("основной текст…");
        t1.setTextColor(TXT);
        t1.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        body.addView(t1);
        body.addView(menuBtn("  Сохранить", GOLD, 0xFF1B1226, v -> {
            audio.play("click");
            final String txt = t1.getText().toString().trim();
            new Thread(() -> {
                try { Net.setOp("event_text", txt); Net.adminLog("event_text set"); } catch (Exception ignored) {}
            }).start();
            if (eventTxt != null && !txt.isEmpty()) eventTxt.setText(txt);
            toast("Текст меню обновлён");
        }));
        showDlgFrom(body);
    }

    // ===== АДМИН v2: релизы и каналы =====
    void adminReleasesDialog() {
        toast("Загружаю релизы…");
        new Thread(() -> {
            try {
                final org.json.JSONArray rows = Net.query(
                        "SELECT id, version, build, channel FROM releases ORDER BY id DESC LIMIT 12");
                runOnUiThread(() -> {
                    LinearLayout body = dialogBody("  Релизы и каналы", "pilot \u2192 tester \u2192 stable \u2192 revoked");
                    for (int i = 0; i < rows.length(); i++) {
                        try {
                            final org.json.JSONObject o = rows.getJSONObject(i);
                            final long rid = Long.parseLong(o.optString("id", "0"));
                            final String ver = o.optString("version", "?");
                            final String ch = o.optString("channel", "pilot");
                            body.addView(tx(ver + " · build " + o.optString("build", "?") + "  —  " + ch,
                                    12f, "stable".equals(ch) ? GREEN : "revoked".equals(ch) ? 0xFFFF6B7A : TXT, true));
                            LinearLayout row = new LinearLayout(this);
                            row.setOrientation(LinearLayout.HORIZONTAL);
                            row.addView(menuBtnSm("→ tester", 0x22FFFFFF, TXT, v2 -> promote(rid, "tester")));
                            row.addView(menuBtnSm("→ stable", 0x22FFFFFF, TXT, v2 -> promote(rid, "stable")));
                            row.addView(menuBtnSm("→ отозвать", 0x22FFFFFF, TXT, v2 -> promote(rid, "revoked")));
                            body.addView(row);
                        } catch (Exception ignored) {}
                    }
                    showDlgFrom(body);
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Ошибка загрузки"));
            }
        }).start();
    }

    void promote(final long rid, final String channel) {
        audio.play("click");
        new Thread(() -> {
            try {
                Net.promoteRelease(rid, channel);
                Net.adminLog("release " + rid + " -> " + channel);
            } catch (Exception ignored) {}
        }).start();
        toast("Канал: " + channel);
    }

    // ===== АДМИН v2: аналитика =====
    void adminAnalyticsDialog() {
        toast("Считаю…");
        new Thread(() -> {
            try {
                StringBuilder sb = new StringBuilder();
                org.json.JSONArray a = Net.query("SELECT COUNT(*) c FROM players");
                sb.append("Игроков всего: ").append(a.getJSONObject(0).optString("c", "0")).append("\n");
                a = Net.query("SELECT COUNT(*) c FROM players WHERE in_game = 1");
                sb.append("Сейчас в игре: ").append(a.getJSONObject(0).optString("c", "0")).append("\n");
                a = Net.query("SELECT COUNT(*) c FROM feedback");
                sb.append("Фидбеков: ").append(a.getJSONObject(0).optString("c", "0"));
                a = Net.query("SELECT COUNT(*) c FROM feedback WHERE status = 'new'");
                sb.append("  (новых: ").append(a.getJSONObject(0).optString("c", "0")).append(")\n");
                a = Net.query("SELECT COUNT(*) c FROM purchases");
                sb.append("Заявок на С-коины: ").append(a.getJSONObject(0).optString("c", "0")).append("\n\n");
                sb.append("Версии игроков:\n");
                org.json.JSONArray vs = Net.query("SELECT app_version v, COUNT(*) c FROM players GROUP BY app_version ORDER BY c DESC LIMIT 8");
                for (int i = 0; i < vs.length(); i++) {
                    sb.append("  ").append(vs.getJSONObject(i).optString("v", "—")).append(": ")
                      .append(vs.getJSONObject(i).optString("c", "0")).append("\n");
                }
                final String out = sb.toString();
                runOnUiThread(() -> {
                    LinearLayout body = dialogBody("  Аналитика", "Живая сводка");
                    body.addView(tx(out, 12.5f, TXT, false));
                    showDlgFrom(body);
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Ошибка"));
            }
        }).start();
    }

    // ===== АДМИН v2: поиск игрока =====
    void adminSearchDialog() {
        LinearLayout body = dialogBody("  Поиск игрока", "По нику (или части ника)");
        final EditText q = new EditText(this);
        q.setHint("ник…");
        q.setTextColor(TXT);
        q.setSingleLine(true);
        q.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        body.addView(q);
        final LinearLayout res = new LinearLayout(this);
        res.setOrientation(LinearLayout.VERTICAL);
        body.addView(res);
        body.addView(menuBtn("  Найти", GOLD, 0xFF1B1226, v -> {
            audio.play("click");
            final String qq = q.getText().toString().trim().toLowerCase();
            new Thread(() -> {
                try {
                    final org.json.JSONArray rows = Net.listPlayersAdmin();
                    runOnUiThread(() -> {
                        res.removeAllViews();
                        int shown = 0;
                        for (int i = 0; i < rows.length() && shown < 12; i++) {
                            try {
                                final org.json.JSONObject o = rows.getJSONObject(i);
                                String n = o.optString("nickname", "");
                                if (qq.isEmpty() || n.toLowerCase().contains(qq)) {
                                    shown++;
                                    res.addView(menuBtn(n + "  ·  " + o.optString("coins", "0") + " Самса", 0x22FFFFFF, TXT, v2 -> {
                                        audio.play("click");
                                        adminPlayerDialog(o);
                                    }));
                                }
                            } catch (Exception ignored) {}
                        }
                        if (shown == 0) res.addView(tx("Никого не найдено", 12f, SUB, false));
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> toast("Ошибка"));
                }
            }).start();
        }));
        showDlgFrom(body);
    }

    // ===== АДМИН v2: журнал действий =====
    void adminLogDialog() {
        new Thread(() -> {
            try {
                final org.json.JSONArray rows = Net.query(
                        "SELECT ts, who, action FROM admin_log ORDER BY id DESC LIMIT 40");
                runOnUiThread(() -> {
                    LinearLayout body = dialogBody("  Журнал действий", "Последние 40 операций");
                    if (rows.length() == 0) body.addView(tx("Пока пусто", 12f, SUB, false));
                    for (int i = 0; i < rows.length(); i++) {
                        try {
                            org.json.JSONObject o = rows.getJSONObject(i);
                            body.addView(tx(o.optString("who", "?") + " → " + o.optString("action", ""),
                                    11f, SUB, false));
                        } catch (Exception ignored) {}
                    }
                    showDlgFrom(body);
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Ошибка"));
            }
        }).start();
    }

    // ===== КОНТРОЛЬ 3000: SQL-консоль =====
    void adminSqlDialog() {
        LinearLayout body = dialogBody("⚡ SQL-консоль", "ПОЛНЫЙ контроль базы. Осторожно!");
        final EditText sql = new EditText(this);
        sql.setHint("SELECT * FROM players LIMIT 20…");
        sql.setTextColor(TXT);
        sql.setHintTextColor(0x55FFFFFF);
        sql.setTextSize(12);
        sql.setMinLines(3);
        sql.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        body.addView(sql);
        final TextView out = tx("Результат появится здесь", 11f, SUB, false);
        body.addView(out);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(menuBtnSm("SELECT", 0x2A6FB7FF, 0xFF9FC4FF, v -> {
            audio.play("click");
            final String q = sql.getText().toString().trim();
            if (q.isEmpty()) return;
            new Thread(() -> {
                try {
                    org.json.JSONArray rows = Net.query(q);
                    StringBuilder sb = new StringBuilder();
                    int max = Math.min(rows.length(), 20);
                    for (int i = 0; i < max; i++) sb.append(rows.getJSONObject(i).toString()).append("\n");
                    if (rows.length() == 0) sb.append("(пусто)");
                    else sb.append("… строк: ").append(rows.length());
                    final String o = sb.toString();
                    runOnUiThread(() -> out.setText(o));
                } catch (Exception e) {
                    runOnUiThread(() -> out.setText("Ошибка: " + e.getMessage()));
                }
            }).start();
        }));
        row.addView(menuBtnSm("ИЗМЕНИТЬ", 0x33FF6B7A, 0xFFFF8C8C, v -> {
            audio.play("click");
            final String q = sql.getText().toString().trim();
            if (q.isEmpty()) return;
            LinearLayout cf = dialogBody("⚠ Подтверждение", "Выполнить изменение в БД?");
            cf.addView(tx(q, 11f, SUB, false));
            cf.addView(menuBtn("  ДА, ВЫПОЛНИТЬ", 0x33FF6B7A, 0xFFFF8C8C, v2 -> {
                audio.play("click");
                new Thread(() -> {
                    try {
                        long r = Net.execute(q);
                        Net.adminLog("SQL: " + (q.length() > 60 ? q.substring(0, 60) + "…" : q));
                        runOnUiThread(() -> out.setText("Готово, строк затронуто: " + r));
                    } catch (Exception e) {
                        runOnUiThread(() -> out.setText("Ошибка: " + e.getMessage()));
                    }
                }).start();
            }));
            showDlgFrom(cf);
        }));
        body.addView(row);
        showDlgFrom(body);
    }

    // ===== КОНТРОЛЬ 3000: промо-коды =====
    void adminPromoDialog() {
        toast("Загружаю промо-коды…");
        new Thread(() -> {
            try {
                final org.json.JSONArray rows = Net.listPromos();
                runOnUiThread(() -> {
                    LinearLayout body = dialogBody("✨ Промо-коды", "Игроки вводят их в Настройках");
                    body.addView(menuBtn("  Новый промо-код", GOLD, 0xFF1B1226, v -> {
                        audio.play("click");
                        adminPromoCreateDialog();
                    }));
                    for (int i = 0; i < rows.length(); i++) {
                        try {
                            final org.json.JSONObject o = rows.getJSONObject(i);
                            final long pid = Long.parseLong(o.optString("id", "0"));
                            body.addView(tx(o.optString("code", "?") + "  ·  +" + o.optString("coins", "0")
                                    + " Самса  ·  " + o.optString("used", "0") + "/" + o.optString("uses", "1"), 12f, TXT, false));
                            body.addView(menuBtnSm("Удалить", 0x22FF6B7A, 0xFFFF8C8C, v2 -> {
                                audio.play("click");
                                new Thread(() -> {
                                    try {
                                        Net.execute("DELETE FROM promo WHERE id = ?", pid);
                                        Net.adminLog("promo delete " + pid);
                                    } catch (Exception ignored) {}
                                }).start();
                                toast("Удалён");
                            }));
                        } catch (Exception ignored) {}
                    }
                    showDlgFrom(body);
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Ошибка"));
            }
        }).start();
    }

    void adminPromoCreateDialog() {
        LinearLayout body = dialogBody("✨ Новый промо-код", "Код, награда и число использований");
        final EditText code = new EditText(this);
        code.setHint("код (например SAMSA2026)");
        code.setTextColor(TXT);
        code.setSingleLine(true);
        code.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        final EditText coins = new EditText(this);
        coins.setHint("монет (например 500)");
        coins.setTextColor(TXT);
        coins.setSingleLine(true);
        coins.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        coins.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        final EditText uses = new EditText(this);
        uses.setHint("число использований (например 100)");
        uses.setTextColor(TXT);
        uses.setSingleLine(true);
        uses.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        uses.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        body.addView(code); body.addView(coins); body.addView(uses);
        body.addView(menuBtn("  Создать", GOLD, 0xFF1B1226, v -> {
            audio.play("click");
            final String c = code.getText().toString().trim().toUpperCase();
            final String cn = coins.getText().toString().trim();
            final String us = uses.getText().toString().trim();
            if (c.isEmpty() || cn.isEmpty()) { toast("Заполни код и монеты"); return; }
            new Thread(() -> {
                try {
                    Net.ensurePromo();
                    Net.execute("INSERT INTO promo (code, coins, uses, used) VALUES (?, ?, ?, 0)",
                            c, Integer.parseInt(cn), us.isEmpty() ? 100 : Integer.parseInt(us));
                    Net.adminLog("promo create " + c);
                } catch (Exception ignored) {}
            }).start();
            toast("Промо-код создан: " + c);
        }));
        showDlgFrom(body);
    }

    void promoRedeemDialog() {
        LinearLayout body = dialogBody("✨ Промо-код", "Введи код и получи награду");
        final EditText code = new EditText(this);
        code.setHint("код…");
        code.setTextColor(TXT);
        code.setSingleLine(true);
        code.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        body.addView(code);
        body.addView(menuBtn("  Активировать", GOLD, 0xFF1B1226, v -> {
            audio.play("click");
            final String c = code.getText().toString().trim().toUpperCase();
            if (c.isEmpty()) return;
            new Thread(() -> {
                try {
                    final String res = Net.redeemPromo(c);
                    runOnUiThread(() -> {
                        if (res.startsWith("ok:")) {
                            audio.play("level");
                            toast("  Промо-код активирован: +" + res.substring(3) + " Самса!");
                            refreshCoinsLabels();
                        } else {
                            audio.play("hurt");
                            toast(res.substring(4));
                        }
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> toast("Нет соединения"));
                }
            }).start();
        }));
        showDlgFrom(body);
    }

    // ===== КОНТРОЛЬ 3000: масс-подарок =====
    void adminMassGiftDialog() {
        LinearLayout body = dialogBody("⭐ Масс-подарок", "Каждому игроку добавится монет");
        final EditText amt = new EditText(this);
        amt.setHint("сколько монет (например 500)");
        amt.setTextColor(TXT);
        amt.setSingleLine(true);
        amt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        amt.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        body.addView(amt);
        body.addView(menuBtn("  ВСЕМ игрокам!", GOLD, 0xFF1B1226, v -> {
            audio.play("click");
            final String a = amt.getText().toString().trim();
            if (a.isEmpty()) return;
            LinearLayout cf = dialogBody("⚠ Подтверждение", "Начислить +" + a + " Самса ВСЕМ игрокам?");
            cf.addView(menuBtn("  ДА, ВСЕМ", GOLD, 0xFF1B1226, v2 -> {
                audio.play("click");
                new Thread(() -> {
                    try {
                        Net.execute("UPDATE players SET coins = CAST(coins AS INTEGER) + ?", Integer.parseInt(a));
                        Net.adminLog("mass gift +" + a);
                    } catch (Exception ignored) {}
                }).start();
                toast("  Подарок отправлен всем!");
            }));
            showDlgFrom(cf);
        }));
        showDlgFrom(body);
    }

    // ===== КОНТРОЛЬ 3000: чат-лог =====
    void adminChatLogDialog() {
        toast("Загружаю чат…");
        new Thread(() -> {
            try {
                final org.json.JSONArray rows = Net.query(
                        "SELECT m.id, m.text, p.nickname FROM messages m LEFT JOIN players p ON p.id = m.from_id ORDER BY m.id DESC LIMIT 30");
                runOnUiThread(() -> {
                    LinearLayout body = dialogBody("✉ Чат-лог", "Последние 30 сообщений игроков");
                    if (rows.length() == 0) body.addView(tx("Сообщений нет", 12f, SUB, false));
                    for (int i = 0; i < rows.length(); i++) {
                        try {
                            final org.json.JSONObject o = rows.getJSONObject(i);
                            final long mid = Long.parseLong(o.optString("id", "0"));
                            body.addView(tx(o.optString("nickname", "?") + ": " + o.optString("text", ""), 11.5f, TXT, false));
                            body.addView(menuBtnSm("Удалить сообщение", 0x22FF6B7A, 0xFFFF8C8C, v2 -> {
                                audio.play("click");
                                new Thread(() -> {
                                    try {
                                        Net.execute("DELETE FROM messages WHERE id = ?", mid);
                                        Net.adminLog("msg delete " + mid);
                                    } catch (Exception ignored) {}
                                }).start();
                                toast("Удалено");
                            }));
                        } catch (Exception ignored) {}
                    }
                    showDlgFrom(body);
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Ошибка"));
            }
        }).start();
    }

    // ===== КОНТРОЛЬ 3000: форс-обновление =====
    void adminForceUpdateDialog() {
        LinearLayout body = dialogBody("⛔ Форс-обновление", "Игроки со старой версией увидят требование обновиться");
        body.addView(tx("Текущая версия: " + versionName(), 12f, SUB, false));
        body.addView(menuBtn("⚠ Форс: обновись до " + versionName(), 0x33FF6B7A, 0xFFFF8C8C, v -> {
            audio.play("click");
            new Thread(() -> {
                try { Net.setOp("force_update", versionName()); Net.adminLog("force_update=" + versionName()); } catch (Exception ignored) {}
            }).start();
            toast("Форс-обновление включено");
        }));
        final EditText ver = new EditText(this);
        ver.setHint("другая версия (например 1.6.6.17.0)");
        ver.setTextColor(TXT);
        ver.setSingleLine(true);
        ver.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        body.addView(ver);
        body.addView(menuBtn("Форс до введённой версии", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            final String vv = ver.getText().toString().trim();
            if (vv.isEmpty()) return;
            new Thread(() -> {
                try { Net.setOp("force_update", vv); Net.adminLog("force_update=" + vv); } catch (Exception ignored) {}
            }).start();
            toast("Форс до " + vv);
        }));
        body.addView(menuBtn("✔ Снять форс-обновление", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            new Thread(() -> {
                try { Net.setOp("force_update", ""); Net.adminLog("force_update off"); } catch (Exception ignored) {}
            }).start();
            toast("Форс снят");
        }));
        showDlgFrom(body);
    }

    // ===== КОНТРОЛЬ 3000: топ игроков =====
    void adminTopDialog() {
        toast("Считаю…");
        new Thread(() -> {
            try {
                org.json.JSONArray byWaves = Net.query("SELECT nickname, waves, kills FROM players ORDER BY CAST(waves AS INTEGER) DESC LIMIT 5");
                org.json.JSONArray byKills = Net.query("SELECT nickname, waves, kills FROM players ORDER BY CAST(kills AS INTEGER) DESC LIMIT 5");
                StringBuilder sb = new StringBuilder();
                sb.append("  ПО ВОЛНАМ:\n");
                for (int i = 0; i < byWaves.length(); i++) {
                    org.json.JSONObject o = byWaves.getJSONObject(i);
                    sb.append(i + 1).append(". ").append(o.optString("nickname", "?"))
                      .append(" — волн: ").append(o.optString("waves", "0")).append("\n");
                }
                sb.append("\n  ПО УБИЙСТВАМ:\n");
                for (int i = 0; i < byKills.length(); i++) {
                    org.json.JSONObject o = byKills.getJSONObject(i);
                    sb.append(i + 1).append(". ").append(o.optString("nickname", "?"))
                      .append(" — убийств: ").append(o.optString("kills", "0")).append("\n");
                }
                final String out = sb.toString();
                runOnUiThread(() -> {
                    LinearLayout body = dialogBody("  Топ игроков", "Расширенная статистика");
                    body.addView(tx(out, 12.5f, TXT, false));
                    showDlgFrom(body);
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Ошибка"));
            }
        }).start();
    }

    // ===== КОНТРОЛЬ 3000: очистка =====
    void adminCleanupDialog() {
        LinearLayout body = dialogBody("♻ Очистка старых данных", "Удалит старые сообщения, рассылки и журнал (30+ дней)");
        body.addView(menuBtn("  ОЧИСТИТЬ", 0x33FF6B7A, 0xFFFF8C8C, v -> {
            audio.play("click");
            new Thread(() -> {
                try {
                    long lim = System.currentTimeMillis() - 30L * 24 * 3600 * 1000;
                    try { Net.execute("DELETE FROM messages WHERE ts < ?", lim); } catch (Exception ignored) {}
                    try { Net.execute("DELETE FROM broadcasts WHERE ts < ?", lim); } catch (Exception ignored) {}
                    try { Net.execute("DELETE FROM admin_log WHERE ts < ?", lim); } catch (Exception ignored) {}
                    Net.adminLog("cleanup 30d");
                } catch (Exception ignored) {}
            }).start();
            toast("Старые данные удалены");
        }));
        showDlgFrom(body);
    }

    void showDlgFrom(LinearLayout body) {
        final AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        blurify(d);
        showDlg(d);
    }

    // полный список изменений по версиям
    void changelogDialog() {
        LinearLayout body = dialogBody("  Что нового", "Полный список того, что мы сделали");
        boolean[] used = new boolean[CHANGES.length];
        for (int i = 0; i < CHANGES.length; i++) {
            if (used[i]) continue;
            String ver = CHANGES[i][0];
            TextView vh = tx(CHANGES[i][1], 12.5f, GOLD, true);
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            vlp.topMargin = dp(12);
            body.addView(vh, vlp);
            used[i] = true;
            for (int j = i + 1; j < CHANGES.length; j++) {
                if (used[j] || !CHANGES[j][0].equals(ver)) continue;
                used[j] = true;
                body.addView(tx("  \u2022  " + CHANGES[j][1], 11.5f, SUB, false));
            }
        }
        TextView close = tx("Закрыть", 12.5f, SUB, true);
        close.setGravity(Gravity.CENTER);
        close.setPadding(0, dp(14), 0, 0);
        body.addView(close);
        final AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        blurify(d);
        close.setOnClickListener(v -> { audio.play("click"); d.dismiss(); });
        showDlg(d);
    }

    // живые ивенты из ops: карточка в меню, множитель монет, хаос
    void fetchOps() {
        new Thread(() -> {
            try {
                String text = Net.getOp("event_text");
                String cm = Net.getOp("coin_mult");
                String ch = Net.getOp("chaos");
                String mt = Net.getOp("maintenance");
                String fu = Net.getOp("force_update");
                Game.eventCoinMult = cm.isEmpty() ? 1f : Math.max(1f, Float.parseFloat(cm));
                Game.eventChaos = "1".equals(ch);
                final String ftext = text;
                final String ffu = fu;
                runOnUiThread(() -> {
                    if (eventTxt != null && !ftext.isEmpty()) eventTxt.setText(ftext);
                    if ("1".equals(mt)) toast("  Техработы: возможны перебои");
                    if (!ffu.isEmpty() && versionName().compareTo(ffu) < 0) {
                        updatePill.setVisibility(View.VISIBLE);
                        updatePill.setText("⚠ Обновись до " + ffu + " обязательно!");
                    }
                });
            } catch (Exception ignored) {}
        }).start();
    }

    void showMenu() {
        fetchOps();
        startPerfGuard();
        maybeDailyReward();
        game.paused = true;
        game.running = false;
        game.firing = false;
        prefs.setSavedGame("");
        showOnly(scrMenu);
        audio.music("menu");
    }

    void showLevelUp(final List<Integer> offers) {
        game.paused = true;
        audio.play("level");
        levelCards.removeAllViews();
        for (final Integer id : offers) {
            LinearLayout card = card();
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(itemIcon(upgIcon(id)));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(36), dp(36));
            ilp.rightMargin = dp(11);
            card.addView(iv, ilp);
            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.addView(tx(Game.upgName(id), 13.5f, GOLD, true));
            TextView d = tx(Game.upgDesc(id), 11f, SUB, false);
            d.setPadding(0, dp(2), 0, 0);
            txt.addView(d);
            card.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(shopBtn("\u0412\u044B\u0431\u0440\u0430\u0442\u044C", ACCENT, 0xFF1B1226, v -> {
                audio.play("upgrade");
                game.applyUpgrade(id);
                showOnly(scrHud);
            }));
            levelCards.addView(card);
            card.setAlpha(0f);
            card.setTranslationY(dp(22));
            card.animate().alpha(1f).translationY(0f).setStartDelay((levelCards.getChildCount() - 1) * 80L).setDuration(161).start();
        }
        showOnly(scrLevel);
    }

    String upgIcon(int id) {
        switch (id) {
            case 28: return "potion";
            case 29: return "ball";
            case 30: return "fang";
            case 31: return "bolt";
            case 32: return "star";
            case 33: return "boot";
            case 0: return "sword";
            case 1: return "bolt";
            case 2: return "heart";
            case 3: return "potion";
            case 4: return "boot";
            case 5: return "star";
            case 6: return "gem";
            case 7: return "fang";
            case 8: return "spiral";
            case 9: return "bolt";
            case 10: return "shield";
            case 11: return "gem";
            case 12: return "ball";
            case 13: return "bolt";
            case 14: return "coin";
            case 15: return "book";
            case 16: return "phoenix";
            default: return "shield";
        }
    }

    void voteDialog() {
        toast("Загружаю голосование…");
        new Thread(() -> {
            try {
                final org.json.JSONArray polls = Net.listPolls();
                runOnUiThread(() -> {
                    if (polls == null || polls.length() == 0) {
                        toast("Сейчас нет активных голосований");
                        return;
                    }
                    try {
                        org.json.JSONObject p = polls.getJSONObject(0);
                        final long pid = Long.parseLong(p.optString("id", "0"));
                        final String q = p.optString("question", "Голосование");
                        final String[] opts = p.optString("options", "").split("\\|");
                        final String[] cnts = p.optString("counts", "").split("\\|");
                        LinearLayout body = dialogBody("  Голосование за фичи", q);
                        for (int i = 0; i < opts.length; i++) {
                            final int oi = i;
                            int votes = 0;
                            try { votes = Integer.parseInt(cnts[i].trim()); } catch (Exception ignored) {}
                            TextView ob = shopBtn("  " + opts[i] + "  ·  " + votes, 0x22FFFFFF, TXT, v -> {
                                audio.play("click");
                                castVote(pid, opts, cnts, oi);
                            });
                            LinearLayout.LayoutParams obp = new LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                            obp.topMargin = dp(8);
                            body.addView(ob, obp);
                        }
                        TextView skip = tx("Закрыть", 12, SUB, false);
                        skip.setPadding(0, dp(12), 0, 0);
                        body.addView(skip);
                        final AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
                        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
                        blurify(d);
                        skip.setOnClickListener(v -> { audio.play("click"); d.dismiss(); });
                        showDlg(d);
                    } catch (Exception e) {
                        toast("Ошибка голосования");
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Нет соединения"));
            }
        }).start();
    }

    void castVote(final long pid, final String[] opts, final String[] cnts, final int oi) {
        new Thread(() -> {
            try {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < cnts.length; i++) {
                    int v = 0;
                    try { v = Integer.parseInt(cnts[i].trim()); } catch (Exception ignored) {}
                    if (i == oi) v++;
                    if (i > 0) sb.append("|");
                    sb.append(v);
                }
                Net.voteOption(pid, sb.toString());
                runOnUiThread(() -> {
                    toast("Голос учтён — спасибо!");
                    voteDialog();
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Не удалось проголосовать"));
            }
        }).start();
    }

    void showCampaignDialog(final int mapId) {
        LinearLayout body = dialogBody("  Кампания вселенной «Самса»",
                "Книга первая. Две главы, два босса-хозяина, один дерзкий сюжет.");
        TextView c1 = shopBtn("  Глава 1 · Крошки бунта — Круассан-Тиран", 0x2AFFC24B, 0xFFFFC24B, v -> {
            audio.play("click");
            menuChapter = 1;
            campaignSkip = true;
            startGame(mapId);
        });
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p1.topMargin = dp(14);
        body.addView(c1, p1);
        body.addView(tx("«Где-то в тесте Круассан-Тиран поднял армию крошек и объявил бой всем, кто не любит слоёное. Ты — последняя самса на его пути.»", 11.5f, SUB, false));
        if (prefs.campaignCh() >= 2) {
            TextView c2 = shopBtn("  Глава 2 · Сырный дворец — Хачапури-Хозяин", 0x2AB48CFF, 0xFFB48CFF, v -> {
                audio.play("click");
                menuChapter = 2;
                campaignSkip = true;
                startGame(mapId);
            });
            LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p2.topMargin = dp(12);
            body.addView(c2, p2);
            body.addView(tx("«Хачапури-Хозяин правит дворцом из расплавленного сыра. Его аура лечит прислужников, а шутки ранят самолюбие.»", 11.5f, SUB, false));
        } else {
            body.addView(tx("Глава 2 откроется после победы над Круассаном.", 11.5f, SUB, false));
        }
        TextView cancel = tx("  Позже  ", 12.5f, SUB, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(pillTex(0x22FFFFFF, 0x33FFFFFF));
        cancel.setPadding(dp(14), dp(11), dp(14), dp(11));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(14);
        body.addView(cancel, clp);
        final AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        blurify(d);
        cancel.setOnClickListener(v -> { audio.play("click"); d.dismiss(); });
        showDlg(d);
    }

    void showCampaignWin() {
        final int ch = game.chapter;
        int earned = ch == 1 ? 300 : 600;
        prefs.setCoins(prefs.coins() + earned);
        game.runCoins = 0;
        refreshCoinsLabels();
        prefs.bestWave(game.wave);
        prefs.bestKills(game.kills);
        if (ch == 1 && prefs.campaignCh() < 2) prefs.setCampaignCh(2);
        String epilogue = ch == 1
                ? "Круассан пал! Крошки разбежались по щелям. Но запах топлёного масла ведёт дальше — к Сырному дворцу, где Хачапури-Хозяин ждёт с расплавленной свитой…"
                : "Сырный дворец пал! Хачапури растворился в собственном соусе. На этом первая книга приключений заканчивается — но вселенная «Самса» только просыпается. Продолжение следует!";
        LinearLayout body = dialogBody("  Глава " + ch + " пройдена!", epilogue);
        TextView reward = center("Награда: +" + earned + " Самса", 15, GOLD, true);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(12);
        body.addView(reward, rlp);
        TextView next = tx(ch == 1 ? "  К главе 2 →  " : "  В меню  ", 14, 0xFF1B1226, true);
        next.setGravity(Gravity.CENTER);
        next.setBackground(solidTex(GOLD, dp(16)));
        next.setPadding(dp(18), dp(12), dp(18), dp(12));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(16);
        body.addView(next, nlp);
        final AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        blurify(d);
        next.setOnClickListener(v -> {
            audio.play("level");
            d.dismiss();
            if (ch == 1) {
                menuChapter = 2;
                campaignSkip = true;
                startGame(game.mapId);
            } else {
                showMenu();
            }
        });
        showDlg(d);
        audio.play("level");
        audio.music("win");
    }

    void showVictory() {
        int earned = Math.round(game.runCoins * 1.5f);
        prefs.setCoins(prefs.coins() + earned);
        game.runCoins = 0;
        refreshCoinsLabels();
        prefs.bestWave(game.wave);
        prefs.bestKills(game.kills);
        if (deathTitle != null) deathTitle.setText("РАН ПРОЙДЕН!");
        deathStats.removeAllViews();
        deathStats.addView(center("Модификатор: " + Game.runModName(game.runMod), 12.5f, SUB, false));
        deathStats.addView(center("Убито самс: " + game.kills, 14, TXT, false));
        deathStats.addView(center("Монет заработано: " + earned + " (бонус x1.5)", 14, GOLD, false));
        showOnly(scrDeath);
        audio.play("level");
        audio.music("win");
    }

    void showDeath() {
        if (deathTitle != null) deathTitle.setText("САМСЫ ПОБЕДИЛИ");
        int earned = game.runCoins;
        prefs.setCoins(prefs.coins() + earned);
        game.runCoins = 0;
        refreshCoinsLabels();
        prefs.bestWave(game.wave);
        prefs.bestKills(game.kills);
        deathStats.removeAllViews();
        deathStats.addView(center("Волна: " + game.wave, 16, TXT, true));
        deathStats.addView(center("Убито самс: " + game.kills, 14, SUB, false));
        deathStats.addView(center("Монет заработано: " + earned, 14, GOLD, false));
        showOnly(scrDeath);
        audio.play("death");
        audio.music("menu");
    }

    void showBanner(final String text) {
        waveBanner.setText(text);
        waveBanner.setAlpha(0f);
        waveBanner.setTranslationY(dp(18));
        waveBanner.setRotationX(85);
        waveBanner.animate().alpha(1f).translationY(0f).rotationX(0f).setDuration(210).withEndAction(() ->
                waveBanner.animate().alpha(0f).rotationX(-60f).setStartDelay(700).setDuration(198).start()).start();
    }

    final Runnable hudTick = new Runnable() {
        @Override
        public void run() {
            if (scrHud.getVisibility() == View.VISIBLE) {
                if (game.gameMode == 2) {
                    hudWave.setText(game.waveActive
                            ? "Забег · волна " + game.wave + "/" + Game.RUN_WAVES + " · врагов: " + Math.max(0, game.waveQuota - game.spawned + game.samsas.size())
                            : (game.runWon ? "Ран пройден!" : "Перерыв · " + Math.max(0, (int) Math.ceil(game.breakLen() - game.waveT)) + " с"));
                } else
                    hudWave.setText(game.waveActive
                            ? "Волна " + game.wave + " · врагов: " + Math.max(0, game.waveQuota - game.spawned + game.samsas.size())
                            : "Перерыв · " + Math.max(0, (int) Math.ceil(game.breakLen() - game.waveT)) + " с");
                if (merchantBtn != null) {
                    boolean showM = game.merchant != null && game.running && !game.paused && !game.dead;
                    merchantBtn.setVisibility(showM ? View.VISIBLE : View.GONE);
                }
                Game.Merchant mmA = game.merchant;
                if (mmA != null && game.running && !game.dead) {
                    float mdx = game.px - mmA.x, mdz = game.pz - mmA.z;
                    boolean near = (mdx * mdx + mdz * mdz) < 24f;
                    if (near && !merchNear && !game.paused) showMerchant();
                    merchNear = near;
                } else if (mmA == null) {
                    merchNear = false;
                }
                hudXp.setText("Ур. " + game.level);
                hudLevel.setText((int) game.xp + "/" + (int) game.xpNeed);
                String cs2 = "\u2666 " + game.runCoins;
                if (!cs2.equals(hudCoins.getText().toString())) {
                    hudCoins.setText(cs2);
                    hudCoins.setScaleX(1.22f);
                    hudCoins.setScaleY(1.22f);
                    hudCoins.animate().scaleX(1f).scaleY(1f).setDuration(111).start();
                }
                hudHp.setText(Math.round(game.hp) + "/" + Math.round(game.hpMax) + (showFps ? "  \u00B7  " + Math.round(fpsAvg) + " fps" : ""));
                if (lastHpShown > 0 && game.hp < lastHpShown && damageVignette != null
                        && System.currentTimeMillis() - lastVigilAt > 420) {
                    lastVigilAt = System.currentTimeMillis();
                    damageVignette.setAlpha(0.6f);
                    damageVignette.animate().alpha(0f).setDuration(235).start();
                }
                if (game.hp < lastHpShown && lastHpShown > 0) {
                    hpFill.setAlpha(0.45f);
                    hpFill.animate().alpha(1f).setDuration(105).start();
                }
                lastHpShown = game.hp;
                float hpFrac = game.hpMax > 0 ? game.hp / game.hpMax : 0;
                int hpState = hpFrac > 0.55f ? 2 : hpFrac > 0.25f ? 1 : 0;
                if (hpState != lastHpState) {
                    lastHpState = hpState;
                    android.graphics.drawable.GradientDrawable bg =
                            (android.graphics.drawable.GradientDrawable) hpFill.getBackground();
                    if (hpState == 2) bg.setColors(new int[]{0xFF7BE88A, 0xFF22C55E});
                    else if (hpState == 1) bg.setColors(new int[]{0xFFF3C449, 0xFFEF7A2B});
                    else bg.setColors(new int[]{0xFFFF6B7A, 0xFFFF2D46});
                }
                float xpFrac = game.xpNeed > 0 ? (float) game.xp / game.xpNeed : 0;
                hpFill.setScaleX(hpFill.getScaleX() + (Math.max(0.013f, hpFrac) - hpFill.getScaleX()) * 0.4f);
                xpFill.setScaleX(xpFill.getScaleX() + (Math.max(0.018f, xpFrac) - xpFill.getScaleX()) * 0.4f);
            }
            if (myRole == 2 && adminBuffs && game.running && !game.paused) {
                game.hp = Math.min(game.hpMax, game.hp + 0.35f);
            }
            if ((mpTick++ % 16) == 0) netSync();
            try { Telemetry.tick(MainActivity.this, game); } catch (Throwable ignored) {}
            // === телеметрия FPS + авто-оптимизация ===
            try {
                if (lastFpsTs == 0) { lastFpsTs = System.currentTimeMillis(); lastFrames = gameView.renderer.frameCount; }
                if ((mpTick % 42) == 13) {
                    long nowT = System.currentTimeMillis();
                    int fr = gameView.renderer.frameCount;
                    float el = (nowT - lastFpsTs) / 1000f;
                    if (el > 1f) {
                        float fps = (fr - lastFrames) / el;
                        fpsAvg = fpsAvg * 0.6f + fps * 0.4f;
                        lastFpsTs = nowT;
                        lastFrames = fr;
                        long qNow = System.currentTimeMillis();
                        if (qNow - Telemetry.lastQAdjTs > 5000) {
                            int thermalQ = Telemetry.thermalStatus();
                            Runtime rtQ = Runtime.getRuntime();
                            long usedQ = (rtQ.totalMemory() - rtQ.freeMemory()) / (1024 * 1024);
                            long maxQ = rtQ.maxMemory() / (1024 * 1024);
                            int capQ = game != null ? game.qualityCap : (demoGame != null ? demoGame.qualityCap : 0);
                            int newQ = capQ;
                            String reasonQ = null;
                            if (thermalQ >= 3 && capQ > 300) { newQ = Math.max(220, capQ - 160); reasonQ = "thermal"; }
                            else if (usedQ > maxQ * 4 / 5 && capQ > 300) { newQ = Math.max(220, capQ - 140); reasonQ = "memory"; }
                            else if (fpsAvg < 34f) { newQ = Math.max(220, capQ - 120); reasonQ = "fps_low"; }
                            else if (fpsAvg < 42f) { newQ = Math.max(220, capQ - 80); reasonQ = "fps_soft"; }
                            else if (fpsAvg > 56f && thermalQ < 2 && usedQ < maxQ * 3 / 4) { newQ = Math.min(1400, capQ + 55); reasonQ = "fps_high"; }
                            if (reasonQ != null && newQ != capQ) {
                                Telemetry.lastQAdjTs = qNow;
                                if (game != null) game.qualityCap = newQ;
                                if (demoGame != null) demoGame.qualityCap = newQ;
                                try {
                                    org.json.JSONObject qm = new org.json.JSONObject();
                                    qm.put("reason", reasonQ);
                                    qm.put("from", capQ);
                                    qm.put("to", newQ);
                                    qm.put("fps", fpsAvg);
                                    qm.put("thermal", thermalQ);
                                    qm.put("mem", usedQ);
                                    Telemetry.event("quality", qm);
                                } catch (Throwable ignored) {}
                            }
                        }
                    }
                }
                if ((mpTick % 500) == 77) {
                    final float fpsU = fpsAvg;
                    final long memU = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024 * 1024);
                    final int qU = game != null ? game.qualityCap : 0;
                    new Thread(() -> {
                        try {
                            Net.execute("INSERT INTO telemetry (ts, version, device, fps, mem_mb, quality) VALUES (" + System.currentTimeMillis() + ", '" + versionName() + "', '" + android.os.Build.MODEL.replace("'", "") + "', " + String.format(java.util.Locale.US, "%.1f", fpsU) + ", " + memU + ", " + qU + ")");
                        } catch (Exception ignored) {}
                    }).start();
                }
                // === админ-конфиг (баннер/спавн) ===
                if ((mpTick % 500) == 221) {
                    new Thread(() -> {
                        try {
                            org.json.JSONArray rows2 = Net.query("SELECT keyy, value FROM config");
                            if (rows2 != null) {
                                for (int i2 = 0; i2 < rows2.length(); i2++) {
                                    org.json.JSONObject o2 = rows2.getJSONObject(i2);
                                    String k2 = o2.optString("keyy", "");
                                    String v2 = o2.optString("value", "");
                                    if (k2.equals("spawn_mult")) {
                                        final float m2 = Float.parseFloat(v2);
                                        prefs.setCfgSpawnMult(m2);
                                        runOnUiThread(() -> {
                                            if (game != null) game.spawnMult = m2;
                                            if (demoGame != null) demoGame.spawnMult = m2;
                                        });
                                    } else if (k2.equals("banner")) {
                                        final String b3 = v2;
                                        if (!b3.equals(prefs.cfgBanner())) {
                                            prefs.setCfgBanner(b3);
                                            runOnUiThread(() -> {
                                                if (!b3.isEmpty() && !b3.equals("-")) showBanner(b3);
                                            });
                                        }
                                    }
                                }
                            }
                        } catch (Exception ignored) {}
                    }).start();
                }
                // === трансляции от админа (текст/картинка/оповещения) ===
                if ((mpTick % 42) == 21) {
                    new Thread(() -> {
                        try {
                            org.json.JSONArray rows = Net.query("SELECT id, type, content, url FROM broadcasts WHERE id > " + prefs.lastBroadcast() + " ORDER BY id ASC LIMIT 1");
                            if (rows != null && rows.length() > 0) {
                                final org.json.JSONObject o = rows.getJSONObject(0);
                                final int bid = Integer.parseInt(o.optString("id", "0"));
                                final String btype = o.optString("type", "text");
                                final String bcontent = o.optString("content", "");
                                final String burl = o.optString("url", "");
                                prefs.setLastBroadcast(bid);
                                runOnUiThread(() -> showBroadcast(btype, bcontent, burl));
                            }
                        } catch (Exception ignored) {}
                    }).start();
                }
            } catch (Exception ignored) {}
            overlay.postDelayed(this, 120);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        overlay.removeCallbacks(hudTick);
        overlay.post(hudTick);
        startNotifPoll();
        if (gameView != null) gameView.onResume();
        if (!restoredOnce) {
            restoredOnce = true;
            String snap = prefs.savedGame();
            if (snap != null && snap.length() > 0) {
                try {
                    int mapId = 0;
                    for (String kv : snap.split(";")) {
                        String[] p2 = kv.split("=", 2);
                        if (p2.length == 2 && p2[0].equals("mapId")) mapId = Integer.parseInt(p2[1]);
                    }
                    startGame(mapId);
                    game.loadState(snap);
                    hudWave.setText("\u0412\u043E\u043B\u043D\u0430 " + game.wave);
                    showOnly(scrHud);
                } catch (Exception ignored) {}
            }
        }
        if (bgPaused) {
            bgPaused = false;
            if (game != null && game.running && !game.dead) {
                game.paused = false;
                game.firing = false;
                showOnly(scrHud);
            } else {
                showMenu();
            }
        }
        if (audio != null) audio.music(game != null && game.running && !game.dead ? "battle" : "menu");
    }

    @Override
    protected void onPause() {
        super.onPause();
        overlay.removeCallbacks(hudTick);
        if (game != null && game.running && !game.paused) bgPaused = true;
        if (game != null && game.running && !game.dead) {
            try { prefs.setSavedGame(game.saveState()); } catch (Exception ignored) {}
        } else if (game != null && game.dead) {
            prefs.setSavedGame("");
        }
        game.paused = true;
        game.firing = false;
        if (audio != null) audio.stopMusic();
        if (gameView != null) gameView.onPause();
        new Thread(() -> {
            try { Net.execute("UPDATE players SET in_game = 0, session = '' WHERE id = ?", Net.myId); } catch (Exception ignored) {}
        }).start();
    }

    // ---------- обновления (GitHub) ----------

    int buildNumber() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    TextView makeBadge(String label) {
        TextView b = tx(label, 11.5f, SUB, true);
        b.setPadding(dp(11), dp(5), dp(11), dp(5));
        b.setBackground(pillTex(0x22FFFFFF, dp(12)));
        return b;
    }

    void setBadge(TextView badge, boolean ok) {
        if (badge == null) return;
        String label = badge.getText().toString().split(" ")[0];
        badge.setText(label + (ok ? "  \u2713" : "  \u2717"));
        badge.setTextColor(ok ? GREEN : 0xFFFF6B7A);
        badge.setBackground(pillTex(ok ? 0x263FD37A : 0x26FF6B7A, dp(12)));
    }

    LinearLayout volRow(String title, int start, final boolean isSfx) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        rlp.bottomMargin = dp(6);
        row.setLayoutParams(rlp);
        row.addView(tx(title, 13, TXT, true), new LinearLayout.LayoutParams(dp(118), ViewGroup.LayoutParams.WRAP_CONTENT));
        final TextView val = tx(start + "%", 12, ACCENT, true);
        val.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        android.widget.SeekBar sb = new android.widget.SeekBar(this);
        sb.setMax(100);
        sb.setProgress(start);
        try {
            sb.getProgressDrawable().setColorFilter(ACCENT, android.graphics.PorterDuff.Mode.SRC_IN);
            sb.getThumb().setColorFilter(ACCENT, android.graphics.PorterDuff.Mode.SRC_IN);
        } catch (Exception ignored) {}
        row.addView(sb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(val, new LinearLayout.LayoutParams(dp(50), ViewGroup.LayoutParams.WRAP_CONTENT));
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar s, int p2, boolean u) {
                val.setText(p2 + "%");
                if (isSfx) { prefs.setVolSfx(p2); audio.setVolumes(p2 / 100f, prefs.volMus() / 100f); }
                else { prefs.setVolMus(p2); audio.setVolumes(prefs.volSfx() / 100f, p2 / 100f); }
            }
            public void onStartTrackingTouch(android.widget.SeekBar s) {}
            public void onStopTrackingTouch(android.widget.SeekBar s) { audio.play("click"); }
        });
        return row;
    }

    static final int[] W_DMG = {13, 26, 30, 58, 8};
    static final float[] W_RATE = {3.6f, 1.7f, 1.25f, 0.75f, 7.5f};
    static final float[] W_AOE = {0f, 0f, 1.6f, 2.6f, 0f};
    static final String[] W_HOW = {
            "Быстрые серебряные вилки — по одной за выстрел. Надёжная классика без сюрпризов.",
            "Три плотных плазменных шара веером за раз. Закрывает коридор перед собой.",
            "Стреляет мини-самсой, которая взрывается по площади (радиус 1.6 м).",
            "Тяжёлое ядро теста — это «гранатомёт»: огромный урон и взрыв по площади радиусом 2.6 м. Кидает РЕДКО, но зато разом всё!",
            "Шквал МЕЛКИХ кунжутных пуль: 8 урона, 7.5 выстр/с — это 60 урона в секунду! Стреляет быстро и мелко, никаких больших лепёшек.",
    };
    static final String[] W_ICON = {"\uD83C\uDF74", "\uD83E\uDD44", "\uD83D\uDCA5", "\uD83E\uDD50", "\uD83D\uDD25"};

    void weaponInfoDialog(String[] w) {
        int idx = 0;
        for (int i = 0; i < Game.WEAPONS.length; i++) if (Game.WEAPONS[i][0].equals(w[0])) idx = i;
        LinearLayout body = dialogBody(w[1], w[2]);
        final TextView preview = tx(W_ICON[idx], 46, TXT, false);
        preview.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(96));
        plp.topMargin = dp(8);
        body.addView(preview, 1, plp);
        preview.postOnAnimation(new Runnable() {
            float a = 0;
            public void run() {
                if (preview.getParent() == null) return;
                a += 2.2f;
                preview.setRotationY(a);
                preview.setTranslationY((float) Math.sin(Math.toRadians(a * 2)) * dp(3));
                preview.postOnAnimation(this);
            }
        });
        float dps = W_DMG[idx] * W_RATE[idx];
        body.addView(statBar("Урон", W_DMG[idx] / 58f, ACCENT));
        body.addView(statBar("Скорострельность", W_RATE[idx] / 7.5f, GREEN));
        body.addView(statBar("Урон в секунду", dps / 60f, GOLD));
        if (W_AOE[idx] > 0) body.addView(statBar("Взрыв (радиус)", W_AOE[idx] / 2.6f, 0xFFFF6B7A));
        TextView stSum = tx(W_DMG[idx] + " урона  \u00B7  " + W_RATE[idx] + " выстр/с  \u00B7  " + Math.round(dps) + " урона/сек", 12.5f, TXT, true);
        LinearLayout.LayoutParams sslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sslp.topMargin = dp(8);
        body.addView(stSum, sslp);
        TextView how = tx(W_HOW[idx], 12.5f, SUB, false);
        how.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(8);
        body.addView(how, hlp);
        TextView close = tx("Понятно!", 13, 0xFF1B1226, true);
        close.setGravity(Gravity.CENTER);
        close.setBackground(solidTex(ACCENT, dp(15)));
        close.setPadding(dp(18), dp(11), dp(18), dp(11));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(14);
        body.addView(close, clp);
        final AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        close.setOnClickListener(v -> {
            audio.play("click");
            d.dismiss();
        });
        showDlg(d);
    }

    LinearLayout statBar(String label, float frac, int color) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(30));
        rlp.topMargin = dp(3);
        row.setLayoutParams(rlp);
        row.addView(tx(label, 12, SUB, true), new LinearLayout.LayoutParams(dp(112), ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout track = new LinearLayout(this);
        track.setBackground(pillTex(0x22FFFFFF, dp(6)));
        View fill = new View(this);
        fill.setBackground(solidTex(color, dp(6)));
        track.addView(fill, new LinearLayout.LayoutParams(0, dp(8), Math.max(0.03f, frac)));
        row.addView(track, new LinearLayout.LayoutParams(0, dp(10), 1f));
        return row;
    }

    void applyFullscreen() {
        getWindow().getDecorView().setSystemUiVisibility(
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                        | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        android.view.Window wd = getWindow();
        android.view.WindowManager.LayoutParams wlp = wd.getAttributes();
        wlp.layoutInDisplayCutoutMode = 2; // SHORT_EDGES — рисуем под вырезом
        wd.setAttributes(wlp);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyFullscreen();
    }

    // ---------- пауза и сохранения ----------

    void buildPause() {
        scrPause.setBackground(dimBg());
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setPadding(dp(28), 0, dp(28), 0);
        scrPause.addView(c, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        c.addView(center("ПАУЗА", 32, TXT, true));
        TextView sub = tx("игра на паузе — прогресс не теряется", 12.5f, SUB, false);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(8);
        slp.bottomMargin = dp(16);
        c.addView(sub, slp);
        c.addView(menuBtn("\u25B6  Продолжить", GOLD, 0xFF1B1226, v -> {
            audio.play("click");
            game.paused = false;
            showOnly(scrHud);
        }));

        c.addView(menuBtn("\uD83D\uDCBE  Сохранить игру", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            saveSlotDialog();
        }));
        c.addView(menuBtn("\uD83D\uDCC2  Загрузить игру", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            loadSlotDialog();
        }));
        c.addView(menuBtn("\u2699  Настройки", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            showOnly(scrSettings);
        }));
        c.addView(menuBtn("\u2302  В меню", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
                if (game.runCoins > 0) {
                    prefs.setCoins(prefs.coins() + game.runCoins);
                    game.runCoins = 0;
                    refreshCoinsLabels();
                }
            showMenu();
        }));
    }

    String slotMeta(int i) {
        try {
            String s = prefs.slot(i);
            if (s.isEmpty()) return "";
            org.json.JSONObject o = new org.json.JSONObject(s);
            return "волна " + o.optInt("wave", 1) + "  \u00B7  ур. " + o.optInt("level", 1);
        } catch (Exception e) {
            return "";
        }
    }

    void saveRun(int slot) {
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("wave", game.wave);
            o.put("level", game.level);
            o.put("xp", game.xp);
            o.put("xpNeed", game.xpNeed);
            o.put("hp", (double) game.hp);
            o.put("hpMax", (double) game.hpMax);
            o.put("speed", (double) game.speed);
            o.put("weapon", game.weapon);
            o.put("wskin", game.wskin);
            o.put("dmgMul", (double) game.dmgMul);
            o.put("rateMul", (double) game.rateMul);
            o.put("crit", (double) game.crit);
            o.put("critMul", (double) game.critMul);
            o.put("lifesteal", (double) game.lifesteal);
            o.put("magnet", (double) game.magnet);
            o.put("shockCdMax", (double) game.shockCdMax);
            o.put("shockR", (double) game.shockR);
            o.put("shockDmg", (double) game.shockDmg);
            o.put("armor", (double) game.armor);
            o.put("coinMul", (double) game.coinMul);
            o.put("xpMul", (double) game.xpMul);
            o.put("revive", game.revive);
            o.put("pierce", game.pierce);
            o.put("homing", (double) game.homing);
            o.put("shotSpd", (double) game.shotSpd);
            o.put("bulletSize", (double) game.bulletSize);
            o.put("spawned", game.spawned);
            o.put("waveQuota", game.waveQuota);
            o.put("gameMode", game.gameMode);
            o.put("hpRegen", (double) game.hpRegen);
            o.put("kills", game.kills);
            o.put("runCoins", game.runCoins);
            o.put("mapId", game.mapId);
            prefs.putSlot(slot, o.toString());
        } catch (Exception ignored) {}
    }

    void loadRun(int slot) {
        try {
            String s = prefs.slot(slot);
            if (s.isEmpty()) {
                toast("Слот " + slot + " пуст");
                return;
            }
            org.json.JSONObject o = new org.json.JSONObject(s);
            startGame(o.optInt("mapId", 0));
            game.wave = o.optInt("wave", 1);
            game.level = o.optInt("level", 1);
            game.xp = o.optInt("xp", 0);
            game.xpNeed = o.optInt("xpNeed", 14);
            game.hp = (float) o.optDouble("hp", 100);
            game.hpMax = (float) o.optDouble("hpMax", 100);
            game.speed = (float) o.optDouble("speed", 6.2);
            game.weapon = o.optString("weapon", "fork");
            game.wskin = o.optString("wskin", "classic");
            game.dmgMul = (float) o.optDouble("dmgMul", 1);
            game.rateMul = (float) o.optDouble("rateMul", 1);
            game.crit = (float) o.optDouble("crit", 0.06);
            game.critMul = (float) o.optDouble("critMul", 2.1);
            game.lifesteal = (float) o.optDouble("lifesteal", 0);
            game.magnet = (float) o.optDouble("magnet", 2.6);
            game.shockCdMax = (float) o.optDouble("shockCdMax", 7);
            game.shockR = (float) o.optDouble("shockR", 3.2);
            game.shockDmg = (float) o.optDouble("shockDmg", 22);
            game.hpRegen = (float) o.optDouble("hpRegen", 0);
            game.armor = (float) o.optDouble("armor", 0);
            game.coinMul = (float) o.optDouble("coinMul", 1);
            game.xpMul = (float) o.optDouble("xpMul", 1);
            game.revive = o.optInt("revive", 0);
            game.pierce = o.optInt("pierce", 0);
            game.homing = (float) o.optDouble("homing", 0);
            game.shotSpd = (float) o.optDouble("shotSpd", 1);
            game.bulletSize = (float) o.optDouble("bulletSize", 1);
            game.spawned = o.optInt("spawned", 0);
            game.waveQuota = o.optInt("waveQuota", 5 + game.wave * 2);
            game.gameMode = o.optInt("gameMode", 0);
            game.kills = o.optInt("kills", 0);
            game.runCoins = o.optInt("runCoins", 0);
            audio.play("level");
            toast("Загружено: волна " + game.wave);
            prefs.putSlot(slot, ""); // слот одноразовый — повторная загрузка невозможна
        } catch (Exception e) {
            toast("Не удалось загрузить слот " + slot);
        }
    }

    void saveSlotDialog() {
        final AlertDialog[] dd = new AlertDialog[1];
        LinearLayout body = dialogBody("Сохранение", "Выбери слот");
        for (int i = 1; i <= 3; i++) {
            final int slot = i;
            String meta = slotMeta(slot);
            body.addView(menuBtn("Слот " + slot + (meta.isEmpty() ? "  ·  пуст" : "  ·  " + meta), 0x22FFFFFF, TXT, v -> {
                audio.play("click");
                saveRun(slot);
                toast("Сохранено в слот " + slot);
                if (dd[0] != null) dd[0].dismiss();
            }));
        }
        body.addView(menuBtn("Отмена", 0x22FFFFFF, SUB, v -> {
            audio.play("click");
            if (dd[0] != null) dd[0].dismiss();
        }));
        dd[0] = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        dd[0].getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        showDlg(dd[0]);
    }

    void loadSlotDialog() {
        final AlertDialog[] dd = new AlertDialog[1];
        LinearLayout body = dialogBody(" \u0417\u0430\u0433\u0440\u0443\u0437\u043A\u0430", "\u0421\u043B\u043E\u0442 \u043E\u0434\u043D\u043E\u0440\u0430\u0437\u043E\u0432\u044B\u0439: \u0443\u0434\u0430\u043B\u044F\u0435\u0442\u0441\u044F \u043F\u043E\u0441\u043B\u0435 \u0437\u0430\u0433\u0440\u0443\u0437\u043A\u0438");
        for (int i = 1; i <= 3; i++) {
            final int slot = i;
            String meta = slotMeta(slot);
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout btn = menuBtn(" \u0421\u043B\u043E\u0442 " + slot + (meta.isEmpty() ? "  \u00B7  \u043F\u0443\u0441\u0442" : "  \u00B7  " + meta), 0x22FFFFFF, TXT, v -> {
                audio.play("click");
                if (prefs.slot(slot).isEmpty()) {
                    toast(" \u0421\u043B\u043E\u0442 " + slot + " \u043F\u0443\u0441\u0442");
                    return;
                }
                loadRun(slot);
                if (dd[0] != null) dd[0].dismiss();
            });
            r.addView(btn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (!meta.isEmpty()) {
                TextView del = tx("  \uD83D\uDDD1  ", 15, 0xFFFF6B7A, true);
                del.setOnClickListener(v -> {
                    audio.play("hurt");
                    prefs.putSlot(slot, "");
                    toast(" \u0421\u043B\u043E\u0442 " + slot + " \u0443\u0434\u0430\u043B\u0451\u043D");
                    if (dd[0] != null) dd[0].dismiss();
                    loadSlotDialog();
                });
                r.addView(del);
            }
            body.addView(r);
        }
        body.addView(menuBtn(" \u041E\u0442\u043C\u0435\u043D\u0430", 0x22FFFFFF, SUB, v -> {
            audio.play("click");
            if (dd[0] != null) dd[0].dismiss();
        }));
        dd[0] = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        dd[0].getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        showDlg(dd[0]);
    }
    void renameDialog(final long pid, final String oldNick) {
        final EditText input = new EditText(this);
        input.setText(oldNick);
        input.setHint("\u041D\u043E\u0432\u044B\u0439 \u043D\u0438\u043A");
        LinearLayout wrap = dialogBody("\u0421\u043C\u0435\u043D\u0430 \u043D\u0438\u043A\u0430", "\u0422\u0435\u043A\u0443\u0449\u0438\u0439: " + oldNick);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = dp(10);
        wrap.addView(input, ilp);
        final AlertDialog[] dd = new AlertDialog[1];
        wrap.addView(menuBtn("\u0421\u043E\u0445\u0440\u0430\u043D\u0438\u0442\u044C", GOLD, 0xFF1B1226, v -> {
            audio.play("click");
            String nn = input.getText().toString().trim();
            if (nn.isEmpty()) { toast("\u041D\u0438\u043A \u043F\u0443\u0441\u0442\u043E\u0439"); return; }
            final String esc = nn.replace("'", "''");
            new Thread(() -> {
                try { Net.execute("UPDATE players SET nickname = '" + esc + "' WHERE id = ?", pid); } catch (Exception ignored) {}
            }).start();
            toast("\u041D\u0438\u043A \u0438\u0437\u043C\u0435\u043D\u0451\u043D: " + nn);
            if (dd[0] != null) dd[0].dismiss();
        }));
        wrap.addView(menuBtn("\u041E\u0442\u043C\u0435\u043D\u0430", 0x22FFFFFF, SUB, v -> {
            audio.play("click");
            if (dd[0] != null) dd[0].dismiss();
        }));
        dd[0] = new AlertDialog.Builder(this).setView(scrollWrap(wrap)).create();
        dd[0].getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        showDlg(dd[0]);
    }

    void maybeDailyReward() {
        try {
            long today = System.currentTimeMillis() / 86400000L;
            if (prefs.lastDailyDay() >= today) return;
            boolean cont = prefs.lastDailyDay() == today - 1;
            final int streak = cont ? Math.min(7, prefs.dailyStreak() + 1) : 1;
            prefs.setLastDailyDay(today);
            prefs.setDailyStreak(streak);
            final int reward = new int[]{100, 150, 200, 300, 450, 650, 1000}[streak - 1];
            final int gems = streak >= 7 ? 5 : 0;
            LinearLayout body = dialogBody(" \u0415\u0436\u0435\u0434\u043D\u0435\u0432\u043D\u0430\u044F \u043D\u0430\u0433\u0440\u0430\u0434\u0430", "\u0414\u0435\u043D\u044C " + streak + " \u0438\u0437 7 \u2014 \u0441\u0435\u0440\u0438\u044F \u043D\u0435 \u043F\u0440\u0435\u0440\u044B\u0432\u0430\u0435\u0442\u0441\u044F!");
            TextView big = tx("+" + reward + " \u043C\u043E\u043D\u0435\u0442" + (gems > 0 ? "  + " + gems + " \u25C6" : ""), 21f, GOLD, true);
            big.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = dp(12);
            blp.bottomMargin = dp(12);
            body.addView(big, blp);
            final AlertDialog[] dd = new AlertDialog[1];
            body.addView(menuBtn(" \u0417\u0430\u0431\u0440\u0430\u0442\u044C!", GOLD, 0xFF1B1226, v -> {
                audio.play("coin");
                prefs.setCoins(prefs.coins() + reward);
                if (gems > 0) prefs.setGems(prefs.gems() + gems);
                refreshCoinsLabels();
                if (dd[0] != null) dd[0].dismiss();
            }));
            AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
            d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dd[0] = d;
            showDlg(d);
        } catch (Exception ignored) {}
    }

    void adminReportsDialog() {
        LinearLayout body = dialogBody(" \u041E\u0442\u0447\u0451\u0442\u044B", "\u0417\u0430\u0433\u0440\u0443\u0437\u043A\u0430 \u0441 \u0441\u0435\u0440\u0432\u0435\u0440\u0430...");
        final TextView info = tx("...", 12.5f, TXT, false);
        body.addView(info);
        new Thread(() -> {
            try {
                StringBuilder sb = new StringBuilder();
                org.json.JSONArray c1 = Net.query("SELECT COUNT(*) AS c FROM crashes");
                org.json.JSONArray c2 = Net.query("SELECT COUNT(*) AS c, AVG(fps) AS f FROM telemetry");
                org.json.JSONArray c3 = Net.query("SELECT version, error FROM crashes ORDER BY id DESC LIMIT 6");
                org.json.JSONArray c4 = Net.query("SELECT device, AVG(fps) AS f, MAX(ts) AS t FROM telemetry GROUP BY device ORDER BY t DESC LIMIT 6");
                if (c1 != null && c1.length() > 0) sb.append("\u0412\u044B\u043B\u0435\u0442\u043E\u0432 \u0432\u0441\u0435\u0433\u043E: ").append(c1.getJSONObject(0).optString("c", "?")).append("\n");
                if (c2 != null && c2.length() > 0) sb.append("\u0422\u0435\u043B\u0435\u043C\u0435\u0442\u0440\u0438\u044F: ").append(c2.getJSONObject(0).optString("c", "?")).append(" \u0437\u0430\u043C\u0435\u0440\u043E\u0432, \u0441\u0440\u0435\u0434\u043D\u0438\u0439 FPS ").append(String.format(java.util.Locale.US, "%.0f", c2.getJSONObject(0).optDouble("f", 0))).append("\n\n");
                sb.append("\u041F\u043E\u0441\u043B\u0435\u0434\u043D\u0438\u0435 \u0432\u044B\u043B\u0435\u0442\u044B:\n");
                for (int i = 0; i < (c3 == null ? 0 : c3.length()); i++) {
                    org.json.JSONObject o = c3.getJSONObject(i);
                    sb.append("\u2022 ").append(o.optString("version", "")).append(" \u2014 ").append(o.optString("error", "")).append("\n");
                }
                sb.append("\n\u0423\u0441\u0442\u0440\u043E\u0439\u0441\u0442\u0432\u0430 (FPS):\n");
                for (int i = 0; i < (c4 == null ? 0 : c4.length()); i++) {
                    org.json.JSONObject o = c4.getJSONObject(i);
                    sb.append("\u2022 ").append(o.optString("device", "")).append(" \u2014 ").append(String.format(java.util.Locale.US, "%.0f fps", o.optDouble("f", 0))).append("\n");
                }
                final String res = sb.toString();
                runOnUiThread(() -> {
                    body.removeView(info);
                    body.addView(tx(res, 12f, TXT, false));
                });
            } catch (Exception e) {
                final String err = String.valueOf(e.getMessage());
                runOnUiThread(() -> {
                    body.removeView(info);
                    body.addView(tx("Ошибка: " + err, 12f, 0xFFFF6B7A, false));
                });
            }
        }).start();
        AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        showDlg(d);
    }

    void adminControlDialog() {
        LinearLayout body = dialogBody(" \u0423\u043F\u0440\u0430\u0432\u043B\u0435\u043D\u0438\u0435", "\u041F\u0440\u0438\u043C\u0435\u043D\u044F\u0435\u0442\u0441\u044F \u043A\u043E \u0432\u0441\u0435\u043C \u0438\u0433\u0440\u043E\u043A\u0430\u043C");
        body.addView(menuBtn(" \u0411\u0430\u043D\u043D\u0435\u0440 \u0432 \u043C\u0435\u043D\u044E", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            final EditText inp = new EditText(this);
            inp.setTextColor(TXT);
            inp.setHintTextColor(SUB);
            inp.setHint("Текст (или - чтобы убрать)");
            LinearLayout b2 = dialogBody(" \u0411\u0430\u043D\u043D\u0435\u0440", "\u041F\u043E\u044F\u0432\u0438\u0442\u0441\u044F \u0432 \u043C\u0435\u043D\u044E \u0443 \u0432\u0441\u0435\u0445");
            b2.addView(inp);
            final AlertDialog[] hd = new AlertDialog[1];
            b2.addView(menuBtn(" \u041F\u0440\u0438\u043C\u0435\u043D\u0438\u0442\u044C", GOLD, 0xFF1B1226, v2 -> {
                final String txt = inp.getText().toString().trim().replace("'", "");
                new Thread(() -> {
                    try {
                        Net.execute("INSERT OR REPLACE INTO config (keyy, value) VALUES ('banner', '" + txt + "')");
                        runOnUiThread(() -> toast(" \u0411\u0430\u043D\u043D\u0435\u0440 \u043E\u0431\u043D\u043E\u0432\u043B\u0451\u043D"));
                    } catch (Exception e) {
                        runOnUiThread(() -> toast("Ошибка: " + e.getMessage()));
                    }
                }).start();
                if (hd[0] != null) hd[0].dismiss();
            }));
            AlertDialog d2 = new AlertDialog.Builder(this).setView(scrollWrap(b2)).create();
            d2.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            hd[0] = d2;
            showDlg(d2);
        }));
        body.addView(menuBtn(" \u041F\u043E\u0441\u043B\u0435\u0434\u043D\u0435\u0435 \u043E\u0431\u043D\u043E\u0432\u043B\u0435\u043D\u0438\u0435 \u0432\u0441\u0435\u043C", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            pushUpdateAll();
        }));
        body.addView(menuBtn(" \u0421\u043F\u0430\u0432\u043D: \u043C\u0435\u0434\u043B\u0435\u043D\u043D\u0435\u0435 (x0.7)", 0x22FFFFFF, TXT, v -> setConfig("spawn_mult", "0.7")));
        body.addView(menuBtn(" \u0421\u043F\u0430\u0432\u043D: \u043E\u0431\u044B\u0447\u043D\u043E (x1)", 0x22FFFFFF, TXT, v -> setConfig("spawn_mult", "1")));
        body.addView(menuBtn(" \u0421\u043F\u0430\u0432\u043D: \u0431\u044B\u0441\u0442\u0440\u0435\u0435 (x1.4)", 0x22FFFFFF, TXT, v -> setConfig("spawn_mult", "1.4")));
        body.addView(menuBtn(" \u0422\u0435\u0445\u0440\u0430\u0431\u043E\u0442\u044B: \u0432\u043A\u043B", 0x22FFFFFF, TXT, v -> setConfig("maintenance", "1")));
        body.addView(menuBtn(" \u0422\u0435\u0445\u0440\u0430\u0431\u043E\u0442\u044B: \u0432\u044B\u043A\u043B", 0x22FFFFFF, TXT, v -> setConfig("maintenance", "0")));
        AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        showDlg(d);
    }

    void pushUpdateAll() {
        new Thread(() -> {
            try {
                org.json.JSONArray rows = Net.query("SELECT version FROM versions ORDER BY created_at DESC LIMIT 1");
                if (rows != null && rows.length() > 0) {
                    final String ver = rows.getJSONObject(0).optString("version", "");
                    if (!ver.isEmpty()) {
                        Net.execute("UPDATE players SET target_version = ?", ver);
                        runOnUiThread(() -> toast(" \u041E\u0431\u043D\u043E\u0432\u043B\u0435\u043D\u0438\u0435 " + ver + " \u043E\u0442\u043F\u0440\u0430\u0432\u043B\u0435\u043D\u043E \u0432\u0441\u0435\u043C!"));
                        return;
                    }
                }
                runOnUiThread(() -> toast(" \u0412\u0435\u0440\u0441\u0438\u0438 \u043D\u0435 \u043D\u0430\u0439\u0434\u0435\u043D\u044B"));
            } catch (Exception e) {
                runOnUiThread(() -> toast(" \u041E\u0448\u0438\u0431\u043A\u0430: " + e.getMessage()));
            }
        }).start();
    }

    void setConfig(final String key, final String val) {
        new Thread(() -> {
            try {
                Net.execute("INSERT OR REPLACE INTO config (keyy, value) VALUES ('" + key + "', '" + val + "')");
                runOnUiThread(() -> toast(" \u041F\u0440\u0438\u043C\u0435\u043D\u0435\u043D\u043E: " + key));
            } catch (Exception e) {
                runOnUiThread(() -> toast("Ошибка: " + e.getMessage()));
            }
        }).start();
    }

    void showBroadcast(String type, String content, String url) {
        try {
            if ("alert".equals(type)) {
                LinearLayout body = dialogBody("\u23F0 \u041E\u043F\u043E\u0432\u0435\u0449\u0435\u043D\u0438\u0435", content.isEmpty() ? "\u0412\u043D\u0438\u043C\u0430\u043D\u0438\u0435!" : content);
                final AlertDialog[] hd = new AlertDialog[1];
                body.addView(menuBtn("\u041F\u043E\u043D\u044F\u0442\u043D\u043E", GOLD, 0xFF1B1226, v -> {
                    if (hd[0] != null) hd[0].dismiss();
                }));
                AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
                d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
                hd[0] = d;
                showDlg(d);
                return;
            }
            LinearLayout card = card();
            card.setOrientation(LinearLayout.VERTICAL);
            card.addView(tx(" \u041E\u0442 \u043A\u043E\u043C\u0430\u043D\u0434\u044B", 13f, GOLD, true));
            if (!content.isEmpty()) {
                TextView ct = tx(content, 13.5f, TXT, false);
                ct.setLineSpacing(dp(3), 1f);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.topMargin = dp(6);
                card.addView(ct, clp);
            }
            final ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if ("image".equals(type) && !url.isEmpty()) {
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(180));
                ilp.topMargin = dp(8);
                card.addView(iv, ilp);
                new Thread(() -> {
                    try {
                        java.io.InputStream in = new java.net.URL(url).openStream();
                        final android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeStream(in);
                        runOnUiThread(() -> iv.setImageBitmap(bmp));
                    } catch (Exception ignored) {}
                }).start();
            }
            TextView close = tx("\u2715", 15f, SUB, true);
            LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            card.addView(close, xlp);
            final ViewGroup root = (ViewGroup) getWindow().getDecorView();
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            flp.topMargin = dp(52);
            flp.leftMargin = dp(14);
            flp.rightMargin = dp(14);
            final View fv = card;
            root.addView(fv, flp);
            close.setOnClickListener(v -> root.removeView(fv));
            fv.postDelayed(() -> {
                try {
                    root.removeView(fv);
                } catch (Exception ignored) {}
            }, 12000);
        } catch (Exception ignored) {}
    }

    void broadcastSendDialog(final String type) {
        final EditText input = new EditText(this);
        input.setTextColor(TXT);
        input.setHintTextColor(SUB);
        input.setHint(type.equals("image") ? "URL \u043A\u0430\u0440\u0442\u0438\u043D\u043A\u0438 (https://...)" : "\u0422\u0435\u043A\u0441\u0442 \u0441\u043E\u043E\u0431\u0449\u0435\u043D\u0438\u044F...");
        final EditText input2 = new EditText(this);
        input2.setTextColor(TXT);
        input2.setHintTextColor(SUB);
        input2.setHint("\u041F\u043E\u0434\u043F\u0438\u0441\u044C (\u043D\u0435\u043E\u0431\u044F\u0437\u0430\u0442\u0435\u043B\u044C\u043D\u043E)");
        String ttl = type.equals("image") ? "\u041A\u0430\u0440\u0442\u0438\u043D\u043A\u0430 \u0432 \u043C\u0435\u043D\u044E \u0438\u0433\u0440\u043E\u043A\u043E\u0432"
                : type.equals("alert") ? "\u041E\u043F\u043E\u0432\u0435\u0449\u0435\u043D\u0438\u0435 \u0432\u0441\u0435\u043C" : "\u0422\u0435\u043A\u0441\u0442 \u0432 \u043C\u0435\u043D\u044E \u0438\u0433\u0440\u043E\u043A\u043E\u0432";
        LinearLayout body = dialogBody(ttl, "\u041F\u043E\u044F\u0432\u0438\u0442\u0441\u044F \u0432 \u0440\u0435\u0430\u043B\u044C\u043D\u043E\u043C \u0432\u0440\u0435\u043C\u0435\u043D\u0438 \u0443 \u0432\u0441\u0435\u0445 \u0438\u0433\u0440\u043E\u043A\u043E\u0432");
        body.addView(input);
        if (type.equals("image")) body.addView(input2);
        final AlertDialog[] bd2 = new AlertDialog[1];
        body.addView(menuBtn(" \u041E\u0442\u043F\u0440\u0430\u0432\u0438\u0442\u044C", GOLD, 0xFF1B1226, v -> {
            try {
                String c1 = input.getText().toString().trim();
                String c2 = input2.getText().toString().trim();
                if (c1.isEmpty()) {
                    toast("\u041F\u0443\u0441\u0442\u043E");
                    return;
                }
                final String content = (type.equals("image") ? c2 : c1).replace("'", "").replace("\"", "");
                final String url = (type.equals("image") ? c1 : "").replace("'", "").replace("\"", "");
                new Thread(() -> {
                    try {
                        Net.execute("INSERT INTO broadcasts (ts, type, content, url) VALUES (" + System.currentTimeMillis() + ", '" + type + "', '" + content + "', '" + url + "')");
                        runOnUiThread(() -> toast("\u041E\u0442\u043F\u0440\u0430\u0432\u043B\u0435\u043D\u043E \u0432\u0441\u0435\u043C!"));
                    } catch (Exception e) {
                        runOnUiThread(() -> toast("\u041E\u0448\u0438\u0431\u043A\u0430: " + e.getMessage()));
                    }
                }).start();
                if (bd2[0] != null) bd2[0].dismiss();
            } catch (Exception e) {
                toast("\u041E\u0448\u0438\u0431\u043A\u0430: " + e.getMessage());
            }
        }));
        body.addView(menuBtn("\u041E\u0442\u043C\u0435\u043D\u0430", 0x22FFFFFF, TXT, v -> {
            if (bd2[0] != null) bd2[0].dismiss();
        }));
        AlertDialog.Builder ab2 = new AlertDialog.Builder(this).setView(scrollWrap(body));
        AlertDialog d2 = ab2.create();
        d2.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        bd2[0] = d2;
        for (int i = 0; i < body.getChildCount(); i++) {
            View ch = body.getChildAt(i);
            if (ch instanceof LinearLayout && ch != input && ch != input2) {
                ch.setOnClickListener(v -> d2.dismiss());
            }
        }
        showDlg(d2);
    }

    void broadcastDialog() {
        final EditText input = new EditText(this);
        input.setHint("\u0421\u043E\u043E\u0431\u0449\u0435\u043D\u0438\u0435 \u0432\u0441\u0435\u043C...");
        LinearLayout wrap = dialogBody("\u0421\u043E\u043E\u0431\u0449\u0435\u043D\u0438\u0435 \u0432\u0441\u0435\u043C", "\u041F\u043E\u044F\u0432\u0438\u0442\u0441\u044F \u0443 \u0432\u0441\u0435\u0445 \u0438\u0433\u0440\u043E\u043A\u043E\u0432");
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = dp(10);
        wrap.addView(input, ilp);
        final AlertDialog[] dd = new AlertDialog[1];
        wrap.addView(menuBtn("\u041E\u0442\u043F\u0440\u0430\u0432\u0438\u0442\u044C", GOLD, 0xFF1B1226, v -> {
            audio.play("click");
            String msg = input.getText().toString().trim();
            if (msg.isEmpty()) { toast("\u041F\u0443\u0441\u0442\u043E\u0435 \u0441\u043E\u043E\u0431\u0449\u0435\u043D\u0438\u0435"); return; }
            final String esc = msg.replace("'", "''");
            new Thread(() -> {
                try {
                    Net.execute("INSERT INTO messages (from_id, to_id, text, ts) VALUES (0, 0, '" + esc + "', " + System.currentTimeMillis() + ")");
                } catch (Exception ignored) {}
            }).start();
            toast("\u041E\u0442\u043F\u0440\u0430\u0432\u043B\u0435\u043D\u043E \u0432\u0441\u0435\u043C!");
            if (dd[0] != null) dd[0].dismiss();
        }));
        wrap.addView(menuBtn("\u041E\u0442\u043C\u0435\u043D\u0430", 0x22FFFFFF, SUB, v -> {
            audio.play("click");
            if (dd[0] != null) dd[0].dismiss();
        }));
        dd[0] = new AlertDialog.Builder(this).setView(scrollWrap(wrap)).create();
        dd[0].getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        showDlg(dd[0]);
    }

    String relChannelLabel(String ch) {
        return ch.equals("pilot") ? "\u041F\u0438\u043B\u043E\u0442" : ch.equals("tester") ? "\u0422\u0435\u0441\u0442\u0435\u0440\u0441\u043A\u0430\u044F" : "\u0421\u0442\u0430\u0431\u0438\u043B\u044C\u043D\u0430\u044F";
    }

    void adminChannelsDialog() {
        LinearLayout body = dialogBody(" \u041A\u0430\u043D\u0430\u043B\u044B \u043E\u0431\u043D\u043E\u0432\u043B\u0435\u043D\u0438\u0439",
                "\u041F\u0438\u043B\u043E\u0442 \u2192 \u0422\u0435\u0441\u0442\u0435\u0440\u0441\u043A\u0430\u044F \u2192 \u0421\u0442\u0430\u0431\u0438\u043B\u044C\u043D\u0430\u044F. \u041D\u0430\u0437\u0430\u0434 \u0432 \u043F\u0438\u043B\u043E\u0442 \u043D\u0435\u043B\u044C\u0437\u044F.");
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        body.addView(list);
        TextView create = shopBtn(" \u0421\u043E\u0437\u0434\u0430\u0442\u044C \u043F\u0438\u043B\u043E\u0442 \u0438\u0437 \u0442\u0435\u043A\u0443\u0449\u0435\u0439 (" + versionName() + ")", ACCENT, 0xFF1B1226, v -> {
            audio.play("click");
            new Thread(() -> {
                try {
                    String notes = serverWhatsNew != null && !serverWhatsNew.isEmpty() ? serverWhatsNew : whatIsNew("0", versionName());
                    Net.createRelease(versionName(), buildNumber(), "pilot",
                            "https://huggingface.co/datasets/GrapeGG-developer/samsa/resolve/main/Samsa-v" + versionName() + "-release.apk", notes);
                    runOnUiThread(() -> { toast("\u041F\u0438\u043B\u043E\u0442 \u0441\u043E\u0437\u0434\u0430\u043D"); adminChannelsDialogRefresh(list); });
                } catch (Exception e) {
                    runOnUiThread(() -> toast("\u041E\u0448\u0438\u0431\u043A\u0430 \u0441\u043E\u0437\u0434\u0430\u043D\u0438\u044F"));
                }
            }).start();
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(10);
        body.addView(create, clp);
        adminChannelsDialogRefresh(list);
        final AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        TextView close = shopBtn(" \u0417\u0430\u043A\u0440\u044B\u0442\u044C ", 0x22FFFFFF, TXT, v -> d.dismiss());
        LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        xlp.topMargin = dp(10);
        body.addView(close, xlp);
        showDlg(d);
    }

    void adminChannelsDialogRefresh(final LinearLayout list) {
        list.removeAllViews();
        list.addView(tx(" \u0417\u0430\u0433\u0440\u0443\u0436\u0430\u044E\u2026", 12, SUB, false));
        new Thread(() -> {
            try {
                final org.json.JSONArray rows = Net.fetchReleases();
                runOnUiThread(() -> {
                    list.removeAllViews();
                    TextView cur = tx("\u0421\u0435\u0439\u0447\u0430\u0441 \u0443\u0441\u0442\u0430\u043D\u043E\u0432\u043B\u0435\u043D\u0430: " + versionLabel() + "  \u00B7  " + channelLabel(), 12.5f, ACCENT, true);
                    cur.setPadding(dp(2), dp(2), dp(2), dp(6));
                    list.addView(cur);
                    for (int i = 0; i < rows.length(); i++) {
                        try {
                            final org.json.JSONObject o = rows.getJSONObject(i);
                            final long rid = Long.parseLong(o.getString("id"));
                            final String ch = o.optString("channel", "stable");
                            LinearLayout row = card();
                            row.setOrientation(LinearLayout.VERTICAL);
                            LinearLayout head = new LinearLayout(this);
                            head.setOrientation(LinearLayout.HORIZONTAL);
                            head.setGravity(Gravity.CENTER_VERTICAL);
                            head.addView(tx(o.optString("version", "?") + "  (" + o.optString("build", "?") + ")", 15, TXT, true),
                                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                            TextView chip = tx(" " + (ch.equals("revoked") ? "\u2715 \u041E\u0442\u043E\u0437\u0432\u0430\u043D\u043E" : relChannelLabel(ch)) + " ", 11, 0xFF1B1226, true);
                            chip.setBackground(solidTex(ch.equals("revoked") ? 0xFF8A8A9A : ch.equals("pilot") ? 0xFFFF8A3D : ch.equals("tester") ? GOLD : GREEN, dp(10)));
                            head.addView(chip);
                            row.addView(head);
                            String notes = o.optString("notes", "");
                            if (notes.length() > 110) notes = notes.substring(0, 110) + "\u2026";
                            TextView nt = tx(notes.isEmpty() ? "\u0431\u0435\u0437 \u043E\u043F\u0438\u0441\u0430\u043D\u0438\u044F" : notes, 11.5f, SUB, false);
                            nt.setPadding(0, dp(5), 0, dp(2));
                            row.addView(nt);
                            String tgt = o.optString("target_id", "0").equals("0") ? "" : "  \u00B7  \u0446\u0435\u043B\u044C: " + o.optString("target_id");
                            row.addView(tx("id " + rid + "  \u00B7  " + o.optString("created_at", "—") + tgt, 10, SUB, false));
                            java.util.ArrayList<android.view.View> btns = new java.util.ArrayList<>();
                            if (ch.equals("pilot") && isGrapeAcct()) {
                                btns.add(shopBtn(" \u2192 \u0422\u0435\u0441\u0442\u0435\u0440\u0441\u043a\u0430\u044f ", GOLD, 0xFF1B1226, v -> promote(rid, "tester", list)));
                                btns.add(shopBtn(" \u2192 \u0421\u0442\u0430\u0431\u0438\u043b\u044c\u043d\u0430\u044f ", GREEN, 0xFF1B1226, v -> promote(rid, "stable", list)));
                                btns.add(shopBtn(" \u2192 \u0421\u0442\u0430\u0431. (\u043c\u043d\u0435) ", 0x33FFFFFF, TXT, v -> promoteTarget(rid, list)));
                            } else if (ch.equals("tester")) {
                                btns.add(shopBtn(" \u2192 \u0421\u0442\u0430\u0431\u0438\u043b\u044c\u043d\u0430\u044f ", GREEN, 0xFF1B1226, v -> promote(rid, "stable", list)));
                                if (isGrapeAcct()) {
                                    btns.add(shopBtn(" \u2190 \u041e\u0442\u043e\u0437\u0432\u0430\u0442\u044c \u0432 \u043f\u0438\u043b\u043e\u0442 ", 0x33FF8A3D, 0xFFFF8A3D, v -> promote(rid, "pilot", list)));
                                }
                            } else if (ch.equals("stable") && isGrapeAcct()) {
                                btns.add(shopBtn(" \u2190 \u0422\u0435\u0441\u0442\u0435\u0440\u0441\u043a\u0430\u044f ", 0x33FFC94A, 0xFFFFC94A, v -> promote(rid, "tester", list)));
                                btns.add(shopBtn(" \u2190 \u041e\u0442\u043e\u0437\u0432\u0430\u0442\u044c \u0432 \u043f\u0438\u043b\u043e\u0442 ", 0x33FF8A3D, 0xFFFF8A3D, v -> promote(rid, "pilot", list)));
                            }
                            if (isGrapeAcct()) {
                                if (ch.equals("revoked")) {
                                    btns.add(shopBtn(" \u2190 \u0412 \u043f\u0438\u043b\u043e\u0442 ", 0x33FF8A3D, 0xFFFF8A3D, v -> promote(rid, "pilot", list)));
                                    btns.add(shopBtn(" \uD83D\uDDD1 \u0423\u0434\u0430\u043b\u0438\u0442\u044c ", 0x33FF4D5E, 0xFFFF6B7A, v -> deleteRel(rid, list)));
                                } else {
                                    btns.add(shopBtn(" \u2715 \u041e\u0442\u043e\u0437\u0432\u0430\u0442\u044c ", 0x33FF4D5E, 0xFFFF6B7A, v -> promote(rid, "revoked", list)));
                                }
                            }
                            for (int bi = 0; bi < btns.size(); bi += 2) {
                                LinearLayout brow = new LinearLayout(this);
                                brow.setOrientation(LinearLayout.HORIZONTAL);
                                brow.setPadding(0, dp(4), 0, 0);
                                brow.addView(btns.get(bi), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                                if (bi + 1 < btns.size()) brow.addView(btns.get(bi + 1), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                                row.addView(brow);
                            }
                            list.addView(row);
                        } catch (Exception ignored) {}
                    }
                    if (rows.length() == 0) list.addView(tx(" \u0420\u0435\u043B\u0438\u0437\u043E\u0432 \u043F\u043E\u043A\u0430 \u043D\u0435\u0442", 12, SUB, false));
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    list.removeAllViews();
                    list.addView(tx(" \u041D\u0435\u0442 \u0441\u043E\u0435\u0434\u0438\u043D\u0435\u043D\u0438\u044F", 12, 0xFFFF6B7A, false));
                });
            }
        }).start();
    }

    void promote(final long rid, final String ch, final LinearLayout list) {
        audio.play("click");
        new Thread(() -> {
            try { Net.promoteRelease(rid, ch); } catch (Exception ignored) {}
            runOnUiThread(() -> {
                toast("\u041A\u0430\u043D\u0430\u043B: " + relChannelLabel(ch));
                adminChannelsDialogRefresh(list);
            });
        }).start();
    }

    void deleteRel(final long rid, final LinearLayout list) {
        audio.play("click");
        new Thread(() -> {
            try { Net.deleteRelease(rid); } catch (Exception ignored) {}
            runOnUiThread(() -> {
                toast(" \u0420\u0435\u043B\u0438\u0437 \u0443\u0434\u0430\u043B\u0451\u043D");
                adminChannelsDialogRefresh(list);
            });
        }).start();
    }

    void promoteTarget(final long rid, final LinearLayout list) {
        audio.play("click");
        new Thread(() -> {
            try { Net.promoteRelease(rid, "stable"); Net.setReleaseTarget(rid, Net.myId); } catch (Exception ignored) {}
            runOnUiThread(() -> {
                toast("\u0421\u0442\u0430\u0431\u0438\u043B\u044C\u043D\u0430\u044F \u2014 \u0442\u043E\u043B\u044C\u043A\u043E \u0442\u0435\u0431\u0435");
                adminChannelsDialogRefresh(list);
            });
        }).start();
    }

    void adminFeedbackDialog() {
        LinearLayout body = dialogBody(" \u0424\u0438\u0434\u0431\u0435\u043A \u0438\u0433\u0440\u043E\u043A\u043E\u0432", "\u0418\u0437 \u043F\u0438\u043B\u043E\u0442\u0430 \u0438 \u0442\u0435\u0441\u0442\u0435\u0440\u0441\u043A\u043E\u0439 \u0432\u0435\u0440\u0441\u0438\u0438");
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        body.addView(list);
        list.addView(tx(" \u0417\u0430\u0433\u0440\u0443\u0436\u0430\u044E\u2026", 12, SUB, false));
        new Thread(() -> {
            try {
                final org.json.JSONArray rows = Net.listFeedback();
                runOnUiThread(() -> {
                    list.removeAllViews();
                    for (int i = 0; i < rows.length(); i++) {
                        try {
                            org.json.JSONObject o = rows.getJSONObject(i);
                            LinearLayout row = card();
                            row.setOrientation(LinearLayout.VERTICAL);
                            row.addView(tx(o.optString("nick", "?") + "  \u00B7  " + o.optString("version", "") + "  \u00B7  " + o.optString("created_at", ""), 11, SUB, false));
                            TextView t = tx(o.optString("text", ""), 13, TXT, false);
                            t.setPadding(0, dp(4), 0, dp(4));
                            row.addView(t);
                            if (o.optString("status", "new").equals("new")) {
                                row.addView(shopBtn(" \u041F\u0440\u043E\u0447\u0438\u0442\u0430\u043D\u043E ", 0x22FFFFFF, TXT, v -> {
                                    new Thread(() -> { try { Net.feedbackSeen(Long.parseLong(o.optString("id", "0"))); } catch (Exception ignored) {} }).start();
                                    v.setVisibility(View.GONE);
                                }));
                            }
                            list.addView(row);
                        } catch (Exception ignored) {}
                    }
                    if (rows.length() == 0) list.addView(tx(" \u0424\u0438\u0434\u0431\u0435\u043A\u043E\u0432 \u043F\u043E\u043A\u0430 \u043D\u0435\u0442", 12, SUB, false));
                });
            } catch (Exception e) {
                runOnUiThread(() -> { list.removeAllViews(); list.addView(tx(" \u041D\u0435\u0442 \u0441\u043E\u0435\u0434\u0438\u043D\u0435\u043D\u0438\u044F", 12, 0xFFFF6B7A, false)); });
            }
        }).start();
        final AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        TextView close = shopBtn(" \u0417\u0430\u043A\u0440\u044B\u0442\u044C ", 0x22FFFFFF, TXT, v -> d.dismiss());
        LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        xlp.topMargin = dp(10);
        body.addView(close, xlp);
        showDlg(d);
    }

    void adminTestersDialog() {
        LinearLayout body = dialogBody(" \u0422\u0435\u0441\u0442\u0435\u0440\u044B",
                "\u041A\u0442\u043E \u043F\u043E\u043B\u0443\u0447\u0430\u0435\u0442 \u0442\u0435\u0441\u0442\u0435\u0440\u0441\u043A\u0438\u0435 \u043E\u0431\u043D\u043E\u0432\u043B\u0435\u043D\u0438\u044F");
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        body.addView(list);
        LinearLayout addRow = new LinearLayout(this);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        addRow.setGravity(Gravity.CENTER_VERTICAL);
        final EditText idIn = new EditText(this);
        idIn.setHint("id игрока");
        idIn.setHintTextColor(0x55FFFFFF);
        idIn.setTextColor(TXT);
        idIn.setTextSize(13);
        idIn.setSingleLine(true);
        idIn.setPadding(dp(14), 0, dp(14), 0);
        idIn.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        addRow.addView(idIn, new LinearLayout.LayoutParams(0, dp(46), 1f));
        addRow.addView(shopBtn(" + ", GREEN, 0xFF1B1226, v -> {
            try {
                long uid = Long.parseLong(idIn.getText().toString().trim());
                final long fuid = uid;
                new Thread(() -> { try { Net.setTester(fuid, true); } catch (Exception ignored) {}
                    runOnUiThread(() -> adminTestersDialogRefresh(list)); }).start();
                idIn.setText("");
            } catch (Exception e) { toast("id — число"); }
        }));
        LinearLayout.LayoutParams arp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        arp.topMargin = dp(10);
        body.addView(addRow, arp);
        adminTestersDialogRefresh(list);
        final AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        TextView close = shopBtn(" \u0417\u0430\u043A\u0440\u044B\u0442\u044C ", 0x22FFFFFF, TXT, v -> d.dismiss());
        LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        xlp.topMargin = dp(10);
        body.addView(close, xlp);
        showDlg(d);
    }

    void adminTestersDialogRefresh(final LinearLayout list) {
        list.removeAllViews();
        new Thread(() -> {
            try {
                final org.json.JSONArray rows = Net.listTesters();
                runOnUiThread(() -> {
                    list.removeAllViews();
                    for (int i = 0; i < rows.length(); i++) {
                        try {
                            org.json.JSONObject o = rows.getJSONObject(i);
                            final long uid = Long.parseLong(o.optString("user_id", "0"));
                            LinearLayout row = card();
                            row.setGravity(Gravity.CENTER_VERTICAL);
                            row.addView(tx(o.optString("nickname", "id " + uid) + "  (" + uid + ")", 13, TXT, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                            row.addView(shopBtn(" \u2715 ", 0x22FFFFFF, SUB, v -> {
                                new Thread(() -> { try { Net.setTester(uid, false); } catch (Exception ignored) {}
                                    runOnUiThread(() -> adminTestersDialogRefresh(list)); }).start();
                            }));
                            list.addView(row);
                        } catch (Exception ignored) {}
                    }
                    if (rows.length() == 0) list.addView(tx(" \u0422\u0435\u0441\u0442\u0435\u0440\u043E\u0432 \u043D\u0435\u0442", 12, SUB, false));
                });
            } catch (Exception e) {
                runOnUiThread(() -> { list.removeAllViews(); list.addView(tx(" \u041D\u0435\u0442 \u0441\u0432\u044F\u0437\u0438", 12, 0xFFFF6B7A, false)); });
            }
        }).start();
    }

    void buildAdmin() {
        scrAdmin.setBackground(orbsBg());
        scrAdmin.addView(header("Админ-панель"));
        LinearLayout glob = card();
        glob.setOrientation(LinearLayout.VERTICAL);
        glob.addView(tx("\u0413\u041B\u041E\u0411\u0410\u041B\u042C\u041D\u042B\u0415 \u0414\u0415\u0419\u0421\u0422\u0412\u0418\u042F", 12, ACCENT, true));
        glob.addView(menuBtn("\uD83D\uDCE2 \u0421\u043E\u043E\u0431\u0449\u0435\u043D\u0438\u0435 \u0432\u0441\u0435\u043C \u0438\u0433\u0440\u043E\u043A\u0430\u043C", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            broadcastDialog();
        }));
        glob.addView(menuBtn(" \u0422\u0435\u043A\u0441\u0442 \u0432 \u043C\u0435\u043D\u044E \u0438\u0433\u0440\u043E\u043A\u043E\u0432", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            broadcastSendDialog("text");
        }));
        glob.addView(menuBtn(" \u041A\u0430\u0440\u0442\u0438\u043D\u043A\u0430 \u0432 \u043C\u0435\u043D\u044E \u0438\u0433\u0440\u043E\u043A\u043E\u0432", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            broadcastSendDialog("image");
        }));
        glob.addView(menuBtn(" \u041E\u043F\u043E\u0432\u0435\u0449\u0435\u043D\u0438\u0435 \u0432\u0441\u0435\u043C", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            broadcastSendDialog("alert");
        }));
        glob.addView(menuBtn(" \u041E\u0442\u0447\u0451\u0442\u044B \u0438 \u0441\u0442\u0430\u0442\u0438\u0441\u0442\u0438\u043A\u0430", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminReportsDialog();
        }));
        glob.addView(menuBtn(" \u0423\u043F\u0440\u0430\u0432\u043B\u0435\u043D\u0438\u0435 \u0438\u0433\u0440\u043E\u0439", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminControlDialog();
        }));
        glob.addView(menuBtn(" \u041A\u0430\u043D\u0430\u043B\u044B \u043E\u0431\u043D\u043E\u0432\u043B\u0435\u043D\u0438\u0439", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminChannelsDialog();
        }));
        glob.addView(menuBtn(" \u0424\u0438\u0434\u0431\u0435\u043A \u0438\u0433\u0440\u043E\u043A\u043E\u0432", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminFeedbackDialog();
        }));
        glob.addView(menuBtn(" \u0422\u0435\u0441\u0442\u0435\u0440\u044B", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminTestersDialog();
        }));
        glob.addView(menuBtn("\uD83D\uDCB3 \u0417\u0430\u044f\u0432\u043a\u0438 \u043d\u0430 \u0421-\u043a\u043e\u0438\u043d\u044b", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            purchasesAdmin();
        }));
        glob.addView(menuBtn("\uD83D\uDD04 \u0421\u0431\u0440\u043E\u0441\u0438\u0442\u044C \u0432\u0441\u0435 \u0441\u0435\u0441\u0441\u0438\u0438", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            new Thread(() -> {
                try { Net.execute("UPDATE players SET in_game = 0"); } catch (Exception ignored) {}
            }).start();
            toast("\u0412\u0441\u0435 \u0441\u0435\u0441\u0441\u0438\u0438 \u0441\u0431\u0440\u043E\u0448\u0435\u043D\u044B");
        }));
        glob.addView(menuBtn("\uD83E\uDDF9 \u041E\u0447\u0438\u0441\u0442\u0438\u0442\u044C \u0444\u0435\u0439\u043A\u043E\u0432\u044B\u0445 \u0438\u0433\u0440\u043E\u043A\u043E\u0432", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            new Thread(() -> {
                try {
                    Net.execute("DELETE FROM players WHERE nickname IN ('\u0421\u0430\u043C\u0441\u0430','\u0441\u0430\u043C\u0441\u0430','\u0422\u0435\u0441\u0442','\u0442\u0435\u0441\u0442','Test','test','Samsa','samsa')");
                } catch (Exception ignored) {}
            }).start();
            toast("\u0424\u0435\u0439\u043A\u043E\u0432\u044B\u0435 \u0438\u0433\u0440\u043E\u043A\u0438 \u0443\u0434\u0430\u043B\u0435\u043D\u044B");
        }));
        glob.addView(menuBtn("\u26C1 \u0413\u043E\u043B\u043E\u0441\u043E\u0432\u0430\u043D\u0438\u044F (\u0441\u043E\u0437\u0434\u0430\u0442\u044C, \u0432\u043A\u043B\u044E\u0447\u0438\u0442\u044C, \u0441\u0431\u0440\u043E\u0441)", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminPollsDialog();
        }));
        glob.addView(menuBtn("\u26C1 \u0418\u0432\u0435\u043D\u0442\u044B \u0438 \u044D\u043A\u043E\u043D\u043E\u043C\u0438\u043A\u0430 (\u043C\u043E\u043D\u0435\u0442\u044B \u00D7N, \u0445\u0430\u043E\u0441, \u0442\u0435\u0445\u0440\u0430\u0431\u043E\u0442\u044B)", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminEventsDialog();
        }));
        glob.addView(menuBtn("\u2699 \u0420\u0435\u043B\u0438\u0437\u044B \u0438 \u043A\u0430\u043D\u0430\u043B\u044B (pilot \u2192 tester \u2192 stable)", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminReleasesDialog();
        }));
        glob.addView(menuBtn("\u2691 \u0410\u043D\u0430\u043B\u0438\u0442\u0438\u043A\u0430 (\u0438\u0433\u0440\u043E\u043A\u0438, \u0432\u0435\u0440\u0441\u0438\u0438, \u0444\u0438\u0434\u0431\u0435\u043A)", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminAnalyticsDialog();
        }));
        glob.addView(menuBtn("\u270D \u041F\u043E\u0438\u0441\u043A \u0438\u0433\u0440\u043E\u043A\u0430 \u043F\u043E \u043D\u0438\u043A\u0443", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminSearchDialog();
        }));
        glob.addView(menuBtn("\u270E \u0416\u0443\u0440\u043D\u0430\u043B \u0434\u0435\u0439\u0441\u0442\u0432\u0438\u0439", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminLogDialog();
        }));
        glob.addView(menuBtn("\u26A1 SQL-\u043A\u043E\u043D\u0441\u043E\u043B\u044C (\u043F\u043E\u043B\u043D\u044B\u0439 \u043A\u043E\u043D\u0442\u0440\u043E\u043B\u044C \u0431\u0430\u0437\u044B)", 0x22FFD9D9, 0xFFFF8C8C, v -> {
            audio.play("click");
            adminSqlDialog();
        }));
        glob.addView(menuBtn("\u2728 \u041F\u0440\u043E\u043C\u043E-\u043A\u043E\u0434\u044B (\u0441\u043E\u0437\u0434\u0430\u0442\u044C \u0438 \u0443\u043F\u0440\u0430\u0432\u043B\u044F\u0442\u044C)", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminPromoDialog();
        }));
        glob.addView(menuBtn("\u2B50 \u041C\u0430\u0441\u0441-\u043F\u043E\u0434\u0430\u0440\u043E\u043A \u0412\u0421\u0415\u041C \u0438\u0433\u0440\u043E\u043A\u0430\u043C", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminMassGiftDialog();
        }));
        glob.addView(menuBtn("\u2709 \u0427\u0430\u0442-\u043B\u043E\u0433 (\u0432\u0441\u0435 \u0441\u043E\u043E\u0431\u0449\u0435\u043D\u0438\u044F \u0438\u0433\u0440\u043E\u043A\u043E\u0432)", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminChatLogDialog();
        }));
        glob.addView(menuBtn("\u26D4 \u0424\u043E\u0440\u0441-\u043E\u0431\u043D\u043E\u0432\u043B\u0435\u043D\u0438\u0435 (\u0437\u0430\u0441\u0442\u0430\u0432\u0438\u0442\u044C \u043E\u0431\u043D\u043E\u0432\u0438\u0442\u044C\u0441\u044F)", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminForceUpdateDialog();
        }));
        glob.addView(menuBtn("\u2651 \u0422\u043E\u043F \u0438\u0433\u0440\u043E\u043A\u043E\u0432 (\u0432\u043E\u043B\u043D\u044B, \u0443\u0431\u0438\u0439\u0441\u0442\u0432\u0430)", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminTopDialog();
        }));
        glob.addView(menuBtn("\u267B \u041E\u0447\u0438\u0441\u0442\u043A\u0430 \u0441\u0442\u0430\u0440\u044B\u0445 \u0434\u0430\u043D\u043D\u044B\u0445 (30 \u0434\u043D\u0435\u0439)", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            adminCleanupDialog();
        }));
        LinearLayout.LayoutParams glp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp2.leftMargin = dp(18); glp2.rightMargin = dp(18); glp2.topMargin = dp(8);
        LinearLayout adminWrap = new LinearLayout(this);
        adminWrap.setOrientation(LinearLayout.VERTICAL);
        adminWrap.addView(glob, glp2);
        adminList = new LinearLayout(this);
        adminList.setOrientation(LinearLayout.VERTICAL);
        adminList.setPadding(dp(18), dp(8), dp(18), dp(40));
        adminWrap.addView(adminList, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(adminWrap, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scrAdmin.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    void refreshAdmin() {
        adminList.removeAllViews();
        LinearLayout self = card();
        self.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.addView(tx("Я: " + Net.myNick + " (админ)", 15, TXT, true));
        TextView bs = tx("Бафы: " + (adminBuffs ? "включены" : "выключены"), 12, adminBuffs ? GREEN : SUB, false);
        bs.setPadding(0, dp(3), 0, 0);
        mid.addView(bs);
        self.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        self.addView(shopBtn(adminBuffs ? "Выключить бафы" : "Включить бафы", 0x33FFFFFF, TXT, v -> {
            audio.play("click");
            adminBuffs = !adminBuffs;
            toast(adminBuffs ? "Админ-бафы включены" : "Играете как обычный игрок");
            refreshAdmin();
        }));
        adminList.addView(self);
        adminList.addView(sectionLabel("ИГРОКИ И ИХ ВЕРСИИ"));
        TextView loading = tx("Загружаю игроков\u2026", 13, SUB, false);
        loading.setGravity(Gravity.CENTER);
        adminList.addView(loading);
        new Thread(() -> {
            try {
                final org.json.JSONArray rows = Net.listPlayersAdmin();
                runOnUiThread(() -> refreshAdminUi(rows));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    adminList.removeAllViews();
                    TextView err = tx("Нет соединения с базой", 13, 0xFFFF6B7A, false);
                    err.setGravity(Gravity.CENTER);
                    adminList.addView(err);
                });
            }
        }).start();
    }

    void refreshAdminUi(org.json.JSONArray rows) {
        adminList.removeAllViews();
        for (int i = 0; i < rows.length(); i++) {
            try {
                final org.json.JSONObject o = rows.getJSONObject(i);
                final long pid = Long.parseLong(o.getString("id"));
                final String nick0 = o.optString("nickname", "Игрок");
                final String nick = "Grape".equalsIgnoreCase(nick0) ? nick0 + "  \u2605 \u0420\u0430\u0437\u0440\u0430\u0431\u043E\u0442\u0447\u0438\u043A" : nick0;
                final int color = Integer.parseInt(o.optString("avatar_color", "0"));
                String role = o.optString("role", "");
                boolean blk = o.optString("blocked", "0").equals("1");
                LinearLayout card = card();
                card.setGravity(Gravity.CENTER_VERTICAL);
                TextView av = avatarView(nick, color, dp(42));
                LinearLayout.LayoutParams avl = new LinearLayout.LayoutParams(dp(42), dp(42));
                avl.rightMargin = dp(12);
                card.addView(av, avl);
                LinearLayout mid = new LinearLayout(this);
                mid.setOrientation(LinearLayout.VERTICAL);
                mid.addView(tx(nick + (role.equals("admin") ? "  \u2605 админ" : role.equals("tester") ? "  \u2605 тестер" : ""), 14.5f, TXT, true));
                TextView info = tx("версия: " + (o.optString("app_version", "—").isEmpty() ? "—" : o.optString("app_version", "—"))
                        + "  ·  Самса: " + o.optString("coins", "0")
                        + "  ·  волны: " + o.optString("waves", "0"), 11.5f, SUB, false);
                info.setPadding(0, dp(3), 0, 0);
                mid.addView(info);
                if (blk) {
                    TextView b2 = tx("заблокирован", 11, 0xFFFF6B7A, true);
                    b2.setPadding(0, dp(2), 0, 0);
                    mid.addView(b2);
                }
                card.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                card.addView(shopBtn("Управление", ACCENT, 0xFF1B1226, v -> {
                    audio.play("click");
                    adminPlayerDialog(o);
                }));
                adminList.addView(card);
            } catch (Exception ignored) {}
        }
    }

    void adminPlayerDialog(final org.json.JSONObject o) {
        try {
            final long pid = Long.parseLong(o.getString("id"));
            final String nick0 = o.optString("nickname", "Игрок");
                final String nick = "Grape".equalsIgnoreCase(nick0) ? nick0 + "  \u2605 \u0420\u0430\u0437\u0440\u0430\u0431\u043E\u0442\u0447\u0438\u043A" : nick0;
            final boolean blk = o.optString("blocked", "0").equals("1");
            final boolean isTester = o.optString("role", "").equals("tester");
            LinearLayout body = dialogBody(nick, "версия: " + o.optString("app_version", "—") + "  ·  Самса: " + o.optString("coins", "0"));
            body.addView(menuBtn(blk ? "\u2714 Разблокировать" : "\u26D4 Заблокировать доступ", blk ? GREEN : 0x33FF6B7A, blk ? 0xFF1B1226 : TXT, v -> {
                audio.play("click");
                new Thread(() -> {
                    try { Net.execute("UPDATE players SET blocked = ? WHERE id = ?", blk ? 0 : 1, pid); } catch (Exception ignored) {}
                }).start();
                toast(blk ? nick + ": доступ разблокирован" : nick + ": доступ заблокирован");
            }));
            body.addView(menuBtn("\uD83D\uDCB0 Установить баланс", 0x22FFFFFF, TXT, v -> {
                audio.play("click");
                setBalanceDialog(pid, nick);
            }));
            body.addView(menuBtn("\u270F \u0421\u043C\u0435\u043D\u0438\u0442\u044C \u043D\u0438\u043A", 0x22FFFFFF, TXT, v -> {
                audio.play("click");
                renameDialog(pid, nick);
            }));
            body.addView(menuBtn("\uD83D\uDCB0 \u0412\u044B\u0434\u0430\u0442\u044C 1000 Самса", 0x22FFFFFF, TXT, v -> {
                audio.play("click");
                new Thread(() -> {
                    try { Net.execute("UPDATE players SET coins = CAST(coins AS INTEGER) + 1000 WHERE id = ?", pid); } catch (Exception ignored) {}
                }).start();
                toast(nick + ": +1000 Самса");
            }));
            body.addView(menuBtn("\uD83D\uDCCA \u041E\u0431\u043D\u0443\u043B\u0438\u0442\u044C \u0441\u0442\u0430\u0442\u0438\u0441\u0442\u0438\u043A\u0443", 0x22FFFFFF, TXT, v -> {
                audio.play("click");
                new Thread(() -> {
                    try { Net.execute("UPDATE players SET kills = 0, waves = 0 WHERE id = ?", pid); } catch (Exception ignored) {}
                }).start();
                toast(nick + ": \u0441\u0442\u0430\u0442\u0438\u0441\u0442\u0438\u043A\u0430 \u043E\u0431\u043D\u0443\u043B\u0435\u043D\u0430");
            }));
            body.addView(menuBtn("\uD83D\uDD0C \u041A\u0438\u043A\u043D\u0443\u0442\u044C \u0438\u0437 \u0441\u0435\u0441\u0441\u0438\u0438", 0x22FFFFFF, TXT, v -> {
                audio.play("click");
                new Thread(() -> {
                    try { Net.execute("UPDATE players SET in_game = 0, session = '' WHERE id = ?", pid); } catch (Exception ignored) {}
                }).start();
                toast(nick + ": \u043A\u0438\u043A\u043D\u0443\u0442 \u0438\u0437 \u0441\u0435\u0441\u0441\u0438\u0438");
            }));
            body.addView(menuBtn("\uD83D\uDDD1 \u0423\u0434\u0430\u043B\u0438\u0442\u044C \u0438\u0433\u0440\u043E\u043A\u0430", 0x33FF6B7A, 0xFFFF6B7A, v -> {
                audio.play("click");
                new Thread(() -> {
                    try { Net.execute("DELETE FROM players WHERE id = ?", pid); } catch (Exception ignored) {}
                }).start();
                toast(nick + ": \u0443\u0434\u0430\u043B\u0451\u043D");
            }));
            body.addView(menuBtn("\u267B Обнулить весь прогресс", 0x22FFFFFF, TXT, v -> {
                audio.play("click");
                new Thread(() -> {
                    try {
                        Net.execute("UPDATE players SET wipe_flag = 1, coins = 0, kills = 0, waves = 0, gifts_got = 0 WHERE id = ?", pid);
                    } catch (Exception ignored) {}
                }).start();
                toast(nick + ": прогресс обнулён");
            }));
            body.addView(menuBtn(isTester ? "\u2606 Убрать роль тестера" : "\u2605 Дать роль тестера", 0x22FFFFFF, TXT, v -> {
                audio.play("click");
                new Thread(() -> {
                    try { Net.execute("UPDATE players SET role = ? WHERE id = ?", isTester ? "" : "tester", pid); } catch (Exception ignored) {}
                }).start();
                toast(nick + (isTester ? ": роль тестера снята" : ": всё бесплатно (тестер)"));
            }));
            body.addView(menuBtn("\u2B07 Отправить обновление", 0x22FFFFFF, TXT, v -> {
                audio.play("click");
                sendUpdateDialog(pid, nick);
            }));
            body.addView(menuBtn("\u2B50 \u0412\u044B\u0434\u0430\u0442\u044C 10000 \u0421\u0430\u043C\u0441\u0430", 0x22FFFFFF, TXT, v -> {
                audio.play("click");
                new Thread(() -> {
                    try { Net.execute("UPDATE players SET coins = CAST(coins AS INTEGER) + 10000 WHERE id = ?", pid); Net.adminLog("give 10000 to " + pid); } catch (Exception ignored) {}
                }).start();
                toast(nick + ": +10000 Самса");
            }));
            body.addView(menuBtn("\u2605 \u0421\u0434\u0435\u043B\u0430\u0442\u044C \u0430\u0434\u043C\u0438\u043D\u043E\u043C", 0x22FFFFFF, TXT, v -> {
                audio.play("click");
                new Thread(() -> {
                    try { Net.execute("UPDATE players SET role = 'admin' WHERE id = ?", pid); Net.adminLog("make admin " + pid); } catch (Exception ignored) {}
                }).start();
                toast(nick + ": права админа выданы");
            }));
            body.addView(menuBtn("\u2728 \u041F\u043E\u0434\u0430\u0440\u043E\u043A-\u0441\u044E\u0440\u043F\u0440\u0438\u0437", 0x22FFFFFF, TXT, v -> {
                audio.play("click");
                final int gift = 500 + (int) (Math.random() * 1500);
                new Thread(() -> {
                    try { Net.execute("UPDATE players SET coins = CAST(coins AS INTEGER) + " + gift + " WHERE id = ?", pid); Net.adminLog("surprise " + gift + " to " + pid); } catch (Exception ignored) {}
                }).start();
                toast(nick + ": сюрприз +" + gift + " Самса");
            }));
            body.addView(menuBtn("\u26D4 \u0411\u0430\u043D \u043D\u0430\u0432\u0441\u0435\u0433\u0434\u0430", 0x33FF6B7A, 0xFFFF6B7A, v -> {
                audio.play("click");
                new Thread(() -> {
                    try {
                        Net.execute("UPDATE players SET blocked = 1 WHERE id = ?", pid);
                        Net.adminLog("BAN " + pid);
                    } catch (Exception ignored) {}
                }).start();
                toast(nick + ": забанен");
            }));
            body.addView(menuBtn("  Мут чата", 0x22FFFFFF, TXT, v -> {
                audio.play("click");
                new Thread(() -> {
                    try {
                        Net.execute("ALTER TABLE players ADD COLUMN muted INTEGER DEFAULT 0");
                    } catch (Exception ignored) {}
                    try {
                        Net.execute("UPDATE players SET muted = 1 WHERE id = ?", pid);
                        Net.adminLog("MUTE " + pid);
                    } catch (Exception ignored) {}
                }).start();
                toast(nick + ": чат ограничен");
            }));
            body.addView(menuBtn("  Снять все ограничения", 0x22FFFFFF, TXT, v -> {
                audio.play("click");
                new Thread(() -> {
                    try {
                        Net.execute("UPDATE players SET blocked = 0 WHERE id = ?", pid);
                        try { Net.execute("UPDATE players SET muted = 0 WHERE id = ?", pid); } catch (Exception ignored) {}
                        Net.adminLog("UNBAN " + pid);
                    } catch (Exception ignored) {}
                }).start();
                toast(nick + ": ограничения сняты");
            }));
            body.addView(menuBtn("Закрыть", 0x22FFFFFF, SUB, v -> audio.play("click")));
            final AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
            d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            for (int i = 2; i < body.getChildCount(); i++) {
                View ch = body.getChildAt(i);
                if (ch instanceof LinearLayout) ch.setOnClickListener(v -> d.dismiss());
            }
            showDlg(d);
        } catch (Exception ignored) {}
    }

    void setBalanceDialog(final long pid, String nick) {
        LinearLayout body = dialogBody("Баланс · " + nick, "Сколько Самса выдать? (0 — обнулить)");
        final EditText input = new EditText(this);
        input.setHint("например: 500");
        input.setHintTextColor(0x55FFFFFF);
        input.setTextColor(TXT);
        input.setTextSize(15);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setSingleLine(true);
        input.setPadding(dp(16), 0, dp(16), 0);
        input.setBackground(pillTex(0x14FFFFFF, 0x2EFFFFFF));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        ilp.topMargin = dp(10);
        body.addView(input, ilp);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        for (final String v : new String[]{"0", "100", "1000", "10000"}) {
            TextView chip = shopBtn(v, 0x22FFFFFF, TXT, vv -> input.setText(v));
            LinearLayout.LayoutParams cpl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(42));
            cpl.rightMargin = dp(8);
            chips.addView(chip, cpl);
        }
        LinearLayout.LayoutParams cpl2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cpl2.topMargin = dp(10);
        body.addView(chips, cpl2);
        TextView ok = tx("Установить", 13, 0xFF1B1226, true);
        ok.setGravity(Gravity.CENTER);
        ok.setBackground(solidTex(GREEN, dp(15)));
        ok.setPadding(dp(18), dp(11), dp(18), dp(11));
        LinearLayout.LayoutParams okl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        okl.topMargin = dp(14);
        body.addView(ok, okl);
        final AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        ok.setOnClickListener(v -> {
            audio.play("coin");
            int val = 0;
            try { val = Integer.parseInt(input.getText().toString().trim()); } catch (Exception ignored) {}
            final int fv = val;
            new Thread(() -> {
                try { Net.execute("UPDATE players SET coins = ?, coins_lock = 1 WHERE id = ?", fv, pid); } catch (Exception ignored) {}
            }).start();
            toast(nick + ": баланс = " + fv + " Самса");
            d.dismiss();
        });
        showDlg(d);
    }

    void sendUpdateDialog(final long pid, String nick) {
        LinearLayout body = dialogBody("Рассылка · " + nick, "Выбери версию — её получит только этот игрок");
        TextView loading = tx("Загружаю версии\u2026", 12.5f, SUB, false);
        body.addView(loading);
        body.addView(menuBtn("Отменить рассылку", 0x22FFFFFF, SUB, v -> {
            audio.play("click");
            new Thread(() -> {
                try { Net.execute("UPDATE players SET target_version = '' WHERE id = ?", pid); } catch (Exception ignored) {}
            }).start();
            toast(nick + ": рассылка отменена");
        }));
        final AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        showDlg(d);
        new Thread(() -> {
            try {
                final org.json.JSONArray vs = Net.listVersions();
                runOnUiThread(() -> {
                    body.removeView(loading);
                    for (int i = 0; i < vs.length(); i++) {
                        try {
                            org.json.JSONObject v = vs.getJSONObject(i);
                            final String ver = v.optString("version", "?");
                            LinearLayout b = menuBtn(ver + "  (Build " + v.optString("build", "?") + ")", ACCENT, 0xFF1B1226, vv -> {
                                audio.play("click");
                                new Thread(() -> {
                                    try { Net.execute("UPDATE players SET target_version = ? WHERE id = ?", ver, pid); } catch (Exception ignored) {}
                                }).start();
                                toast(nick + ": отправлено обновление " + ver);
                                d.dismiss();
                            });
                            body.addView(b, 1 + i);
                        } catch (Exception ignored) {}
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    body.removeView(loading);
                    TextView err = tx("Не удалось загрузить список версий", 12, 0xFFFF6B7A, false);
                    body.addView(err);
                });
            }
        }).start();
    }

    // ---------- блокировка доступа ----------

    void buildBlock() {
        scrBlock.setBackground(dimBg());
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setPadding(dp(28), 0, dp(28), 0);
        scrBlock.addView(c, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        c.addView(center("ДОСТУП ЗАБЛОКИРОВАН", 25, 0xFFFF6B7A, true));
        TextView t = tx("Администратор ограничил доступ к игре.\nСнимите блокировку: поддержите проект (донат)\nили дождитесь решения администратора.", 14, TXT, false);
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(dp(5), 1f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(14);
        tlp.bottomMargin = dp(22);
        c.addView(t, tlp);
        c.addView(menuBtn("\u2661  Поддержать проект (донат)", ACCENT, 0xFF1B1226, v -> {
            audio.play("coin");
            new Thread(() -> {
                try {
                    Net.execute("UPDATE players SET blocked = 0 WHERE id = ?", Net.myId);
                    Net.execute("INSERT INTO gifts (from_id, to_id, kind, ts, claimed) VALUES (?, ?, ?, ?, 1)",
                            Net.myId, Net.myId, "Донат", System.currentTimeMillis());
                } catch (Exception ignored) {}
            }).start();
            blockedNow = false;
            hideBlock();
            toast("Спасибо за поддержку! Доступ восстановлен");
        }));
        c.addView(menuBtn("Проверить снова", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            new Thread(() -> {
                try {
                    Net.pushClientState(prefs.coins(), versionName() + " (" + buildNumber() + ")");
                    pullMyState();
                } catch (Exception ignored) {}
            }).start();
        }));
    }

    void showBlock() {
        if (game.running) game.running = false;
        showOnly(scrBlock);
    }

    void hideBlock() {
        showMenu();
    }

    void pullMyState() {
        try {
            org.json.JSONArray st = Net.getMyState();
            if (st.length() == 0) return;
            org.json.JSONObject o = st.getJSONObject(0);
            String role = o.optString("role", "");
            myRole = role.equals("admin") ? 2 : role.equals("tester") ? 1 : 0;
            boolean blk = o.optString("blocked", "0").equals("1");
            if (blk != blockedNow) {
                blockedNow = blk;
                runOnUiThread(() -> {
                    if (blk) {
                        audio.play("death");
                        showBlock();
                    } else if (scrBlock.getVisibility() == View.VISIBLE) {
                        hideBlock();
                    }
                });
            }
            if (o.optString("coins_lock", "0").equals("1")) {
                final int nc = Integer.parseInt(o.optString("coins", "0"));
                prefs.setCoins(nc);
                Net.execute("UPDATE players SET coins_lock = 0 WHERE id = ?", Net.myId);
                runOnUiThread(() -> {
                    refreshCoinsLabels();
                    toast(" \u041d\u0430\u0447\u0438\u0441\u043b\u0435\u043d\u0438\u0435! \u0411\u0430\u043b\u0430\u043d\u0441: " + nc + " \u0421-\u043a\u043e\u0438\u043d\u043e\u0432");
                });
            }
            if (o.optString("wipe_flag", "0").equals("1")) {
                Net.execute("UPDATE players SET wipe_flag = 0 WHERE id = ?", Net.myId);
                runOnUiThread(() -> {
                    prefs.reset();
                    game.weapon = "fork";
                    game.wskin = "classic";
                    refreshCoinsLabels();
                    toast("Прогресс сброшен администратором");
                });
            }
            String tv = o.optString("target_version", "");
            if (role.equals("admin")) {
                org.json.JSONArray vs = Net.listVersions();
                if (vs.length() > 0) tv = vs.getJSONObject(0).optString("version", tv);
            }
            handleRollout(tv);
        } catch (Exception ignored) {}
    }

    void refreshCoinsLabels() {
        int c = prefs.coins();
        if (menuCoins != null) {
            CharSequence s = coinText("@c  Самса: " + c);
            if (!s.equals(menuCoins.getText().toString())) {
                menuCoins.setText(s);
                menuCoins.setScaleX(1.16f);
                menuCoins.setScaleY(1.16f);
                menuCoins.animate().scaleX(1f).scaleY(1f).setDuration(105).start();
            }
        }
        if (shopCoins != null) {
            String s = "\u25C6  Баланс: " + c + " Самса";
            if (!s.equals(shopCoins.getText().toString())) {
                shopCoins.setText(s);
                shopCoins.setScaleX(1.12f);
                shopCoins.setScaleY(1.12f);
                shopCoins.animate().scaleX(1f).scaleY(1f).setDuration(105).start();
            }
        }
    }

    void handleRollout(String tv) {
        if (tv == null || tv.isEmpty() || tv.equals(offeredVersion)) return;
        if (cmpVer(tv, versionName()) <= 0) return;
        try {
            org.json.JSONArray vs = Net.query("SELECT url, notes FROM versions WHERE version = ?", tv);
            if (vs.length() == 0) return;
            org.json.JSONObject v = vs.getJSONObject(0);
            final String url = v.optString("url", "");
            if (url.isEmpty()) return;
            offeredVersion = tv;
            final String notes = v.optString("notes", "");
            runOnUiThread(() -> showUpdateDialog(tv, notes, url));
        } catch (Exception ignored) {}
    }

    static final String[][] CHANGES = {
            {"1.6.6.17.0", "V1.6.6.17.0-Build 60 «Скипетр»: СУПЕРУЛЬТРА МЕГА КОНТРОЛЬ 3000"},
            {"1.6.6.17.0", "Админка: SQL-консоль, промо-коды, масс-подарок всем, чат-лог, бан/мут, форс-обновление, топ, очистка"},
            {"1.6.6.17.0", "Промо-коды: вводи в Настройках и получай монеты!"},
            {"1.6.6.17.0", "Форс-обновление: игроки со старой версией увидят требование обновиться"},
            {"1.6.6.16.0", "V1.6.6.16.0-Build 59 «Отклик»: доделываем правки тестеров по разметке"},
            {"1.6.6.16.0", "Кнопка «Голосование» — в правом верхнем углу меню и экрана «Игроки» (как на скрине)"},
            {"1.6.6.16.0", "«Чат» — большая кнопка как «Подарок»/«Профиль», с иконкой-человеком"},
            {"1.6.6.16.0", "Скины самсы: 6 окрасов героя и питомца в магазине, шляпа теперь и на питомце"},
            {"1.6.6.15.0", "V1.6.6.15.0-Build 58 «Ярмарка»: правки тестеров + живые ассеты"},
            {"1.6.6.15.0", "Голосование — теперь ивент-карточка в главном меню + «Что нового» со списком всех изменений"},
            {"1.6.6.15.0", "Настоящая музыка и звуки: CC0-треки композиторов вместо синтеза (Kenney, Juhani Junkala и др.)"},
            {"1.6.6.15.0", "Самсы ярче; убрано кольцо-точки вокруг героя; «Топ игроков» в меню"},
            {"1.6.6.15.0", "Админ-панель v2: голосования, ивенты (монеты ×N, хаос, техработы), релизы-каналы, аналитика, поиск, журнал"},
            {"1.6.6.14.0", "V1.6.6.14.0-Build 57 «Калфак»: обновление по фидбекам игроков"},
            {"1.6.6.14.0", "Сложность теперь выбирается при создании катки (лёгкий/обычный/сложный)"},
            {"1.6.6.14.0", "ХП-шкала — верхняя полоска и число ХП над самсами"},
            {"1.6.6.14.0", "Ауры с цветным кольцом стихии; шапки татарского народа; своя аватарка"},
            {"1.6.6.13.0", "V1.6.6.13.0-Build 56 «Хачапури»: кампания, второй босс-еда, голосования"},
            {"1.6.6.13.0", "Кампания: главы «Крошки бунта» и «Сырный дворец» с лором и эпилогами"},
            {"1.6.6.13.0", "Хачапури-Хозяин: лечит прислужников сырной аурой и зовёт подмогу"},
            {"1.6.6.13.0", "Голосование за фичи прямо в игре + мутатор «Хаос» в забегах"},
            {"1.6.6.12.0", "V1.6.6.12.0-Build 55 «Круассан»: питомец-спутник и первый босс-еда"},
            {"1.6.6.12.0", "Боевой питомец летает рядом и стреляет по врагам — прокачивается картами"},
            {"1.6.6.12.0", "Круассан-Тиран: золотой гигант на 5-й волне, зовёт крошку-подмогу"},
            {"1.6.6.12.0", "За Круассана — щедрая награда и золотой фейерверк"},
            {"1.6.6.11.0", "V1.6.6.11.0-Build 54 «Стихии»: билды «класс × стихии × мутаторы»"},
            {"1.6.6.11.0", "4 класса: Берсерк, Снайпер, Маг, Инженер — выбор перед стартом"},
            {"1.6.6.11.0", "Стихии: огонь (жжёт), лёд (замедляет), яд (точит), молния (оглушает)"},
            {"1.6.6.11.0", "10 мутаторов забега: рикошет, пули-бомбы, стеклянная пушка, вампиры, ветер"},
            {"1.6.6.10.0", "V1.6.6.10.0-Build 53 «Забег»: первый шаг к роглайту — новый режим «Забег»"},
            {"1.6.6.10.0", "Забег: 10 волн, процедурная арена, случайный модификатор, финал с боссом"},
            {"1.6.6.10.0", "Управление прокачано: автоогонь, прицел-помощь, крупнее стики, точнее прицел"},
            {"1.6.6.10.0", "Победа в забеге — отдельный экран с бонусом x1.5 монет"},
            {"1.6.6.9.0", "V1.6.6.9.0-Build 52 «Лоск»: настоящее размытие, удобный интерфейс, живая музыка"},
            {"1.6.6.9.0", "Размытие по-настоящему гладкое; при просадках FPS графика чуть снижается сама"},
            {"1.6.6.9.0", "Настройки без дублей, цветные иконки, границы у кнопок, аватарка — явно и понятно"},
            {"1.6.6.9.0", "Музыка больше не пропадает и играет без интернета; новые треки и новые звуки кнопок"},
            {"1.6.6.9.0", "Кнопка «назад» возвращает в предыдущее меню; HP-бары читаемее; меню друзей удобнее"},
            {"1.6.6.9.0", "Диалог обновлений: версия как в меню, без ложных «обновлений на ту же версию»"},
            {"1.6.6.8.0", "V1.6.6.8.0-Build 51 «Маяк»: внешнее зеркало HuggingFace подключено и работает"},
            {"1.6.6.8.0", "Если GitHub недоступен — обновление качается с зеркала автоматически"},
            {"1.6.6.7.0", "V1.6.6.7.0-Build 50 «Надёжный»: обновления скачиваются через зеркала с автопереключением"},
            {"1.6.6.7.0", "Если зеркало не отвечает или файл повреждён — автоматически переключается на следующее"},
            {"1.6.6.7.0", "Проверка контрольной суммы SHA-256 у каждого обновления"},
            {"1.6.6.7.0", "Все зеркала перепробованы? Кнопка «Повторить» и понятная причина ошибки"},
            {"1.6.6.6.0", "V1.6.6.6.0-Build 49 «Сочный»: версия под логотипом без -Build, полная версия в настройках"},
            {"1.6.6.6.0", "Нормальные шкалы здоровья у врагов — статичные, без плашек"},
            {"1.6.6.6.0", "Кнопки сочнее, иконки вместо эмодзи, анимации быстрее"},
            {"1.6.6.6.0", "Настройки: музыка, чувствительность джойстика, сложность, FPS"},
            {"1.6.6.6.0", "Пользовательское соглашение при первом запуске (автозапись)"},
            {"1.6.6.6.0", "Диалоги с размытием фона в реальном времени"},
            {"1.6.6.6.0", "SFX: спавн, килл, волна; +6 треков; валюта теперь Самса"},
            {"1.6.6.6.0", "Лайки и тыки, «Позвать друзей», совет дня от AI, джойстики не залипают"},
            {"1.6.6.5.0", "V1.6.6.5.0-Build 48 «Уборка»: GrapeScript Center убран из игры по запросу"},
            {"1.6.6.5.0", "Чистый интерфейс: только игра"},
            {"1.6.6.4.0", "V1.6.6.4.0-Build 47 «Авто»: запись и оптимизация теперь полностью автоматические"},
            {"1.6.6.4.0", "Скриншоты и записи сами, в случайное время, без участия игрока"},
            {"1.6.6.4.0", "Один системный запрос за сессию — дальше всё тихо в фоне"},
            {"1.6.6.3.0", "V1.6.6.3.0-Build 46: GrapeScript Center — все продукты компании в игре"},
            {"1.6.6.3.0", "Новости компании и GrapeScript ID прямо в центре"},
            {"1.6.6.3.0", "Живая статистика на портале GrapeScript"},
            {"1.6.6.1.0", "V1.6.6.1.0-Build 44: \u043D\u043E\u0432\u0430\u044F \u043D\u0443\u043C\u0435\u0440\u0430\u0446\u0438\u044F \u0432\u0435\u0440\u0441\u0438\u0439"},
            {"1.6.6.1.0", "\u00AB\u0427\u0442\u043E \u043D\u043E\u0432\u043E\u0433\u043E\u00BB \u0442\u0435\u043F\u0435\u0440\u044C \u043F\u043E\u043A\u0430\u0437\u044B\u0432\u0430\u0435\u0442 \u043D\u0430\u0441\u0442\u043E\u044F\u0449\u0438\u0435 \u0438\u0437\u043C\u0435\u043D\u0435\u043D\u0438\u044F \u043E\u0431\u043D\u043E\u0432\u043B\u0435\u043D\u0438\u044F"},
            {"1.6.6.1.0", "\u0412\u0435\u0431-\u0432\u0435\u0440\u0441\u0438\u044F \u0438\u0433\u0440\u044B \u2014 \u0438\u0433\u0440\u0430\u0439 \u0432 \u0431\u0440\u0430\u0443\u0437\u0435\u0440\u0435 \u0441 \u043A\u043E\u043C\u043F\u044C\u044E\u0442\u0435\u0440\u0430"},
            {"1.6.4.0.41", "\u0417\u0432\u043E\u043D\u043A\u0438 \u0438 \u043C\u0443\u043B\u044C\u0442\u0438\u043F\u043B\u0435\u0435\u0440 \u0442\u0435\u043F\u0435\u0440\u044C \u0440\u0430\u0431\u043E\u0442\u0430\u044E\u0442 \u0432\u0441\u0435\u043C"},
            {"1.6.4.0.41", "\u0411\u0430\u043B\u0430\u043D\u0441 \u0432 \u043C\u0430\u0433\u0430\u0437\u0438\u043D\u0435 \u043E\u0431\u043D\u043E\u0432\u043B\u044F\u0435\u0442\u0441\u044F \u0441\u0440\u0430\u0437\u0443 \u043F\u043E\u0441\u043B\u0435 \u043F\u043E\u043A\u0443\u043F\u043A\u0438"},
            {"1.6.3.0.40", "\u041E\u0442\u0437\u044B\u0432 \u043E\u0431\u043D\u043E\u0432\u043B\u0435\u043D\u0438\u0439 \u0438 \u0443\u0434\u0430\u043B\u0435\u043D\u0438\u0435 \u0441\u043E\u0445\u0440\u0430\u043D\u0435\u043D\u0438\u0439"},
            {"1.6.3.0.40", "\u0422\u0435\u0441\u0442\u0435\u0440\u0441\u043A\u0438\u0435 \u0438\u043D\u0441\u0442\u0440\u0443\u043C\u0435\u043D\u0442\u044B \u0438 \u0431\u0435\u0439\u0434\u0436"},
            {"1.6.2.0.39", "\u0418\u043A\u043E\u043D\u043A\u0438 \u043C\u0435\u043D\u044E, \u043F\u0440\u043E\u0444\u0438\u043B\u044C \u0432 \u043D\u0430\u0441\u0442\u0440\u043E\u0439\u043A\u0430\u0445, \u0448\u043A\u0430\u043B\u0430 HP \u0432\u0440\u0430\u0433\u043E\u0432"},
            {"1.6.1.0.38", "\u0410\u0443\u0440\u044B \u2014 3D-\u0446\u0435\u043F\u043E\u0447\u043A\u0438 \u0432\u043E\u043A\u0440\u0443\u0433 \u0433\u0435\u0440\u043E\u044F, \u0441\u0442\u0430\u0440\u0442 \u0431\u0435\u0437 \u0430\u0443\u0440\u044B"},
            {"1.6.1.0.38", "\u041F\u043E\u043B\u043E\u0441\u043A\u0430 \u0436\u0438\u0437\u043D\u0438 \u0441 \u0446\u0432\u0435\u0442\u043E\u043C \u0438 \u0432\u0441\u043F\u044B\u0448\u043A\u043E\u0439 \u043F\u0440\u0438 \u0443\u0440\u043E\u043D\u0435"},
            {"1.6.0.0.37", "\u0420\u0435\u0436\u0438\u043C \u0412\u044B\u0436\u0438\u0432\u0430\u043D\u0438\u0435, \u043C\u0435\u0433\u0430-\u0431\u043E\u0441\u0441, \u043A\u0430\u0440\u0442\u044B \u041F\u0430\u0440\u043A \u0438 \u041B\u0430\u0432\u0430"},
            {"1.6.0.0.37", "\u0421\u043E\u0432\u043C\u0435\u0441\u0442\u043D\u0430\u044F \u0438\u0433\u0440\u0430 \u043F\u043E \u043A\u043E\u0434\u0443 (\u0431\u0435\u0442\u0430)"},
            {"1.5.1.0.36", "\u0412\u0435\u0440\u0442\u0438\u043A\u0430\u043B\u044C\u043D\u044B\u0439 \u0432\u0438\u0434 \u043E\u0441\u043D\u043E\u0432\u043D\u043E\u0439, Powered by GrapeScript"},
            {"1.5.0.0.35", "\u0414\u0440\u0443\u0437\u044C\u044F \u043F\u043E \u043A\u043E\u0434\u0443, \u0447\u0430\u0442 \u0438 \u0437\u0432\u043E\u043D\u043A\u0438, \u043A\u0430\u043D\u0430\u043B\u044B \u043E\u0431\u043D\u043E\u0432\u043B\u0435\u043D\u0438\u0439"},
            {"1.5.0.0.35", "\u0424\u0438\u0434\u0431\u0435\u043A \u0440\u0430\u0437\u0440\u0430\u0431\u043E\u0442\u0447\u0438\u043A\u0430\u043C \u043F\u0440\u044F\u043C\u043E \u0438\u0437 \u0438\u0433\u0440\u044B"},
            {"1.6.6.0.43", "\u0411\u043e\u043b\u044c\u0448\u0430\u044f \u0447\u0438\u043d\u043a\u0430 \u0438\u043d\u0442\u0435\u0440\u0444\u0435\u0439\u0441\u0430: \u0432\u0441\u0451 \u043b\u0438\u0441\u0442\u0430\u0435\u0442\u0441\u044f, \u043a\u043d\u043e\u043f\u043a\u0438 \u0431\u043e\u043b\u044c\u0448\u0435 \u043d\u0435 \u043f\u0440\u043e\u043f\u0430\u0434\u0430\u044e\u0442"},
            {"1.6.6.0.43", "\u0410\u0434\u043c\u0438\u043d\u043a\u0430 \u0438 \u043a\u0430\u043d\u0430\u043b\u044b \u043e\u0431\u043d\u043e\u0432\u043b\u0435\u043d\u0438\u0439 \u043f\u0440\u043e\u043a\u0440\u0443\u0447\u0438\u0432\u0430\u044e\u0442\u0441\u044f; \u043a\u043d\u043e\u043f\u043a\u0438 \u2014 \u0440\u044f\u0434\u0430\u043c\u0438 \u043f\u043e \u0434\u0432\u0435"},
            {"1.6.6.0.43", "\u041e\u0434\u043d\u043e \u043e\u043a\u043d\u043e \u043d\u0430 \u044d\u043a\u0440\u0430\u043d\u0435 \u2014 \u0434\u0438\u0430\u043b\u043e\u0433\u0438 \u0431\u043e\u043b\u044c\u0448\u0435 \u043d\u0435 \u043d\u0430\u043a\u043b\u0430\u0434\u044b\u0432\u0430\u044e\u0442\u0441\u044f"},
            {"1.6.5.0.42", "\u0413\u043e\u043b\u043e\u0441\u043e\u0432\u044b\u0435 \u0441\u043e\u043e\u0431\u0449\u0435\u043d\u0438\u044f \u0432 \u0447\u0430\u0442\u0435, \u043f\u043e\u043a\u0443\u043f\u043a\u0430 \u0421-\u043a\u043e\u0438\u043d\u043e\u0432 \u0437\u0430 \u0440\u0443\u0431\u043b\u0438"},
            {"1.6.5.0.42", "\u0413\u043e\u043b\u043e\u0441\u043e\u0432\u044b\u0435: \u0437\u0430\u0436\u043c\u0438 \u043c\u0438\u043a\u0440\u043e\u0444\u043e\u043d \u0438 \u0433\u043e\u0432\u043e\u0440\u0438 \u2014 \u0434\u043e 30 \u0441\u0435\u043a\u0443\u043d\u0434"},
            {"1.6.5.0.42", "\u041f\u043e\u043a\u0443\u043f\u043a\u0430 \u0421-\u043a\u043e\u0438\u043d\u043e\u0432 \u0437\u0430 \u0440\u0443\u0431\u043b\u0438: 1000/5000/15000 \u0447\u0435\u0440\u0435\u0437 CloudTips"},
            {"1.4.0.0.34", "Samsa Smash 1.4.0.0.34 — большой ребилд!"},
            {"1.4.0.0.34", "Игра перевёрнута в альбомный режим, fullscreen под вырезом"},
            {"1.4.0.0.34", "Название Samsa Smash, разработка GrapeScript"},
            {"1.4.0.0.34", "Оранжево-жёлтая тема как цвет самсы"},
            {"1.4.0.0.34", "Нарисованные иконки кнопкам и коинам (не эмодзи)"},
            {"1.4.0.0.34", "Версия в правом верхнем углу"},
            {"1.4.0.0.34", "Новая модель самсы — настоящий пирожок"},
            {"1.4.0.0.34", "Полоски здоровья врагов больше не плавают и отцентрированы"},
            {"1.4.0.0.34", "Зона торговца прозрачная"},
            {"1.4.0.0.34", "Музыка разная для меню и боя (14 треков)"},
            {"1.4.0.0.34", "Бейдж «Разработчик» в списке игроков"},
            {"1.4.0.0.34", "Сейвы теперь хранят апгрейды рана"},
            {"1.4.0.0.34", "Фикс переполнения коинов/опыта"},
            {"1.4.0.0.34", "Прокачана проверка обновлений"},
            {"1.3.1.0", "Что нового (Build 33):"},
            {"1.3.1.0", "Кнопка «В БОЙ» — красивая, с отступами, ничего не обрезается"},
            {"1.3.1.0", "Профиль больше не вылетает — открывается твой профиль с аватаркой"},
            {"1.3.1.0", "Кино-режим убран из паузы"},
            {"1.3.1.0", "Код разработчика убран: админ-панель видна только аккаунту Grape"},
            {"1.3.1.0", "В админке: «Последнее обновление всем» — одним нажатием уведомить"},
            {"1.3.1.0", "всех игроков о новой версии"},
            {"1.3.1.0", "Джойстики меньше и снова фиксированные"},
            {"1.3.1.0", "Звуки выстрелов разнообразные: 4 варианта + случайный тон"},
            {"1.3.1.0", "Фикс: при загрузке сохранения терялась карта"},
            {"1.3.1.0", "ПРОВЕДЕНО 34 ТЕСТА: стабильность, экономика, баги — все зелёные"},
            {"1.3.0.2", "Фикс (Build 32):"},
            {"1.3.0.2", "Новые текстуры панелей и кнопок — чистое тёмное стекло"},
            {"1.3.0.2", "с мягкой полосой света вместо мутных пятен. Панель"},
            {"1.3.0.2", "обновления и все диалоги выглядят достойно"},
            {"1.3.0.1", "Срочный фикс (Build 31):"},
            {"1.3.0.1", "Исправлен вылет при запуске (серый экран) — всё обновление"},
            {"1.3.0.1", "Build 30 снова работает: кино-режим, новое меню, джойстики,"},
            {"1.3.0.1", "карты, ежедневки, аватарки и всё остальное на месте"},
            {"1.3.0.0", "Что нового (Build 30):"},
            {"1.3.0.0", "Демо за меню теперь без игрового интерфейса — чистое геймплей-видео"},
            {"1.3.0.0", "Кино-режим: скрой весь UI для записи видео (пауза → Кино-режим)"},
            {"1.3.0.0", "Новое меню как в Archero: «В БОЙ» по центру снизу, кнопки по-игровому"},
            {"1.3.0.0", "Джойстики переработаны: ручка всегда под пальцем, плавный ход"},
            {"1.3.0.0", "UI стал прозрачнее и живее: анимации появления, пульсация кнопок"},
            {"1.3.0.0", "Аватарка профиля: 8 вариантов на выбор"},
            {"1.3.0.0", "Ежедневные награды за серию входов + ежедневное задание"},
            {"1.3.0.0", "2 НОВЫЕ КАРТЫ: Космос и Пустыня + 3D-фон с горами и облаками"},
            {"1.3.0.0", "Новые виды самсы: розовый кошмар и великан"},
            {"1.3.0.0", "Полоски HP у врагов ровные, игрок не проваливается под пол"},
            {"1.3.0.0", "Музыка: +5 бодрых треков (15 всего)"},
            {"1.3.0.0", "Рабочий донат: кнопка «Поддержать» → CloudTips"},
            {"1.3.0.0", "Админка: отчёты (вылеты/FPS по устройствам) и управление игрой"},
            {"1.3.0.0", "(баннер в меню, скорость спавна, техработы) в реальном времени"},
            {"1.2.6.0", "Что нового (Build 29):"},
            {"1.2.6.0", "Торговец снова работает! Нашли и починили вылет при открытии его лавки"},
            {"1.2.6.0", "Над торговцем появилась красивая подпись — его сразу видно на карте"},
            {"1.2.6.0", "Кнопка «Продолжить» в паузе — яркая золотая, больше не чёрная"},
            {"1.2.6.0", "10 НОВЫХ прокачек (28 всего!): пробивающие пули, самонаведение,"},
            {"1.2.6.0", "мощные снаряды, скоростные пули, точность, живучесть, учёный,"},
            {"1.2.6.0", "феникс, золотая лихорадка, шок-мастер"},
            {"1.2.6.0", "Пули теперь магические: фиолетово-голубо-розовые с свечением"},
            {"1.2.6.0", "Игра динамичнее: враги появляются быстрее с каждой волной"},
            {"1.2.6.0", "Автодетектор вылетов: отчёты сами уходят на сервер"},
            {"1.2.6.0", "Авто-оптимизация: следит за FPS и подстраивает качество под телефон"},
            {"1.2.6.0", "В админ-панели: трансляции в реальном времени — текст, картинки"},
            {"1.2.6.0", "и оповещения прямо в меню игроков"},
            {"1.2.6.0", "Много фиксов стабильности"},
            {"1.2.5.0", "1.2.5.0 (28) — Живое меню!"},
            {"1.2.5.0", "1. ГЛАВНОЕ МЕНЮ: за ним идёт НАСТОЯЩИЙ ГЕЙМПЛЕЙ!"},
            {"1.2.5.0", "Игра сама симулируется: самса бегает, стреляет,"},
            {"1.2.5.0", "волны идут! Сверху — затемнение и мягкое размытие!"},
            {"1.2.5.0", "2. Меню больше НЕ СЪЕЗЖАЕТ при вводе — исправлено!"},
            {"1.2.5.0", "3. Панель обновлений красивая и понятная:"},
            {"1.2.5.0", "твоя версия → новая, что нового, кнопка установки!"},
            {"1.2.5.0", "4. Админ-панель УСИЛЕНА: смена ника, выдача монет,"},
            {"1.2.5.0", "обнуление статистики, кик из сессии, удаление,"},
            {"1.2.5.0", "сообщение всем, сброс сессий, чистка фейков!"},
            {"1.2.5.0", "5. Текстуры мягкие (размытые) и прозрачные!"},
            {"1.2.5.0", "6. 19 тестов стабильности пройдено: 32000 кадров"},
            {"1.2.5.0", "симуляции без единого сбоя!"},
            {"1.2.4.1", "1.2.4.1 (27) — Торговец починен!"},
            {"1.2.4.1", "1. Торговец — перекрашенная самса: золотой, с глазами,"},
            {"1.2.4.1", "большой и заметный! Так гораздо лучше!"},
            {"1.2.4.1", "2. Торговец БОЛЬШЕ НЕ ПРОПАДАЕТ — стоит пока ты"},
            {"1.2.4.1", "не подойдёшь и не заглянешь в лавку!"},
            {"1.2.4.1", "3. Даже если волна уже началась — он ждёт тебя!"},
            {"1.2.4.1", "4. Новый торговец не заменяет старого, пока не купишь!"},
            {"1.2.4.1", "5. Автовзаимодействие: диалог открывается сразу при"},
            {"1.2.4.1", "подходе, радиус больше — работать должно всегда!"},
            {"1.2.4.0", "1.2.4.0 (26) — Динамика!"},
            {"1.2.4.0", "1. Кнопка «Торговец рядом» УБРАНА — лавка открывается сама!"},
            {"1.2.4.0", "2. Торговец — настоящий: балахон, борода, шляпа, прилавок с товарами!"},
            {"1.2.4.0", "3. Только реальные игроки — «Тест» и «Самса» удалены навсегда"},
            {"1.2.4.0", "4. Монетки В 2 РАЗА крупнее и ярче!"},
            {"1.2.4.0", "5. Опыт: крупная строка Ур. + полоса без наложений"},
            {"1.2.4.0", "6. Игра быстрее: игрок +17%, пули +25%, враги +30%!"},
            {"1.2.4.0", "7. Перерыв между волнами 7 секунд вместо 14!"},
            {"1.2.4.0", "8. Враги появляются быстрее — экшена больше!"},
            {"1.2.4.0", "9. Текстуры UI разнообразнее и прозрачнее: стекло, волны,"},
            {"1.2.4.0", "точки, дерево лавки — всё сквозное, как стекло!"},
            {"1.2.3.0", "1.2.3.0 (25) — Обновление"},
            {"1.2.3.0", "1. Игрок быстрее! Скорость +20%"},
            {"1.2.3.0", "2. Камера плавно отстаёт от игрока — кинематографичный эффект"},
            {"1.2.3.0", "3. Игра НЕ сбрасывается при сворачивании — всё сохраняется!"},
            {"1.2.3.0", "4. Цвета в настройках — идеально ровные кружки"},
            {"1.2.3.0", "5. Монеты и опыт В 2 РАЗА больше: и с врагов, и за волны!"},
            {"1.2.3.0", "6. Крупные счётчики монет и опыта"},
            {"1.2.3.0", "7. Текстуры по всему интерфейсу: туманность в меню,"},
            {"1.2.3.0", "металл кнопок, бронза, пергамент карточек, камень"},
            {"1.2.3.0", "диалогов, стеклянные пилюли HUD"},
            {"1.2.2.1", "1.2.2.1 (24) — Исправления"},
            {"1.2.2.1", "1. НЕ ВЫЛЕТАЕТ при открытии торговца — полностью починено"},
            {"1.2.2.1", "2. Автовзаимодействие: подошёл к торговцу — лавка открылась сама!"},
            {"1.2.2.1", "3. HP-бары ровные и стабильные — больше не «плывут»"},
            {"1.2.2.1", "4. Игрок не прыгает: покачивание только при движении"},
            {"1.2.2.1", "5. Игра плавная на любых экранах (реальное время кадров)"},
            {"1.2.2.1", "6. Джойстики отзывчивее: умный дедзон, меньше лагов"},
            {"1.2.2.1", "7. Кнопки цвета в настройках — ровные кружки с подсветкой"},
            {"1.2.2.1", "8. Торговец красиво выглядит сверху: прилавок, товары, фонарь"},
            // --- архив ---
            {"1.1.1.1", "Модели игрока и самсы снова видны: надёжная загрузка и сборка геометрии"},
            {"1.1.1.1", "Виньетка урона мягче и не заливает экран красным"},
            {"1.1.1.0", "Красная виньетка на экране, когда по игроку попадают"},
            {"1.1.1.0", "Самса снова треугольная, теперь стоит и смотрит глазами"},
            {"1.1.1.0", "Скорость игрока снижена"},
            {"1.1.0.1", "Модель волшебника раскрашена: яркие цвета вместо чёрного силуэта"},
            {"1.1.0.1", "Самса — настоящий румяный треугольный пирожок с кунжутом, цельный и без лишних частей"},
            {"1.1.0.0", "Персонаж — настоящая 3D-модель волшебника: колпак, плащ, пояс, цельная и не рассыпается"},
            {"1.1.0.0", "Самса переработана: плотный румяный пирожок с загнутыми уголками, без лишних частей"},
            {"1.1.0.0", "Баланс Самса больше не дёргается и показан крупной плашкой в магазине"},
            {"1.1.0.0", "Новый живой glass-интерфейс: тёмные стеклянные панели, анимации фона и кнопок"},
            {"1.0.3.0", "Персонаж — волшебник: синий колпак, светящиеся глаза, плащ и пояс с пряжкой"},
            {"1.0.3.0", "Самса как настоящая: румяная, приплюснутая, с загнутыми уголками теста"},
            {"1.0.2.0", "Новая самса: настоящая треугольная, с ручками и ножками"},
            {"1.0.2.0", "Игрок лучше: фартук, шарф, ушки, ботинки, моргание"},
            {"1.0.2.0", "Обновления: проверка файла после загрузки, скорость и время"},
            {"1.0.2.0", "«Что нового» показывается сразу при запуске новой версии"},
            {"1.0.2.0", "Ярче интерфейс: градиенты, акценты-секции, стильные карточки"},
            {"1.0.1.0", "Панель паузы и слоты сохранений (3 слота)"},
            {"1.0.1.0", "Игрок и самсы крупнее и детальнее: колпак повара, кунжут"},
            {"1.0.1.0", "Самсы — светлое естественное тесто"},
            {"1.0.1.0", "Джойстики выше и отзывчивее, мгновенный отклик"},
            {"1.0.1.0", "Игра сложнее: быстрее волны, злее самсы"},
            {"1.0.1.0", "Аватары без растяжения, больше иконок, без мигания UI"},
            {"1.0.0.0", "Красивая загрузка обновлений: прогресс, проценты и показ ошибок"},
            {"1.0.0.0", "Окно «Что нового» при обновлении"},
            {"1.0.0.0", "Красивая версия 1.0.0.0 (Build ...) и Самса в меню и магазине"},
            {"1.0.0.0", "Описания оружия: урон, скорострельность, взрывы"},
            {"1.0.0.0", "Ползунки громкости: музыка и SFX"},
            {"1.0.0.0", "Индикаторы соединения: GitHub ✓/✗ и Сеть ✓/✗"},
            {"1.0.0.0", "Живая 3D-анимация персонажей, убраны подставки"},
            {"1.0.0.0", "Админ-панель (код grp): игроки, блокировки, баланс, рассылка обновлений"},
    };

    String whatIsNew(String from, String to) {
        StringBuilder sb = new StringBuilder();
        for (String[] c : CHANGES) {
            if (cmpVer(c[0], from) > 0 && cmpVer(c[0], to) <= 0) sb.append("\u2022 ").append(c[1]).append("\n");
        }
        return sb.toString().trim();
    }

    boolean betaAccess() {
        return isGrapeAcct() || Net.iAmTester || myRole >= 1 || prefs.dev()
                || prefs.channel().equals("tester") || prefs.channel().equals("pilot");
    }

    boolean isGrapeAcct() {
        return Net.myNick != null && Net.myNick.equalsIgnoreCase("Grape");
    }

    /** true = показано обновление из каналов, обычную проверку не делаем */
    boolean checkChannelReleases(boolean silent) {
        boolean hold = false;
        boolean relOk = false;
        try {
            org.json.JSONArray rel = Net.fetchReleases();
            relOk = true;
            org.json.JSONArray testers = Net.listTesters();
            boolean tester = isGrapeAcct();
            for (int i = 0; i < testers.length(); i++) {
                if (testers.getJSONObject(i).optString("user_id", "").equals(String.valueOf(Net.myId))) { tester = true; Net.iAmTester = true; }
            }
            for (int i = 0; i < rel.length(); i++) {
                org.json.JSONObject r = rel.getJSONObject(i);
                String ch = r.optString("channel", "stable");
                int build = Integer.parseInt(r.optString("build", "0"));
                if (build <= buildNumber()) continue;
                long target = 0;
                try { target = Long.parseLong(r.optString("target_id", "0")); } catch (Exception ignored) {}
                if (ch.equals("revoked")) { hold = true; continue; }
                boolean ok;
                if (ch.equals("pilot")) ok = isGrapeAcct();
                else if (ch.equals("tester")) ok = tester;
                else ok = (target == 0 || target == Net.myId);
                if (!ok) { hold = true; continue; }
                final String fUrl = r.optString("url", ""), fVer = r.optString("version", build + "");
                String nt = r.optString("notes", "");
                if (nt.isEmpty() || nt.startsWith("Улучшения")) {
                    StringBuilder sbn = new StringBuilder();
                    for (String[] cc : CHANGES) {
                        if (cc[0].equals(fVer)) sbn.append("\u2022 ").append(cc[1]).append("\n");
                    }
                    nt = sbn.toString().trim();
                }
                nt = cleanNotes(nt);
                if (nt.isEmpty()) nt = "Улучшения и исправления";
                final String fNotes = nt;
                prefs.setChannel(ch);
                updUrl = fUrl; updVer = fVer; updNotes = fNotes; updMirrors = r.optString("mirrors", "");
                runOnUiThread(() -> {
                    if (updatePill != null) {
                        updatePill.setText("\u2B06 " + (ch.equals("pilot") ? "\u041F\u0438\u043B\u043E\u0442: " : ch.equals("tester") ? "\u0422\u0435\u0441\u0442\u0435\u0440\u0441\u043A\u0430\u044F: " : "") + "обновление " + fVer + " \u00B7 \u043D\u0430\u0436\u043C\u0438");
                        updatePill.setVisibility(View.VISIBLE);
                    }
                    if (!silent) showUpdateDialog(fVer, fNotes, fUrl);
                });
                return true;
            }
        } catch (Exception ignored) {}
        if (relOk && !hold) {
            if (!silent) runOnUiThread(this::showUpToDate);
            return true;
        }
        return hold;
    }

    void checkUpdates(boolean silent) {
        if (!silent) toast("Проверяю обновления\u2026");
        new Thread(() -> {
            if (checkChannelReleases(silent)) return;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(
                        "https://api.github.com/repos/" + REPO + "/releases/latest").openConnection();
                c.setRequestProperty("User-Agent", "samsa");
                if (!GH_TOKEN.isEmpty()) c.setRequestProperty("Authorization", "token " + GH_TOKEN);
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                String body = readAll(c);
                if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
                JSONObject o = new JSONObject(body);
                String tag = o.getString("tag_name").replaceFirst("^v", "").trim();
                String latest = baseVer(tag);
                int latestBuild = buildFromVer(tag);
                String notes = cleanNotes(o.optString("body", ""));
                String apkUrl = null, apkUrlAny = null;
                JSONArray assets = o.getJSONArray("assets");
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    String n = a.getString("name");
                    if (n.endsWith(".apk")) {
                        if (apkUrlAny == null) apkUrlAny = a.getString("browser_download_url");
                        if (n.contains("release")) apkUrl = a.getString("browser_download_url");
                    }
                }
                if (apkUrl == null) apkUrl = apkUrlAny;
                netOk = true;
                runOnUiThread(() -> setBadge(netBadge, true));
                if (isReallyNew(latest, latestBuild) && apkUrl != null) {
                    final String fUrl = apkUrl, fVer = latest, fNotes = notes;
                    runOnUiThread(() -> {
                        updUrl = fUrl; updVer = fVer; updNotes = fNotes; updMirrors = "";
                        if (updatePill != null) {
                            updatePill.setText("\uD83C\uDF89 \u041E\u0431\u043D\u043E\u0432\u043B\u0435\u043D\u0438\u0435 " + fVer + " \u0443\u0436\u0435 \u0434\u043E\u0441\u0442\u0443\u043F\u043D\u043E! \u00B7 \u043D\u0430\u0436\u043C\u0438");
                            updatePill.setVisibility(View.VISIBLE);
                            updatePill.setAlpha(0.8f);
                            android.animation.ObjectAnimator pa = android.animation.ObjectAnimator.ofFloat(updatePill, "alpha", 0.8f, 1f);
                            pa.setDuration(465);
                            pa.setRepeatCount(android.animation.ValueAnimator.INFINITE);
                            pa.setRepeatMode(android.animation.ValueAnimator.REVERSE);
                            pa.start();
                        }
                        if (!silent) showUpdateDialog(fVer, fNotes, fUrl);
                    });
                } else if (!silent) {
                    runOnUiThread(() -> showUpToDate());
                }
            } catch (Exception e) {
                try {
                    HttpURLConnection c2 = (HttpURLConnection) new URL(
                            "https://huggingface.co/datasets/fdsdfsfds/samsa/resolve/main/latest.txt").openConnection();
                    c2.setConnectTimeout(8000);
                    c2.setReadTimeout(8000);
                    String line = readAll(c2).trim();
                    String[] parts = line.split("\\|", 3);
                    if (parts.length == 1) parts = line.split("\\s+", 2);
                    String latest = baseVer(parts[0]);
                    String apkUrl = parts.length > 1 && parts[1].startsWith("http") ? parts[1].trim()
                            : "https://huggingface.co/datasets/fdsdfsfds/samsa/resolve/main/Samsa-v" + latest + "-release.apk";
                    String notesHf = parts.length > 2 ? parts[2].trim() : "";
                    if (notesHf.isEmpty()) {
                        StringBuilder sb2 = new StringBuilder();
                        for (String[] cc : CHANGES) {
                            if (cc[0].equals(latest)) sb2.append("\u2022 ").append(cc[1]).append("\n");
                        }
                        notesHf = sb2.toString().trim();
                    }
                    if (notesHf.isEmpty()) notesHf = "\u0423\u043B\u0443\u0447\u0448\u0435\u043D\u0438\u044F \u0438 \u0438\u0441\u043F\u0440\u0430\u0432\u043B\u0435\u043D\u0438\u044F";
                    final String fNotesHf = notesHf;
                    netOk = true;
                    runOnUiThread(() -> setBadge(netBadge, true));
                    if (cmpVer(latest, versionName()) > 0) {
                        final String fUrl = apkUrl, fVer = latest;
                        runOnUiThread(() -> {
                            updUrl = fUrl; updVer = fVer; updNotes = fNotesHf; updMirrors = "";
                            if (updatePill != null) {
                                updatePill.setText("⬆ Доступно обновление " + fVer + "!");
                                updatePill.setVisibility(View.VISIBLE);
                            updatePill.setAlpha(0.8f);
                            android.animation.ObjectAnimator pa = android.animation.ObjectAnimator.ofFloat(updatePill, "alpha", 0.8f, 1f);
                            pa.setDuration(465);
                            pa.setRepeatCount(android.animation.ValueAnimator.INFINITE);
                            pa.setRepeatMode(android.animation.ValueAnimator.REVERSE);
                            pa.start();
                            }
                            if (!silent) showUpdateDialog(fVer, fNotesHf, fUrl);
                        });
                    } else if (!silent) {
                        runOnUiThread(() -> showUpToDate());
                    }
                } catch (Exception e2) {
                    netOk = false;
                    final String msg = (e.getMessage() == null || e.getMessage().isEmpty()) ? "нет соединения" : e.getMessage();
                    runOnUiThread(() -> {
                        setBadge(netBadge, false);
                        if (!silent) showUpdateError(msg);
                    });
                }
            }
        }).start();
    }

    String verifyApk(File f) {
        java.util.zip.ZipFile zf = null;
        try {
            zf = new java.util.zip.ZipFile(f);
            java.util.Enumeration<? extends java.util.zip.ZipEntry> en = zf.entries();
            int n = 0;
            boolean manifest = false;
            byte[] buf = new byte[65536];
            while (en.hasMoreElements()) {
                java.util.zip.ZipEntry e = en.nextElement();
                if (e.getName().equals("AndroidManifest.xml")) manifest = true;
                if (e.isDirectory()) continue;
                n++;
                java.io.InputStream is = zf.getInputStream(e);
                while (is.read(buf) > 0) {}
                is.close();
            }
            if (n < 20) return "Файл неполный: внутри " + n + " файлов. Попробуй снова.";
            if (!manifest) return "Файл повреждён: нет AndroidManifest.xml. Попробуй снова.";
            return null;
        } catch (Throwable tt) {
            return "Файл повреждён при загрузке (" + tt.getMessage() + "). Попробуй снова.";
        } finally {
            try { if (zf != null) zf.close(); } catch (Exception ignored) {}
        }
    }

    String codename() {
        String v = versionName();
        if (v.startsWith("1.6.6.17")) return "«Скипетр»";
        if (v.startsWith("1.6.6.16")) return "«Отклик»";
        if (v.startsWith("1.6.6.15")) return "«Ярмарка»";
        if (v.startsWith("1.6.6.14")) return "«Калфак»";
        if (v.startsWith("1.6.6.13")) return "«Хачапури»";
        if (v.startsWith("1.6.6.12")) return "«Круассан»";
        if (v.startsWith("1.6.6.11")) return "«Стихии»";
        if (v.startsWith("1.6.6.10")) return "«Забег»";
        if (v.startsWith("1.6.6.9")) return "«Лоск»";
        if (v.startsWith("1.6.6.8")) return "«Маяк»";
        if (v.startsWith("1.6.6.7")) return "«Надёжный»";
        if (v.startsWith("1.6.6.6")) return "«Сочный»";
        if (v.startsWith("1.6.6.5")) return "«Уборка»";
        if (v.startsWith("1.6.6.4")) return "«Авто»";
        if (v.startsWith("1.6.6.3")) return "«Центр»";
        if (v.startsWith("1.6.6.2")) return "«Репортёр»";
        if (v.startsWith("1.6.6.1")) return "\u00AB\u041E\u043D\u043B\u0430\u0439\u043D\u00BB";
        if (v.startsWith("1.6.6")) return "\u00AB\u0420\u0435\u043c\u043e\u043d\u0442\u00BB";
        if (v.startsWith("1.6.5")) return "\u00AB\u0420\u0430\u0446\u0438\u044F\u00BB";
        if (v.startsWith("1.6")) return "\u00AB\u0412\u044B\u0436\u0438\u0432\u0430\u043D\u0438\u0435\u00BB";
        if (v.startsWith("1.5")) return "\u00AB\u0414\u0440\u0443\u0436\u0431\u0430\u00BB";
        if (v.startsWith("1.4")) return "\u00AB\u041F\u0438\u0440\u043E\u0436\u043E\u043A\u00BB";
        if (v.startsWith("1.3.1")) return "\u00AB\u041E\u0440\u0430\u043D\u0436\u0435\u0432\u044B\u0439\u00BB";
        if (v.startsWith("1.3")) return "\u00AB\u0421\u0442\u0435\u043A\u043B\u043E\u00BB";
        return "\u00AB\u0421\u0430\u043C\u0441\u0430\u00BB";
    }

    String channelLabel() {
        String c = prefs.channel();
        if (c.equals("pilot")) return "\u041F\u0438\u043B\u043E\u0442";
        if (c.equals("tester")) return "\u0422\u0435\u0441\u0442\u0435\u0440\u0441\u043A\u0430\u044F";
        return "\u0421\u0442\u0430\u0431\u0438\u043B\u044C\u043D\u0430\u044F";
    }

    void prefetchWhatsNew() {
        new Thread(() -> {
            try {
                org.json.JSONArray rows = Net.query(
                        "SELECT notes FROM releases WHERE version = ? ORDER BY build DESC LIMIT 1", versionName());
                if (rows.length() > 0) {
                    String n = rows.getJSONObject(0).optString("notes", "");
                    if (!n.isEmpty()) serverWhatsNew = n;
                }
                if (serverWhatsNew.isEmpty()) {
                    rows = Net.query("SELECT notes FROM versions WHERE version = ? LIMIT 1", versionName());
                    if (rows.length() > 0) {
                        String n = rows.getJSONObject(0).optString("notes", "");
                        if (!n.isEmpty()) serverWhatsNew = n;
                    }
                }
            } catch (Exception ignored) {}
        }).start();
    }

    void showWhatsNew() {
        String from = prefs.lastSeenVer();
        String nw = whatIsNew(from.isEmpty() ? "0" : from, versionName());
        if (nw.isEmpty() && serverWhatsNew != null && !serverWhatsNew.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (String line : serverWhatsNew.split("\n")) {
                line = line.trim().replaceAll("^[\u2022*\\s]+", "");
                if (!line.isEmpty()) sb.append("\u2022 ").append(line).append("\n");
            }
            nw = sb.toString().trim();
        }
        if (nw.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (String[] c : CHANGES) {
                if (c[0].equals(versionName())) sb.append("\u2022 ").append(c[1]).append("\n");
            }
            nw = sb.toString().trim();
        }
        LinearLayout body = dialogBody("Что нового в " + versionName(), "");
        if (nw.isEmpty()) nw = "Мелкие улучшения и исправления";
        TextView list = tx(nw, 13.5f, TXT, false);
        list.setLineSpacing(dp(5), 1f);
        LinearLayout.LayoutParams lpl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpl.topMargin = dp(12);
        body.addView(list, lpl);
        TextView ok = tx("Отлично!", 13, 0xFF1B1226, true);
        ok.setGravity(Gravity.CENTER);
        ok.setBackground(solidTex(ACCENT, dp(15)));
        ok.setPadding(dp(18), dp(11), dp(18), dp(11));
        LinearLayout.LayoutParams okl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        okl.topMargin = dp(16);
        body.addView(ok, okl);
        final AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        ok.setOnClickListener(v -> {
            audio.play("click");
            d.dismiss();
        });
        showDlg(d);
        prefs.setLastSeenVer(versionName());
    }

    String cleanNotes(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder();
        for (String ln : s.split("\n")) {
            String t = ln.trim();
            if (t.isEmpty()) continue;
            if (t.contains("Full Changelog") || t.contains("compare/") || t.contains("**")) continue;
            out.append(t).append("\n");
        }
        return out.toString().trim();
    }

    static String baseVer(String v) {
        if (v == null) return "";
        v = v.replaceFirst("^v", "").trim();
        String[] p = v.split("\\.");
        if (p.length >= 5) {
            StringBuilder sb = new StringBuilder(p[0]);
            for (int i = 1; i < p.length - 1; i++) sb.append(".").append(p[i]);
            return sb.toString();
        }
        return v;
    }

    static int buildFromVer(String v) {
        if (v == null) return 0;
        v = v.replaceFirst("^v", "").trim();
        String[] p = v.split("\\.");
        if (p.length >= 5) {
            try {
                return Integer.parseInt(p[p.length - 1].replaceAll("[^0-9]", ""));
            } catch (Exception ignored) {}
        }
        return 0;
    }

    boolean isReallyNew(String base, int bld) {
        int c = cmpVer(base, versionName());
        if (c > 0) return true;
        return c == 0 && bld > buildNumber();
    }

    void showUpdateDialog(String ver, String notes, String url) {
        notes = cleanNotes(notes);
        final String vshow = baseVer(ver);
        LinearLayout body = dialogBody("Доступно обновление!", "Твоя версия: " + versionLabel() + "  ·  новая: V" + vshow);
        LinearLayout vrow = new LinearLayout(this);
        vrow.setOrientation(LinearLayout.HORIZONTAL);
        vrow.setGravity(Gravity.CENTER_VERTICAL);
        TextView oldv = tx("   " + versionLabel() + "   ", 12.5f, SUB, true);
        oldv.setBackground(solidTex(0x2AFFFFFF, dp(999)));
        vrow.addView(oldv);
        vrow.addView(tx("   \u2192   ", 17f, GOLD, true));
        TextView newv = tx("   V" + vshow + "   ", 13.5f, 0xFF1B1226, true);
        newv.setBackground(solidTex(GOLD, dp(999)));
        vrow.addView(newv);
        LinearLayout.LayoutParams vrlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vrlp.topMargin = dp(12);
        body.addView(vrow, vrlp);
        String nw = whatIsNew(versionName(), vshow);
        if (nw.isEmpty()) nw = "• Мелкие улучшения и исправления";
        if (!nw.isEmpty()) {
            TextView nwh = tx("\u0427\u0422\u041E \u041D\u041E\u0412\u041E\u0413\u041E", 12, ACCENT, true);
            LinearLayout.LayoutParams nlpl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlpl.topMargin = dp(16);
            body.addView(nwh, nlpl);
            TextView list = tx(nw, 13, TXT, false);
            list.setLineSpacing(dp(5), 1f);
            LinearLayout.LayoutParams lpl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpl.topMargin = dp(6);
            body.addView(list, lpl);
        }
        if (notes != null && !notes.isEmpty() && !notes.startsWith("\u0423\u043B\u0443\u0447\u0448\u0435\u043D\u0438\u044F")) {
            TextView nt = tx("\u00AB" + notes + "\u00BB", 11.5f, SUB, false);
            LinearLayout.LayoutParams ntlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ntlp.topMargin = dp(10);
            body.addView(nt, ntlp);
        }
        LinearLayout hrow = new LinearLayout(this);
        hrow.setOrientation(LinearLayout.HORIZONTAL);
        TextView go = tx("  ⬇ Установить обновление  ", 14, 0xFF1B1226, true);
        go.setGravity(Gravity.CENTER);
        go.setBackground(solidTex(GOLD, dp(16)));
        go.setPadding(dp(18), dp(12), dp(18), dp(12));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        glp.topMargin = dp(18);
        hrow.addView(go, glp);
        TextView later = tx("  Позже  ", 12.5f, SUB, true);
        later.setGravity(Gravity.CENTER);
        later.setBackground(pillTex(0x22FFFFFF, 0x33FFFFFF));
        later.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.42f);
        llp.topMargin = dp(18);
        llp.leftMargin = dp(8);
        hrow.addView(later, llp);
        body.addView(hrow);
        final AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        later.setOnClickListener(v -> { audio.play("click"); d.dismiss(); });
        go.setOnClickListener(v -> {
            audio.play("click");
            d.dismiss();
            downloadAndInstall(url, ver);
        });
        showDlg(d);
    }

    void showUpToDate() {
        LinearLayout body = dialogBody("Обновления", "У вас последняя версия " + versionLabel());
        TextView gh = makeBadge("GitHub");
        setBadge(gh, true);
        LinearLayout.LayoutParams ghlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ghlp.topMargin = dp(10);
        body.addView(gh, ghlp);
        StringBuilder sb = new StringBuilder();
        for (String[] c : CHANGES) {
            if (c[0].equals(versionName())) sb.append("\u2022 ").append(c[1]).append("\n");
        }
        String nw = sb.toString().trim();
        if (!nw.isEmpty()) {
            TextView nwh = tx("ЧТО НОВОГО В ЭТОЙ ВЕРСИИ", 12, ACCENT, true);
            LinearLayout.LayoutParams nlpl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlpl.topMargin = dp(14);
            body.addView(nwh, nlpl);
            TextView list = tx(nw, 13, TXT, false);
            list.setLineSpacing(dp(4), 1f);
            LinearLayout.LayoutParams lpl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpl.topMargin = dp(6);
            body.addView(list, lpl);
        }
        TextView ok = tx("Отлично!", 13, 0xFF1B1226, true);
        ok.setGravity(Gravity.CENTER);
        ok.setBackground(solidTex(ACCENT, dp(15)));
        ok.setPadding(dp(18), dp(11), dp(18), dp(11));
        LinearLayout.LayoutParams okl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        okl.topMargin = dp(16);
        body.addView(ok, okl);
        AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        ok.setOnClickListener(v -> {
            audio.play("click");
            d.dismiss();
        });
        showDlg(d);
    }

    void showUpdateError(String msg) {
        LinearLayout body = dialogBody("Не удалось проверить обновления", msg);
        TextView gh = makeBadge("GitHub");
        setBadge(gh, false);
        LinearLayout.LayoutParams ghlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ghlp.topMargin = dp(10);
        body.addView(gh, ghlp);
        TextView tip = tx("Проверь интернет-соединение и попробуй снова.", 12.5f, SUB, false);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(8);
        body.addView(tip, tlp);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        row.setPadding(0, dp(16), 0, 0);
        TextView close = tx("Закрыть", 13, SUB, true);
        close.setPadding(dp(14), dp(10), dp(14), dp(10));
        row.addView(close);
        TextView retry = tx("Повторить", 13, 0xFF1B1226, true);
        retry.setBackground(solidTex(ACCENT, dp(15)));
        retry.setPadding(dp(18), dp(10), dp(18), dp(10));
        row.addView(retry);
        body.addView(row);
        AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        close.setOnClickListener(v -> d.dismiss());
        retry.setOnClickListener(v -> {
            d.dismiss();
            checkUpdates(false);
        });
        showDlg(d);
    }

    void downloadAndInstall(final String url, final String ver) {
        final boolean[] cancelled = {false};
        LinearLayout body = dialogBody("Загрузка обновления " + ver, "");
        final TextView pct = tx("0%", 32, ACCENT, true);
        pct.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(14);
        body.addView(pct, plp);
        final android.widget.ProgressBar bar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        try {
            bar.getProgressDrawable().setColorFilter(ACCENT, android.graphics.PorterDuff.Mode.SRC_IN);
        } catch (Exception ignored) {}
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(16));
        blp.topMargin = dp(10);
        body.addView(bar, blp);
        final TextView status = tx("Подготовка\u2026", 12.5f, SUB, false);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(8);
        body.addView(status, slp);
        TextView cancel = tx("Отмена", 13, SUB, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(14);
        body.addView(cancel, clp);
        final AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        d.setCancelable(false);
        cancel.setOnClickListener(v -> {
            cancelled[0] = true;
            d.dismiss();
        });
        showDlg(d);
        new Thread(() -> {
            java.util.ArrayList<String> chain = mirrorChain(url, updMirrors, ver);
            File dir = new File(getExternalFilesDir(null), "updates");
            dir.mkdirs();
            File out = new File(dir, "samsa-" + ver + ".apk");
            String err = null;
            for (int mi = 0; mi < chain.size(); mi++) {
                if (cancelled[0]) return;
                final String u = chain.get(mi);
                final int idx = mi + 1, tot = chain.size();
                runOnUiThread(() -> status.setText("\u1F517 Зеркало " + idx + "/" + tot + "  ·  " + hostOf(u)));
                try {
                    int r = fetchApk(u, out, status, pct, bar, cancelled);
                    if (r == 2) return;
                    if (r == 0) {
                        runOnUiThread(() -> status.setText("Файл в порядке! Запускаю установщик\u2026"));
                        final Uri uri = Uri.parse("content://lol.purple.samsa.apkprov/" + out.getName());
                        runOnUiThread(() -> {
                            d.dismiss();
                            try {
                                Intent i = new Intent(Intent.ACTION_VIEW);
                                i.setDataAndType(uri, "application/vnd.android.package-archive");
                                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                                startActivity(i);
                            } catch (Exception ex) {
                                try {
                                    Intent i2 = new Intent(Intent.ACTION_INSTALL_PACKAGE);
                                    i2.setData(uri);
                                    i2.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                                    startActivity(i2);
                                } catch (Exception e3) {
                                    showDownloadError(url, ver, "Не удалось открыть установщик: " + e3.getMessage());
                                }
                            }
                        });
                        return;
                    }
                    err = hostOf(u) + ": " + (r == 3 ? "файл не прошёл проверку" : "ошибка");
                } catch (Exception e) {
                    err = hostOf(u) + ": " + ((e.getMessage() == null || e.getMessage().isEmpty()) ? "нет связи" : e.getMessage());
                }
                if (!cancelled[0]) {
                    final String e2 = err;
                    runOnUiThread(() -> status.setText("Не вышло (" + e2 + ") \u00B7 переключаюсь\u2026"));
                    try { Thread.sleep(500); } catch (Exception ignored) {}
                }
            }
            final String msg = err == null ? "все зеркала недоступны" : err;
            runOnUiThread(() -> {
                if (d.isShowing()) d.dismiss();
                showDownloadError(url, ver, "Все зеркала перепробованы. Последняя ошибка: " + msg);
            });
        }).start();
    }

    static String hostOf(String u) {
        try { return new URL(u).getHost(); } catch (Exception e) { return u; }
    }

    java.util.ArrayList<String> mirrorChain(String primary, String mirrors, String ver) {
        java.util.ArrayList<String> l = new java.util.ArrayList<>();
        if (primary != null && primary.startsWith("http")) l.add(primary);
        if (mirrors != null && !mirrors.isEmpty()) {
            for (String m : mirrors.split("\\|")) {
                m = m.trim();
                if (m.startsWith("http") && !l.contains(m)) l.add(m);
            }
        }
        String name = "Samsa-v" + ver + "-release.apk";
        String gh = "https://github.com/GrapeGG-developer/samsa/releases/download/files/" + name;
        String hf = "https://huggingface.co/datasets/fdsdfsfds/samsa/resolve/main/" + name;
        if (!l.contains(gh)) l.add(gh);
        if (!l.contains(hf)) l.add(hf);
        return l;
    }

    boolean checkSha(String url, File out) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url + ".sha256").openConnection();
            c.setConnectTimeout(4000);
            c.setReadTimeout(8000);
            if (c.getResponseCode() != 200) return true;
            String want = readAll(c).trim().split("\\s+")[0].toLowerCase();
            if (want.length() != 64) return true;
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            InputStream in = new java.io.FileInputStream(out);
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) md.update(b, 0, n);
            in.close();
            StringBuilder sb = new StringBuilder();
            for (byte x : md.digest()) sb.append(String.format("%02x", x));
            return sb.toString().equals(want);
        } catch (Exception e) {
            return true;
        }
    }

    /** 0 = ок, 2 = отмена, 3 = файл повреждён. */
    int fetchApk(String url, File out, TextView status, TextView pct, android.widget.ProgressBar bar, boolean[] cancelled) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestProperty("User-Agent", "samsa");
        if (!GH_TOKEN.isEmpty()) c.setRequestProperty("Authorization", "token " + GH_TOKEN);
        c.setRequestProperty("Accept", "application/octet-stream");
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(10000);
        c.setReadTimeout(60000);
        int code = c.getResponseCode();
        if (code / 100 == 3) {
            String loc = c.getHeaderField("Location");
            if (loc == null) throw new Exception("нет редиректа (" + code + ")");
            c.disconnect();
            c = (HttpURLConnection) new URL(loc).openConnection();
            c.setRequestProperty("User-Agent", "samsa");
            c.setConnectTimeout(10000);
            c.setReadTimeout(180000);
        } else if (code != 200) {
            throw new Exception("HTTP " + code);
        }
        int total = c.getContentLength();
        InputStream in = c.getInputStream();
        FileOutputStream fo = new FileOutputStream(out);
        byte[] buf = new byte[65536];
        long done = 0, lastUi = 0;
        long t0 = System.currentTimeMillis();
        int n;
        while ((n = in.read(buf)) > 0) {
            if (cancelled[0]) {
                fo.close();
                in.close();
                out.delete();
                return 2;
            }
            fo.write(buf, 0, n);
            done += n;
            long now = System.currentTimeMillis();
            if (now - lastUi > 150) {
                lastUi = now;
                final int p2 = total > 0 ? (int) (done * 100 / total) : -1;
                float sec = (now - t0) / 1000f;
                float spd = sec > 0.3f ? (done / 1048576f) / sec : 0;
                String eta = "";
                if (total > 0 && spd > 0.1f) {
                    int s = (int) ((total - done) / 1048576f / spd);
                    eta = "  ·  ~" + (s >= 60 ? (s / 60) + " мин " + (s % 60) + " с" : s + " с");
                }
                final String mb = String.format(java.util.Locale.US, "%.1f", done / 1048576f)
                        + (total > 0 ? " / " + String.format(java.util.Locale.US, "%.1f", total / 1048576f) : "") + " МБ"
                        + (spd > 0.1f ? "  ·  " + String.format(java.util.Locale.US, "%.1f", spd) + " МБ/с" : "") + eta;
                runOnUiThread(() -> {
                    if (p2 >= 0) {
                        bar.setProgress(p2);
                        pct.setText(p2 + "%");
                    }
                    status.setText(mb);
                });
            }
        }
        fo.close();
        in.close();
        if (done < 5000000) {
            out.delete();
            return 3;
        }
        runOnUiThread(() -> {
            bar.setProgress(100);
            pct.setText("100%");
            status.setText("Проверяю файл\u2026");
        });
        final String verr = verifyApk(out);
        if (verr != null) {
            out.delete();
            return 3;
        }
        if (!checkSha(url, out)) {
            out.delete();
            return 3;
        }
        return 0;
    }

    void showDownloadError(final String url, final String ver, String msg) {
        LinearLayout body = dialogBody("Ошибка загрузки", msg);
        TextView tip = tx("Проверь соединение и попробуй ещё раз. Если не выходит — обновись позже.", 12.5f, SUB, false);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(8);
        body.addView(tip, tlp);
        TextView gh = makeBadge("GitHub");
        setBadge(gh, netOk);
        LinearLayout.LayoutParams ghlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ghlp.topMargin = dp(10);
        body.addView(gh, ghlp);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        row.setPadding(0, dp(16), 0, 0);
        TextView close = tx("Закрыть", 13, SUB, true);
        close.setPadding(dp(14), dp(10), dp(14), dp(10));
        row.addView(close);
        TextView retry = tx("Повторить", 13, 0xFF1B1226, true);
        retry.setBackground(solidTex(ACCENT, dp(15)));
        retry.setPadding(dp(18), dp(10), dp(18), dp(10));
        row.addView(retry);
        body.addView(row);
        AlertDialog d = new AlertDialog.Builder(this).setView(scrollWrap(body)).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        close.setOnClickListener(v -> d.dismiss());
        retry.setOnClickListener(v -> {
            d.dismiss();
            downloadAndInstall(url, ver);
        });
        showDlg(d);
    }

    // ---------- UI-хелперы (Air-стиль, Glyde Sans) ----------

    LinearLayout header(String title) {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(18), dp(16), dp(18), dp(8));
        TextView back = tx("\u2190", 31f, TXT, true);
        back.setOnClickListener(v -> {
            audio.play("click");
            showMenu();
        });
        h.addView(back);
        TextView t = tx(title, 19, TXT, true);
        t.setLetterSpacing(0.04f);
        t.setTypeface(fontBold, android.graphics.Typeface.ITALIC);
        t.setShadowLayer(8, 0, dp(1), 0x66000000);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(14);
        h.addView(t, lp);
        return h;
    }

    LinearLayout menuBtnSm(CharSequence text, int fill, int textColor, View.OnClickListener clk) {
        LinearLayout w = menuBtn(text, fill, textColor, clk);
        try {
            TextView tv = (TextView) ((ViewGroup) w).getChildAt(0);
            tv.setTextSize(12.5f);
            tv.setPadding(dp(8), dp(8), dp(8), dp(8));
            tv.setSingleLine(true);
        } catch (Exception ignored) {}
        return w;
    }

    LinearLayout menuBtn(CharSequence text, int fill, int textColor, View.OnClickListener clk) {
        TextView b = tx(text, 16, textColor, true);
        b.setGravity(Gravity.CENTER);
        if ((fill >>> 24) > 0x80) {
            b.setBackground(solidTex(fill, dp(19)));
        } else {
            GradientDrawable mg = new GradientDrawable();
            mg.setColors(new int[]{0xC2251B3D, 0xD91A1130});
            mg.setCornerRadius(dp(19));
            mg.setStroke(dp(1), (fill & 0x00FFFFFF) | 0x33000000);
            b.setBackground(mg);
        }
        b.setPadding(dp(22), dp(10), dp(22), dp(10));
        b.setOnClickListener(clk);
        pressFx(b);
        LinearLayout wrap = new LinearLayout(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        b.setLayoutParams(blp);
        wrap.addView(b);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = dp(6);
        wrap.setLayoutParams(wlp);
        return wrap;
    }

    static boolean fakeNick(String n) {
        if (n == null) return true;
        String s = n.trim().toLowerCase();
        return s.equals("\u0441\u0430\u043C\u0441\u0430") || s.equals("\u0442\u0435\u0441\u0442")
                || s.equals("test") || s.equals("samsa");
    }

    final java.util.Map<String, android.graphics.Bitmap> texCache = new java.util.HashMap<>();

    android.graphics.Bitmap texBmp(String name) {
        try {
            android.graphics.Bitmap b = texCache.get(name);
            if (b == null) {
                b = android.graphics.BitmapFactory.decodeStream(getAssets().open("textures/ui/" + name + ".png"));
                if (b != null) texCache.put(name, b);
            }
            return b;
        } catch (Exception e) {
            return null;
        }
    }

    android.graphics.drawable.Drawable pillTex(int fill, int stroke) {
        return pillTex2("ui_chip_glass", fill, stroke);
    }

    android.graphics.drawable.Drawable pillTex2(String tex, int fill, int stroke) {
        android.graphics.Bitmap b = texBmp(tex);
        if (b == null) return pill(fill, stroke);
        int a = fill >>> 24;
        return new TexBg(b, dp(999), fill, (int) ((a == 0 ? 235 : a) * 0.55f), stroke, stroke != 0 ? dp(1) : 0);
    }

    android.graphics.drawable.Drawable solidTex(int fill, float rad) {
        boolean warm = ((fill >> 16) & 0xFF) > 120 && ((fill >> 8) & 0xFF) > 50 && (fill & 0xFF) < 170;
        android.graphics.Bitmap b = texBmp(warm ? "ui_btn_gold" : "ui_btn");
        if (b == null) return solid(fill, rad);
        int a = fill >>> 24;
        return new TexBg(b, rad, fill, Math.min(115, a == 0 ? 255 : a), 0x22FFFFFF, dp(1));
    }

    LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setPadding(dp(15), dp(14), dp(15), dp(14));
        android.graphics.Bitmap cb = texBmp("ui_card");
        if (cb != null) {
            l.setBackground(new TexBg(cb, dp(20), 0xC8201634, 95, 0x2EFFFFFF, dp(1)));
        } else {
            GradientDrawable bg = new GradientDrawable();
            bg.setColors(new int[]{0xC2201634, 0xD9180F28});
            bg.setCornerRadius(dp(20));
            bg.setStroke(dp(1), 0x33FFFFFF);
            l.setBackground(bg);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        l.setLayoutParams(lp);
        return l;
    }

    AlertDialog lastDlg;

    static final String[] AI_TIPS = {
        "Совет: добивай самс сериями — за серию дают больше Самса.",
        "Золотые самсы медленнее, но дают двойной счёт — не отпускай их.",
        "Элитная волна каждый 5-й номер — запасись здоровьем заранее.",
        "Держи дистанцию: ближний бой самс опаснее пуль.",
        "Прокачка скорострельности сильнее всего влияет на счёт.",
        "Монеты летят к тебе — не стой на месте, собирай на бегу.",
        "Босса легче водить по кругу — у него медленный разворот.",
        "Сложность Тяжёлая даёт больше счёта — попробуй рекорд.",
        "Правый джойстик стреляет туда, куда тянешь — целись в голову.",
        "Волна быстрее заканчивается, если не прятаться за стенами.",
        "Игра улучшается каждую неделю — проверяй обновления.",
        "Пауза сохраняет прогресс — можно вернуться к забегу позже.",
        "Разные карты = разные тактики: на песке меньше укрытий.",
        "Ложка бьёт быстрее на ближней дистанции — смело врывайся.",
        "Собирай монеты до конца волны — после волны они сгорают.",
        "Миниганн раскрывается с 8-й волны — береги патроны.",
        "Запись боя помогает чинить баги — оставь её включённой.",
        "Друзьям можно дарить подарки — это поднимает настроение.",
        "Каждый день игра подкидывает новый совет.",
        "Криты чаще выпадают по движущимся целям.",
        "Сброс прогресса — шанс побить свой рекорд с нуля.",
        "Лучший способ изучить игру — пройти 10 волн подряд.",
        "Уровень растёт от волн — соревнуйся с друзьями.",
        "Тяжёлый бой? Смени оружие в магазине.",
        "Чем больше волн, тем больше Самса — простая экономика.",
        "Включи вибрацию — тактильные удары делают бой сочнее.",
        "Музыка для боя отдельная — настраивается в настройках.",
        "Килл-серия без урона повышает множитель счёта.",
        "Играй с друзьями по коду — вместе веселее вдвое.",
        "Лайкай профили друзей — пусть знают, что ты их видишь.",
    };

    String aiTipOfTheDay() {
        int d = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR);
        return "🤖 " + AI_TIPS[Math.floorMod(d, AI_TIPS.length)];
    }

    void showEula() {
        LinearLayout body = dialogBody("Пользовательское соглашение",
                "Samsa Smash — игра про самс.\n\nИграя, ты соглашаешься: игра автоматически записывает обезличенную телеметрию, скриншоты и короткие фрагменты боя — это помогает чинить ошибки и улучшать игру.\n\nДанные не содержат личной информации и хранятся у разработчика. Покупки — по правилам магазина.\n\nНажимая кнопку ниже, ты принимаешь соглашение и разрешаешь автоматическую запись.");
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this, android.R.style.Theme_Translucent_NoTitleBar);
        b.setView(scrollWrap(body));
        b.setCancelable(false);
        final android.app.AlertDialog d = b.create();
        LinearLayout ok = gradBtn("Принимаю и играю", 0xFFFFB347, 0xFFFF8A3D, 0xFF1B1226, v -> {
            audio.play("click");
            prefs.setEulaAccepted(true);
            d.dismiss();
        });
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.topMargin = dp(14);
        body.addView(ok, olp);
        showDlg(d);
    }

    void showDlg(android.app.Dialog d) {
        try {
            if (lastDlg != null && lastDlg.isShowing() && lastDlg != d) lastDlg.dismiss();
        } catch (Exception ignored) {}
        if (d instanceof AlertDialog) lastDlg = (AlertDialog) d;
        d.show();
        blurify(d);
    }

    void rebuildSettings() {
        scrSettings.removeAllViews();
        buildSettings();
    }

    static volatile int perfBlurDiv = 2; // адаптивная графика: 2 = полное качество размытия

    android.graphics.Bitmap blurSnap() {
        try {
            android.view.View dv = getWindow().getDecorView();
            int w = dv.getWidth(), h = dv.getHeight();
            if (w <= 0 || h <= 0) return null;
            android.graphics.Bitmap sb = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(sb);
            dv.draw(cv);
            int div = Math.max(2, perfBlurDiv);
            int bw = Math.max(16, w / div), bh = Math.max(16, h / div);
            android.graphics.Bitmap small = android.graphics.Bitmap.createScaledBitmap(sb, bw, bh, true);
            sb.recycle();
            int[] px = new int[bw * bh];
            small.getPixels(px, 0, bw, 0, 0, bw, bh);
            int[] tmp = new int[bw * bh];
            int r = Math.max(3, Math.min(bw, bh) / 16);
            for (int pass = 0; pass < 3; pass++) {
                for (int y = 0; y < bh; y++) {
                    int row = y * bw;
                    int sa = 0, sr = 0, sg = 0, sbb = 0, cnt = 0;
                    for (int k = -r; k <= r; k++) {
                        int xx = Math.min(bw - 1, Math.max(0, k));
                        int c = px[row + xx];
                        sa += (c >>> 24); sr += ((c >> 16) & 255); sg += ((c >> 8) & 255); sbb += (c & 255); cnt++;
                    }
                    for (int x = 0; x < bw; x++) {
                        tmp[row + x] = ((sa / cnt) << 24) | ((sr / cnt) << 16) | ((sg / cnt) << 8) | (sbb / cnt);
                        int cAdd = px[row + Math.min(bw - 1, x + r + 1)];
                        int cSub = px[row + Math.max(0, x - r)];
                        sa += (cAdd >>> 24) - (cSub >>> 24);
                        sr += ((cAdd >> 16) & 255) - ((cSub >> 16) & 255);
                        sg += ((cAdd >> 8) & 255) - ((cSub >> 8) & 255);
                        sbb += (cAdd & 255) - (cSub & 255);
                    }
                }
                for (int x = 0; x < bw; x++) {
                    int sa = 0, sr = 0, sg = 0, sbb = 0, cnt = 0;
                    for (int k = -r; k <= r; k++) {
                        int yy = Math.min(bh - 1, Math.max(0, k));
                        int c = tmp[yy * bw + x];
                        sa += (c >>> 24); sr += ((c >> 16) & 255); sg += ((c >> 8) & 255); sbb += (c & 255); cnt++;
                    }
                    for (int y = 0; y < bh; y++) {
                        px[y * bw + x] = ((sa / cnt) << 24) | ((sr / cnt) << 16) | ((sg / cnt) << 8) | (sbb / cnt);
                        int cAdd = tmp[Math.min(bh - 1, y + r + 1) * bw + x];
                        int cSub = tmp[Math.max(0, y - r) * bw + x];
                        sa += (cAdd >>> 24) - (cSub >>> 24);
                        sr += ((cAdd >> 16) & 255) - ((cSub >> 16) & 255);
                        sg += ((cAdd >> 8) & 255) - ((cSub >> 8) & 255);
                        sbb += (cAdd & 255) - (cSub & 255);
                    }
                }
            }
            small.setPixels(px, 0, bw, 0, 0, bw, bh);
            android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
            cm.setSaturation(1.22f);
            android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas oc = new android.graphics.Canvas(out);
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
            p.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
            oc.drawBitmap(small, null, new android.graphics.Rect(0, 0, w, h), p);
            small.recycle();
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    // === Адаптивная графика: FPS-монитор в реальном времени, при просадках чуть снижает качество ===
    int perfTier = 0;
    int perfLowStreak = 0, perfHighStreak = 0;
    boolean perfGuardStarted = false;
    int lastPerfFps = 60;

    void startPerfGuard() {
        if (perfGuardStarted) return;
        perfGuardStarted = true;
        android.os.Handler h = new android.os.Handler(getMainLooper());
        final Runnable r = new Runnable() {
            int lastFrames = 0;
            long lastT = System.currentTimeMillis();
            @Override public void run() {
                try {
                    if (!isFinishing()) {
                        long t = System.currentTimeMillis();
                        int f = (gameView != null && gameView.renderer != null) ? gameView.renderer.frameCount : 0;
                        int fps = (int) Math.round((f - lastFrames) * 1000.0 / Math.max(1, t - lastT));
                        lastFrames = f;
                        lastT = t;
                        if (game != null && game.running && !game.paused && curScrName.equals("hud")) {
                            lastPerfFps = fps;
                            if (fps < 42) {
                                perfLowStreak++;
                                perfHighStreak = 0;
                            } else if (fps > 55) {
                                perfHighStreak++;
                                perfLowStreak = 0;
                            } else {
                                perfLowStreak = 0;
                                perfHighStreak = 0;
                            }
                            if (perfLowStreak >= 2 && perfTier < 2) {
                                perfTier++;
                                applyPerfTier();
                            } else if (perfHighStreak >= 8 && perfTier > 0) {
                                perfTier--;
                                applyPerfTier();
                            }
                        }
                    }
                } catch (Exception ignored) {}
                h.postDelayed(this, 1000);
            }
        };
        h.postDelayed(r, 1500);
    }

    void applyPerfTier() {
        perfBlurDiv = perfTier == 0 ? 2 : perfTier == 1 ? 3 : 5;
        try {
            if (gameView != null && gameView.renderer != null) gameView.renderer.perfTier = perfTier;
        } catch (Exception ignored) {}
    }

    void blurify(final android.app.Dialog d) {
        try {
            final android.view.Window w = d.getWindow();
            if (w == null) return;
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.setDimAmount(0f);
            final android.os.Handler h = new android.os.Handler(getMainLooper());
            final Runnable tick = new Runnable() {
                @Override public void run() {
                    if (!d.isShowing()) return;
                    try {
                        android.graphics.Bitmap b = blurSnap();
                        if (b != null) {
                            android.graphics.drawable.BitmapDrawable bd = new android.graphics.drawable.BitmapDrawable(getResources(), b);
                            bd.setFilterBitmap(true);
                            w.setBackgroundDrawable(bd);
                        }
                    } catch (Exception ignored) {}
                    h.postDelayed(this, 240);
                }
            };
            h.post(tick);
        } catch (Exception ignored) {}
    }

    View scrollWrap(View content) {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return sv;
    }

    LinearLayout dialogBody(String title, String msg) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(22), dp(24), dp(12));
        android.graphics.Bitmap db = texBmp("ui_panel");
        if (db != null) {
            body.setBackground(new TexBg(db, dp(24), 0xFF150D22, 88, 0x2EFFB347, dp(1)));
        } else {
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFF150D22);
            bg.setCornerRadius(dp(24));
            bg.setStroke(dp(1), 0x2EFFB347);
            body.setBackground(bg);
        }
        View strip = new View(this);
        GradientDrawable sg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFFB44CFF, 0xFFFFC24B});
        sg.setCornerRadius(dp(3));
        strip.setBackground(sg);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(5));
        stlp.bottomMargin = dp(14);
        body.addView(strip, stlp);
        TextView titleTx = tx(title, 17, TXT, true);
        titleTx.setLetterSpacing(0.03f);
        body.addView(titleTx);
        TextView m = tx(msg, 13, SUB, false);
        m.setPadding(0, dp(10), 0, 0);
        m.setMaxLines(10);
        body.addView(m);
        return body;
    }

    LinearLayout toggleRow(CharSequence title, boolean on, final ToggleCb cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(15), dp(11), dp(15), dp(11));
        row.setBackground(pillTex(0x14FFFFFF, 0x33FFFFFF));
        TextView t = tx(title, 14.5f, TXT, false);
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView sw = tx(on ? "ВКЛ" : "ВЫКЛ", 11, 0xFF1B1226, true);
        sw.setGravity(Gravity.CENTER);
        sw.setBackground(pillTex(on ? GREEN : 0x33FFFFFF, 0x55FFFFFF));
        sw.setPadding(dp(15), dp(7), dp(15), dp(7));
        final boolean[] state = {on};
        sw.setOnClickListener(v -> {
            state[0] = !state[0];
            sw.setText(state[0] ? "ВКЛ" : "ВЫКЛ");
            sw.setBackground(pillTex(state[0] ? GREEN : 0x33FFFFFF, 0x55FFFFFF));
            audio.play("click");
            cb.run(state[0]);
        });
        row.addView(sw);
        return row;
    }

    interface ToggleCb { void run(boolean v); }

    LinearLayout actionRow(CharSequence title, View.OnClickListener clk) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(5), dp(2), dp(5));
        TextView t = tx(title, 14.5f, ACCENT, true);
        t.setBackground(pillTex(0x14FFFFFF, 0x33FFFFFF));
        t.setPadding(dp(15), dp(12), dp(15), dp(12));
        t.setOnClickListener(clk);
        pressFx(t);
        row.addView(t, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    TextView sectionLabel(String text) {
        TextView s = tx(text, 11, ACCENT, true);
        s.setLetterSpacing(0.12f);
        s.setPadding(dp(12), dp(6), dp(12), dp(6));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x5914101E);
        g.setCornerRadius(dp(12));
        g.setStroke(dp(1), 0x44FFB347);
        s.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(20);
        lp.bottomMargin = dp(8);
        s.setLayoutParams(lp);
        return s;
    }

    LinearLayout gradBtn(String text, int c1, int c2, int textColor, View.OnClickListener clk) {
        TextView b = tx(text, 16, textColor, true);
        b.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{c1, c2});
        g.setCornerRadius(dp(19));
        b.setBackground(g);
        liveGradient(g, c1, c2);
        b.setPadding(dp(22), dp(10), dp(22), dp(10));
        b.setOnClickListener(clk);
        pressFx(b);
        LinearLayout wrap = new LinearLayout(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        b.setLayoutParams(blp);
        wrap.addView(b);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = dp(6);
        wrap.setLayoutParams(wlp);
        return wrap;
    }

    TextView center(String text, float sp, int color, boolean bold) {
        TextView t = tx(text, sp, color, bold);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(4);
        t.setLayoutParams(lp);
                t.setLetterSpacing(0.03f);
        t.setTypeface(fontBold, android.graphics.Typeface.ITALIC);
        return t;
    }

    static final java.util.HashMap<String, Integer> ICON_TINTS = new java.util.HashMap<>();
    static {
        ICON_TINTS.put("icon_chart.png", 0xFF54E0A0);
        ICON_TINTS.put("icon_wrench.png", 0xFFFFA94D);
        ICON_TINTS.put("icon_gift.png", 0xFFFFC24B);
        ICON_TINTS.put("icon_heart.png", 0xFFFF6B8A);
        ICON_TINTS.put("icon_bolt.png", 0xFFFFE066);
        ICON_TINTS.put("icon_star.png", 0xFFFFD24B);
        ICON_TINTS.put("icon_mic.png", 0xFFFF7AD9);
        ICON_TINTS.put("icon_flag.png", 0xFFFF8C42);
        ICON_TINTS.put("icon_trash.png", 0xFFFF5C5C);
        ICON_TINTS.put("icon_shield.png", 0xFF6FB7FF);
        ICON_TINTS.put("icon_gear.png", 0xFF9FA8DA);
        ICON_TINTS.put("icon_bell.png", 0xFFFFE066);
        ICON_TINTS.put("icon_joystick.png", 0xFF4DE1FF);
        ICON_TINTS.put("icon_users.png", 0xFF6FB7FF);
        ICON_TINTS.put("icon_crown.png", 0xFFFFD24B);
        ICON_TINTS.put("icon_play.png", 0xFF66E08A);
        ICON_TINTS.put("icon_shop.png", 0xFFB48CFF);
        ICON_TINTS.put("icon_players.png", 0xFF6FB7FF);
    }

    android.text.SpannableString iconIco(String asset, String label) {
        android.text.SpannableString ss = new android.text.SpannableString("   " + label);
        try {
            android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeStream(getAssets().open("textures/menu/" + asset));
            int px = dp(21);
            bmp = android.graphics.Bitmap.createScaledBitmap(bmp, px, px, true);
            android.graphics.drawable.Drawable d = new android.graphics.drawable.BitmapDrawable(getResources(), bmp);
            Integer tc = ICON_TINTS.get(asset);
            if (tc != null) d.setColorFilter(tc, android.graphics.PorterDuff.Mode.SRC_IN);
            d.setBounds(0, 0, px, px);
            ss.setSpan(new android.text.style.ImageSpan(d, android.text.style.ImageSpan.ALIGN_BOTTOM), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        } catch (Exception ignored) {
        }
        return ss;
    }

    CharSequence coinText(String s) {
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(s);
        try {
            android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeStream(getAssets().open("textures/menu/coin.png"));
            int px = dp(17);
            bmp = android.graphics.Bitmap.createScaledBitmap(bmp, px, px, true);
            android.graphics.drawable.Drawable d = new android.graphics.drawable.BitmapDrawable(getResources(), bmp);
            d.setBounds(0, 0, px, px);
            int from = 0;
            while (true) {
                int i = sb.toString().indexOf("@c", from);
                if (i < 0) break;
                sb.setSpan(new android.text.style.ImageSpan(d, android.text.style.ImageSpan.ALIGN_BOTTOM), i, i + 2, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                from = i + 2;
            }
        } catch (Exception ignored) {
        }
        return sb;
    }

    TextView tx(CharSequence text, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(bold ? fontBold : fontReg);
        return t;
    }

    GradientDrawable solid(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(radius);
        d.setColor(color);
        return d;
    }

    GradientDrawable pill(int fill, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(999));
        d.setColor(fill);
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    static final java.util.ArrayList<GradientDrawable> liveBgs = new java.util.ArrayList<>();
    static android.animation.ValueAnimator liveAnim;

    GradientDrawable orbsBg() {
        final GradientDrawable d = new GradientDrawable();
        d.setColors(new int[]{0xFF120C1E, 0xFF1C1230, 0xFF120C1E});
        d.setOrientation(GradientDrawable.Orientation.TL_BR);
        synchronized (liveBgs) { liveBgs.add(d); }
        if (liveAnim == null) {
            liveAnim = android.animation.ValueAnimator.ofFloat(0f, 1f);
            liveAnim.setDuration(11000);
            liveAnim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            liveAnim.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            final android.animation.ArgbEvaluator ev = new android.animation.ArgbEvaluator();
            liveAnim.addUpdateListener(a -> {
                float t2 = (float) a.getAnimatedValue();
                int[] a1 = {0xFF120C1E, 0xFF1C1230, 0xFF120C1E};
                int[] a2 = {0xFF180F2B, 0xFF261948, 0xFF180F2B};
                int[] mix = new int[3];
                for (int k = 0; k < 3; k++) mix[k] = (Integer) ev.evaluate(t2, a1[k], a2[k]);
                synchronized (liveBgs) {
                    for (GradientDrawable g : liveBgs) g.setColors(mix);
                }
            });
            liveAnim.start();
        }
        return d;
    }

    void liveGradient(final GradientDrawable g, final int c1, final int c2) {
        android.animation.ValueAnimator an = android.animation.ValueAnimator.ofFloat(0f, 1f);
        an.setDuration(2600);
        an.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        an.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        final android.animation.ArgbEvaluator ev = new android.animation.ArgbEvaluator();
        an.addUpdateListener(a -> {
            float t2 = ((float) a.getAnimatedValue()) * 0.32f;
            int l1 = (Integer) ev.evaluate(t2, c1, 0xFFFFFFFF);
            int l2 = (Integer) ev.evaluate(t2, c2, 0xFFFFFFFF);
            g.setColors(new int[]{l1, l2});
        });
        an.start();
    }

    GradientDrawable dimBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColors(new int[]{0xE616101F, 0xE6251B31});
        d.setOrientation(GradientDrawable.Orientation.TL_BR);
        return d;
    }

    static void pressFx(View v) {
        v.setOnTouchListener((view, ev) -> {
            if (ev.getAction() == MotionEvent.ACTION_DOWN)
                view.animate().scaleX(.95f).scaleY(.95f).setDuration(70).start();
            else if (ev.getAction() == MotionEvent.ACTION_UP || ev.getAction() == MotionEvent.ACTION_CANCEL)
                view.animate().scaleX(1f).scaleY(1f).setDuration(93).start();
            return false;
        });
    }

    int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    android.graphics.Bitmap vignetteBitmap() {
        int S = 220;
        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(S, S, android.graphics.Bitmap.Config.ARGB_8888);
        float c = S / 2f;
        for (int y = 0; y < S; y++) {
            for (int x = 0; x < S; x++) {
                float dx = (x - c) / c, dy = (y - c) / c;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                float a = Math.max(0f, Math.min(1f, (d - 0.52f) / 0.55f));
                a = a * a * (3 - 2 * a);
                int ai = (int) (a * 210);
                bmp.setPixel(x, y, (ai << 24) | (172 << 16) | (18 << 8) | 30);
            }
        }
        return bmp;
    }

    String versionLabel() {
        return "V" + versionName();
    }

    String versionFull() {
        return "V" + versionName() + "-Build " + buildNumber() + " " + codename() + "  ·  " + channelLabel();
    }

    String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "1.1";
        }
    }

    void toast(String s) {
        runOnUiThread(() -> Toast.makeText(this, s, Toast.LENGTH_SHORT).show());
    }

    static String readAll(HttpURLConnection c) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = r.readLine()) != null) sb.append(line);
        r.close();
        return sb.toString();
    }

    static int cmpVer(String a, String b) {
        // схема X.Y.Z.W.BUILD — сравниваем по частям, суффиксы ("-beta", " (Build 34)") игнорируем
        String[] pa = a.trim().split("[.\\-+_]"), pb = b.trim().split("[.\\-+_]");
        for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
            long na = i < pa.length ? parseVerPart(pa[i]) : 0;
            long nb = i < pb.length ? parseVerPart(pb[i]) : 0;
            if (na != nb) return na > nb ? 1 : -1;
        }
        return 0;
    }

    static long parseVerPart(String s) {
        StringBuilder d = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= '0' && ch <= '9') d.append(ch);
            else break;
        }
        try { return d.length() == 0 ? 0 : Long.parseLong(d.toString()); }
        catch (Exception e) { return 0; }
    }

    static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }
}
