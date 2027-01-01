package io.github.ronyeh2.approw;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/** A list of settings at the side, over the rows it changes. Every line shows its current value, and a change counts at once. */
final class Panel {
    static final class Option {
        final String title, value;
        final Runnable action;

        Option(String title, String value, Runnable action) { this.title = title; this.value = value; this.action = action; }
    }

    private final Activity a;
    private final Dialog dialog;
    private final LinearLayout list;
    private final Supplier<List<Option>> options;

    Panel(Activity a, String title, Supplier<List<Option>> options) {
        this.a = a;
        this.options = options;
        dialog = new Dialog(a, android.R.style.Theme_Material_Dialog_NoActionBar);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 28), Ui.dp(a, 20), 0);
        TextView heading = Ui.text(a, 20, Ui.WHITE);
        heading.setText(title);
        heading.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 14), Ui.dp(a, 12));
        box.addView(heading);
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, 0, 0, Ui.dp(a, 28));
        ScrollView scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(list);
        box.addView(scroll);
        dialog.setContentView(box);
        Window w = dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0xFF1B2230));
        w.setLayout(Ui.dp(a, 360), ViewGroup.LayoutParams.MATCH_PARENT);
        // The window does not know App Row's own language, so the side is worked out here.
        boolean rtl = a.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        w.setGravity(rtl ? Gravity.LEFT : Gravity.RIGHT);
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.setDimAmount(0.25f);
        fill(0);
    }

    Panel show() {
        dialog.show();
        return this;
    }

    void dismiss() { dialog.dismiss(); }

    /** Shows the values again, keeping the focus. */
    void refresh() { fill(Math.max(0, list.indexOfChild(list.getFocusedChild()))); }

    private void fill(int focus) {
        list.removeAllViews();
        for (Option o : options.get()) {
            LinearLayout line = new LinearLayout(a);
            line.setOrientation(LinearLayout.VERTICAL);
            line.setPadding(Ui.dp(a, 14), Ui.dp(a, 9), Ui.dp(a, 14), Ui.dp(a, 9));
            line.setBackground(Ui.background(a, 0, 10));
            TextView title = Ui.text(a, 16, Ui.WHITE);
            title.setText(o.title);
            title.setTextColor(Ui.onFocus(Ui.WHITE));
            title.setDuplicateParentStateEnabled(true);
            line.addView(title);
            if (o.value != null) {
                TextView value = Ui.text(a, 13, Ui.DIM);
                value.setText(o.value);
                value.setTextColor(Ui.onFocus(Ui.DIM));
                value.setDuplicateParentStateEnabled(true);
                line.addView(value);
            }
            line.setContentDescription(o.value == null ? o.title : o.title + ": " + o.value);
            line.setFocusable(true);
            line.setClickable(true);
            line.setOnClickListener(v -> o.action.run());
            list.addView(line);
        }
        View f = list.getChildAt(Math.min(focus, list.getChildCount() - 1));
        if (f != null) f.requestFocus();
    }

    /** Lets the user pick one of several values, with the current one marked and focused. */
    static Panel choose(Activity a, String title, String[] names, int now, IntConsumer picked) {
        Panel[] p = new Panel[1];
        p[0] = new Panel(a, title, () -> {
            List<Option> out = new ArrayList<>();
            for (int i = 0; i < names.length; i++) {
                int n = i;
                out.add(new Option((i == now ? "●  " : "○  ") + names[i], null, () -> { p[0].dismiss(); picked.accept(n); }));
            }
            return out;
        });
        p[0].fill(Math.max(0, now));
        return p[0].show();
    }
}
