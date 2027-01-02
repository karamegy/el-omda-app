package io.github.karamegy.omda;

import android.app.Application;
import android.util.Log;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreSettings;
import com.google.firebase.firestore.PersistentCacheSettings;

import io.github.karamegy.omda.util.I18n;

public class OmdaApp extends Application {
    private static final String TAG = "OmdaApp";
    private static final long MAX_FIRESTORE_CACHE_BYTES = 100L * 1024L * 1024L; // 100 MB bounded cache

    @Override
    public void onCreate() {
        super.onCreate();
        I18n.init(this);
        try {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            FirebaseFirestoreSettings settings = new FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(PersistentCacheSettings.newBuilder()
                            .setSizeBytes(MAX_FIRESTORE_CACHE_BYTES)
                            .build())
                    .build();
            db.setFirestoreSettings(settings);
        } catch (Exception e) {
            Log.w(TAG, "Firestore cache settings init skipped: " + e.getMessage());
        }
    }
}
