package com.pocketrates.converter;

import static com.pocketrates.converter.Palette.*;
import static com.pocketrates.converter.Rates.CODES;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.Settings;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ConverterActivity extends Activity {
    private static final String PRIMARY = "https://api.frankfurter.dev/v1/latest?base=USD&symbols=INR,CNY";
    private static final String BACKUP = "https://open.er-api.com/v6/latest/USD";
    private static final String[] CURRENCIES = {"Indian rupee", "Chinese yuan", "US dollar"};
    private static final String[] SYMBOLS = {"₹", "¥", "$"};

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private SharedPreferences preferences;
    private EditText amount;
    private int source;
    private int target;
    private Button from;
    private Button to;
    private Button copy;
    private TextView unitRate;
    private TextView amountSymbol;
    private TextView amountCaption;
    private String converted;
    private TextView result;
    private TextView status;
    private Button refresh;
    private Rates rates;
    private String rateMode;
    private Button floatingBar;
    private boolean restoringInputs;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences("converter", MODE_PRIVATE);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        getWindow().setNavigationBarColor(CANVAS);
        getWindow().setStatusBarColor(CANVAS);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{0xff263c68, CANVAS, 0xff251b48}));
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

        FrameLayout frame = new FrameLayout(this);
        scroll.addView(frame);
        LinearLayout content = new LinearLayout(this) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                int width = Math.min(MeasureSpec.getSize(widthSpec), ConverterActivity.this.dp(496));
                super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightSpec);
            }
        };
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(16), dp(20), dp(24));
        content.setFocusableInTouchMode(true);
        frame.addView(content, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        setContentView(scroll);

        LinearLayout header = row();
        TextView mark = label("⇄", 24, DARK_INK);
        mark.setGravity(Gravity.CENTER);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        mark.setBackground(surface(this, ACCENT, 15, 0));
        header.addView(mark, dp(44), dp(44));
        TextView title = label("Pocket Rates", 20, TEXT);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setPadding(dp(10), 0, dp(8), 0);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        floatingBar = button("Float", SURFACE, ACCENT, BORDER);
        floatingBar.setOnClickListener(view -> toggleFloatingBar());
        header.addView(floatingBar, -2, dp(48));
        content.addView(header);

        TextView heading = label("Convert a price", 32, TEXT);
        heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        heading.setLetterSpacing(-0.035f);
        add(content, heading, 26);
        TextView shareHint = label("Select a price or share a screenshot with Pocket Rates.", 14, SECONDARY);
        add(content, shareHint, 6);

        LinearLayout currencies = row();
        source = preferences.getInt("from", 0);
        target = preferences.getInt("to", 1);
        from = currencyPicker(currencies, true);
        Button swap = button("⇄", SURFACE, ACCENT, BORDER);
        swap.setTextSize(20);
        swap.setContentDescription("Swap currencies");
        swap.setOnClickListener(view -> {
            int previousSource = source;
            source = target;
            target = previousSource;
            update();
        });
        LinearLayout.LayoutParams swapSize = new LinearLayout.LayoutParams(dp(48), dp(48));
        swapSize.setMargins(dp(8), dp(20), dp(8), 0);
        currencies.addView(swap, swapSize);
        to = currencyPicker(currencies, false);
        add(content, currencies, 14);

        LinearLayout input = panel(SURFACE, BORDER);
        amountCaption = label("Amount", 14, SECONDARY);
        amountCaption.setLabelFor(R.id.amount);
        input.addView(amountCaption);
        LinearLayout inputRow = row();
        amountSymbol = label("", 24, ACCENT);
        amountSymbol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        inputRow.addView(amountSymbol, dp(30), -2);
        amount = new EditText(this);
        amount.setId(R.id.amount);
        amount.setSingleLine(true);
        amount.setPadding(0, 0, 0, 0);
        amount.setBackground(null);
        amount.setTextSize(30);
        amount.setTextColor(TEXT);
        amount.setHint("0.00");
        amount.setHintTextColor(SECONDARY);
        amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amount.setText(preferences.getString("amount", "100"));
        inputRow.addView(amount, new LinearLayout.LayoutParams(0, dp(52), 1));
        input.addView(inputRow);
        add(content, input, 12);

        LinearLayout output = panel(PAPER, 0);
        output.addView(label("Converted amount", 14, DARK_MUTED));
        result = label("", 40, DARK_INK);
        result.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        result.setLetterSpacing(-0.035f);
        result.setMaxLines(2);
        result.setAutoSizeTextTypeUniformWithConfiguration(20, 40, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        result.setMinimumHeight(dp(58));
        result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(output, result, 2);
        LinearLayout resultFooter = row();
        unitRate = label("", 13, DARK_MUTED);
        resultFooter.addView(unitRate, new LinearLayout.LayoutParams(0, -2, 1));
        copy = button("Copy", 0xffbfcff6, DARK_INK, 0);
        copy.setContentDescription("Copy converted amount");
        copy.setOnClickListener(view -> {
            if (converted == null) return;
            getSystemService(ClipboardManager.class).setPrimaryClip(
                    ClipData.newPlainText("Converted amount", converted));
            if (android.os.Build.VERSION.SDK_INT < 33) {
                android.widget.Toast.makeText(this, "Copied", android.widget.Toast.LENGTH_SHORT).show();
            }
        });
        resultFooter.addView(copy, -2, dp(48));
        output.addView(resultFooter);
        add(content, output, 12);

        LinearLayout footer = row();
        status = label("", 12, SECONDARY);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        footer.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        refresh = button("Refresh", SURFACE, TEXT, BORDER);
        refresh.setContentDescription("Refresh exchange rates");
        refresh.setOnClickListener(view -> refreshRates());
        footer.addView(refresh, -2, dp(48));
        add(content, footer, 12);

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
            rates = Rates.savedOrBundled("");
            rateMode = "Bundled";
        }
        content.requestFocus();
        update();
        refreshRates();
        if (state == null) importPrice(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        importPrice(intent);
    }

    private void importPrice(Intent intent) {
        if (Intent.ACTION_PROCESS_TEXT.equals(intent.getAction())) {
            readPrices(intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT));
        } else if (Intent.ACTION_SEND.equals(intent.getAction())) {
            if (intent.getType() != null && intent.getType().startsWith("image/")) {
                Uri image = android.os.Build.VERSION.SDK_INT >= 33
                        ? intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class)
                        : intent.getParcelableExtra(Intent.EXTRA_STREAM);
                if (image != null) readScreenshot(image);
            } else {
                readPrices(intent.getCharSequenceExtra(Intent.EXTRA_TEXT));
            }
        }
    }

    private void readScreenshot(Uri image) {
        try {
            com.google.mlkit.vision.common.InputImage input =
                    com.google.mlkit.vision.common.InputImage.fromFilePath(this, image);
            com.google.mlkit.vision.text.TextRecognizer recognizer =
                    com.google.mlkit.vision.text.TextRecognition.getClient(
                            new com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions.Builder().build());
            recognizer.process(input)
                    .addOnSuccessListener(text -> {
                        if (!isFinishing() && !isDestroyed()) readPrices(text.getText());
                    })
                    .addOnFailureListener(error -> {
                        if (!isFinishing() && !isDestroyed()) showImportMessage("Couldn’t read this screenshot");
                    })
                    .addOnCompleteListener(task -> recognizer.close());
        } catch (IOException | SecurityException failure) {
            showImportMessage("Couldn’t open this screenshot");
        }
    }

    private void readPrices(CharSequence text) {
        java.util.List<PriceImport.Price> prices = PriceImport.find(text == null ? "" : text.toString());
        if (prices.isEmpty()) {
            showImportMessage("No price found. Enter the amount below.");
        } else if (prices.size() == 1) {
            applyPrice(prices.get(0));
        } else {
            String[] choices = new String[prices.size()];
            for (int index = 0; index < choices.length; index++) choices[index] = prices.get(index).label();
            new AlertDialog.Builder(this).setTitle("Choose a price")
                    .setItems(choices, (dialog, index) -> applyPrice(prices.get(index)))
                    .setNegativeButton("Cancel", null).show();
        }
    }

    private void applyPrice(PriceImport.Price price) {
        if (price.currency >= 0) {
            if (price.currency == target) target = source == price.currency ? (price.currency + 1) % CODES.length : source;
            source = price.currency;
        }
        amount.setText(price.amount);
        amount.setSelection(amount.length());
        update();
        if (price.currency < 0) showImportMessage("Check the source currency");
    }

    private void showImportMessage(String message) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        floatingBar.setText(FloatingBarService.isShowing() ? "Hide bar" : "Float");
        restoringInputs = true;
        source = preferences.getInt("from", 0);
        target = preferences.getInt("to", 1);
        String savedAmount = preferences.getString("amount", "100");
        if (!savedAmount.contentEquals(amount.getText())) amount.setText(savedAmount);
        restoringInputs = false;
        showResult();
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
                    showResult();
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
        if (restoringInputs) return;
        preferences.edit().putInt("from", source).putInt("to", target)
                .putString("amount", amount.getText().toString()).apply();
        showResult();
    }

    private void showResult() {
        from.setText(CODES[source] + "  ▾");
        from.setContentDescription("From " + CURRENCIES[source]);
        to.setText(CODES[target] + "  ▾");
        to.setContentDescription("To " + CURRENCIES[target]);
        amountCaption.setText("Amount in " + CODES[source]);
        amountSymbol.setText(SYMBOLS[source]);
        if (rates == null) return;
        converted = rates.convert(amount.getText().toString(), source, target);
        result.setText(converted == null ? "Enter an amount" : converted);
        copy.setEnabled(converted != null);
        copy.setAlpha(converted == null ? 0.55f : 1f);
        unitRate.setText("1 " + CODES[source] + " ≈ " + rates.formatUnitRate(source, target));
    }

    private Button currencyPicker(LinearLayout row, boolean isSource) {
        String title = isSource ? "From" : "To";
        LinearLayout field = new LinearLayout(this);
        field.setOrientation(LinearLayout.VERTICAL);
        field.addView(label(title, 13, SECONDARY));
        Button picker = button("", SURFACE, TEXT, BORDER);
        picker.setOnClickListener(view -> {
            String[] labels = new String[CODES.length];
            for (int index = 0; index < CODES.length; index++) {
                labels[index] = CODES[index] + "   " + CURRENCIES[index];
            }
            new AlertDialog.Builder(this)
                    .setTitle(isSource ? "Convert from" : "Convert to")
                    .setSingleChoiceItems(labels, isSource ? source : target, (dialog, selected) -> {
                        if (isSource) source = selected;
                        else target = selected;
                        update();
                        dialog.dismiss();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });
        LinearLayout.LayoutParams control = new LinearLayout.LayoutParams(-1, dp(48));
        control.topMargin = dp(4);
        field.addView(picker, control);
        row.addView(field, new LinearLayout.LayoutParams(0, -2, 1));
        return picker;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private LinearLayout panel(int fill, int stroke) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(14), dp(16), dp(12));
        panel.setBackground(surface(this, fill, 22, stroke));
        return panel;
    }

    private Button button(String text, int fill, int color, int border) {
        Button button = new Button(this);
        button.setText(text);
        styleButton(button, fill, color, border);
        return button;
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
}
