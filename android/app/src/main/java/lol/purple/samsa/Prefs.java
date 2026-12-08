package lol.purple.samsa;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

public class Prefs {
    final SharedPreferences sp;

    public Prefs(Context c) {
        sp = c.getSharedPreferences("samsa", Context.MODE_PRIVATE);
    }

    public int avatar() { return sp.getInt("avatar", -1); }

    public void setAvatar(int v) { sp.edit().putInt("avatar", v).apply(); }

    public long lastDailyDay() { return sp.getLong("last_daily_day", 0); }

    public void setLastDailyDay(long v) { sp.edit().putLong("last_daily_day", v).apply(); }

    public int dailyStreak() { return sp.getInt("daily_streak", 0); }

    public void setDailyStreak(int v) { sp.edit().putInt("daily_streak", v).apply(); }

    public int wavesToday() { return sp.getInt("waves_today", 0); }

    public void setWavesToday(int v) { sp.edit().putInt("waves_today", v).apply(); }

    public long lastQuestDay() { return sp.getLong("last_quest_day", 0); }

    public void setLastQuestDay(long v) { sp.edit().putLong("last_quest_day", v).apply(); }

    public String cfgBanner() { return sp.getString("cfg_banner", ""); }

    public void setCfgBanner(String v) { sp.edit().putString("cfg_banner", v).apply(); }

    public float cfgSpawnMult() { return sp.getFloat("cfg_spawn_mult", 1f); }

    public void setCfgSpawnMult(float v) { sp.edit().putFloat("cfg_spawn_mult", v).apply(); }

    public int lastBroadcast() { return sp.getInt("last_broadcast", 0); }

    public void setLastBroadcast(int v) { sp.edit().putInt("last_broadcast", v).apply(); }

    public String savedGame() { return sp.getString("saved_game", ""); }

    public void setSavedGame(String v) { sp.edit().putString("saved_game", v == null ? "" : v).apply(); }

    public int coins() { return sp.getInt("coins", 0); }

    public void setCoins(int v) { sp.edit().putInt("coins", v).apply(); }

    public int bestWave() { return sp.getInt("bestWave", 0); }

    public void bestWave(int w) { if (w > bestWave()) sp.edit().putInt("bestWave", w).apply(); }

    public int bestKills() { return sp.getInt("bestKills", 0); }

    public void bestKills(int k) { if (k > bestKills()) sp.edit().putInt("bestKills", k).apply(); }

    public boolean dev() { return sp.getBoolean("dev", false); }

    public void setDev(boolean v) { sp.edit().putBoolean("dev", v).apply(); }

    public boolean sound() { return sp.getBoolean("sound", true); }

    public void setSound(boolean v) { sp.edit().putBoolean("sound", v).apply(); }

    public boolean vibra() { return sp.getBoolean("vibra", true); }

    public void setVibra(boolean v) { sp.edit().putBoolean("vibra", v).apply(); }

    public int quality() { return sp.getInt("quality", 1); }

    public void setQuality(int q) { sp.edit().putInt("quality", q).apply(); }

    public String skin() { return sp.getString("skin", "purple"); }

    public void setSkin(String s) { sp.edit().putString("skin", s).apply(); }

