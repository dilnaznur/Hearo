package com.example.hearo;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

public class PhraseDetailActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_phrase_detail);

        TextView phraseTextView = findViewById(R.id.phraseTextView);
        String phrase = getIntent().getStringExtra("PHRASE");
        phraseTextView.setText(phrase);

        Button buttonCon = findViewById(R.id.buttonCon);
        buttonCon.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Intent intent = new Intent(PhraseDetailActivity.this, ConversationActivity.class);
                startActivity(intent);
            }
        });
    }
}
