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
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        I18n.init(this);
        setContentView(R.layout.activity_splash);

        View emblem = findViewById(R.id.splashEmblemContainer);
        View title = findViewById(R.id.splashMainTitle);
        View tagline = findViewById(R.id.splashTagline);

        emblem.setScaleX(0.4f);
        emblem.setScaleY(0.4f);
        emblem.setAlpha(0f);
        emblem.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(650)
                .setInterpolator(new OvershootInterpolator(1.2f)).start();

        title.setAlpha(0f);
        title.setTranslationY(24f);
        title.animate().alpha(1f).translationY(0f).setStartDelay(220).setDuration(500).start();

        tagline.setAlpha(0f);
        tagline.animate().alpha(1f).setStartDelay(420).setDuration(450).start();

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            startActivity(new Intent(SplashActivity.this, MainActivity.class));
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            finish();
        }, 1250);
    }
}
