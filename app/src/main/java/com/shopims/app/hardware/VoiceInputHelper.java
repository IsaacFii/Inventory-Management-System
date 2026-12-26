package com.shopims.app.hardware;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Simple wrapper around Android's built-in SpeechRecognizer for hands-free
 * item search, item naming, and custom return-reason dictation.
 */
public class VoiceInputHelper {

    public interface VoiceCallback {
        void onListeningStarted();
        void onSpeechResult(String spokenText);
        void onSpeechError(String message);
    }

    private final Context context;
    private SpeechRecognizer speechRecognizer;

    public VoiceInputHelper(Context context) {
        this.context = context;
    }

    /**
     * Starts live microphone listening using SpeechRecognizer.
     * Caller should ensure RECORD_AUDIO permission is granted first.
     */
    public void startListening(VoiceCallback callback) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            callback.onSpeechError("Voice recognition is not available on this device.");
            return;
        }

        stopListening();
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context);
        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override
            public void onReadyForSpeech(Bundle params) {
                callback.onListeningStarted();
            }

            @Override
            public void onBeginningOfSpeech() {}

            @Override
            public void onRmsChanged(float rmsdB) {}

            @Override
            public void onBufferReceived(byte[] buffer) {}

            @Override
            public void onEndOfSpeech() {}

            @Override
            public void onError(int error) {
                callback.onSpeechError("Could not capture speech (code " + error + "). Try again.");
            }

            @Override
            public void onResults(Bundle results) {
                ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches != null && !matches.isEmpty()) {
                    callback.onSpeechResult(matches.get(0));
                } else {
                    callback.onSpeechError("No speech recognized.");
                }
            }

            @Override
            public void onPartialResults(Bundle partialResults) {}

            @Override
            public void onEvent(int eventType, Bundle params) {}
        });

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        speechRecognizer.startListening(intent);
    }

    public void stopListening() {
        if (speechRecognizer != null) {
            try {
                speechRecognizer.stopListening();
                speechRecognizer.destroy();
            } catch (Exception ignored) {
            }
            speechRecognizer = null;
        }
    }
}
