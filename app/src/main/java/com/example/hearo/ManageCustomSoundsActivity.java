package com.example.hearo;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class ManageCustomSoundsActivity extends AppCompatActivity {

    private ListView soundsList;
    private TextView emptyText;
    private YAMNetCustomDetector customDetector;
    private SoundsAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manage_sounds);

        soundsList = findViewById(R.id.soundsList);
        emptyText = findViewById(R.id.emptyText);

        customDetector = new YAMNetCustomDetector(this);

        loadSounds();
    }

    private void loadSounds() {
        Set<String> soundNames = customDetector.getCustomSoundNames();

        if (soundNames.isEmpty()) {
            soundsList.setVisibility(View.GONE);
            emptyText.setVisibility(View.VISIBLE);
        } else {
            soundsList.setVisibility(View.VISIBLE);
            emptyText.setVisibility(View.GONE);

            adapter = new SoundsAdapter(new ArrayList<>(soundNames));
            soundsList.setAdapter(adapter);
        }
    }

    private class SoundsAdapter extends BaseAdapter {
        private List<String> sounds;

        public SoundsAdapter(List<String> sounds) {
            this.sounds = sounds;
        }

        @Override
        public int getCount() {
            return sounds.size();
        }

        @Override
        public Object getItem(int position) {
            return sounds.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = getLayoutInflater().inflate(R.layout.item_custom_sound, parent, false);
            }

            String soundName = sounds.get(position);

            TextView nameText = convertView.findViewById(R.id.soundNameText);
            Switch enableSwitch = convertView.findViewById(R.id.enableSwitch);
            Button deleteButton = convertView.findViewById(R.id.deleteButton);

            nameText.setText(soundName);

            // Проверяем включен ли звук
            SharedPreferences prefs = getSharedPreferences("sound_prefs", MODE_PRIVATE);
            boolean isEnabled = prefs.getBoolean("custom_" + soundName, true);
            enableSwitch.setChecked(isEnabled);

            // Переключатель вкл/выкл
            enableSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
                prefs.edit().putBoolean("custom_" + soundName, isChecked).apply();
                String status = isChecked ? "enabled" : "disabled";
                Toast.makeText(ManageCustomSoundsActivity.this,
                        soundName + " " + status, Toast.LENGTH_SHORT).show();
            });

            // Кнопка удаления
            deleteButton.setOnClickListener(v -> {
                new AlertDialog.Builder(ManageCustomSoundsActivity.this)
                        .setTitle("Delete Sound")
                        .setMessage("Delete '" + soundName + "'?")
                        .setPositiveButton("Delete", (dialog, which) -> {
                            customDetector.deleteCustomSound(soundName);
                            sounds.remove(position);
                            notifyDataSetChanged();

                            if (sounds.isEmpty()) {
                                loadSounds();
                            }

                            Toast.makeText(ManageCustomSoundsActivity.this,
                                    "Deleted: " + soundName, Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            });

            return convertView;
        }
    }
}