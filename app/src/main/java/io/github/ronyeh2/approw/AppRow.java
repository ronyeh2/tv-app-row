package io.github.ronyeh2.approw;

import android.app.Application;
import android.content.res.Configuration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AppRow extends Application {
    /** Everything that changes the home screen runs here, one thing at a time. */
    static final ExecutorService WORK = Executors.newSingleThreadExecutor();

    @Override
    public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        WORK.execute(() -> Language.follow(this));
    }
}
