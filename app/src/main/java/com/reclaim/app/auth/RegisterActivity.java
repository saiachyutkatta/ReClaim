package com.reclaim.app.auth;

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

public class RegisterActivity extends AppCompatActivity {

    private TextInputLayout aliasLayout;
    private TextInputLayout emailLayout;
    private TextInputLayout passwordLayout;
    private TextInputLayout confirmLayout;
    private TextInputEditText aliasInput;
    private TextInputEditText emailInput;
    private TextInputEditText passwordInput;
    private TextInputEditText confirmInput;
    private TextView errorText;
    private MaterialButton submitButton;
    private ProgressBar progressBar;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);
        applyEdgeToEdgeInsets();

        aliasLayout = findViewById(R.id.register_alias_layout);
        emailLayout = findViewById(R.id.register_email_layout);
        passwordLayout = findViewById(R.id.register_password_layout);
        confirmLayout = findViewById(R.id.register_confirm_layout);
        aliasInput = findViewById(R.id.register_alias);
        emailInput = findViewById(R.id.register_email);
        passwordInput = findViewById(R.id.register_password);
        confirmInput = findViewById(R.id.register_confirm);
        errorText = findViewById(R.id.register_error);
        submitButton = findViewById(R.id.register_submit);
        progressBar = findViewById(R.id.register_progress);

        submitButton.setEnabled(true);
        UiAnimations.applyPressFeedback(submitButton, 0.97f);
        UiAnimations.animateEntranceStagger(findViewById(R.id.register_sheet));

        submitButton.setOnClickListener(v -> attemptRegister());
        findViewById(R.id.register_close).setOnClickListener(v -> finish());
        findViewById(R.id.register_signin).setOnClickListener(v -> {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });
    }

    private void applyEdgeToEdgeInsets() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        View root = findViewById(R.id.register_root);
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

    private void attemptRegister() {
        String alias = text(aliasInput);
        String email = text(emailInput);
        String password = text(passwordInput);
        String confirm = text(confirmInput);
        errorText.setVisibility(View.GONE);

        boolean ok = true;
        if (alias.length() < 2 || alias.length() > 24) {
            aliasLayout.setError(getString(R.string.auth_required_alias));
            ok = false;
        } else {
            aliasLayout.setError(null);
        }
        if (email.isEmpty()) {
            emailLayout.setError(getString(R.string.auth_required_email));
            ok = false;
        } else {
            emailLayout.setError(null);
        }
        if (password.length() < 6) {
            passwordLayout.setError(getString(R.string.auth_password_short));
            ok = false;
        } else {
            passwordLayout.setError(null);
        }
        if (!password.equals(confirm)) {
            confirmLayout.setError(getString(R.string.auth_password_mismatch));
            ok = false;
        } else {
            confirmLayout.setError(null);
        }
        if (!ok) {
            return;
        }

        submitButton.setEnabled(false);
        progressBar.setVisibility(View.VISIBLE);
        AuthManager.get(this).register(email, password, alias, new AuthManager.Result() {
            @Override
            public void onSuccess() {
                submitButton.setEnabled(true);
                progressBar.setVisibility(View.GONE);
                Toast.makeText(RegisterActivity.this,
                        getString(R.string.auth_welcome, alias),
                        Toast.LENGTH_SHORT).show();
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

    @NonNull
    private static String text(@Nullable EditText input) {
        return input == null || input.getText() == null
                ? ""
                : input.getText().toString().trim();
    }
}
