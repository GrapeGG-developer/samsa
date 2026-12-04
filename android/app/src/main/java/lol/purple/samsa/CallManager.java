package lol.purple.samsa;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;

/** Голосовые звонки: сигналинг через Turso (calls), голос через WS-релей Cloudflare. */
public class CallManager {
    public static final String RELAY = "wss://samsa-relay.samsa-grapegg.workers.dev/ws/";
    public static volatile boolean active = false;
    public static volatile boolean speaking = false;
    public static volatile long partnerId = 0;
    public static volatile String partnerNick = "";
    public static volatile long callId = 0;
    static Thread audioThread;
    static AudioRecord rec;
    static AudioTrack trk;
    static WsClient ws;

    public static String roomFor(long a, long b) {
        long lo = Math.min(a, b), hi = Math.max(a, b);
        return "call_" + lo + "_" + hi;
    }

    // ===================== минимальный WebSocket-клиент =====================
    static class WsClient {
        java.net.Socket sock;
        java.io.OutputStream out;
        java.io.InputStream in;
        volatile boolean open = true;
        Handler h;

        interface Handler {
            void onBinary(byte[] data, int len);
            void onClose();
        }

        static WsClient connect(String url, Handler h) throws Exception {
            String u = url.replace("wss://", "").replace("ws://", "");
            String host = u.split("/")[0];
            int slash = u.indexOf('/');
            String path = slash >= 0 ? u.substring(slash) : "/";
            boolean tls = url.startsWith("wss");
            java.net.Socket s = new java.net.Socket();
            s.connect(new java.net.InetSocketAddress(host, tls ? 443 : 80), 7000);
            if (tls) {
                javax.net.ssl.SSLSocketFactory f = (javax.net.ssl.SSLSocketFactory) javax.net.ssl.SSLSocketFactory.getDefault();
                s = f.createSocket(s, host, 443, true);
                ((javax.net.ssl.SSLSocket) s).startHandshake();
            }
            s.setTcpNoDelay(true);
            java.io.OutputStream o = s.getOutputStream();
            String key = android.util.Base64.encodeToString(
                    ("samsa" + System.nanoTime()).getBytes(), android.util.Base64.NO_WRAP);
            String req = "GET " + path + " HTTP/1.1\r\nHost: " + host
                    + "\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                    + "Sec-WebSocket-Key: " + key + "\r\nSec-WebSocket-Version: 13\r\n\r\n";
            o.write(req.getBytes());
            o.flush();
            java.io.InputStream in = s.getInputStream();
            StringBuilder sb = new StringBuilder();
            int b;
            while ((b = in.read()) >= 0) {
                sb.append((char) b);
                if (sb.length() > 4 && sb.substring(sb.length() - 4).equals("\r\n\r\n")) break;
                if (sb.length() > 8192) break;
            }
            if (!sb.toString().contains("101")) throw new Exception("no ws upgrade");
            WsClient c = new WsClient();
            c.sock = s; c.out = o; c.in = in; c.h = h;
            new Thread(c::readLoop, "ws-read").start();
            return c;
        }

        synchronized void sendRaw(int opcode, byte[] data) throws Exception {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            bo.write(0x80 | opcode);
            int len = data.length;
            if (len < 126) bo.write(0x80 | len);
            else {
                bo.write(0x80 | 126);
                bo.write(len >> 8);
                bo.write(len & 255);
            }
            byte[] mask = new byte[]{7, 3, 5, 1};
            bo.write(mask);
            for (int i = 0; i < len; i++) bo.write(data[i] ^ mask[i % 4]);
            out.write(bo.toByteArray());
            out.flush();
        }

        void sendBinary(byte[] data) throws Exception {
            sendRaw(0x2, data);
        }

