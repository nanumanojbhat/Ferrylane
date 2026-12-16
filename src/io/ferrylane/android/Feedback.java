package io.ferrylane.android;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

final class Feedback {
    enum Cue { TAP, ADD, START, CONNECT, SUCCESS, STOP, ERROR }

    private static final int RATE = 44100;
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());

    Feedback(Context c) { context = c.getApplicationContext(); }

    void play(Cue cue) {
        Prefs prefs = new Prefs(context);
        try {
            if (prefs.haptics()) vibrate(cue);
            if (prefs.sounds() && cue != Cue.TAP) chime(cue);
        } catch (RuntimeException ignored) {
        }
    }

    private void vibrate(Cue cue) {
        Vibrator v = context.getSystemService(VibratorManager.class).getDefaultVibrator();
        if (!v.hasVibrator()) return;
        VibrationEffect e;
        switch (cue) {
            case TAP: e = VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK); break;
            case ADD: e = VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK); break;
            case START:
            case CONNECT: e = VibrationEffect.createWaveform(new long[]{0, 18, 60, 28}, -1); break;
            case SUCCESS: e = VibrationEffect.createWaveform(new long[]{0, 20, 50, 20, 50, 45}, -1); break;
            case ERROR: e = VibrationEffect.createWaveform(new long[]{0, 60, 70, 60}, -1); break;
            default: e = VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK);
        }
        v.vibrate(e, VibrationAttributes.createForUsage(cue == Cue.TAP || cue == Cue.ADD
                ? VibrationAttributes.USAGE_TOUCH : VibrationAttributes.USAGE_NOTIFICATION));
    }

    private void chime(Cue cue) {
        AudioManager audio = context.getSystemService(AudioManager.class);
        if (audio.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) return;
        double[] notes;
        switch (cue) {
            case ADD: notes = new double[]{880}; break;
            case START: notes = new double[]{523.25, 783.99}; break;
            case CONNECT: notes = new double[]{659.25, 987.77}; break;
            case SUCCESS: notes = new double[]{523.25, 659.25, 1046.5}; break;
            case STOP: notes = new double[]{659.25, 440}; break;
            default: notes = new double[]{233.08, 196};
        }
        short[] pcm = synth(notes);
        AudioTrack t = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.length * 2).build();
        t.write(pcm, 0, pcm.length);
        t.play();
        main.postDelayed(t::release, pcm.length * 1000L / RATE + 250);
    }

    static short[] synth(double[] notes) {
        int step = RATE * 85 / 1000, tail = RATE * 220 / 1000;
        short[] out = new short[step * (notes.length - 1) + tail];
        for (int n = 0; n < notes.length; n++) {
            for (int i = 0; i < tail; i++) {
                double t = i / (double) RATE;
                double env = Math.min(1, t / 0.006) * Math.exp(-t * 18);
                double s = Math.sin(2 * Math.PI * notes[n] * t) + 0.25 * Math.sin(4 * Math.PI * notes[n] * t);
                int at = step * n + i;
                out[at] = (short) Math.max(-32767, Math.min(32767, out[at] + s * env * 7000));
            }
        }
        return out;
    }
}
