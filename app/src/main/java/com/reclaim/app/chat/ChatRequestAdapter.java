package com.reclaim.app.chat;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.reclaim.app.R;
import com.reclaim.app.util.UiAnimations;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ChatRequestAdapter extends RecyclerView.Adapter<ChatRequestAdapter.VH> {

    public interface Callbacks {
        void onAccept(@NonNull ChatRequest request);

        void onDecline(@NonNull ChatRequest request);

        void onCancel(@NonNull ChatRequest request);

        void onOpenChat(@NonNull ChatRequest request);
    }

    private final List<ChatRequest> items = new ArrayList<>();
    private final String meUid;
    private final Callbacks callbacks;
    private int lastAnimatedPosition = -1;

    public ChatRequestAdapter(@NonNull String meUid, @NonNull Callbacks callbacks) {
        this.meUid = meUid;
        this.callbacks = callbacks;
    }

    public void submit(@NonNull List<ChatRequest> newItems) {
        items.clear();
        items.addAll(newItems);
        lastAnimatedPosition = -1;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_chat_request, parent, false);
        return new VH(view);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        ChatRequest request = items.get(position);
        Context ctx = holder.itemView.getContext();
        boolean incoming = request.isIncoming(meUid);
        holder.title.setText(incoming
                ? ctx.getString(R.string.chat_request_title) + " — "
                        + (request.requesterAlias == null ? "" : request.requesterAlias)
                : ctx.getString(R.string.chat_request_title) + " — "
                        + (request.ownerAlias == null ? "" : request.ownerAlias));
        holder.report.setText(request.reportTitle == null || request.reportTitle.isEmpty()
                ? "" : ctx.getString(R.string.chat_item, request.reportTitle));
        holder.intro.setText(request.introMessage == null || request.introMessage.isEmpty()
                ? "" : request.introMessage);
        holder.intro.setVisibility(request.introMessage == null || request.introMessage.isEmpty()
                ? View.GONE : View.VISIBLE);
        holder.time.setText(new SimpleDateFormat("d MMM", Locale.getDefault())
                .format(new Date(request.createdAt > 0 ? request.createdAt : System.currentTimeMillis())));

        // Status pill color-coding
        if (request.isAccepted()) {
            holder.status.setText(R.string.chat_request_accepted);
            holder.status.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.status_found_bg)));
            holder.status.setTextColor(ContextCompat.getColor(ctx, R.color.status_found_text));
        } else if (request.isDeclined()) {
            holder.status.setText(R.string.chat_request_declined);
            holder.status.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.status_lost_bg)));
            holder.status.setTextColor(ContextCompat.getColor(ctx, R.color.status_lost_text));
        } else if ("CANCELLED".equalsIgnoreCase(request.status)) {
            holder.status.setText(R.string.chat_request_cancelled);
            holder.status.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.surface_variant)));
            holder.status.setTextColor(ContextCompat.getColor(ctx, R.color.text_muted));
        } else {
            holder.status.setText(R.string.chat_request_pending);
            holder.status.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.amber_soft)));
            holder.status.setTextColor(ContextCompat.getColor(ctx, R.color.amber_text));
        }

        holder.accept.setVisibility(View.GONE);
        holder.decline.setVisibility(View.GONE);
        holder.cancel.setVisibility(View.GONE);
        holder.openChat.setVisibility(View.GONE);

        if (request.isPending()) {
            if (incoming) {
                holder.accept.setVisibility(View.VISIBLE);
                holder.decline.setVisibility(View.VISIBLE);
            } else {
                holder.cancel.setVisibility(View.VISIBLE);
            }
        } else if (request.isAccepted()) {
            holder.openChat.setVisibility(View.VISIBLE);
        }

        UiAnimations.applyPressFeedback(holder.accept, 0.95f);
        UiAnimations.applyPressFeedback(holder.decline, 0.95f);
        UiAnimations.applyPressFeedback(holder.openChat, 0.95f);

        holder.accept.setOnClickListener(v -> callbacks.onAccept(request));
        holder.decline.setOnClickListener(v -> callbacks.onDecline(request));
        holder.cancel.setOnClickListener(v -> callbacks.onCancel(request));
        holder.openChat.setOnClickListener(v -> callbacks.onOpenChat(request));

        UiAnimations.animateCardEntrance(holder.itemView, position, lastAnimatedPosition);
        if (position > lastAnimatedPosition) {
            lastAnimatedPosition = position;
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView report;
        final TextView intro;
        final TextView time;
        final TextView status;
        final MaterialButton accept;
        final MaterialButton decline;
        final MaterialButton cancel;
        final MaterialButton openChat;

        VH(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.req_title);
            report = itemView.findViewById(R.id.req_report);
            intro = itemView.findViewById(R.id.req_intro);
            time = itemView.findViewById(R.id.req_time);
            status = itemView.findViewById(R.id.req_status);
            accept = itemView.findViewById(R.id.req_accept);
            decline = itemView.findViewById(R.id.req_decline);
            cancel = itemView.findViewById(R.id.req_cancel);
            openChat = itemView.findViewById(R.id.req_open);
        }
    }
}
