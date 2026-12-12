package com.reclaim.app.auth;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ProgressBar;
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

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.reclaim.app.R;
import com.reclaim.app.util.UiAnimations;

/**
 * Email/password sign-in. Returns {@link #RESULT_OK} on success so callers can
 * resume the action that required authentication.
 */
public class LoginActivity extends AppCompatActivity {

    public static final String EXTRA_REASON = "extra_reason";

    public static Intent newIntent(@NonNull Context context, @Nullable String reason) {
        Intent intent = new Intent(context, LoginActivity.class);
        if (reason != null) {
            intent.putExtra(EXTRA_REASON, reason);
        }
        return intent;
    }

    private TextInputLayout emailLayout;
    private TextInputLayout passwordLayout;
    private TextInputEditText emailInput;
    private TextInputEditText passwordInput;
    private TextView errorText;
    private TextView reasonText;
    private MaterialButton submitButton;
    private ProgressBar progressBar;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);
        applyEdgeToEdgeInsets();

        emailLayout = findViewById(R.id.login_email_layout);
        passwordLayout = findViewById(R.id.login_password_layout);
        emailInput = findViewById(R.id.login_email);
        passwordInput = findViewById(R.id.login_password);
        errorText = findViewById(R.id.login_error);
        reasonText = findViewById(R.id.login_reason);
        submitButton = findViewById(R.id.login_submit);
        progressBar = findViewById(R.id.login_progress);

        String reason = getIntent().getStringExtra(EXTRA_REASON);
        if (reason != null && !reason.isEmpty()) {
            reasonText.setText(reason);
            reasonText.setVisibility(View.VISIBLE);
        }

        updateSetupState();

        UiAnimations.applyPressFeedback(submitButton, 0.97f);
        UiAnimations.animateEntranceStagger(findViewById(R.id.login_sheet));

        submitButton.setOnClickListener(v -> attemptSignIn());
        findViewById(R.id.login_forgot).setOnClickListener(v -> resetPassword());
        findViewById(R.id.login_register).setOnClickListener(v ->
                startActivity(new Intent(this, RegisterActivity.class)));
        findViewById(R.id.login_close).setOnClickListener(v -> finish());
        findViewById(R.id.login_guest).setOnClickListener(v -> finish());
    }

    private void applyEdgeToEdgeInsets() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        View root = findViewById(R.id.login_root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, 0, bars.right, bars.bottom);
            return insets;
        });
        WindowInsetsControllerCompat controller =
                new WindowInsetsControllerCompat(getWindow(), root);
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(true);
    }

    private void updateSetupState() {
        submitButton.setEnabled(true);
    }

    private void attemptSignIn() {
        String email = text(emailInput);
        String password = text(passwordInput);
        errorText.setVisibility(View.GONE);

        boolean ok = true;
        if (email.isEmpty()) {
            emailLayout.setError(getString(R.string.auth_required_email));
            ok = false;
        } else {
            emailLayout.setError(null);
        }
        if (password.isEmpty()) {
            passwordLayout.setError(getString(R.string.auth_required_password));
            ok = false;
        } else {
            passwordLayout.setError(null);
        }
        if (!ok) {
            return;
        }

        submitButton.setEnabled(false);
        progressBar.setVisibility(View.VISIBLE);
        AuthManager.get(this).signIn(email, password, new AuthManager.Result() {
            @Override
            public void onSuccess() {
                submitButton.setEnabled(true);
                progressBar.setVisibility(View.GONE);
                setResult(RESULT_OK);
                finish();
            }

            @Override
            public void onFailure(@NonNull String message) {
                submitButton.setEnabled(true);
                progressBar.setVisibility(View.GONE);
                errorText.setText(message);
                UiAnimations.popIn(errorText);
            }
        });
    }

    private void resetPassword() {
        String email = text(emailInput);
        if (email.isEmpty()) {
            emailLayout.setError(getString(R.string.auth_required_email));
            return;
        }
        AuthManager.get(this).resetPassword(email, new AuthManager.Result() {
            @Override
            public void onSuccess() {
                Toast.makeText(LoginActivity.this,
                        getString(R.string.auth_reset_sent, email),
                        Toast.LENGTH_LONG).show();
            }

            @Override
            public void onFailure(@NonNull String message) {
                errorText.setText(message);
                UiAnimations.popIn(errorText);
            }
        });
    }

    @NonNull
    private static String text(@Nullable EditText input) {
        return input == null || input.getText() == null
                ? ""
                : input.getText().toString().trim();
    }
}
