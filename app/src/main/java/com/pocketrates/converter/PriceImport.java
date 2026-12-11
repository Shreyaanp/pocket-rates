package com.pocketrates.converter;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PriceImport {
    private static final String CURRENCY = "(?:(?<![A-Za-z])(?:CN[¥￥]|CNY|RMB|INR|USD|Rs\\.?)(?![A-Za-z])|[₹¥￥$元])";
    private static final String AMOUNT = "\\d{1,14}(?:[, .]\\d{2,3})*(?:[.,]\\d{1,2})?";
    private static final Pattern MARKED = Pattern.compile(
            "(?<![\\d.,])(?:(" + CURRENCY + ")[ \\t]*(" + AMOUNT + ")|("
                    + AMOUNT + ")[ \\t]*(" + CURRENCY + "))(?![\\d.,])",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern UNMARKED = Pattern.compile("(?<![\\d.,])" + AMOUNT + "(?![\\d.,])");
    private static final int MAX_CHOICES = 24;
    private static final int MAX_TEXT_LENGTH = 8192;

    static List<Price> find(String text) {
        String sample = text.substring(0, Math.min(text.length(), MAX_TEXT_LENGTH));
        String normalized = Normalizer.normalize(sample, Normalizer.Form.NFKC);
        Map<String, Price> prices = new LinkedHashMap<>();
        Matcher marked = MARKED.matcher(normalized);
        while (prices.size() < MAX_CHOICES && marked.find()) {
            boolean prefix = marked.group(1) != null;
            String marker = marked.group(prefix ? 1 : 4).toUpperCase(Locale.ROOT);
            int currency;
            switch (marker) {
                case "₹": case "INR": case "RS": case "RS.": currency = 0; break;
                case "USD": case "$": currency = 2; break;
                default: currency = 1;
            }
            add(prices, marked.group(prefix ? 2 : 3), currency);
        }
        if (prices.isEmpty()) {
            Matcher unmarked = UNMARKED.matcher(normalized);
            while (prices.size() < MAX_CHOICES && unmarked.find()) add(prices, unmarked.group(), -1);
        }
        return new ArrayList<>(prices.values());
    }

    private static void add(Map<String, Price> prices, String raw, int currency) {
        String amount = raw.replace(" ", "");
        int split = Math.max(amount.lastIndexOf('.'), amount.lastIndexOf(','));
        if (split >= 0 && amount.length() - split <= 3) {
            amount = amount.substring(0, split).replaceAll("[.,]", "") + "." + amount.substring(split + 1);
        } else {
            amount = amount.replaceAll("[.,]", "");
        }
        if (amount.length() > Rates.MAX_AMOUNT_LENGTH) return;
        Price price = new Price(amount, currency);
        prices.putIfAbsent(price.label(), price);
    }

    static final class Price {
        final String amount;
        final int currency;

        Price(String amount, int currency) {
            this.amount = amount;
            this.currency = currency;
        }

        String label() {
            return currency < 0 ? amount : Rates.CODES[currency] + " " + amount;
        }
    }

    private PriceImport() {}
}
