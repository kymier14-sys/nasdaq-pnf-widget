package com.freebuff.nasdaqpnf.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

public class MarketRepositoryTest {

    private static String fixture() throws Exception {
        InputStream input = MarketRepositoryTest.class.getClassLoader()
                .getResourceAsStream("yahoo_ixic_2y.json");
        assertNotNull("missing fixture", input);
        try (InputStream in = input) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return output.toString("UTF-8");
        }
    }

    @Test
    public void parsesYahooChartResponse() throws Exception {
        MarketData data = MarketRepository.parse(fixture());

        assertTrue(data.hasPrices());
        assertEquals(501, data.bars.size());
        assertEquals("2024-12-19", data.bars.get(0).dateIso);
        assertEquals("2026-12-18", data.bars.get(data.bars.size() - 1).dateIso);
        assertEquals("Dec 18", data.asOfLabel);

        assertEquals(24888.18, data.price, 0.005);
        assertEquals(24420.18, data.bars.get(data.bars.size() - 2).close, 0.005);
        assertEquals(24897.03, data.bars.get(data.bars.size() - 1).high, 0.005);
        assertEquals(24312.74, data.bars.get(data.bars.size() - 1).low, 0.005);
        assertEquals(468.00, data.change, 0.01);
        assertEquals(1.916, data.changePercent, 0.002);
    }
}
