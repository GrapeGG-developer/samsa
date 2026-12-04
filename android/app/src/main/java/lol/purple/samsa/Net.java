package lol.purple.samsa;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Реальные игроки: профили, чат, подарки, мультиплеер (Turso). */
public class Net {

    public static final String DB_URL =
            "https://samsa-grapegg-developer.aws-eu-west-1.turso.io/v2/pipeline";
    public static final String DB_JWT = "eyJhbGciOiJFZERTQSIsInR5cCI6IkpXVCJ9.eyJhIjoicnciLCJpYXQiOjE3OTYzMjU5MjcsImlkIjoiMDFhMjNkNWQtM2MwMS03NDc0LTg3M2YtNGFmY2JiNWNmMmY5Iiwia2lkIjoiTmc5d1JjUnVrd212NTdCR2tDY0NkWEhnRDhZRWtxOXlCckxUTGJfcmNiTSIsInJpZCI6IjQ0NjA2NWY3LTEwOWEtNGFjNy1hYWJiLWI3ZGYwYzc1NzA0MyJ9.LqSbGrHlWY-FdLt-94WrYsiQ4LLGdylfq-vVG1J16O2JdLYT5TBd_xjzPBVsR_QSpQT6Y5aCbTbqp1Sw1P3gBw";

    static long myId = 0;
    static String myNick = "Игрок";
    static int myColor = 0;
    static SharedPreferences prefs;

    public static final int[] AV_COLORS = {
            0xFFB44CFF, 0xFF7ED957, 0xFFFF6B7A, 0xFFFFC24B, 0xFF4BC8FF, 0xFFFF8A3D
    };

    public static void init(Context c) {
        if (prefs == null) prefs = c.getApplicationContext().getSharedPreferences("samsa_net", 0);
        myId = prefs.getLong("my_id", 0);
        myNick = prefs.getString("my_nick", "Игрок");
        myColor = prefs.getInt("my_color", 0);
    }

    static String readAll(HttpURLConnection c) throws Exception {
        InputStream in = c.getResponseCode() < 400 ? c.getInputStream() : c.getErrorStream();
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }

    /** SELECT: массив строк (каждая — JSONObject: имя_колонки -> значение). */
    static boolean onMain() {
        try {
            return android.os.Looper.getMainLooper() == android.os.Looper.myLooper();
        } catch (Throwable tr) {
            return false;
        }
    }

    interface DbCall<T> {
        T call() throws Exception;
    }

    @SuppressWarnings("unchecked")
    static <T> T offMain(DbCall<T> c) throws Exception {
        if (!onMain()) return c.call();
        final Object[] res = new Object[2];
        final DbCall<T> cc = c;
        Thread th = new Thread(() -> {
            try {
                res[0] = cc.call();
            } catch (Exception e) {
                res[1] = e;
            }
        });
        th.start();
        th.join(9000);
        if (res[1] != null) throw (Exception) res[1];
        return (T) res[0];
    }

    public static JSONArray query(String sql, Object... args) throws Exception {
        return offMain(() -> queryInner(sql, args));
    }

