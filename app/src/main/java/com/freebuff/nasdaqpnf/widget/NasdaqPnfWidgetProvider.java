package com.freebuff.nasdaqpnf.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.widget.RemoteViews;

import com.freebuff.nasdaqpnf.MainActivity;
import com.freebuff.nasdaqpnf.R;
import com.freebuff.nasdaqpnf.data.MarketData;
import com.freebuff.nasdaqpnf.data.MarketRepository;
import com.freebuff.nasdaqpnf.pnf.PnfChart;
import com.freebuff.nasdaqpnf.ui.ChartRenderer;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Home-screen widget provider. Cached chart data is shown at once, then one
 * background fetch refreshes the chart and the saved snapshot.
 */
public class NasdaqPnfWidgetProvider extends AppWidgetProvider {
    public static final String ACTION_REFRESH = "com.freebuff.nasdaqpnf.action.REFRESH";

    private static final int DEFAULT_WIDTH_DP = 250;
    private static final int DEFAULT_HEIGHT_DP = 180;
    private static final int MIN_WIDTH_DP = 200;
    private static final int MIN_HEIGHT_DP = 140;
    private static final int MAX_WIDTH_DP = 700;
    private static final int MAX_HEIGHT_DP = 500;
    private static final int REFRESH_REQUEST_OFFSET = 100_000;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final AtomicBoolean FETCH_IN_FLIGHT = new AtomicBoolean(false);

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        boolean isUpdate = AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(action);
        boolean isRefresh = ACTION_REFRESH.equals(action);

        if (!isUpdate && !isRefresh) {
            super.onReceive(context, intent);
            return;
        }

        final Context app = context.getApplicationContext();
        MarketData cached = MarketRepository.loadCached(app);
        boolean hasCache = cached != null && cached.hasPrices();

        if (hasCache) {
            // A refresh tap already shows a chart. Only new or periodic updates
            // need the cached bitmap drawn again.
            if (isUpdate) {
                updateAllWidgets(app, cached);
            }
        } else {
            showStateAllWidgets(app, "Loading NASDAQ data…", "Fetching the latest chart");
        }

        // Coalesce rapid refresh taps and duplicate system broadcasts into one
        // network fetch. That fetch updates every widget when it finishes.
        if (!FETCH_IN_FLIGHT.compareAndSet(false, true)) {
            return;
        }

        final PendingResult pendingResult = goAsync();
        EXECUTOR.execute(() -> {
            try {
                MarketData fresh = MarketRepository.fetchAndCache(app);
                updateAllWidgets(app, fresh);
            } catch (Exception e) {
                MarketData fallback = MarketRepository.loadCached(app);
                if (fallback != null && fallback.hasPrices()) {
                    updateAllWidgets(app, fallback);
                } else {
                    showStateAllWidgets(app, "Could not load data", "Tap refresh to try again");
                }
            } finally {
                FETCH_IN_FLIGHT.set(false);
                pendingResult.finish();
            }
        });
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager,
                                          int appWidgetId, Bundle newOptions) {
        MarketData cached = MarketRepository.loadCached(context);
        if (cached != null && cached.hasPrices()) {
            updateWidget(context, appWidgetManager, appWidgetId, cached,
                    PnfChart.from(cached.bars, PnfChart.boxSizeFor(cached.price)));
        }
    }

    private static void updateAllWidgets(Context context, MarketData data) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        PnfChart chart = PnfChart.from(data.bars, PnfChart.boxSizeFor(data.price));
        for (int id : widgetIds(context, manager)) {
            updateWidget(context, manager, id, data, chart);
        }
    }

    private static void updateWidget(Context context, AppWidgetManager manager, int widgetId,
                                     MarketData data, PnfChart chart) {
        int[] sizePx = widgetSizePx(context, manager, widgetId);
        Bitmap bitmap = ChartRenderer.renderWidget(context, data, chart, sizePx[0], sizePx[1]);
        pushBitmap(context, manager, widgetId, bitmap);
    }

    private static void showStateAllWidgets(Context context, String title, String detail) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        for (int id : widgetIds(context, manager)) {
            int[] sizePx = widgetSizePx(context, manager, id);
            Bitmap bitmap = ChartRenderer.renderState(context, sizePx[0], sizePx[1], title, detail);
            pushBitmap(context, manager, id, bitmap);
        }
    }

    private static int[] widgetIds(Context context, AppWidgetManager manager) {
        ComponentName provider = new ComponentName(context, NasdaqPnfWidgetProvider.class);
        return manager.getAppWidgetIds(provider);
    }

    private static void pushBitmap(Context context, AppWidgetManager manager, int widgetId,
                                   Bitmap bitmap) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_nasdaq_pnf);
        views.setImageViewBitmap(R.id.widget_image, bitmap);

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPendingIntent = PendingIntent.getActivity(
                context, widgetId, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_image, openPendingIntent);

        Intent refreshIntent = new Intent(context, NasdaqPnfWidgetProvider.class);
        refreshIntent.setAction(ACTION_REFRESH);
        PendingIntent refreshPendingIntent = PendingIntent.getBroadcast(
                context, REFRESH_REQUEST_OFFSET + widgetId, refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_refresh, refreshPendingIntent);

        manager.updateAppWidget(widgetId, views);
    }

    private static int[] widgetSizePx(Context context, AppWidgetManager manager, int widgetId) {
        Bundle options = manager.getAppWidgetOptions(widgetId);
        boolean landscape = context.getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;

        // Launchers report the portrait size in MIN_* and the landscape size in
        // MAX_*. Missing or zero values fall back to the portrait keys, then defaults.
        int widthDp = optionDp(options,
                landscape ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
                        : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        int heightDp = optionDp(options,
                landscape ? AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT
                        : AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
        if (widthDp <= 0 || heightDp <= 0) {
            widthDp = optionDp(options, AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,
                    DEFAULT_WIDTH_DP);
            heightDp = optionDp(options, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,
                    DEFAULT_HEIGHT_DP);
        }
        widthDp = clamp(widthDp, MIN_WIDTH_DP, MAX_WIDTH_DP);
        heightDp = clamp(heightDp, MIN_HEIGHT_DP, MAX_HEIGHT_DP);

        float density = context.getResources().getDisplayMetrics().density;
        return new int[]{
                Math.round(widthDp * density),
                Math.round(heightDp * density)
        };
    }

    private static int optionDp(Bundle options, String key, int fallback) {
        if (options == null) {
            return fallback;
        }
        int value = options.getInt(key, fallback);
        return value > 0 ? value : fallback;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
