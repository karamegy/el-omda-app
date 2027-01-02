package io.github.karamegy.omda.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import androidx.appcompat.app.AppCompatActivity;
import io.github.karamegy.omda.R;
import io.github.karamegy.omda.util.I18n;

public class SplashActivity extends AppCompatActivity {
    private final Handler splashHandler = new Handler(Looper.getMainLooper());
    private Runnable launchMainRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        I18n.init(this);
        setContentView(R.layout.activity_splash);

        View emblem = findViewById(R.id.splashEmblemContainer);
        View subTitle = findViewById(R.id.splashSubTitle);
        View title = findViewById(R.id.splashMainTitle);
        View tagline = findViewById(R.id.splashTagline);

        emblem.setScaleX(0.4f);
        emblem.setScaleY(0.4f);
        emblem.setAlpha(0f);
        emblem.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(600)
                .setInterpolator(new OvershootInterpolator(1.2f)).start();

        if (subTitle != null) {
            subTitle.setAlpha(0f);
            subTitle.setTranslationY(14f);
            subTitle.animate().alpha(1f).translationY(0f).setStartDelay(160).setDuration(420).start();
        }

        title.setAlpha(0f);
        title.setTranslationY(24f);
        title.animate().alpha(1f).translationY(0f).setStartDelay(220).setDuration(480).start();

        tagline.setAlpha(0f);
        tagline.animate().alpha(1f).setStartDelay(400).setDuration(420).start();

        launchMainRunnable = () -> {
            if (isFinishing() || isDestroyed()) return;
            startActivity(new Intent(SplashActivity.this, MainActivity.class));
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            finish();
        };
        splashHandler.postDelayed(launchMainRunnable, 1100);
    }

    @Override
    protected void onDestroy() {
        if (launchMainRunnable != null) {
            splashHandler.removeCallbacks(launchMainRunnable);
        }
        super.onDestroy();
    }
}
