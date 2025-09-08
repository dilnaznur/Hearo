package com.example.hearo;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ImageView;
import androidx.appcompat.app.AppCompatActivity;

public class PhraseCategoryActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_phraze_category);

        ImageView everydayCategory = findViewById(R.id.btnEverydayCategory);
        ImageView shopCategory = findViewById(R.id.btnShopCategory);
        ImageView emergencyCategory = findViewById(R.id.btnEmergencyCategory);
        everydayCategory.setOnClickListener(v -> {
            Intent intent = new Intent(PhraseCategoryActivity.this, PhraseListActivity.class);
            intent.putExtra("CATEGORY", "everyday");
            startActivity(intent);
        });
        shopCategory.setOnClickListener(v -> {
            Intent intent = new Intent(PhraseCategoryActivity.this, PhraseListActivity.class);
            intent.putExtra("CATEGORY", "shop");
            startActivity(intent);
        });
        emergencyCategory.setOnClickListener(v -> {
            Intent intent = new Intent(PhraseCategoryActivity.this, PhraseListActivity.class);
            intent.putExtra("CATEGORY", "emergency");
            startActivity(intent);
        });
    }
}
