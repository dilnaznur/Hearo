package com.example.hearo;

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

public class AudioHelperActivity extends AppCompatActivity {
    public final static int REQUEST_RECORD_AUDIO = 2033;
    public final static int REQUEST_BLUETOOTH_PERMISSIONS = 2034;

    protected TextView outputTextView;
    protected Button startRecordingButton;
    protected Button stopRecordingButton;
    protected BluetoothHelper bluetoothHelper;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_audio_helper);

        outputTextView = findViewById(R.id.textViewOutput);
        startRecordingButton = findViewById(R.id.buttonStartRecording);
        stopRecordingButton = findViewById(R.id.buttonStopRecording);

        stopRecordingButton.setEnabled(false);

        // Инициализация Bluetooth Helper
        bluetoothHelper = new BluetoothHelper(this);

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
        startRecordingButton.setEnabled(false);
        stopRecordingButton.setEnabled(true);

        // ПОПЫТКА подключения к ESP32 (не критично если не получится)
        if (bluetoothHelper != null && bluetoothHelper.isBluetoothAvailable() && bluetoothHelper.isBluetoothEnabled()) {
            new Thread(() -> {
                try {
                    boolean connected = bluetoothHelper.connectToESP32();
                    runOnUiThread(() -> {
                        if (connected) {

                        } else {

                        }
                    });
                } catch (Exception e) {
                    e.printStackTrace();
                    runOnUiThread(() -> {

                    });
                }
            }).start();
        } else {

        }

        // Приложение продолжает работать в любом случае!
    }

    public void onStopRecording(View view) {
        startRecordingButton.setEnabled(true);
        stopRecordingButton.setEnabled(false);

        // Отключение от ESP32 (если был подключен)
        if (bluetoothHelper != null) {
            try {
                bluetoothHelper.disconnect();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bluetoothHelper != null) {
            try {
                bluetoothHelper.disconnect();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
}