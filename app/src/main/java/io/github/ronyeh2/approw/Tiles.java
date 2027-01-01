package io.github.ronyeh2.approw;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Draws 16:9 tile pictures: the app's own TV banner, or its icon with its name. */
final class Tiles {
    static final int W = 480, H = 270;

    private Tiles() {}

    static File file(Context c, String pkg) { return new File(new File(c.getFilesDir(), "tiles"), pkg + ".png"); }

    /** Never fails: an app with a broken or oversized picture gets Android's default icon. */
    static Bitmap draw(Context c, String pkg, String label) {
        PackageManager pm = c.getPackageManager();
        try {
            Drawable banner = banner(c, pkg);
            return banner != null ? drawBanner(banner) : drawIcon(pm.getApplicationIcon(pkg), label);
        } catch (PackageManager.NameNotFoundException | RuntimeException | OutOfMemoryError e) {
            Log.w("AppRow", "could not draw " + pkg, e);
            return drawIcon(pm.getDefaultActivityIcon(), label);
        }
    }

    private static Bitmap drawBanner(Drawable banner) {
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(Color.BLACK);
        drawInside(canvas, banner, 0, 0, W, H);
        return out;
    }

    private static Bitmap drawIcon(Drawable icon, String label) {
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(background(icon));
        drawInside(canvas, icon, (W - 150) / 2, 32, 150, 150);
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setTextSize(34);
        p.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(TextUtils.ellipsize(label, p, W - 40, TextUtils.TruncateAt.END).toString(), W / 2f, 232, p);
        return out;
    }

    /** The app's picture, or the saved one while the app is not available. */
    static Bitmap load(Context c, String pkg, String label) {
        Bitmap saved = Apps.launchIntent(c, pkg) == null ? BitmapFactory.decodeFile(file(c, pkg).getPath()) : null;
        return saved != null ? saved : draw(c, pkg, label);
    }

    static void save(Context c, String pkg, String label) throws IOException {
        File f = file(c, pkg);
        f.getParentFile().mkdirs();
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) { draw(c, pkg, label).compress(Bitmap.CompressFormat.PNG, 100, o); }
        if (!tmp.renameTo(f)) throw new IOException("cannot write " + f);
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
    private static int background(Drawable icon) {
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
