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
