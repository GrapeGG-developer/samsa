package lol.purple.samsa;

/** Совместная игра (кооп): комната на WS-релее, обмен позициями, союзники на арене. */
public class MpSync {
    static CallManager.WsClient ws;
    static volatile boolean on = false;
    static String room = "";
    static Game game;
    static java.util.List<Game.Ally> seen;

    public static void join(Game g, String code) {
        leave();
        game = g;
        room = "mp_" + code.trim().toUpperCase();
        g.mpSession = room;
        seen = new java.util.ArrayList<>();
        new Thread(() -> {
            try {
                ws = CallManager.WsClient.connect(CallManager.RELAY + room, new CallManager.WsClient.Handler() {
                    public void onBinary(byte[] d, int n) {
                        try {
                            String s = new String(d, 0, n, "UTF-8");
                            if (!s.startsWith("S:")) return;
                            String[] p = s.substring(2).split("\\|");
                            if (p.length < 6) return;
                            long id = Long.parseLong(p[5]);
                            if (Net.myId != 0 && id == Net.myId) return;
                            Game.Ally a = new Game.Ally();
                            a.id = id;
                            a.name = p[0];
                            a.x = Float.parseFloat(p[1]);
                            a.z = Float.parseFloat(p[2]);
                            a.wave = (int) Float.parseFloat(p[3]);
                            a.color = (int) Float.parseFloat(p[4]);
                            boolean found = false;
                            synchronized (seen) {
                                for (Game.Ally t : seen) {
                                    if (t.id == a.id && a.id != 0 || (a.id == 0 && t.name.equals(a.name))) {
                                        t.x = a.x; t.z = a.z; t.wave = a.wave;
                                        found = true;
                                        break;
                                    }
                                }
                                if (!found && seen.size() < 3) seen.add(a);
                                if (game != null) {
                                    game.allies = new java.util.ArrayList<>(seen);
                                }
                            }
                        } catch (Exception ignored) {}
                    }

                    public void onClose() {}
                });
                on = true;
                while (on && ws != null && ws.open) {
                    try {
                        String msg = "S:" + (Net.myNick == null ? "Игрок" : Net.myNick) + "|" + game.px + "|" + game.pz
                                + "|" + game.wave + "|" + Net.myColor + "|" + Net.myId;
                        ws.sendBinary(msg.getBytes("UTF-8"));
                    } catch (Exception ignored) {}
                    Thread.sleep(200);
                }
            } catch (Exception ignored) {}
        }, "mp-sync").start();
    }

    public static void leave() {
        on = false;
        try { if (ws != null) ws.close(); } catch (Exception ignored) {}
        ws = null;
        if (seen != null) synchronized (seen) { seen.clear(); }
        if (game != null) game.allies = new java.util.ArrayList<>();
    }
}