    public List<String> ownedSkins() {
        List<String> out = new ArrayList<>();
        for (String s : sp.getString("owned", "purple").split(",")) {
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    public void ownSkin(String s) {
        List<String> l = ownedSkins();
        if (!l.contains(s)) {
            l.add(s);
            StringBuilder sb = new StringBuilder();
            for (String x : l) sb.append(x).append(',');
            sp.edit().putString("owned", sb.toString()).apply();
        }
    }

    public boolean landscape() { return sp.getBoolean("landscape", false); }
    public void setLandscape(boolean v) { sp.edit().putBoolean("landscape", v).apply(); }

    public String channel() { return sp.getString("channel", "stable"); }
    public void setChannel(String v) { sp.edit().putString("channel", v).apply(); }

    public String lastSeenVer() { return sp.getString("last_seen_ver", ""); }
    public void setLastSeenVer(String v) { sp.edit().putString("last_seen_ver", v).apply(); }

    public String slot(int i) { return sp.getString("slot_" + i, ""); }
    public void putSlot(int i, String json) { sp.edit().putString("slot_" + i, json).apply(); }

    public int volSfx() { return sp.getInt("vol_sfx", 100); }
    public void setVolSfx(int v) { sp.edit().putInt("vol_sfx", v).apply(); }
    public int volMus() { return sp.getInt("vol_mus", 70); }
    public void setVolMus(int v) { sp.edit().putInt("vol_mus", v).apply(); }

    public String weapon() { return sp.getString("weapon", "fork"); }

    public void setWeapon(String s) { sp.edit().putString("weapon", s).apply(); }

    public String wskin() { return sp.getString("wskin", "classic"); }

    public void setWskin(String s) { sp.edit().putString("wskin", s).apply(); }

    public java.util.List<String> ownedWeapons() {
        java.util.List<String> out = new ArrayList<>();
        for (String s : sp.getString("ownedW", "fork").split(",")) {
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    public void ownWeapon(String s) {
        java.util.List<String> l = ownedWeapons();
        if (!l.contains(s)) {
            l.add(s);
            StringBuilder sb = new StringBuilder();
            for (String x : l) sb.append(x).append(',');
            sp.edit().putString("ownedW", sb.toString()).apply();
        }
    }

    public java.util.List<String> ownedWSkins() {
        java.util.List<String> out = new ArrayList<>();
        for (String s : sp.getString("ownedWS", "classic").split(",")) {
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    public void ownWSkin(String s) {
        java.util.List<String> l = ownedWSkins();
        if (!l.contains(s)) {
            l.add(s);
            StringBuilder sb = new StringBuilder();
            for (String x : l) sb.append(x).append(',');
            sp.edit().putString("ownedWS", sb.toString()).apply();
        }
    }

    public List<String> friends() {
        List<String> out = new ArrayList<>();
        String f = sp.getString("friends", "");
        if (f.isEmpty()) {
            out.add("Амира|12");
            out.add("Тимур|7");
            out.add("Данияр|21");
            out.add("Сабина|4");
            out.add("Артём|15");
            out.add("Лена|9");
        } else {
            for (String s : f.split("\n")) if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    public void addFriend(String s) {
        List<String> l = friends();
        l.add(s);
        sp.edit().putString("friends", join(l)).apply();
    }

    public int gems() { return sp.getInt("gems", 0); }

    public void setGems(int v) { sp.edit().putInt("gems", v).apply(); }

    public String glow() { return sp.getString("glow", "none"); }

    public void setGlow(String s) { sp.edit().putString("glow", s).apply(); }

    public List<String> ownedGlows() {
        List<String> out = new ArrayList<>();
        for (String s : sp.getString("ownedGlows", "none").split(",")) {
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    public void ownGlow(String s) {
        List<String> l = ownedGlows();
        if (!l.contains(s)) {
            l.add(s);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < l.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append(l.get(i));
            }
            sp.edit().putString("ownedGlows", sb.toString()).apply();
        }
    }

    public String theme() { return sp.getString("theme", "classic"); }

    public void setTheme(String s) { sp.edit().putString("theme", s).apply(); }

    public List<String> ownedThemes() {
        List<String> out = new ArrayList<>();
        for (String s : sp.getString("ownedThemes", "classic").split(",")) {
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    public void ownTheme(String s) {
        List<String> l = ownedThemes();
        if (!l.contains(s)) {
            l.add(s);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < l.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append(l.get(i));
            }
            sp.edit().putString("ownedThemes", sb.toString()).apply();
        }
    }

    public boolean egg(String id) { return sp.getBoolean("egg_" + id, false); }

    public void setEgg(String id) { sp.edit().putBoolean("egg_" + id, true).apply(); }

    public boolean merchantBought() { return sp.getBoolean("mbought", false); }

    public void setMerchantBought() { sp.edit().putBoolean("mbought", true).apply(); }

    public boolean eulaAccepted() { return sp.getBoolean("eula", false); }

    public void setEulaAccepted(boolean v) { sp.edit().putBoolean("eula", v).apply(); }

    public String sskin() { return sp.getString("sskin", "classic"); }

    public void setSskin(String v) { sp.edit().putString("sskin", v).apply(); }

    public String ownSSkins() { return sp.getString("ownsskins", "classic"); }

    public void ownSSkin(String id) {
        if (!ownSSkins().contains(id)) sp.edit().putString("ownsskins", ownSSkins() + "," + id).apply();
    }

    public String customAvatar() { return sp.getString("cav", ""); }

    public void setCustomAvatar(String v) { sp.edit().putString("cav", v).apply(); }

    public int campaignCh() { return sp.getInt("campch", 1); }

    public void setCampaignCh(int v) { sp.edit().putInt("campch", v).apply(); }

    public boolean autoFire() { return sp.getBoolean("autofire", true); }

    public void setAutoFire(boolean v) { sp.edit().putBoolean("autofire", v).apply(); }

    public boolean aimAssist() { return sp.getBoolean("aimassist", true); }

    public void setAimAssist(boolean v) { sp.edit().putBoolean("aimassist", v).apply(); }

    public boolean musicOn() { return sp.getBoolean("muson", true); }

    public void setMusicOn(boolean v) { sp.edit().putBoolean("muson", v).apply(); }

    public int joySens() { return sp.getInt("joysens", 100); }

    public void setJoySens(int v) { sp.edit().putInt("joysens", v).apply(); }

    public int diff() { return sp.getInt("diff", 1); }

    public void setDiff(int v) { sp.edit().putInt("diff", v).apply(); }

    public void reset() { sp.edit().clear().apply(); }

    static String join(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            sb.append(l.get(i));
            if (i < l.size() - 1) sb.append('\n');
        }
        return sb.toString();
    }
}
