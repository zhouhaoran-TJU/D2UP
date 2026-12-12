package com.zhouhaoran.d2up;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 用 Canvas 绘制内容里的 diagram / plot / bars。 */
final class Figures {
    private Figures() {
    }

    static int palette(String name, int accent) {
        switch (name == null ? "" : name) {
            case "blue":
                return 0xFF3B82F6;
            case "green":
                return 0xFF10B981;
            case "orange":
                return 0xFFF59E0B;
            case "purple":
                return 0xFF8B5CF6;
            case "red":
                return 0xFFEF4444;
            case "gray":
                return 0xFF8A93A3;
            default:
                return accent;
        }
    }

    private static Paint paint(int color) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        return paint;
    }

    /** 在宽度内居中绘制多行文字，必要时缩小字号。 */
    private static void drawLabel(Canvas canvas, Paint paint, String label, float cx, float cy,
            float maxWidth, float baseSize) {
        String[] lines = label.split("\n");
        paint.setTextSize(baseSize);
        float widest = 0;
        for (String line : lines) {
            widest = Math.max(widest, paint.measureText(line));
        }
        if (widest > maxWidth && widest > 0) {
            paint.setTextSize(Math.max(baseSize * 0.6f, baseSize * maxWidth / widest));
        }
        Paint.FontMetrics fm = paint.getFontMetrics();
        float lineH = (fm.descent - fm.ascent) * 1.05f;
        float top = cy - lineH * lines.length / 2f;
        for (int i = 0; i < lines.length; i++) {
            float baseline = top + lineH * i - fm.ascent;
            canvas.drawText(lines[i], cx - paint.measureText(lines[i]) / 2f, baseline, paint);
        }
    }

    // ------------------------------------------------------------------ diagram

    static final class DiagramView extends View {
        private static final class Node {
            String id;
            String label;
            int row;
            int col;
            int span;
            int color;
            final RectF rect = new RectF();
        }

        private static final class Edge {
            Node from;
            Node to;
            String label;
            boolean dashed;
        }

        private final List<Node> nodes = new ArrayList<>();
        private final List<Edge> edges = new ArrayList<>();
        private final Paint fill = paint(0);
        private final Paint stroke = paint(0);
        private final Paint text = paint(Ui.TEXT);
        private final Paint line = paint(0xFF7B8494);
        private final Paint labelBg = paint(0xFFFFFFFF);
        private final Path path = new Path();
        private int rows = 1;
        private int cols = 1;
        private final float d;

        DiagramView(Context context, JSONObject block, int accent) {
            super(context);
            d = context.getResources().getDisplayMetrics().density;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(1.5f * d);
            line.setStrokeWidth(1.4f * d);
            line.setStyle(Paint.Style.STROKE);
            Map<String, Node> byId = new HashMap<>();
            JSONArray nodeArray = block.optJSONArray("nodes");
            for (int i = 0; nodeArray != null && i < nodeArray.length(); i++) {
                JSONObject item = nodeArray.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                Node node = new Node();
                node.id = item.optString("id");
                node.label = item.optString("label", node.id);
                node.row = Math.max(0, item.optInt("row", 0));
                node.col = Math.max(0, Math.min(3, item.optInt("col", 0)));
                node.span = Math.max(1, Math.min(4 - node.col, item.optInt("span", 1)));
                node.color = palette(item.optString("color", "accent"), accent);
                nodes.add(node);
                byId.put(node.id, node);
                rows = Math.max(rows, node.row + 1);
                cols = Math.max(cols, node.col + node.span);
            }
            JSONArray edgeArray = block.optJSONArray("edges");
            for (int i = 0; edgeArray != null && i < edgeArray.length(); i++) {
                JSONObject item = edgeArray.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                Edge edge = new Edge();
                edge.from = byId.get(item.optString("from"));
                edge.to = byId.get(item.optString("to"));
                edge.label = item.optString("label", "");
                edge.dashed = item.optBoolean("dashed", false);
                if (edge.from != null && edge.to != null && edge.from != edge.to) {
                    edges.add(edge);
                }
            }
        }

        private float nodeHeight() {
            return 48 * d;
        }

        private float rowGap() {
            return 34 * d;
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            float height = rows * nodeHeight() + (rows - 1) * rowGap() + 8 * d;
            setMeasuredDimension(width, Math.round(height));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float width = getWidth();
            float cellW = width / cols;
            float gapX = Math.min(10 * d, cellW * 0.08f);
            for (Node node : nodes) {
                float left = node.col * cellW + gapX;
                float right = (node.col + node.span) * cellW - gapX;
                float top = 4 * d + node.row * (nodeHeight() + rowGap());
                node.rect.set(left, top, right, top + nodeHeight());
            }
            for (Edge edge : edges) {
                drawEdge(canvas, edge);
            }
            float radius = 10 * d;
            for (Node node : nodes) {
                fill.setColor(Ui.light(node.color, 0.86f));
                stroke.setColor(node.color);
                canvas.drawRoundRect(node.rect, radius, radius, fill);
                canvas.drawRoundRect(node.rect, radius, radius, stroke);
                text.setColor(Ui.dark(node.color, 0.45f));
                text.setFakeBoldText(true);
                drawLabel(canvas, text, node.label, node.rect.centerX(), node.rect.centerY(),
                        node.rect.width() - 10 * d, 12.5f * d);
            }
        }

        private void drawEdge(Canvas canvas, Edge edge) {
            float[] start = clip(edge.from.rect, edge.to.rect.centerX(), edge.to.rect.centerY());
            float[] end = clip(edge.to.rect, edge.from.rect.centerX(), edge.from.rect.centerY());
            line.setPathEffect(edge.dashed ? new DashPathEffect(new float[]{6 * d, 4 * d}, 0) : null);
            path.reset();
            path.moveTo(start[0], start[1]);
            path.lineTo(end[0], end[1]);
            canvas.drawPath(path, line);
            double angle = Math.atan2(end[1] - start[1], end[0] - start[0]);
            float size = 7 * d;
            path.reset();
            path.moveTo(end[0], end[1]);
            path.lineTo((float) (end[0] - size * Math.cos(angle - 0.45)), (float) (end[1] - size * Math.sin(angle - 0.45)));
            path.lineTo((float) (end[0] - size * Math.cos(angle + 0.45)), (float) (end[1] - size * Math.sin(angle + 0.45)));
            path.close();
            Paint head = paint(line.getColor());
            canvas.drawPath(path, head);
            if (!edge.label.isEmpty()) {
                text.setFakeBoldText(false);
                text.setColor(Ui.SUB);
                text.setTextSize(10.5f * d);
                float cx = (start[0] + end[0]) / 2f;
                float cy = (start[1] + end[1]) / 2f;
                float w = text.measureText(edge.label) + 8 * d;
                float h = 15 * d;
                canvas.drawRoundRect(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, 4 * d, 4 * d, labelBg);
                drawLabel(canvas, text, edge.label, cx, cy, 200 * d, 10.5f * d);
            }
        }

        /** 从矩形中心指向 (tx, ty) 的射线与矩形边界的交点。 */
        private float[] clip(RectF rect, float tx, float ty) {
            float cx = rect.centerX();
            float cy = rect.centerY();
            float dx = tx - cx;
            float dy = ty - cy;
            if (dx == 0 && dy == 0) {
                return new float[]{cx, cy};
            }
            float hw = rect.width() / 2f + 2 * d;
            float hh = rect.height() / 2f + 2 * d;
            float t = Math.min(dx == 0 ? Float.MAX_VALUE : hw / Math.abs(dx),
                    dy == 0 ? Float.MAX_VALUE : hh / Math.abs(dy));
            return new float[]{cx + dx * t, cy + dy * t};
        }
    }

    // ------------------------------------------------------------------ plot

    static final class PlotView extends View {
        private static final int SAMPLES = 160;
        private final List<String> fns = new ArrayList<>();
        private final List<String> labels = new ArrayList<>();
        private final int[] colors;
        private final double xmin;
        private final double xmax;
        private double ymin;
        private double ymax;
        private final Paint axis = paint(0xFFB8BEC9);
        private final Paint grid = paint(0xFFEDEFF4);
        private final Paint curve = paint(0);
        private final Paint text = paint(Ui.SUB);
        private final Path path = new Path();
        private final float d;

        PlotView(Context context, JSONObject block, int accent) {
            super(context);
            d = context.getResources().getDisplayMetrics().density;
            colors = new int[]{accent, 0xFF3B82F6, 0xFFF59E0B};
            JSONArray curves = block.optJSONArray("curves");
            for (int i = 0; curves != null && i < curves.length() && i < 3; i++) {
                JSONObject item = curves.optJSONObject(i);
                if (item != null) {
                    fns.add(item.optString("fn"));
                    labels.add(item.optString("label", item.optString("fn")));
                }
            }
            double lo = block.optDouble("xmin", -3);
            double hi = block.optDouble("xmax", 3);
            if (!(hi > lo)) {
                lo = -3;
                hi = 3;
            }
            xmin = lo;
            xmax = hi;
            double autoMin = Double.MAX_VALUE;
            double autoMax = -Double.MAX_VALUE;
            for (String fn : fns) {
                for (int i = 0; i <= SAMPLES; i++) {
                    double y = PlotFunctions.eval(fn, xmin + (xmax - xmin) * i / SAMPLES);
                    if (!Double.isNaN(y) && !Double.isInfinite(y)) {
                        autoMin = Math.min(autoMin, y);
                        autoMax = Math.max(autoMax, y);
                    }
                }
            }
            if (autoMin == Double.MAX_VALUE) {
                autoMin = -1;
                autoMax = 1;
            }
            double pad = Math.max(1e-6, (autoMax - autoMin) * 0.08);
            ymin = block.has("ymin") ? block.optDouble("ymin", autoMin - pad) : autoMin - pad;
            ymax = block.has("ymax") ? block.optDouble("ymax", autoMax + pad) : autoMax + pad;
            if (!(ymax > ymin)) {
                ymin = autoMin - 1;
                ymax = autoMax + 1;
            }
            axis.setStrokeWidth(1.2f * d);
            grid.setStrokeWidth(1f * d);
            curve.setStyle(Paint.Style.STROKE);
            curve.setStrokeWidth(2.4f * d);
            curve.setStrokeCap(Paint.Cap.ROUND);
            curve.setStrokeJoin(Paint.Join.ROUND);
            text.setTextSize(10.5f * d);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            setMeasuredDimension(width, Math.round(Math.min(width * 0.62f, 260 * d) + 26 * d));
        }

        private static String fmt(double v) {
            if (Math.abs(v) >= 100 || v == Math.rint(v)) {
                return String.format(Locale.US, "%.0f", v);
            }
            return String.format(Locale.US, Math.abs(v) < 1 ? "%.2f" : "%.1f", v);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float left = 34 * d;
            float right = getWidth() - 8 * d;
            float top = 6 * d;
            float bottom = getHeight() - 42 * d;
            float w = right - left;
            float h = bottom - top;
            for (int i = 0; i <= 4; i++) {
                float y = top + h * i / 4f;
                canvas.drawLine(left, y, right, y, grid);
                canvas.drawText(fmt(ymax - (ymax - ymin) * i / 4), 2 * d, y + 4 * d, text);
                float x = left + w * i / 4f;
                canvas.drawLine(x, top, x, bottom, grid);
                String xl = fmt(xmin + (xmax - xmin) * i / 4);
                canvas.drawText(xl, x - text.measureText(xl) / 2, bottom + 14 * d, text);
            }
            if (ymin < 0 && ymax > 0) {
                float y0 = (float) (top + h * (ymax / (ymax - ymin)));
                canvas.drawLine(left, y0, right, y0, axis);
            }
            if (xmin < 0 && xmax > 0) {
                float x0 = (float) (left + w * (-xmin / (xmax - xmin)));
                canvas.drawLine(x0, top, x0, bottom, axis);
            }
            canvas.save();
            canvas.clipRect(left, top, right, bottom);
            for (int c = 0; c < fns.size(); c++) {
                curve.setColor(colors[c]);
                path.reset();
                boolean pen = false;
                for (int i = 0; i <= SAMPLES; i++) {
                    double xv = xmin + (xmax - xmin) * i / SAMPLES;
                    double yv = PlotFunctions.eval(fns.get(c), xv);
                    if (Double.isNaN(yv) || Double.isInfinite(yv)) {
                        pen = false;
                        continue;
                    }
                    yv = Math.max(ymin - (ymax - ymin), Math.min(ymax + (ymax - ymin), yv));
                    float px = (float) (left + w * (xv - xmin) / (xmax - xmin));
                    float py = (float) (top + h * (ymax - yv) / (ymax - ymin));
                    if (pen) {
                        path.lineTo(px, py);
                    } else {
                        path.moveTo(px, py);
                        pen = true;
                    }
                }
                canvas.drawPath(path, curve);
            }
            canvas.restore();
            float lx = left;
            float ly = getHeight() - 10 * d;
            Paint dot = paint(0);
            for (int c = 0; c < labels.size(); c++) {
                dot.setColor(colors[c]);
                canvas.drawRoundRect(lx, ly - 7 * d, lx + 14 * d, ly - 3 * d, 2 * d, 2 * d, dot);
                text.setColor(Ui.TEXT);
                canvas.drawText(labels.get(c), lx + 18 * d, ly, text);
                lx += 18 * d + text.measureText(labels.get(c)) + 16 * d;
                text.setColor(Ui.SUB);
            }
        }
    }

    // ------------------------------------------------------------------ bars

    static final class BarsView extends View {
        private final List<String> labels = new ArrayList<>();
        private final List<Double> values = new ArrayList<>();
        private final String unit;
        private final int accent;
        private final Paint text = paint(Ui.TEXT);
        private final Paint bar = paint(0);
        private final Paint track = paint(0xFFF0F2F6);
        private final float d;
        private double max = 0;

        BarsView(Context context, JSONObject block, int accent) {
            super(context);
            d = context.getResources().getDisplayMetrics().density;
            this.accent = accent;
            unit = block.optString("unit", "");
            JSONArray items = block.optJSONArray("items");
            for (int i = 0; items != null && i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item != null) {
                    labels.add(item.optString("label"));
                    double v = item.optDouble("value", 0);
                    values.add(v);
                    max = Math.max(max, Math.abs(v));
                }
            }
            text.setTextSize(12 * d);
        }

        private float rowH() {
            return 30 * d;
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            setMeasuredDimension(MeasureSpec.getSize(widthSpec), Math.round(labels.size() * rowH() + 4 * d));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float labelW = 0;
            for (String label : labels) {
                labelW = Math.max(labelW, text.measureText(label));
            }
            labelW = Math.min(labelW + 8 * d, getWidth() * 0.38f);
            float valueW = 64 * d;
            float barLeft = labelW;
            float barRight = getWidth() - valueW;
            for (int i = 0; i < labels.size(); i++) {
                float cy = i * rowH() + rowH() / 2f;
                text.setColor(Ui.TEXT);
                String label = labels.get(i);
                float size = 12 * d;
                text.setTextSize(size);
                while (text.measureText(label) > labelW - 6 * d && size > 8 * d) {
                    size -= 0.5f * d;
                    text.setTextSize(size);
                }
                canvas.drawText(label, 0, cy + 4 * d, text);
                text.setTextSize(12 * d);
                float r = 5 * d;
                canvas.drawRoundRect(barLeft, cy - 7 * d, barRight, cy + 7 * d, r, r, track);
                double v = values.get(i);
                float fraction = max <= 0 ? 0 : (float) (Math.abs(v) / max);
                bar.setColor(i % 2 == 0 ? accent : Ui.light(accent, 0.35f));
                canvas.drawRoundRect(barLeft, cy - 7 * d, barLeft + Math.max(2 * r, (barRight - barLeft) * fraction),
                        cy + 7 * d, r, r, bar);
                text.setColor(Ui.SUB);
                String value = PlotView.fmt(v) + unit;
                canvas.drawText(value, barRight + 6 * d, cy + 4 * d, text);
            }
        }
    }
}
