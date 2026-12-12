package com.simonegiansante.screentime;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;

/**
 * A 4-digit PIN pad built for the remote: a row of dots shows how many digits are in, 0-9 plus a
 * backspace in a D-pad-navigable grid. Submits itself as soon as the 4th digit goes in.
 */
final class PinPad extends LinearLayout {
    static final int LENGTH = 4;

    interface Listener {
        void onPinEntered(String pin);
    }

    private final StringBuilder entered = new StringBuilder();
    private final int length;
    private final View[] dots;
    private final Listener listener;
    private Button firstKey;

    PinPad(Context context, Listener listener) {
        this(context, LENGTH, listener);
    }

    /** A pad for a code of another length (the 8-digit recovery code). */
    PinPad(Context context, int length, Listener listener) {
        super(context);
        this.listener = listener;
        this.length = length;
        this.dots = new View[length];
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout dotsRow = new LinearLayout(context);
        dotsRow.setOrientation(HORIZONTAL);
        dotsRow.setGravity(Gravity.CENTER_HORIZONTAL);
        int dotSize = Ui.dp(context, length > LENGTH ? 12 : 14);
        for (int i = 0; i < length; i++) {
            View dot = new View(context);
            LayoutParams lp = new LayoutParams(dotSize, dotSize);
            lp.leftMargin = lp.rightMargin = Ui.dp(context, 7);
            dotsRow.addView(dot, lp);
            dots[i] = dot;
        }
        addView(dotsRow, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        refresh();

        GridLayout grid = new GridLayout(context);
        grid.setColumnCount(3);
        grid.setRowCount(4);
        int keySize = Ui.dp(context, 54);
        int margin = Ui.dp(context, 4);
        String[] labels = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫"};
        for (String label : labels) {
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = keySize;
            lp.height = keySize;
            lp.setMargins(margin, margin, margin, margin);
            if (label.isEmpty()) {
                grid.addView(new View(context), lp);
                continue;
            }
            Button key = new Button(context);
            key.setText(label);
            key.setTextSize(21);
            key.setTypeface(Ui.BOLD);
            key.setTextColor(Color.WHITE);
            key.setBackgroundResource(R.drawable.key_background);
            key.setAllCaps(false);
            key.setStateListAnimator(null);
            key.setPadding(0, 0, 0, 0);
            if (label.equals("⌫")) {
                key.setContentDescription(context.getString(R.string.pin_backspace));
                key.setOnClickListener(v -> backspace());
            } else {
                key.setOnClickListener(v -> digit(label));
            }
            if (firstKey == null) firstKey = key;
            grid.addView(key, lp);
        }
        LayoutParams gridParams = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gridParams.topMargin = Ui.dp(context, 14);
        addView(grid, gridParams);
    }

    void focusFirstKey() {
        if (firstKey != null) firstKey.requestFocus();
    }

    private void digit(String d) {
        if (entered.length() >= length) return;
        entered.append(d);
        refresh();
        if (entered.length() == length) {
            String pin = entered.toString();
            listener.onPinEntered(pin);
        }
    }

    private void backspace() {
        if (entered.length() == 0) return;
        entered.deleteCharAt(entered.length() - 1);
        refresh();
    }

    /** Clears the dots after a wrong PIN, so the next attempt starts fresh. */
    void reset() {
        entered.setLength(0);
        refresh();
    }

    /**
     * Lets a digit key (0-9) or delete on the remote itself work, not only moving focus to the grid and
     * pressing OK. The hosting Activity forwards key-down events here from its own dispatchKeyEvent.
     * True means it was a PIN key and was used; the caller sends anything else on as usual.
     */
    boolean handleKeyEvent(KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
        int code = event.getKeyCode();
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) {
            digit(String.valueOf(code - KeyEvent.KEYCODE_0));
            return true;
        }
        if (code == KeyEvent.KEYCODE_DEL || code == KeyEvent.KEYCODE_FORWARD_DEL) {
            backspace();
            return true;
        }
        return false;
    }

    private void refresh() {
        Context c = getContext();
        for (int i = 0; i < length; i++) {
            boolean filled = i < entered.length();
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            if (filled) g.setColor(Color.WHITE);
            else {
                g.setColor(Color.TRANSPARENT);
                g.setStroke(Ui.dp(c, 2), 0xFF4A5878);
            }
            dots[i].setBackground(g);
        }
    }
}
