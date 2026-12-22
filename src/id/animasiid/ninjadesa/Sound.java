package id.animasiid.ninjadesa;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

/** Musik & SFX orisinal yang disintesis sendiri (tanpa berkas audio berlisensi). */
public final class Sound {
    private Sound() {}
    public static boolean musicOn = true;
    public static boolean sfxOn = true;
    private static volatile boolean musicRunning = false;
    private static Thread musicThread;
    private static AudioTrack musicTrack;
    private static volatile int musicGen = 0;

    private static final int SR = 22050;

    public static synchronized void startMusic() {
        if (!musicOn || musicRunning) return;
        musicRunning = true;
        final int gen = ++musicGen;
        musicThread = new Thread(() -> {
            try {
                int buf = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT);
                musicTrack = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setSampleRate(SR).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                        .setBufferSizeInBytes(Math.max(buf, SR))
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build();
                musicTrack.play();
                // Melodi pentatonik orisinal, pelan, berputar.
                double[] notes = {392, 440, 523.25, 587.33, 659.25, 587.33, 523.25, 440,
                        392, 329.63, 392, 440, 493.88, 440, 392, 0};
                int idx = 0;
                while (musicRunning && musicOn && gen == musicGen) {
                    double f = notes[idx % notes.length];
                    idx++;
                    writeTone(musicTrack, f, 420, 0.10, true);
                    if (!musicRunning) break;
                }
            } catch (Exception ignored) {
            } finally {
                if (gen == musicGen) {
                    try { if (musicTrack != null) { musicTrack.stop(); musicTrack.release(); } }
                    catch (Exception ignored) {}
                    musicTrack = null;
                    musicRunning = false;
                }
            }
        }, "nd-music");
        musicThread.setDaemon(true);
        musicThread.start();
    }

    public static synchronized void stopMusic() {
        musicRunning = false;
        musicGen++;
        try { if (musicTrack != null) { musicTrack.pause(); musicTrack.flush(); musicTrack.stop(); } }
        catch (Exception ignored) {}
    }

    private static void writeTone(AudioTrack track, double freq, int ms, double vol, boolean soft) {
        int n = SR * ms / 1000;
        short[] data = new short[n];
        for (int i = 0; i < n; i++) {
            double t = (double) i / SR;
            double env = soft ? Math.min(1.0, i / (SR * 0.05)) * Math.max(0, 1.0 - (double) i / n)
                    : Math.max(0, 1.0 - (double) i / n);
            double v = freq <= 0 ? 0 : Math.sin(2 * Math.PI * freq * t) * 0.8
                    + Math.sin(2 * Math.PI * freq * 2 * t) * 0.2;
            data[i] = (short) (v * env * vol * 32767);
        }
        track.write(data, 0, n);
    }

    /** kind: 0 klik, 1 serang, 2 jurus, 3 sembuh, 4 menang, 5 kalah, 6 koin */
    public static void sfx(int kind) {
        if (!sfxOn) return;
        Thread t = new Thread(() -> {
            try {
                int buf = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT);
                AudioTrack track = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setSampleRate(SR).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                        .setBufferSizeInBytes(Math.max(buf, SR / 2))
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build();
                track.play();
                switch (kind) {
                    case 0: writeTone(track, 660, 70, 0.18, false); break;
                    case 1: writeTone(track, 220, 120, 0.30, false); writeTone(track, 160, 140, 0.30, false); break;
                    case 2:
                        writeTone(track, 330, 110, 0.28, false);
                        writeTone(track, 495, 110, 0.28, false);
                        writeTone(track, 660, 180, 0.30, false);
                        break;
                    case 3: writeTone(track, 523, 160, 0.22, true); writeTone(track, 784, 220, 0.22, true); break;
                    case 4:
                        for (double f : new double[]{523, 659, 784, 1046}) writeTone(track, f, 170, 0.26, true);
                        break;
                    case 5:
                        for (double f : new double[]{392, 330, 262}) writeTone(track, f, 220, 0.26, true);
                        break;
                    case 6: writeTone(track, 988, 80, 0.22, false); writeTone(track, 1319, 140, 0.22, false); break;
                    default: writeTone(track, 440, 90, 0.2, false);
                }
                Thread.sleep(60);
                track.stop(); track.release();
            } catch (Exception ignored) {}
        }, "nd-sfx");
        t.setDaemon(true);
        t.start();
    }
}
