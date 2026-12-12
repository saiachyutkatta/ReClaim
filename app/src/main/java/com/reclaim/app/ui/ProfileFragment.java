package com.reclaim.app.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.reclaim.app.AboutActivity;
import com.reclaim.app.HelpActivity;
import com.reclaim.app.PrivacyActivity;
import com.reclaim.app.R;
import com.reclaim.app.auth.AuthManager;
import com.reclaim.app.auth.LoginActivity;
import com.reclaim.app.camera.CameraActivity;
import com.reclaim.app.camera.ImageProcessor;
import com.reclaim.app.chat.ChatInboxActivity;
import com.reclaim.app.cloud.CloudinaryManager;
import com.reclaim.app.cloud.FirebaseManager;
import com.reclaim.app.util.ItemImageLoader;
import com.reclaim.app.util.UiAnimations;

import java.io.File;

public class ProfileFragment extends Fragment {
    private FirebaseAuth.AuthStateListener authStateListener;
    private boolean uploadingPhoto = false;
    private ImageView profilePhotoView;
    private ActivityResultLauncher<String> galleryLauncher;
    private ActivityResultLauncher<Intent> cameraLauncher;
    private TextView aliasView;
    private TextView bioView;
    private TextView subtitleView;
    private View statusPill;
    private TextView statusText;
    private ImageView statusIcon;
    private TextView accountTitle;
    private TextView accountSub;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        android.util.Log.e("ReClaimNav", "ProfileFragment.onCreateView");
        return inflater.inflate(R.layout.fragment_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        galleryLauncher = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri == null) return;
            File compressed = ImageProcessor.compress(requireContext(), uri);
            if (compressed == null) {
                Toast.makeText(requireContext(), "Image processing failed", Toast.LENGTH_LONG).show();
                return;
            }
            uploadFile(compressed);
        });

        cameraLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (!isAdded() || getView() == null) return;
            if (result.getResultCode() != android.app.Activity.RESULT_OK || result.getData() == null) return;
            String path = result.getData().getStringExtra(CameraActivity.EXTRA_IMAGE_PATH);
            if (path == null || path.isEmpty()) return;
            File captured = new File(path);
            if (!captured.exists()) return;
            File compressed = ImageProcessor.compress(requireContext(), Uri.fromFile(captured));
            if (compressed == null) {
                Toast.makeText(requireContext(), "Image processing failed", Toast.LENGTH_LONG).show();
                return;
            }
            uploadFile(compressed);
        });

        aliasView = view.findViewById(R.id.profile_alias_text);
        subtitleView = view.findViewById(R.id.profile_subtitle_text);
        profilePhotoView = view.findViewById(R.id.profile_photo_view);
        bioView = view.findViewById(R.id.profile_bio_text);
        statusPill = view.findViewById(R.id.profile_status_pill);
        statusText = view.findViewById(R.id.profile_status_text);
        statusIcon = view.findViewById(R.id.profile_status_icon);
        accountTitle = view.findViewById(R.id.profile_account_title);
        accountSub = view.findViewById(R.id.profile_account_sub);

        refreshAccountHeader();
        loadProfile();

        FirebaseAuth auth = AuthManager.get(requireContext()).auth();
        if (auth != null) {
            authStateListener = firebaseAuth -> {
                if (!isAdded() || getView() == null) return;
                refreshAccountHeader();
                loadProfile();
            };
            auth.addAuthStateListener(authStateListener);
        }

        View photoButton = view.findViewById(R.id.profile_photo_button);
        if (photoButton != null) {
            UiAnimations.applyPressFeedback(photoButton, 0.90f);
            photoButton.setOnClickListener(v -> {
                if (!AuthManager.get(requireContext()).isSignedIn()) {
                    Toast.makeText(requireContext(), R.string.auth_sign_in_required, Toast.LENGTH_SHORT).show();
                    return;
                }
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Update profile photo")
                        .setItems(new CharSequence[]{
                                getString(R.string.action_take_photo),
                                getString(R.string.action_choose_gallery)
                        }, (d, which) -> {
                            if (which == 0) {
                                if (cameraLauncher != null) cameraLauncher.launch(CameraActivity.newIntent(requireContext()));
                            } else {
                                if (galleryLauncher != null) galleryLauncher.launch("image/*");
                            }
                        }).show();
            });
        }

        View editButton = view.findViewById(R.id.profile_edit_button);
        if (editButton != null) {
            UiAnimations.applyPressFeedback(editButton, 0.96f);
            editButton.setOnClickListener(v -> showEditDialog());
        }

        clickRow(view, R.id.profile_row_messages, () ->
                startActivity(ChatInboxActivity.newIntent(requireContext())));

        clickRow(view, R.id.profile_row_account, () -> {
            if (AuthManager.get(requireContext()).isSignedIn()) {
                AuthManager.get(requireContext()).signOut();
                Toast.makeText(requireContext(), R.string.auth_signed_out, Toast.LENGTH_SHORT).show();
            } else {
                startActivity(new Intent(requireContext(), LoginActivity.class));
            }
        });
        clickRow(view, R.id.profile_row_privacy,
                () -> startActivity(new Intent(requireContext(), PrivacyActivity.class)));
        clickRow(view, R.id.profile_row_help,
                () -> startActivity(new Intent(requireContext(), HelpActivity.class)));
        clickRow(view, R.id.profile_row_about,
                () -> startActivity(new Intent(requireContext(), AboutActivity.class)));

        UiAnimations.animateEntranceStagger(
                view.findViewById(R.id.profile_hero_card),
                view.findViewById(R.id.profile_menu_card)
        );
    }

    private void refreshAccountHeader() {
        AuthManager am = AuthManager.get(requireContext());
        boolean signedIn = am.isSignedIn();
        String name = signedIn ? am.displayName() : getString(R.string.profile_guest_name);
        if (aliasView != null) aliasView.setText(name);
        if (subtitleView != null) {
            if (signedIn && am.currentEmail() != null) subtitleView.setText(am.currentEmail());
            else subtitleView.setText(getString(R.string.profile_guest_subtitle));
        }
        if (!signedIn && bioView != null) {
            bioView.setText("");
            bioView.setVisibility(View.GONE);
        }
        if (!signedIn && profilePhotoView != null) {
            profilePhotoView.setImageResource(R.drawable.ic_nav_profile);
        }
        if (statusPill != null && statusText != null && statusIcon != null) {
            if (signedIn) {
                statusPill.setVisibility(View.VISIBLE);
                boolean verified = am.isEmailVerified();
                statusText.setText(verified ? R.string.profile_verified : R.string.profile_unverified);
                int bg = ContextCompat.getColor(requireContext(), verified ? R.color.forest_mist : R.color.amber_soft);
                int fg = ContextCompat.getColor(requireContext(), verified ? R.color.forest_primary : R.color.amber_text);
                statusPill.setBackgroundTintList(ColorStateList.valueOf(bg));
                statusText.setTextColor(fg);
                statusIcon.setImageResource(verified ? R.drawable.ic_verified : R.drawable.ic_info);
                statusIcon.setImageTintList(ColorStateList.valueOf(fg));
            } else {
                statusPill.setVisibility(View.GONE);
            }
        }
        if (accountTitle != null && accountSub != null) {
            accountTitle.setText(signedIn ? R.string.profile_account_sign_out : R.string.profile_account_sign_in);
            accountSub.setText(signedIn ? R.string.profile_account_sign_out_sub : R.string.profile_account_sign_in_sub);
        }
    }

    private void showEditDialog() {
        Context context = requireContext();
        AuthManager auth = AuthManager.get(context);
        String uid = auth.currentUid();
        if (uid == null) {
            Toast.makeText(context, R.string.auth_sign_in_required, Toast.LENGTH_SHORT).show();
            return;
        }
        View dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_edit_profile, null);
        TextInputEditText aliasInput = dialogView.findViewById(R.id.edit_alias);
        TextInputEditText bioInput = dialogView.findViewById(R.id.edit_bio);

        DatabaseReference userRef = FirebaseManager.ref(context, "users/" + uid);
        if (userRef != null) {
            userRef.addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    Object alias = snapshot.child("displayAlias").getValue();
                    Object bio = snapshot.child("bio").getValue();
                    if (alias != null) aliasInput.setText(String.valueOf(alias));
                    if (bio != null) bioInput.setText(String.valueOf(bio));
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                }
            });
        }

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle("Edit profile")
                .setView(dialogView)
                .setPositiveButton("Save", null)
                .setNegativeButton("Cancel", (d, w) -> d.dismiss())
                .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String alias = aliasInput.getText() == null ? "" : aliasInput.getText().toString().trim();
            String bio = bioInput.getText() == null ? "" : bioInput.getText().toString().trim();
            if (alias.isEmpty()) {
                aliasInput.setError("Required");
                return;
            }
            if (alias.length() > 40) {
                aliasInput.setError("Too long");
                return;
            }
            if (bio.length() > 200) {
                bioInput.setError("Too long");
                return;
            }
            v.setEnabled(false);
            auth.updateAlias(alias, new AuthManager.Result() {
                @Override
                public void onSuccess() {
                    if (!isAdded() || getView() == null) return;
                    auth.updateBio(bio, new AuthManager.Result() {
                        @Override
                        public void onSuccess() {
                            if (!isAdded() || getView() == null) return;
                            Toast.makeText(requireContext(), "Profile updated", Toast.LENGTH_SHORT).show();
                            refreshAccountHeader();
                            loadProfile();
                            dialog.dismiss();
                        }

                        @Override
                        public void onFailure(@NonNull String message) {
                            if (!isAdded() || getView() == null) return;
                            v.setEnabled(true);
                            Toast.makeText(requireContext(), "Display name updated, but bio could not be saved. Please retry.", Toast.LENGTH_LONG).show();
                        }
                    });
                }

                @Override
                public void onFailure(@NonNull String message) {
                    if (!isAdded() || getView() == null) return;
                    v.setEnabled(true);
                    Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void loadProfile() {
        AuthManager auth = AuthManager.get(requireContext());
        String uid = auth.currentUid();
        if (uid == null) return;
        DatabaseReference ref = FirebaseManager.ref(requireContext(), "users/" + uid);
        if (ref == null) return;
        ref.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded() || getView() == null) return;
                Object alias = snapshot.child("displayAlias").getValue();
                Object bio = snapshot.child("bio").getValue();
                if (aliasView != null && alias != null) aliasView.setText(String.valueOf(alias));
                if (bioView != null) {
                    String bioText = bio == null ? "" : String.valueOf(bio).trim();
                    bioView.setText(bioText);
                    bioView.setVisibility(bioText.isEmpty() ? View.GONE : View.VISIBLE);
                }
                Object imgUrl = snapshot.child("profileImageUrl").getValue();
                if (profilePhotoView != null) {
                    if (imgUrl != null && !String.valueOf(imgUrl).isEmpty()) {
                        ItemImageLoader.loadThumbnail(requireContext(), profilePhotoView, String.valueOf(imgUrl), R.drawable.ic_nav_profile);
                        UiAnimations.popIn(profilePhotoView);
                    } else {
                        profilePhotoView.setImageResource(R.drawable.ic_nav_profile);
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        });
    }

    private void uploadFile(File file) {
        if (uploadingPhoto) return;
        if (file == null || !file.exists()) return;
        if (file.length() > CloudinaryManager.MAX_UPLOAD_BYTES) {
            Toast.makeText(requireContext(), "Image too large", Toast.LENGTH_LONG).show();
            return;
        }
        uploadingPhoto = true;
        View photoButton = getView() == null ? null : getView().findViewById(R.id.profile_photo_button);
        if (photoButton != null) photoButton.setEnabled(false);

        CloudinaryManager.upload(file, new CloudinaryManager.UploadCallback() {
            @Override
            public void onProgress(int percent) {
            }

            @Override
            public void onSuccess(@NonNull String secureUrl) {
                if (!isAdded() || getView() == null) return;
                AuthManager.get(requireContext()).updateProfileImage(secureUrl, new AuthManager.Result() {
                    @Override
                    public void onSuccess() {
                        if (isAdded() && getView() != null) {
                            Toast.makeText(requireContext(), "Profile photo updated", Toast.LENGTH_SHORT).show();
                            loadProfile();
                        }
                        uploadingPhoto = false;
                        View b = getView() == null ? null : getView().findViewById(R.id.profile_photo_button);
                        if (b != null) b.setEnabled(true);
                    }

                    @Override
                    public void onFailure(@NonNull String message) {
                        if (isAdded() && getView() != null) Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                        uploadingPhoto = false;
                        View b = getView() == null ? null : getView().findViewById(R.id.profile_photo_button);
                        if (b != null) b.setEnabled(true);
                    }
                });
            }

            @Override
            public void onFailure(@NonNull String message) {
                if (isAdded() && getView() != null) Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                uploadingPhoto = false;
                View b = getView() == null ? null : getView().findViewById(R.id.profile_photo_button);
                if (b != null) b.setEnabled(true);
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        FirebaseAuth auth = AuthManager.get(requireContext()).auth();
        if (auth != null && authStateListener != null) {
            auth.removeAuthStateListener(authStateListener);
            authStateListener = null;
        }
    }

    private void clickRow(@NonNull View root, @IdRes int rowId, @NonNull Runnable action) {
        View row = root.findViewById(rowId);
        if (row != null) {
            row.setOnClickListener(v -> action.run());
        }
    }
}
