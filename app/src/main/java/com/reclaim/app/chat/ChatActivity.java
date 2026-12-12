package com.reclaim.app.chat;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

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

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.reclaim.app.R;
import com.reclaim.app.auth.AuthManager;
import com.reclaim.app.util.UiAnimations;

import java.util.List;
import java.util.Locale;

public class ChatActivity extends AppCompatActivity {

    public static final String EXTRA_CONVERSATION_ID = "extra_conversation_id";
    public static final String EXTRA_OTHER_ALIAS = "extra_other_alias";
    public static final String EXTRA_REPORT_TITLE = "extra_report_title";

    public static Intent newIntent(@NonNull Context context,
                                   @NonNull String conversationId,
                                   @Nullable String otherAlias,
                                   @Nullable String reportTitle) {
        Intent intent = new Intent(context, ChatActivity.class);
        intent.putExtra(EXTRA_CONVERSATION_ID, conversationId);
        if (otherAlias != null) {
            intent.putExtra(EXTRA_OTHER_ALIAS, otherAlias);
        }
        if (reportTitle != null) {
            intent.putExtra(EXTRA_REPORT_TITLE, reportTitle);
        }
        return intent;
    }

    private String conversationId;
    private String otherAlias;
    private String reportTitle;
    private String meUid;
    private String otherUid;

    private RecyclerView messagesList;
    private MessageAdapter adapter;
    private TextInputEditText composer;
    private MaterialButton sendButton;
    private View closedBanner;
    private TextView headerAvatar;
    private TextView headerAlias;
    private TextView headerReport;
    private View moreButton;
    private View emptyState;

