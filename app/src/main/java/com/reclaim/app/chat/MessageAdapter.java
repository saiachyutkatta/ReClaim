package com.reclaim.app.chat;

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
import com.reclaim.app.util.UiAnimations;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MessageAdapter extends RecyclerView.Adapter<MessageAdapter.VH> {

    private final List<Message> items = new ArrayList<>();
    private final String meUid;
    private int knownCount = 0;

    public MessageAdapter(@NonNull String meUid) {
        this.meUid = meUid;
    }

    public void submit(@NonNull List<Message> newItems) {
        boolean appending = newItems.size() > items.size();
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
        if (!appending) {
            knownCount = newItems.size();
        }
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_message, parent, false);
        return new VH(view);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        Message message = items.get(position);
        boolean mine = message.isMine(meUid);
        holder.bubble.setBackgroundResource(mine
                ? R.drawable.bg_chat_bubble_mine
                : R.drawable.bg_chat_bubble_theirs);
        holder.text.setTextColor(mine
                ? ContextCompat.getColor(holder.itemView.getContext(), R.color.white)
                : ContextCompat.getColor(holder.itemView.getContext(), R.color.text_dark));
        holder.text.setText(message.text);
        holder.time.setText(new SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(new Date(message.sentAt > 0 ? message.sentAt : System.currentTimeMillis())));
        holder.time.setTextColor(mine ? 0xCCFFFFFF : ContextCompat.getColor(holder.itemView.getContext(), R.color.text_muted));

        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) holder.bubble.getLayoutParams();
        params.gravity = mine ? Gravity.END : Gravity.START;
        holder.bubble.setLayoutParams(params);

        if (holder.container instanceof LinearLayout) {
            ((LinearLayout) holder.container).setGravity(mine ? Gravity.END : Gravity.START);
        }

        if (position >= knownCount) {
            UiAnimations.popIn(holder.bubble);
            knownCount = position + 1;
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final View container;
        final View bubble;
        final TextView text;
        final TextView time;

        VH(@NonNull View itemView) {
            super(itemView);
            container = itemView.findViewById(R.id.msg_container);
            bubble = itemView.findViewById(R.id.msg_bubble);
            text = itemView.findViewById(R.id.msg_text);
            time = itemView.findViewById(R.id.msg_time);
        }
    }
}
