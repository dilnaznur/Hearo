package com.example.hearo;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import android.content.Intent;
import android.os.Bundle;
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
    private BluetoothHelper bluetoothHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_speech_to_text);

        textView = findViewById(R.id.textView);
        button = findViewById(R.id.button);
        editText = findViewById(R.id.editText);
        sendButton = findViewById(R.id.sendButton);
        sendButton.setOnClickListener(v -> sendTextMessage());
        button.setOnClickListener(v -> speak());

        bluetoothHelper = new BluetoothHelper(this);

        // ДОБАВИТЬ: Автоматическое подключение к ESP32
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

        // Подключение в фоновом потоке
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

            // Отправка на ESP32
            if (bluetoothHelper != null && bluetoothHelper.isConnected()) {
                bluetoothHelper.sendData("TEXT:" + spokenText);
                Toast.makeText(this, "✓ Sent to ESP32", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "✗ Not connected to ESP32", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void sendTextMessage() {
        String message = editText.getText().toString();
        if (!message.isEmpty()) {
            textView.setText(message);
            editText.setText("");

            // ДОБАВИТЬ: Отправка на ESP32
            if (bluetoothHelper != null && bluetoothHelper.isConnected()) {
                bluetoothHelper.sendData("TEXT:" + message);
                Toast.makeText(this, "✓ Sent to ESP32", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "✗ Not connected to ESP32", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bluetoothHelper != null) {
            bluetoothHelper.disconnect();
        }
    }
}