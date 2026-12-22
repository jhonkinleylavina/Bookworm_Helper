package com.bookwormhelper.fakegame;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;

/** Stands in for the game: shows samples/[index] full screen. Java, as the test APK has no Kotlin runtime. */
public class FakeGameActivity extends Activity {
    private ImageView image;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        image = new ImageView(this);
        image.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        setContentView(image);
        show(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        show(intent);
    }

    private void show(Intent intent) {
        setRequestedOrientation(intent.getBooleanExtra("portrait", false)
                ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        try {
            String[] names = {"bookworm-adventures-volume-2_24.png", "bookworm_sample2.webp",
                    "in-bookworm-adventures-2-lex-the-worm-canonically-beats-sun-v0-1bmmjidil0qf1.webp"};
            BitmapFactory.Options half = new BitmapFactory.Options();
            half.inSampleSize = intent.getIntExtra("index", 0) == 2 ? 2 : 1;
            image.setImageBitmap(BitmapFactory.decodeStream(
                    getAssets().open(names[intent.getIntExtra("index", 0)]), null, half));
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }
}
