package io.github.ronyeh2.approw;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.graphics.drawable.Drawable;
import android.media.tv.TvContract;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** All rows as they look on the home screen, and everything that can be changed about them. */
public final class MainActivity extends Activity {
    private static final int SHOW_ROW = 1, PICTURE = 2, RESTORE = 3;
    private final ExecutorService painter = Executors.newSingleThreadExecutor();
    private final Map<String, Bitmap> pictures = new HashMap<>();
    /** The rows that are on the home screen, as last seen. */
    private final Set<String> shown = new HashSet<>();
    private LinearLayout page;
    private TextView hint;
    private Panel panel;
    private String movingRow, movingApp, pictureFor, lastFocus;
    private boolean started;

    private interface Job { void run(Context c) throws Exception; }

    static int tileHeight(Context c) { return new int[] {58, 76, 98}[Options.size(c)]; }

    @Override
    protected void attachBaseContext(Context base) { super.attachBaseContext(Language.wrap(base)); }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) pictureFor = state.getString("picture");
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, Ui.dp(this, 27), 0, Ui.dp(this, 27));
        page.setClipToPadding(false);
        page.setClipChildren(false);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(page);
        setContentView(scroll);
    }

    /** The background service keeps the app alive, so the pictures are only kept while they are on the screen. */
    @Override
    protected void onStart() {
        super.onStart();
        started = true;
        render(lastFocus);
    }

    @Override
    protected void onStop() {
        super.onStop();
        started = false;
        View had = page.findFocus();
        lastFocus = had == null ? null : (String) had.getTag();
        page.removeAllViews();
        pictures.clear();
        // Without this, tens of megabytes of pictures stay for hours, because nothing else in the app asks for memory.
        page.postDelayed(() -> { if (!started) Runtime.getRuntime().gc(); }, 2000);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("picture", pictureFor);
    }

    @Override
    protected void onResume() {
        super.onResume();
        AutoService.update(this);
        work(c -> { Language.follow(c); Language.followUpdates(c); Auto.refresh(c, true); });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (panel != null) panel.dismiss();
        painter.shutdownNow();
    }

    /** Runs a change of the home screen in the background, then shows the result here. */
    private void work(Job job) {
        Context c = getApplicationContext();
        AppRow.WORK.execute(() -> {
            try {
                job.run(c);
            } catch (Exception e) {
                Log.e("AppRow", "could not update the home screen", e);
                runOnUiThread(() -> toast(R.string.failed));
            }
            Set<String> now = new HashSet<>();
            for (Row r : Rows.all(c)) if (Channel.visible(c, r)) now.add(r.id);
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                shown.clear();
                shown.addAll(now);
                if (!started) return;
                render(null);
                if (panel != null) panel.refresh();
                askToShow();
            });
        });
    }

    // ---- The page

    /** Draws everything again. Focuses the given view, or else the one that had the focus. */
    private void render(String focus) {
        View had = page.findFocus();
        if (focus == null && had != null) focus = (String) had.getTag();
        List<Row> rows = Rows.all(this);
        page.removeAllViews();

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.dp(this, 48), 0, Ui.dp(this, 48), Ui.dp(this, 6));
        TextView title = Ui.text(this, 24, Ui.WHITE);
        title.setText(R.string.app_name);
        title.setPaddingRelative(0, 0, Ui.dp(this, 24), 0);
        top.addView(title);
        top.addView(tagged(Ui.button(this, getString(R.string.add_row), v -> addRow()), "top/add"));
        top.addView(tagged(Ui.button(this, getString(R.string.settings), v -> open(getString(R.string.settings), this::settings)), "top/settings"));
        hint = Ui.text(this, 15, 0xFF8AB4F8);
        top.addView(hint);
        page.addView(top);
        if (movingApp != null) hint.setText(getString(R.string.moving, Rows.get(this, movingRow).find(movingApp).label));

        for (Row r : rows) addRow(r);

        View f = focus == null ? null : page.findViewWithTag(focus);
        if (f == null && focus != null) f = page.findViewWithTag(focus.substring(0, focus.indexOf('/')) + "/#");
        if (f == null && !rows.isEmpty()) {
            Row first = rows.get(0);
            f = page.findViewWithTag(first.id + (first.items.isEmpty() ? first.automatic() ? "/#" : "/+" : "/" + first.items.get(0).pkg));
        }
        if (f == null) f = page.findViewWithTag("top/add");
        f.requestFocus();
    }

    private static View tagged(View v, String tag) {
        v.setTag(tag);
        return v;
    }

    private void addRow(Row r) {
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPaddingRelative(Ui.dp(this, 36), Ui.dp(this, 12), Ui.dp(this, 48), 0);
        TextView header = Ui.button(this, r.title(this), v -> open(r.title(this), () -> rowOptions(r.id)));
        header.setBackground(Ui.background(this, 0, 16));
        header.setPadding(Ui.dp(this, 12), Ui.dp(this, 5), Ui.dp(this, 12), Ui.dp(this, 5));
        header.setTextSize(17);
        header.setCompoundDrawablePadding(Ui.dp(this, 10));
        Drawable tune = getDrawable(R.drawable.tune).mutate();
        tune.setTintList(Ui.onFocus(Ui.DIM));
        header.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, tune, null);
        header.setId(View.generateViewId());
        line.addView(tagged(header, r.id + "/#"));
        TextView state = Ui.text(this, 14, 0xFFFDD663);
        state.setText(Auto.needsAccess(r) && !Auto.allowed(this) ? getString(R.string.needs_access)
                : r.channel != -1 && r.asked && !shown.contains(r.id) ? getString(R.string.not_on_home) : "");
        line.addView(state);
        page.addView(line);

        LinearLayout tiles = new LinearLayout(this);
        tiles.setPadding(Ui.dp(this, 48), Ui.dp(this, 6), Ui.dp(this, 48), Ui.dp(this, 6));
        tiles.setClipToPadding(false);
        tiles.setClipChildren(false);
        int height = tileHeight(this);
        for (Row.Item i : r.items) {
            Ui.Tile t = new Ui.Tile(this, i.label, height, r.shape, v -> open(i.label, () -> appOptions(r.id, i.pkg)));
            if (r.id.equals(movingRow) && i.pkg.equals(movingApp)) t.setAlpha(0.75f);
            paint(t, r, i);
            tiles.addView(tagged(t, r.id + "/" + i.pkg));
        }
        if (!r.automatic()) {
            Ui.Tile add = new Ui.Tile(this, getString(R.string.add_apps), height, r.shape, v -> startActivity(PickActivity.intent(this, r.id)));
            add.plus();
            tiles.addView(tagged(add, r.id + "/+"));
        } else if (r.items.isEmpty()) {
            TextView none = Ui.text(this, 14, Ui.DIM);
            none.setText(R.string.empty_automatic);
            tiles.addView(none);
        }
        for (int i = 0; i < tiles.getChildCount(); i++) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(tiles.getChildAt(i).getLayoutParams());
            p.setMarginEnd(Ui.dp(this, 12));
            tiles.getChildAt(i).setLayoutParams(p);
            tiles.getChildAt(i).setNextFocusUpId(header.getId());
        }
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFocusable(false);
        scroll.addView(tiles);
        page.addView(scroll);
    }

    private void paint(Ui.Tile t, Row r, Row.Item i) {
        String key = r.id + "/" + i.pkg + "/" + i.version + "/" + r.shape + "/" + r.look + "/" + r.color + "/" + tileHeight(this);
        Bitmap ready = pictures.get(key);
        if (ready != null) { t.picture(ready); return; }
        painter.execute(() -> {
            Bitmap b = Ui.Tile.round(this, Tiles.load(this, r, i.pkg, i.label), tileHeight(this));
            runOnUiThread(() -> { if (started) pictures.put(key, b); t.picture(b); });
        });
    }

    private void open(String title, java.util.function.Supplier<List<Panel.Option>> options) {
        if (panel != null) panel.dismiss();
        panel = new Panel(this, title, options).show();
    }

    private void toast(int text) { Toast.makeText(this, text, Toast.LENGTH_LONG).show(); }

    // ---- One row

    private void addRow() {
        List<Integer> kinds = new ArrayList<>(Arrays.asList(Row.CUSTOM, Row.RECENT, Row.MOST_USED, Row.NEW));
        for (Row r : Rows.all(this)) if (r.automatic()) kinds.remove((Integer) r.kind);
        String[] names = new String[kinds.size()];
        for (int i = 0; i < names.length; i++) names[i] = getString(kinds.get(i) == Row.CUSTOM ? R.string.kind_custom : Row.defaultTitle(kinds.get(i)));
        Panel.choose(this, getString(R.string.add_row), names, -1, n -> {
            if (kinds.get(n) == Row.CUSTOM) {
                Ui.askName(this, getString(R.string.new_row_name), "", name -> startActivity(PickActivity.intent(this, Rows.add(this, Row.CUSTOM, name).id)));
                return;
            }
            Row r = Rows.add(this, kinds.get(n), null);
            render(r.id + "/#");
            if (Auto.needsAccess(r) && !Auto.allowed(this)) { askAccess(); return; }
            AutoService.update(this);
            work(c -> Auto.refresh(c, true));
        });
    }

    private List<Panel.Option> rowOptions(String id) {
        Row r = Rows.get(this, id);
        List<Panel.Option> out = new ArrayList<>();
        if (r == null) return out;
        out.add(new Panel.Option(getString(R.string.row_name), r.title(this), () -> Ui.askName(this, getString(R.string.row_name), r.title(this), name -> {
            Rows.edit(this, id, x -> x.name = name);
            work(c -> Channel.sync(c, id));
        })));
        if (Auto.needsAccess(r) && !Auto.allowed(this)) {
            out.add(new Panel.Option(getString(R.string.usage_access), getString(R.string.not_allowed), this::askAccess));
        }
        if (r.channel != -1) {
            boolean on = shown.contains(id);
            out.add(new Panel.Option(getString(R.string.row_shown), getString(on ? R.string.shown : R.string.not_shown),
                    () -> { if (on) toast(R.string.move_row_hint); else show(r); }));
        }
        out.add(choice(R.string.tile_shape, R.array.shapes, r.shape, n -> style(id, x -> x.shape = n)));
        out.add(choice(R.string.tile_look, R.array.looks, r.look, n -> style(id, x -> x.look = n)));
        out.add(choice(R.string.tile_color, R.array.colors, r.color, n -> style(id, x -> x.color = n)));
        if (r.automatic()) {
            String[] names = new String[Row.LIMITS.length];
            int now = -1;
            for (int i = 0; i < names.length; i++) { names[i] = String.valueOf(Row.LIMITS[i]); if (Row.LIMITS[i] == r.limit) now = i; }
            int at = now;
            out.add(new Panel.Option(getString(R.string.limit), String.valueOf(r.limit), () -> Panel.choose(this, getString(R.string.limit), names, at, n -> {
                Rows.edit(this, id, x -> x.limit = Row.LIMITS[n]);
                work(c -> Auto.refresh(c, true));
            })));
        } else {
            out.add(choice(R.string.order, R.array.orders, r.order, n -> {
                Rows.edit(this, id, x -> x.order = n);
                work(c -> Channel.sync(c, id));
            }));
            out.add(new Panel.Option(getString(R.string.add_apps), null, () -> { panel.dismiss(); startActivity(PickActivity.intent(this, id)); }));
        }
        out.add(new Panel.Option(getString(R.string.delete_row), null, () -> confirm(getString(R.string.delete_row_question, r.title(this)), R.string.delete, () -> {
            panel.dismiss();
            Rows.delete(this, id);
            AutoService.update(this);
            work(c -> { Channel.delete(c, r.channel); Tiles.clear(c, id); });
        })));
        return out;
    }

    private Panel.Option choice(int title, int names, int now, java.util.function.IntConsumer picked) {
        String[] all = getResources().getStringArray(names);
        return new Panel.Option(getString(title), all[now], () -> Panel.choose(this, getString(title), all, now, picked));
    }

    private void style(String id, java.util.function.Consumer<Row> change) {
        Rows.edit(this, id, change);
        render(null);
        work(c -> Channel.replace(c, id));
    }

    private void confirm(String question, int yes, Runnable action) {
        new AlertDialog.Builder(this, R.style.Dialog).setMessage(question)
                .setPositiveButton(yes, (d, w) -> action.run()).setNegativeButton(android.R.string.cancel, null).show();
    }

    // ---- One app

    private List<Panel.Option> appOptions(String rowId, String pkg) {
        Row r = Rows.get(this, rowId);
        Row.Item item = r == null ? null : r.find(pkg);
        List<Panel.Option> out = new ArrayList<>();
        if (item == null) return out;
        out.add(new Panel.Option(getString(R.string.open), null, () -> { panel.dismiss(); OpenActivity.open(this, pkg, item.label); }));
        if (!r.automatic() && r.order == Row.MY_ORDER && r.items.size() > 1) {
            out.add(new Panel.Option(getString(R.string.move), null, () -> {
                panel.dismiss();
                movingRow = rowId;
                movingApp = pkg;
                render(rowId + "/" + pkg);
            }));
        }
        out.add(new Panel.Option(getString(R.string.app_name_option), item.label,
                () -> Ui.askName(this, getString(R.string.app_name_option), item.label, name -> rename(pkg, name))));
        if (Options.name(this, pkg) != null) out.add(new Panel.Option(getString(R.string.own_name), null, () -> rename(pkg, null)));
        out.add(new Panel.Option(getString(R.string.picture), null, () -> {
            pictureFor = pkg;
            pick("image/*", PICTURE);
        }));
        if (Options.picture(this, pkg).exists()) out.add(new Panel.Option(getString(R.string.own_picture), null, () -> changePicture(pkg, null)));
        out.add(new Panel.Option(getString(R.string.app_info), null, () -> start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null)))));
        boolean hides = r.automatic() && r.kind != Row.RECENT;
        out.add(new Panel.Option(getString(hides ? R.string.hide : R.string.remove), null, () -> {
            panel.dismiss();
            int at = r.indexOf(pkg);
            RemovedReceiver.remove(this, r, pkg);
            List<Row.Item> left = Rows.get(this, rowId).items;
            render(rowId + "/" + (left.isEmpty() ? r.automatic() ? "#" : "+" : left.get(Math.min(at, left.size() - 1)).pkg));
            work(c -> { Channel.sync(c, rowId); Auto.refresh(c, true); });
        }));
        if (r.kind == Row.RECENT) {
            out.add(new Panel.Option(getString(R.string.hide), null, () -> {
                panel.dismiss();
                Options.hide(this, pkg, true);
                work(c -> Auto.refresh(c, true));
            }));
        }
        return out;
    }

    /** With null, the app gets its own name back. */
    private void rename(String pkg, String name) {
        Options.setName(this, pkg, name);
        work(c -> eachRowWith(c, pkg, id -> { Language.relabel(c, id); Channel.replace(c, id); }));
    }

    private void changePicture(String pkg, Uri from) {
        work(c -> {
            Bitmap b = from == null ? null : ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), from), (d, info, source) -> {
                d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                d.setTargetSampleSize(Math.max(1, Math.max(info.getSize().getWidth(), info.getSize().getHeight()) / 960));
            });
            Options.setPicture(c, pkg, b);
            eachRowWith(c, pkg, id -> Channel.replace(c, id));
        });
    }

    private interface RowJob { void run(String id) throws Exception; }

    private static void eachRowWith(Context c, String pkg, RowJob job) throws Exception {
        for (Row r : Rows.all(c)) if (r.find(pkg) != null) job.run(r.id);
    }

    /** While an app is being moved, the arrow keys move it and OK or Back ends it. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (movingApp == null) return super.dispatchKeyEvent(e);
        int key = e.getKeyCode();
        boolean sideways = key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT;
        if (e.getAction() == KeyEvent.ACTION_DOWN && sideways) {
            boolean rtl = page.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            int step = (key == KeyEvent.KEYCODE_DPAD_RIGHT) != rtl ? 1 : -1;
            Rows.edit(this, movingRow, r -> {
                int from = r.indexOf(movingApp);
                r.items.add(Math.max(0, Math.min(r.items.size() - 1, from + step)), r.items.remove(from));
            });
            render(movingRow + "/" + movingApp);
        } else if (e.getAction() == KeyEvent.ACTION_UP && !sideways && key != KeyEvent.KEYCODE_DPAD_UP && key != KeyEvent.KEYCODE_DPAD_DOWN) {
            String row = movingRow, tag = movingRow + "/" + movingApp;
            movingRow = movingApp = null;
            render(tag);
            work(c -> Channel.sync(c, row));
        }
        return true;
    }

    // ---- General settings

    private List<Panel.Option> settings() {
        List<Panel.Option> out = new ArrayList<>();
        String language = Options.language(this);
        out.add(choice(R.string.language, R.array.languages, language.equals("en") ? 1 : language.equals("iw") ? 2 : 0, n -> {
            Options.setLanguage(this, new String[] {"", "en", "iw"}[n]);
            panel.dismiss();
            recreate();
        }));
        out.add(choice(R.string.size, R.array.sizes, Options.size(this), n -> { Options.setSize(this, n); render(null); panel.refresh(); }));
        out.add(new Panel.Option(getString(R.string.hidden_apps), String.valueOf(Options.hidden(this).size()), () -> { panel.dismiss(); startActivity(PickActivity.intent(this, null)); }));
        out.add(new Panel.Option(getString(R.string.usage_access), getString(Auto.allowed(this) ? R.string.allowed : R.string.not_allowed), this::askAccess));
        out.add(new Panel.Option(getString(R.string.back_up), getString(R.string.back_up_value), () -> work(c -> {
            String file = Backup.save(c);
            runOnUiThread(() -> Toast.makeText(this, getString(R.string.backed_up, file), Toast.LENGTH_LONG).show());
        })));
        out.add(new Panel.Option(getString(R.string.restore), null, this::restore));
        out.add(new Panel.Option(getString(R.string.version), BuildConfig.VERSION_NAME, () -> {}));
        return out;
    }

    private void restore() {
        Uri mine = Backup.find(this);
        if (mine == null) { pick("*/*", RESTORE); return; }
        new AlertDialog.Builder(this, R.style.Dialog).setMessage(R.string.restore_question)
                .setPositiveButton(R.string.restore, (d, w) -> restore(mine)).setNeutralButton(R.string.other_file, (d, w) -> pick("*/*", RESTORE))
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void restore(Uri from) {
        if (panel != null) panel.dismiss();
        Context c = getApplicationContext();
        AppRow.WORK.execute(() -> {
            int result = R.string.restored;
            try {
                Backup.restore(c, from);
            } catch (Exception e) {
                Log.e("AppRow", "could not restore", e);
                result = R.string.not_a_backup;
            }
            int text = result;
            runOnUiThread(() -> { toast(text); AutoService.update(this); recreate(); });
        });
    }

    // ---- Other screens

    private void askAccess() {
        if (start(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) && !Auto.allowed(this)) toast(R.string.allow_access);
    }

    private boolean start(Intent i) {
        try {
            startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            toast(R.string.failed);
            return false;
        }
    }

    private void pick(String type, int request) {
        try {
            startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type), request);
        } catch (ActivityNotFoundException e) {
            toast(R.string.no_picker);
        }
    }

    /** Asks once for every new row whether the home screen may show it. */
    private void askToShow() {
        for (Row r : Rows.all(this)) {
            if (r.channel == -1 || r.asked || r.items.isEmpty()) continue;
            Rows.edit(this, r.id, x -> x.asked = true);
            if (shown.contains(r.id)) continue;
            show(r);
            return;
        }
    }

    private void show(Row r) {
        try {
            startActivityForResult(new Intent(TvContract.ACTION_REQUEST_CHANNEL_BROWSABLE).putExtra(TvContract.EXTRA_CHANNEL_ID, r.channel), SHOW_ROW);
        } catch (ActivityNotFoundException e) {
            toast(R.string.cannot_show);
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (request == PICTURE && pictureFor != null) changePicture(pictureFor, data.getData());
        if (request == RESTORE) restore(data.getData());
    }
}
