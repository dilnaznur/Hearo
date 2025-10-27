package com.example.hearo;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import org.jetbrains.annotations.Nullable;
import java.util.Timer;
import java.util.TimerTask;

public class AudioClassificationActivity extends AudioHelperActivity {

    private String currentDangerType = "";
    private Timer imageHideTimer;
    private ImageView warningImageView;
    private BroadcastReceiver classificationReceiver;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Layout уже установлен в AudioHelperActivity
    }

    @Override
    protected void onResume() {
        super.onResume();

        // Регистрация BroadcastReceiver для получения данных от Service
        classificationReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (MyForegroundService.ACTION_CLASSIFICATION_RESULT.equals(intent.getAction())) {
                    // Получаем результаты классификации
                    String classifications = intent.getStringExtra(MyForegroundService.EXTRA_CLASSIFICATIONS);

                    // НЕ ПЕРЕЗАПИСЫВАЕМ если показывается предупреждение
                    if (warningImageView != null && warningImageView.getVisibility() == View.VISIBLE) {
                        return;
                    }

                    if (classifications != null && !classifications.isEmpty()) {
                        outputTextView.setText(classifications);
                    } else {
                        outputTextView.setText(" ");
                    }
                }
                else if (MyForegroundService.ACTION_DANGER_DETECTED.equals(intent.getAction())) {
                    // Получаем информацию об опасном звуке
                    String dangerType = intent.getStringExtra(MyForegroundService.EXTRA_DANGER_TYPE);
                    if (dangerType != null) {
                        handleDangerDetected(dangerType);
                    }
                }
            }
        };

        IntentFilter filter = new IntentFilter();
        filter.addAction(MyForegroundService.ACTION_CLASSIFICATION_RESULT);
        filter.addAction(MyForegroundService.ACTION_DANGER_DETECTED);
        LocalBroadcastManager.getInstance(this).registerReceiver(classificationReceiver, filter);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (classificationReceiver != null) {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(classificationReceiver);
        }
    }

    @Override
    public void onStartRecording(View view) {
        // ✅ НЕ ВЫЗЫВАЕМ super.onStartRecording() - это для AudioHelperActivity!
        // AudioClassificationActivity работает только с сервисом

        startRecordingButton.setEnabled(false);
        stopRecordingButton.setEnabled(true);

        warningImageView = findViewById(R.id.warningImageView);

        // Проверяем Bluetooth статус
        if (bluetoothHelper.isConnected()) {
            Toast.makeText(this, "✓ ESP32 connected", Toast.LENGTH_SHORT).show();
        } else {
            // Пробуем подключиться
            if (bluetoothHelper.isBluetoothAvailable() && bluetoothHelper.isBluetoothEnabled()) {
                new Thread(() -> {
                    boolean connected = bluetoothHelper.connectToESP32();
                    runOnUiThread(() -> {
                        if (connected) {
                            Toast.makeText(this, "✓ Connected to ESP32", Toast.LENGTH_SHORT).show();
                        }
                    });
                }).start();
            }
        }

        // Запускаем сервис если не запущен
        if (!foregroundServiceRunning()) {
            startForegroundService();
            outputTextView.setText("Starting sound detection...");
        } else {
            // Сервис уже работает - просто возобновляем если был на паузе
            resumeAudioService();
            outputTextView.setText("Sound detection active");
        }
    }

    @Override
    public void onStopRecording(View view) {
        // ✅ НЕ ВЫЗЫВАЕМ super.onStopRecording()

        startRecordingButton.setEnabled(true);
        stopRecordingButton.setEnabled(false);

        stopForegroundAudioService();

        // Очищаем экран
        if (outputTextView != null) {
            outputTextView.setText("Sound detection stopped");
        }
        hideWarningImage();
        currentDangerType = "";
    }

    // Обработка обнаруженного опасного звука
    private void handleDangerDetected(String detectedDangerType) {
        if (!detectedDangerType.equals(currentDangerType)) {
            hideWarningImage();

            if (imageHideTimer != null) {
                imageHideTimer.cancel();
            }

            String displayName = formatDangerName(detectedDangerType);
            outputTextView.setText(displayName);
            outputTextView.setTextSize(28);
            outputTextView.setTextColor(getResources().getColor(android.R.color.holo_red_dark));

            showWarningImage(detectedDangerType);
            currentDangerType = detectedDangerType;

            imageHideTimer = new Timer();
            imageHideTimer.schedule(new TimerTask() {
                @Override
                public void run() {
                    runOnUiThread(() -> {
                        hideWarningImage();
                        currentDangerType = "";
                        outputTextView.setTextSize(16);
                        outputTextView.setTextColor(getResources().getColor(android.R.color.black));
                    });
                }
            }, 20000);
        }
    }

    private String formatDangerName(String type) {
        switch (type) {
            case "car_horn":
                return "🚗 CAR HORN";
            case "siren":
                return "🚨 SIREN";
            case "microwave":
                return "📟 MICROWAVE";
            case "crying":
                return "👶 CRYING";
            case "glass":
                return "🔨 GLASS BREAKING";
            case "doorbell":
                return "🔔 DOORBELL";
            case "dog_bark":
                return "🐕 DOG BARK";
            case "smoke_alarm":
                return "🚨 SMOKE ALARM";
            case "door_knock":
                return "🚪 DOOR KNOCK";
            case "water_running":
                return "💧 WATER RUNNING";
            case "phone_ring":
                return "📞 PHONE RING";
            case "timer_beep":
                return "⏰ TIMER BEEP";
            case "thunder":
                return "⚡ THUNDER";
            case "whistle":
                return "🎵 WHISTLE";
            case "scream":
                return "😱 SCREAM";
            case "applause":
                return "👏 APPLAUSE";
            default:
                return "🎵 " + type.toUpperCase().replace("_", " ");
        }
    }

    private void showWarningImage(String type) {
        if (warningImageView == null) return;

        switch (type) {
            case "car_horn":
                warningImageView.setImageResource(R.drawable.car);
                break;
            case "siren":
                warningImageView.setImageResource(R.drawable.siren);
                break;
            case "microwave":
                warningImageView.setImageResource(R.drawable.microwave);
                break;
            case "crying":
                warningImageView.setImageResource(R.drawable.crying);
                break;
            case "glass":
                warningImageView.setImageResource(R.drawable.glass);
                break;
            case "doorbell":
                warningImageView.setImageResource(R.drawable.bell);
                break;
            case "dog_bark":
                warningImageView.setImageResource(R.drawable.dog);
                break;
            case "smoke_alarm":
                warningImageView.setImageResource(R.drawable.alarm);
                break;
            case "door_knock":
                warningImageView.setImageResource(R.drawable.door);
                break;
            case "water_running":
                warningImageView.setImageResource(R.drawable.water);
                break;
            case "phone_ring":
                warningImageView.setImageResource(R.drawable.phone);
                break;
            case "timer_beep":
                warningImageView.setImageResource(R.drawable.timer);
                break;
            case "thunder":
                warningImageView.setImageResource(R.drawable.thunder);
                break;
            case "whistle":
                warningImageView.setImageResource(R.drawable.whistle);
                break;
            case "scream":
                warningImageView.setImageResource(R.drawable.scream);
                break;
            case "applause":
                warningImageView.setImageResource(R.drawable.appl);
                break;
            default:
                warningImageView.setImageResource(R.drawable.ic_notification);
                break;
        }
        warningImageView.setVisibility(View.VISIBLE);
    }

    private void hideWarningImage() {
        if (warningImageView != null) {
            warningImageView.setVisibility(View.GONE);
        }
    }

    private void startForegroundService() {
        Intent serviceIntent = new Intent(this, MyForegroundService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }
    }

    private void resumeAudioService() {
        Intent resumeIntent = new Intent(this, MyForegroundService.class);
        resumeIntent.setAction(MyForegroundService.ACTION_RESUME);
        startService(resumeIntent);
    }

    public void stopForegroundAudioService() {
        Intent stopIntent = new Intent(this, MyForegroundService.class);
        stopService(stopIntent);
    }

    public boolean foregroundServiceRunning() {
        ActivityManager activityManager = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        for (ActivityManager.RunningServiceInfo service : activityManager.getRunningServices(Integer.MAX_VALUE)) {
            if (MyForegroundService.class.getName().equals(service.service.getClassName())) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (imageHideTimer != null) {
            imageHideTimer.cancel();
            imageHideTimer.purge();
            imageHideTimer = null;
        }
    }
}