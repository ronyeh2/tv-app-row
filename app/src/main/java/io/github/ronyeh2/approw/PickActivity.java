package io.github.ronyeh2.approw;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.Log;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** All apps, to put them in a row or to hide them from the automatic rows. */
public final class PickActivity extends Activity {
    private final ExecutorService painter = Executors.newSingleThreadExecutor();
    private final Map<String, Bitmap> pictures = new HashMap<>();
    private final List<TextView> filters = new ArrayList<>();
    private List<Apps.App> apps = new ArrayList<>();
    private String rowId;
    private int filter;
    private boolean changed;
    private GridLayout grid;
    private TextView empty;

    /** For a row, or with null for the hidden apps. */
    static Intent intent(Context c, String rowId) { return new Intent(c, PickActivity.class).putExtra("row", rowId); }

    @Override
    protected void attachBaseContext(Context base) { super.attachBaseContext(Language.wrap(base)); }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        rowId = getIntent().getStringExtra("row");
        Row row = rowId == null ? null : Rows.get(this, rowId);
        if (rowId != null && row == null) { finish(); return; }
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(Ui.dp(this, 48), Ui.dp(this, 27), Ui.dp(this, 48), Ui.dp(this, 27));
        page.setClipToPadding(false);
        page.setClipChildren(false);
        TextView title = Ui.text(this, 20, Ui.WHITE);
        title.setText(row == null ? getString(R.string.hide_title) : getString(R.string.pick_title, row.title(this)));
        title.setPadding(0, 0, 0, Ui.dp(this, 12));
        page.addView(title);
        LinearLayout chips = new LinearLayout(this);
        String[] names = getResources().getStringArray(R.array.filters);
        for (int i = 0; i < names.length; i++) {
            int n = i;
            TextView chip = Ui.button(this, names[i], v -> { filter = n; showApps(); });
            filters.add(chip);
            chips.addView(chip);
        }
        page.addView(chips);
        empty = Ui.text(this, 15, Ui.DIM);
        empty.setText(R.string.no_apps);
        empty.setPadding(0, Ui.dp(this, 20), 0, 0);
        page.addView(empty);
        grid = new GridLayout(this);
        grid.setClipChildren(false);
        grid.setClipToPadding(false);
        grid.setPadding(0, Ui.dp(this, 12), 0, 0);
        page.addView(grid);
        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.addView(page);
        setContentView(scroll);
        painter.execute(() -> {
            List<Apps.App> found = Apps.installed(this);
            runOnUiThread(() -> { apps = found; showApps(); if (grid.getChildCount() > 0) grid.getChildAt(0).requestFocus(); });
        });
    }

    private void showApps() {
        String[] names = getResources().getStringArray(R.array.filters);
        for (int i = 0; i < names.length; i++) filters.get(i).setText(i == filter ? "✓ " + names[i] : names[i]);
        int height = MainActivity.tileHeight(this), width = height * 16 / 9;
        grid.removeAllViews();
        grid.setColumnCount(Math.max(1, 864 / (width + 12)));
        for (Apps.App a : apps) {
            if (filter == 1 && !a.tv || filter == 2 && a.tv || filter == 3 && !a.sideloaded) continue;
            Ui.Tile[] tile = new Ui.Tile[1];
            tile[0] = new Ui.Tile(this, a.label, height, Row.WIDE, v -> tile[0].check(toggle(a)));
            tile[0].check(chosen(a.pkg));
            GridLayout.LayoutParams p = new GridLayout.LayoutParams(new ViewGroup.LayoutParams(Ui.dp(this, width), Ui.dp(this, height)));
            p.setMargins(0, Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
            p.setMarginEnd(Ui.dp(this, 12));
            p.setMarginStart(0);
            grid.addView(tile[0], p);
            Bitmap ready = pictures.get(a.pkg);
            if (ready != null) { tile[0].picture(ready); continue; }
            painter.execute(() -> {
                Bitmap b = Ui.Tile.round(this, Tiles.draw(this, new Row("pick", Row.CUSTOM), a.pkg, a.label), height);
                runOnUiThread(() -> { pictures.put(a.pkg, b); tile[0].picture(b); });
            });
        }
        empty.setVisibility(grid.getChildCount() == 0 ? TextView.VISIBLE : TextView.GONE);
    }

    private boolean chosen(String pkg) { return rowId == null ? Options.hidden(this).contains(pkg) : Rows.get(this, rowId).find(pkg) != null; }

    /** Returns whether the app is chosen now. */
    private boolean toggle(Apps.App a) {
        boolean on = !chosen(a.pkg);
        changed = true;
        if (rowId == null) Options.hide(this, a.pkg, on);
        else Rows.edit(this, rowId, r -> { if (on) r.items.add(new Row.Item(a.pkg, a.label)); else r.items.removeIf(i -> i.pkg.equals(a.pkg)); });
        return on;
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (!changed) return;
        changed = false;
        Context c = getApplicationContext();
        String id = rowId;
        AppRow.WORK.execute(() -> {
            try {
                if (id == null) Auto.refresh(c, true); else Channel.sync(c, id);
            } catch (Exception e) {
                Log.e("AppRow", "could not update the home screen", e);
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        painter.shutdownNow();
    }
}
