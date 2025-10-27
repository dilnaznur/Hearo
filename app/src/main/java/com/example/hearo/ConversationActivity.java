package com.example.hearo;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.speech.RecognizerIntent;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

public class ConversationActivity extends AppCompatActivity {
    TextView textView;
    EditText editText;
    Button sendButton;
    Button button;
    TextView statusTextView;

    private BluetoothHelper bluetoothHelper;
    private boolean wasServiceRunning = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_speech_to_text);

        textView = findViewById(R.id.textView);
        button = findViewById(R.id.button);
        editText = findViewById(R.id.editText);
        sendButton = findViewById(R.id.sendButton);
        statusTextView = findViewById(R.id.statusTextView);

        sendButton.setOnClickListener(v -> sendTextMessage());
        button.setOnClickListener(v -> speak());

        bluetoothHelper = BluetoothHelper.getInstance(this);
        connectToESP32();
        updateStatusText();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatusText();
    }

    private void updateStatusText() {
        wasServiceRunning = isServiceRunning();

        if (statusTextView != null) {
            if (wasServiceRunning) {
                statusTextView.setText("⚠️ Sound detection is active");
                statusTextView.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
            } else {
                statusTextView.setText("✓ Ready for Speech-to-Text");
                statusTextView.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
            }
        }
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

    public void speak() {
        // ✅ ПАУЗА вместо остановки
        if (isServiceRunning()) {
            pauseAudioService();
            wasServiceRunning = true;
            Toast.makeText(this, "⏸ Pausing sound detection...", Toast.LENGTH_SHORT).show();

            // Даём время на паузу
            new Handler().postDelayed(() -> {
                startSpeechRecognition();
            }, 300);
        } else {
            startSpeechRecognition();
        }
    }

    private void startSpeechRecognition() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Start Speaking");
        startActivityForResult(intent, 100);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == 100 && resultCode == RESULT_OK) {
            String spokenText = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).get(0);
            textView.setText(spokenText);

            if (bluetoothHelper != null && bluetoothHelper.isConnected()) {
                bluetoothHelper.sendData("TEXT:" + spokenText);
                Toast.makeText(this, "✓ Sent to ESP32", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "✗ Not connected to ESP32", Toast.LENGTH_SHORT).show();
            }
        }

        // ✅ Возобновляем сервис автоматически
        if (wasServiceRunning) {
            new Handler().postDelayed(() -> {
                resumeAudioService();
                Toast.makeText(this, "▶ Sound detection resumed", Toast.LENGTH_SHORT).show();
            }, 500);
            wasServiceRunning = false;
        }
    }

    private void sendTextMessage() {
        String message = editText.getText().toString();
        if (!message.isEmpty()) {
            textView.setText(message);
            editText.setText("");

            if (bluetoothHelper != null && bluetoothHelper.isConnected()) {
                bluetoothHelper.sendData("TEXT:" + message);
                Toast.makeText(this, "✓ Sent to ESP32", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "✗ Not connected to ESP32", Toast.LENGTH_SHORT).show();
            }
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
        // Bluetooth НЕ отключаем - Singleton живёт дальше
    }
}