    private static synchronized JSONArray queryInner(String sql, Object... args) throws Exception {
        JSONArray argArr = new JSONArray();
        for (Object a : args) {
            JSONObject o = new JSONObject();
            if (a == null) {
                o.put("type", "null");
            } else if (a instanceof Integer || a instanceof Long) {
                o.put("type", "integer");
                o.put("value", String.valueOf(a));
            } else if (a instanceof Float || a instanceof Double) {
                o.put("type", "float");
                o.put("value", String.valueOf(a));
            } else {
                o.put("type", "text");
                o.put("value", String.valueOf(a));
            }
            argArr.put(o);
        }
        JSONObject stmt = new JSONObject();
        stmt.put("sql", sql);
        stmt.put("args", argArr);
        JSONObject req = new JSONObject();
        req.put("type", "execute");
        req.put("stmt", stmt);
        JSONArray reqs = new JSONArray();
        reqs.put(req);
        JSONObject close = new JSONObject();
        close.put("type", "close");
        reqs.put(close);
        JSONObject body = new JSONObject();
        body.put("requests", reqs);

        HttpURLConnection c = (HttpURLConnection) new URL(DB_URL).openConnection();
        c.setRequestMethod("POST");
        c.setRequestProperty("Authorization", "Bearer " + DB_JWT);
        c.setRequestProperty("Content-Type", "application/json");
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        OutputStream os = c.getOutputStream();
        os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        os.close();
        int code = c.getResponseCode();
        String txt = readAll(c);
        c.disconnect();
        if (code != 200) throw new Exception("HTTP " + code);
        JSONObject resp = new JSONObject(txt);
        JSONObject res0 = resp.getJSONArray("results").getJSONObject(0);
        if (!"ok".equals(res0.optString("type"))) throw new Exception(res0.optString("error", "db"));
        JSONObject result = res0.getJSONObject("response").getJSONObject("result");
        JSONArray cols = result.getJSONArray("cols");
        JSONArray rawRows = result.getJSONArray("rows");
        JSONArray out = new JSONArray();
        for (int i = 0; i < rawRows.length(); i++) {
            JSONArray row = rawRows.getJSONArray(i);
            JSONObject o = new JSONObject();
            for (int j = 0; j < cols.length(); j++) {
                String name = cols.getJSONObject(j).getString("name");
                JSONObject cell = row.optJSONObject(j);
                o.put(name, cell == null ? "" : cell.optString("value", ""));
            }
            out.put(o);
        }
        return out;
    }

    /** INSERT/UPDATE: возвращает last_insert_rowid. */
    public static long execute(String sql, Object... args) throws Exception {
        return offMain(() -> executeInner(sql, args));
    }

    private static synchronized long executeInner(String sql, Object... args) throws Exception {
        JSONArray argArr = new JSONArray();
        for (Object a : args) {
            JSONObject o = new JSONObject();
            if (a == null) {
                o.put("type", "null");
            } else if (a instanceof Integer || a instanceof Long) {
                o.put("type", "integer");
                o.put("value", String.valueOf(a));
            } else if (a instanceof Float || a instanceof Double) {
                o.put("type", "float");
                o.put("value", String.valueOf(a));
            } else {
                o.put("type", "text");
                o.put("value", String.valueOf(a));
            }
            argArr.put(o);
        }
        JSONObject stmt = new JSONObject();
        stmt.put("sql", sql);
        stmt.put("args", argArr);
        JSONObject req = new JSONObject();
        req.put("type", "execute");
        req.put("stmt", stmt);
        JSONArray reqs = new JSONArray();
        reqs.put(req);
        JSONObject close = new JSONObject();
        close.put("type", "close");
        reqs.put(close);
        JSONObject body = new JSONObject();
        body.put("requests", reqs);

        HttpURLConnection c = (HttpURLConnection) new URL(DB_URL).openConnection();
        c.setRequestMethod("POST");
        c.setRequestProperty("Authorization", "Bearer " + DB_JWT);
        c.setRequestProperty("Content-Type", "application/json");
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        OutputStream os = c.getOutputStream();
        os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        os.close();
        int code = c.getResponseCode();
        String txt = readAll(c);
        c.disconnect();
        if (code != 200) throw new Exception("HTTP " + code);
        JSONObject resp = new JSONObject(txt);
        JSONObject res0 = resp.getJSONArray("results").getJSONObject(0);
        if (!"ok".equals(res0.optString("type"))) throw new Exception(res0.optString("error", "db"));
        String rowid = res0.getJSONObject("response").getJSONObject("result").optString("last_insert_rowid", "0");
        try {
            return Long.parseLong(rowid);
        } catch (Exception e) {
            return 0;
        }
    }

