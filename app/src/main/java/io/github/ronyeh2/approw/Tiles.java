package io.github.ronyeh2.approw;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Draws the tile pictures in the shape, look and colour of their row. */
final class Tiles {
    /** 0 means: take it from the icon. The names are in R.array.colors. */
    static final int[] COLORS = {0, 0xFF000000, 0xFF2A313C, 0xFFF1F3F4, 0xFF1A4F9C, 0xFF00695C, 0xFF2E7D32, 0xFFB45309, 0xFFB3261E, 0xFF6A3BA8, 0xFFAD1457};
    private static final int H = 270;

    private Tiles() {}

    static int width(int shape) { return shape == Row.SQUARE ? H : shape == Row.TALL ? H * 2 / 3 : H * 16 / 9; }

    static File folder(Context c, String rowId) { return new File(new File(c.getFilesDir(), "tiles"), rowId); }

    static File file(Context c, String rowId, String pkg) { return new File(folder(c, rowId), pkg + ".png"); }

    static void clear(Context c, String rowId) {
        File[] old = folder(c, rowId).listFiles();
        if (old != null) for (File f : old) f.delete();
    }

    /** Never fails: an app with a broken or oversized picture gets Android's default icon. */
    static Bitmap draw(Context c, Row row, String pkg, String label) {
        PackageManager pm = c.getPackageManager();
        int w = width(row.shape);
        try {
            Bitmap own = Options.loadPicture(c, pkg);
            if (own != null) return fill(own, w);
            Drawable banner = row.look == Row.BANNER && row.shape == Row.WIDE ? banner(c, pkg) : null;
            return banner != null ? drawBanner(banner, w, row.color) : drawIcon(pm.getApplicationIcon(pkg), w, row, label);
        } catch (PackageManager.NameNotFoundException | RuntimeException | OutOfMemoryError e) {
            Log.w("AppRow", "could not draw " + pkg, e);
            return drawIcon(pm.getDefaultActivityIcon(), w, row, label);
        }
    }

    /** The app's picture, or the saved one while the app is not available. */
    static Bitmap load(Context c, Row row, String pkg, String label) {
        Bitmap saved = Apps.launchIntent(c, pkg) == null ? BitmapFactory.decodeFile(file(c, row.id, pkg).getPath()) : null;
        return saved != null ? saved : draw(c, row, pkg, label);
    }

    static void save(Context c, Row row, String pkg, String label) throws IOException {
        File f = file(c, row.id, pkg);
        f.getParentFile().mkdirs();
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) { draw(c, row, pkg, label).compress(Bitmap.CompressFormat.PNG, 100, o); }
        if (!tmp.renameTo(f)) throw new IOException("cannot write " + f);
    }

    /** Cuts the middle out of a picture so that it fills the tile. */
    private static Bitmap fill(Bitmap b, int w) {
        Bitmap out = Bitmap.createBitmap(w, H, Bitmap.Config.ARGB_8888);
        float s = Math.max((float) w / b.getWidth(), (float) H / b.getHeight());
        int sw = Math.round(w / s), sh = Math.round(H / s), x = (b.getWidth() - sw) / 2, y = (b.getHeight() - sh) / 2;
        Canvas canvas = new Canvas(out);
        canvas.drawColor(Color.BLACK);
        canvas.drawBitmap(b, new Rect(x, y, x + sw, y + sh), new Rect(0, 0, w, H), new Paint(Paint.FILTER_BITMAP_FLAG));
        return out;
    }

    private static Bitmap drawBanner(Drawable banner, int w, int color) {
        Bitmap out = Bitmap.createBitmap(w, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(color == 0 ? Color.BLACK : COLORS[color]);
        drawInside(canvas, banner, 0, 0, w, H);
        return out;
    }

    private static Bitmap drawIcon(Drawable icon, int w, Row row, String label) {
        Bitmap out = Bitmap.createBitmap(w, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        int back = row.color == 0 ? fromIcon(icon) : COLORS[row.color];
        canvas.drawColor(back);
        if (row.look == Row.ICON) {
            int size = Math.min(w - 40, 180);
            drawInside(canvas, icon, (w - size) / 2, (H - size) / 2, size, size);
            return out;
        }
        int size = Math.min(w - 50, 150);
        drawInside(canvas, icon, (w - size) / 2, 32 + (150 - size) / 2, size, size);
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.luminance(back) > 0.5f ? 0xFF202124 : Color.WHITE);
        p.setTextSize(row.shape == Row.WIDE ? 34 : 30);
        p.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(TextUtils.ellipsize(label, p, w - 24, TextUtils.TruncateAt.END).toString(), w / 2f, 232, p);
        return out;
    }

    private static Drawable banner(Context c, String pkg) throws PackageManager.NameNotFoundException {
        PackageManager pm = c.getPackageManager();
        Intent i = Apps.launchIntent(c, pkg);
        Drawable d = i == null ? null : pm.getActivityBanner(i);
        return d != null ? d : pm.getApplicationBanner(pkg);
    }

    private static void drawInside(Canvas c, Drawable d, int x, int y, int w, int h) {
        int iw = d.getIntrinsicWidth() > 0 ? d.getIntrinsicWidth() : w, ih = d.getIntrinsicHeight() > 0 ? d.getIntrinsicHeight() : h;
        float s = Math.min((float) w / iw, (float) h / ih);
        int dw = Math.round(iw * s), dh = Math.round(ih * s);
        d.setBounds(x + (w - dw) / 2, y + (h - dh) / 2, x + (w + dw) / 2, y + (h + dh) / 2);
        d.draw(c);
    }

    /** A dark shade of the icon's average colour, so white text stays readable. */
    private static int fromIcon(Drawable icon) {
        Bitmap b = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888);
        drawInside(new Canvas(b), icon, 0, 0, 24, 24);
        long r = 0, g = 0, bl = 0, n = 0;
        for (int y = 0; y < 24; y++) for (int x = 0; x < 24; x++) {
            int p = b.getPixel(x, y);
            if (Color.alpha(p) < 128) continue;
            r += Color.red(p); g += Color.green(p); bl += Color.blue(p); n++;
        }
        if (n == 0) return 0xFF2A313C;
        float[] hsv = new float[3];
        Color.RGBToHSV((int) (r / n), (int) (g / n), (int) (bl / n), hsv);
        hsv[1] = Math.min(hsv[1], 0.6f);
        hsv[2] = 0.3f;
        return Color.HSVToColor(hsv);
    }
}
