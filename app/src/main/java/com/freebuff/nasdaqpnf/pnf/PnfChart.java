package com.freebuff.nasdaqpnf.pnf;

import com.freebuff.nasdaqpnf.data.Bar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Point-and-figure chart with a configurable box size and a three-box reversal.
 *
 * <p>The chart uses the daily high/low method. Prices are rounded down to the
 * nearest box. In an X column, a new high extends the column first and the low
 * is ignored for that bar. In an O column, a new low extends the column first
 * and the high is ignored. A new column starts only when the opposite move
 * covers at least three boxes from the last plotted box.</p>
 */
public final class PnfChart {
    public static final int REVERSAL_BOXES = 3;

    public static final class Column {
        public final boolean rising;
        public final long lowBox;
        public final long highBox;

        public Column(boolean rising, long lowBox, long highBox) {
            this.rising = rising;
            this.lowBox = lowBox;
            this.highBox = highBox;
        }

        public int count() {
            return (int) (highBox - lowBox + 1);
        }
    }

    /** A price window of the newest columns that fits a given number of rows. */
    public static final class Viewport {
        public final List<Column> columns;
        public final long lowBox;
        public final long highBox;

        Viewport(List<Column> columns, long lowBox, long highBox) {
            this.columns = Collections.unmodifiableList(columns);
            this.lowBox = lowBox;
            this.highBox = highBox;
        }

        public int rowCount() {
            return (int) (highBox - lowBox + 1);
        }
    }

    public final int boxSize;
    public final List<Column> columns;

    private PnfChart(int boxSize, List<Column> columns) {
        this.boxSize = boxSize;
        this.columns = Collections.unmodifiableList(columns);
    }

    /**
     * Keeps box sizes readable across different NASDAQ levels.
     * At the current level (20,000 or more) one box is 200 index points.
     */
    public static int boxSizeFor(double level) {
        if (level >= 20_000) {
            return 200;
        }
        if (level >= 10_000) {
            return 100;
        }
        if (level >= 5_000) {
            return 50;
        }
        if (level >= 1_000) {
            return 20;
        }
        return 5;
    }

    public static PnfChart from(List<Bar> bars, int boxSize) {
        if (boxSize <= 0) {
            throw new IllegalArgumentException("boxSize must be positive");
        }

        List<Column> columns = new ArrayList<>();
        if (bars != null) {
            Bar first = null;
            int index = 0;
            while (index < bars.size()) {
                Bar candidate = bars.get(index++);
                if (candidate != null && candidate.isValid()) {
                    first = candidate;
                    break;
                }
            }

            if (first != null) {
                boolean rising = first.close >= first.open;
                long seed = floorBox(first.close, boxSize);
                columns.add(new Column(rising, seed, seed));

                for (; index < bars.size(); index++) {
                    Bar bar = bars.get(index);
                    if (bar == null || !bar.isValid()) {
                        continue;
                    }
                    Column current = columns.get(columns.size() - 1);
                    long highBox = floorBox(bar.high, boxSize);
                    long lowBox = floorBox(bar.low, boxSize);

                    if (current.rising) {
                        if (highBox > current.highBox) {
                            columns.set(columns.size() - 1,
                                    new Column(true, current.lowBox, highBox));
                        } else if (lowBox <= current.highBox - REVERSAL_BOXES) {
                            // Start one box below the last X, down to the bar's low box.
                            columns.add(new Column(false, lowBox, current.highBox - 1));
                        }
                    } else {
                        if (lowBox < current.lowBox) {
                            columns.set(columns.size() - 1,
                                    new Column(false, lowBox, current.highBox));
                        } else if (highBox >= current.lowBox + REVERSAL_BOXES) {
                            // Start one box above the last O, up to the bar's high box.
                            columns.add(new Column(true, current.lowBox + 1, highBox));
                        }
                    }
                }
            }
        }

        return new PnfChart(boxSize, columns);
    }

    private static long floorBox(double price, int boxSize) {
        return (long) Math.floor(price / boxSize);
    }

    public boolean isEmpty() {
        return columns.isEmpty();
    }

    public Column lastColumn() {
        return columns.get(columns.size() - 1);
    }

    /**
     * Takes the newest columns whose combined price range fits {@code maxRows}.
     * The latest column is always included, even if it is taller than maxRows.
     * Any spare rows are padded evenly above and below the visible data.
     */
    public Viewport viewport(int maxRows) {
        int rowLimit = Math.max(1, maxRows);
        if (columns.isEmpty()) {
            return new Viewport(new ArrayList<>(), 0, 0);
        }

        int first = columns.size() - 1;
        Column latest = columns.get(first);
        long low = latest.lowBox;
        long high = latest.highBox;

        while (first > 0) {
            Column older = columns.get(first - 1);
            long nextLow = Math.min(low, older.lowBox);
            long nextHigh = Math.max(high, older.highBox);
            if (nextHigh - nextLow + 1 > rowLimit) {
                break;
            }
            low = nextLow;
            high = nextHigh;
            first--;
        }

        long spare = rowLimit - (high - low + 1);
        if (spare > 0) {
            long below = spare / 2;
            low -= below;
            high += spare - below;
        }

        return new Viewport(new ArrayList<>(columns.subList(first, columns.size())), low, high);
    }
}
