package com.shopims.app.hardware;

import android.content.Context;
import android.media.Image;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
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

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Wraps AndroidX CameraX + Google ML Kit On-Device Text Recognition v2 (100% offline).
 * Supports two modes:
 * 1) Live continuous OCR scanning (used by QuickSellHasteActivity).
 * 2) Manual photo capture + on-demand OCR (used by AddEditItemActivity so pictures are
 *    captured strictly when the user taps the shutter button, never automatically).
 */
public class CameraOcrHelper {

    public interface OcrListener {
        void onTextDetected(String detectedText);
        void onCameraError(String message);
    }

    public interface CameraErrorListener {
        void onCameraError(String message);
    }

    public interface ManualCaptureCallback {
        void onPhotoCaptured(@NonNull File photoFile, @NonNull String detectedText);
        void onCaptureError(@NonNull String message);
    }

    private final Context context;
    private final TextRecognizer textRecognizer;
    private final ExecutorService cameraExecutor;
    private final AtomicBoolean isPaused = new AtomicBoolean(false);
    private ProcessCameraProvider cameraProvider;
    private ImageCapture imageCapture;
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
                imageCapture = null;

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

    /**
     * Starts back-camera preview with ImageCapture ONLY (no automatic ImageAnalysis).
     * Pictures and OCR run exclusively when {@link #capturePhotoAndRunOcr} is invoked by the user.
     */
    public void startManualCaptureCamera(
            @NonNull LifecycleOwner lifecycleOwner,
            @NonNull PreviewView previewView,
            @NonNull CameraErrorListener listener
    ) {
        ListenableFuture<ProcessCameraProvider> providerFuture = ProcessCameraProvider.getInstance(context);
        providerFuture.addListener(() -> {
            try {
                cameraProvider = providerFuture.get();

                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build();

                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture
                );
            } catch (Exception e) {
                imageCapture = null;
                listener.onCameraError("Could not start camera: " + e.getMessage());
            }
        }, ContextCompat.getMainExecutor(context));
    }

    /**
     * Manually captures a single photo to {@code outputFile} and runs offline ML Kit OCR on it.
     * Callbacks are always delivered on the main thread.
     */
    public void capturePhotoAndRunOcr(
            @NonNull File outputFile,
            @NonNull ManualCaptureCallback callback
    ) {
        if (imageCapture == null) {
            callback.onCaptureError("Camera is still initializing. Please try again.");
            return;
        }

        ImageCapture.OutputFileOptions outputOptions =
                new ImageCapture.OutputFileOptions.Builder(outputFile).build();

        imageCapture.takePicture(
                outputOptions,
                ContextCompat.getMainExecutor(context),
                new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(@NonNull ImageCapture.OutputFileResults outputFileResults) {
                        runOcrOnSavedPhoto(outputFile, callback);
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException exception) {
                        callback.onCaptureError("Could not capture picture: " + exception.getMessage());
                    }
                }
        );
    }

    private void runOcrOnSavedPhoto(@NonNull File photoFile, @NonNull ManualCaptureCallback callback) {
        try {
            InputImage inputImage = InputImage.fromFilePath(context, Uri.fromFile(photoFile));
            textRecognizer.process(inputImage)
                    .addOnSuccessListener(ContextCompat.getMainExecutor(context), visionText -> {
                        String text = visionText.getText() != null ? visionText.getText().trim() : "";
                        callback.onPhotoCaptured(photoFile, text);
                    })
                    .addOnFailureListener(ContextCompat.getMainExecutor(context), e -> {
                        // Still return the captured photo even if OCR cannot read text from it.
                        callback.onPhotoCaptured(photoFile, "");
                    });
        } catch (IOException e) {
            callback.onPhotoCaptured(photoFile, "");
        }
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

    /**
     * Unbinds camera use cases without closing the helper so the user can reopen camera mode later.
     */
    public void stopCamera() {
        imageCapture = null;
        if (cameraProvider != null) {
            ContextCompat.getMainExecutor(context).execute(() -> {
                if (cameraProvider != null) {
                    cameraProvider.unbindAll();
                }
            });
        }
    }

    public void release() {
        imageCapture = null;
        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }
        textRecognizer.close();
        cameraExecutor.shutdown();
    }
}
