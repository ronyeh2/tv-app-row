package io.github.ronyeh2.approw;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

/** Started by a tile on the home screen; opens the app behind it. */
public final class OpenActivity extends Activity {
    static Intent intent(Context c, String pkg) {
        return new Intent(c, OpenActivity.class).setData(Uri.fromParts("approw", pkg, null));
    }

    static void open(Context c, String pkg, String label) {
        Intent i = Apps.launchIntent(c, pkg);
        if (i == null) Toast.makeText(c, c.getString(R.string.not_installed, label), Toast.LENGTH_LONG).show();
        else c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Uri data = getIntent().getData();
        Row.Item item = data == null ? null : Row.findAny(this, data.getSchemeSpecificPart());
        if (item != null) open(this, item.pkg, item.label);
        finish();
    }
}
