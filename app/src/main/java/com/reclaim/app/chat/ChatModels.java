package com.reclaim.app.chat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/** A request to open a private conversation about a report. */
final class ChatRequest {

    public String id;
    public String reportId;
    public String reportTitle;
    public String requesterUid;
    public String requesterAlias;
    public String ownerUid;
    public String ownerAlias;
    public String status; // PENDING, ACCEPTED, DECLINED, CANCELLED
    public String introMessage;
    public String conversationId;
    public long createdAt;

    public ChatRequest() {
    }

    public boolean isIncoming(@Nullable String uid) {
        return uid != null && uid.equals(ownerUid);
    }

    public boolean isOutgoing(@Nullable String uid) {
        return uid != null && uid.equals(requesterUid);
    }

    public boolean isPending() {
        return "PENDING".equalsIgnoreCase(status);
    }

    public boolean isAccepted() {
        return "ACCEPTED".equalsIgnoreCase(status);
    }

    public boolean isDeclined() {
        return "DECLINED".equalsIgnoreCase(status);
    }

    public String otherAlias(@Nullable String uid) {
        return isIncoming(uid) ? requesterAlias : ownerAlias;
    }

    public String otherUid(@Nullable String uid) {
        return isIncoming(uid) ? requesterUid : ownerUid;
    }

    @NonNull
    public static List<ChatRequest> sort(@NonNull List<ChatRequest> list) {
        List<ChatRequest> copy = new ArrayList<>(list);
        copy.sort((a, b) -> Long.compare(b.createdAt, a.createdAt));
        return copy;
    }
}

/** A participant-restricted private conversation. */
final class Conversation {

    public String id;
    public String reportId;
    public String reportTitle;
    public String uidA;
    public String uidB;
    public String status; // OPEN, CLOSED
    public String lastMessage;
    public long lastMessageAt;
    public long createdAt;
    public String aliasA;
    public String aliasB;

    public Conversation() {
    }

    public boolean isOpen() {
        return !"CLOSED".equalsIgnoreCase(status);
    }

    public String otherUid(@Nullable String me) {
        if (me == null) {
            return uidB;
        }
        return me.equals(uidA) ? uidB : uidA;
    }

    public String otherAlias(@Nullable String me) {
        if (me == null) {
            return aliasB;
        }
        return me.equals(uidA) ? aliasB : aliasA;
    }

    @NonNull
    public static List<Conversation> sort(@NonNull List<Conversation> list) {
        List<Conversation> copy = new ArrayList<>(list);
        copy.sort((a, b) -> Long.compare(b.lastMessageAt > 0 ? b.lastMessageAt : b.createdAt,
                a.lastMessageAt > 0 ? a.lastMessageAt : a.createdAt));
        return copy;
    }
}

/** A single text message inside a conversation. */
final class Message {

    public String id;
    public String senderUid;
    public String text;
    public String messageType; // TEXT
    public long sentAt;
    public long readAt;

    public Message() {
    }

    public boolean isMine(@Nullable String me) {
        return me != null && me.equals(senderUid);
    }
}
