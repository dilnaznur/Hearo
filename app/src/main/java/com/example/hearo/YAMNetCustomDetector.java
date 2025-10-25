package com.example.hearo;

import android.content.Context;
import android.content.SharedPreferences;
import org.tensorflow.lite.task.audio.classifier.AudioClassifier;
import org.tensorflow.lite.support.audio.TensorAudio;
import org.tensorflow.lite.support.label.Category;
import org.tensorflow.lite.task.audio.classifier.Classifications;
import java.util.*;

/**
 * УЛУЧШЕННАЯ ВЕРСИЯ: Использует признаки из YAMNet вместо сырого аудио
 * Более устойчиво к вариациям громкости, шума и расстояния
 */
public class YAMNetCustomDetector {

    private Context context;
    private Map<String, float[]> customSoundFingerprints; // Отпечатки звуков
    private static final float SIMILARITY_THRESHOLD = 0.70f; // ✅ Снижен до 0.70
    private static final float MIN_CONFIDENCE = 0.12f; // ✅ Снижен до 0.12
    private static final float MIN_ENERGY = 0.04f; // ✅ Снижен до 0.04
    private static final int CONSISTENCY_REQUIRED = 2; // ✅ Требуем 2 подряд (вместо 3)

    // ✅ Для отслеживания стабильности детекции
    private Map<String, Integer> detectionCounter = new HashMap<>();
    private String lastDetectedSound = null;

    public YAMNetCustomDetector(Context context) {
        this.context = context;
        this.customSoundFingerprints = new HashMap<>();
        loadCustomSounds();
    }

    /**
     * Сохранение нового звука (один образец)
     * @param soundName - название звука
     * @param classifications - результат YAMNet классификации
     */
    public void saveCustomSound(String soundName, List<Classifications> classifications) {
        float[] fingerprint = extractFingerprint(classifications);
        saveFingerprint(soundName, fingerprint);
    }

    /**
     * Сохранение звука с несколькими образцами (УЛУЧШЕННАЯ ВЕРСИЯ)
     * @param soundName - название звука
     * @param samples - список образцов (по 3 секунды каждый)
     */
    public void saveCustomSoundMultipleSamples(String soundName, List<List<Classifications>> samples) {
        if (samples.isEmpty()) {
            return;
        }

        // Извлекаем отпечатки для каждого образца
        List<float[]> fingerprints = new ArrayList<>();
        for (List<Classifications> sample : samples) {
            fingerprints.add(extractFingerprint(sample));
        }

        // Вычисляем средний отпечаток (усредняем признаки)
        float[] averageFingerprint = averageFingerprints(fingerprints);

        // Сохраняем
        saveFingerprint(soundName, averageFingerprint);
    }

    /**
     * Усреднение нескольких отпечатков для более стабильного шаблона
     */
    private float[] averageFingerprints(List<float[]> fingerprints) {
        if (fingerprints.isEmpty()) {
            return new float[0];
        }

        int maxLength = 0;
        for (float[] fp : fingerprints) {
            maxLength = Math.max(maxLength, fp.length);
        }

        float[] average = new float[maxLength];
        int[] counts = new int[maxLength];

        for (float[] fp : fingerprints) {
            for (int i = 0; i < fp.length; i++) {
                average[i] += fp[i];
                counts[i]++;
            }
        }

        for (int i = 0; i < maxLength; i++) {
            if (counts[i] > 0) {
                average[i] /= counts[i];
            }
        }

        return average;
    }

    /**
     * Сохранение отпечатка в SharedPreferences
     */
    private void saveFingerprint(String soundName, float[] fingerprint) {
        customSoundFingerprints.put(soundName, fingerprint);

        SharedPreferences prefs = context.getSharedPreferences("custom_sounds", Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();

        // Конвертируем float[] в строку
        StringBuilder sb = new StringBuilder();
        for (float v : fingerprint) {
            sb.append(v).append(",");
        }
        editor.putString("fingerprint_" + soundName, sb.toString());

        // ✅ ИСПРАВЛЕНИЕ: Создаём новый HashSet
        Set<String> soundNames = prefs.getStringSet("sound_names", new HashSet<>());
        Set<String> newSoundNames = new HashSet<>(soundNames); // Создаём копию!
        newSoundNames.add(soundName);
        editor.putStringSet("sound_names", newSoundNames);
        editor.apply();

        // Включаем детекцию
        SharedPreferences soundPrefs = context.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE);
        soundPrefs.edit().putBoolean("custom_" + soundName, true).apply();
    }


