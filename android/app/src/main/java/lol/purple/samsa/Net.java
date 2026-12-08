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
    public static volatile boolean iAmTester = false;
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
        execute("UPDATE players SET app_version = ? WHERE id = ?", version, myId);
        execute("UPDATE players SET coins = ? WHERE id = ? AND (coins_lock = 0 OR coins_lock IS NULL)", coins, myId);
    }

    public static void pushStats(int level, long playtime, int waves, int kills) throws Exception {
        execute("UPDATE players SET level = ?, playtime = ?, waves = ?, kills = ? WHERE id = ?",
                level, playtime, waves, kills, myId);
    }

    // ===== Друзья по коду (как в Brawl Stars) =====
    static String fcodeCache = "";

    public static String ensureFcode() throws Exception {
        if (fcodeCache != null && fcodeCache.length() == 6) return fcodeCache;
        org.json.JSONArray rows = query("SELECT fcode FROM players WHERE id = ?", myId);
        String code = rows.length() > 0 ? rows.getJSONObject(0).optString("fcode", "") : "";
        if (code == null || code.length() != 6) {
            final String AB = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
            StringBuilder sb = new StringBuilder();
            java.util.Random r = new java.util.Random();
            for (int i = 0; i < 6; i++) sb.append(AB.charAt(r.nextInt(AB.length())));
            code = sb.toString();
            execute("UPDATE players SET fcode = ? WHERE id = ?", code, myId);
        }
        fcodeCache = code;
        return code;
    }

    public static org.json.JSONArray listFriends() throws Exception {
        return query("SELECT p.id, p.nickname, p.avatar_color, p.kills, p.waves, p.last_seen, p.app_version "
                + "FROM friendships f JOIN players p ON p.id = f.friend_id WHERE f.user_id = ? "
                + "ORDER BY p.last_seen DESC LIMIT 100", myId);
    }

    /** ok | self | notfound | exists */
    public static String addFriendByCode(String code) throws Exception {
        String c = code.trim().toUpperCase();
        if (c.length() != 6) return "notfound";
        org.json.JSONArray rows = query("SELECT id FROM players WHERE fcode = ?", c);
        if (rows.length() == 0) return "notfound";
        long fid = Long.parseLong(rows.getJSONObject(0).getString("id"));
        if (fid == myId) return "self";
        org.json.JSONArray ex = query("SELECT 1 FROM friendships WHERE user_id = ? AND friend_id = ?", myId, fid);
        if (ex.length() > 0) return "exists";
        execute("INSERT INTO friendships (user_id, friend_id, created_at) VALUES (?, ?, datetime('now'))", myId, fid);
        execute("INSERT INTO friendships (user_id, friend_id, created_at) VALUES (?, ?, datetime('now'))", fid, myId);
        return "ok";
    }

    public static void removeFriend(long fid) throws Exception {
        execute("DELETE FROM friendships WHERE (user_id = ? AND friend_id = ?) OR (user_id = ? AND friend_id = ?)",
                myId, fid, fid, myId);
    }

    // ===== Каналы обновлений: pilot -> tester -> stable =====
    public static org.json.JSONArray fetchReleases() throws Exception {
        return query("SELECT id, version, build, channel, url, notes, target_id, created_at FROM releases ORDER BY build DESC LIMIT 20");
    }

    public static org.json.JSONArray listTesters() throws Exception {
        return query("SELECT t.user_id, p.nickname FROM testers t LEFT JOIN players p ON p.id = t.user_id");
    }

    public static void setTester(long uid, boolean on) throws Exception {
        if (on) execute("INSERT OR REPLACE INTO testers (user_id) VALUES (?)", uid);
        else execute("DELETE FROM testers WHERE user_id = ?", uid);
    }

    /** channel: tester | stable. Обратно в pilot — нельзя никогда. */
    public static void promoteRelease(long rid, String channel) throws Exception {
        if (!channel.equals("pilot") && !channel.equals("tester") && !channel.equals("stable") && !channel.equals("revoked")) return;
        execute("UPDATE releases SET channel = ? WHERE id = ?", channel, rid);
    }

    public static void deleteRelease(long rid) throws Exception {
        execute("DELETE FROM releases WHERE id = ?", rid);
    }

    public static void setReleaseTarget(long rid, long targetId) throws Exception {
        execute("UPDATE releases SET target_id = ? WHERE id = ?", targetId, rid);
    }

    public static void createRelease(String version, int build, String channel, String url, String notes) throws Exception {
        execute("INSERT INTO releases (version, build, channel, url, notes, target_id, created_at) VALUES (?, ?, ?, ?, ?, NULL, datetime('now'))",
                version, build, channel, url, notes);
    }

    // ===== Фидбек (пилот/тестер) =====
    public static void sendFeedback(String version, String text) throws Exception {
        execute("INSERT INTO feedback (user_id, nick, version, text, status, created_at) VALUES (?, ?, ?, ?, 'new', datetime('now'))",
                myId, myNick, version, text);
    }

    // ===== Опции ивентов (ops) + журнал админа =====
    public static String getOp(String key) throws Exception {
        try {
            execute("CREATE TABLE IF NOT EXISTS ops (key TEXT PRIMARY KEY, value TEXT)");
            org.json.JSONArray rows = query("SELECT value FROM ops WHERE key = ?", key);
            if (rows.length() > 0) return rows.getJSONObject(0).optString("value", "");
        } catch (Exception ignored) {}
        try {
            org.json.JSONArray rows = query("SELECT value FROM config WHERE keyy = ?", key);
            return rows.length() > 0 ? rows.getJSONObject(0).optString("value", "") : "";
        } catch (Exception e) {
            return "";
        }
    }

    // ===== Промо-коды =====
    public static void ensurePromo() throws Exception {
        execute("CREATE TABLE IF NOT EXISTS promo (id INTEGER PRIMARY KEY AUTOINCREMENT, code TEXT, coins INTEGER, uses INTEGER, used INTEGER)");
    }

    public static org.json.JSONArray listPromos() throws Exception {
        ensurePromo();
        return query("SELECT id, code, coins, uses, used FROM promo ORDER BY id DESC LIMIT 20");
    }

    public static String redeemPromo(String code) throws Exception {
        ensurePromo();
        org.json.JSONArray rows = query("SELECT id, coins, uses, used FROM promo WHERE code = ?", code);
        if (rows.length() == 0) return "err:нет такого кода";
        org.json.JSONObject o = rows.getJSONObject(0);
        long id = Long.parseLong(o.optString("id", "0"));
        int uses = Integer.parseInt(o.optString("uses", "1"));
        int used = Integer.parseInt(o.optString("used", "0"));
        if (used >= uses) return "err:код уже использован";
        execute("UPDATE promo SET used = used + 1 WHERE id = ?", id);
        int coins = Integer.parseInt(o.optString("coins", "0"));
        execute("UPDATE players SET coins = CAST(coins AS INTEGER) + ? WHERE id = ?", coins, myId);
        return "ok:" + coins;
    }

    public static void setOp(String key, String value) throws Exception {
        execute("CREATE TABLE IF NOT EXISTS ops (key TEXT PRIMARY KEY, value TEXT)");
        execute("INSERT OR REPLACE INTO ops (key, value) VALUES (?, ?)", key, value);
    }

    public static void adminLog(String action) throws Exception {
        try {
            execute("CREATE TABLE IF NOT EXISTS admin_log (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, who TEXT, action TEXT)");
            execute("INSERT INTO admin_log (ts, who, action) VALUES (?, ?, ?)", System.currentTimeMillis(), myNick == null ? "?" : myNick, action);
        } catch (Exception ignored) {}
    }

    public static org.json.JSONArray listPollsAll() throws Exception {
        return query("SELECT id, question, options, counts, active FROM votes ORDER BY id DESC LIMIT 10");
    }

    // ===== Голосования за фичи =====
    public static org.json.JSONArray listPolls() throws Exception {
        return query("SELECT id, question, options, counts FROM votes WHERE active = 1 ORDER BY id DESC LIMIT 3");
    }

    public static void voteOption(long id, String newCounts) throws Exception {
        execute("UPDATE votes SET counts = ? WHERE id = ?", newCounts, id);
    }

    public static org.json.JSONArray listFeedback() throws Exception {
        return query("SELECT id, nick, version, text, status, created_at FROM feedback ORDER BY id DESC LIMIT 60");
    }

    public static void feedbackSeen(long id) throws Exception {
        execute("UPDATE feedback SET status = 'read' WHERE id = ?", id);
    }

    // ===== Звонки (сигналинг через базу) =====
    public static long callCreate(long toId) throws Exception {
        execute("INSERT INTO calls (from_id, to_id, state, created_at, updated_at) VALUES (?, ?, 'ringing', ?, ?)",
                myId, toId, System.currentTimeMillis(), System.currentTimeMillis());
        org.json.JSONArray rows = query("SELECT MAX(id) AS m FROM calls WHERE from_id = ?", myId);
        return rows.length() > 0 ? Long.parseLong(rows.getJSONObject(0).optString("m", "0")) : 0;
    }

    public static void callState(long id, String state) throws Exception {
        execute("UPDATE calls SET state = ?, updated_at = ? WHERE id = ?", state, System.currentTimeMillis(), id);
    }

    public static org.json.JSONArray callPoll() throws Exception {
        return query("SELECT c.id, c.from_id, c.to_id, c.state, p.nickname FROM calls c "
                + "LEFT JOIN players p ON p.id = c.from_id "
                + "WHERE (c.to_id = ? OR c.from_id = ?) AND c.state IN ('ringing','active') "
                + "AND c.updated_at > ? ORDER BY c.id DESC LIMIT 5",
                myId, myId, System.currentTimeMillis() - 120000);
    }

    // ===== Чат: непрочитанные + отметки прочтения =====
    public static org.json.JSONArray unreadSummary() throws Exception {
        return query("SELECT from_id, nickname, SUM(n) AS n FROM (SELECT m.from_id AS from_id, p.nickname AS nickname, COUNT(*) AS n FROM messages m LEFT JOIN players p ON p.id = m.from_id WHERE m.to_id = ? AND (m.read_at = 0 OR m.read_at IS NULL) GROUP BY m.from_id UNION ALL SELECT v.from_id AS from_id, p.nickname AS nickname, COUNT(*) AS n FROM voice_msgs v LEFT JOIN players p ON p.id = v.from_id WHERE v.to_id = ? AND (v.read_at = 0 OR v.read_at IS NULL) GROUP BY v.from_id) GROUP BY from_id", myId, myId);
    }

    public static void markRead(long fromId) throws Exception {
        execute("UPDATE messages SET read_at = ? WHERE from_id = ? AND to_id = ? AND (read_at = 0 OR read_at IS NULL)",
                System.currentTimeMillis(), fromId, myId);
    }

    public static void markReadVoice(long fromId) throws Exception {
        execute("UPDATE voice_msgs SET read_at = ? WHERE from_id = ? AND to_id = ? AND (read_at = 0 OR read_at IS NULL)",
                System.currentTimeMillis(), fromId, myId);
    }

    public static org.json.JSONArray listVoiceAll(long partner) throws Exception {
        return query("SELECT id, from_id, audio, dur, ts, read_at FROM voice_msgs WHERE (from_id = ? AND to_id = ?) OR (from_id = ? AND to_id = ?) ORDER BY id ASC LIMIT 100",
                myId, partner, partner, myId);
    }

    public static org.json.JSONArray listMessages(long partner, long afterId) throws Exception {
        return query("SELECT id, from_id, text, ts, read_at FROM messages WHERE ((from_id = ? AND to_id = ?) OR (from_id = ? AND to_id = ?)) AND id > ? ORDER BY id ASC LIMIT 200",
                myId, partner, partner, myId, afterId);
    }

    public static org.json.JSONArray listMessagesAll(long partner) throws Exception {
        return query("SELECT id, from_id, text, ts, read_at FROM messages WHERE (from_id = ? AND to_id = ?) OR (from_id = ? AND to_id = ?) ORDER BY id ASC LIMIT 200",
                myId, partner, partner, myId);
    }
}
