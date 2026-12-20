package com.freebuff.nasdaqpnf.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Parsed market snapshot used by the chart and the widget header. Older prices first. */
public final class MarketData {
    public final List<Bar> bars;
    public final double price;
    public final double change;
    public final double changePercent;
    public final String asOfLabel;

    public MarketData(List<Bar> bars, double price, double change, double changePercent,
                      String asOfLabel) {
        this.bars = Collections.unmodifiableList(new ArrayList<>(bars));
        this.price = price;
        this.change = change;
        this.changePercent = changePercent;
        this.asOfLabel = asOfLabel;
    }

    public boolean hasPrices() {
        return !bars.isEmpty() && Double.isFinite(price) && price > 0;
    }
}
