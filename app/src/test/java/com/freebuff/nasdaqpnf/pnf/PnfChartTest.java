package com.freebuff.nasdaqpnf.pnf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.freebuff.nasdaqpnf.data.Bar;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class PnfChartTest {

    private static Bar bar(double open, double high, double low, double close) {
        return new Bar("2026-01-01", open, high, low, close);
    }

    private static void assertColumn(PnfChart.Column column, boolean rising,
                                     long lowBox, long highBox) {
        assertEquals(rising, column.rising);
        assertEquals(lowBox, column.lowBox);
        assertEquals(highBox, column.highBox);
    }

    @Test
    public void buildsThreeBoxReversalsAndFollowsHighLowPriority() {
        List<Bar> bars = new ArrayList<>();
        bars.add(bar(100, 100, 100, 100)); // seed X at 10
        bars.add(bar(100, 120, 55, 118));  // high extends X to 12; low 55 is ignored
        bars.add(bar(118, 119, 95, 96));   // low 95 -> O column 11, 10, 9
        bars.add(bar(96, 130, 79, 80));    // low extends O to 7; high 130 is ignored
        bars.add(bar(80, 100, 75, 99));    // high 100 -> X column 8, 9, 10
        bars.add(bar(99, 105, 85, 102));   // neither extends nor reverses
        bars.add(bar(102, 129, 80, 128));  // high extends X to 12; low 80 is ignored
        bars.add(bar(128, 108, 91, 92));   // low 91 -> O column 11, 10, 9

        PnfChart chart = PnfChart.from(bars, 10);

        assertEquals(4, chart.columns.size());
        assertColumn(chart.columns.get(0), true, 10, 12);
        assertColumn(chart.columns.get(1), false, 7, 11);
        assertColumn(chart.columns.get(2), true, 8, 12);
        assertColumn(chart.columns.get(3), false, 9, 11);
        assertFalse(chart.isEmpty());
    }

    @Test
    public void startsWithAnOColumnWhenFirstCloseFalls() {
        List<Bar> bars = new ArrayList<>();
        bars.add(bar(100, 105, 90, 95));   // seed O at 9
        bars.add(bar(95, 125, 90, 120));   // high 125 -> X column 10, 11, 12

        PnfChart chart = PnfChart.from(bars, 10);

        assertEquals(2, chart.columns.size());
        assertColumn(chart.columns.get(0), false, 9, 9);
        assertColumn(chart.columns.get(1), true, 10, 12);
    }

    @Test
    public void reversalFromOsToXsUsesLowestPlottedBox() {
        List<Bar> bars = new ArrayList<>();
        bars.add(bar(120, 120, 120, 120)); // seed X at 12
        bars.add(bar(110, 119, 90, 91));   // O column 11, 10, 9
        bars.add(bar(100, 119, 89, 118));  // low extends O to 8
        bars.add(bar(105, 109, 90, 105));  // no reversal: high box 10 < 8 + 3
        bars.add(bar(110, 120, 90, 115));  // high box 12 >= 8 + 3 -> X column 9..12

        PnfChart chart = PnfChart.from(bars, 10);

        assertEquals(3, chart.columns.size());
        assertColumn(chart.columns.get(0), true, 12, 12);
        assertColumn(chart.columns.get(1), false, 8, 11);
        assertColumn(chart.columns.get(2), true, 9, 12);
    }

    @Test
    public void viewportKeepsNewestColumnsWithinRowLimit() {
        List<Bar> bars = new ArrayList<>();
        bars.add(bar(100, 100, 100, 100));
        bars.add(bar(100, 120, 55, 118));
        bars.add(bar(118, 119, 95, 96));
        bars.add(bar(96, 130, 79, 80));
        bars.add(bar(80, 100, 75, 99));
        bars.add(bar(99, 105, 85, 102));
        bars.add(bar(102, 129, 80, 128));
        bars.add(bar(128, 108, 91, 92));
        PnfChart chart = PnfChart.from(bars, 10);
        // Columns: X 10..12, O 7..11, X 8..12, O 9..11.

        PnfChart.Viewport tight = chart.viewport(5);
        assertEquals(2, tight.columns.size());
        assertEquals(8, tight.lowBox);
        assertEquals(12, tight.highBox);
        assertEquals(5, tight.rowCount());
        assertEquals(chart.lastColumn(), tight.columns.get(tight.columns.size() - 1));

        PnfChart.Viewport padded = chart.viewport(10);
        assertEquals(4, padded.columns.size());
        assertEquals(10, padded.rowCount()); // range 7..12 plus padding
        assertTrue(padded.lowBox < 7);
        assertTrue(padded.highBox > 12);
    }

    @Test
    public void viewportAlwaysIncludesLatestTallColumn() {
        List<Bar> bars = new ArrayList<>();
        bars.add(bar(100, 100, 100, 100));
        bars.add(bar(100, 300, 100, 290)); // a single 20-box column
        PnfChart chart = PnfChart.from(bars, 10);

        PnfChart.Viewport viewport = chart.viewport(8);
        assertEquals(1, viewport.columns.size());
        assertEquals(chart.lastColumn(), viewport.columns.get(0));
        assertTrue(viewport.rowCount() > 8);
    }

    @Test
    public void everyReversalColumnHasAtLeastThreeBoxes() {
        Random random = new Random(42L);
        List<Bar> bars = new ArrayList<>();
        double price = 10_000;
        for (int i = 0; i < 400; i++) {
            double open = price;
            double close = Math.max(50, price * (1 + random.nextGaussian() * 0.012));
            double spread = Math.abs(random.nextGaussian()) * 25 + 5;
            double high = Math.max(open, close) + spread;
            double low = Math.max(1, Math.min(open, close) - spread);
            bars.add(new Bar(String.format("2025-%03d", i), open, high, low, close));
            price = close;
        }

        PnfChart chart = PnfChart.from(bars, 50);
        assertTrue(chart.columns.size() > 5);
        for (int i = 0; i < chart.columns.size(); i++) {
            PnfChart.Column column = chart.columns.get(i);
            assertTrue(column.lowBox <= column.highBox);
            if (i > 0) {
                assertTrue("reversal columns need three boxes", column.count() >= 3);
                assertEquals(chart.columns.get(i - 1).rising, !column.rising);
            }
        }
    }

    @Test
    public void choosesBoxSizeForProfitLevel() {
        assertEquals(200, PnfChart.boxSizeFor(24_888));
        assertEquals(200, PnfChart.boxSizeFor(20_000));
        assertEquals(100, PnfChart.boxSizeFor(19_999));
        assertEquals(100, PnfChart.boxSizeFor(10_000));
        assertEquals(50, PnfChart.boxSizeFor(9_999));
        assertEquals(50, PnfChart.boxSizeFor(5_000));
        assertEquals(20, PnfChart.boxSizeFor(4_999));
        assertEquals(5, PnfChart.boxSizeFor(500));
    }

    @Test
    public void emptyInputGivesEmptyChart() {
        PnfChart chart = PnfChart.from(new ArrayList<>(), 10);
        assertTrue(chart.isEmpty());
        assertTrue(chart.viewport(10).columns.isEmpty());
    }
}
