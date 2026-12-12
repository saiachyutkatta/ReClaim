package com.reclaim.app.util;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.Context;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Lightweight, accessibility-aware animation and micro-interaction helpers.
 * Respects the system animator duration scale so reduced-motion users never
 * experience unwanted motion.
 */
public final class UiAnimations {

    private UiAnimations() {
        // Utility class
    }

    /** Returns true when system animations are enabled (animator scale > 0). */
    public static boolean animationsEnabled(@Nullable Context context) {
        if (context == null) {
            return true;
        }
        try {
            float scale = Settings.Global.getFloat(
                    context.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1.0f);
            return scale > 0f;
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** Adds subtle springy scale feedback on touch down/up without consuming clicks. */
    public static void applyPressFeedback(@NonNull View view) {
        applyPressFeedback(view, 0.97f);
    }

    public static void applyPressFeedback(@NonNull View view, float pressedScale) {
        view.setOnTouchListener((v, event) -> {
            if (!animationsEnabled(v.getContext())) {
                return false;
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate()
                            .scaleX(pressedScale)
                            .scaleY(pressedScale)
                            .setDuration(90L)
                            .setInterpolator(new DecelerateInterpolator())
                            .start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(170L)
                            .setInterpolator(new OvershootInterpolator(1.3f))
                            .start();
                    break;
            }
            return false;
        });
    }

    /** Staggers entrance animations (fade + subtle upward slide) for screen sections. */
    public static void animateEntranceStagger(@NonNull View... views) {
        float shiftPx = 0f;
        for (int i = 0; i < views.length; i++) {
            View v = views[i];
            if (v == null || v.getVisibility() != View.VISIBLE) {
                continue;
            }
            if (!animationsEnabled(v.getContext())) {
                v.setAlpha(1f);
                v.setTranslationY(0f);
                continue;
            }
            if (shiftPx == 0f) {
                shiftPx = 16f * v.getResources().getDisplayMetrics().density;
            }
            v.setAlpha(0f);
            v.setTranslationY(shiftPx);
            v.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(i * 45L)
                    .setDuration(280L)
                    .setInterpolator(new DecelerateInterpolator(1.6f))
                    .start();
        }
    }

    /** Smoothly animates a RecyclerView item card on bind (capped so fast scrolls stay crisp). */
    public static void animateCardEntrance(@NonNull View itemView, int position, int lastAnimatedPosition) {
        if (position <= lastAnimatedPosition || position > 6 || !animationsEnabled(itemView.getContext())) {
            itemView.setAlpha(1f);
            itemView.setTranslationY(0f);
            return;
        }
        float shift = 14f * itemView.getResources().getDisplayMetrics().density;
        itemView.setAlpha(0f);
        itemView.setTranslationY(shift);
        itemView.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(Math.min(position, 5) * 35L)
                .setDuration(240L)
                .setInterpolator(new DecelerateInterpolator(1.4f))
                .start();
    }

    /** Subtle breathing pulse for live indicators or empty-state focal icons. */
    @Nullable
    public static ObjectAnimator startSubtlePulse(@NonNull View target, float minAlpha, float maxScale) {
        if (!animationsEnabled(target.getContext())) {
            return null;
        }
        PropertyValuesHolder alpha = PropertyValuesHolder.ofFloat(View.ALPHA, 1f, minAlpha, 1f);
        PropertyValuesHolder scaleX = PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, maxScale, 1f);
        PropertyValuesHolder scaleY = PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, maxScale, 1f);
        ObjectAnimator animator = ObjectAnimator.ofPropertyValuesHolder(target, alpha, scaleX, scaleY);
        animator.setDuration(2200L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.start();
        return animator;
    }

    /** Smoothly expands or collapses a section view (FAQ, privacy details, etc.). */
    public static void toggleExpandable(@NonNull View bodyView, @Nullable View chevronView) {
        boolean expanding = bodyView.getVisibility() != View.VISIBLE;
        if (!animationsEnabled(bodyView.getContext())) {
            bodyView.setVisibility(expanding ? View.VISIBLE : View.GONE);
            bodyView.setAlpha(expanding ? 1f : 0f);
            if (chevronView != null) {
                chevronView.setRotation(expanding ? 180f : 0f);
            }
            return;
        }

        if (chevronView != null) {
            chevronView.animate()
                    .rotation(expanding ? 180f : 0f)
                    .setDuration(200L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }

        if (expanding) {
            bodyView.measure(
                    View.MeasureSpec.makeMeasureSpec(((View) bodyView.getParent()).getWidth(), View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            int targetHeight = bodyView.getMeasuredHeight();
            ViewGroup.LayoutParams lp = bodyView.getLayoutParams();
            lp.height = 0;
            bodyView.setLayoutParams(lp);
            bodyView.setAlpha(0f);
            bodyView.setVisibility(View.VISIBLE);

            ValueAnimator anim = ValueAnimator.ofInt(0, Math.max(1, targetHeight));
            anim.setDuration(220L);
            anim.setInterpolator(new DecelerateInterpolator());
            anim.addUpdateListener(a -> {
                lp.height = (int) a.getAnimatedValue();
                bodyView.setLayoutParams(lp);
                bodyView.setAlpha(a.getAnimatedFraction());
            });
            anim.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    bodyView.setLayoutParams(lp);
                    bodyView.setAlpha(1f);
                }
            });
            anim.start();
        } else {
            int initialHeight = bodyView.getHeight();
            ViewGroup.LayoutParams lp = bodyView.getLayoutParams();
            ValueAnimator anim = ValueAnimator.ofInt(initialHeight, 0);
            anim.setDuration(180L);
            anim.setInterpolator(new DecelerateInterpolator());
            anim.addUpdateListener(a -> {
                lp.height = (int) a.getAnimatedValue();
                bodyView.setLayoutParams(lp);
                bodyView.setAlpha(1f - a.getAnimatedFraction());
            });
            anim.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    bodyView.setVisibility(View.GONE);
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    bodyView.setLayoutParams(lp);
                    bodyView.setAlpha(1f);
                }
            });
            anim.start();
        }
    }

    /** Gentle pop-in for newly revealed badges, photos, or status confirmations. */
    public static void popIn(@NonNull View view) {
        if (!animationsEnabled(view.getContext())) {
            view.setVisibility(View.VISIBLE);
            view.setAlpha(1f);
            view.setScaleX(1f);
            view.setScaleY(1f);
            return;
        }
        view.setAlpha(0f);
        view.setScaleX(0.92f);
        view.setScaleY(0.92f);
        view.setVisibility(View.VISIBLE);
        view.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(220L)
                .setInterpolator(new OvershootInterpolator(1.2f))
                .start();
    }
}
