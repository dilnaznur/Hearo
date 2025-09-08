package com.example.hearo;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.View;
import android.media.AudioRecord;
import android.widget.ImageView;
import org.tensorflow.lite.support.audio.TensorAudio;
import org.tensorflow.lite.support.label.Category;
import org.tensorflow.lite.task.audio.classifier.AudioClassifier;
import org.tensorflow.lite.task.audio.classifier.Classifications;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Timer;
import java.util.TimerTask;

public class AudioClassificationActivity extends AudioHelperActivity{

    String modelPath = "yamnet_classification.tflite";
    float probabilityThreshold = 0.3f;
    AudioClassifier classifier;
    private TensorAudio tensor;
    private AudioRecord record;
    private TimerTask timerTask;
    private String currentDangerType = "";
    private Timer imageHideTimer;
    private boolean hasVibratedRecently = false;
    private ImageView warningImageView;

    public void onStartRecording(View view) {
        super.onStartRecording(view);
        if(!foregroundServiceRunning()) {
            startForegroundService();
        }
        try {
            classifier = AudioClassifier.createFromFile(this, modelPath);
        } catch (IOException e) {
            e.printStackTrace();
        }
        tensor = classifier.createInputTensorAudio();
        TensorAudio.TensorAudioFormat format = classifier.getRequiredTensorAudioFormat();
        record = classifier.createAudioRecord();
        record.startRecording();
        warningImageView = findViewById(R.id.warningImageView);

        timerTask = new TimerTask() {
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
                Collections.sort(finalOutput, (o1, o2) -> Float.compare(o2.getScore(), o1.getScore()));
                StringBuilder outputStr = new StringBuilder();
                boolean dangerousSoundDetected = false;
                String detectedDangerType = "";

                for (Category category : finalOutput) {
                    String label = category.getLabel().toLowerCase();
                    outputStr.append(label).append(": ").append(category.getScore()).append("\n");

                    if (label.contains("car horn") && isSoundEnabled("car_horn")) {
                        dangerousSoundDetected = true;
                        detectedDangerType = "car_horn";
                        break;
                    } else if (label.contains("siren") && isSoundEnabled("siren")) {
                        dangerousSoundDetected = true;
                        detectedDangerType = "siren";
                        break;
                    } else if (label.contains("bell") && isSoundEnabled("bell")) {
                        dangerousSoundDetected = true;
                        detectedDangerType = "doorbell";
                        break;
                    } else if (label.contains("crying") && isSoundEnabled("crying")) {
                        dangerousSoundDetected = true;
                        detectedDangerType = "crying";
                        break;
                    } else if (label.contains("glass") && isSoundEnabled("glass")) {
                        dangerousSoundDetected = true;
                        detectedDangerType = "glass";
                        break;
                    } else if (label.contains("microwave") && isSoundEnabled("microwave")) {
                        dangerousSoundDetected = true;
                        detectedDangerType = "microwave";
                        break;
                    }
                }
                if (dangerousSoundDetected) {
                    String finalDetectedDangerType = detectedDangerType;

                    runOnUiThread(() -> {
                        if (!finalDetectedDangerType.equals(currentDangerType)) {
                            hideWarningImage();
                            if (imageHideTimer != null) {
                                imageHideTimer.cancel();
                            }
                            showWarningImage(finalDetectedDangerType);
                            currentDangerType = finalDetectedDangerType;
                            imageHideTimer = new Timer();
                            imageHideTimer.schedule(new TimerTask() {
                                @Override
                                public void run() {
                                    runOnUiThread(() -> {
                                        hideWarningImage();
                                        currentDangerType = "";
                                    });
                                }
                            }, 20000);
                        }
                    });

                    if (!hasVibratedRecently) {
                        vibratePhone();
                        hasVibratedRecently = true;

                        new Timer().schedule(new TimerTask() {
                            @Override
                            public void run() {
                                hasVibratedRecently = false;
                            }
                        }, 3000);
                    }

                    if (imageHideTimer != null) {
                        imageHideTimer.cancel();
                    }

                    imageHideTimer = new Timer();
                    imageHideTimer.schedule(new TimerTask() {
                        @Override
                        public void run() {
                            runOnUiThread(() -> {
                                hideWarningImage();
                                currentDangerType = "";
                            });
                        }
                    }, 20000);
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (finalOutput.isEmpty()) {
                            outputTextView.setText(" ");
                        } else {
                            outputTextView.setText(outputStr.toString());
                        }
                    }
                });
            }
        };

        new Timer().scheduleAtFixedRate(timerTask, 1, 500);
    }

    private boolean isSoundEnabled(String key) {
        SharedPreferences prefs = getSharedPreferences("sound_prefs", MODE_PRIVATE);
        return prefs.getBoolean(key, true);
    }



    private void showWarningImage(String type) {
        if (type.equals("car_horn")) {
            warningImageView.setImageResource(R.drawable.car);
        } else if (type.equals("siren")) {
            warningImageView.setImageResource(R.drawable.siren);
        }
        else if (type.equals("microwave")) {
            warningImageView.setImageResource(R.drawable.microwave);
        }
        else if (type.equals("crying")) {
            warningImageView.setImageResource(R.drawable.crying);
        }
        else if (type.equals("glass")) {
            warningImageView.setImageResource(R.drawable.glass);
        }
        else if (type.equals("doorbell")) {
            warningImageView.setImageResource(R.drawable.bell);
        }
        warningImageView.setVisibility(View.VISIBLE);
    }
    private void hideWarningImage() {
        if (warningImageView != null) {
            warningImageView.setVisibility(View.GONE);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (record != null) {
            record.stop();
            record.release();
        }
        if (timerTask != null) {
            timerTask.cancel();
        }
    }

    public void onStopRecording(View view) {
        super.onStopRecording(view);
        timerTask.cancel();
        record.stop();
        stopForegroundAudioService();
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
    private void startForegroundService() {
        Intent serviceIntent = new Intent(this, MyForegroundService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }

    }

    public void stopForegroundAudioService() {
        Intent stopIntent = new Intent(this, MyForegroundService.class);
        stopService(stopIntent);
    }

    public boolean foregroundServiceRunning(){
        ActivityManager activityManager = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        for(ActivityManager.RunningServiceInfo service: activityManager.getRunningServices(Integer.MAX_VALUE)) {
            if(MyForegroundService.class.getName().equals(service.service.getClassName())) {
                return true;
            }
        }
        return false;
    }


}
