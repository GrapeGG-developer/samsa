package lol.purple.samsa;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.SoundPool;

import java.util.HashMap;
import java.util.Map;

/** Реальные звуки и музыка из assets/audio (WAV), синтез — только как запасной вариант. */
public class Audio {

    public boolean enabled = true;
    public float sfxVol = 1f;
    public float musVol = 1f;

    public void setVolumes(float sfx, float mus) {
        sfxVol = Math.max(0f, Math.min(1f, sfx));
        musVol = Math.max(0f, Math.min(1f, mus));
        if (music != null) music.setVolume(0.32f * musVol, 0.32f * musVol);
    }
    SoundPool pool;
    MediaPlayer music;
    String musicName = "";
    final Map<String, Integer> sounds = new HashMap<>();
    Context ctx;

    public Audio(Context c) {
        ctx = c.getApplicationContext();
        AudioAttributes aa = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        pool = new SoundPool.Builder().setMaxStreams(8).setAudioAttributes(aa).build();
        String[] names = {"shoot", "shoot2", "shoot3", "shoot4", "hit", "boom", "coin", "hurt", "levelup", "levelup2", "levelup3", "levelup4", "upgrade", "click", "death", "spawn", "kill", "wave"};
        for (String n : names) {
            try {
                AssetFileDescriptor fd = ctx.getAssets().openFd("audio/" + n + ".wav");
                sounds.put(n, pool.load(fd, 1));
            } catch (Exception ignored) {
            }
        }
        if (sounds.containsKey("levelup")) sounds.put("level", sounds.get("levelup"));
    }

    final java.util.Random sndRnd = new java.util.Random();

    public void play(String name) {
        if (!enabled) return;
        String key = name;
        float rate = 1f;
        if (name.equals("shoot")) {
            String[] variants = {"shoot", "shoot2", "shoot3", "shoot4"};
            key = variants[sndRnd.nextInt(variants.length)];
            rate = 0.86f + sndRnd.nextFloat() * 0.44f;
        }
        if (name.equals("level") || name.equals("levelup")) {
            String[] variants = {"levelup", "levelup2", "levelup3", "levelup4"};
            key = variants[sndRnd.nextInt(variants.length)];
            rate = 0.94f + sndRnd.nextFloat() * 0.18f;
        }
        Integer id = sounds.get(key);
        if (id == null) id = sounds.get(name);
        if (id != null && id != 0) {
            float v = 0.85f * sfxVol;
            pool.play(id, v, v, 1, 0, rate);
        }
    }

    // ---- потоковое радио: реальные треки из интернета, каждый запуск новый порядок ----
    static final String U = "https://incompetech.com/music/royalty-free/mp3-royaltyfree/";
    // меню — мелодичное и красивое
    static final String[] RADIO_MENU = {
            U + "Inspired.mp3", U + "Babylon.mp3", U + "Decisions.mp3",
            U + "Ossuary%206%20-%20Air.mp3", U + "Impact%20Lento.mp3",
            U + "Take%20a%20Chance.mp3", U + "Cut%20and%20Run.mp3",
            U + "Cipher.mp3", U + "Mistake%20the%20Getaway.mp3", U + "Bright%20Wish.mp3",
    };
    // бой — энергичное
    static final String[] RADIO_BATTLE = {
            U + "Voltaic.mp3", U + "Electrodoodle.mp3", U + "Killers.mp3",
            U + "Volatile%20Reaction.mp3", U + "Ready%20Aim%20Fire.mp3",
            U + "Hitman.mp3", U + "Disco%20con%20Tutti.mp3",
            U + "EDM%20Detection%20Mode.mp3", U + "Digital%20Lemonade.mp3", U + "Blip%20Stream.mp3",
    };
    // победа — яркий короткий подъём
    static final String[] RADIO_WIN = { U + "Exhilarate.mp3" };
    int radioMode = -1;
    String[] radioSet() {
        return radioMode == 1 ? RADIO_BATTLE : radioMode == 2 ? RADIO_WIN : RADIO_MENU;
    }
    final java.util.ArrayList<Integer> radioOrder = new java.util.ArrayList<>();
    int radioIdx = 0, radioFails = 0;
    boolean streamMode = true, streamStarted = false;
    long streamCreatedAt = 0;

    public void music(String name) {
        if (name.isEmpty()) {
            stopMusic();
            return;
        }
        if (streamMode) {
            int want = name.equals("battle") ? 1 : name.equals("win") ? 2 : 0;
            if (want != radioMode) {
                radioMode = want;
                radioOrder.clear();
                radioIdx = 0;
                for (int i = 0; i < radioSet().length; i++) radioOrder.add(i);
                java.util.Collections.shuffle(radioOrder);
                streamStarted = true;
                stopMusic();
                startStream();
                return;
            }
            if (!streamStarted) {
                streamStarted = true;
                for (int i = 0; i < radioSet().length; i++) radioOrder.add(i);
                java.util.Collections.shuffle(radioOrder);
            }
            if (music == null) {
                startStream();
            } else if (!music.isPlaying() && System.currentTimeMillis() - streamCreatedAt > 9000) {
                startStream(); // застрял в prepareAsync — перезапуск
            }
            return;
        }
        // локальный запасной трек, если интернет недоступен
        if (name.equals(musicName)) return;
        musicName = name;
        stopMusic();
        if (!enabled) return;
        try {
            music = new MediaPlayer();
            AssetFileDescriptor fd = ctx.getAssets().openFd("audio/music_" + name + ".wav");
            music.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
            music.setLooping(true);
            music.setVolume(0.32f * musVol, 0.32f * musVol);
            music.prepare();
            music.start();
        } catch (Exception e) {
            music = null;
        }
    }

    void startStream() {
        if (!enabled || radioOrder.isEmpty()) return;
        stopMusic();
        int idx = radioOrder.get(radioIdx % radioOrder.size());
        radioIdx++;
        if (radioIdx % radioOrder.size() == 0) java.util.Collections.shuffle(radioOrder);
        try {
            final MediaPlayer mp = new MediaPlayer();
            music = mp;
            streamCreatedAt = System.currentTimeMillis();
            AudioAttributes aa = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
            mp.setAudioAttributes(aa);
            mp.setDataSource(radioSet()[idx]);
            mp.setVolume(0.3f * musVol, 0.3f * musVol);
            mp.setOnPreparedListener(p -> {
                radioFails = 0;
                p.start();
            });
            mp.setOnCompletionListener(p -> startStream());
            mp.setOnErrorListener((p, what, extra) -> {
                radioFails++;
                if (radioFails >= 3) {
                    streamMode = false;
                    musicName = "";
                    music("menu");
                } else {
                    startStream();
                }
                return true;
            });
            mp.prepareAsync();
        } catch (Exception e) {
            radioFails++;
            if (radioFails >= 3) {
                streamMode = false;
                musicName = "";
                music("menu");
            } else {
                startStream();
            }
        }
    }

    public void stopMusic() {
        if (music != null) {
            try {
                music.stop();
                music.release();
            } catch (Exception ignored) {
            }
            music = null;
        }
    }
}
