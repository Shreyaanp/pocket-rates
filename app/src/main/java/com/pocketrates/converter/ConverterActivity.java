package com.pocketrates.converter;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.Settings;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.MathContext;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ConverterActivity extends Activity {
    private static final String[] CODES = {"INR", "CNY", "USD"};
    private static final String PRIMARY = "https://api.frankfurter.dev/v1/latest?base=USD&symbols=INR,CNY";
    private static final String BACKUP = "https://open.er-api.com/v6/latest/USD";
    private static final String SNAPSHOT = "{\"base\":\"USD\",\"date\":\"2026-12-11\","
            + "\"rates\":{\"INR\":92.42,\"CNY\":6.6806}}";
    private static final int INK = Color.rgb(241, 238, 229);
    private static final int MUTED = Color.rgb(175, 191, 183);
    private static final int MINT = Color.rgb(155, 233, 197);

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private SharedPreferences preferences;
    private EditText amount;
    private Spinner from;
    private Spinner to;
    private TextView result;
    private TextView status;
    private Button refresh;
    private Rates rates;
    private String rateMode;
    private Button floatingBar;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences("converter", MODE_PRIVATE);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        getWindow().setNavigationBarColor(Color.rgb(17, 27, 24));
        getWindow().setStatusBarColor(Color.rgb(17, 27, 24));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(17, 27, 24));
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return WindowInsets.CONSUMED;
            }
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(12), dp(16), dp(12));
        content.setFocusableInTouchMode(true);
        scroll.addView(content);
        setContentView(scroll);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView title = label("Pocket Rates", 20, INK);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        floatingBar = new Button(this);
        floatingBar.setAllCaps(false);
        floatingBar.setText("Float");
        floatingBar.setOnClickListener(view -> toggleFloatingBar());
        header.addView(floatingBar, -2, dp(48));
        content.addView(header);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(4), dp(12), dp(8));
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.rgb(28, 48, 41));
        background.setCornerRadius(dp(16));
        card.setBackground(background);
        add(content, card, 4);

        LinearLayout currencies = new LinearLayout(this);
        currencies.setGravity(android.view.Gravity.CENTER_VERTICAL);
        from = currencyPicker(currencies, "From", preferences.getInt("from", 0));
        Button swap = new Button(this);
        swap.setText("⇄");
        swap.setTextSize(20);
        swap.setContentDescription("Swap currencies");
        swap.setMinimumWidth(0);
        swap.setMinWidth(0);
        swap.setOnClickListener(view -> {
            int originalFrom = from.getSelectedItemPosition();
            from.setSelection(to.getSelectedItemPosition());
            to.setSelection(originalFrom);
            update();
        });
        currencies.addView(swap, dp(48), dp(48));
        to = currencyPicker(currencies, "To", preferences.getInt("to", 1));
        card.addView(currencies, -1, -2);

        amount = new EditText(this);
        amount.setId(R.id.amount);
        amount.setSingleLine(true);
        amount.setTextSize(26);
        amount.setTextColor(INK);
        amount.setHint("Amount");
        amount.setContentDescription("Amount");
        amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amount.setText(preferences.getString("amount", "100"));
        card.addView(amount, -1, -2);

        result = label("", 28, MINT);
        result.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(card, result, 2);

        LinearLayout footer = new LinearLayout(this);
        footer.setGravity(android.view.Gravity.CENTER_VERTICAL);
        status = label("", 12, MUTED);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        footer.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        refresh = new Button(this);
        refresh.setText("Refresh");
        refresh.setAllCaps(false);
        refresh.setBackgroundTintList(ColorStateList.valueOf(Color.rgb(47, 72, 60)));
        refresh.setOnClickListener(view -> refreshRates());
        footer.addView(refresh, -2, dp(48));
        add(content, footer, 2);

        AdapterView.OnItemSelectedListener selection = new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                update();
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {}
        };
        from.setOnItemSelectedListener(selection);
        to.setOnItemSelectedListener(selection);
        amount.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                update();
            }
            @Override public void afterTextChanged(Editable value) {}
        });

        rates = Rates.parse(preferences.getString("rates", ""));
        rateMode = "Saved";
        if (rates == null) {
            rates = Rates.parse(SNAPSHOT);
            rateMode = "Bundled";
        }
        content.requestFocus();
        update();
        refreshRates();
    }

    @Override
    protected void onResume() {
        super.onResume();
        floatingBar.setText(FloatingBarService.isShowing() ? "Hide bar" : "Float");
    }

    private void toggleFloatingBar() {
        if (FloatingBarService.isShowing()) {
            stopService(new Intent(this, FloatingBarService.class));
            floatingBar.setText("Float");
        } else if (!Settings.canDrawOverlays(this)) {
            android.widget.Toast.makeText(this,
                    "Allow display over other apps for Pocket Rates, then tap Float again.",
                    android.widget.Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } else {
            startForegroundService(new Intent(this, FloatingBarService.class));
            floatingBar.setText("Hide bar");
            moveTaskToBack(true);
        }
    }

    private void refreshRates() {
        refresh.setEnabled(false);
        showRateStatus(" · Updating…");
        executor.execute(() -> {
            Rates downloaded = null;
            String payload = null;
            for (String endpoint : new String[]{PRIMARY, BACKUP}) {
                try {
                    payload = fetch(endpoint);
                    downloaded = Rates.parse(payload);
                    if (downloaded != null) break;
                    android.util.Log.w("PocketRates", "Unexpected rates from " + endpoint);
                } catch (IOException failure) {
                    android.util.Log.w("PocketRates", "Could not refresh " + endpoint, failure);
                }
            }

            Rates latest = downloaded;
            String response = payload;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                refresh.setEnabled(true);
                if (latest != null && (rates == null || !latest.date.isBefore(rates.date)
                        || "Bundled".equals(rateMode))) {
                    rates = latest;
                    rateMode = latest.provider;
                    preferences.edit().putString("rates", response).apply();
                    showRateStatus("");
                    update();
                } else {
                    showRateStatus(latest == null ? " · Offline" : " · No newer rates");
                }
            });
        });
    }

    private void showRateStatus(String suffix) {
        status.setText(rates == null ? "Rates unavailable" : rateMode + " · " + rates.date + suffix);
    }

    private static String fetch(String endpoint) throws IOException {
        URL url = new URL(endpoint);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(4500);
        connection.setReadTimeout(4500);
        try {
            try (InputStream body = connection.getInputStream()) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] bytes = new byte[1024];
                int count;
                while ((count = body.read(bytes)) != -1) {
                    if (buffer.size() + count > 16_384) throw new IOException("Rate response is too large");
                    buffer.write(bytes, 0, count);
                }
                return buffer.toString(StandardCharsets.UTF_8.name());
            }
        } finally {
            connection.disconnect();
        }
    }

    private void update() {
        int source = from.getSelectedItemPosition();
        int target = to.getSelectedItemPosition();
        if (source < 0 || target < 0) return;
        String raw = amount.getText().toString();
        preferences.edit().putInt("from", source).putInt("to", target).putString("amount", raw).apply();
        try {
            BigDecimal value = new BigDecimal(raw.replace(',', '.'));
            if (source != target) {
                if (rates == null) {
                    showResult("Awaiting rates", "Pocket Rates");
                    return;
                }
                value = value.multiply(rates.values[target]).divide(rates.values[source], MathContext.DECIMAL128);
            }
            NumberFormat format = NumberFormat.getNumberInstance();
            int fractionDigits = Currency.getInstance(CODES[target]).getDefaultFractionDigits();
            format.setMinimumFractionDigits(fractionDigits);
            format.setMaximumFractionDigits(fractionDigits);
            String converted = CODES[target] + " " + format.format(value);
            showResult(converted, CODES[source] + " " + raw + " → " + converted);
        } catch (NumberFormatException invalid) {
            showResult("Enter an amount", "Pocket Rates");
        }
    }

    private void showResult(String text, String barText) {
        result.setText(text);
        preferences.edit().putString("bar_result", barText).apply();
    }

    private Spinner currencyPicker(LinearLayout row, String title, int position) {
        Spinner spinner = new Spinner(this);
        spinner.setContentDescription(title + " currency");
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, CODES);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(position);
        spinner.setMinimumHeight(dp(48));
        row.addView(spinner, new LinearLayout.LayoutParams(0, -2, 1));
        return spinner;
    }

    private void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
        layout.topMargin = dp(top);
        parent.addView(child, layout);
    }

    private TextView label(String text, int size, int color) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(color);
        label.setTextSize(size);
        return label;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private static final class Rates {
        final LocalDate date;
        final BigDecimal[] values;
        final String provider;

        Rates(LocalDate date, BigDecimal[] values, String provider) {
            this.date = date;
            this.values = values;
            this.provider = provider;
        }

        static Rates parse(String payload) {
            try {
                JSONObject response = new JSONObject(payload);
                boolean backup = "success".equals(response.optString("result"));
                if (!"USD".equals(response.getString(backup ? "base_code" : "base"))) return null;
                LocalDate date = backup
                        ? Instant.ofEpochSecond(response.getLong("time_last_update_unix"))
                                .atOffset(ZoneOffset.UTC).toLocalDate()
                        : LocalDate.parse(response.getString("date"));
                JSONObject quotes = response.getJSONObject("rates");
                BigDecimal inr = new BigDecimal(quotes.getString("INR"));
                BigDecimal cny = new BigDecimal(quotes.getString("CNY"));
                if (inr.signum() <= 0 || cny.signum() <= 0) return null;
                return new Rates(date, new BigDecimal[]{inr, cny, BigDecimal.ONE},
                        backup ? "ExchangeRate-API" : "Frankfurter");
            } catch (org.json.JSONException | IllegalArgumentException | java.time.DateTimeException invalid) {
                return null;
            }
        }
    }
}
