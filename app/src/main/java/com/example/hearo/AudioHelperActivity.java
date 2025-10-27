package com.example.hearo;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import android.Manifest;
import androidx.core.app.ActivityCompat;
import org.jetbrains.annotations.Nullable;
import android.content.Intent;

public class AudioHelperActivity extends AppCompatActivity {
    public final static int REQUEST_RECORD_AUDIO = 2033;
    public final static int REQUEST_BLUETOOTH_PERMISSIONS = 2034;

    protected TextView outputTextView;
    protected Button startRecordingButton;
    protected Button stopRecordingButton;
    protected BluetoothHelper bluetoothHelper;
    private boolean wasServiceRunning = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_audio_helper);

        outputTextView = findViewById(R.id.textViewOutput);
        startRecordingButton = findViewById(R.id.buttonStartRecording);
        stopRecordingButton = findViewById(R.id.buttonStopRecording);

        stopRecordingButton.setEnabled(false);

        // Инициализация Bluetooth Helper
        bluetoothHelper = BluetoothHelper.getInstance(this);

        // Проверка разрешения на запись аудио
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_RECORD_AUDIO);
        }

        // Проверка Bluetooth разрешений для Android 12+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!bluetoothHelper.hasBluetoothPermissions()) {
                requestBluetoothPermissions();
            }
        }
        connectToESP32();
    }

    private void connectToESP32() {
        if (!bluetoothHelper.isBluetoothAvailable()) {
            Toast.makeText(this, "Bluetooth not available", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!bluetoothHelper.isBluetoothEnabled()) {
            Toast.makeText(this, "Please enable Bluetooth", Toast.LENGTH_SHORT).show();
            return;
        }

        new Thread(() -> {
            boolean connected = bluetoothHelper.connectToESP32();
            runOnUiThread(() -> {
                if (connected) {
                    Toast.makeText(this, "✓ Connected to ESP32", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, "✗ ESP32 not connected", Toast.LENGTH_SHORT).show();
                }
            });
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        checkBluetoothStatus();
    }

    private void checkBluetoothStatus() {
        if (bluetoothHelper.isConnected()) {
            outputTextView.setText("✓ Bluetooth connected to ESP32\nReady to record");
        } else {
            outputTextView.setText("⚠️ Bluetooth not connected\nWill work without ESP32");
        }
    }

    private void requestBluetoothPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ActivityCompat.requestPermissions(this,
                    new String[]{
                            Manifest.permission.BLUETOOTH_CONNECT,
                            Manifest.permission.BLUETOOTH_SCAN
                    },
                    REQUEST_BLUETOOTH_PERMISSIONS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == REQUEST_BLUETOOTH_PERMISSIONS) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Bluetooth permissions granted", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Bluetooth not available - app will work without ESP32", Toast.LENGTH_SHORT).show();
            }
        }
    }

    public void onStartRecording(View view) {
        // ✅ ПАУЗА вместо остановки
        if (isServiceRunning()) {
            pauseAudioService();
            wasServiceRunning = true;
            Toast.makeText(this, "⏸ Pausing sound detection...", Toast.LENGTH_SHORT).show();

            // Даём время на паузу (уменьшено до 300 мс)
            new android.os.Handler().postDelayed(() -> {
                continueStartRecording();
            }, 300);
        } else {
            continueStartRecording();
        }
    }

    private void continueStartRecording() {
        startRecordingButton.setEnabled(false);
        stopRecordingButton.setEnabled(true);

        // ✅ Bluetooth уже подключен через Singleton!
        if (bluetoothHelper.isConnected()) {
            Toast.makeText(this, "✓ ESP32 connected", Toast.LENGTH_SHORT).show();
            outputTextView.setText("✓ Recording started\nBluetooth: Connected");
        } else {
            // Попытка подключения если не подключены
            if (bluetoothHelper.isBluetoothAvailable() && bluetoothHelper.isBluetoothEnabled()) {
                outputTextView.setText("Connecting to ESP32...");
                new Thread(() -> {
                    boolean connected = bluetoothHelper.connectToESP32();
                    runOnUiThread(() -> {
                        if (connected) {
                            Toast.makeText(this, "✓ Connected to ESP32", Toast.LENGTH_SHORT).show();
                            outputTextView.setText("✓ Recording started\nBluetooth: Connected");
                        } else {
                            Toast.makeText(this, "Working without ESP32", Toast.LENGTH_SHORT).show();
                            outputTextView.setText("✓ Recording started\nBluetooth: Not connected");
                        }
                    });
                }).start();
            } else {
                Toast.makeText(this, "Working without ESP32", Toast.LENGTH_SHORT).show();
                outputTextView.setText("✓ Recording started\nBluetooth: Not available");
            }
        }

        // TODO: Здесь ваш код для записи аудио
    }

    public void onStopRecording(View view) {
        startRecordingButton.setEnabled(true);
        stopRecordingButton.setEnabled(false);

        // TODO: Остановка записи

        outputTextView.setText("Recording stopped");

        // ✅ Возобновляем сервис автоматически
        if (wasServiceRunning) {
            new android.os.Handler().postDelayed(() -> {
                resumeAudioService();
                Toast.makeText(this, "▶ Sound detection resumed", Toast.LENGTH_SHORT).show();
            }, 300);
            wasServiceRunning = false;
        }
    }

    private boolean isServiceRunning() {
        ActivityManager activityManager = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (activityManager != null) {
            for (ActivityManager.RunningServiceInfo service :
                    activityManager.getRunningServices(Integer.MAX_VALUE)) {
                if (MyForegroundService.class.getName().equals(service.service.getClassName())) {
                    return true;
                }
            }
        }
        return false;
    }

    private void pauseAudioService() {
        Intent pauseIntent = new Intent(this, MyForegroundService.class);
        pauseIntent.setAction(MyForegroundService.ACTION_PAUSE);
        startService(pauseIntent);
    }

    private void resumeAudioService() {
        Intent resumeIntent = new Intent(this, MyForegroundService.class);
        resumeIntent.setAction(MyForegroundService.ACTION_RESUME);
        startService(resumeIntent);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Bluetooth НЕ отключаем - Singleton сохраняет соединение
    }
}