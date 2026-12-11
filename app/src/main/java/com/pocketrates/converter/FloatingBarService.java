package com.pocketrates.converter;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class FloatingBarService extends Service {
    private static final String CHANNEL = "floating_bar";
    private static boolean showing;

    private WindowManager windows;
    private LinearLayout bar;
    private SharedPreferences preferences;
    private TextView value;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener = (prefs, key) -> {
        if ("bar_result".equals(key)) updateValue();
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
        container.setGravity(Gravity.CENTER_VERTICAL);
        container.setElevation(dp(8));
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.rgb(21, 41, 35));
        background.setCornerRadius(dp(22));
        background.setStroke(dp(1), Color.rgb(99, 158, 132));
        container.setBackground(background);

        value = new TextView(overlay);
        value.setTextColor(Color.rgb(195, 249, 219));
        value.setTextSize(14);
        value.setSingleLine();
        value.setEllipsize(TextUtils.TruncateAt.END);
        value.setMaxWidth(dp(236));
        value.setGravity(Gravity.CENTER_VERTICAL);
        value.setPadding(dp(14), 0, dp(6), 0);
        value.setOnClickListener(view -> startActivity(openConverter()));
        container.addView(value, -2, dp(48));
        updateValue();

        TextView close = new TextView(overlay);
        close.setText("×");
        close.setTextColor(Color.WHITE);
        close.setTextSize(23);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Close Pocket Rates bar");
        close.setOnClickListener(view -> stopSelf());
        container.addView(close, dp(48), dp(48));

        WindowManager.LayoutParams position = new WindowManager.LayoutParams(
                -2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        position.gravity = Gravity.TOP | Gravity.LEFT;
        position.x = dp(12);
        position.y = dp(96);
        attachDrag(position);
        windows.addView(container, position);
        bar = container;
        preferences.registerOnSharedPreferenceChangeListener(listener);
        showing = true;
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void attachDrag(WindowManager.LayoutParams position) {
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
                        if (moved && bar != null) {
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

    private void updateValue() {
        value.setText(preferences.getString("bar_result", "Pocket Rates"));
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