    /**
     * Загрузка сохранённых звуков
     */
    private void loadCustomSounds() {
        SharedPreferences prefs = context.getSharedPreferences("custom_sounds", Context.MODE_PRIVATE);
        Set<String> soundNames = prefs.getStringSet("sound_names", new HashSet<>());

        for (String soundName : soundNames) {
            String fingerprintStr = prefs.getString("fingerprint_" + soundName, null);
            if (fingerprintStr != null && !fingerprintStr.isEmpty()) {
                try {
                    String[] parts = fingerprintStr.split(",");
                    float[] fingerprint = new float[parts.length];
                    for (int i = 0; i < parts.length; i++) {
                        if (!parts[i].isEmpty()) { // ✅ Проверка на пустоту
                            fingerprint[i] = Float.parseFloat(parts[i]);
                        }
                    }
                    customSoundFingerprints.put(soundName, fingerprint);
                } catch (NumberFormatException e) {
                    e.printStackTrace();
                    // Пропускаем поврежденные данные
                }
            }
        }
    }

    /**
     * Извлечение "отпечатка" звука из YAMNet результатов
     * Берём топ-20 классов и их вероятности как вектор признаков
     */
    private float[] extractFingerprint(List<Classifications> classifications) {
        // Собираем все категории
        List<Category> allCategories = new ArrayList<>();
        for (Classifications c : classifications) {
            allCategories.addAll(c.getCategories());
        }

        // Сортируем по вероятности
        allCategories.sort((c1, c2) -> Float.compare(c2.getScore(), c1.getScore()));

        // Берём топ-20 (или сколько есть)
        int fingerprintSize = Math.min(20, allCategories.size());
        float[] fingerprint = new float[fingerprintSize * 2]; // label_id + score

        for (int i = 0; i < fingerprintSize; i++) {
            Category cat = allCategories.get(i);
            fingerprint[i * 2] = cat.getIndex(); // ID класса
            fingerprint[i * 2 + 1] = cat.getScore(); // Вероятность
        }

        return fingerprint;
    }

    /**
     * ✅ Проверка, является ли звук тишиной/шумом
     */
    private boolean isSilenceOrNoise(List<Classifications> classifications) {
        float maxConfidence = 0;

        for (Classifications c : classifications) {
            List<Category> categories = c.getCategories();
            for (int i = 0; i < Math.min(3, categories.size()); i++) {
                maxConfidence = Math.max(maxConfidence, categories.get(i).getScore());
            }
        }

        return maxConfidence < MIN_CONFIDENCE;
    }

    /**
     * ✅ Вычисление энергии сигнала из fingerprint
     */
    private float calculateSignalEnergy(float[] fingerprint) {
        float energy = 0;
        // Берём только scores (каждый второй элемент)
        for (int i = 1; i < fingerprint.length; i += 2) {
            energy += fingerprint[i];
        }
        return energy / (fingerprint.length / 2.0f);
    }

