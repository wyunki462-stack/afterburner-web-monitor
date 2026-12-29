package com.wyunki.afterburnermonitor;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int BG = Color.rgb(15, 17, 23);
    static final int SURFACE = Color.rgb(26, 29, 39);
    static final int SURFACE_DARK = Color.rgb(17, 21, 30);
    static final int BORDER = Color.rgb(35, 39, 51);
    static final int TEXT = Color.rgb(232, 234, 240);
    static final int MUTED = Color.rgb(122, 130, 150);
    static final int FAINT = Color.rgb(75, 82, 100);
    static final int ACCENT = Color.rgb(124, 92, 255);
    static final int ACCENT_DARK = Color.rgb(90, 63, 214);
    static final int GREEN = Color.rgb(46, 204, 113);
    static final int YELLOW = Color.rgb(245, 197, 66);
    static final int RED = Color.rgb(231, 76, 60);
    static final int BLUE = Color.rgb(63, 169, 245);

    private Ui() {}

    static int dp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics()));
    }

    static TextView text(Context context, CharSequence value, float sp, int color) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setFontFeatureSettings("tnum");
        view.setLineSpacing(0, 1.12f);
        return view;
    }

    static Button button(Context context, String label, boolean primary) {
        Button button = new Button(context);
        button.setText(label);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        button.setTextColor(primary ? Color.WHITE : Color.rgb(207, 212, 224));
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinHeight(0);
        button.setMinimumWidth(0);
        button.setMinimumHeight(0);
        button.setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8));
        button.setStateListAnimator(null);
        button.setBackground(buttonBackground(context, primary ? ACCENT_DARK : BORDER));
        return button;
    }

    static RippleDrawable buttonBackground(Context context, int color) {
        GradientDrawable content = rounded(color, 9, dp(context, 1), 0);
        return new RippleDrawable(ColorStateList.valueOf(0x35FFFFFF), content, null);
    }

    static void setSelectableButton(Button button, Context context, boolean selected, boolean enabled) {
        GradientDrawable content = rounded(selected ? ACCENT_DARK : SURFACE, 8,
                dp(context, 1), selected ? ACCENT_DARK : BORDER);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x35FFFFFF), content, null));
        button.setTextColor(selected ? Color.WHITE : MUTED);
        button.setAlpha(enabled ? 1f : 0.35f);
        button.setEnabled(enabled);
    }

    static GradientDrawable rounded(int fill, float radiusDp, int strokeWidth, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(radiusDp);
        if (strokeWidth > 0) drawable.setStroke(strokeWidth, strokeColor);
        return drawable;
    }

    static GradientDrawable cardBackground(Context context) {
        return rounded(SURFACE, dp(context, 14), dp(context, 1), BORDER);
    }

    static LinearLayout vertical(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    static LinearLayout horizontal(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    static LinearLayout.LayoutParams params(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    static LinearLayout.LayoutParams weight(float weight) {
        return new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight);
    }

    static void margins(View view, int left, int top, int right, int bottom) {
        if (view.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) view.getLayoutParams();
            p.setMargins(left, top, right, bottom);
            view.setLayoutParams(p);
        }
    }

    static void addSpace(LinearLayout parent, int heightDp) {
        View space = new View(parent.getContext());
        parent.addView(space, params(1, dp(parent.getContext(), heightDp)));
    }
}
