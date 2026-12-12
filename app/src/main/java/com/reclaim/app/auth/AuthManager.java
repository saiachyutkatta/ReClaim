package com.reclaim.app.auth;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.reclaim.app.cloud.FirebaseManager;
import com.reclaim.app.data.ActivityRepository;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ServerValue;

import java.util.HashMap;
import java.util.Map;

/**
 * Thin, null-safe wrapper around Firebase Authentication plus the public alias
 * record in the Realtime Database.
 *
 * <p>Only the alias is ever public. Email addresses stay in the authentication
 * system and (optionally) in {@code privateProfiles/{uid}}, which is readable by
 * the owner alone.</p>
 */
public final class AuthManager {

    public interface Result {
        void onSuccess();

        void onFailure(@NonNull String message);
    }

    public interface AliasCallback {
        void onAlias(@Nullable String alias);
    }

    private static final String PREFS = "reclaim_local";
    private static final String KEY_ALIAS_PREFIX = "alias_";

    private static AuthManager instance;

    private final Context appContext;
    private final SharedPreferences prefs;
    private final ActivityRepository activityRepo;

    private AuthManager(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.activityRepo = new ActivityRepository(appContext);
    }

    @NonNull
    public static synchronized AuthManager get(@NonNull Context context) {
        if (instance == null) {
            instance = new AuthManager(context);
        }
        return instance;
    }

    // ================================================================
    // State
    // ================================================================

    public boolean isAvailable() {
        return FirebaseManager.isConfigured(appContext);
    }

    @Nullable
    public FirebaseAuth auth() {
        return FirebaseManager.auth(appContext);
    }

    @Nullable
    public FirebaseUser currentUser() {
        FirebaseAuth auth = auth();
        return auth == null ? null : auth.getCurrentUser();
    }

    public boolean isSignedIn() {
        return currentUser() != null;
    }

    @Nullable
    public String currentUid() {
        FirebaseUser user = currentUser();
        return user == null ? null : user.getUid();
    }

    /** The signed-in user's own email. Never displayed on public surfaces. */
    @Nullable
    public String currentEmail() {
        FirebaseUser user = currentUser();
        return user == null ? null : user.getEmail();
    }

    /** Aliases are cached locally so screens can render instantly after a restart. */
    @Nullable
    public String cachedAlias() {
        String uid = currentUid();
        if (uid == null) {
            return null;
        }
        return prefs.getString(KEY_ALIAS_PREFIX + uid, null);
    }

    /** Best-effort public display name: cached alias, then Firebase display name. */
    @NonNull
    public String displayName() {
        String alias = cachedAlias();
        if (!TextUtils.isEmpty(alias)) {
            return alias;
        }
        FirebaseUser user = currentUser();
        if (user != null && !TextUtils.isEmpty(user.getDisplayName())) {
            return user.getDisplayName();
        }
        return "ReClaim member";
    }

    // ================================================================
    // Sign up / sign in / reset
    // ================================================================

    public void register(@NonNull String email,
                         @NonNull String password,
                         @NonNull String alias,
                         @NonNull Result result) {
        FirebaseAuth auth = auth();
        if (auth == null) {
            result.onFailure(FirebaseManager.setupState(appContext));
            return;
        }
        auth.createUserWithEmailAndPassword(email.trim(), password)
                .addOnCompleteListener(task -> {
                    if (!task.isSuccessful() || auth.getCurrentUser() == null) {
                        result.onFailure(describe(task.getException()));
                        return;
                    }
                    FirebaseUser user = auth.getCurrentUser();
                    String uid = user.getUid();
                    prefs.edit().putString(KEY_ALIAS_PREFIX + uid, alias).apply();

                    UserProfileChangeRequest profile = new UserProfileChangeRequest.Builder()
                            .setDisplayName(alias)
                            .build();
                    user.updateProfile(profile);
                    try {
                        user.sendEmailVerification();
                    } catch (RuntimeException ignored) {
                        // Verification mail is best-effort; the account still works.
                    }

                    writePublicProfile(uid, alias, email);
                    activityRepo.log(uid, "Account", "Account created", "Registered as " + alias, uid);
                    result.onSuccess();
                });
    }

