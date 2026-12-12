package com.reclaim.app.chat;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.reclaim.app.R;
import com.reclaim.app.util.UiAnimations;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ConversationAdapter extends RecyclerView.Adapter<ConversationAdapter.VH> {

    public interface OnConversationClick {
        void onClick(@NonNull Conversation conversation);
    }

    private final List<Conversation> items = new ArrayList<>();
    private final String meUid;
    private final OnConversationClick listener;
    private int lastAnimatedPosition = -1;

    public ConversationAdapter(@NonNull String meUid, @NonNull OnConversationClick listener) {
        this.meUid = meUid;
        this.listener = listener;
    }

    public void submit(@NonNull List<Conversation> newItems) {
        items.clear();
        items.addAll(newItems);
        lastAnimatedPosition = -1;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_conversation, parent, false);
        return new VH(view);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        Conversation conversation = items.get(position);
        String alias = conversation.otherAlias(meUid);
        holder.alias.setText(alias == null ? "" : alias);
        holder.avatar.setText(alias == null || alias.isEmpty() ? "?" : String.valueOf(alias.charAt(0)).toUpperCase(Locale.ROOT));
        holder.report.setText(conversation.reportTitle == null || conversation.reportTitle.isEmpty()
                ? holder.itemView.getContext().getString(R.string.chat_item, "item")
                : holder.itemView.getContext().getString(R.string.chat_item, conversation.reportTitle));
        String last = conversation.lastMessage;
        holder.preview.setText(last == null || last.isEmpty()
                ? holder.itemView.getContext().getString(R.string.chat_empty_title)
                : last);
        holder.time.setText(formatTime(conversation.lastMessageAt > 0
                ? conversation.lastMessageAt : conversation.createdAt));
        holder.status.setVisibility(conversation.isOpen() ? View.GONE : View.VISIBLE);
        holder.itemView.setOnClickListener(v -> listener.onClick(conversation));

        UiAnimations.applyPressFeedback(holder.itemView, 0.98f);
        UiAnimations.animateCardEntrance(holder.itemView, position, lastAnimatedPosition);
        if (position > lastAnimatedPosition) {
            lastAnimatedPosition = position;
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    private static String formatTime(long millis) {
        if (millis <= 0L) {
            return "";
        }
        return new SimpleDateFormat("d MMM", Locale.getDefault()).format(new Date(millis));
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView avatar;
        final TextView alias;
        final TextView report;
        final TextView preview;
        final TextView time;
        final TextView status;

        VH(@NonNull View itemView) {
            super(itemView);
            avatar = itemView.findViewById(R.id.conv_avatar);
            alias = itemView.findViewById(R.id.conv_alias);
            report = itemView.findViewById(R.id.conv_report);
            preview = itemView.findViewById(R.id.conv_preview);
            time = itemView.findViewById(R.id.conv_time);
            status = itemView.findViewById(R.id.conv_status);
        }
    }
}
