package com.freebuff.nasdaqpnf.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Fetches NASDAQ Composite (^IXIC) daily bars from Yahoo Finance's public chart
 * endpoint, parses them, and keeps the last good snapshot in SharedPreferences.
 */
public final class MarketRepository {
    private static final String PREFS = "nasdaq_pnf_cache";
    private static final String KEY_SNAPSHOT = "snapshot_v1";
    private static final String CHART_URL =
            "https://query1.finance.yahoo.com/v8/finance/chart/%5EIXIC?range=2y&interval=1d";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) NasdaqPnfWidget/1.0";

    private static final TimeZone NEW_YORK = TimeZone.getTimeZone("America/New_York");

    private MarketRepository() {
    }

    /** Downloads and parses a fresh snapshot, then caches it. Call from a worker thread. */
    public static MarketData fetchAndCache(Context context) throws IOException {
        Context app = context.getApplicationContext();
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(CHART_URL).openConnection();
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(10_000);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept", "application/json");

            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("Market data request failed with HTTP " + status);
            }

            String body;
            try (InputStream input = connection.getInputStream()) {
                body = readAll(input);
            }

            MarketData data = parse(body);
            save(app, data);
            return data;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Could not read the market data", e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /** Returns the last saved snapshot, or null when no usable cache exists. */
    public static MarketData loadCached(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_SNAPSHOT, null);
        if (raw == null) {
            return null;
        }
        try {
            JSONObject root = new JSONObject(raw);
            JSONArray rows = root.optJSONArray("bars");
            if (rows == null || rows.length() == 0) {
                return null;
            }
            List<Bar> bars = new ArrayList<>();
            for (int i = 0; i < rows.length(); i++) {
                JSONArray row = rows.optJSONArray(i);
                if (row == null || row.length() < 5) {
                    continue;
                }
                Bar bar = new Bar(row.getString(0), row.getDouble(1), row.getDouble(2),
                        row.getDouble(3), row.getDouble(4));
                if (bar.isValid()) {
                    bars.add(bar);
                }
            }
            if (bars.isEmpty()) {
                return null;
            }
            MarketData data = new MarketData(
                    bars,
                    root.getDouble("price"),
                    root.getDouble("change"),
                    root.getDouble("changePercent"),
                    root.getString("asOf"));
            return data.hasPrices() ? data : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static void save(Context context, MarketData data) throws Exception {
        JSONArray rows = new JSONArray();
        for (Bar bar : data.bars) {
            JSONArray row = new JSONArray();
            row.put(bar.dateIso);
            row.put(bar.open);
            row.put(bar.high);
            row.put(bar.low);
            row.put(bar.close);
            rows.put(row);
        }
        JSONObject root = new JSONObject();
        root.put("bars", rows);
        root.put("price", data.price);
        root.put("change", data.change);
        root.put("changePercent", data.changePercent);
        root.put("asOf", data.asOfLabel);

        context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SNAPSHOT, root.toString())
                .apply();
    }

    /** Parses a Yahoo Finance chart response. Visible for unit tests. */
    static MarketData parse(String body) throws Exception {
        JSONObject root = new JSONObject(body);
        JSONObject chart = root.optJSONObject("chart");
        if (chart == null) {
            throw new IOException("Missing chart in market data");
        }
        JSONArray results = chart.optJSONArray("result");
        if (results == null || results.length() == 0) {
            throw new IOException("Empty chart result in market data");
        }

        JSONObject result = results.getJSONObject(0);
        JSONArray timestamps = result.getJSONArray("timestamp");
        JSONObject indicators = result.optJSONObject("indicators");
        JSONArray quotes = indicators != null ? indicators.optJSONArray("quote") : null;
        if (quotes == null || quotes.length() == 0) {
            throw new IOException("Missing quote data in market data");
        }
        JSONObject quote = quotes.getJSONObject(0);
        JSONArray opens = quote.optJSONArray("open");
        JSONArray highs = quote.optJSONArray("high");
        JSONArray lows = quote.optJSONArray("low");
        JSONArray closes = quote.optJSONArray("close");
        if (highs == null || lows == null || closes == null) {
            throw new IOException("Missing price columns in market data");
        }

        SimpleDateFormat isoFormat = isoFormat();
        SimpleDateFormat labelFormat = labelFormat();
        List<Bar> bars = new ArrayList<>();

        int count = timestamps.length();
        for (int i = 0; i < count; i++) {
            if (highs.isNull(i) || lows.isNull(i) || closes.isNull(i)) {
                continue;
            }
            double close = closes.optDouble(i, Double.NaN);
            double high = highs.optDouble(i, Double.NaN);
            double low = lows.optDouble(i, Double.NaN);
            double open = opens != null && !opens.isNull(i)
                    ? opens.optDouble(i, close) : close;
            if (!Double.isFinite(open)) {
                open = close;
            }
            String dateIso = isoFormat.format(new Date(timestamps.getLong(i) * 1000L));
            Bar bar = new Bar(dateIso, open, high, low, close);
            if (bar.isValid()) {
                bars.add(bar);
            }
        }
        if (bars.isEmpty()) {
            throw new IOException("No valid price bars in market data");
        }

        JSONObject meta = result.optJSONObject("meta");
        double marketPrice = meta != null
                ? meta.optDouble("regularMarketPrice", Double.NaN) : Double.NaN;
        if (!Double.isFinite(marketPrice) || marketPrice <= 0) {
            marketPrice = bars.get(bars.size() - 1).close;
        }

        // During a session Yahoo can report today's quote in "meta" before a daily
        // bar exists. Add that partial bar so the chart reflects today's range.
        if (meta != null) {
            double marketTime = meta.optDouble("regularMarketTime", Double.NaN);
            double dayHigh = meta.optDouble("regularMarketDayHigh", Double.NaN);
            double dayLow = meta.optDouble("regularMarketDayLow", Double.NaN);
            if (Double.isFinite(marketTime) && Double.isFinite(dayHigh)
                    && Double.isFinite(dayLow) && dayHigh >= dayLow && dayLow > 0) {
                String priceDate = isoFormat.format(new Date((long) (marketTime * 1000L)));
                Bar last = bars.get(bars.size() - 1);
                if (priceDate.compareTo(last.dateIso) > 0) {
                    double high = Math.max(dayHigh, marketPrice);
                    double low = Math.min(dayLow, marketPrice);
                    bars.add(new Bar(priceDate, marketPrice, high, low, marketPrice));
                }
            }
        }

        double previousClose = bars.size() > 1
                ? bars.get(bars.size() - 2).close
                : (meta != null ? meta.optDouble("chartPreviousClose", marketPrice) : marketPrice);
        if (!Double.isFinite(previousClose) || previousClose <= 0) {
            previousClose = marketPrice;
        }
        double change = marketPrice - previousClose;
        double changePercent = previousClose != 0 ? (change / previousClose) * 100.0 : 0.0;

        Bar latest = bars.get(bars.size() - 1);
        String asOfLabel = labelFormat.format(isoFormat.parse(latest.dateIso));

        return new MarketData(bars, marketPrice, change, changePercent, asOfLabel);
    }

    private static SimpleDateFormat isoFormat() {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        format.setTimeZone(NEW_YORK);
        return format;
    }

    private static SimpleDateFormat labelFormat() {
        SimpleDateFormat format = new SimpleDateFormat("MMM d", Locale.US);
        format.setTimeZone(NEW_YORK);
        return format;
    }

    private static String readAll(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) {
            output.write(buffer, 0, read);
        }
        return output.toString(StandardCharsets.UTF_8.name());
    }
}