        void readLoop() {
            try {
                java.io.DataInputStream di = new java.io.DataInputStream(in);
                while (open) {
                    int h1 = di.readUnsignedByte();
                    int h2 = di.readUnsignedByte();
                    int opcode = h1 & 0x0F;
                    long len = h2 & 0x7FL;
                    if (len == 126) len = di.readUnsignedShort();
                    else if (len == 127) len = di.readLong();
                    if ((h2 & 0x80) != 0) di.readFully(new byte[4]);
                    byte[] payload = new byte[(int) len];
                    di.readFully(payload);
                    if (opcode == 0x8) break;
                    if (opcode == 0x9) {
                        sendRaw(0xA, payload);
                    } else if (opcode == 0x1 || opcode == 0x2) {
                        if (h != null) h.onBinary(payload, payload.length);
                    }
                }
            } catch (Exception ignored) {
            } finally {
                open = false;
                try { sock.close(); } catch (Exception ignored) {}
                if (h != null) h.onClose();
            }
        }

        void close() {
            open = false;
            try { sendRaw(0x8, new byte[0]); } catch (Exception ignored) {}
            try { sock.close(); } catch (Exception ignored) {}
        }
    }

    // ===================== аудио =====================
    static void startAudio() {
        if (audioThread != null) return;
        audioThread = new Thread(() -> {
            try {
                int minRec = AudioRecord.getMinBufferSize(8000,
                        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 8000,
                        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                        Math.max(minRec, 3200));
                int minTrk = AudioTrack.getMinBufferSize(8000,
                        AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                trk = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(8000)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                        .setBufferSizeInBytes(Math.max(minTrk, 3200))
                        .setTransferMode(AudioTrack.MODE_STREAM).build();
                trk.play();
                final String room = roomFor(Net.myId, partnerId);
                ws = WsClient.connect(RELAY + room, new WsClient.Handler() {
                    public void onBinary(byte[] d, int n) {
                        speaking = true;
                        try { if (trk != null) trk.write(d, 0, n); } catch (Exception ignored) {}
                        speaking = false;
                    }
                    public void onClose() {}
                });
                rec.startRecording();
                byte[] buf = new byte[1600]; // 100 мс
                while (active) {
                    int n = rec.read(buf, 0, buf.length);
                    if (n > 0 && ws != null && ws.open) {
                        try { ws.sendBinary(java.util.Arrays.copyOf(buf, n)); } catch (Exception ignored) {}
                    }
                }
            } catch (Exception ignored) {
            } finally {
                try { if (rec != null) rec.release(); } catch (Exception ignored) {}
                try { if (trk != null) trk.release(); } catch (Exception ignored) {}
                rec = null; trk = null;
                audioThread = null;
            }
        }, "call-audio");
        audioThread.start();
    }

    // ===================== управление звонком =====================
    public static void startCall(long toId, String nick) {
        if (active) return;
        partnerId = toId;
        partnerNick = nick;
        new Thread(() -> {
            try {
                callId = Net.callCreate(toId);
            } catch (Exception ignored) {}
        }).start();
        active = true;
        startAudio();
    }

    public static void acceptCall(long cid, long fromId, String nick) {
        if (active) return;
        callId = cid;
        partnerId = fromId;
        partnerNick = nick;
        active = true;
        new Thread(() -> {
            try { Net.callState(cid, "active"); } catch (Exception ignored) {}
        }).start();
        startAudio();
    }

    public static void declineCall(long cid) {
        new Thread(() -> {
            try { Net.callState(cid, "ended"); } catch (Exception ignored) {}
        }).start();
    }

    public static void hangup() {
        if (!active && callId == 0) return;
        active = false;
        final long cid = callId;
        callId = 0;
        try { if (ws != null) ws.close(); } catch (Exception ignored) {}
        ws = null;
        try { if (rec != null) rec.stop(); } catch (Exception ignored) {}
        try { if (trk != null) trk.stop(); } catch (Exception ignored) {}
        new Thread(() -> {
            try { if (cid > 0) Net.callState(cid, "ended"); } catch (Exception ignored) {}
        }).start();
        partnerId = 0;
    }
}
