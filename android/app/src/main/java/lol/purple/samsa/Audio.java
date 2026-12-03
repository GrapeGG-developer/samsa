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
        String[] names = {"shoot", "hit", "boom", "coin", "hurt", "levelup", "click", "death"};
        for (String n : names) {
            try {
                AssetFileDescriptor fd = ctx.getAssets().openFd("audio/" + n + ".wav");
                sounds.put(n, pool.load(fd, 1));
            } catch (Exception ignored) {
            }
        }
        if (sounds.containsKey("levelup")) sounds.put("level", sounds.get("levelup"));
    }

    public void play(String name) {
        if (!enabled) return;
        Integer id = sounds.get(name);
        if (id != null && id != 0) {
            float v = 0.85f * sfxVol;
            pool.play(id, v, v, 1, 0, 1f);
        }
    }

    public void music(String name) {
        if (name.equals(musicName)) return;
        musicName = name;
        stopMusic();
        if (!enabled || name.isEmpty()) return;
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
