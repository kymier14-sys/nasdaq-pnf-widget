package com.freebuff.nasdaqpnf.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import com.freebuff.nasdaqpnf.data.MarketData;
import com.freebuff.nasdaqpnf.pnf.PnfChart;
import com.freebuff.nasdaqpnf.util.Formats;

/** Larger, directly drawn version of the widget chart for the app screen. */
public final class PnfChartView extends View {
    private static final int GRID = 0xFF1E2E47;
    private static final int MUTED = 0xFF8296B2;
    private static final int UP = 0xFF34D399;
    private static final int DOWN = 0xFFFB7185;

    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private final float density;
    private MarketData data;
    private PnfChart chart;
    private String message = "Loading chart…";

    public PnfChartView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
    }

    public PnfChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
    }

    public void setData(MarketData data, PnfChart chart) {
        this.data = data;
        this.chart = chart;
        if (data != null && chart != null) {
            setContentDescription("NASDAQ Composite point and figure chart. Latest price "
                    + Formats.price(data.price) + ". " + chart.boxSize
                    + " point box with three box reversal.");
        }
        invalidate();
    }

    public void setMessage(String message) {
        this.message = message;
        this.data = null;
        this.chart = null;
        setContentDescription(message);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (chart == null || chart.isEmpty() || data == null) {
            drawPlaceholder(canvas);
            return;
        }
        drawChart(canvas);
    }

    private void drawPlaceholder(Canvas canvas) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(MUTED);
        paint.setTextSize(dp(14f));
        paint.setTypeface(MEDIUM);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(message, getWidth() / 2f,
                getHeight() / 2f + paint.getTextSize() * 0.35f, paint);
    }

    private void drawChart(Canvas canvas) {
        float left = getPaddingLeft() + dp(2f);
        float right = getWidth() - getPaddingRight() - dp(54f);
        float top = getPaddingTop() + dp(4f);
        float bottom = getHeight() - getPaddingBottom() - dp(4f);
        float chartWidth = right - left;
        float chartHeight = bottom - top;
        if (chartWidth < dp(40f) || chartHeight < dp(40f)) {
            return;
        }

        int maxRows = clamp(Math.round(chartHeight / dp(16f)), 12, 24);
        PnfChart.Viewport viewport = chart.viewport(maxRows);
        int rows = viewport.rowCount();
        int cols = viewport.columns.size();
        if (rows <= 0 || cols <= 0) {
            return;
        }
        float cellW = chartWidth / cols;
        float cellH = chartHeight / rows;

        Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
        grid.setStyle(Paint.Style.STROKE);
        grid.setStrokeWidth(Math.max(1f, dp(0.8f)));
        grid.setColor(GRID);
        for (int c = 0; c <= cols; c++) {
            float x = left + c * cellW;
            canvas.drawLine(x, top, x, bottom, grid);
        }
        for (int r = 0; r <= rows; r++) {
            float y = top + r * cellH;
            canvas.drawLine(left, y, right, y, grid);
        }

        // Highlight the newest column.
        Paint highlight = new Paint(Paint.ANTI_ALIAS_FLAG);
        highlight.setStyle(Paint.Style.FILL);
        highlight.setColor(0x1460A5FA);
        RectF latest = new RectF(left + (cols - 1) * cellW, top, right, bottom);
        float highlightRadius = dp(8f);
        canvas.drawRoundRect(latest, highlightRadius, highlightRadius, highlight);

        // Last price guide.
        long priceBox = (long) Math.floor(data.price / chart.boxSize);
        if (priceBox >= viewport.lowBox && priceBox <= viewport.highBox) {
            float y = rowCenter(viewport, priceBox, top, cellH);
            Paint guide = new Paint(Paint.ANTI_ALIAS_FLAG);
            guide.setStyle(Paint.Style.STROKE);
            guide.setStrokeWidth(Math.max(1f, dp(1.2f)));
            guide.setColor(0xA060A5FA);
            guide.setPathEffect(new DashPathEffect(new float[]{dp(4f), dp(4f)}, 0f));
            canvas.drawLine(left, y, right, y, guide);
        }

        float markerSpan = Math.min(cellW, cellH);
        float radius = markerSpan * 0.30f;
        float strokeWidth = Math.min(radius * 0.55f, Math.max(dp(1.6f), radius * 0.24f));
        Paint xPaint = markerPaint(UP, strokeWidth);
        Paint oPaint = markerPaint(DOWN, strokeWidth);

        for (int c = 0; c < cols; c++) {
            PnfChart.Column column = viewport.columns.get(c);
            float cx = left + (c + 0.5f) * cellW;
            for (long box = column.lowBox; box <= column.highBox; box++) {
                float cy = rowCenter(viewport, box, top, cellH);
                if (column.rising) {
                    canvas.drawLine(cx - radius, cy - radius, cx + radius, cy + radius, xPaint);
                    canvas.drawLine(cx - radius, cy + radius, cx + radius, cy - radius, xPaint);
                } else {
                    canvas.drawCircle(cx, cy, radius, oPaint);
                }
            }
        }

        Paint axis = new Paint(Paint.ANTI_ALIAS_FLAG);
        axis.setColor(MUTED);
        axis.setTextSize(dp(9.5f));
        axis.setTypeface(MEDIUM);
        axis.setTextAlign(Paint.Align.LEFT);
        float axisX = right + dp(7f);
        for (int r = 0; r < rows; r += 4) {
            drawAxisLabel(canvas, axis, viewport, r, axisX, top, cellH);
        }
        int bottomRow = rows - 1;
        if (bottomRow - (bottomRow / 4) * 4 >= 2) {
            drawAxisLabel(canvas, axis, viewport, bottomRow, axisX, top, cellH);
        }
    }

    private void drawAxisLabel(Canvas canvas, Paint axis, PnfChart.Viewport viewport, int row,
                               float x, float top, float cellH) {
        long value = (viewport.highBox - row) * chart.boxSize;
        float centreY = top + (row + 0.5f) * cellH;
        float baseline = centreY + axis.getTextSize() * 0.36f;
        canvas.drawText(Formats.axis(value), x, baseline, axis);
    }

    private float rowCenter(PnfChart.Viewport viewport, long box, float top, float cellH) {
        return top + (viewport.highBox - box + 0.5f) * cellH;
    }

    private Paint markerPaint(int color, float strokeWidth) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
        paint.setStrokeWidth(strokeWidth);
        return paint;
    }

    private float dp(float value) {
        return value * density;
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
