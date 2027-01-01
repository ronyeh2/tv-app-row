package io.github.ronyeh2.approw;

import android.app.Application;
import android.content.res.Configuration;

public final class AppRow extends Application {
    @Override
    public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        new Thread(() -> Language.follow(this)).start();
    }
}
