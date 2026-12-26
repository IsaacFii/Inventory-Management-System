package com.shopims.app.hardware;

import android.content.Context;
import android.media.Image;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleOwner;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Wraps AndroidX CameraX + Google ML Kit On-Device Text Recognition v2 (100% offline).
 * Used by both QuickSellHasteActivity and AddEditItemActivity.
 */
public class CameraOcrHelper {

    public interface OcrListener {
        void onTextDetected(String detectedText);
        void onCameraError(String message);
    }

    private final Context context;
    private final TextRecognizer textRecognizer;
    private final ExecutorService cameraExecutor;
    private final AtomicBoolean isPaused = new AtomicBoolean(false);
    private ProcessCameraProvider cameraProvider;
    private long lastEmitTimestampMs = 0L;

    public CameraOcrHelper(Context context) {
        this.context = context.getApplicationContext();
        this.textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        this.cameraExecutor = Executors.newSingleThreadExecutor();
    }

    /**
     * Starts live back-camera preview and feeds frames into ML Kit OCR.
     * Throttles callbacks (~450ms) so Haste Mode stays fast without flooding the UI.
     */
    public void startCamera(
            @NonNull LifecycleOwner lifecycleOwner,
            @NonNull PreviewView previewView,
            @NonNull OcrListener listener
    ) {
        ListenableFuture<ProcessCameraProvider> providerFuture = ProcessCameraProvider.getInstance(context);
        providerFuture.addListener(() -> {
            try {
                cameraProvider = providerFuture.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();

                analysis.setAnalyzer(cameraExecutor, imageProxy -> analyzeFrame(imageProxy, listener));

                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis
                );
            } catch (Exception e) {
                listener.onCameraError("Could not start camera: " + e.getMessage());
            }
        }, ContextCompat.getMainExecutor(context));
    }

    @OptIn(markerClass = ExperimentalGetImage.class)
    private void analyzeFrame(@NonNull ImageProxy imageProxy, @NonNull OcrListener listener) {
        long now = System.currentTimeMillis();
        if (isPaused.get() || (now - lastEmitTimestampMs) < 450L) {
            imageProxy.close();
            return;
        }

        Image mediaImage = imageProxy.getImage();
        if (mediaImage == null) {
            imageProxy.close();
            return;
        }

        InputImage inputImage = InputImage.fromMediaImage(
                mediaImage,
                imageProxy.getImageInfo().getRotationDegrees()
        );

        textRecognizer.process(inputImage)
                .addOnSuccessListener(visionText -> {
                    String text = visionText.getText();
                    if (text != null && !text.trim().isEmpty() && !isPaused.get()) {
                        lastEmitTimestampMs = System.currentTimeMillis();
                        listener.onTextDetected(text.trim());
                    }
                })
                .addOnFailureListener(e -> {
                    // Ignore transient single-frame OCR errors so scanning remains smooth.
                })
                .addOnCompleteListener(task -> imageProxy.close());
    }

    public void pauseScanning() {
        isPaused.set(true);
    }

    public void resumeScanning() {
        isPaused.set(false);
        lastEmitTimestampMs = 0L;
    }

    public void release() {
        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }
        textRecognizer.close();
        cameraExecutor.shutdown();
    }
}
