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
    static final String GH_TOKEN = ""; // репозиторий публичный — токен в коде не нужен

    Prefs prefs;
    Audio audio;
    Game game;
    GameView gameView;
    FrameLayout overlay;
    LinearLayout scrMenu, scrMap, scrHud, scrLevel, scrDeath, scrShop, scrFriends, scrSettings;
    TextView hudHp, hudXp, hudWave, hudCoins, hudLevel, hudWeapon;
    View hpFill, xpFill;
    LinearLayout levelCards, deathStats, shopList, friendsList;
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
        audio = new Audio(this);
        audio.enabled = prefs.sound();
        game = new Game();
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
            @Override public void onSound(final String name) {
                if (audio.enabled) audio.play(name);
            }
        };

        gameView = new GameView(this, game);
        lol.purple.samsa.Renderer.assets = getAssets();
        FrameLayout root = new FrameLayout(this);
        root.addView(gameView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay = new FrameLayout(this);
        root.addView(new JoystickView(this, game), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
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
        scrMap = screen();
        scrHud = screen();
        scrLevel = screen();
        scrDeath = screen();
        scrShop = screen();
        scrFriends = screen();
        scrSettings = screen();

        buildMenu();
        buildMapSelect();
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
        LinearLayout[] all = {scrMenu, scrMap, scrHud, scrLevel, scrDeath, scrShop, scrFriends, scrSettings};
        for (LinearLayout s : all) s.setVisibility(s == target ? View.VISIBLE : View.GONE);
        if (target != scrHud) game.firing = false;
        // анимация появления экрана
        target.setAlpha(0f);
        target.setTranslationY(dp(18));
        if (target == scrLevel) target.setRotationX(12f);
        target.animate().alpha(1f).translationY(0f).rotationX(0f).setDuration(260).start();
    }

    void buildMenu() {
        scrMenu.setBackground(orbsBg());
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(24), dp(56), dp(24), dp(40));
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
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(112), dp(112));
        lp.bottomMargin = dp(16);
        c.addView(logo, lp);

        c.addView(center("САМСА", 38, TXT, true));
        TextView sub = tx("Треугольное нашествие от первого лица", 14.5f, SUB, false);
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
        vlp.bottomMargin = dp(16);
        c.addView(ver, vlp);

        ImageView art = new ImageView(this);
        try {
            android.graphics.Bitmap abmp = android.graphics.BitmapFactory.decodeStream(getAssets().open("textures/menu_art.png"));
            art.setImageBitmap(abmp);
        } catch (Exception ignored) {
        }
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(24));
            }
        });
        art.setClipToOutline(true);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(168));
        alp.bottomMargin = dp(18);
        c.addView(art, alp);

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

    void buildMapSelect() {
        scrMap.setBackground(orbsBg());
        LinearLayout head = header("\u25B6 Выбор карты");
        scrMap.addView(head);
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
        wavePill.setBackground(pill(0x33FFFFFF, dp(999)));
        wavePill.setPadding(dp(14), dp(7), dp(14), dp(7));
        hudWave = tx("Волна 1", 14.5f, GOLD, true);
        wavePill.addView(hudWave);
        top.addView(wavePill);
        top.addView(new LinearLayout(this), new LinearLayout.LayoutParams(0, 1, 1f));
        LinearLayout coinPill = new LinearLayout(this);
        coinPill.setBackground(pill(0x2EFFD25E, dp(999)));
        coinPill.setPadding(dp(14), dp(7), dp(14), dp(7));
        hudCoins = tx("\u2666 0", 14.5f, GOLD, true);
        coinPill.addView(hudCoins);
        top.addView(coinPill);
        TextView menu = tx("   \u2630", 19, TXT, true);
        menu.setOnClickListener(v -> {
            audio.play("click");
            game.paused = true;
            showMenu();
        });
        top.addView(menu);
        scrHud.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));

        // здоровье в стеклянной карточке
        LinearLayout hpCard = new LinearLayout(this);
        hpCard.setOrientation(LinearLayout.HORIZONTAL);
        hpCard.setGravity(Gravity.CENTER_VERTICAL);
        hpCard.setBackground(pill(0x2BFFFFFF, dp(20)));
        hpCard.setPadding(dp(12), dp(8), dp(12), dp(8));
        hpCard.addView(tx("\u2764", 13, 0xFFFF6B7A, true));
        FrameLayout hpBar = new FrameLayout(this);
        hpBar.setBackground(pill(0x40FFFFFF, dp(999)));
        hpFill = new View(this);
        android.graphics.drawable.GradientDrawable hpGrad = new android.graphics.drawable.GradientDrawable();
        hpGrad.setColors(new int[]{0xFFFF8A93, 0xFFFF4D5E});
        hpGrad.setCornerRadius(dp(999));
        hpFill.setBackground(hpGrad);
        hpFill.setPivotX(0);
        hpFill.setScaleX(0.02f);
        hpBar.addView(hpFill, new FrameLayout.LayoutParams(dp(150), dp(12)));
        hpCard.addView(hpBar, new LinearLayout.LayoutParams(dp(156), dp(12)));
        hudHp = tx(" 100/100", 11.5f, SUB, true);
        hpCard.addView(hudHp);
        scrHud.addView(hpCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(46)));

        // опыт
        LinearLayout xpRow = new LinearLayout(this);
        xpRow.setOrientation(LinearLayout.HORIZONTAL);
        xpRow.setGravity(Gravity.CENTER_VERTICAL);
        hudXp = tx("Ур. 1", 11.5f, ACCENT, true);
        xpRow.addView(hudXp);
        FrameLayout xpBar = new FrameLayout(this);
        xpBar.setBackground(pill(0x33FFFFFF, dp(999)));
        xpFill = new View(this);
        android.graphics.drawable.GradientDrawable xpGrad = new android.graphics.drawable.GradientDrawable();
        xpGrad.setColors(new int[]{0xFFB44CFF, 0xFF7A2BE0});
        xpGrad.setCornerRadius(dp(999));
        xpFill.setBackground(xpGrad);
        xpFill.setPivotX(0);
        xpFill.setScaleX(0.02f);
        xpBar.addView(xpFill, new FrameLayout.LayoutParams(dp(110), dp(8)));
        xpRow.addView(xpBar, new LinearLayout.LayoutParams(dp(118), dp(8)));
        hudLevel = tx("  ", 11, SUB, true);
        xpRow.addView(hudLevel);
        scrHud.addView(xpRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(28)));

        // оружие
        LinearLayout wpPill = new LinearLayout(this);
        wpPill.setOrientation(LinearLayout.HORIZONTAL);
        wpPill.setGravity(Gravity.CENTER_VERTICAL);
        wpPill.setBackground(pill(0x22FFFFFF, dp(999)));
        wpPill.setPadding(dp(13), dp(6), dp(13), dp(6));
        hudWeapon = tx("Вилка · Классика", 11.5f, SUB, true);
        wpPill.addView(hudWeapon);
        scrHud.addView(wpPill, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)));
    }

    void buildLevel() {
        scrLevel.setBackground(orbsBg());
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(22), dp(56), dp(22), dp(30));
        scrLevel.addView(c, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        c.addView(center("НОВЫЙ УРОВЕНЬ!", 27, GOLD, true));
        TextView sub = tx("Выбери улучшение", 13.5f, SUB, false);
        sub.setGravity(Gravity.CENTER);
        c.addView(sub);
        levelCards = new LinearLayout(this);
        levelCards.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(22);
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
        c.addView(center("\uD83E\uDD5F САМСЫ ПОБЕДИЛИ", 23, 0xFFFF6B7A, true));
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
            game.qualityCap = v ? 500 : 180;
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
        apply.setBackground(solid(GREEN, dp(16)));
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
                for (String[] w : Game.WEAPONS) prefs.ownWeapon(w[0]);
                for (String[] s : Game.WSKINS) prefs.ownWSkin(s[0]);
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
            game.weapon = "fork";
            game.wskin = "classic";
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

    // ---------- магазин: оружие, скины оружия, донат ----------

    void refreshShop() {
        shopList.removeAllViews();
        boolean dev = prefs.dev();
        List<String> ownW = prefs.ownedWeapons();
        List<String> ownS = prefs.ownedWSkins();

        shopList.addView(sectionLabel("ОРУЖИЕ"));
        for (final String[] w : Game.WEAPONS) {
            LinearLayout card = shopCard(w[1], w[2], dev || ownW.contains(w[0]) ? "Открыто" : (w[3].equals("0") ? "Бесплатно" : w[3] + " монет"));
            boolean isOwned = dev || ownW.contains(w[0]) || w[3].equals("0");
            if (prefs.weapon().equals(w[0])) {
                card.addView(shopBtn("Выбран", 0x33FFFFFF, SUB, null));
            } else if (isOwned) {
                card.addView(shopBtn("Выбрать", ACCENT, 0xFF1B1226, v -> {
                    prefs.setWeapon(w[0]);
                    game.weapon = w[0];
                    audio.play("click");
                    refreshShop();
                }));
            } else {
                card.addView(shopBtn("Купить", GREEN, 0xFF1B1226, v -> {
                    if (prefs.coins() >= Integer.parseInt(w[3])) {
                        prefs.setCoins(prefs.coins() - Integer.parseInt(w[3]));
                        prefs.ownWeapon(w[0]);
                        prefs.setWeapon(w[0]);
                        game.weapon = w[0];
                        audio.play("coin");
                        toast("Куплено: " + w[1]);
                        refreshShop();
                    } else {
                        audio.play("hurt");
                        toast("Не хватает монет (нужно " + w[3] + ", есть " + prefs.coins() + ")");
                    }
                }));
            }
        }

        shopList.addView(sectionLabel("СКИНЫ ОРУЖИЯ"));
        for (final String[] s : Game.WSKINS) {
            LinearLayout card = shopCard(s[1], "Внешний вид оружия", dev || ownS.contains(s[0]) ? "Открыто" : (s[3].equals("0") ? "Бесплатно" : s[3] + " монет"));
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
                {"Пакет 1000 монет", "Быстрый старт", "99\u20BD"},
                {"Пакет 5000 монет", "Золотой запас", "299\u20BD"},
                {"Все скины разом", "Полная коллекция", "499\u20BD"},
        };
        for (final String[] d : DONATE) {
            LinearLayout card = shopCard(d[0], d[1], d[2]);
            card.addView(shopBtn("Купить", GOLD, 0xFF1B1226, v -> showBuyError()));
        }

        TextView note = tx("Монеты зарабатываются в бою. Донат пока недоступен — но код разработчика открывает всё ;)", 11.5f, SUB, false);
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

    TextView shopBtn(String text, int fill, int textColor, View.OnClickListener clk) {
        TextView b = tx(text, 12, textColor, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(solid(fill, dp(15)));
        b.setPadding(dp(15), dp(8), dp(15), dp(8));
        if (clk != null) {
            b.setOnClickListener(clk);
            pressFx(b);
        }
        return b;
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
            friendsList.addView(card);
            card.setGravity(Gravity.CENTER_VERTICAL);
            TextView av = tx(name.substring(0, 1), 17, TXT, true);
            av.setGravity(Gravity.CENTER);
            av.setBackground(solid(0x33A855F7, dp(999)));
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
        startGame(game.mapId);
    }

    void startGame(int mapId) {
        game.weapon = prefs.weapon();
        game.wskin = prefs.wskin();
        game.start(mapId);
        hudWeapon.setText(weaponTitle() + " · " + skinTitle());
        showOnly(scrHud);
        audio.music("battle");
        showBanner("Волна 1");
    }

    String weaponTitle() {
        for (String[] w : Game.WEAPONS) if (w[0].equals(game.weapon)) return w[1];
        return "";
    }

    String skinTitle() {
        for (String[] s : Game.WSKINS) if (s[0].equals(game.wskin)) return s[1];
        return "";
    }

    void showMenu() {
        game.paused = true;
        game.running = false;
        game.firing = false;
        showOnly(scrMenu);
        audio.music("menu");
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
            card.setAlpha(0f);
            card.setTranslationY(dp(26));
            card.animate().alpha(1f).translationY(0f).setStartDelay((levelCards.getChildCount() - 1) * 90L).setDuration(300).start();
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
        audio.play("death");
        audio.music("menu");
    }

    void showBanner(final String text) {
        waveBanner.setText(text);
        waveBanner.setAlpha(0f);
        waveBanner.setTranslationY(dp(18));
        waveBanner.setRotationX(85);
        waveBanner.animate().alpha(1f).translationY(0f).rotationX(0f).setDuration(340).withEndAction(() ->
                waveBanner.animate().alpha(0f).rotationX(-60f).setStartDelay(700).setDuration(320).start()).start();
    }

    final Runnable hudTick = new Runnable() {
        @Override
        public void run() {
            if (scrHud.getVisibility() == View.VISIBLE) {
                hudWave.setText("Волна " + game.wave);
                hudCoins.setText("\uD83E\uDD5F " + game.runCoins);
                hudXp.setText("Ур. " + game.level);
                hudLevel.setText((int) game.xp + "/" + (int) game.xpNeed);
                String cs2 = "\u2666 " + game.runCoins;
                if (!cs2.equals(hudCoins.getText().toString())) {
                    hudCoins.setText(cs2);
                    hudCoins.setScaleX(1.22f);
                    hudCoins.setScaleY(1.22f);
                    hudCoins.animate().scaleX(1f).scaleY(1f).setDuration(180).start();
                }
                hudHp.setText((int) game.hp + "/" + (int) game.hpMax);
                float hpFrac = game.hpMax > 0 ? game.hp / game.hpMax : 0;
                float xpFrac = game.xpNeed > 0 ? (float) game.xp / game.xpNeed : 0;
                hpFill.setScaleX(hpFill.getScaleX() + (Math.max(0.013f, hpFrac) - hpFill.getScaleX()) * 0.4f);
                xpFill.setScaleX(xpFill.getScaleX() + (Math.max(0.018f, xpFrac) - xpFill.getScaleX()) * 0.4f);
            }
            overlay.postDelayed(this, 120);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        overlay.removeCallbacks(hudTick);
        overlay.post(hudTick);
        if (gameView != null) gameView.onResume();
        if (bgPaused) {
            bgPaused = false;
            showMenu();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        overlay.removeCallbacks(hudTick);
        if (game != null && game.running && !game.paused) bgPaused = true;
        game.paused = true;
        game.firing = false;
        if (audio != null) audio.stopMusic();
        if (gameView != null) gameView.onPause();
    }

    // ---------- обновления (GitHub) ----------

    void checkUpdates(boolean silent) {
        if (!silent) toast("Проверяю обновления…");
        new Thread(() -> {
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
                String latest = o.getString("tag_name").replaceFirst("^v", "").trim();
                String notes = o.optString("body", "");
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
                if (cmpVer(latest, versionName()) > 0 && apkUrl != null) {
                    final String fUrl = apkUrl, fVer = latest, fNotes = notes;
                    runOnUiThread(() -> showUpdateDialog(fVer, fNotes, fUrl));
                } else if (!silent) {
                    toast("У вас последняя версия " + versionName());
                }
            } catch (Exception e) {
                // фолбэк: HuggingFace (доступен без VPN)
                try {
                    HttpURLConnection c2 = (HttpURLConnection) new URL(
                            "https://huggingface.co/datasets/GrapeGG-developer/samsa/resolve/main/latest.txt").openConnection();
                    c2.setConnectTimeout(8000);
                    c2.setReadTimeout(8000);
                    String line = readAll(c2).trim();
                    String[] parts = line.split("\\s+");
                    String latest = parts[0].replaceFirst("^v", "");
                    String apkUrl = parts.length > 1 ? parts[1]
                            : "https://huggingface.co/datasets/GrapeGG-developer/samsa/resolve/main/Samsa-v" + latest + "-release.apk";
                    if (cmpVer(latest, versionName()) > 0) {
                        final String fUrl = apkUrl, fVer = latest;
                        runOnUiThread(() -> showUpdateDialog(fVer, "Улучшения и исправления", fUrl));
                    } else if (!silent) {
                        toast("У вас последняя версия " + versionName());
                    }
                } catch (Exception e2) {
                    if (!silent) toast("Не проверить: " + e.getMessage());
                }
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
        body.addView(row);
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
                InputStream in = c.getInputStream();
                FileOutputStream fo = new FileOutputStream(out);
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) fo.write(buf, 0, n);
                fo.close();
                in.close();
                Uri uri = Uri.parse("content://lol.purple.samsa.apkprov/" + out.getName());
                runOnUiThread(() -> {
                    toast("Скачано! Открываю установщик…");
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
                            toast("Не удалось открыть установщик: " + e3.getMessage());
                        }
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Ошибка загрузки: " + e.getMessage()));
            }
        }).start();
    }

    // ---------- UI-хелперы (Air-стиль, Glyde Sans) ----------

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
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        b.setLayoutParams(blp);
        wrap.addView(b);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = dp(11);
        wrap.setLayoutParams(wlp);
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
        l.setLayoutParams(lp);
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
