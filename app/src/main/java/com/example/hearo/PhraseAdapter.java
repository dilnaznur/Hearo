package com.example.hearo;


import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;
import java.util.List;

public class PhraseAdapter extends BaseAdapter {

    private Context context;
    private List<String> phrases;

    public PhraseAdapter(Context context, List<String> phrases) {
        this.context = context;
        this.phrases = phrases;
    }

    @Override
    public int getCount() {
        return phrases.size();
    }

    @Override
    public Object getItem(int position) {
        return phrases.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        if (convertView == null) {
            convertView = LayoutInflater.from(context).inflate(android.R.layout.simple_list_item_1, parent, false);
        }

        TextView textView = convertView.findViewById(android.R.id.text1);
        textView.setText(phrases.get(position));

        return convertView;
    }
}

