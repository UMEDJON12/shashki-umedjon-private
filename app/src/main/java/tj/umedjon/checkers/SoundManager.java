package tj.umedjon.checkers;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;

/**
 * Автономный синтезатор звуковых эффектов для шашек (без внешних аудиофайлов).
 * Генерирует мягкие деревянные клики, звук взятия, превращения в дамку и победы.
 */
public class SoundManager {
    private static final int SAMPLE_RATE = 22050;
    private volatile boolean enabled = true;

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void playSelect() {
        playAsync(new double[]{520}, new int[]{35}, 0.25);
    }

    public void playMove() {
        playAsync(new double[]{310, 220}, new int[]{30, 40}, 0.35);
    }

    public void playCapture() {
        playAsync(new double[]{440, 620}, new int[]{45, 55}, 0.45);
    }

    public void playKing() {
        playAsync(new double[]{523.25, 659.25, 783.99, 1046.50}, new int[]{70, 70, 70, 140}, 0.45);
    }

    public void playWin() {
        playAsync(new double[]{523.25, 659.25, 783.99, 1046.50}, new int[]{90, 90, 90, 220}, 0.50);
    }

    public void playLose() {
        playAsync(new double[]{392.0, 349.23, 311.13, 261.63}, new int[]{100, 100, 100, 220}, 0.40);
    }

    private void playAsync(final double[] freqs, final int[] durationsMs, final double volume) {
        if (!enabled) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    int totalSamples = 0;
                    for (int d : durationsMs) {
                        totalSamples += (SAMPLE_RATE * d) / 1000;
                    }
                    short[] buffer = new short[totalSamples];
                    int offset = 0;
                    for (int n = 0; n < freqs.length; n++) {
                        int count = (SAMPLE_RATE * durationsMs[n]) / 1000;
                        double freq = freqs[n];
                        for (int i = 0; i < count; i++) {
                            double t = (double) i / SAMPLE_RATE;
                            // Плавная огибающая (attack + exponential decay)
                            double env = Math.min(1.0, i / 40.0) * Math.exp(-4.5 * i / (double) count);
                            double sample = Math.sin(2.0 * Math.PI * freq * t)
                                    + 0.25 * Math.sin(4.0 * Math.PI * freq * t);
                            int val = (int) (sample * env * volume * 32767.0);
                            if (val > 32767) val = 32767;
                            if (val < -32768) val = -32768;
                            buffer[offset + i] = (short) val;
                        }
                        offset += count;
                    }

                    int minBuf = AudioTrack.getMinBufferSize(
                            SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                    int bufBytes = Math.max(minBuf, buffer.length * 2);

                    AudioTrack track;
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        track = new AudioTrack.Builder()
                                .setAudioAttributes(new AudioAttributes.Builder()
                                        .setUsage(AudioAttributes.USAGE_GAME)
                                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                        .build())
                                .setAudioFormat(new AudioFormat.Builder()
                                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                        .setSampleRate(SAMPLE_RATE)
                                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                        .build())
                                .setBufferSizeInBytes(bufBytes)
                                .setTransferMode(AudioTrack.MODE_STATIC)
                                .build();
                    } else {
                        track = new AudioTrack(
                                AudioManager.STREAM_MUSIC,
                                SAMPLE_RATE,
                                AudioFormat.CHANNEL_OUT_MONO,
                                AudioFormat.ENCODING_PCM_16BIT,
                                bufBytes,
                                AudioTrack.MODE_STATIC);
                    }

                    track.write(buffer, 0, buffer.length);
                    track.play();
                    Thread.sleep((totalSamples * 1000L) / SAMPLE_RATE + 40);
                    track.stop();
                    track.release();
                } catch (Throwable ignored) {
                }
            }
        }).start();
    }
}
