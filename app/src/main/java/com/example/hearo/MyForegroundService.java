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
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import org.tensorflow.lite.support.audio.TensorAudio;
import org.tensorflow.lite.support.label.Category;
import org.tensorflow.lite.task.audio.classifier.AudioClassifier;
import org.tensorflow.lite.task.audio.classifier.Classifications;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class MyForegroundService extends Service {

    private static final String CHANNEL_ID = "AudioServiceChannel";

    // ✅ ДОБАВЛЕНЫ ДЕЙСТВИЯ ДЛЯ ПАУЗЫ/ВОЗОБНОВЛЕНИЯ
    public static final String ACTION_PAUSE = "com.example.hearo.PAUSE_SERVICE";
    public static final String ACTION_RESUME = "com.example.hearo.RESUME_SERVICE";

    public static final String ACTION_CLASSIFICATION_RESULT = "com.example.hearo.CLASSIFICATION_RESULT";
    public static final String ACTION_DANGER_DETECTED = "com.example.hearo.DANGER_DETECTED";
    public static final String EXTRA_CLASSIFICATIONS = "classifications";
    public static final String EXTRA_DANGER_TYPE = "danger_type";

    private YAMNetCustomDetector customDetector;
    private AudioClassifier classifier;
    private TensorAudio tensor;
    private AudioRecord record;
    private boolean hasVibratedRecently = false;
    private static final float probabilityThreshold = 0.3f;
    private BluetoothHelper bluetoothHelper;
    private Handler handler;
    private Runnable classificationRunnable;
    private boolean isRunning = false;
    private boolean isPaused = false; // ✅ ФЛАГ ПАУЗЫ

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        startForeground(1, buildNotification("Audio Service", "Listening for sounds..."));

        // ✅ ПОЛУЧАЕМ SINGLETON
        bluetoothHelper = BluetoothHelper.getInstance(this);

        try {
            classifier = AudioClassifier.createFromFile(this, "yamnet_classification.tflite");
            tensor = classifier.createInputTensorAudio();
        } catch (IOException e) {
            e.printStackTrace();
        }
        customDetector = new YAMNetCustomDetector(this);

        // ✅ ОТЛОЖЕННОЕ подключение Bluetooth ПОСЛЕ инициализации AudioRecord
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (!bluetoothHelper.isConnected() &&
                    bluetoothHelper.isBluetoothAvailable() &&
                    bluetoothHelper.isBluetoothEnabled()) {

                new Thread(() -> {
                    try {
                        Thread.sleep(500); // Дополнительная задержка
                        if (!bluetoothHelper.isConnected()) {
                            bluetoothHelper.connectToESP32();
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }).start();
            }
        }, 1000); // Подключаемся через 1 секунду после старта сервиса
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // ✅ ОБРАБОТКА ДЕЙСТВИЙ ПАУЗЫ/ВОЗОБНОВЛЕНИЯ
        if (intent != null) {
            String action = intent.getAction();

            if (ACTION_PAUSE.equals(action)) {
                pauseClassification();
                return START_STICKY;
            } else if (ACTION_RESUME.equals(action)) {
                resumeClassification();
                return START_STICKY;
            }
        }

        if (!isRunning) {
            startAudioClassification();
            isRunning = true;
        }
        return START_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ✅ МЕТОД ПАУЗЫ
    private void pauseClassification() {
        isPaused = true;

        if (handler != null && classificationRunnable != null) {
            handler.removeCallbacks(classificationRunnable);
        }

        if (record != null) {
            try {
                if (record.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                    record.stop();
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        // ✅ BLUETOOTH НЕ ТРОГАЕМ!
        updateNotification("Audio Service (Paused)", "Service paused");
    }

    // ✅ МЕТОД ВОЗОБНОВЛЕНИЯ
    private void resumeClassification() {
        isPaused = false;

        if (record != null) {
            try {
                if (record.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                    record.startRecording();
                }
            } catch (Exception e) {
                e.printStackTrace();
                // Если не удалось, пересоздаём запись
                if (classifier != null) {
                    try {
                        record.release();
                    } catch (Exception ex) {
                        ex.printStackTrace();
                    }
                    record = classifier.createAudioRecord();
                    record.startRecording();
                }
            }
        }

        if (handler != null && classificationRunnable != null) {
            handler.post(classificationRunnable);
        }

        updateNotification("Audio Service (Active)", "Listening for sounds...");

        // ✅ Проверяем Bluetooth после возобновления
        checkAndReconnectBluetooth();
    }

    // ✅ Проверка и переподключение Bluetooth
    private void checkAndReconnectBluetooth() {
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (!bluetoothHelper.isConnected() &&
                    bluetoothHelper.isBluetoothAvailable() &&
                    bluetoothHelper.isBluetoothEnabled()) {

                new Thread(() -> {
                    try {
                        bluetoothHelper.connectToESP32();
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }).start();
            }
        }, 500);
    }

    // ✅ ОБНОВЛЕНИЕ УВЕДОМЛЕНИЯ
    private void updateNotification(String title, String text) {
        Notification notification = buildNotification(title, text);

        NotificationManager notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (notificationManager != null) {
            notificationManager.notify(1, notification);
        }
    }

    private void startAudioClassification() {
        if (record != null) {
            try {
                record.stop();
                record.release();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        record = classifier.createAudioRecord();
        record.startRecording();

        if (handler == null) {
            handler = new Handler(Looper.getMainLooper());
        } else {
            handler.removeCallbacksAndMessages(null);
        }

        classificationRunnable = new Runnable() {
            @Override
            public void run() {
                // ✅ ПРОВЕРКА ПАУЗЫ
                if (isPaused) {
                    return; // Не выполняем классификацию если на паузе
                }

                try {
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

                    sendClassificationResults(finalOutput);

                    SharedPreferences prefs = getSharedPreferences("sound_prefs", MODE_PRIVATE);
                    boolean dangerousSoundDetected = false;
                    String detectedLabel = null;

                    for (Category category : finalOutput) {
                        String label = category.getLabel().toLowerCase();

                        if (label.contains("car horn") && prefs.getBoolean("car_horn", true)) {
                            dangerousSoundDetected = true;
                            detectedLabel = "car_horn";
                            break;
                        } else if (label.contains("siren") && prefs.getBoolean("siren", true)) {
                            dangerousSoundDetected = true;
                            detectedLabel = "siren";
                            break;
                        } else if (label.contains("bell") && prefs.getBoolean("bell", true)) {
                            dangerousSoundDetected = true;
                            detectedLabel = "doorbell";
                            break;
                        } else if (label.contains("crying") && prefs.getBoolean("crying", true)) {
                            dangerousSoundDetected = true;
                            detectedLabel = "crying";
                            break;
                        } else if (label.contains("glass") && prefs.getBoolean("glass", true)) {
                            dangerousSoundDetected = true;
                            detectedLabel = "glass";
                            break;
                        } else if (label.contains("microwave") && prefs.getBoolean("microwave", true)) {
                            dangerousSoundDetected = true;
                            detectedLabel = "microwave";
                            break;
                        } else if ((label.contains("dog") || label.contains("bark")) &&
                                prefs.getBoolean("dog_bark", false)) {
                            dangerousSoundDetected = true;
                            detectedLabel = "dog_bark";
                            break;
                        }
                        else if ((label.contains("alarm") || label.contains("smoke alarm") ||
                                label.contains("fire alarm")) && prefs.getBoolean("smoke_alarm", false)) {
                            dangerousSoundDetected = true;
                            detectedLabel = "smoke_alarm";
                            break;
                        }
                        else if ((label.contains("knock") || label.contains("knocking")) &&
                                prefs.getBoolean("door_knock", false)) {
                            dangerousSoundDetected = true;
                            detectedLabel = "door_knock";
                            break;
                        }
                        else if ((label.contains("water") || label.contains("faucet") ||
                                label.contains("tap")) && prefs.getBoolean("water_running", false)) {
                            dangerousSoundDetected = true;
                            detectedLabel = "water_running";
                            break;
                        }
                        else if ((label.contains("phone") || label.contains("telephone") ||
                                label.contains("ringtone")) && prefs.getBoolean("phone_ring", false)) {
                            dangerousSoundDetected = true;
                            detectedLabel = "phone_ring";
                            break;
                        }
                        else if ((label.contains("timer") || label.contains("beep") ||
                                label.contains("alarm clock")) && prefs.getBoolean("timer_beep", false)) {
                            dangerousSoundDetected = true;
                            detectedLabel = "timer_beep";
                            break;
                        }
                        else if ((label.contains("thunder") || label.contains("thunderstorm")) &&
                                prefs.getBoolean("thunder", false)) {
                            dangerousSoundDetected = true;
                            detectedLabel = "thunder";
                            break;
                        }
                        else if ((label.contains("whistle") || label.contains("whistling")) &&
                                prefs.getBoolean("whistle", false)) {
                            dangerousSoundDetected = true;
                            detectedLabel = "whistle";
                            break;
                        }
                        else if ((label.contains("scream") || label.contains("screaming") ||
                                label.contains("yell")) && prefs.getBoolean("scream", false)) {
                            dangerousSoundDetected = true;
                            detectedLabel = "scream";
                            break;
                        }
                        else if ((label.contains("applause") || label.contains("clapping")) &&
                                prefs.getBoolean("applause", false)) {
                            dangerousSoundDetected = true;
                            detectedLabel = "applause";
                            break;
                        }
                    }

                    if (!dangerousSoundDetected && customDetector != null) {
                        String customSound = customDetector.detectCustomSound(output);
                        if (customSound != null) {
                            dangerousSoundDetected = true;
                            detectedLabel = customSound;
                        }
                    }

                    if (dangerousSoundDetected && !hasVibratedRecently) {
                        if (bluetoothHelper != null) {
                            try {
                                if (bluetoothHelper.isConnected()) {
                                    bluetoothHelper.sendData(detectedLabel);
                                }
                            } catch (Exception e) {
                                e.printStackTrace();
                            }
                        }

                        sendDangerDetected(detectedLabel);

                        vibratePhone();
                        toggleFlashlight(true);
                        sendSoundNotification(detectedLabel);
                        new Handler().postDelayed(() -> toggleFlashlight(false), 1500);
                        hasVibratedRecently = true;
                        new Handler().postDelayed(() -> hasVibratedRecently = false, 5000);
                    }

                    if (isRunning && !isPaused) {
                        handler.postDelayed(this, 500);
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    if (isRunning && !isPaused) {
                        handler.postDelayed(this, 500);
                    }
                }
            }
        };
        handler.post(classificationRunnable);
    }

    private void sendClassificationResults(List<Category> results) {
        Intent intent = new Intent(ACTION_CLASSIFICATION_RESULT);

        StringBuilder resultsStr = new StringBuilder();
        for (Category category : results) {
            resultsStr.append(category.getLabel().toLowerCase())
                    .append(": ")
                    .append(category.getScore())
                    .append("\n");
        }

        intent.putExtra(EXTRA_CLASSIFICATIONS, resultsStr.toString());
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent);
    }

    private void sendDangerDetected(String dangerType) {
        Intent intent = new Intent(ACTION_DANGER_DETECTED);
        intent.putExtra(EXTRA_DANGER_TYPE, dangerType);
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent);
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

    private Notification buildNotification(String title, String text) {
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(text)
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
        isRunning = false;
        isPaused = false;

        if (handler != null && classificationRunnable != null) {
            handler.removeCallbacks(classificationRunnable);
        }

        if (record != null) {
            try {
                record.stop();
                record.release();
                record = null;
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        // ✅ BLUETOOTH НЕ ОТКЛЮЧАЕМ - Singleton сохраняет соединение

        if (classifier != null) {
            classifier = null;
        }
    }
}