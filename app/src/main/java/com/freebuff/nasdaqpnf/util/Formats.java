package com.freebuff.nasdaqpnf.util;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Number formatting shared by the widget bitmap and the app screen. */
public final class Formats {
    private Formats() {
    }

    public static String price(double value) {
        DecimalFormat format = new DecimalFormat("#,##0.00",
                DecimalFormatSymbols.getInstance(Locale.US));
        return format.format(value);
    }

    public static String change(double value) {
        return String.format(Locale.US, "%+,.2f", value);
    }

    public static String percent(double value) {
        return String.format(Locale.US, "%+.2f%%", value);
    }

    public static String changeWithPercent(double change, double percent) {
        return change(change) + " (" + percent(percent) + ")";
    }

    public static String axis(long value) {
        return String.format(Locale.US, "%,d", value);
    }
}
