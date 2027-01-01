package io.github.ronyeh2.approw;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.media.tv.TvContract;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Pick apps, order them, and name the row. */
public final class MainActivity extends Activity {
    private static final int COLUMNS = 6;
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private final ExecutorService painter = Executors.newSingleThreadExecutor();
    private final Map<String, Bitmap> pictures = new HashMap<>();
    private List<Apps.App> apps = new ArrayList<>();
    private TextView status, rowTitle, empty;
    private Button show, showRecent, recent;
    private GridLayout rowGrid, allGrid;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(48), dp(28), dp(48), dp(28));
        page.setClipToPadding(false);
        page.setClipChildren(false);

        status = text(18, 0xFFFFFFFF);
        status.setPadding(dp(5), 0, dp(5), dp(8));
        page.addView(status);
        LinearLayout buttons = new LinearLayout(this);
        buttons.addView(button(R.string.rename, v -> rename()));
        buttons.addView(show = button(R.string.show_row, v -> askToShow(Row.PICKED)));
        buttons.addView(recent = button(R.string.recent_add, v -> toggleRecent()));
        buttons.addView(showRecent = button(R.string.show_row, v -> askToShow(Row.RECENT)));
        page.addView(buttons);

        rowTitle = heading(page);
        empty = text(15, getColor(R.color.dim));
        empty.setText(R.string.empty_row);
        page.addView(empty);
        page.addView(rowGrid = grid());
        heading(page).setText(R.string.all_apps);
        page.addView(allGrid = grid());

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.addView(page);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        work.execute(() -> {
            Language.follow(this);
            List<Apps.App> found = Apps.installed(this);
            runOnUiThread(() -> {
                if (shownAs(found).equals(shownAs(apps))) return;
                apps = found;
                render(null, 0);
            });
        });
        if (Recent.on(this) && Recent.allowed(this)) updateRecent();
        refreshStatus();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        work.shutdown();
        painter.shutdownNow();
    }

    private static String shownAs(List<Apps.App> list) {
        StringBuilder b = new StringBuilder();
        for (Apps.App a : list) b.append(a.pkg).append('\n').append(a.label).append('\n');
        return b.toString();
    }

    /** Redraws both grids, then focuses the tile at index in the given grid. */
    private void render(GridLayout focusGrid, int index) {
        List<Row.Item> row = Row.PICKED.items(this);
        rowGrid.removeAllViews();
        allGrid.removeAllViews();
        for (Row.Item i : row) rowGrid.addView(tile(i.pkg, i.label, v -> menu(i)));
        for (Apps.App a : apps) {
            if (Row.PICKED.find(this, a.pkg) == null) allGrid.addView(tile(a.pkg, a.label, v -> add(a)));
        }
        rowTitle.setText(getString(R.string.in_row, row.size()));
        empty.setVisibility(row.isEmpty() ? View.VISIBLE : View.GONE);
        GridLayout g = focusGrid != null && focusGrid.getChildCount() > 0 ? focusGrid : rowGrid.getChildCount() > 0 ? rowGrid : allGrid;
        if (g.getChildCount() > 0) g.getChildAt(Math.max(0, Math.min(index, g.getChildCount() - 1))).requestFocus();
    }

    private void add(Apps.App a) {
        int at = indexOfFocus(allGrid);
        Row.PICKED.add(this, a.pkg, a.label);
        render(allGrid, at);
        sync();
    }

    private void menu(Row.Item item) {
        int at = indexOfFocus(rowGrid);
        int[] labels = {R.string.open, R.string.move_first, R.string.move_earlier, R.string.move_later, R.string.remove};
        String[] names = new String[labels.length];
        for (int i = 0; i < labels.length; i++) names[i] = getString(labels[i]);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setTitle(item.label).setItems(names, (d, which) -> {
            if (which == 0) { OpenActivity.open(this, item.pkg, item.label); return; }
            int to = which == 1 ? 0 : which == 2 ? Math.max(0, at - 1) : at + 1;
            if (which == 4) Row.PICKED.remove(this, item.pkg); else Row.PICKED.move(this, item.pkg, to);
            render(rowGrid, which == 4 ? at : to);
            sync();
        }).show();
    }

    private void rename() {
        EditText name = new EditText(this);
        name.setSingleLine();
        name.setHint(Row.PICKED.name(this));
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(name);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setTitle(R.string.rename).setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String s = name.getText().toString().trim();
                    if (s.isEmpty()) return;
                    Row.PICKED.rename(this, s);
                    sync();
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void sync() {
        work.execute(() -> {
            try {
                Channel.sync(getApplicationContext(), Row.PICKED);
            } catch (Exception e) {
                Log.e("AppRow", "could not update the home row", e);
                runOnUiThread(() -> Toast.makeText(this, R.string.cannot_show, Toast.LENGTH_LONG).show());
            }
            runOnUiThread(this::refreshStatus);
        });
    }

    private void refreshStatus() {
        boolean on = Channel.visible(this, Row.PICKED);
        status.setText(getString(on ? R.string.row_visible : R.string.row_hidden, Row.PICKED.name(this)));
        show.setVisibility(!on && Row.PICKED.channelId(this) != -1 ? View.VISIBLE : View.GONE);
        boolean running = Recent.on(this) && Recent.allowed(this);
        recent.setText(running ? R.string.recent_remove : R.string.recent_add);
        showRecent.setVisibility(running && Row.RECENT.channelId(this) != -1 && !Channel.visible(this, Row.RECENT) ? View.VISIBLE : View.GONE);
    }

    private void toggleRecent() {
        if (Recent.on(this) && Recent.allowed(this)) {
            Recent.set(this, false);
            stopService(new Intent(this, RecentService.class));
            work.execute(() -> { Channel.delete(getApplicationContext(), Row.RECENT); runOnUiThread(this::refreshStatus); });
            return;
        }
        Recent.set(this, true);
        if (Recent.allowed(this)) { updateRecent(); return; }
        try {
            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            Toast.makeText(this, R.string.recent_access, Toast.LENGTH_LONG).show();
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.cannot_show, Toast.LENGTH_LONG).show();
        }
    }

    /** Fills the recent row now, asks once to show it, and keeps it current from then on. */
    private void updateRecent() {
        boolean first = Row.RECENT.channelId(this) == -1;
        startForegroundService(new Intent(this, RecentService.class));
        work.execute(() -> {
            try {
                Recent.update(getApplicationContext());
                Channel.sync(getApplicationContext(), Row.RECENT);
            } catch (Exception e) {
                Log.e("AppRow", "could not update the recent row", e);
            }
            runOnUiThread(() -> {
                refreshStatus();
                if (first && !Channel.visible(this, Row.RECENT)) askToShow(Row.RECENT);
            });
        });
    }

    private void askToShow(Row row) {
        work.execute(() -> {
            try {
                Channel.sync(getApplicationContext(), row);
            } catch (Exception e) {
                Log.e("AppRow", "could not update the home row", e);
            }
            runOnUiThread(() -> requestShow(row));
        });
    }

    private void requestShow(Row row) {
        try {
            startActivityForResult(new Intent(TvContract.ACTION_REQUEST_CHANNEL_BROWSABLE)
                    .putExtra(TvContract.EXTRA_CHANNEL_ID, row.channelId(this)), 0);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.cannot_show, Toast.LENGTH_LONG).show();
        }
    }

    private View tile(String pkg, String label, View.OnClickListener onClick) {
        ImageView v = new ImageView(this);
        GridLayout.LayoutParams p = new GridLayout.LayoutParams();
        p.width = dp(132);
        p.height = dp(74);
        p.setMargins(dp(5), dp(6), dp(5), dp(6));
        v.setLayoutParams(p);
        v.setContentDescription(label);
        v.setFocusable(true);
        v.setClickable(true);
        v.setOnClickListener(onClick);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0xFF2A313C);
        shape.setCornerRadius(dp(8));
        v.setBackground(shape);
        v.setClipToOutline(true);
        GradientDrawable ring = new GradientDrawable();
        ring.setCornerRadius(dp(8));
        v.setForeground(ring);
        v.setOnFocusChangeListener((x, has) -> {
            ring.setStroke(has ? dp(3) : 0, 0xFFFFFFFF);
            x.setZ(has ? 1 : 0);
            x.animate().scaleX(has ? 1.1f : 1).scaleY(has ? 1.1f : 1).setDuration(100);
        });
        Bitmap ready = pictures.get(pkg);
        if (ready != null) v.setImageBitmap(ready);
        else painter.execute(() -> {
            Bitmap b = Tiles.load(this, pkg, label);
            runOnUiThread(() -> { pictures.put(pkg, b); v.setImageBitmap(b); });
        });
        return v;
    }

    private static int indexOfFocus(GridLayout g) { return Math.max(0, g.indexOfChild(g.getFocusedChild())); }

    private GridLayout grid() {
        GridLayout g = new GridLayout(this);
        g.setColumnCount(COLUMNS);
        g.setClipChildren(false);
        return g;
    }

    private TextView heading(LinearLayout page) {
        TextView t = text(16, getColor(R.color.dim));
        t.setPadding(dp(5), dp(18), dp(5), dp(4));
        page.addView(t);
        return t;
    }

    private TextView text(int sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private Button button(int label, View.OnClickListener onClick) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(onClick);
        return b;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