    /** Регистрация устройства (один раз), дальше узнаём себя по device. */
    public static synchronized void registerSync(Context c) throws Exception {
        if (prefs == null) init(c);
        if (myId != 0) return;
        String device = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ANDROID_ID);
        if (device == null) device = "dev-" + System.currentTimeMillis();
        JSONArray rows = query("SELECT id, nickname, avatar_color FROM players WHERE device = ?", device);
        if (rows.length() == 0) {
            String nick = "Игрок" + (1000 + (int) (Math.random() * 9000));
            myId = execute("INSERT INTO players (device, nickname, last_seen) VALUES (?, ?, ?)",
                    device, nick, System.currentTimeMillis());
            myNick = nick;
            myColor = 0;
        } else {
            JSONObject o = rows.getJSONObject(0);
            myId = Long.parseLong(o.getString("id"));
            myNick = o.optString("nickname", "Игрок");
            try {
                myColor = Integer.parseInt(o.optString("avatar_color", "0"));
            } catch (Exception e) {
                myColor = 0;
            }
        }
        prefs.edit().putLong("my_id", myId).putString("my_nick", myNick).putInt("my_color", myColor).apply();
    }

    public static synchronized void saveProfile(String nick, int color) throws Exception {
        myNick = nick;
        myColor = color;
        persist();
        execute("UPDATE players SET nickname = ?, avatar_color = ? WHERE id = ?", nick, color, myId);
    }

    /** Сохранить локально id/ник/цвет — чтобы аккаунт НЕ терялся. */
    public static void persist() {
        if (prefs != null) prefs.edit().putLong("my_id", myId).putString("my_nick", myNick).putInt("my_color", myColor).apply();
    }

    /** Подтянуть актуальный ник с сервера и закрепить локально. */
    public static void refreshFromServer() {
        try {
            JSONArray rows = query("SELECT id, nickname, avatar_color FROM players WHERE id = ?", myId);
            if (rows.length() > 0) {
                JSONObject o = rows.getJSONObject(0);
                myNick = o.optString("nickname", myNick);
                try { myColor = Integer.parseInt(o.optString("avatar_color", "0")); } catch (Exception ignored) {}
                persist();
            }
        } catch (Exception ignored) {}
    }

    // ---------- админ-панель / роли / рассылка ----------

    public static org.json.JSONArray listPlayersAdmin() throws Exception {
        return query("SELECT id, nickname, avatar_color, coins, kills, waves, role, blocked, app_version, target_version, last_seen FROM players ORDER BY last_seen DESC LIMIT 200");
    }

    public static org.json.JSONArray getMyState() throws Exception {
        return query("SELECT role, blocked, target_version, coins, coins_lock, wipe_flag FROM players WHERE id = ?", myId);
    }

    public static org.json.JSONArray listVersions() throws Exception {
        return query("SELECT version, build, url, notes FROM versions ORDER BY build DESC LIMIT 30");
    }

    /** 0 = ок, 1 = ник занят, 2 = ник Grape занят, 3 = ок + админ (Grape) */
    public static String claimNick(String nick) throws Exception {
        if (nick.equalsIgnoreCase("Grape")) {
            org.json.JSONArray rows = query("SELECT id FROM players WHERE nickname = 'Grape' AND id != ?", myId);
            if (rows.length() > 0) return "2";
            execute("UPDATE players SET nickname = 'Grape', role = 'admin' WHERE id = ?", myId);
            return "3";
        }
        org.json.JSONArray rows = query("SELECT id FROM players WHERE lower(nickname) = lower(?) AND id != ?", nick, myId);
        if (rows.length() > 0) return "1";
        execute("UPDATE players SET nickname = ? WHERE id = ?", nick, myId);
        return "0";
    }

    public static void pushClientState(int coins, String version) throws Exception {
        execute("UPDATE players SET coins = ?, app_version = ? WHERE id = ?", coins, version, myId);
    }
}
