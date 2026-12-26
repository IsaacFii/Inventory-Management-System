package com.shopims.app.hardware;

import android.content.Context;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.speech.tts.TextToSpeech;

import java.util.Locale;

/**
 * Provides speaker audio cues (TextToSpeech + ToneGenerator) and tactile haptic feedback
 * so shop staff get immediate confirmation in Haste Mode without staring at the screen.
 */
public class AudioFeedbackManager {

    private final Context context;
    private TextToSpeech tts;
    private boolean isTtsReady = false;
    private ToneGenerator toneGenerator;

    public AudioFeedbackManager(Context context) {
        this.context = context.getApplicationContext();
        try {
            toneGenerator = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85);
        } catch (Exception ignored) {
            toneGenerator = null;
        }

        tts = new TextToSpeech(this.context, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int langResult = tts.setLanguage(Locale.getDefault());
                isTtsReady = langResult != TextToSpeech.LANG_MISSING_DATA
                        && langResult != TextToSpeech.LANG_NOT_SUPPORTED;
            }
        });
    }

    /**
     * Plays a crisp confirmation beep and short gentle vibration on scan or sale success.
     */
    public void playSuccessCue() {
        if (toneGenerator != null) {
            try {
                toneGenerator.startTone(ToneGenerator.TONE_PROP_ACK, 150);
            } catch (Exception ignored) {
            }
        }
        vibrate(70);
    }

    /**
     * Plays a distinct low warning tone and double pulse on error or defective alert.
     */
    public void playWarningCue() {
        if (toneGenerator != null) {
            try {
                toneGenerator.startTone(ToneGenerator.TONE_PROP_NACK, 250);
            } catch (Exception ignored) {
            }
        }
        vibrate(180);
    }

    /**
     * Speaks a concise confirmation message aloud via the phone speaker (e.g., "Sale recorded").
     */
    public void speak(String message) {
        if (isTtsReady && tts != null && message != null && !message.isEmpty()) {
            tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "shop_ims_utterance");
        }
    }

    public void vibrate(long durationMs) {
        try {
            Vibrator vibrator;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager manager = (VibratorManager) context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                vibrator = manager != null ? manager.getDefaultVibrator() : null;
            } else {
                vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
            }
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    vibrator.vibrate(durationMs);
                }
            }
        } catch (Exception ignored) {
        }
    }

    public void shutdown() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
        if (toneGenerator != null) {
            toneGenerator.release();
            toneGenerator = null;
        }
    }
}
