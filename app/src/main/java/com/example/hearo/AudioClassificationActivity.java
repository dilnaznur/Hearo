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
                        // Предупреждение активно - пропускаем обновление текста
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
        // Отписываемся от получения данных когда Activity не видна
        if (classificationReceiver != null) {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(classificationReceiver);
        }
    }

    @Override
    public void onStartRecording(View view) {
        super.onStartRecording(view);

        warningImageView = findViewById(R.id.warningImageView);

        // Запускаем ТОЛЬКО Service, вся классификация будет там
        // Activity только получает и показывает результаты
        if (!foregroundServiceRunning()) {
            startForegroundService();
        }
    }

    // Обработка обнаруженного опасного звука
    private void handleDangerDetected(String detectedDangerType) {
        if (!detectedDangerType.equals(currentDangerType)) {
            hideWarningImage();

            if (imageHideTimer != null) {
                imageHideTimer.cancel();
            }

            // Красиво форматируем название звука
            String displayName = formatDangerName(detectedDangerType);
            outputTextView.setText(displayName);
            outputTextView.setTextSize(28);
            outputTextView.setTextColor(getResources().getColor(android.R.color.holo_red_dark));

            showWarningImage(detectedDangerType);
            currentDangerType = detectedDangerType;

            // Скрываем картинку через 20 секунд
            imageHideTimer = new Timer();
            imageHideTimer.schedule(new TimerTask() {
                @Override
                public void run() {
                    runOnUiThread(() -> {
                        hideWarningImage();
                        currentDangerType = "";
                        // Возвращаем обычный размер текста
                        outputTextView.setTextSize(16);
                        outputTextView.setTextColor(getResources().getColor(android.R.color.black));
                    });
                }
            }, 20000);
        }
    }

    // ДОБАВЬТЕ этот новый метод:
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
                return "ALARM";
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
                // Кастомный звук - красиво форматируем
                return "🎵 " + type.toUpperCase().replace("_", " ");
        }
    }

    // Показываем картинку в зависимости от типа опасного звука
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
                // Для кастомных звуков
                warningImageView.setImageResource(R.drawable.ic_notification);
                break;
        }
        warningImageView.setVisibility(View.VISIBLE);
    }

    // Скрываем картинку предупреждения
    private void hideWarningImage() {
        if (warningImageView != null) {
            warningImageView.setVisibility(View.GONE);
        }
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

    @Override
    public void onStopRecording(View view) {
        super.onStopRecording(view);
        stopForegroundAudioService();

        // Очищаем экран
        if (outputTextView != null) {
            outputTextView.setText("");
        }
        hideWarningImage();
        currentDangerType = "";
    }

    // Запуск Foreground Service
    private void startForegroundService() {
        Intent serviceIntent = new Intent(this, MyForegroundService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }
    }

    // Остановка Foreground Service
    public void stopForegroundAudioService() {
        Intent stopIntent = new Intent(this, MyForegroundService.class);
        stopService(stopIntent);
    }

    // Проверка, запущен ли Service
    public boolean foregroundServiceRunning() {
        ActivityManager activityManager = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        for (ActivityManager.RunningServiceInfo service : activityManager.getRunningServices(Integer.MAX_VALUE)) {
            if (MyForegroundService.class.getName().equals(service.service.getClassName())) {
                return true;
            }
        }
        return false;
    }
}