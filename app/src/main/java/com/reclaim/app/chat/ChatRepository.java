package com.reclaim.app.chat;

import android.content.Context;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.reclaim.app.auth.AuthManager;
import com.reclaim.app.cloud.FirebaseManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.ValueEventListener;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import com.reclaim.app.cloud.FirebaseManager;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
/**
 * All chat data access. Conversations are only ever reachable through a per-user
 * index ({@code userConversations/{uid}}), so an unrelated signed-in user can
 * never enumerate them even if they guess an id.
 */
public final class ChatRepository {

    public interface Callback {
        void onSuccess();

        void onFailure(@NonNull String message);
    }

    public interface IdCallback {
        void onSuccess(@NonNull String id);

        void onFailure(@NonNull String message);
    }

    public interface RequestListCallback {
        void onData(@NonNull List<ChatRequest> requests);

        void onError(@NonNull String message);
    }

    public interface ConversationListCallback {
        void onData(@NonNull List<Conversation> conversations);

        void onError(@NonNull String message);
    }

    public interface MessageListCallback {
        void onData(@NonNull List<Message> messages);

        void onError(@NonNull String message);
    }

    public interface ConversationCallback {
        void onData(@NonNull Conversation conversation);

        void onMissing();

        void onError(@NonNull String message);
    }

    public interface BooleanCallback {
        void onResult(boolean value);
    }

    public static final class Subscription {
        private final DatabaseReference indexReference;
        private final ChildEventListener indexListener;
        private final Map<String, ValueEventListener> childListeners = new ConcurrentHashMap<>();
        private final Map<String, DatabaseReference> childRefs = new ConcurrentHashMap<>();

        Subscription(@NonNull DatabaseReference indexReference,
                     @NonNull ChildEventListener indexListener) {
            this.indexReference = indexReference;
            this.indexListener = indexListener;
        }

        void attach(@NonNull String key, @NonNull DatabaseReference ref, @NonNull ValueEventListener listener) {
            childRefs.put(key, ref);
            childListeners.put(key, listener);
            ref.addValueEventListener(listener);
        }

        void detach(@NonNull String key) {
            ValueEventListener listener = childListeners.remove(key);
            DatabaseReference ref = childRefs.remove(key);
            if (listener != null && ref != null) {
                ref.removeEventListener(listener);
            }
        }

        public void cancel() {
            indexReference.removeEventListener(indexListener);
            for (Map.Entry<String, ValueEventListener> entry : childListeners.entrySet()) {
                DatabaseReference ref = childRefs.get(entry.getKey());
                if (ref != null) {
                    ref.removeEventListener(entry.getValue());
                }
            }
            childListeners.clear();
            childRefs.clear();
        }
    }

    public static final class MessageSubscription {
        private final DatabaseReference reference;
        private final ChildEventListener listener;

        MessageSubscription(@NonNull DatabaseReference reference, @NonNull ChildEventListener listener) {
            this.reference = reference;
            this.listener = listener;
        }

        public void cancel() {
            reference.removeEventListener(listener);
        }
    }

    public static final class ConversationSubscription {
        private final DatabaseReference reference;
        private final ValueEventListener listener;
        private boolean cancelled = false;

        ConversationSubscription(@NonNull DatabaseReference reference, @NonNull ValueEventListener listener) {
            this.reference = reference;
            this.listener = listener;
        }

        public void cancel() {
            if (cancelled) return;
            cancelled = true;
            reference.removeEventListener(listener);
        }

        public boolean isCancelled() { return cancelled; }
    }


    private static final String CHAT_REQUESTS = "chatRequests";
    private static final String CONVERSATIONS = "conversations";
    private static final String USER_CHAT_REQUESTS = "userChatRequests";
    private static final String USER_CONVERSATIONS = "userConversations";
    private static final String BLOCKS = "blocks";
    private static final String ABUSE_REPORTS = "abuseReports";

    private ChatRepository() {
        // Utility class - not instantiable.
    }

    public static boolean isAvailable(@NonNull Context context) {
        return FirebaseManager.isConfigured(context);
    }

    // ================================================================
    // Requests
    // ================================================================

