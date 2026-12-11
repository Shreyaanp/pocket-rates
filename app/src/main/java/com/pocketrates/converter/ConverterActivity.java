package com.pocketrates.converter;

import android.app.Activity;
import android.content.SharedPreferences;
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
import java.time.LocalDate;
import java.util.Currency;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ConverterActivity extends Activity {
    private static final String[] CODES = {"INR", "CNY", "USD"};
    private static final String[] LABELS = {"INR · Indian rupee", "CNY · Chinese yuan", "USD · US dollar"};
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

        TextView title = label("Pocket Rates", 24, INK);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        content.addView(title);

        TextView amountLabel = label("Amount", 14, MUTED);
        amountLabel.setLabelFor(R.id.amount);
        add(content, amountLabel, 8);
        amount = new EditText(this);
        amount.setId(R.id.amount);
        amount.setSingleLine(true);
        amount.setTextColor(INK);
        amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amount.setText(preferences.getString("amount", "100"));
        content.addView(amount, -1, -2);

        from = currencyPicker(content, "From", preferences.getInt("from", 0));
        to = currencyPicker(content, "To", preferences.getInt("to", 1));

        Button swap = new Button(this);
        swap.setText("Swap currencies");
        swap.setAllCaps(false);
        swap.setOnClickListener(view -> {
            int originalFrom = from.getSelectedItemPosition();
            from.setSelection(to.getSelectedItemPosition());
            to.setSelection(originalFrom);
            update();
        });
        add(content, swap, 4);

        result = label("", 28, MINT);
        result.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        result.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable card = new GradientDrawable();
        card.setColor(Color.rgb(28, 48, 41));
        card.setCornerRadius(dp(12));
        result.setBackground(card);
        add(content, result, 4);

        status = label("", 13, MUTED);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(content, status, 6);

        refresh = new Button(this);
        refresh.setText("Refresh rates");
        refresh.setAllCaps(false);
        refresh.setBackgroundTintList(ColorStateList.valueOf(Color.rgb(47, 72, 60)));
        refresh.setOnClickListener(view -> refreshRates());
        add(content, refresh, 2);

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

        try {
            rates = Rates.parse(preferences.getString("rates", ""));
        } catch (Exception ignored) {
            rates = null;
        }
        content.requestFocus();
        update();
        refreshRates();
    }

    private void refreshRates() {
        refresh.setEnabled(false);
        status.setText(rates == null ? "Fetching rates…" : "Rates from " + rates.date + " · Updating…");
        executor.execute(() -> {
            try {
                String payload = fetch();
                Rates downloaded = Rates.parse(payload);
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    rates = downloaded;
                    preferences.edit().putString("rates", payload).apply();
                    status.setText("Frankfurter reference rates · " + rates.date);
                    refresh.setEnabled(true);
                    update();
                });
            } catch (Exception failure) {
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    status.setText(rates == null ? "Rates unavailable · Tap Refresh to retry"
                            : "Using saved rates from " + rates.date + " · Refresh failed");
                    refresh.setEnabled(true);
                });
            }
        });
    }

    private static String fetch() throws IOException {
        URL url = new URL("https://api.frankfurter.dev/v1/latest?base=USD&symbols=INR,CNY");
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(7000);
        connection.setReadTimeout(7000);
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
                    result.setText("Awaiting rates");
                    return;
                }
                value = value.multiply(rates.values[target]).divide(rates.values[source], MathContext.DECIMAL128);
            }
            NumberFormat format = NumberFormat.getNumberInstance();
            int fractionDigits = Currency.getInstance(CODES[target]).getDefaultFractionDigits();
            format.setMinimumFractionDigits(fractionDigits);
            format.setMaximumFractionDigits(fractionDigits);
            result.setText(CODES[target] + " " + format.format(value));
        } catch (NumberFormatException invalid) {
            result.setText("Enter an amount");
        }
    }

    private Spinner currencyPicker(LinearLayout parent, String title, int position) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView caption = label(title, 14, MUTED);
        row.addView(caption, dp(42), -2);
        Spinner spinner = new Spinner(this);
        spinner.setContentDescription(title + " currency");
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, LABELS);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(position);
        spinner.setMinimumHeight(dp(48));
        row.addView(spinner, new LinearLayout.LayoutParams(0, -2, 1));
        parent.addView(row);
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

        Rates(LocalDate date, BigDecimal[] values) {
            this.date = date;
            this.values = values;
        }

        static Rates parse(String payload) throws Exception {
            JSONObject response = new JSONObject(payload);
            if (!"USD".equals(response.getString("base"))) throw new IOException("Unexpected base");
            JSONObject quotes = response.getJSONObject("rates");
            BigDecimal inr = new BigDecimal(quotes.getString("INR"));
            BigDecimal cny = new BigDecimal(quotes.getString("CNY"));
            if (inr.signum() <= 0 || cny.signum() <= 0) throw new IOException("Invalid exchange rate");
            return new Rates(LocalDate.parse(response.getString("date")), new BigDecimal[]{inr, cny, BigDecimal.ONE});
        }
    }
}
