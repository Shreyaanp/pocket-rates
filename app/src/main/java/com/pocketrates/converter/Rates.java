package com.pocketrates.converter;

import org.json.JSONObject;
import java.math.BigDecimal;
import java.math.MathContext;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Currency;

final class Rates {
    static final int MAX_AMOUNT_LENGTH = 24;
    static final String[] CODES = {"INR", "CNY", "USD"};
    private static final String SNAPSHOT = "{\"base\":\"USD\",\"date\":\"2026-12-11\","
            + "\"rates\":{\"INR\":92.42,\"CNY\":6.6806}}";

    static Rates savedOrBundled(String payload) {
        Rates saved = parse(payload);
        return saved == null ? parse(SNAPSHOT) : saved;
    }

    String convert(String raw, int source, int target) {
        if (raw.length() > MAX_AMOUNT_LENGTH || !raw.matches("[0-9.,]+")) return null;
        try {
            BigDecimal value = new BigDecimal(raw.replace(',', '.'));
            if (source != target) {
                value = apply(value, source, target);
            }
            NumberFormat format = NumberFormat.getNumberInstance();
            int digits = Currency.getInstance(CODES[target]).getDefaultFractionDigits();
            format.setMinimumFractionDigits(digits);
            format.setMaximumFractionDigits(digits);
            return CODES[target] + " " + format.format(value);
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    String formatUnitRate(int source, int target) {
        NumberFormat format = NumberFormat.getNumberInstance();
        format.setMaximumFractionDigits(6);
        return format.format(apply(BigDecimal.ONE, source, target)) + " " + CODES[target];
    }

    private BigDecimal apply(BigDecimal value, int source, int target) {
        return value.multiply(values[target]).divide(values[source], MathContext.DECIMAL128);
    }

    final LocalDate date;
    final BigDecimal[] values;
    final String provider;

    Rates(LocalDate date, BigDecimal[] values, String provider) {
        this.date = date;
        this.values = values;
        this.provider = provider;
    }

    private static boolean validQuote(BigDecimal value) {
        return value.signum() > 0 && value.precision() <= 32
                && value.scale() >= -12 && value.scale() <= 16;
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
            BigDecimal inr = new BigDecimal(quotes.get("INR").toString());
            BigDecimal cny = new BigDecimal(quotes.get("CNY").toString());
            if (!validQuote(inr) || !validQuote(cny)) return null;
            return new Rates(date, new BigDecimal[]{inr, cny, BigDecimal.ONE},
                    backup ? "ExchangeRate-API" : "Frankfurter");
        } catch (org.json.JSONException | IllegalArgumentException | java.time.DateTimeException invalid) {
            return null;
        }
    }
}
