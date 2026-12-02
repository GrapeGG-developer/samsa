package lol.purple.samsa;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.Editable;
import android.text.TextWatcher;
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
    static final int ACCENT = 0xFFA855F7, GREEN = 0xFF66BC59, GOLD = 0xFFFFC94A;
    static final int TXT = 0xFFF4F0F9, SUB = 0xFFA79BB8;

    static final String REPO = "GrapeGG-developer/samsa";
    static final String GH_TOKEN = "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";

    Prefs prefs;
    Audio audio;
    Game game;
    GameView gameView;
    FrameLayout root, overlay;
    LinearLayout scrMenu, scrHud, scrLevel, scrDeath, scrShop, scrFriends, scrSettings;
    TextView hudHp, hudXp, hudWave, hudCoins, hudLevel, btnShock;
    View hpFill, xpFill;
    LinearLayout levelCards, deathStats, shopList, friendsList;
    TextView waveBanner;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = getWindow();
        w.setStatusBarColor(BG1);
        w.setNavigationBarColor(BG1);
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        prefs = new Prefs(this);
        audio = new Audio();
        audio.enabled = prefs.sound();
        game = new Game();
        game.skin = prefs.skin();
        game.qualityCap = prefs.quality() == 1 ? 420 : 160;
        game.listener = new Game.Listener() {
            @Override public void onLevelUp(final List<Integer> offers) {
                runOnUiThread(() -> showLevelUp(offers));
            }
            @Override public void onDeath() {
                runOnUiThread(MainActivity.this::showDeath);
            }
            @Override public void onWave(final int wave) {
                runOnUiThread(() -> showBanner("Волна " + wave));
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
            @Override public void onCoin() {}
            @Override public void onSound(final String name) {
                if (audio.enabled) audio.play(name);
            }
        };

        gameView = new GameView(this, game);
        root = new FrameLayout(this);
        root.addView(gameView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        overlay = new FrameLayout(this);
        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        buildScreens();
        showMenu();
        checkUpdates(true);
    }

    // ---------- экраны ----------

    void buildScreens() {
        scrMenu = screen();
        scrHud = screen();
        scrLevel = screen();
        scrDeath = screen();
        scrShop = screen();
        scrFriends = screen();
        scrSettings = screen();

        buildMenu();
        buildHud();
        buildLevel();
        buildDeath();
        buildShop();
        buildFriends();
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

    void showOnly(LinearLayout target) {
        LinearLayout[] all = {scrMenu, scrHud, scrLevel, scrDeath, scrShop, scrFriends, scrSettings};
        for (LinearLayout s : all) s.setVisibility(s == target ? View.VISIBLE : View.GONE);
        btnShock.setVisibility(target == scrHud ? View.VISIBLE : View.GONE);
    }

    void buildMenu() {
        scrMenu.setBackground(orbsBg());
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(24), dp(60), dp(24), dp(40));
        sv.addView(c);
        scrMenu.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) {
                o.setOval(0, 0, v.getWidth(), v.getHeight());
            }
        });
        logo.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(110), dp(110));
        lp.bottomMargin = dp(16);
        c.addView(logo, lp);

        c.addView(center("САМСА", 40, TXT, true));
        TextView sub = tx("Треугольное нашествие", 15, SUB, false);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        slp.bottomMargin = dp(8);
        c.addView(sub, slp);

        TextView ver = tx("v" + versionName() + "  ·  лучшая волна: " + prefs.bestWave(), 12, ACCENT, true);
        ver.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.bottomMargin = dp(28);
        c.addView(ver, vlp);

        c.addView(menuBtn("\u25B6  ИГРАТЬ", ACCENT, 0xFF1B1226, v -> {
            audio.play("click");
            startGame();
        }));
        c.addView(menuBtn("\uD83D\uDED2  Магазин", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            refreshShop();
            showOnly(scrShop);
        }));
        c.addView(menuBtn("\uD83D\uDC65  Друзья", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            refreshFriends();
            showOnly(scrFriends);
        }));
        c.addView(menuBtn("\u2699  Настройки", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            showOnly(scrSettings);
        }));
    }

    void buildHud() {
        scrHud.setPadding(dp(14), dp(12), dp(14), dp(14));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        hudWave = tx("Волна 1", 15, TXT, true);
        top.addView(hudWave);
        LinearLayout spacer = new LinearLayout(this);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        hudCoins = tx("\uD83E\uDD5F 0", 15, GOLD, true);
        top.addView(hudCoins);
        TextView menu = tx("  \u2630", 18, SUB, true);
        menu.setOnClickListener(v -> {
            audio.play("click");
            game.paused = true;
            showMenu();
        });
        top.addView(menu);
        scrHud.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        // HP
        LinearLayout hpRow = new LinearLayout(this);
        hpRow.setOrientation(LinearLayout.HORIZONTAL);
        hpRow.setGravity(Gravity.CENTER_VERTICAL);
        hpRow.addView(tx("❤", 12, 0xFFFF6B7A, true));
        FrameLayout hpBar = new FrameLayout(this);
        hpBar.setBackground(pill(0x33FFFFFF, 0));
        hpFill = new View(this);
        GradientDrawable hfb = new GradientDrawable();
        hfb.setCornerRadius(dp(999));
        hfb.setColor(0xFFFF5D6C);
        hpFill.setBackground(hfb);
        hpBar.addView(hpFill, new FrameLayout.LayoutParams(dp(160), dp(12)));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(170), dp(12));
        hlp.leftMargin = dp(8);
        hpRow.addView(hpBar, hlp);
        hudHp = tx("100", 11, SUB, false);
        hudHp.setPadding(dp(8), 0, 0, 0);
        hpRow.addView(hudHp);
        scrHud.addView(hpRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // XP
        LinearLayout xpRow = new LinearLayout(this);
        xpRow.setOrientation(LinearLayout.HORIZONTAL);
        xpRow.setGravity(Gravity.CENTER_VERTICAL);
        hudLevel = tx("Ур. 1", 11, ACCENT, true);
        xpRow.addView(hudLevel);
        FrameLayout xpBar = new FrameLayout(this);
        xpBar.setBackground(pill(0x33FFFFFF, 0));
        xpFill = new View(this);
        GradientDrawable xfb = new GradientDrawable();
        xfb.setCornerRadius(dp(999));
        xfb.setColor(ACCENT);
        xpFill.setBackground(xfb);
        xpBar.addView(xpFill, new FrameLayout.LayoutParams(dp(120), dp(8)));
        LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(dp(130), dp(8));
        xlp.leftMargin = dp(8);
        xpRow.addView(xpBar, xlp);
        LinearLayout.LayoutParams xl2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        xl2.topMargin = dp(6);
        scrHud.addView(xpRow, xl2);

        // кнопка шок-волны
        btnShock = tx("\u25CE ШОК", 13, 0xFF1B1226, true);
        btnShock.setGravity(Gravity.CENTER);
        GradientDrawable sb = new GradientDrawable();
        sb.setCornerRadius(dp(20));
        sb.setColor(GREEN);
        btnShock.setBackground(sb);
        btnShock.setPadding(dp(18), dp(11), dp(18), dp(11));
        btnShock.setOnClickListener(v -> game.tapShock());
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
        bl.rightMargin = dp(16);
        bl.bottomMargin = dp(24);
        overlay.addView(btnShock, bl);
        btnShock.setVisibility(View.GONE);
    }

    void buildLevel() {
        scrLevel.setBackground(dimBg());
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setPadding(dp(22), 0, dp(22), 0);
        scrLevel.addView(c, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        c.addView(center("НОВЫЙ УРОВЕНЬ!", 24, GOLD, true));
        TextView sub = tx("Выбери улучшение", 13, SUB, false);
        sub.setGravity(Gravity.CENTER);
        c.addView(sub);
        levelCards = new LinearLayout(this);
        levelCards.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(18);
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
        c.addView(center("\uD83E\uDD5F САМСЫ ПОБЕДИЛИ", 24, 0xFFFF6B7A, true));
        deathStats = new LinearLayout(this);
        deathStats.setOrientation(LinearLayout.VERTICAL);
        deathStats.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16);
        lp.bottomMargin = dp(20);
        c.addView(deathStats, lp);
        c.addView(menuBtn("\u25B6  Ещё раз", ACCENT, 0xFF1B1226, v -> {
            audio.play("click");
            startGame();
        }));
        c.addView(menuBtn("\u2190  В меню", 0x22FFFFFF, TXT, v -> {
            audio.play("click");
            showMenu();
        }));
    }

    void buildShop() {
        scrShop.setBackground(orbsBg());
        LinearLayout head = header("\uD83D\uDED2 Магазин");
        head.setOnClickListener(v -> showMenu());
        scrShop.addView(head);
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
        LinearLayout head = header("\uD83D\uDC65 Друзья");
        head.setOnClickListener(v -> showMenu());
        scrFriends.addView(head);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        friendsList = new LinearLayout(this);
        friendsList.setOrientation(LinearLayout.VERTICAL);
        friendsList.setPadding(dp(18), dp(8), dp(18), dp(40));
        sv.addView(friendsList);
        scrFriends.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    void buildSettings() {
        scrSettings.setBackground(orbsBg());
        LinearLayout head = header("\u2699 Настройки");
        head.setOnClickListener(v -> showMenu());
        scrSettings.addView(head);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(8), dp(18), dp(40));
        sv.addView(c);
        scrSettings.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        c.addView(toggleRow("\u23F0 Звук", prefs.sound(), v -> {
            prefs.setSound(v);
            audio.enabled = v;
        }));
        c.addView(toggleRow("\u26A1 Вибрация", prefs.vibra(), v -> prefs.setVibra(v)));
        c.addView(toggleRow("\u2728 Мощная графика", prefs.quality() == 1, v -> {
            prefs.setQuality(v ? 1 : 0);
            game.qualityCap = v ? 420 : 160;
        }));

        c.addView(sectionLabel("КОД РАЗРАБОТЧИКА"));
        LinearLayout codeRow = new LinearLayout(this);
        codeRow.setOrientation(LinearLayout.HORIZONTAL);
        codeRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText code = new EditText(this);
        code.setHint("введи код…");
        code.setHintTextColor(0x55FFFFFF);
        code.setTextColor(TXT);
        code.setTextSize(14);
        code.setSingleLine(true);
        code.setPadding(dp(16), 0, dp(16), 0);
        code.setBackground(pill(0x14FFFFFF, 0x2EFFFFFF));
        codeRow.addView(code, new LinearLayout.LayoutParams(0, dp(48), 1f));
        TextView apply = tx("OK", 14, 0xFF1B1226, true);
        apply.setGravity(Gravity.CENTER);
        GradientDrawable ab = new GradientDrawable();
        ab.setCornerRadius(dp(16));
        ab.setColor(GREEN);
        apply.setBackground(ab);
        apply.setPadding(dp(20), dp(12), dp(20), dp(12));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.leftMargin = dp(10);
        codeRow.addView(apply, alp);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(10);
        c.addView(codeRow, clp);
        apply.setOnClickListener(v -> {
            if (code.getText().toString().trim().equalsIgnoreCase("purple")) {
                prefs.setDev(true);
                prefs.setCoins(prefs.coins() + 9999);
                toast("\u2728 Код принят! Всё открыто +9999 монет");
                audio.play("level");
            } else {
                toast("Неверный код");
            }
        });

        c.addView(sectionLabel("ОБНОВЛЕНИЯ"));
        c.addView(actionRow("\u2191 Проверить обновления", v -> checkUpdates(false)));
        c.addView(actionRow("\u267B Сбросить прогресс", v -> {
            prefs.reset();
            game.skin = "purple";
            toast("Прогресс сброшен");
            showMenu();
        }));
        c.addView(sectionLabel("О ПРИЛОЖЕНИИ"));
        TextView about = tx("Самса v" + versionName() + "\nПроект: https://github.com/GrapeGG-developer/samsa\n© 2026 Purple", 13, SUB, false);
        about.setLineSpacing(dp(5), 1f);
        LinearLayout.LayoutParams alp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp2.topMargin = dp(8);
        c.addView(about, alp2);
    }

    // ---------- магазин / друзья ----------

    static final String[][] SKINS = {
            {"purple", "Фиолетовый", "#A855F7", "0"},
            {"gold", "Золотой", "#FFD24A", "149"},
            {"neon", "Неон", "#39FF6A", "199"},
            {"ice", "Ледяной", "#6BD5FF", "199"},
            {"fire", "Огненный", "#FF7A3D", "249"},
            {"chef", "Шеф-повар", "#F2F2FF", "299"},
    };

    void refreshShop() {
        shopList.removeAllViews();
        boolean dev = prefs.dev();
        List<String> owned = prefs.ownedSkins();
        for (String[] sk : SKINS) {
            LinearLayout card = card();
            card.setGravity(Gravity.CENTER_VERTICAL);
            View dot = new View(this);
            GradientDrawable dd = new GradientDrawable();
            dd.setShape(GradientDrawable.OVAL);
            dd.setColor(android.graphics.Color.parseColor(sk[2]));
            dot.setBackground(dd);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(44), dp(44));
            dlp.rightMargin = dp(14);
            card.addView(dot, dlp);

            LinearLayout mid = new LinearLayout(this);
            mid.setOrientation(LinearLayout.VERTICAL);
            mid.addView(tx(sk[1], 15, TXT, true));
            TextView price = tx(dev || owned.contains(sk[0]) ? "Открыт" : (sk[3].equals("0") ? "Бесплатно" : sk[3] + " монет"), 12, SUB, false);
            price.setPadding(0, dp(3), 0, 0);
            mid.addView(price);
            card.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            boolean isOwned = dev || owned.contains(sk[0]) || sk[3].equals("0");
            TextView btn;
            if (prefs.skin().equals(sk[0])) {
                btn = tx("Выбран", 12, SUB, true);
            } else if (isOwned) {
                btn = tx("Выбрать", 12, 0xFF1B1226, true);
                btn.setBackground(solid(ACCENT, dp(15)));
                btn.setOnClickListener(v -> {
                    prefs.setSkin(sk[0]);
                    game.skin = sk[0];
                    audio.play("click");
                    refreshShop();
                });
            } else {
                btn = tx("Купить", 12, 0xFF1B1226, true);
                btn.setBackground(solid(GOLD, dp(15)));
                btn.setOnClickListener(v -> showBuyError());
            }
            btn.setGravity(Gravity.CENTER);
            btn.setPadding(dp(15), dp(8), dp(15), dp(8));
            card.addView(btn);
        }
        TextView note = tx("Донат временно недоступен — покупки за монеты тоже. Код разработчика открывает всё!", 11.5f, SUB, false);
        note.setPadding(dp(6), dp(10), dp(6), 0);
        shopList.addView(note);
    }

    void showBuyError() {
        LinearLayout body = dialogBody("Покупка недоступна", "Оплата временно недоступна. Попробуй позже — или введи код разработчика в настройках ;)");
        AlertDialog d = new AlertDialog.Builder(this).setView(body).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        d.show();
        audio.play("hurt");
    }

    void refreshFriends() {
        friendsList.removeAllViews();
        List<String> friends = prefs.friends();
        for (String f : friends) {
            String[] parts = f.split("\\|");
            String name = parts[0];
            String lvl = parts.length > 1 ? parts[1] : "1";
            LinearLayout card = card();
            card.setGravity(Gravity.CENTER_VERTICAL);
            TextView av = tx(name.substring(0, 1), 17, TXT, true);
            av.setGravity(Gravity.CENTER);
            GradientDrawable ab = new GradientDrawable();
            ab.setShape(GradientDrawable.OVAL);
            ab.setColor(0x33A855F7);
            av.setBackground(ab);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(46), dp(46));
            alp.rightMargin = dp(12);
            card.addView(av, alp);
            LinearLayout mid = new LinearLayout(this);
            mid.setOrientation(LinearLayout.VERTICAL);
            mid.addView(tx(name, 14.5f, TXT, true));
            TextView st = tx("Лучшая волна: " + lvl, 11.5f, SUB, false);
            st.setPadding(0, dp(2), 0, 0);
            mid.addView(st);
            card.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView gift = tx("\uD83E\uDD5F Подарок", 11.5f, 0xFF1B1226, true);
            gift.setGravity(Gravity.CENTER);
            gift.setBackground(solid(GREEN, dp(14)));
            gift.setPadding(dp(12), dp(7), dp(12), dp(7));
            gift.setOnClickListener(v -> {
                audio.play("coin");
                toast("Подарок отправлен: " + name);
            });
            card.addView(gift);
        }

        LinearLayout addRow = new LinearLayout(this);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        addRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText code = new EditText(this);
        code.setHint("Код друга…");
        code.setHintTextColor(0x55FFFFFF);
        code.setTextColor(TXT);
        code.setTextSize(14);
        code.setSingleLine(true);
        code.setPadding(dp(16), 0, dp(16), 0);
        code.setBackground(pill(0x14FFFFFF, 0x2EFFFFFF));
        addRow.addView(code, new LinearLayout.LayoutParams(0, dp(48), 1f));
        TextView add = tx("Добавить", 13, 0xFF1B1226, true);
        add.setGravity(Gravity.CENTER);
        add.setBackground(solid(ACCENT, dp(16)));
        add.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.leftMargin = dp(10);
        addRow.addView(add, alp);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(14);
        friendsList.addView(addRow, rlp);
        add.setOnClickListener(v -> {
            String cd = code.getText().toString().trim();
            if (cd.isEmpty()) {
                toast("Введи код");
                return;
            }
            prefs.addFriend("Друг_" + cd + "|" + (1 + (int) (Math.random() * 12)));
            audio.play("click");
            toast("Друг добавлен!");
            refreshFriends();
        });
    }

    // ---------- игровые события ----------

    void startGame() {
        game.skin = prefs.skin();
        game.start();
        showOnly(scrHud);
        showBanner("Волна 1");
    }

    void showMenu() {
        game.paused = true;
        game.running = false;
        showOnly(scrMenu);
    }

    void showLevelUp(final List<Integer> offers) {
        game.paused = true;
        levelCards.removeAllViews();
        for (final Integer id : offers) {
            LinearLayout card = card();
            card.setOrientation(LinearLayout.VERTICAL);
            card.addView(tx(Game.upgName(id), 15, GOLD, true));
            TextView d = tx(Game.upgDesc(id), 12.5f, SUB, false);
            d.setPadding(0, dp(4), 0, 0);
            card.addView(d);
            card.setOnClickListener(v -> {
                audio.play("click");
                game.applyUpgrade(id);
                showOnly(scrHud);
            });
            levelCards.addView(card);
        }
        showOnly(scrLevel);
    }

    void showDeath() {
        prefs.setCoins(prefs.coins() + game.runCoins);
        prefs.bestWave(game.wave);
        prefs.bestKills(game.kills);
        deathStats.removeAllViews();
        deathStats.addView(center("Волна: " + game.wave, 16, TXT, true));
        deathStats.addView(center("Убито самс: " + game.kills, 14, SUB, false));
        deathStats.addView(center("Монет заработано: " + game.runCoins, 14, GOLD, false));
        showOnly(scrDeath);
        audio.play("boom");
    }

    void showBanner(final String text) {
        waveBanner.setText(text);
        waveBanner.setAlpha(0f);
        waveBanner.setTranslationY(dp(18));
        waveBanner.animate().alpha(1f).translationY(0f).setDuration(280).withEndAction(() ->
                waveBanner.animate().alpha(0f).setStartDelay(700).setDuration(320).start()).start();
    }

    final Runnable hudTick = new Runnable() {
        @Override
        public void run() {
            if (scrHud.getVisibility() == View.VISIBLE) {
                hudWave.setText("Волна " + game.wave);
                hudCoins.setText("\uD83E\uDD5F " + game.runCoins);
                hudLevel.setText("Ур. " + game.level);
                hudHp.setText((int) game.hp + "/" + (int) game.hpMax);
                float hpFrac = game.hpMax > 0 ? game.hp / game.hpMax : 0;
                hpFill.getLayoutParams().width = Math.max(dp(2), (int) (dp(160) * hpFrac));
                hpFill.requestLayout();
                float xpFrac = game.xpNeed > 0 ? (float) game.xp / game.xpNeed : 0;
                xpFill.getLayoutParams().width = Math.max(dp(2), (int) (dp(120) * xpFrac));
                xpFill.requestLayout();
                if (game.shockCd > 0) {
                    btnShock.setText("\u25CE " + (int) Math.ceil(game.shockCd));
                    btnShock.setAlpha(0.55f);
                } else {
                    btnShock.setText("\u25CE ШОК");
                    btnShock.setAlpha(1f);
                }
            }
            overlay.postDelayed(this, 120);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        overlay.removeCallbacks(hudTick);
        overlay.post(hudTick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        overlay.removeCallbacks(hudTick);
        game.paused = true;
    }

    // ---------- обновления (GitHub) ----------

    void checkUpdates(boolean silent) {
        if (!silent) toast("Проверяю обновления…");
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(
                        "https://api.github.com/repos/" + REPO + "/releases/latest").openConnection();
                c.setRequestProperty("User-Agent", "samsa");
                c.setRequestProperty("Authorization", "token " + GH_TOKEN);
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                String body = readAll(c);
                if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
                JSONObject o = new JSONObject(body);
                String latest = o.getString("tag_name").replaceFirst("^v", "").trim();
                String notes = o.optString("body", "");
                String apkUrl = null;
                JSONArray assets = o.getJSONArray("assets");
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    if (a.getString("name").endsWith(".apk")) {
                        apkUrl = a.getString("browser_download_url");
                        break;
                    }
                }
                if (cmpVer(latest, versionName()) > 0 && apkUrl != null) {
                    final String fUrl = apkUrl, fVer = latest, fNotes = notes;
                    runOnUiThread(() -> showUpdateDialog(fVer, fNotes, fUrl));
                } else if (!silent) {
                    toast("У вас последняя версия " + versionName());
                }
            } catch (Exception e) {
                if (!silent) toast("Не проверить: " + e.getMessage());
            }
        }).start();
    }

    void showUpdateDialog(String ver, String notes, String url) {
        LinearLayout body = dialogBody("Обновление " + ver, notes.isEmpty() ? "Улучшения и исправления" : notes);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        row.setPadding(0, dp(16), 0, 0);
        TextView later = tx("Позже", 13, SUB, true);
        later.setPadding(dp(14), dp(10), dp(14), dp(10));
        row.addView(later);
        TextView go = tx("Обновиться", 13, 0xFF1B1226, true);
        go.setBackground(solid(ACCENT, dp(15)));
        go.setPadding(dp(18), dp(10), dp(18), dp(10));
        row.addView(go);
        ((LinearLayout) body).addView(row);
        AlertDialog d = new AlertDialog.Builder(this).setView(body).create();
        d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        later.setOnClickListener(v -> d.dismiss());
        go.setOnClickListener(v -> {
            d.dismiss();
            downloadAndInstall(url, ver);
        });
        d.show();
    }

    void downloadAndInstall(String url, String ver) {
        toast("Скачиваю обновление…");
        new Thread(() -> {
            try {
                File dir = new File(getExternalFilesDir(null), "updates");
                dir.mkdirs();
                File out = new File(dir, "samsa-" + ver + ".apk");
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setRequestProperty("User-Agent", "samsa");
                c.setConnectTimeout(10000);
                c.setReadTimeout(60000);
                InputStream in = c.getInputStream();
                FileOutputStream fo = new FileOutputStream(out);
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) fo.write(buf, 0, n);
                fo.close();
                in.close();
                Uri uri = Uri.parse("content://lol.purple.samsa.apkprov/" + out.getName());
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(uri, "application/vnd.android.package-archive");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                runOnUiThread(() -> {
                    toast("Устанавливаю…");
                    startActivity(i);
                });
            } catch (Exception e) {
                toast("Ошибка загрузки: " + e.getMessage());
            }
        }).start();
    }

    // ---------- UI-хелперы ----------

    LinearLayout header(String title) {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(18), dp(16), dp(18), dp(8));
        TextView back = tx("\u2190", 22, TXT, true);
        back.setOnClickListener(v -> {
            audio.play("click");
            showMenu();
        });
        h.addView(back);
        TextView t = tx(title, 19, TXT, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(14);
        h.addView(t, lp);
        return h;
    }

    LinearLayout menuBtn(String text, int fill, int textColor, View.OnClickListener clk) {
        TextView b = tx(text, 16, textColor, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(solid(fill, dp(19)));
        b.setPadding(dp(22), dp(15), dp(22), dp(15));
        b.setOnClickListener(clk);
        pressFx(b);
        LinearLayout wrap = new LinearLayout(this);
        wrap.addView(b);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        wlp.topMargin = dp(11);
        wrap.setLayoutParams(wlp);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        b.setLayoutParams(blp);
        return wrap;
    }

    LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setPadding(dp(15), dp(14), dp(15), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x14FFFFFF);
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), 0x2EFFFFFF);
        l.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        shopList.addView(l, lp);
        return l;
    }

    LinearLayout dialogBody(String title, String msg) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(22), dp(24), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF211830);
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(1), 0x33FFFFFF);
        body.setBackground(bg);
        body.addView(tx(title, 17, TXT, true));
        TextView m = tx(msg, 13, SUB, false);
        m.setPadding(0, dp(10), 0, 0);
        m.setMaxLines(10);
        body.addView(m);
        return body;
    }

    LinearLayout toggleRow(String title, boolean on, final ToggleCb cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(11), dp(4), dp(11));
        TextView t = tx(title, 14.5f, TXT, false);
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView sw = tx(on ? "ВКЛ" : "ВЫКЛ", 11, 0xFF1B1226, true);
        sw.setGravity(Gravity.CENTER);
        sw.setBackground(solid(on ? GREEN : 0x33FFFFFF, dp(13)));
        sw.setPadding(dp(15), dp(7), dp(15), dp(7));
        final boolean[] state = {on};
        sw.setOnClickListener(v -> {
            state[0] = !state[0];
            sw.setText(state[0] ? "ВКЛ" : "ВЫКЛ");
            sw.setBackground(solid(state[0] ? GREEN : 0x33FFFFFF, dp(13)));
            audio.play("click");
            cb.run(state[0]);
        });
        row.addView(sw);
        return row;
    }

    interface ToggleCb { void run(boolean v); }

    LinearLayout actionRow(String title, View.OnClickListener clk) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(12), dp(4), dp(12));
        TextView t = tx(title, 14.5f, ACCENT, true);
        t.setOnClickListener(clk);
        row.addView(t);
        return row;
    }

    TextView sectionLabel(String text) {
        TextView s = tx(text, 11, ACCENT, true);
        s.setLetterSpacing(0.12f);
        s.setPadding(dp(4), dp(22), 0, dp(6));
        return s;
    }

    TextView center(String text, float sp, int color, boolean bold) {
        TextView t = tx(text, sp, color, bold);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(4);
        t.setLayoutParams(lp);
        return t;
    }

    TextView tx(String text, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(bold ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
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

    GradientDrawable orbsBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColors(new int[]{BG1, BG2, BG1});
        d.setOrientation(GradientDrawable.Orientation.TL_BR);
        return d;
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
                view.animate().scaleX(.95f).scaleY(.95f).setDuration(90).start();
            else if (ev.getAction() == MotionEvent.ACTION_UP || ev.getAction() == MotionEvent.ACTION_CANCEL)
                view.animate().scaleX(1f).scaleY(1f).setDuration(150).start();
            return false;
        });
    }

    int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "1.0";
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
        String[] pa = a.split("\\."), pb = b.split("\\.");
        for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
            int na = i < pa.length ? parseIntSafe(pa[i]) : 0;
            int nb = i < pb.length ? parseIntSafe(pb[i]) : 0;
            if (na != nb) return na > nb ? 1 : -1;
        }
        return 0;
    }

    static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }
}
