package com.pocketrates.converter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.time.LocalDate;
import java.util.Locale;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class RatesTest {
    private Locale originalLocale;

    @Before public void usePredictableNumberFormatting() {
        originalLocale = Locale.getDefault();
        Locale.setDefault(Locale.US);
    }

    @After public void restoreLocale() {
        Locale.setDefault(originalLocale);
    }

    @Test public void convertsInBothDirectionsUsingUsdBase() {
        Rates rates = Rates.parse("{\"base\":\"USD\",\"date\":\"2026-12-11\","
                + "\"rates\":{\"INR\":90,\"CNY\":7.2}}");
        assertNotNull(rates);
        assertEquals("CNY 7.20", rates.convert("90", 0, 1));
        assertEquals("INR 90.00", rates.convert("7,20", 1, 0));
        assertEquals("USD 1.00", rates.convert("90", 0, 2));
        assertEquals("0.08 CNY", rates.formatUnitRate(0, 1));
        assertNull(rates.convert("", 0, 1));
        assertNull(rates.convert("1e9999999", 0, 1));
        assertNull(rates.convert("9".repeat(30), 0, 1));
    }

    @Test public void acceptsBackupProviderDateAndRates() {
        Rates rates = Rates.parse("{\"result\":\"success\",\"base_code\":\"USD\","
                + "\"time_last_update_unix\":1796947351,\"rates\":{\"INR\":90,\"CNY\":7.2}}");
        assertNotNull(rates);
        assertEquals(LocalDate.of(2026, 12, 11), rates.date);
        assertEquals("CNY 7.20", rates.convert("1", 2, 1));
    }

    @Test public void fallsBackWhenSavedQuotesAreInvalid() {
        String invalid = "{\"base\":\"USD\",\"date\":\"2026-12-11\",\"rates\":{\"INR\":0,\"CNY\":7.2}}";
        assertNull(Rates.parse(invalid));
        assertNotNull(Rates.savedOrBundled(invalid).convert("100", 0, 1));
    }
}