    public static void createRequest(@NonNull Context context,
                                    @NonNull String reportId,
                                    @Nullable String reportTitle,
                                    @NonNull String requesterUid,
                                    @NonNull String requesterAlias,
                                    @NonNull String ownerUid,
                                    @NonNull String ownerAlias,
                                    @Nullable String introMessage,
                                    @NonNull IdCallback callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            callback.onFailure("You must be signed in.");
            return;
        }
        if (requesterUid == null || requesterUid.trim().isEmpty() || ownerUid == null || ownerUid.trim().isEmpty() || reportId == null || reportId.trim().isEmpty()) {
            callback.onFailure("Invalid request.");
            return;
        }
        if (!user.getUid().equals(requesterUid)) {
            callback.onFailure("Not allowed.");
            return;
        }
        if (requesterUid.equals(ownerUid)) {
            callback.onFailure("You cannot request a chat on your own report.");
            return;
        }
        String safeReportId = reportId.trim();
        String safeRequesterAlias = requesterAlias == null ? "" : requesterAlias.trim();
        String safeOwnerAlias = ownerAlias == null ? "" : ownerAlias.trim();
        String safeIntro = introMessage == null ? "" : introMessage.trim();
        if (safeReportId.length() > 200 || safeRequesterAlias.length() > 80 || safeOwnerAlias.length() > 80 || safeIntro.length() > 500) {
            callback.onFailure("Invalid request length.");
            return;
        }
        DatabaseReference reportRef = FirebaseManager.ref(context, "reports/" + safeReportId);
        if (reportRef == null) {
            callback.onFailure(FirebaseManager.setupState(context));
            return;
        }
        reportRef.get().addOnCompleteListener(task -> {
            if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                callback.onFailure("Report not found.");
                return;
            }
            String actualOwner = task.getResult().child("ownerUid").getValue(String.class);
            if (actualOwner == null || !actualOwner.equals(ownerUid)) {
                callback.onFailure("Report owner mismatch.");
                return;
            }
            String safeId = sha256Hex(safeReportId + "\u0000" + requesterUid);
            DatabaseReference requestRef = FirebaseManager.ref(context, CHAT_REQUESTS + "/" + safeId);
            if (requestRef == null) {
                callback.onFailure(FirebaseManager.setupState(context));
                return;
            }
            Map<String, Object> values = new HashMap<>();
            values.put("requestId", safeId);
            values.put("reportId", safeReportId);
            values.put("reportTitle", reportTitle == null ? "" : reportTitle.trim());
            values.put("requesterUid", requesterUid);
            values.put("requesterAlias", safeRequesterAlias);
            values.put("ownerUid", ownerUid);
            values.put("ownerAlias", safeOwnerAlias);
            values.put("status", "PENDING");
            values.put("introMessage", safeIntro);
            values.put("conversationId", safeId);
            values.put("createdAt", ServerValue.TIMESTAMP);

            requestRef.runTransaction(new com.google.firebase.database.Transaction.Handler() {
                @Override
                public com.google.firebase.database.Transaction.Result doTransaction(com.google.firebase.database.MutableData currentData) {
                    if (currentData.getValue() != null) {
                        return com.google.firebase.database.Transaction.abort();
                    }
                    currentData.setValue(values);
                    return com.google.firebase.database.Transaction.success(currentData);
                }
                @Override
                public void onComplete(com.google.firebase.database.DatabaseError error, boolean committed, com.google.firebase.database.DataSnapshot currentData) {
                    if (error != null) {
                        callback.onFailure(describe(error.toException()));
                        return;
                    }
                    if (!committed) {
                        callback.onFailure("A request already exists for this report.");
                        return;
                    }
                    DatabaseReference requesterIndex = FirebaseManager.ref(context,
                            USER_CHAT_REQUESTS + "/" + requesterUid + "/" + safeId);
                    if (requesterIndex == null) {
                        callback.onSuccess(safeId);
                        return;
                    }
                    requesterIndex.setValue(true).addOnCompleteListener(t -> {
                        if (!t.isSuccessful()) {
                            callback.onFailure("Request created, but index update failed. Please retry.");
                            return;
                        }
                        DatabaseReference ownerIndex = FirebaseManager.ref(context,
                                USER_CHAT_REQUESTS + "/" + ownerUid + "/" + safeId);
                        if (ownerIndex == null) {
                            callback.onSuccess(safeId);
                            return;
                        }
                        ownerIndex.setValue(true).addOnCompleteListener(ot -> {
                            if (!ot.isSuccessful()) {
                                callback.onFailure("Request created, but receiver index update failed. Please retry.");
                            } else {
                                callback.onSuccess(safeId);
                            }
                        });
                    });
                }
            });
        });
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return input.hashCode() + "";
        }
    }

    public static void respondToRequest(@NonNull Context context,
                                       @NonNull String requestId,
                                       boolean accept,
                                       @NonNull Callback callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            callback.onFailure("You must be signed in.");
            return;
        }
        String authUid = user.getUid();
        DatabaseReference requestRef = FirebaseManager.ref(context, CHAT_REQUESTS + "/" + requestId);
        if (requestRef == null) {
            callback.onFailure(FirebaseManager.setupState(context));
            return;
        }
        requestRef.get().addOnCompleteListener(task -> {
            if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                callback.onFailure("That request no longer exists.");
                return;
            }
            DataSnapshot snapshot = task.getResult();
            String status = snapshot.child("status").getValue(String.class);
            String requesterUid = snapshot.child("requesterUid").getValue(String.class);
            String ownerUid = snapshot.child("ownerUid").getValue(String.class);
            if (requesterUid == null || requesterUid.trim().isEmpty() || ownerUid == null || ownerUid.trim().isEmpty() || requesterUid.equals(ownerUid)) {
                callback.onFailure("Malformed request.");
                return;
            }
            if (!authUid.equals(ownerUid)) {
                callback.onFailure("Not allowed.");
                return;
            }
            if ("DECLINED".equalsIgnoreCase(status) || "CANCELLED".equalsIgnoreCase(status)) {
                callback.onFailure("That request has already been answered.");
                return;
            }
            if (!"PENDING".equalsIgnoreCase(status) && !"ACCEPTED".equalsIgnoreCase(status)) {
                callback.onFailure("That request has already been answered.");
                return;
            }
            if (!accept) {
                if (!"PENDING".equalsIgnoreCase(status)) {
                    callback.onFailure("That request has already been answered.");
                    return;
                }
                requestRef.child("status").setValue("DECLINED").addOnCompleteListener(t -> {
                    if (t.isSuccessful()) callback.onSuccess();
                    else callback.onFailure(describe(t.getException()));
                });
                return;
            }

            // Ensure accepted status first.
            if ("PENDING".equalsIgnoreCase(status)) {
                requestRef.child("status").setValue("ACCEPTED").addOnCompleteListener(t -> {
                    if (!t.isSuccessful()) {
                        callback.onFailure(describe(t.getException()));
                        return;
                    }
                    proceedAcceptance(context, requestId, requesterUid, ownerUid, snapshot, callback);
                });
            } else {
                proceedAcceptance(context, requestId, requesterUid, ownerUid, snapshot, callback);
            }
        });
    }

    private static void proceedAcceptance(@NonNull Context context,
                                         @NonNull String requestId,
                                         @NonNull String requesterUid,
                                         @NonNull String ownerUid,
                                         @NonNull DataSnapshot snapshot,
                                         @NonNull Callback callback) {
        String reportId = snapshot.child("reportId").getValue(String.class);
        String reportTitle = snapshot.child("reportTitle").getValue(String.class);
        String requesterAlias = snapshot.child("requesterAlias").getValue(String.class);
        String ownerAlias = snapshot.child("ownerAlias").getValue(String.class);
        ensureConversationExists(context, requestId, reportId, reportTitle,
                requesterUid, requesterAlias, ownerUid, ownerAlias, callback);
    }

    /**
     * Ensures that an already-ACCEPTED request has a backing conversation record
     * and user index entries. Used both during request acceptance and when opening
     * an accepted request from the inbox so legacy/interrupted accepts self-heal.
     */
    public static void ensureConversationForAcceptedRequest(@NonNull Context context,
                                                            @NonNull ChatRequest request,
                                                            @NonNull Callback callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            callback.onFailure("You must be signed in.");
            return;
        }
        String convId = (request.conversationId == null || request.conversationId.trim().isEmpty())
                ? request.id : request.conversationId.trim();
        if (convId == null || convId.isEmpty() || request.requesterUid == null || request.ownerUid == null) {
            callback.onFailure("Malformed request.");
            return;
        }
        if (!request.isAccepted()) {
            callback.onFailure("Request is not accepted yet.");
            return;
        }
        String authUid = user.getUid();
        DatabaseReference conversationRef = FirebaseManager.ref(context, CONVERSATIONS + "/" + convId);
        if (conversationRef == null) {
            callback.onFailure(FirebaseManager.setupState(context));
            return;
        }
        conversationRef.get().addOnCompleteListener(task -> {
            if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                syncOwnConversationIndex(context, authUid, convId, () -> callback.onSuccess());
                return;
            }
            if (authUid.equals(request.ownerUid)) {
                ensureConversationExists(context, convId, request.reportId, request.reportTitle,
                        request.requesterUid, request.requesterAlias,
                        request.ownerUid, request.ownerAlias, callback);
            } else {
                callback.onFailure("Waiting for the report owner to initialize this chat.");
            }
        });
    }

    /**
     * Syncs the signed-in user's own {@code userConversations/{uid}/{convId}} index entry
     * when an accepted request already has a conversation record in Firebase.
     */
    public static void syncOwnConversationIndexIfReady(@NonNull Context context,
                                                       @NonNull String uid,
                                                       @NonNull ChatRequest request) {
        if (!request.isAccepted()) {
            return;
        }
        String convId = (request.conversationId == null || request.conversationId.trim().isEmpty())
                ? request.id : request.conversationId.trim();
        if (convId == null || convId.isEmpty()) {
            return;
        }
        DatabaseReference conversationRef = FirebaseManager.ref(context, CONVERSATIONS + "/" + convId);
        if (conversationRef == null) {
            return;
        }
        conversationRef.get().addOnCompleteListener(task -> {
            if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                syncOwnConversationIndex(context, uid, convId, null);
            }
        });
    }

    private static void syncOwnConversationIndex(@NonNull Context context,
                                                 @NonNull String uid,
                                                 @NonNull String conversationId,
                                                 @Nullable Runnable done) {
        DatabaseReference myIndex = FirebaseManager.ref(context,
                USER_CONVERSATIONS + "/" + uid + "/" + conversationId);
        if (myIndex == null) {
            if (done != null) done.run();
            return;
        }
        myIndex.setValue(true).addOnCompleteListener(t -> {
            if (done != null) done.run();
        });
    }

    private static void ensureConversationExists(@NonNull Context context,
                                                 @NonNull String conversationId,
                                                 @Nullable String reportId,
                                                 @Nullable String reportTitle,
                                                 @NonNull String requesterUid,
                                                 @Nullable String requesterAlias,
                                                 @NonNull String ownerUid,
                                                 @Nullable String ownerAlias,
                                                 @NonNull Callback callback) {
        DatabaseReference conversationRef = FirebaseManager.ref(context, CONVERSATIONS + "/" + conversationId);
        if (conversationRef == null) {
            callback.onFailure(FirebaseManager.setupState(context));
            return;
        }
        conversationRef.get().addOnCompleteListener(existingTask -> {
            if (existingTask.isSuccessful() && existingTask.getResult() != null && existingTask.getResult().exists()) {
                DataSnapshot existing = existingTask.getResult();
                String uidA = existing.child("uidA").getValue(String.class);
                String uidB = existing.child("uidB").getValue(String.class);
                if (!ownerUid.equals(uidA) || !requesterUid.equals(uidB)) {
                    callback.onFailure("Conversation mismatch.");
                    return;
                }
                writeConversationIndexes(context, conversationId, ownerUid, requesterUid, callback);
                return;
            }

            Map<String, Object> conversation = new HashMap<>();
            conversation.put("reportId", reportId == null ? "" : reportId);
            conversation.put("reportTitle", reportTitle == null ? "" : reportTitle);
            conversation.put("uidA", ownerUid);
            conversation.put("uidB", requesterUid);
            conversation.put("aliasA", ownerAlias == null ? "" : ownerAlias);
            conversation.put("aliasB", requesterAlias == null ? "" : requesterAlias);
            conversation.put("status", "OPEN");
            conversation.put("lastMessage", "");
            conversation.put("lastMessageAt", 0L);
            conversation.put("createdAt", ServerValue.TIMESTAMP);
            Map<String, Object> participants = new HashMap<>();
            participants.put(ownerUid, true);
            participants.put(requesterUid, true);
            conversation.put("participants", participants);

            conversationRef.setValue(conversation).addOnCompleteListener(writeTask -> {
                if (!writeTask.isSuccessful()) {
                    // Check once whether a concurrent write already created the conversation.
                    conversationRef.get().addOnCompleteListener(retryCheck -> {
                        if (retryCheck.isSuccessful() && retryCheck.getResult() != null && retryCheck.getResult().exists()) {
                            writeConversationIndexes(context, conversationId, ownerUid, requesterUid, callback);
                        } else {
                            callback.onFailure(describe(writeTask.getException()));
                        }
                    });
                    return;
                }
                writeConversationIndexes(context, conversationId, ownerUid, requesterUid, callback);
            });
        });
    }

    private static void writeConversationIndexes(@NonNull Context context,
                                                 @NonNull String conversationId,
                                                 @NonNull String ownerUid,
                                                 @NonNull String requesterUid,
                                                 @NonNull Callback callback) {
        DatabaseReference ownerIndex = FirebaseManager.ref(context,
                USER_CONVERSATIONS + "/" + ownerUid + "/" + conversationId);
        if (ownerIndex == null) {
            callback.onSuccess();
            return;
        }
        ownerIndex.setValue(true).addOnCompleteListener(ownerTask -> {
            if (!ownerTask.isSuccessful()) {
                callback.onFailure("Conversation created, but index update failed. Please retry.");
                return;
            }
            DatabaseReference requesterIndex = FirebaseManager.ref(context,
                    USER_CONVERSATIONS + "/" + requesterUid + "/" + conversationId);
            if (requesterIndex == null) {
                callback.onSuccess();
                return;
            }
            requesterIndex.setValue(true).addOnCompleteListener(reqTask -> {
                if (!reqTask.isSuccessful()) {
                    android.util.Log.w("ReClaimChat",
                            "Requester userConversations index write rejected; requester will sync on inbox open.",
                            reqTask.getException());
                }
                callback.onSuccess();
            });
        });
    }

    public static void cancelRequest(@NonNull Context context,
                                    @NonNull String requestId,
                                    @NonNull Callback callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            callback.onFailure("You must be signed in.");
            return;
        }
        String authUid = user.getUid();
        DatabaseReference requestRef = FirebaseManager.ref(context, CHAT_REQUESTS + "/" + requestId);
        if (requestRef == null) {
            callback.onFailure(FirebaseManager.setupState(context));
            return;
        }
        requestRef.get().addOnCompleteListener(task -> {
            if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                callback.onFailure("That request no longer exists.");
                return;
            }
            DataSnapshot snapshot = task.getResult();
            String status = snapshot.child("status").getValue(String.class);
            if (!"PENDING".equalsIgnoreCase(status)) {
                callback.onFailure("That request has already been answered.");
                return;
            }
            String requesterUid = snapshot.child("requesterUid").getValue(String.class);
            String ownerUid = snapshot.child("ownerUid").getValue(String.class);
            if (requesterUid == null || requesterUid.trim().isEmpty()
                    || ownerUid == null || ownerUid.trim().isEmpty()
                    || requesterUid.equals(ownerUid)) {
                callback.onFailure("Malformed request.");
                return;
            }
            if (!authUid.equals(requesterUid)) {
                callback.onFailure("Not allowed.");
                return;
            }
            requestRef.child("status").setValue("CANCELLED")
                    .addOnCompleteListener(t -> {
                        if (t.isSuccessful()) {
                            callback.onSuccess();
                        } else {
                            callback.onFailure(describe(t.getException()));
                        }
                    });
        });
    }

    @Nullable
    public static Subscription observeRequests(@NonNull Context context,
                                              @NonNull String uid,
                                              @NonNull RequestListCallback callback) {
        DatabaseReference indexRef = FirebaseManager.ref(context, USER_CHAT_REQUESTS + "/" + uid);
        if (indexRef == null) {
            callback.onError(FirebaseManager.setupState(context));
            return null;
        }
        final Map<String, ChatRequest> requests = new HashMap<>();
        final Subscription[] holder = new Subscription[1];
        ChildEventListener indexListener = new ChildEventListener() {
            @Override
            public void onChildAdded(@NonNull DataSnapshot snapshot, String previousChildName) {
                String key = snapshot.getKey();
                if (key == null) {
                    return;
                }
                DatabaseReference requestRef = FirebaseManager.ref(context, CHAT_REQUESTS + "/" + key);
                if (requestRef == null) {
                    return;
                }
                ValueEventListener listener = new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                        if (!dataSnapshot.exists()) {
                            requests.remove(key);
                        } else {
                            ChatRequest request = parseRequest(dataSnapshot);
                            if (request != null) {
                                requests.put(key, request);
                            }
                        }
                        callback.onData(ChatRequest.sort(new ArrayList<>(requests.values())));
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onError(error.getMessage() == null ? "Request load failed." : error.getMessage());
                    }
                };
                holder[0].attach(key, requestRef, listener);
            }

            @Override
            public void onChildChanged(@NonNull DataSnapshot snapshot, String previousChildName) {
                // The per-child listener already handles content changes.
            }

            @Override
            public void onChildRemoved(@NonNull DataSnapshot snapshot) {
                String key = snapshot.getKey();
                if (key == null) {
                    return;
                }
                holder[0].detach(key);
                requests.remove(key);
                callback.onData(ChatRequest.sort(new ArrayList<>(requests.values())));
            }

            @Override
            public void onChildMoved(@NonNull DataSnapshot snapshot, String previousChildName) {
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onError(error.getMessage() == null ? "Request index failed." : error.getMessage());
            }
        };
        holder[0] = new Subscription(indexRef, indexListener);
        indexRef.addChildEventListener(indexListener);
        return holder[0];
    }

    // ================================================================
    // Conversations
    // ================================================================

    @Nullable
    public static Subscription observeConversations(@NonNull Context context,
                                                    @NonNull String uid,
                                                    @NonNull ConversationListCallback callback) {
        DatabaseReference indexRef = FirebaseManager.ref(context, USER_CONVERSATIONS + "/" + uid);
        if (indexRef == null) {
            callback.onError(FirebaseManager.setupState(context));
            return null;
        }
        final Map<String, Conversation> conversations = new HashMap<>();
        final Subscription[] holder = new Subscription[1];
        ChildEventListener indexListener = new ChildEventListener() {
            @Override
            public void onChildAdded(@NonNull DataSnapshot snapshot, String previousChildName) {
                String key = snapshot.getKey();
                if (key == null) {
                    return;
                }
                DatabaseReference ref = FirebaseManager.ref(context, CONVERSATIONS + "/" + key);
                if (ref == null) {
                    return;
                }
                ValueEventListener listener = new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                        if (!dataSnapshot.exists()) {
                            conversations.remove(key);
                        } else {
                            Conversation conversation = parseConversation(dataSnapshot);
                            if (conversation != null) {
                                conversations.put(key, conversation);
                            }
                        }
                        callback.onData(Conversation.sort(new ArrayList<>(conversations.values())));
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onError(error.getMessage() == null ? "Conversation load failed." : error.getMessage());
                    }
                };
                holder[0].attach(key, ref, listener);
            }

            @Override
            public void onChildChanged(@NonNull DataSnapshot snapshot, String previousChildName) {
            }

            @Override
            public void onChildRemoved(@NonNull DataSnapshot snapshot) {
                String key = snapshot.getKey();
                if (key == null) {
                    return;
                }
                holder[0].detach(key);
                conversations.remove(key);
                callback.onData(Conversation.sort(new ArrayList<>(conversations.values())));
            }

            @Override
            public void onChildMoved(@NonNull DataSnapshot snapshot, String previousChildName) {
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onError(error.getMessage() == null ? "Conversation index failed." : error.getMessage());
            }
        };
        holder[0] = new Subscription(indexRef, indexListener);
        indexRef.addChildEventListener(indexListener);
        return holder[0];
    }

    @Nullable
    public static ConversationSubscription loadConversation(@NonNull Context context,
                                                          @NonNull String conversationId,
                                                          @NonNull ConversationCallback callback) {
        DatabaseReference ref = FirebaseManager.ref(context, CONVERSATIONS + "/" + conversationId);
        if (ref == null) {
            callback.onError(FirebaseManager.setupState(context));
            return null;
        }
        try {
            ref.keepSynced(true);
        } catch (RuntimeException ignored) {
            // Safe fallback if persistence isn't active.
        }
        final ConversationSubscription[] holder = new ConversationSubscription[1];
        ValueEventListener listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (holder[0] != null && holder[0].isCancelled()) {
                    return;
                }
                if (!snapshot.exists()) {
                    // Persistence cache can emit an empty snapshot before server sync finishes;
                    // verify with a direct read before treating the conversation as missing.
                    ref.get().addOnCompleteListener(serverTask -> {
                        if (holder[0] != null && holder[0].isCancelled()) {
                            return;
                        }
                        if (!serverTask.isSuccessful()) {
                            Exception ex = serverTask.getException();
                            callback.onError(ex == null || ex.getLocalizedMessage() == null
                                    ? "Conversation load failed."
                                    : ex.getLocalizedMessage());
                            return;
                        }
                        DataSnapshot verified = serverTask.getResult();
                        if (verified == null || !verified.exists()) {
                            callback.onMissing();
                            return;
                        }
                        Conversation conversation = parseConversation(verified);
                        if (conversation == null) {
                            callback.onMissing();
                        } else {
                            callback.onData(conversation);
                        }
                    });
                } else {
                    Conversation conversation = parseConversation(snapshot);
                    if (conversation == null) {
                        callback.onMissing();
                    } else {
                        callback.onData(conversation);
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onError(error.getMessage() == null ? "Conversation load failed." : error.getMessage());
            }
        };
        holder[0] = new ConversationSubscription(ref, listener);
        ref.addValueEventListener(listener);
        return holder[0];
    }

    // ================================================================
    // Messages
    // ================================================================

    @Nullable
    public static MessageSubscription observeMessages(@NonNull Context context,
                                                      @NonNull String conversationId,
                                                      @NonNull MessageListCallback callback) {
        DatabaseReference ref = FirebaseManager.ref(context, CONVERSATIONS + "/" + conversationId + "/messages");
        if (ref == null) {
            callback.onError(FirebaseManager.setupState(context));
            return null;
        }
        try {
            ref.keepSynced(true);
        } catch (RuntimeException ignored) {
        }
        final List<Message> messages = new ArrayList<>();
        ChildEventListener listener = new ChildEventListener() {
            @Override
            public void onChildAdded(@NonNull DataSnapshot snapshot, String previousChildName) {
                Message message = parseMessage(snapshot);
                if (message != null) {
                    boolean replaced = false;
                    for (int i = 0; i < messages.size(); i++) {
                        if (messages.get(i).id.equals(message.id)) {
                            messages.set(i, message);
                            replaced = true;
                            break;
                        }
                    }
                    if (!replaced) {
                        messages.add(message);
                    }
                    sortMessages(messages);
                    callback.onData(new ArrayList<>(messages));
                }
            }

            @Override
            public void onChildChanged(@NonNull DataSnapshot snapshot, String previousChildName) {
                Message updated = parseMessage(snapshot);
                if (updated == null) {
                    return;
                }
                boolean found = false;
                for (int i = 0; i < messages.size(); i++) {
                    if (messages.get(i).id.equals(updated.id)) {
                        messages.set(i, updated);
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    messages.add(updated);
                }
                sortMessages(messages);
                callback.onData(new ArrayList<>(messages));
            }

            @Override
            public void onChildRemoved(@NonNull DataSnapshot snapshot) {
                String key = snapshot.getKey();
                messages.removeIf(m -> key != null && key.equals(m.id));
                callback.onData(new ArrayList<>(messages));
            }

            @Override
            public void onChildMoved(@NonNull DataSnapshot snapshot, String previousChildName) {
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onError(error.getMessage() == null ? "Message load failed." : error.getMessage());
            }
        };
        ref.addChildEventListener(listener);
        return new MessageSubscription(ref, listener);
    }

    private static void sortMessages(@NonNull List<Message> messages) {
        messages.sort((a, b) -> {
            int cmp = Long.compare(a.sentAt, b.sentAt);
            if (cmp != 0) return cmp;
            return a.id == null ? (b.id == null ? 0 : -1) : (b.id == null ? 1 : a.id.compareTo(b.id));
        });
    }

    public static void sendMessage(@NonNull Context context,
                                  @NonNull String conversationId,
                                  @NonNull String senderUid,
                                  @NonNull String text,
                                  @NonNull Callback callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            callback.onFailure("You must be signed in.");
            return;
        }
        String authUid = user.getUid();
        if (senderUid != null && !senderUid.trim().isEmpty() && !senderUid.equals(authUid)) {
            callback.onFailure("Not allowed.");
            return;
        }
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty()) {
            callback.onFailure("Message cannot be empty.");
            return;
        }
        if (trimmed.length() > 1000) {
            callback.onFailure("Message is too long.");
            return;
        }
        DatabaseReference conversationRef = FirebaseManager.ref(context, CONVERSATIONS + "/" + conversationId);
        if (conversationRef == null) {
            callback.onFailure(FirebaseManager.setupState(context));
            return;
        }
        conversationRef.get().addOnCompleteListener(task -> {
            if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                callback.onFailure("Conversation not found.");
                return;
            }
            DataSnapshot snap = task.getResult();
            String uidA = snap.child("uidA").getValue(String.class);
            String uidB = snap.child("uidB").getValue(String.class);
            String status = snap.child("status").getValue(String.class);
            if (uidA == null || uidB == null || uidA.equals(uidB)) {
                callback.onFailure("Invalid conversation.");
                return;
            }
            if (!authUid.equals(uidA) && !authUid.equals(uidB)) {
                callback.onFailure("Not allowed.");
                return;
            }
            if (!"OPEN".equalsIgnoreCase(status)) {
                callback.onFailure("Conversation is closed.");
                return;
            }
            DatabaseReference messages = FirebaseManager.ref(context,
                    CONVERSATIONS + "/" + conversationId + "/messages");
            if (messages == null) {
                callback.onFailure(FirebaseManager.setupState(context));
                return;
            }
            String key = messages.push().getKey();
            if (key == null) {
                callback.onFailure("Could not send the message. Try again.");
                return;
            }
            Map<String, Object> values = new HashMap<>();
            values.put("messageId", key);
            values.put("senderUid", authUid);
            values.put("text", trimmed);
            values.put("sentAt", ServerValue.TIMESTAMP);
            values.put("messageType", "TEXT");
            values.put("readAt", null);

            messages.child(key).setValue(values).addOnCompleteListener(t2 -> {
                if (!t2.isSuccessful()) {
                    callback.onFailure(describe(t2.getException()));
                    return;
                }
                DatabaseReference conversation = FirebaseManager.ref(context, CONVERSATIONS + "/" + conversationId);
                if (conversation != null) {
                    conversation.child("lastMessage").setValue(trimmed.length() > 120
                            ? trimmed.substring(0, 117) + "\u2026"
                            : trimmed);
                    conversation.child("lastMessageAt").setValue(ServerValue.TIMESTAMP);
                }
                callback.onSuccess();
            });
        });
    }

    public static void closeConversation(@NonNull Context context,
                                         @NonNull String conversationId,
                                         @NonNull Callback callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            callback.onFailure("You must be signed in.");
            return;
        }
        String authUid = user.getUid();
        DatabaseReference ref = FirebaseManager.ref(context, CONVERSATIONS + "/" + conversationId);
        if (ref == null) {
            callback.onFailure(FirebaseManager.setupState(context));
            return;
        }
        ref.get().addOnCompleteListener(task -> {
            if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                callback.onFailure("Conversation not found.");
                return;
            }
            DataSnapshot snapshot = task.getResult();
            String uidA = snapshot.child("uidA").getValue(String.class);
            String uidB = snapshot.child("uidB").getValue(String.class);
            String status = snapshot.child("status").getValue(String.class);
            if (uidA == null || uidA.trim().isEmpty() || uidB == null || uidB.trim().isEmpty() || uidA.equals(uidB)) {
                callback.onFailure("Invalid conversation.");
                return;
            }
            if (!authUid.equals(uidA) && !authUid.equals(uidB)) {
                callback.onFailure("Not allowed.");
                return;
            }
            if (!"OPEN".equalsIgnoreCase(status)) {
                callback.onFailure("Conversation is already closed.");
                return;
            }
            ref.child("status").setValue("CLOSED").addOnCompleteListener(t -> {
                if (t.isSuccessful()) {
                    callback.onSuccess();
                } else {
                    callback.onFailure(describe(t.getException()));
                }
            });
        });
    }

    public static void markRead(@NonNull Context context,
                                @NonNull String conversationId,
                                @NonNull String uid) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            return;
        }
        String authUid = user.getUid();
        if (uid == null || uid.trim().isEmpty() || !uid.equals(authUid)) {
            return;
        }
        DatabaseReference conversationRef = FirebaseManager.ref(context, CONVERSATIONS + "/" + conversationId);
        if (conversationRef == null) {
            return;
        }
        conversationRef.get().addOnCompleteListener(task -> {
            if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                return;
            }
            DataSnapshot snapshot = task.getResult();
            String uidA = snapshot.child("uidA").getValue(String.class);
            String uidB = snapshot.child("uidB").getValue(String.class);
            if (uidA == null || uidA.trim().isEmpty() || uidB == null || uidB.trim().isEmpty() || uidA.equals(uidB)) {
                return;
            }
            if (!authUid.equals(uidA) && !authUid.equals(uidB)) {
                return;
            }
            DatabaseReference ref = FirebaseManager.ref(context,
                    CONVERSATIONS + "/" + conversationId + "/reads/" + authUid);
            if (ref != null) {
                ref.setValue(ServerValue.TIMESTAMP);
            }
        });
    }

    // ================================================================
    // Blocking
    // ================================================================

    public static void blockUser(@NonNull Context context,
                                 @NonNull String blockerUid,
                                 @NonNull String blockedUid,
                                 @NonNull Callback callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            callback.onFailure("You must be signed in.");
            return;
        }
        String authUid = user.getUid();
        if (blockerUid == null || blockerUid.trim().isEmpty() || !blockerUid.equals(authUid)) {
            callback.onFailure("Not allowed.");
            return;
        }
        if (blockedUid == null || blockedUid.trim().isEmpty()) {
            callback.onFailure("Invalid user.");
            return;
        }
        if (blockedUid.equals(authUid)) {
            callback.onFailure("You cannot block yourself.");
            return;
        }
        DatabaseReference ref = FirebaseManager.ref(context, BLOCKS + "/" + authUid + "/" + blockedUid);
        if (ref == null) {
            callback.onFailure(FirebaseManager.setupState(context));
            return;
        }
        ref.setValue(true).addOnCompleteListener(t -> {
            if (t.isSuccessful()) {
                callback.onSuccess();
            } else {
                callback.onFailure(describe(t.getException()));
            }
        });
    }

    public static void unblockUser(@NonNull Context context,
                                   @NonNull String blockerUid,
                                   @NonNull String blockedUid,
                                   @NonNull Callback callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            callback.onFailure("You must be signed in.");
            return;
        }
        String authUid = user.getUid();
        if (blockerUid == null || blockerUid.trim().isEmpty() || !blockerUid.equals(authUid)) {
            callback.onFailure("Not allowed.");
            return;
        }
        if (blockedUid == null || blockedUid.trim().isEmpty() || blockedUid.equals(authUid)) {
            callback.onFailure("Invalid user.");
            return;
        }
        DatabaseReference ref = FirebaseManager.ref(context, BLOCKS + "/" + authUid + "/" + blockedUid);
        if (ref == null) {
            callback.onFailure(FirebaseManager.setupState(context));
            return;
        }
        ref.removeValue().addOnCompleteListener(t -> {
            if (t.isSuccessful()) {
                callback.onSuccess();
            } else {
                callback.onFailure(describe(t.getException()));
            }
        });
    }

    public static void isBlockedEitherWay(@NonNull Context context,
                                          @NonNull String uidA,
                                          @NonNull String uidB,
                                          @NonNull BooleanCallback callback) {
        DatabaseReference refA = FirebaseManager.ref(context, BLOCKS + "/" + uidA + "/" + uidB);
        if (refA == null) {
            callback.onResult(false);
            return;
        }
        refA.get().addOnCompleteListener(taskA -> {
            boolean blocked = taskA.isSuccessful() && taskA.getResult() != null
                    && Boolean.TRUE.equals(taskA.getResult().getValue(Boolean.class));
            if (blocked) {
                callback.onResult(true);
                return;
            }
            DatabaseReference refB = FirebaseManager.ref(context, BLOCKS + "/" + uidB + "/" + uidA);
            if (refB == null) {
                callback.onResult(false);
                return;
            }
            refB.get().addOnCompleteListener(taskB -> {
                boolean blocked2 = taskB.isSuccessful() && taskB.getResult() != null
                        && Boolean.TRUE.equals(taskB.getResult().getValue(Boolean.class));
                callback.onResult(blocked2);
            });
        });
    }

    public static void reportAbuse(@NonNull Context context,
                                   @NonNull String reporterUid,
                                   @NonNull String reportedUid,
                                   @Nullable String conversationId,
                                   @NonNull String reason,
                                   @NonNull Callback callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            callback.onFailure("You must be signed in.");
            return;
        }
        String authUid = user.getUid();
        if (reporterUid == null || reporterUid.trim().isEmpty() || !reporterUid.equals(authUid)) {
            callback.onFailure("Not allowed.");
            return;
        }
        if (reportedUid == null || reportedUid.trim().isEmpty() || reportedUid.equals(authUid)) {
            callback.onFailure("Invalid reported user.");
            return;
        }
        if (conversationId == null || conversationId.trim().isEmpty()) {
            callback.onFailure("Invalid conversation.");
            return;
        }
        String trimmedReason = reason == null ? "" : reason.trim();
        if (trimmedReason.isEmpty() || trimmedReason.length() > 1000) {
            callback.onFailure("Invalid reason.");
            return;
        }
        DatabaseReference conversationRef = FirebaseManager.ref(context, CONVERSATIONS + "/" + conversationId);
        if (conversationRef == null) {
            callback.onFailure(FirebaseManager.setupState(context));
            return;
        }
        conversationRef.get().addOnCompleteListener(task -> {
            if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                callback.onFailure("Conversation not found.");
                return;
            }
            DataSnapshot snapshot = task.getResult();
            String uidA = snapshot.child("uidA").getValue(String.class);
            String uidB = snapshot.child("uidB").getValue(String.class);
            if (uidA == null || uidA.trim().isEmpty() || uidB == null || uidB.trim().isEmpty() || uidA.equals(uidB)) {
                callback.onFailure("Invalid conversation.");
                return;
            }
            if (!authUid.equals(uidA) && !authUid.equals(uidB)) {
                callback.onFailure("Not allowed.");
                return;
            }
            String otherUid = authUid.equals(uidA) ? uidB : uidA;
            if (!reportedUid.equals(otherUid)) {
                callback.onFailure("Reported user mismatch.");
                return;
            }
            DatabaseReference ref = FirebaseManager.ref(context, ABUSE_REPORTS);
            if (ref == null) {
                callback.onFailure(FirebaseManager.setupState(context));
                return;
            }
            String key = ref.push().getKey();
            if (key == null) {
                callback.onFailure("Could not submit the report. Try again.");
                return;
            }
            Map<String, Object> values = new HashMap<>();
            values.put("abuseReportId", key);
            values.put("reporterUid", authUid);
            values.put("reportedUid", reportedUid);
            values.put("conversationId", conversationId);
            values.put("reason", trimmedReason);
            values.put("createdAt", ServerValue.TIMESTAMP);
            values.put("status", "OPEN");
            ref.child(key).setValue(values).addOnCompleteListener(t -> {
                if (t.isSuccessful()) {
                    callback.onSuccess();
                } else {
                    callback.onFailure(describe(t.getException()));
                }
            });
        });
    }

    // ================================================================
    // Parsing
    // ================================================================

    @Nullable
    private static ChatRequest parseRequest(@NonNull DataSnapshot snapshot) {
        ChatRequest request = new ChatRequest();
        request.id = snapshot.getKey();
        request.reportId = snapshot.child("reportId").getValue(String.class);
        request.reportTitle = snapshot.child("reportTitle").getValue(String.class);
        request.requesterUid = snapshot.child("requesterUid").getValue(String.class);
        request.requesterAlias = snapshot.child("requesterAlias").getValue(String.class);
        request.ownerUid = snapshot.child("ownerUid").getValue(String.class);
        request.ownerAlias = snapshot.child("ownerAlias").getValue(String.class);
        request.status = snapshot.child("status").getValue(String.class);
        request.introMessage = snapshot.child("introMessage").getValue(String.class);
        request.conversationId = snapshot.child("conversationId").getValue(String.class);
        if (request.conversationId == null || request.conversationId.trim().isEmpty()) {
            request.conversationId = request.id;
        }
        Long createdAt = snapshot.child("createdAt").getValue(Long.class);
        request.createdAt = createdAt == null ? 0L : createdAt;
        if (request.id == null || request.requesterUid == null || request.ownerUid == null) {
            return null;
        }
        if (request.status == null) {
            request.status = "PENDING";
        }
        return request;
    }

    @Nullable
    private static Conversation parseConversation(@NonNull DataSnapshot snapshot) {
        Conversation conversation = new Conversation();
        conversation.id = snapshot.getKey();
        conversation.reportId = snapshot.child("reportId").getValue(String.class);
        conversation.reportTitle = snapshot.child("reportTitle").getValue(String.class);
        conversation.uidA = snapshot.child("uidA").getValue(String.class);
        conversation.uidB = snapshot.child("uidB").getValue(String.class);
        conversation.aliasA = snapshot.child("aliasA").getValue(String.class);
        conversation.aliasB = snapshot.child("aliasB").getValue(String.class);
        conversation.status = snapshot.child("status").getValue(String.class);
        conversation.lastMessage = snapshot.child("lastMessage").getValue(String.class);
        Long lastMessageAt = snapshot.child("lastMessageAt").getValue(Long.class);
        conversation.lastMessageAt = lastMessageAt == null ? 0L : lastMessageAt;
        Long createdAt = snapshot.child("createdAt").getValue(Long.class);
        conversation.createdAt = createdAt == null ? 0L : createdAt;
        if (conversation.id == null || conversation.uidA == null || conversation.uidB == null) {
            return null;
        }
        if (conversation.status == null) {
            conversation.status = "OPEN";
        }
        return conversation;
    }

    @Nullable
    private static Message parseMessage(@NonNull DataSnapshot snapshot) {
        Message message = new Message();
        message.id = snapshot.getKey();
        message.senderUid = snapshot.child("senderUid").getValue(String.class);
        message.text = snapshot.child("text").getValue(String.class);
        message.messageType = snapshot.child("messageType").getValue(String.class);
        Long sentAt = snapshot.child("sentAt").getValue(Long.class);
        message.sentAt = sentAt == null ? 0L : sentAt;
        Long readAt = snapshot.child("readAt").getValue(Long.class);
        message.readAt = readAt == null ? 0L : readAt;
        if (message.id == null || message.senderUid == null) {
            return null;
        }
        if (message.messageType == null) {
            message.messageType = "TEXT";
        }
        return message;
    }

    @NonNull
    private static String describe(@Nullable Exception exception) {
        if (exception == null) {
            return "Something went wrong. Please try again.";
        }
        String message = exception.getLocalizedMessage();
        return message == null || message.isEmpty()
                ? "The request failed. Please try again."
                : message;
    }
}
