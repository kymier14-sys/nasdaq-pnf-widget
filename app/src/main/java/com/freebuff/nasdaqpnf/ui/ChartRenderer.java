package com.freebuff.nasdaqpnf.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;

import com.freebuff.nasdaqpnf.data.MarketData;
import com.freebuff.nasdaqpnf.pnf.PnfChart;
import com.freebuff.nasdaqpnf.util.Formats;

/**
 * Draws the complete widget surface into one bitmap. RemoteViews only needs a
 * single ImageView, and the same drawing works on any launcher.
 */
public final class ChartRenderer {
    private static final long MAX_BITMAP_PIXELS = 200_000L;

    private static final int BG_TOP = 0xFF121F36;
    private static final int BG_BOTTOM = 0xFF0A1120;
    private static final int BORDER = 0xFF22314A;
    private static final int GRID = 0xFF1A2940;
    private static final int TEXT = 0xFFF1F5F9;
    private static final int MUTED = 0xFF8296B2;
    private static final int UP = 0xFF34D399;
    private static final int DOWN = 0xFFFB7185;

    private static final Typeface SANS = Typeface.create("sans-serif", Typeface.NORMAL);
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);

    private ChartRenderer() {
    }

    private static final class Surface {
        Bitmap bitmap;
        Canvas canvas;
        int width;
        int height;
        float scale;
    }

    public static Bitmap renderWidget(Context context, MarketData data, PnfChart chart,
                                      int widthPx, int heightPx) {
        if (chart == null || chart.isEmpty()) {
            return renderState(context, widthPx, heightPx, "Waiting for data", "Tap refresh to try again");
        }
        Surface sf = createSurface(context, widthPx, heightPx);
        drawHeader(sf, data);
        drawChart(sf, data, chart);
        drawFooter(sf, data, chart);
        return sf.bitmap;
    }

    public static Bitmap renderState(Context context, int widthPx, int heightPx,
                                     String title, String detail) {
        Surface sf = createSurface(context, widthPx, heightPx);
        Canvas canvas = sf.canvas;
        float s = sf.scale;
        float pad = 15f * s;

        Paint small = textPaint(9.4f * s, MUTED, MEDIUM);
        small.setLetterSpacing(0.08f);
        canvas.drawText("NASDAQ COMPOSITE", pad, 22f * s, small);
        Paint heading = textPaint(16f * s, TEXT, BOLD);
        canvas.drawText("Point & Figure", pad, 46f * s, heading);

        float maxWidth = sf.width - 2f * pad;
        Paint titlePaint = textPaint(13.5f * s, TEXT, BOLD);
        titlePaint.setTextAlign(Paint.Align.CENTER);
        String fittedTitle = fitText(titlePaint, title, 13.5f * s, 9.5f * s, maxWidth);
        canvas.drawText(fittedTitle, sf.width / 2f, sf.height * 0.56f, titlePaint);

        Paint detailPaint = textPaint(9.5f * s, MUTED, SANS);
        detailPaint.setTextAlign(Paint.Align.CENTER);
        String fittedDetail = fitText(detailPaint, detail, 9.5f * s, 7.2f * s, maxWidth);
        canvas.drawText(fittedDetail, sf.width / 2f, sf.height * 0.56f + 18f * s, detailPaint);

        Paint foot = textPaint(8.4f * s, MUTED, MEDIUM);
        canvas.drawText("3-box reversal", pad, sf.height - 13f * s, foot);
        return sf.bitmap;
    }

    private static Surface createSurface(Context context, int widthPx, int heightPx) {
        float density = context.getResources().getDisplayMetrics().density;
        if (widthPx < 1) {
            widthPx = 1;
        }
        if (heightPx < 1) {
            heightPx = 1;
        }

        long pixels = (long) widthPx * heightPx;
        float shrink = 1f;
        if (pixels > MAX_BITMAP_PIXELS) {
            shrink = (float) Math.sqrt((double) MAX_BITMAP_PIXELS / (double) pixels);
            widthPx = Math.max(1, Math.round(widthPx * shrink));
            heightPx = Math.max(1, Math.round(heightPx * shrink));
        }

        Surface sf = new Surface();
        sf.width = widthPx;
        sf.height = heightPx;
        sf.scale = density * shrink;
        sf.bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888);
        sf.canvas = new Canvas(sf.bitmap);
        drawBackground(sf);
        return sf;
    }

    private static void drawBackground(Surface sf) {
        Canvas canvas = sf.canvas;
        float s = sf.scale;
        float radius = 20f * s;
        RectF bounds = new RectF(0f, 0f, sf.width, sf.height);

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setShader(new LinearGradient(0f, 0f, 0f, sf.height, BG_TOP, BG_BOTTOM,
                Shader.TileMode.CLAMP));
        canvas.drawRoundRect(bounds, radius, radius, fill);

        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1f, 1f * s));
        stroke.setColor(BORDER);
        float inset = 0.5f * s;
        RectF border = new RectF(inset, inset, sf.width - inset, sf.height - inset);
        canvas.drawRoundRect(border, radius, radius, stroke);
    }

    private static void drawHeader(Surface sf, MarketData data) {
        Canvas canvas = sf.canvas;
        float s = sf.scale;
        float pad = 15f * s;
        float right = sf.width - pad;

        Paint label = textPaint(9.4f * s, MUTED, MEDIUM);
        label.setLetterSpacing(0.08f);
        canvas.drawText("NASDAQ COMPOSITE", pad, 22f * s, label);

        Paint title = textPaint(16f * s, TEXT, BOLD);
        canvas.drawText("Point & Figure", pad, 46.5f * s, title);

        Paint pricePaint = textPaint(21f * s, TEXT, BOLD);
        pricePaint.setTextAlign(Paint.Align.RIGHT);
        String price = fitText(pricePaint, Formats.price(data.price), 21f * s, 12.5f * s,
                sf.width * 0.50f);
        canvas.drawText(price, right, 31.5f * s, pricePaint);

        int changeColor = data.change > 0 ? UP : (data.change < 0 ? DOWN : MUTED);
        Paint changePaint = textPaint(10.5f * s, changeColor, MEDIUM);
        changePaint.setTextAlign(Paint.Align.RIGHT);
        String change = fitText(changePaint,
                Formats.changeWithPercent(data.change, data.changePercent),
                10.5f * s, 7.6f * s, sf.width * 0.47f);
        canvas.drawText(change, right, 48f * s, changePaint);
    }

    private static void drawChart(Surface sf, MarketData data, PnfChart chart) {
        Canvas canvas = sf.canvas;
        float s = sf.scale;
        float pad = 15f * s;
        float plotLeft = pad;
        float plotRight = sf.width - pad - 50f * s;
        float plotTop = 56f * s;
        float plotBottom = sf.height - 33f * s;
        float chartWidth = plotRight - plotLeft;
        float chartHeight = plotBottom - plotTop;
        if (chartWidth < 20f * s || chartHeight < 20f * s) {
            return;
        }

        int maxRows = clamp(Math.round(chartHeight / (7.6f * s)), 11, 20);
        PnfChart.Viewport viewport = chart.viewport(maxRows);
        int rows = viewport.rowCount();
        int cols = viewport.columns.size();
        if (rows <= 0 || cols <= 0) {
            return;
        }
        float cellW = chartWidth / cols;
        float cellH = chartHeight / rows;

        // Grid at box boundaries.
        Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
        grid.setStyle(Paint.Style.STROKE);
        grid.setStrokeWidth(Math.max(1f, 0.65f * s));
        grid.setColor(GRID);
        for (int c = 0; c <= cols; c++) {
            float x = plotLeft + c * cellW;
            canvas.drawLine(x, plotTop, x, plotBottom, grid);
        }
        for (int r = 0; r <= rows; r++) {
            float y = plotTop + r * cellH;
            canvas.drawLine(plotLeft, y, plotRight, y, grid);
        }

        // Soft highlight behind the newest column.
        Paint highlight = new Paint(Paint.ANTI_ALIAS_FLAG);
        highlight.setStyle(Paint.Style.FILL);
        highlight.setColor(0x1860A5FA);
        canvas.drawRect(plotLeft + (cols - 1) * cellW, plotTop, plotRight, plotBottom, highlight);

        // Last price as a dashed guide line.
        long priceBox = (long) Math.floor(data.price / chart.boxSize);
        if (priceBox >= viewport.lowBox && priceBox <= viewport.highBox) {
            float y = rowCenter(viewport, priceBox, plotTop, cellH);
            Paint guide = new Paint(Paint.ANTI_ALIAS_FLAG);
            guide.setStyle(Paint.Style.STROKE);
            guide.setStrokeWidth(Math.max(1f, 1f * s));
            guide.setColor(0xA060A5FA);
            guide.setPathEffect(new DashPathEffect(new float[]{3.5f * s, 3.5f * s}, 0f));
            canvas.drawLine(plotLeft, y, plotRight, y, guide);
        }

        // X and O markers.
        float markerSpan = Math.min(cellW, cellH);
        float radius = markerSpan * 0.29f;
        float strokeWidth = Math.min(radius * 0.55f, Math.max(1.15f * s, radius * 0.30f));
        Paint xPaint = markerPaint(UP, strokeWidth);
        Paint oPaint = markerPaint(DOWN, strokeWidth);

        for (int c = 0; c < cols; c++) {
            PnfChart.Column column = viewport.columns.get(c);
            float cx = plotLeft + (c + 0.5f) * cellW;
            for (long box = column.lowBox; box <= column.highBox; box++) {
                float cy = rowCenter(viewport, box, plotTop, cellH);
                if (column.rising) {
                    canvas.drawLine(cx - radius, cy - radius, cx + radius, cy + radius, xPaint);
                    canvas.drawLine(cx - radius, cy + radius, cx + radius, cy - radius, xPaint);
                } else {
                    canvas.drawCircle(cx, cy, radius, oPaint);
                }
            }
        }

        // Price axis labels.
        Paint axis = textPaint(8.1f * s, MUTED, MEDIUM);
        axis.setTextAlign(Paint.Align.LEFT);
        float axisX = plotRight + 6f * s;
        for (int r = 0; r < rows; r += 4) {
            drawAxisLabel(canvas, axis, chart, viewport, r, axisX, plotTop, cellH);
        }
        int bottomRow = rows - 1;
        if (bottomRow - (bottomRow / 4) * 4 >= 2) {
            drawAxisLabel(canvas, axis, chart, viewport, bottomRow, axisX, plotTop, cellH);
        }
    }

    private static void drawFooter(Surface sf, MarketData data, PnfChart chart) {
        Canvas canvas = sf.canvas;
        float s = sf.scale;
        float pad = 15f * s;
        float iconReserve = 40f * s;
        float rightEdge = sf.width - pad - iconReserve;
        float totalWidth = rightEdge - pad;
        if (totalWidth <= 0f) {
            return;
        }

        float baseline = sf.height - 13f * s;
        Paint rightPaint = textPaint(8.4f * s, MUTED, MEDIUM);
        rightPaint.setTextAlign(Paint.Align.RIGHT);
        String rightText = "As of " + data.asOfLabel;
        rightText = fitText(rightPaint, rightText, 8.4f * s, 7f * s, totalWidth * 0.42f);
        float rightWidth = rightPaint.measureText(rightText);
        canvas.drawText(rightText, rightEdge, baseline, rightPaint);

        Paint leftPaint = textPaint(8.4f * s, MUTED, MEDIUM);
        String leftText = chart.boxSize + "-pt box · 3-box reversal";
        float leftMax = totalWidth - rightWidth - 5f * s;
        if (leftMax > 10f * s) {
            leftText = fitText(leftPaint, leftText, 8.4f * s, 6.8f * s, leftMax);
            canvas.drawText(leftText, pad, baseline, leftPaint);
        }
    }

    private static void drawAxisLabel(Canvas canvas, Paint axis, PnfChart chart,
                                      PnfChart.Viewport viewport, int row, float x,
                                      float plotTop, float cellH) {
        long value = (viewport.highBox - row) * chart.boxSize;
        float centreY = plotTop + (row + 0.5f) * cellH;
        float baseline = centreY + axis.getTextSize() * 0.36f;
        canvas.drawText(Formats.axis(value), x, baseline, axis);
    }

    private static float rowCenter(PnfChart.Viewport viewport, long box, float plotTop,
                                   float cellH) {
        return plotTop + (viewport.highBox - box + 0.5f) * cellH;
    }

    private static Paint markerPaint(int color, float strokeWidth) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
        paint.setStrokeWidth(strokeWidth);
        return paint;
    }

    private static Paint textPaint(float sizePx, int color, Typeface typeface) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(sizePx);
        paint.setColor(color);
        paint.setTypeface(typeface);
        return paint;
    }

    /** Shrinks text to fit, then ellipsizes if it is still too wide. */
    private static String fitText(Paint paint, String text, float startSize, float minSize,
                                  float maxWidth) {
        float size = startSize;
        paint.setTextSize(size);
        float step = Math.max(0.35f, startSize * 0.035f);
        while (size > minSize && paint.measureText(text) > maxWidth) {
            size = Math.max(minSize, size - step);
            paint.setTextSize(size);
        }
        if (paint.measureText(text) <= maxWidth) {
            return text;
        }
        TextPaint textPaint = new TextPaint(paint);
        return TextUtils.ellipsize(text, textPaint, maxWidth, TextUtils.TruncateAt.END).toString();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
