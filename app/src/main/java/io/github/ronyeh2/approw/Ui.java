package io.github.ronyeh2.approw;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.function.Consumer;

/** The look shared by all screens: what is focused is light, everything else is dark. */
final class Ui {
    static final int WHITE = 0xFFFFFFFF, DIM = 0xFFB0B8C4, FOCUS = 0xFFE8EAED, ON_FOCUS = 0xFF202124;
    private static final int[] FOCUSED = {android.R.attr.state_focused}, ANY = {};

    private Ui() {}

    static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static TextView text(Context c, int sp, int color) {
        TextView t = new TextView(c);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    static ColorStateList onFocus(int color) { return new ColorStateList(new int[][] {FOCUSED, ANY}, new int[] {ON_FOCUS, color}); }

    static StateListDrawable background(Context c, int color, int radius) {
        StateListDrawable s = new StateListDrawable();
        s.addState(FOCUSED, shape(c, FOCUS, radius));
        s.addState(ANY, shape(c, color, radius));
        return s;
    }

    private static GradientDrawable shape(Context c, int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radius));
        return d;
    }

    static TextView button(Context c, CharSequence label, View.OnClickListener onClick) {
        TextView b = text(c, 15, WHITE);
        b.setText(label);
        b.setTextColor(onFocus(WHITE));
        b.setBackground(background(c, 0x1FFFFFFF, 18));
        b.setPadding(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 8));
        b.setFocusable(true);
        b.setClickable(true);
        b.setOnClickListener(onClick);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMarginEnd(dp(c, 10));
        b.setLayoutParams(p);
        return b;
    }

    /** A picture that grows a little and gets a ring when it is focused, and can carry a check mark. */
    static final class Tile extends FrameLayout {
        private final ImageView image;
        private final TextView check;
        private final GradientDrawable ring;

        Tile(Context c, String label, int height, int shape, OnClickListener onClick) {
            super(c);
            image = new ImageView(c);
            image.setScaleType(ImageView.ScaleType.FIT_XY);
            addView(image);
            check = text(c, 15, ON_FOCUS);
            check.setText("✓");
            check.setGravity(Gravity.CENTER);
            check.setBackground(shape(c, 0xFF81C995, 11));
            check.setVisibility(GONE);
            LayoutParams p = new LayoutParams(dp(c, 22), dp(c, 22), Gravity.TOP | Gravity.END);
            p.setMargins(dp(c, 5), dp(c, 5), dp(c, 5), dp(c, 5));
            addView(check, p);
            setBackground(shape(c, 0xFF2A313C, 8));
            setForeground(ring = shape(c, 0, 8));
            setContentDescription(label);
            setFocusable(true);
            setClickable(true);
            setOnClickListener(onClick);
            setOnFocusChangeListener((v, has) -> {
                ring.setStroke(has ? dp(c, 3) : 0, WHITE);
                setZ(has ? 1 : 0);
                animate().scaleX(has ? 1.08f : 1).scaleY(has ? 1.08f : 1).setDuration(100);
            });
            setLayoutParams(new ViewGroup.LayoutParams(dp(c, height * Tiles.width(shape) / 270), dp(c, height)));
        }

        /** A picture made with {@link #round}. */
        void picture(Bitmap b) { image.setImageBitmap(b); }

        /** The picture at the size it is shown, with round corners, so that drawing it again takes no work. */
        static Bitmap round(Context c, Bitmap b, int height) {
            int h = dp(c, height), w = dp(c, height * b.getWidth() / b.getHeight());
            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            BitmapShader picture = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix fit = new Matrix();
            fit.setScale((float) w / b.getWidth(), (float) h / b.getHeight());
            picture.setLocalMatrix(fit);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            p.setShader(picture);
            new Canvas(out).drawRoundRect(0, 0, w, h, dp(c, 8), dp(c, 8), p);
            return out;
        }

        void plus() {
            TextView t = text(getContext(), 30, DIM);
            t.setText("+");
            t.setGravity(Gravity.CENTER);
            addView(t);
        }

        void check(boolean on) { check.setVisibility(on ? VISIBLE : GONE); }
    }

    /** Asks for a name. The old one is only a hint, because the TV keyboard cannot replace a text at once. */
    static void askName(Activity a, String title, String now, Consumer<String> done) {
        EditText name = new EditText(a);
        name.setSingleLine();
        name.setHint(now);
        FrameLayout box = new FrameLayout(a);
        box.setPadding(dp(a, 20), dp(a, 8), dp(a, 20), 0);
        box.addView(name);
        new AlertDialog.Builder(a, R.style.Dialog).setTitle(title).setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String s = name.getText().toString().trim();
                    if (!s.isEmpty()) done.accept(s);
                }).setNegativeButton(android.R.string.cancel, null).show();
    }
}