    public void signIn(@NonNull String email, @NonNull String password, @NonNull Result result) {
        FirebaseAuth auth = auth();
        if (auth == null) {
            result.onFailure(FirebaseManager.setupState(appContext));
            return;
        }
        auth.signInWithEmailAndPassword(email.trim(), password)
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful() && auth.getCurrentUser() != null) {
                        String u = auth.getCurrentUser().getUid();
                        activityRepo.log(u, "Account", "Signed in", "Signed in to ReClaim", u);
                        result.onSuccess();
                    } else {
                        result.onFailure(describe(task.getException()));
                    }
                });
    }

    public void resetPassword(@NonNull String email, @NonNull Result result) {
        FirebaseAuth auth = auth();
        if (auth == null) {
            result.onFailure(FirebaseManager.setupState(appContext));
            return;
        }
        if (TextUtils.isEmpty(email.trim())) {
            result.onFailure("Enter your email address first, then tap reset.");
            return;
        }
        auth.sendPasswordResetEmail(email.trim())
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        result.onSuccess();
                    } else {
                        result.onFailure(describe(task.getException()));
                    }
                });
    }

    public void signOut() {
        String uid = currentUid();
        FirebaseAuth auth = auth();
        if (auth != null) {
            auth.signOut();
        }
        if (uid != null) {
            activityRepo.log(uid, "Account", "Signed out", "Signed out of ReClaim", uid);
        }
    }

    public void sendEmailVerification(@NonNull Result result) {
        FirebaseUser user = currentUser();
        if (user == null) {
            result.onFailure("You are not signed in.");
            return;
        }
        if (user.isEmailVerified()) {
            result.onSuccess();
            return;
        }
        user.sendEmailVerification().addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                result.onSuccess();
            } else {
                result.onFailure(describe(task.getException()));
            }
        });
    }

    public boolean isEmailVerified() {
        FirebaseUser user = currentUser();
        return user != null && user.isEmailVerified();
    }

    // ================================================================
    // Public alias record
    // ================================================================

    private void writePublicProfile(@NonNull String uid,
                                    @NonNull String alias,
                                    @NonNull String email) {
        DatabaseReference reference = FirebaseManager.ref(appContext, "users/" + uid);
        if (reference == null) {
            return;
        }
        Map<String, Object> values = new HashMap<>();
        values.put("displayAlias", alias);
        values.put("createdAt", ServerValue.TIMESTAMP);
        values.put("accountStatus", "active");
        reference.updateChildren(values);

        // Private email mirror: owner-only per the security rules. This never
        // appears on a report card or public alias.
        DatabaseReference privateRef =
                FirebaseManager.ref(appContext, "privateProfiles/" + uid);
        if (privateRef != null) {
            Map<String, Object> privately = new HashMap<>();
            privately.put("email", email.trim());
            privateRef.updateChildren(privately);
        }
    }

    /** Reads {@code users/{uid}/displayAlias}; falls back to a neutral label. */
    public void loadAlias(@Nullable String uid, @NonNull AliasCallback callback) {
        if (TextUtils.isEmpty(uid)) {
            callback.onAlias(null);
            return;
        }
        DatabaseReference reference = FirebaseManager.ref(appContext, "users/" + uid + "/displayAlias");
        if (reference == null) {
            callback.onAlias(null);
            return;
        }
        reference.get().addOnCompleteListener(task -> {
            if (!task.isSuccessful() || task.getResult() == null) {
                callback.onAlias(null);
                return;
            }
            DataSnapshot snapshot = task.getResult();
            callback.onAlias(snapshot.getValue(String.class));
        });
    }

    /** Updates the signed-in user's public alias. */
    public void updateAlias(@NonNull String alias, @NonNull Result result) {
        String uid = currentUid();
        if (uid == null) {
            result.onFailure("You are not signed in.");
            return;
        }
        DatabaseReference reference = FirebaseManager.ref(appContext, "users/" + uid + "/displayAlias");
        if (reference == null) {
            result.onFailure(FirebaseManager.setupState(appContext));
            return;
        }
        reference.setValue(alias).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                prefs.edit().putString(KEY_ALIAS_PREFIX + uid, alias).apply();
                FirebaseUser user = currentUser();
                if (user != null) {
                    user.updateProfile(new UserProfileChangeRequest.Builder()
                            .setDisplayName(alias)
                            .build());
                }
                activityRepo.log(uid, "Account", "Profile updated", "Alias updated to " + alias, uid);
                result.onSuccess();
            } else {
                result.onFailure("Your alias could not be updated.");
            }
        });
    }

    /** Updates the signed-in user's profile image URL. */
    public void updateProfileImage(@Nullable String url, @NonNull Result result) {
        String uid = currentUid();
        if (uid == null) {
            result.onFailure("You are not signed in.");
            return;
        }
        DatabaseReference reference = FirebaseManager.ref(appContext, "users/" + uid + "/profileImageUrl");
        if (reference == null) {
            result.onFailure(FirebaseManager.setupState(appContext));
            return;
        }
        reference.setValue(url).addOnCompleteListener(task -> {
            if (task.isSuccessful()) result.onSuccess();
            else result.onFailure("Profile image could not be updated.");
        });
    }

    /** Updates the signed-in user's bio. */
    public void updateBio(@NonNull String bio, @NonNull Result result) {
        String uid = currentUid();
        if (uid == null) {
            result.onFailure("You are not signed in.");
            return;
        }
        DatabaseReference reference = FirebaseManager.ref(appContext, "users/" + uid + "/bio");
        if (reference == null) {
            result.onFailure(FirebaseManager.setupState(appContext));
            return;
        }
        reference.setValue(bio).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                result.onSuccess();
            } else {
                result.onFailure("Your bio could not be updated.");
            }
        });
    }

    /** Turns Firebase error codes into short, friendly sentences. */
    @NonNull
    public static String describe(@Nullable Exception exception) {
        if (exception == null) {
            return "Something went wrong. Please try again.";
        }
        String code = exception instanceof FirebaseAuthException
                ? ((FirebaseAuthException) exception).getErrorCode()
                : "";
        switch (code) {
            case "ERROR_INVALID_EMAIL":
                return "That email address does not look right.";
            case "ERROR_WRONG_PASSWORD":
            case "ERROR_INVALID_CREDENTIAL":
                return "The email or password is incorrect.";
            case "ERROR_USER_NOT_FOUND":
                return "No ReClaim account uses that email address.";
            case "ERROR_EMAIL_ALREADY_IN_USE":
                return "An account already exists for that email address.";
            case "ERROR_WEAK_PASSWORD":
                return "Choose a password with at least 6 characters.";
            case "ERROR_TOO_MANY_REQUESTS":
                return "Too many attempts. Please wait a minute and try again.";
            case "ERROR_NETWORK_REQUEST_FAILED":
                return "No internet connection. Check your network and try again.";
            case "ERROR_OPERATION_NOT_ALLOWED":
                return "Email/password sign-in is not enabled in the Firebase console.";
            default:
                String message = exception.getLocalizedMessage();
                return message == null || message.isEmpty()
                        ? "Sign-in failed. Please try again."
                        : message;
        }
    }
}

