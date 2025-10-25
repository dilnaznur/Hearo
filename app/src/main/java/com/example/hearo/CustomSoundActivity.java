package com.example.hearo;

import android.Manifest;
import android.content.pm.PackageManager;
import android.media.AudioRecord;
import android.os.Bundle;
import android.os.Handler;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import org.tensorflow.lite.support.audio.TensorAudio;
import org.tensorflow.lite.support.label.Category;
import org.tensorflow.lite.task.audio.classifier.AudioClassifier;
import org.tensorflow.lite.task.audio.classifier.Classifications;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class CustomSoundActivity extends AppCompatActivity {

    private Button recordButton;
    private Button saveButton;
    private EditText soundNameInput;
    private TextView statusText;
    private TextView detectedClassesText;
    private TextView sampleCountText;

    private AudioClassifier classifier;
    private TensorAudio tensor;
    private AudioRecord record;
    private YAMNetCustomDetector customDetector;

    private List<List<Classifications>> allSamples; // Все 3 образца
    private int currentSampleIndex = 0;
    private static final int REQUIRED_SAMPLES = 3;

    private boolean isRecording = false;
    private Handler handler;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_custom_sound);

        recordButton = findViewById(R.id.recordButton);
        saveButton = findViewById(R.id.saveButton);
        soundNameInput = findViewById(R.id.soundNameInput);
        statusText = findViewById(R.id.statusText);
        detectedClassesText = findViewById(R.id.detectedClassesText);
        sampleCountText = findViewById(R.id.sampleCountText);

        saveButton.setEnabled(false);
        handler = new Handler();
        allSamples = new ArrayList<>();

        // Инициализация YAMNet
        try {
            classifier = AudioClassifier.createFromFile(this, "yamnet_classification.tflite");
            tensor = classifier.createInputTensorAudio();
            customDetector = new YAMNetCustomDetector(this);
        } catch (IOException e) {
            e.printStackTrace();
            Toast.makeText(this, "Error loading model", Toast.LENGTH_SHORT).show();
            finish();
        }

        recordButton.setOnClickListener(v -> startRecording());
        saveButton.setOnClickListener(v -> saveCustomSound());

        updateUI();
    }

    private void updateUI() {
        int count = customDetector.getCustomSoundCount();
        if (count > 0) {
            statusText.setText("📂 Saved sounds: " + count);
        } else {
            statusText.setText("Ready to record first sample");
        }

        sampleCountText.setText(String.format("Samples recorded: %d/%d",
                currentSampleIndex, REQUIRED_SAMPLES));

        if (currentSampleIndex >= REQUIRED_SAMPLES) {
            recordButton.setText("✓ All Samples\nRecorded");
            recordButton.setEnabled(false);
            saveButton.setEnabled(true);
        } else {
            recordButton.setText(String.format("🎤 RECORD\nSample %d/%d",
                    currentSampleIndex + 1, REQUIRED_SAMPLES));
            recordButton.setEnabled(true);
            saveButton.setEnabled(false);
        }
    }

    private void startRecording() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.RECORD_AUDIO}, 100);
            return;
        }

        recordButton.setEnabled(false);
        statusText.setText(String.format("🔴 Recording sample %d/%d... (3 seconds)",
                currentSampleIndex + 1, REQUIRED_SAMPLES));
        detectedClassesText.setText("Analyzing...");

        List<Classifications> currentSample = new ArrayList<>();
        isRecording = true;

        // Запуск AudioRecord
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

        // Записываем 3 секунды (6 итераций по 0.5 сек)
        final int[] iterationCount = {0};
        Runnable recordRunnable = new Runnable() {
            @Override
            public void run() {
                if (isRecording && iterationCount[0] < 6) {
                    try {
                        tensor.load(record);
                        List<Classifications> output = classifier.classify(tensor);
                        currentSample.addAll(output);

                        iterationCount[0]++;
                        handler.postDelayed(this, 500);
                    } catch (Exception e) {
                        e.printStackTrace();
                        stopRecording(currentSample, false);
                    }
                } else {
                    stopRecording(currentSample, true);
                }
            }
        };
        handler.post(recordRunnable);
    }

    private void stopRecording(List<Classifications> sample, boolean success) {
        isRecording = false;

        if (record != null) {
            try {
                record.stop();
                record.release();
                record = null;
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        if (success && !sample.isEmpty()) {
            allSamples.add(sample);
            currentSampleIndex++;

            displayTopClasses(sample);

            if (currentSampleIndex >= REQUIRED_SAMPLES) {
                statusText.setText("✅ All samples recorded! Enter name and save.");
                Toast.makeText(this, "✓ All 3 samples recorded!", Toast.LENGTH_SHORT).show();
            } else {
                statusText.setText(String.format("✅ Sample %d recorded! Record next sample.",
                        currentSampleIndex));
                Toast.makeText(this,
                        String.format("✓ Sample %d done! Make the sound again for sample %d",
                                currentSampleIndex, currentSampleIndex + 1),
                        Toast.LENGTH_LONG).show();

                // Пауза 2 секунды перед следующей записью
                handler.postDelayed(() -> recordButton.setEnabled(true), 2000);
            }
        } else {
            statusText.setText("❌ Recording failed. Try again.");
            recordButton.setEnabled(true);
        }

        updateUI();
    }

    private void displayTopClasses(List<Classifications> classifications) {
        if (classifications.isEmpty()) {
            detectedClassesText.setText("No data recorded");
            return;
        }

        // Собираем все категории
        List<Category> allCategories = new ArrayList<>();
        for (Classifications c : classifications) {
            allCategories.addAll(c.getCategories());
        }

        // Группируем по имени и суммируем вероятности
        java.util.Map<String, Float> categoryScores = new java.util.HashMap<>();
        for (Category cat : allCategories) {
            String label = cat.getLabel();
            categoryScores.put(label,
                    categoryScores.getOrDefault(label, 0f) + cat.getScore());
        }

        // Сортируем
        List<java.util.Map.Entry<String, Float>> sortedCategories =
                new ArrayList<>(categoryScores.entrySet());
        sortedCategories.sort((e1, e2) -> Float.compare(e2.getValue(), e1.getValue()));

        // Показываем топ-5
        StringBuilder sb = new StringBuilder(String.format("Sample %d detected:\n",
                currentSampleIndex));
        for (int i = 0; i < Math.min(5, sortedCategories.size()); i++) {
            java.util.Map.Entry<String, Float> entry = sortedCategories.get(i);
            sb.append("• ").append(entry.getKey()).append("\n");
        }

        detectedClassesText.setText(sb.toString());
    }

    private void saveCustomSound() {
        String soundName = soundNameInput.getText().toString().trim();

        if (soundName.isEmpty()) {
            Toast.makeText(this, "Please enter a name", Toast.LENGTH_SHORT).show();
            return;
        }

        if (allSamples.size() < REQUIRED_SAMPLES) {
            Toast.makeText(this,
                    String.format("Need %d samples, only have %d", REQUIRED_SAMPLES, allSamples.size()),
                    Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            // Сохраняем все 3 образца
            customDetector.saveCustomSoundMultipleSamples(soundName, allSamples);

            Toast.makeText(this, "✅ Sound saved: " + soundName + " (3 samples)",
                    Toast.LENGTH_LONG).show();
            statusText.setText("✅ Saved! You can record another sound.");

            // Сброс
            soundNameInput.setText("");
            allSamples.clear();
            currentSampleIndex = 0;
            detectedClassesText.setText("");

            updateUI();

        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "❌ Error saving sound", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (handler != null) {
            handler.removeCallbacksAndMessages(null);
        }
        if (record != null) {
            try {
                record.stop();
                record.release();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
}