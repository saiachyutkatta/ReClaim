package com.reclaim.app.chat;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.tabs.TabLayout;
import com.reclaim.app.R;
import com.reclaim.app.auth.AuthManager;
import com.reclaim.app.auth.LoginActivity;
import com.reclaim.app.util.UiAnimations;

import java.util.List;

public class ChatInboxActivity extends AppCompatActivity {

    public static Intent newIntent(@NonNull Context context) {
        return new Intent(context, ChatInboxActivity.class);
    }

    private TabLayout tabs;
    private View conversationsContainer;
    private View requestsContainer;
    private RecyclerView conversationsList;
    private RecyclerView requestsList;
    private View conversationsEmpty;
    private View requestsEmpty;
    private View signInPrompt;

    private ConversationAdapter conversationAdapter;
    private ChatRequestAdapter requestAdapter;
    private ChatRepository.Subscription requestsSubscription;
    private ChatRepository.Subscription conversationsSubscription;
    private String boundUid;

    private final ActivityResultLauncher<Intent> signInLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                String uid = AuthManager.get(this).currentUid();
                if (uid != null && !uid.equals(boundUid)) {
                    bindInboxForUser(uid);
                }
            });

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat_inbox);
        applyEdgeToEdgeInsets();

        tabs = findViewById(R.id.chat_tabs);
        conversationsContainer = findViewById(R.id.chat_conversations_container);
        requestsContainer = findViewById(R.id.chat_requests_container);
        conversationsList = findViewById(R.id.chat_conversations_list);
        requestsList = findViewById(R.id.chat_requests_list);
        conversationsEmpty = findViewById(R.id.chat_conversations_empty);
        requestsEmpty = findViewById(R.id.chat_requests_empty);
        signInPrompt = findViewById(R.id.chat_signin_prompt);

        findViewById(R.id.chat_inbox_close).setOnClickListener(v -> finish());
        View signInBtn = findViewById(R.id.chat_signin_button);
        UiAnimations.applyPressFeedback(signInBtn, 0.96f);
        signInBtn.setOnClickListener(v ->
                signInLauncher.launch(new Intent(this, LoginActivity.class)));

        conversationsList.setLayoutManager(new LinearLayoutManager(this));
        requestsList.setLayoutManager(new LinearLayoutManager(this));

        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                showTab(tab.getPosition());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        String uid = AuthManager.get(this).currentUid();
        if (uid == null) {
            showSignedOut();
            return;
        }
        bindInboxForUser(uid);
    }

    private void bindInboxForUser(@NonNull String uid) {
        if (requestsSubscription != null) {
            requestsSubscription.cancel();
            requestsSubscription = null;
        }
        if (conversationsSubscription != null) {
            conversationsSubscription.cancel();
            conversationsSubscription = null;
        }
        boundUid = uid;
        signInPrompt.setVisibility(View.GONE);
        tabs.setVisibility(View.VISIBLE);

        conversationAdapter = new ConversationAdapter(uid, this::openChat);
        requestAdapter = new ChatRequestAdapter(uid, new ChatRequestAdapter.Callbacks() {
            @Override
            public void onAccept(@NonNull ChatRequest request) {
                ChatRepository.respondToRequest(ChatInboxActivity.this, request.id, true,
                        new ChatRepository.Callback() {
                            @Override
                            public void onSuccess() {
                                Toast.makeText(ChatInboxActivity.this, R.string.chat_request_accepted,
                                        Toast.LENGTH_SHORT).show();
                            }

                            @Override
                            public void onFailure(@NonNull String message) {
                                Toast.makeText(ChatInboxActivity.this, message, Toast.LENGTH_LONG).show();
                            }
                        });
            }

            @Override
            public void onDecline(@NonNull ChatRequest request) {
                ChatRepository.respondToRequest(ChatInboxActivity.this, request.id, false,
                        new ChatRepository.Callback() {
                            @Override
                            public void onSuccess() {
                                Toast.makeText(ChatInboxActivity.this, R.string.chat_declined,
                                        Toast.LENGTH_SHORT).show();
                            }

                            @Override
                            public void onFailure(@NonNull String message) {
                                Toast.makeText(ChatInboxActivity.this, message, Toast.LENGTH_LONG).show();
                            }
                        });
            }

            @Override
            public void onCancel(@NonNull ChatRequest request) {
                ChatRepository.cancelRequest(ChatInboxActivity.this, request.id,
                        new ChatRepository.Callback() {
                            @Override
                            public void onSuccess() {
                                Toast.makeText(ChatInboxActivity.this, R.string.chat_request_cancelled_done,
                                        Toast.LENGTH_SHORT).show();
                            }

                            @Override
                            public void onFailure(@NonNull String message) {
                                Toast.makeText(ChatInboxActivity.this, message, Toast.LENGTH_LONG).show();
                            }
                        });
            }

            @Override
            public void onOpenChat(@NonNull ChatRequest request) {
                ChatRepository.ensureConversationForAcceptedRequest(ChatInboxActivity.this, request,
                        new ChatRepository.Callback() {
                            @Override
                            public void onSuccess() {
                                if (isFinishing() || isDestroyed()) return;
                                String convId = (request.conversationId == null || request.conversationId.trim().isEmpty())
                                        ? request.id : request.conversationId;
                                openChatById(convId, request.otherAlias(uid), request.reportTitle);
                            }

                            @Override
                            public void onFailure(@NonNull String message) {
                                if (isFinishing() || isDestroyed()) return;
                                Toast.makeText(ChatInboxActivity.this, message, Toast.LENGTH_LONG).show();
                            }
                        });
            }
        });

        conversationsList.setAdapter(conversationAdapter);
        requestsList.setAdapter(requestAdapter);

        requestsSubscription = ChatRepository.observeRequests(this, uid, new ChatRepository.RequestListCallback() {
            @Override
            public void onData(@NonNull List<ChatRequest> requests) {
                requestAdapter.submit(requests);
                requestsEmpty.setVisibility(requests.isEmpty() ? View.VISIBLE : View.GONE);
                requestsList.setVisibility(requests.isEmpty() ? View.GONE : View.VISIBLE);
                for (ChatRequest req : requests) {
                    if (req.isAccepted()) {
                        ChatRepository.syncOwnConversationIndexIfReady(ChatInboxActivity.this, uid, req);
                    }
                }
            }

            @Override
            public void onError(@NonNull String message) {
                Toast.makeText(ChatInboxActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });

        conversationsSubscription = ChatRepository.observeConversations(this, uid,
                new ChatRepository.ConversationListCallback() {
                    @Override
                    public void onData(@NonNull List<Conversation> conversations) {
                        conversationAdapter.submit(conversations);
                        conversationsEmpty.setVisibility(conversations.isEmpty() ? View.VISIBLE : View.GONE);
                        conversationsList.setVisibility(conversations.isEmpty() ? View.GONE : View.VISIBLE);
                    }

                    @Override
                    public void onError(@NonNull String message) {
                        Toast.makeText(ChatInboxActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });

        TabLayout.Tab selected = tabs.getTabAt(tabs.getSelectedTabPosition());
        showTab(selected == null ? 0 : selected.getPosition());
    }

    private void applyEdgeToEdgeInsets() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        View root = findViewById(R.id.chat_inbox_root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        WindowInsetsControllerCompat controller =
                new WindowInsetsControllerCompat(getWindow(), root);
        controller.setAppearanceLightStatusBars(true);
        controller.setAppearanceLightNavigationBars(true);
    }

    private void showTab(int position) {
        View showing = position == 0 ? conversationsContainer : requestsContainer;
        View hiding = position == 0 ? requestsContainer : conversationsContainer;
        hiding.setVisibility(View.GONE);
        showing.setVisibility(View.VISIBLE);
        if (UiAnimations.animationsEnabled(this)) {
            showing.setAlpha(0f);
            showing.animate().alpha(1f).setDuration(180L).start();
        }
    }

    private void showSignedOut() {
        signInPrompt.setVisibility(View.VISIBLE);
        tabs.setVisibility(View.GONE);
        conversationsContainer.setVisibility(View.GONE);
        requestsContainer.setVisibility(View.GONE);
    }

    private void openChat(@NonNull Conversation conversation) {
        String uid = AuthManager.get(this).currentUid();
        if (uid == null) {
            return;
        }
        Intent intent = ChatActivity.newIntent(this, conversation.id,
                conversation.otherAlias(uid), conversation.reportTitle);
        startActivity(intent);
    }

    private void openChatById(@Nullable String conversationId,
                              @Nullable String otherAlias,
                              @Nullable String reportTitle) {
        if (conversationId == null || conversationId.isEmpty()) {
            Toast.makeText(this, R.string.chat_request_pending, Toast.LENGTH_SHORT).show();
            return;
        }
        startActivity(ChatActivity.newIntent(this, conversationId, otherAlias, reportTitle));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (requestsSubscription != null) {
            requestsSubscription.cancel();
        }
        if (conversationsSubscription != null) {
            conversationsSubscription.cancel();
        }
    }
}
