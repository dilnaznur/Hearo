package com.example.hearo;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Switch;
import androidx.appcompat.app.AppCompatActivity;

public class SettingsActivity extends AppCompatActivity {

    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        prefs = getSharedPreferences("sound_prefs", MODE_PRIVATE);

        setupSwitch("car_horn", R.id.switch_car_horn);
        setupSwitch("siren", R.id.switch_siren);
        setupSwitch("doorbell", R.id.switch_doorbell);
        setupSwitch("crying", R.id.switch_crying);
        setupSwitch("glass", R.id.switch_glass);
        setupSwitch("microwave", R.id.switch_microwave);
        setupSoundSwitch("dog_bark", R.id.switchDogBark);
        setupSoundSwitch("smoke_alarm", R.id.switchSmokeAlarm);
        setupSoundSwitch("door_knock", R.id.switchDoorKnock);
        setupSoundSwitch("water_running", R.id.switchWaterRunning);
        setupSoundSwitch("phone_ring", R.id.switchPhoneRing);
        setupSoundSwitch("timer_beep", R.id.switchTimerBeep);
        setupSoundSwitch("thunder", R.id.switchThunder);
        setupSoundSwitch("whistle", R.id.switchWhistle);
        setupSoundSwitch("scream", R.id.switchScream);
        setupSoundSwitch("applause", R.id.switchApplause);
    }

    private void setupSwitch(String key, int switchId) {
        Switch soundSwitch = findViewById(switchId);
        soundSwitch.setChecked(prefs.getBoolean(key, true));
        soundSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                prefs.edit().putBoolean(key, isChecked).apply()
        );
    }
    private void setupSoundSwitch(String key, int switchId) {
        Switch soundSwitch = findViewById(switchId);
        soundSwitch.setChecked(prefs.getBoolean(key, false));
        soundSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                prefs.edit().putBoolean(key, isChecked).apply()
        );
    }
}
