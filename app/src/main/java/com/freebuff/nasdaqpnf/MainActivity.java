package com.freebuff.nasdaqpnf;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageButton;
import android.widget.TextView;

import com.freebuff.nasdaqpnf.data.MarketData;
import com.freebuff.nasdaqpnf.data.MarketRepository;
import com.freebuff.nasdaqpnf.pnf.PnfChart;
import com.freebuff.nasdaqpnf.ui.PnfChartView;
import com.freebuff.nasdaqpnf.util.Formats;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Main screen: the same point-and-figure chart at a larger size. */
public class MainActivity extends Activity {
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ExecutorService executor;

    private PnfChartView chartView;
    private TextView priceText;
    private TextView changeText;
    private TextView boxText;
    private TextView asOfText;
    private TextView statusText;
    private ImageButton refreshButton;

    private MarketData currentData;
    private boolean loading;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        chartView = findViewById(R.id.chart_view);
        priceText = findViewById(R.id.price_text);
        changeText = findViewById(R.id.change_text);
        boxText = findViewById(R.id.box_text);
        asOfText = findViewById(R.id.as_of_text);
        statusText = findViewById(R.id.status_text);
        refreshButton = findViewById(R.id.refresh_button);

        executor = Executors.newSingleThreadExecutor();
        refreshButton.setOnClickListener(view -> refresh());

        MarketData cached = MarketRepository.loadCached(this);
        if (cached != null && cached.hasPrices()) {
            showData(cached);
        } else {
            chartView.setMessage(getString(R.string.loading_chart));
        }
        refresh();
    }

    private void refresh() {
        if (loading) {
            return;
        }
        loading = true;
        refreshButton.setEnabled(false);
        refreshButton.setAlpha(0.45f);
        statusText.setText(R.string.loading_status);

        final Context app = getApplicationContext();
        executor.execute(() -> {
            try {
                final MarketData fresh = MarketRepository.fetchAndCache(app);
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    loading = false;
                    setRefreshEnabled(true);
                    showData(fresh);
                    statusText.setText(R.string.chart_legend);
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    loading = false;
                    setRefreshEnabled(true);
                    if (currentData == null) {
                        chartView.setMessage(getString(R.string.could_not_load_chart));
                        statusText.setText(R.string.check_connection);
                    } else {
                        statusText.setText("Could not refresh. Showing the saved chart.");
                    }
                });
            }
        });
    }

    private void setRefreshEnabled(boolean enabled) {
        refreshButton.setEnabled(enabled);
        refreshButton.setAlpha(enabled ? 1f : 0.45f);
    }

    private void showData(MarketData data) {
        currentData = data;
        PnfChart chart = PnfChart.from(data.bars, PnfChart.boxSizeFor(data.price));
        chartView.setData(data, chart);

        priceText.setText(Formats.price(data.price));
        changeText.setText(Formats.changeWithPercent(data.change, data.changePercent));
        int colorRes = data.change > 0 ? R.color.up
                : (data.change < 0 ? R.color.down : R.color.muted);
        changeText.setTextColor(getColor(colorRes));
        boxText.setText(chart.boxSize + "-pt box");
        asOfText.setText("As of " + data.asOfLabel);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mainHandler.removeCallbacksAndMessages(null);
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
