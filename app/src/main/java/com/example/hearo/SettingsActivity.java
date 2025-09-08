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
    }

    private void setupSwitch(String key, int switchId) {
        Switch soundSwitch = findViewById(switchId);
        soundSwitch.setChecked(prefs.getBoolean(key, true));
        soundSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                prefs.edit().putBoolean(key, isChecked).apply()
        );
    }
}