    /**
     * ✅ Проверка на явный импульсный шум (только явные шумы)
     */
    private boolean isImpulseNoise(List<Classifications> classifications) {
        // Только самые явные шумовые категории с высокой уверенностью
        Set<String> obviousNoise = new HashSet<>(Arrays.asList(
                "Silence", "White noise", "Pink noise", "Static"
        ));

        for (Classifications c : classifications) {
            for (Category cat : c.getCategories()) {
                // Только если уверенность ОЧЕНЬ высокая (>50%)
                if (cat.getScore() > 0.5f && obviousNoise.contains(cat.getLabel())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Определение кастомного звука с ПРОВЕРКОЙ СТАБИЛЬНОСТИ
     * @param classifications - текущие результаты YAMNet
     * @return название звука или null
     */
    public String detectCustomSound(List<Classifications> classifications) {
        if (customSoundFingerprints.isEmpty()) {
            return null;
        }

        // ✅ ФИЛЬТР 1: Проверка на тишину (мягкий порог)
        if (isSilenceOrNoise(classifications)) {
            resetDetectionCounters();
            return null;
        }

        // ✅ ФИЛЬТР 2: Проверка на явный импульсный шум
        if (isImpulseNoise(classifications)) {
            resetDetectionCounters();
            return null;
        }

        SharedPreferences prefs = context.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE);
        float[] currentFingerprint = extractFingerprint(classifications);

        // ✅ ФИЛЬТР 3: Проверка энергии сигнала (мягкий порог)
        float signalEnergy = calculateSignalEnergy(currentFingerprint);
        if (signalEnergy < MIN_ENERGY) {
            resetDetectionCounters();
            return null;
        }

        String bestMatch = null;
        float bestSimilarity = 0;
        float secondBestSimilarity = 0;

        for (Map.Entry<String, float[]> entry : customSoundFingerprints.entrySet()) {
            String soundName = entry.getKey();

            if (!prefs.getBoolean("custom_" + soundName, true)) {
                continue;
            }

            float[] savedFingerprint = entry.getValue();
            float similarity = calculateCosineSimilarity(currentFingerprint, savedFingerprint);

            if (similarity > bestSimilarity) {
                secondBestSimilarity = bestSimilarity;
                bestSimilarity = similarity;
                bestMatch = soundName;
            } else if (similarity > secondBestSimilarity) {
                secondBestSimilarity = similarity;
            }
        }

        // ✅ ФИЛЬТР 4: Адаптивный порог (мягче)
        float dynamicThreshold = SIMILARITY_THRESHOLD;

        // Только если кандидаты ОЧЕНЬ близки - повышаем порог
        if (bestSimilarity - secondBestSimilarity < 0.10f) {
            dynamicThreshold = 0.78f;
        }

        // ✅ ФИЛЬТР 5: Минимальный абсолютный порог (снижен)
        if (bestSimilarity < 0.65f) {
            resetDetectionCounters();
            return null;
        }

        // ✅ ФИЛЬТР 6: Проверка стабильности (2 раза подряд)
        if (bestSimilarity > dynamicThreshold && bestMatch != null) {
            // Увеличиваем счетчик для этого звука
            int count = detectionCounter.getOrDefault(bestMatch, 0) + 1;
            detectionCounter.put(bestMatch, count);

            // Сбрасываем счетчики других звуков
            for (String key : new ArrayList<>(detectionCounter.keySet())) {
                if (!key.equals(bestMatch)) {
                    detectionCounter.put(key, 0);
                }
            }

            lastDetectedSound = bestMatch;

            // Возвращаем результат если звук детектился 2 раза подряд
            if (count >= CONSISTENCY_REQUIRED) {
                return bestMatch;
            }
        } else {
            resetDetectionCounters();
        }

        return null;
    }

    /**
     * ✅ Сброс счетчиков детекции
     */
    private void resetDetectionCounters() {
        detectionCounter.clear();
        lastDetectedSound = null;
    }

    /**
     * Косинусное сходство между двумя векторами
     * Более устойчиво к вариациям чем простое сравнение
     */
    private float calculateCosineSimilarity(float[] vec1, float[] vec2) {
        int minLength = Math.min(vec1.length, vec2.length);

        double dotProduct = 0;
        double norm1 = 0;
        double norm2 = 0;

        for (int i = 0; i < minLength; i++) {
            dotProduct += vec1[i] * vec2[i];
            norm1 += vec1[i] * vec1[i];
            norm2 += vec2[i] * vec2[i];
        }

        if (norm1 == 0 || norm2 == 0) {
            return 0;
        }

        return (float) (dotProduct / (Math.sqrt(norm1) * Math.sqrt(norm2)));
    }

    /**
     * Удаление звука
     */
    public void deleteCustomSound(String soundName) {
        customSoundFingerprints.remove(soundName);
        detectionCounter.remove(soundName);

        SharedPreferences prefs = context.getSharedPreferences("custom_sounds", Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        editor.remove("fingerprint_" + soundName);

        // ✅ ИСПРАВЛЕНИЕ: Создаём новый HashSet
        Set<String> soundNames = prefs.getStringSet("sound_names", new HashSet<>());
        Set<String> newSoundNames = new HashSet<>(soundNames); // Создаём копию!
        newSoundNames.remove(soundName);
        editor.putStringSet("sound_names", newSoundNames);
        editor.apply();

        // ДОБАВЬТЕ: Удаление из sound_prefs
        SharedPreferences soundPrefs = context.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE);
        soundPrefs.edit().remove("custom_" + soundName).apply();
    }

    /**
     * Получить список всех кастомных звуков
     */
    public Set<String> getCustomSoundNames() {
        return new HashSet<>(customSoundFingerprints.keySet());
    }

    public int getCustomSoundCount() {
        return customSoundFingerprints.size();
    }
}