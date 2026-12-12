package com.reclaim.app;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.reclaim.app.util.UiAnimations;

public class SplashActivity extends AppCompatActivity {
    private FiberSplashView fibers;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat controller =
                new WindowInsetsControllerCompat(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(false);

        setContentView(R.layout.activity_splash);
        fibers = findViewById(R.id.fibers);

        View logoFrame = findViewById(R.id.splash_logo_frame);
        View title = findViewById(R.id.splash_title);
        View tagline = findViewById(R.id.splash_tagline);
        View badge = findViewById(R.id.splash_badge);

        boolean animate = UiAnimations.animationsEnabled(this);
        if (animate) {
            float shift = 18f * getResources().getDisplayMetrics().density;

            logoFrame.setAlpha(0f);
            logoFrame.setScaleX(0.76f);
            logoFrame.setScaleY(0.76f);
            logoFrame.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(650L)
                    .setInterpolator(new OvershootInterpolator(1.25f))
                    .start();

            title.setAlpha(0f);
            title.setTranslationY(shift);
            title.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(220L)
                    .setDuration(420L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();

            tagline.setAlpha(0f);
            tagline.setTranslationY(shift);
            tagline.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(340L)
                    .setDuration(420L)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();

            badge.setAlpha(0f);
            badge.animate()
                    .alpha(1f)
                    .setStartDelay(520L)
                    .setDuration(380L)
                    .start();
        }

        long delayMs = animate ? 2500L : 700L;
        handler.postDelayed(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            startActivity(new Intent(this, MainActivity.class));
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            finish();
        }, delayMs);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (fibers != null) fibers.stop();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        if (fibers != null) fibers.stop();
    }
}
