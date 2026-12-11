package com.pocketrates.converter;

import static com.pocketrates.converter.Palette.*;
import static com.pocketrates.converter.Rates.CODES;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class FloatingBarService extends Service {
    private static final String CHANNEL = "floating_bar";
    private static boolean showing;

    private WindowManager windows;
    private LinearLayout bar;
    private SharedPreferences preferences;
    private TextView value;
    private LinearLayout editor;
    private EditText amount;
    private Button sourceCurrency;
    private Button targetCurrency;
    private TextView rateDate;
    private WindowManager.LayoutParams position;
    private int collapsedX;
    private int collapsedY;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener = (prefs, key) -> {
        if ("amount".equals(key) || "from".equals(key) || "to".equals(key) || "rates".equals(key)) {
            updateValue();
        }
    };

    static boolean isShowing() {
        return showing;
    }

    @Override
    public int onStartCommand(Intent request, int flags, int startId) {
        if (request != null && "close".equals(request.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        startForeground(1, notification());
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
        } else if (bar == null) {
            try {
                showBar();
            } catch (SecurityException | WindowManager.BadTokenException unavailable) {
                android.util.Log.w("PocketRates", "Could not show the floating bar", unavailable);
                stopSelf();
            }
        }
        return START_NOT_STICKY;
    }

    private void showBar() {
        Context overlay = this;
        if (Build.VERSION.SDK_INT >= 30) {
            Display display = getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            if (display == null) {
                stopSelf();
                return;
            }
            overlay = createDisplayContext(display)
                    .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        }
        windows = overlay.getSystemService(WindowManager.class);
        preferences = getSharedPreferences("converter", MODE_PRIVATE);
        LinearLayout container = new LinearLayout(overlay);
        container.setOrientation(LinearLayout.VERTICAL);
        LinearLayout header = new LinearLayout(overlay);
        header.setGravity(Gravity.CENTER_VERTICAL);
        container.addView(header);
        container.setElevation(dp(8));
        container.setBackground(surface(overlay, SURFACE, 22, BORDER));

        TextView mark = new TextView(overlay);
        mark.setText("⇄");
        mark.setTextColor(DARK_INK);
        mark.setTextSize(18);
        mark.setGravity(Gravity.CENTER);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        mark.setBackground(surface(overlay, ACCENT, 10, 0));
        LinearLayout.LayoutParams markSize = new LinearLayout.LayoutParams(dp(30), dp(30));
        markSize.leftMargin = dp(9);
        header.addView(mark, markSize);

        value = new TextView(overlay);
        value.setTextColor(TEXT);
        value.setTextSize(14);
        value.setSingleLine();
        value.setEllipsize(TextUtils.TruncateAt.END);
        value.setMaxWidth(dp(208));
        value.setGravity(Gravity.CENTER_VERTICAL);
        value.setPadding(dp(10), 0, dp(4), 0);
        value.setOnClickListener(view -> setExpanded(editor.getVisibility() != View.VISIBLE));
        header.addView(value, new LinearLayout.LayoutParams(-2, dp(48), 1));

        TextView close = new TextView(overlay);
        close.setText("×");
        close.setTextColor(SECONDARY);
        close.setTextSize(23);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Close Pocket Rates bar");
        close.setOnClickListener(view -> stopSelf());
        header.addView(close, dp(48), dp(48));

        editor = createEditor(overlay);
        editor.setVisibility(View.GONE);
        container.addView(editor, -1, -2);
        updateValue();

        position = new WindowManager.LayoutParams(
                -2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        position.setTitle("Pocket Rates floating bar");
        position.gravity = Gravity.TOP | Gravity.LEFT;
        position.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        position.x = dp(12);
        position.y = dp(96);
        attachDrag();
        windows.addView(container, position);
        bar = container;
        preferences.registerOnSharedPreferenceChangeListener(listener);
        showing = true;
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void attachDrag() {
        int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        value.setOnTouchListener(new android.view.View.OnTouchListener() {
            private float startX;
            private float startY;
            private int left;
            private int top;
            private boolean moved;

            @Override
            public boolean onTouch(android.view.View view, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = event.getRawX();
                        startY = event.getRawY();
                        left = position.x;
                        top = position.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = Math.round(event.getRawX() - startX);
                        int dy = Math.round(event.getRawY() - startY);
                        moved |= Math.abs(dx) > slop || Math.abs(dy) > slop;
                        if (moved && bar != null && editor.getVisibility() != View.VISIBLE) {
                            android.util.DisplayMetrics screen = view.getResources().getDisplayMetrics();
                            position.x = Math.max(0, Math.min(left + dx, screen.widthPixels - bar.getWidth()));
                            position.y = Math.max(0, Math.min(top + dy, screen.heightPixels - bar.getHeight()));
                            windows.updateViewLayout(bar, position);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) view.performClick();
                        return true;
                    default:
                        return true;
                }
            }
        });
    }

    private LinearLayout createEditor(Context context) {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12), 0, dp(12), dp(10));

        amount = new EditText(context) {
            @Override
            public void onWindowFocusChanged(boolean hasWindowFocus) {
                super.onWindowFocusChanged(hasWindowFocus);
                if (hasWindowFocus && hasFocus()) {
                    post(() -> {
                        if (hasWindowFocus() && hasFocus()) {
                            getContext().getSystemService(InputMethodManager.class)
                                    .showSoftInput(this, InputMethodManager.SHOW_IMPLICIT);
                        }
                    });
                }
            }
        };
        amount.setSingleLine(true);
        amount.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(Rates.MAX_AMOUNT_LENGTH)});
        amount.setTextColor(DARK_INK);
        amount.setHintTextColor(DARK_MUTED);
        amount.setPadding(dp(12), 0, dp(12), 0);
        amount.setBackground(surface(context, PAPER, 14, 0));
        amount.setTextSize(22);
        amount.setHint("Amount");
        amount.setContentDescription("Amount");
        amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amount.setImeOptions(EditorInfo.IME_ACTION_DONE);
        amount.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            setExpanded(false);
            return true;
        });
        panel.addView(amount, -1, dp(48));

        LinearLayout pair = new LinearLayout(context);
        sourceCurrency = editorButton(context, "Change source currency", view -> cycleCurrency("from", 0));
        pair.addView(sourceCurrency, new LinearLayout.LayoutParams(0, dp(48), 1));
        Button swap = editorButton(context, "Swap currencies", view -> {
            int source = preferences.getInt("from", 0);
            int target = preferences.getInt("to", 1);
            preferences.edit().putInt("from", target).putInt("to", source).apply();
        });
        swap.setText("⇄");
        LinearLayout.LayoutParams swapSize = new LinearLayout.LayoutParams(dp(48), dp(48));
        swapSize.setMargins(dp(6), 0, dp(6), 0);
        pair.addView(swap, swapSize);
        targetCurrency = editorButton(context, "Change target currency", view -> cycleCurrency("to", 1));
        pair.addView(targetCurrency, new LinearLayout.LayoutParams(0, dp(48), 1));
        LinearLayout.LayoutParams pairSize = new LinearLayout.LayoutParams(-1, -2);
        pairSize.topMargin = dp(8);
        panel.addView(pair, pairSize);

        rateDate = new TextView(context);
        rateDate.setTextSize(11);
        rateDate.setTextColor(SECONDARY);
        rateDate.setPadding(dp(2), dp(6), 0, 0);
        panel.addView(rateDate, -1, -2);

        amount.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void afterTextChanged(Editable text) {
                String edited = text.toString();
                if (!edited.equals(preferences.getString("amount", "100"))) {
                    preferences.edit().putString("amount", edited).apply();
                }
            }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
        });
        return panel;
    }

    private Button editorButton(Context context, String description, View.OnClickListener listener) {
        Button button = new Button(context);
        styleButton(button, CANVAS, TEXT, BORDER);
        button.setContentDescription(description);
        button.setOnClickListener(listener);
        return button;
    }

    private void cycleCurrency(String key, int fallback) {
        int currency = preferences.getInt(key, fallback);
        preferences.edit().putInt(key, (currency + 1) % CODES.length).apply();
    }

    private void setExpanded(boolean expanded) {
        if (bar == null) return;
        InputMethodManager keyboard = amount.getContext().getSystemService(InputMethodManager.class);
        if (expanded) {
            collapsedX = position.x;
            collapsedY = position.y;
            int screenWidth = bar.getResources().getDisplayMetrics().widthPixels;
            position.width = Math.min(dp(272), screenWidth);
            position.x = Math.max(0, Math.min(collapsedX, screenWidth - position.width));
            position.y = Math.min(collapsedY, dp(96));
            position.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            editor.setVisibility(View.VISIBLE);
            windows.updateViewLayout(bar, position);
            amount.requestFocus();
            amount.selectAll();
            keyboard.showSoftInput(amount, InputMethodManager.SHOW_IMPLICIT);
        } else {
            keyboard.hideSoftInputFromWindow(amount.getWindowToken(), 0);
            amount.clearFocus();
            editor.setVisibility(View.GONE);
            position.width = WindowManager.LayoutParams.WRAP_CONTENT;
            position.x = collapsedX;
            position.y = collapsedY;
            position.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            windows.updateViewLayout(bar, position);
        }
        updateValue();
    }

    private void updateValue() {
        int source = preferences.getInt("from", 0);
        int target = preferences.getInt("to", 1);
        String input = preferences.getString("amount", "100");
        String payload = preferences.getString("rates", "");
        Rates rates = Rates.savedOrBundled(payload);
        String converted = rates.convert(input, source, target);
        boolean expanded = editor.getVisibility() == View.VISIBLE;
        String summary = converted == null ? CODES[source] + " → " + CODES[target]
                : expanded ? converted : CODES[source] + " " + input + " → " + converted;
        value.setText(summary);
        value.setContentDescription(summary + (expanded ? ". Collapse converter" : ". Edit amount"));
        if (!input.contentEquals(amount.getText())) amount.setText(input);
        sourceCurrency.setText(CODES[source]);
        sourceCurrency.setContentDescription("Source " + CODES[source] + ". Tap to change");
        targetCurrency.setText(CODES[target]);
        targetCurrency.setContentDescription("Target " + CODES[target] + ". Tap to change");
        rateDate.setText((payload.isEmpty() ? "Bundled rates · " : "Rates · ") + rates.date);
    }

    private Intent openConverter() {
        return new Intent(this, ConverterActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    private Notification notification() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Floating currency bar", NotificationManager.IMPORTANCE_LOW));
        int flags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open = PendingIntent.getActivity(this, 0, openConverter(), flags);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, FloatingBarService.class).setAction("close"), flags);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_rates)
                .setContentTitle("Pocket Rates bar")
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(R.drawable.ic_rates, "Close bar", stop).build())
                .build();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onDestroy() {
        showing = false;
        if (bar != null) {
            preferences.unregisterOnSharedPreferenceChangeListener(listener);
            windows.removeView(bar);
            bar = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
