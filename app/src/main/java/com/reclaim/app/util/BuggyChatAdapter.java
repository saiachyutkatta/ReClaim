package com.reclaim.app.util;

import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.reclaim.app.R;

import java.util.ArrayList;
import java.util.List;

public class BuggyChatAdapter extends RecyclerView.Adapter<BuggyChatAdapter.VH> {
    private final List<BuggyMessage> items = new ArrayList<>();

    public void add(BuggyMessage m) {
        items.add(m);
        notifyItemInserted(items.size() - 1);
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup p, int t) {
        View v = LayoutInflater.from(p.getContext()).inflate(R.layout.item_buggy_message, p, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        BuggyMessage m = items.get(pos);
        h.text.setText(m.text);

        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) h.text.getLayoutParams();
        if (m.user) {
            params.gravity = Gravity.END;
            h.text.setBackgroundResource(R.drawable.bg_chat_bubble_mine);
            h.text.setTextColor(ContextCompat.getColor(h.itemView.getContext(), R.color.white));
        } else {
            params.gravity = Gravity.START;
            h.text.setBackgroundResource(R.drawable.bg_chat_bubble_theirs);
            h.text.setTextColor(ContextCompat.getColor(h.itemView.getContext(), R.color.text_dark));
        }
        h.text.setLayoutParams(params);
        UiAnimations.popIn(h.itemView);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView text;

        VH(View v) {
            super(v);
            text = v.findViewById(R.id.msg_text);
        }
    }
}
