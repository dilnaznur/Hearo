package com.example.hearo;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.camera2.CameraManager;
import android.media.AudioRecord;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.app.Service;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import org.tensorflow.lite.support.audio.TensorAudio;
import org.tensorflow.lite.support.label.Category;
import org.tensorflow.lite.task.audio.classifier.AudioClassifier;
import org.tensorflow.lite.task.audio.classifier.Classifications;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class MyForegroundService extends Service {

    private static final String CHANNEL_ID = "AudioServiceChannel";
    private AudioClassifier classifier;
    private TensorAudio tensor;
    private AudioRecord record;
    private boolean hasVibratedRecently = false;
    private static final float probabilityThreshold = 0.3f;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        startForeground(1, buildNotification());
        try {
            classifier = AudioClassifier.createFromFile(this, "yamnet_classification.tflite");
            tensor = classifier.createInputTensorAudio();
        } catch (IOException e) {
            e.printStackTrace();
        }
        startAudioClassification();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void startAudioClassification() {
        record = classifier.createAudioRecord();
        record.startRecording();

        Handler handler = new Handler(Looper.getMainLooper());
        Runnable runnable = new Runnable() {
            @Override
            public void run() {
                tensor.load(record);
                List<Classifications> output = classifier.classify(tensor);
                List<Category> finalOutput = new ArrayList<>();
                for (Classifications classifications : output) {
                    for (Category category : classifications.getCategories()) {
                        if (category.getScore() > probabilityThreshold) {
                            finalOutput.add(category);
                        }
                    }
                }
                finalOutput.sort((o1, o2) -> Float.compare(o2.getScore(), o1.getScore()));

                SharedPreferences prefs = getSharedPreferences("sound_prefs", MODE_PRIVATE);

                boolean dangerousSoundDetected = false;
                String detectedLabel = null;

                for (Category category : finalOutput) {
                    String label = category.getLabel().toLowerCase();

                    if ((label.contains("car horn") && prefs.getBoolean("car_horn", true)) ||
                            (label.contains("siren") && prefs.getBoolean("siren", true)) ||
                            (label.contains("doorbell") && prefs.getBoolean("doorbell", true)) ||
                            (label.contains("crying") && prefs.getBoolean("crying", true)) ||
                            (label.contains("glass") && prefs.getBoolean("glass", true)) ||
                            (label.contains("microwave") && prefs.getBoolean("microwave", true))) {

                        dangerousSoundDetected = true;
                        detectedLabel = label;
                        break;
                    }
                }

                if (dangerousSoundDetected && !hasVibratedRecently) {
                    vibratePhone();
                    toggleFlashlight(true);
                    sendSoundNotification(detectedLabel);
                    new Handler().postDelayed(() -> toggleFlashlight(false), 1500);
                    hasVibratedRecently = true;
                    new Handler().postDelayed(() -> hasVibratedRecently = false, 5000);
                }
                handler.postDelayed(this, 500);
            }
        };
        handler.post(runnable);
    }

    private void vibratePhone() {
        Vibrator vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(1500, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(1500);
            }
        }
    }

    private void toggleFlashlight(boolean state) {
        CameraManager cameraManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        try {
            String cameraId = cameraManager.getCameraIdList()[0];
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                cameraManager.setTorchMode(cameraId, state);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void sendSoundNotification(String soundLabel) {
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Dangerous sound detected!")
                .setContentText("Detected: " + soundLabel)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true);

        NotificationManager notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        notificationManager.notify(2, builder.build());
    }


    private Notification buildNotification() {
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Audio Service")
                .setContentText("Listening for sounds...")
                .setSmallIcon(R.drawable.ic_notification)
                .setOngoing(true)
                .build();
    }


    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            CharSequence name = "Audio Service";
            String description = "This is a service to classify audio sounds in the background";
            int importance = NotificationManager.IMPORTANCE_DEFAULT;
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, name, importance);
            channel.setDescription(description);
            NotificationManager notificationManager = getSystemService(NotificationManager.class);
            if (notificationManager != null) {
                notificationManager.createNotificationChannel(channel);
            }
        }
    }


    @Override
    public void onDestroy() {
        super.onDestroy();
        if (record != null) {
            record.stop();
        }
    }
}
