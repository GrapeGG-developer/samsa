package lol.purple.samsa;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

public class Audio {
    static final int SR = 22050;
    public boolean enabled = true;

    public void play(final String name) {
        if (!enabled) return;
        new Thread(() -> {
            AudioTrack tr = null;
            try {
                byte[] pcm = gen(name);
                int min = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                tr = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setSampleRate(SR)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                        .setBufferSizeInBytes(Math.max(min, pcm.length * 2))
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build();
                tr.write(pcm, 0, pcm.length);
                tr.play();
                Thread.sleep(pcm.length / 2L * 1000L / SR + 60);
                tr.release();
            } catch (Exception e) {
                try { if (tr != null) tr.release(); } catch (Exception ignored) {}
            }
        }).start();
    }

    static byte[] gen(String name) {
        switch (name) {
            case "shoot": return tone(880, 440, 0.07, 0.5, true);
            case "hit": return tone(200, 130, 0.06, 0.6, false);
            case "boom": return noise(0.16);
            case "coin": return tone(1320, 1760, 0.07, 0.45, true);
            case "level": return concat(tone(660, 660, 0.08, 0.5, true), tone(880, 880, 0.08, 0.5, true), tone(1320, 1320, 0.12, 0.5, true));
            case "click": return tone(700, 700, 0.03, 0.35, true);
            case "hurt": return tone(150, 90, 0.14, 0.65, false);
            case "shock": return concat(noise(0.1), tone(220, 60, 0.22, 0.7, false));
            default: return tone(600, 600, 0.04, 0.3, true);
        }
    }

    static byte[] tone(double f0, double f1, double dur, double vol, boolean sine) {
        int n = (int) (SR * dur);
        byte[] out = new byte[n * 2];
        for (int i = 0; i < n; i++) {
            double t = (double) i / SR;
            double f = f0 + (f1 - f0) * (t / dur);
            double env = Math.max(0, 1 - t / dur);
            double s = Math.sin(2 * Math.PI * f * t);
            if (!sine) s = s > 0 ? 1 : -1;
            short v = (short) (s * env * vol * 30000);
            out[i * 2] = (byte) (v & 0xff);
            out[i * 2 + 1] = (byte) ((v >> 8) & 0xff);
        }
        return out;
    }

    static byte[] noise(double dur) {
        int n = (int) (SR * dur);
        byte[] out = new byte[n * 2];
        double last = 0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / SR;
            double env = Math.max(0, 1 - t / dur);
            double r = (Math.random() * 2 - 1);
            last = last * 0.6 + r * 0.4;
            short v = (short) (last * env * 26000);
            out[i * 2] = (byte) (v & 0xff);
            out[i * 2 + 1] = (byte) ((v >> 8) & 0xff);
        }
        return out;
    }

    static byte[] concat(byte[]... arrs) {
        int n = 0;
        for (byte[] a : arrs) n += a.length;
        byte[] out = new byte[n];
        int o = 0;
        for (byte[] a : arrs) {
            System.arraycopy(a, 0, out, o, a.length);
            o += a.length;
        }
        return out;
    }
}