    private ChatRepository.MessageSubscription messageSubscription;
    private ChatRepository.ConversationSubscription conversationSubscription;
    private boolean conversationClosed = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);
        applyEdgeToEdgeInsets();

        conversationId = getIntent().getStringExtra(EXTRA_CONVERSATION_ID);
        otherAlias = getIntent().getStringExtra(EXTRA_OTHER_ALIAS);
        reportTitle = getIntent().getStringExtra(EXTRA_REPORT_TITLE);
        meUid = AuthManager.get(this).currentUid();

        if (conversationId == null || meUid == null) {
            Toast.makeText(this, R.string.auth_sign_in_required, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        messagesList = findViewById(R.id.chat_messages_list);
        composer = findViewById(R.id.chat_composer);
        sendButton = findViewById(R.id.chat_send);
        closedBanner = findViewById(R.id.chat_closed_banner);
        headerAvatar = findViewById(R.id.chat_header_avatar);
        headerAlias = findViewById(R.id.chat_header_alias);
        headerReport = findViewById(R.id.chat_header_report);
        moreButton = findViewById(R.id.chat_more);
        emptyState = findViewById(R.id.chat_empty_state);

        updateHeaderAlias(otherAlias);
        headerReport.setText(reportTitle == null || reportTitle.isEmpty()
                ? "" : getString(R.string.chat_item, reportTitle));

        LinearLayoutManager lm = new LinearLayoutManager(this);
        lm.setStackFromEnd(true);
        messagesList.setLayoutManager(lm);
        adapter = new MessageAdapter(meUid);
        messagesList.setAdapter(adapter);

        findViewById(R.id.chat_back).setOnClickListener(v -> finish());

        UiAnimations.applyPressFeedback(sendButton, 0.92f);
        sendButton.setOnClickListener(v -> sendMessage());
        composer.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                boolean enabled = s != null && s.toString().trim().length() > 0 && !conversationClosed;
                sendButton.setEnabled(enabled);
                sendButton.setAlpha(enabled ? 1f : 0.45f);
            }
        });
        sendButton.setAlpha(0.45f);

        moreButton.setOnClickListener(this::showMoreMenu);

        // Observe messages.
        messageSubscription = ChatRepository.observeMessages(this, conversationId,
                new ChatRepository.MessageListCallback() {
                    @Override
                    public void onData(@NonNull List<Message> messages) {
                        adapter.submit(messages);
                        emptyState.setVisibility(messages.isEmpty() ? View.VISIBLE : View.GONE);
                        if (!messages.isEmpty()) {
                            messagesList.scrollToPosition(messages.size() - 1);
                        }
                        ChatRepository.markRead(ChatActivity.this, conversationId, meUid);
                    }

                    @Override
                    public void onError(@NonNull String message) {
                        Toast.makeText(ChatActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });

        // Observe conversation status (closed etc.).
        if (conversationSubscription != null) {
            conversationSubscription.cancel();
        }
        conversationSubscription = ChatRepository.loadConversation(this, conversationId, new ChatRepository.ConversationCallback() {
            @Override
            public void onData(@NonNull Conversation conversation) {
                conversationClosed = !conversation.isOpen();
                closedBanner.setVisibility(conversationClosed ? View.VISIBLE : View.GONE);
                boolean canSend = !conversationClosed
                        && composer.getText() != null
                        && composer.getText().toString().trim().length() > 0;
                sendButton.setEnabled(canSend);
                sendButton.setAlpha(canSend ? 1f : 0.45f);

                if (otherAlias == null || otherAlias.isEmpty()) {
                    otherAlias = conversation.otherAlias(meUid);
                    updateHeaderAlias(otherAlias);
                }
                otherUid = conversation.otherUid(meUid);
                if (reportTitle == null || reportTitle.isEmpty()) {
                    reportTitle = conversation.reportTitle;
                    headerReport.setText(reportTitle == null || reportTitle.isEmpty()
                            ? "" : getString(R.string.chat_item, reportTitle));
                }
            }

            @Override
            public void onMissing() {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                Toast.makeText(ChatActivity.this, R.string.chat_missing_unavailable, Toast.LENGTH_LONG).show();
                finish();
            }

            @Override
            public void onError(@NonNull String message) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                sendButton.setEnabled(false);
                sendButton.setAlpha(0.45f);
                Toast.makeText(ChatActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void applyEdgeToEdgeInsets() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        View root = findViewById(R.id.chat_root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        WindowInsetsControllerCompat controller =
                new WindowInsetsControllerCompat(getWindow(), root);
        controller.setAppearanceLightStatusBars(true);
        controller.setAppearanceLightNavigationBars(true);
    }

    private void updateHeaderAlias(@Nullable String alias) {
        String clean = alias == null ? "" : alias.trim();
        headerAlias.setText(clean);
        if (headerAvatar != null) {
            headerAvatar.setText(clean.isEmpty() ? "?" : String.valueOf(clean.charAt(0)).toUpperCase(Locale.ROOT));
        }
    }

    private void sendMessage() {
        if (conversationClosed) {
            return;
        }
        String text = composer.getText() == null ? "" : composer.getText().toString().trim();
        if (text.isEmpty()) {
            return;
        }
        if (text.length() > 1000) {
            Toast.makeText(this, R.string.form_error_description, Toast.LENGTH_SHORT).show();
            return;
        }
        sendButton.setEnabled(false);
        ChatRepository.sendMessage(this, conversationId, meUid, text, new ChatRepository.Callback() {
            @Override
            public void onSuccess() {
                composer.setText("");
            }

            @Override
            public void onFailure(@NonNull String message) {
                sendButton.setEnabled(true);
                sendButton.setAlpha(1f);
                Toast.makeText(ChatActivity.this, R.string.chat_send_failed, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showMoreMenu(@NonNull View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenu().add(0, 1, 0, R.string.chat_close);
        popup.getMenu().add(0, 2, 1, getString(R.string.chat_block, otherAlias == null ? "" : otherAlias));
        popup.getMenu().add(0, 3, 2, R.string.chat_report);
        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                closeConversation();
            } else if (item.getItemId() == 2) {
                blockUser();
            } else if (item.getItemId() == 3) {
                reportAbuse();
            }
            return true;
        });
        popup.show();
    }

    private void closeConversation() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.chat_close_title)
                .setMessage(R.string.chat_close_body)
                .setPositiveButton(R.string.action_close, (d, w) ->
                        ChatRepository.closeConversation(this, conversationId,
                                new ChatRepository.Callback() {
                                    @Override
                                    public void onSuccess() {
                                        Toast.makeText(ChatActivity.this, R.string.chat_closed_done,
                                                Toast.LENGTH_SHORT).show();
                                    }

                                    @Override
                                    public void onFailure(@NonNull String message) {
                                        Toast.makeText(ChatActivity.this, message, Toast.LENGTH_LONG).show();
                                    }
                                }))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void blockUser() {
        if (otherAlias == null) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.chat_block_title, otherAlias))
                .setMessage(R.string.chat_block_body)
                .setPositiveButton(R.string.action_block, (d, w) -> {
                    ChatRepository.blockUser(this, meUid, otherUid, new ChatRepository.Callback() {
                        @Override
                        public void onSuccess() {
                            Toast.makeText(ChatActivity.this,
                                    getString(R.string.chat_block_done, otherAlias),
                                    Toast.LENGTH_SHORT).show();
                        }

                        @Override
                        public void onFailure(@NonNull String message) {
                            Toast.makeText(ChatActivity.this, message, Toast.LENGTH_LONG).show();
                        }
                    });
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void reportAbuse() {
        EditText input = new EditText(this);
        input.setHint(R.string.chat_report_body);
        input.setMinLines(3);
        input.setGravity(Gravity.TOP);
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.chat_report_title)
                .setMessage(R.string.chat_report_body)
                .setView(input)
                .setPositiveButton(R.string.action_report, (d, w) -> {
                    String reason = input.getText() == null ? "" : input.getText().toString().trim();
                    if (reason.isEmpty()) {
                        reason = "No details provided.";
                    }
                    ChatRepository.reportAbuse(this, meUid, otherUid == null ? "" : otherUid, conversationId, reason,
                            new ChatRepository.Callback() {
                                @Override
                                public void onSuccess() {
                                    Toast.makeText(ChatActivity.this, R.string.chat_report_sent,
                                            Toast.LENGTH_SHORT).show();
                                }

                                @Override
                                public void onFailure(@NonNull String message) {
                                    Toast.makeText(ChatActivity.this, message, Toast.LENGTH_LONG).show();
                                }
                            });
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (messageSubscription != null) {
            messageSubscription.cancel();
        }
        if (conversationSubscription != null) {
            conversationSubscription.cancel();
        }
    }
}
