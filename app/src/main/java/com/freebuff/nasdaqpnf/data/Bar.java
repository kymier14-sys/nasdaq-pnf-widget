package com.freebuff.nasdaqpnf.data;

/** One daily price bar for the NASDAQ Composite. */
public final class Bar {
    /** Trading date in New York, formatted as yyyy-MM-dd. */
    public final String dateIso;
    public final double open;
    public final double high;
    public final double low;
    public final double close;

    public Bar(String dateIso, double open, double high, double low, double close) {
        this.dateIso = dateIso;
        this.open = open;
        this.high = high;
        this.low = low;
        this.close = close;
    }

    public boolean isValid() {
        return Double.isFinite(open) && Double.isFinite(high) && Double.isFinite(low)
                && Double.isFinite(close) && high >= low && low > 0 && close > 0;
    }
}
