package com.pocketrates.converter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class PriceImportTest {
    @Test public void readsSymbolAndCurrencyCodePricesFromScreenshotText() {
        List<PriceImport.Price> prices = PriceImport.find(
                "Order 4831\n￥１２９．５０\nShipping USD 4.25\nTotal ₹1,23,456.78");
        assertEquals(3, prices.size());
        assertEquals("CNY 129.50", prices.get(0).label());
        assertEquals("USD 4.25", prices.get(1).label());
        assertEquals("INR 123456.78", prices.get(2).label());
    }

    @Test public void readsChineseSuffixAndDeduplicatesPrices() {
        List<PriceImport.Price> prices = PriceImport.find("39.90元\n39.90元");
        assertEquals(1, prices.size());
        assertEquals("CNY 39.90", prices.get(0).label());
    }

    @Test public void leavesUnmarkedCurrencyForUserToConfirm() {
        List<PriceImport.Price> prices = PriceImport.find("19,95");
        assertEquals(1, prices.size());
        assertEquals(-1, prices.get(0).currency);
        assertEquals("19.95", prices.get(0).amount);
        assertTrue(PriceImport.find("No price").isEmpty());
    }
}
