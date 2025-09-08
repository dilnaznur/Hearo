package com.example.hearo;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ListView;
import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;

public class PhraseListActivity extends AppCompatActivity {

    private String category;
    private ListView listView;
    private ArrayList<String> phrases;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_phrase_list);

        listView = findViewById(R.id.phraseListView);
        category = getIntent().getStringExtra("CATEGORY");
        phrases = new ArrayList<>();
        switch (category) {
            case "everyday":
                phrases.add("Sorry, I can't hear. Can you write it down?");
                phrases.add("Please point to what you mean.");
                break;
            case "shop":
                phrases.add("How much does it cost?");
                phrases.add("Can I pay by card?");
                break;
            case "emergency":
                phrases.add("I need help.");
                phrases.add("Call an ambulance!");
                break;
            default:
                phrases.add("Error!");
        }


        PhraseAdapter adapter = new PhraseAdapter(this, phrases);
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, view, position, id) -> {
            String selectedPhrase = phrases.get(position);
            Intent intent = new Intent(PhraseListActivity.this, PhraseDetailActivity.class);
            intent.putExtra("PHRASE", selectedPhrase);
            startActivity(intent);
        });
    }
}
