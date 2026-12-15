package com.example.weather_history;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.RecyclerView;

import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.formatter.ValueFormatter;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DayAdapter extends RecyclerView.Adapter<DayAdapter.VH> {

    public static final int CENTER = 5000;
    private static final int COUNT = 2 * CENTER + 1;

    private static final Locale LT = new Locale("lt");
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("EEEE, yyyy-MM-dd", LT);
    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyy 'm.' LLLL", LT);
    private static final DateTimeFormatter WEEKDAY_FMT = DateTimeFormatter.ofPattern("EEE d", LT);
    private static final String COLD_COLOR = "#1565C0";
    private static final String[] COMPASS = {"Š", "ŠR", "R", "PR", "P", "PV", "V", "ŠV"};
    private static final int ARROW_STEP = 2; // rodyklė kas tiek valandų

    private LocalDate baseDate = LocalDate.now();
    private ViewMode mode = ViewMode.DAY;
    private WeatherApi.Place place;
    private Set<Metric> selected = Metric.defaults();
    private final Map<LocalDate, DayData> cache = new HashMap<>();
    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    private final Handler main = new Handler(Looper.getMainLooper());

    private int sharedScrollY = 0;
    private int currentPosition = CENTER;
    private final Set<VH> attached = new HashSet<>();
    private boolean syncing = false;

    // ------------------------------------------------------------ valdymas

    public void setSearch(WeatherApi.Place place, LocalDate baseDate, ViewMode mode) {
        this.place = place;
        this.baseDate = baseDate;
        this.mode = mode;
        this.sharedScrollY = 0;
        cache.clear();
        notifyDataSetChanged();
    }

    public void setSelected(Set<Metric> metrics) {
        this.selected = metrics;
        notifyDataSetChanged();
    }

    public void setCurrentPosition(int position) {
        currentPosition = position;
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    public void syncScroll() {
        syncing = true;
        for (VH h : attached) {
            if (h.scroll.getScrollY() != sharedScrollY) {
                h.scroll.scrollTo(0, sharedScrollY);
            }
        }
        syncing = false;
    }

    @Override
    public void onViewAttachedToWindow(@NonNull VH h) {
        super.onViewAttachedToWindow(h);
        attached.add(h);
        syncScroll();
    }

    @Override
    public void onViewDetachedFromWindow(@NonNull VH h) {
        super.onViewDetachedFromWindow(h);
        attached.remove(h);
    }

    // ------------------------------------------------------------ laikotarpiai

    private LocalDate periodStart(int position) {
        int off = position - CENTER;
        switch (mode) {
            case WEEK:
                return baseDate.with(DayOfWeek.MONDAY).plusWeeks(off);
            case MONTH:
                return baseDate.withDayOfMonth(1).plusMonths(off);
            default:
                return baseDate.plusDays(off);
        }
    }

    private LocalDate periodEnd(LocalDate start) {
        switch (mode) {
            case WEEK:
                return start.plusDays(6);
            case MONTH:
                return start.withDayOfMonth(start.lengthOfMonth());
            default:
                return start;
        }
    }

    private String periodLabel(LocalDate start) {
        LocalDate today = LocalDate.now();
        switch (mode) {
            case WEEK: {
                LocalDate end = start.plusDays(6);
                String s = "Savaitė: " + start + " – " + end;
                if (!today.isBefore(start) && !today.isAfter(end)) s += "  (ši savaitė)";
                return s;
            }
            case MONTH: {
                String s = capitalize(MONTH_FMT.format(start));
                if (today.getYear() == start.getYear() && today.getMonth() == start.getMonth()) {
                    s += "  (šis mėnuo)";
                }
                return s;
            }
            default: {
                String s = capitalize(DAY_FMT.format(start));
                long diff = ChronoUnit.DAYS.between(today, start);
                if (diff == 0) s += "  (šiandien)";
                else if (diff == -1) s += "  (vakar)";
                else if (diff == 1) s += "  (rytoj)";
                return s;
            }
        }
    }

    private static String capitalize(String s) {
        return s.substring(0, 1).toUpperCase(LT) + s.substring(1);
    }

    // ------------------------------------------------------------ RecyclerView

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_day, parent, false);
        final VH h = new VH(v);

        h.scroll.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener)
                (sv, x, y, oldX, oldY) -> {
                    if (syncing || sv.isInLayout()) return;
                    if (h.getBindingAdapterPosition() == currentPosition) {
                        sharedScrollY = y;
                    }
                });

        h.charts.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (h.scroll.getScrollY() != sharedScrollY) {
                syncing = true;
                h.scroll.scrollTo(0, sharedScrollY);
                syncing = false;
            }
        });
        return h;
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        final LocalDate start = periodStart(position);
        final LocalDate end = periodEnd(start);
        final ViewMode requestMode = mode;
        h.date = start;
        h.tvDay.setText(periodLabel(start));
        h.charts.removeAllViews();

        if (place == null) {
            showMessage(h, "Įveskite miestą ir spauskite „Ieškoti“");
            return;
        }

        DayData cached = cache.get(start);
        if (cached != null) {
            render(h, cached);
            return;
        }

        h.tvMessage.setVisibility(View.GONE);
        h.progress.setVisibility(View.VISIBLE);

        final WeatherApi.Place requestPlace = place;
        executor.execute(() -> {
            try {
                DayData d = WeatherApi.fetch(requestPlace, start, end, requestMode);
                main.post(() -> {
                    if (requestPlace != place) return;
                    cache.put(start, d);
                    if (start.equals(h.date)) render(h, d);
                });
            } catch (Exception e) {
                main.post(() -> {
                    if (requestPlace == place && start.equals(h.date)) {
                        showMessage(h, "Klaida: " + e.getMessage());
                    }
                });
            }
        });
    }

    private void showMessage(VH h, String msg) {
        h.progress.setVisibility(View.GONE);
        h.charts.removeAllViews();
        h.tvMessage.setText(msg);
        h.tvMessage.setVisibility(View.VISIBLE);
    }

    private void render(VH h, DayData data) {
        h.progress.setVisibility(View.GONE);
        h.tvMessage.setVisibility(View.GONE);
        h.charts.removeAllViews();

        if (selected.isEmpty()) {
            showMessage(h, "Pasirinkite bent vieną grafiką (mygtukas „Grafikai“)");
            return;
        }

        LayoutInflater inf = LayoutInflater.from(h.itemView.getContext());
        int shown = 0;
        for (Metric m : Metric.values()) {
            if (!selected.contains(m)) continue;
            if (m.dayOnly && mode != ViewMode.DAY) continue;
            List<Entry> entries = data.values.get(m);
            if (entries == null || entries.isEmpty()) continue;

            View card = inf.inflate(R.layout.item_chart_card, h.charts, false);
            String title = m == Metric.WIND_DIR ? m.title : m.title + " (" + m.unit + ")";
            ((TextView) card.findViewById(R.id.tvTitle)).setText(title);

            LineChart chart = card.findViewById(R.id.chart);
            String range;

            if (m == Metric.WIND_DIR) {
                range = dominantBlowTo(entries);
                ViewGroup.LayoutParams lp = chart.getLayoutParams();
                lp.height = dp(h.itemView, 90);
                chart.setLayoutParams(lp);
                bindWindArrows(chart, entries, h.date);
            } else {
                float min = Float.MAX_VALUE, max = -Float.MAX_VALUE, sum = 0f;
                for (Entry e : entries) {
                    min = Math.min(min, e.getY());
                    max = Math.max(max, e.getY());
                    sum += e.getY();
                }
                range = String.format(Locale.US, "%.1f … %.1f", min, max);
                if (mode == ViewMode.MONTH && m != Metric.WIND && m != Metric.PRESSURE) {
                    range = summary(m, sum, entries.size()) + "\n" + range;
                }
                bindChart(chart, entries, m, h.date);
            }
            ((TextView) card.findViewById(R.id.tvRange)).setText(range);
            h.charts.addView(card);
            shown++;
        }
        if (shown == 0) showMessage(h, "Šiam laikotarpiui pasirinktų grafikų nėra");
    }

    // ------------------------------------------------------------ pagalbiniai

    private static int dp(View v, float d) {
        return Math.round(d * v.getResources().getDisplayMetrics().density);
    }

    private static String compass(double deg) {
        return COMPASS[(int) Math.round(deg / 45.0) % 8];
    }

    private static boolean isTempLike(Metric m) {
        return m == Metric.TEMP || m == Metric.APPARENT;
    }

    private static boolean isStepped(Metric m) {
        return m == Metric.PRECIP || m == Metric.SNOWFALL;
    }

    private static boolean noMarkers(Metric m) {
        return m == Metric.PRECIP || m == Metric.CLOUDS
                || m == Metric.SNOWFALL || m == Metric.SNOW_DEPTH;
    }

    /** Mėnesio santrauka: vidurkis, krituliams suma. */
    private String summary(Metric m, float sum, int count) {
        if (m == Metric.PRECIP) {
            // taškas = 3 val. vidurkis (mm/h), todėl suma = vidurkis × 3
            return String.format(Locale.US, "suma %.1f mm", sum * 3f);
        }
        float avg = sum / count;
        if (m == Metric.CLOUDS) {
            return String.format(Locale.US, "vid. %.0f %s", avg, m.unit);
        }
        return String.format(Locale.US, "vid. %.1f %s", avg, m.unit);
    }

    /** Vyraujanti kryptis, kur vėjas PUČIA (API duoda kryptį, IŠ KURIOS pučia). */
    private String dominantBlowTo(List<Entry> entries) {
        double sx = 0, sy = 0;
        for (Entry e : entries) {
            double r = Math.toRadians(e.getY());
            sx += Math.sin(r);
            sy += Math.cos(r);
        }
        double from = (Math.toDegrees(Math.atan2(sx, sy)) + 360) % 360;
        double to = (from + 180) % 360;
        return String.format(Locale.US, "pučia į: %s (%.0f°)", compass(to), to);
    }

    // ------------------------------------------------------------ vėjo rodyklės

    private Drawable arrowIcon(Context ctx, float blowToDeg, int color, int sizePx) {
        Bitmap bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);

        float s = sizePx;
        c.rotate(blowToDeg, s / 2f, s / 2f); // 0° = į viršų (šiaurė), pagal laikrodį

        Path path = new Path();
        path.moveTo(s * 0.50f, s * 0.04f);
        path.lineTo(s * 0.82f, s * 0.48f);
        path.lineTo(s * 0.60f, s * 0.48f);
        path.lineTo(s * 0.60f, s * 0.96f);
        path.lineTo(s * 0.40f, s * 0.96f);
        path.lineTo(s * 0.40f, s * 0.48f);
        path.lineTo(s * 0.18f, s * 0.48f);
        path.close();
        c.drawPath(path, p);

        return new BitmapDrawable(ctx.getResources(), bmp);
    }

    private void bindWindArrows(LineChart chart, List<Entry> entries, LocalDate start) {
        int gray = Color.parseColor("#5F7A8C");
        int grid = Color.parseColor("#E3EDF3");

        chart.clear();
        chart.setTouchEnabled(false);
        chart.getDescription().setEnabled(false);
        chart.getLegend().setEnabled(false);
        chart.getAxisRight().setEnabled(false);
        chart.setMaxVisibleValueCount(2000);
        chart.setExtraLeftOffset(10f);
        chart.setExtraRightOffset(14f);

        YAxis left = chart.getAxisLeft();
        left.setAxisMinimum(0f);
        left.setAxisMaximum(1f);
        left.setDrawLabels(false);
        left.setDrawGridLines(false);
        left.setDrawAxisLine(false);

        XAxis x = chart.getXAxis();
        x.setPosition(XAxis.XAxisPosition.BOTTOM);
        x.setTextColor(gray);
        x.setTextSize(10f);
        x.setDrawGridLines(true);
        x.setGridColor(grid);
        x.setAxisLineColor(grid);
        x.setAxisMinimum(0f);
        configureX(x, start);

        int color = Color.parseColor(Metric.WIND_DIR.color);
        int size = dp(chart, 16);
        List<Entry> pts = new ArrayList<>();
        for (Entry e : entries) {
            int hour = Math.round(e.getX());
            if (hour % ARROW_STEP != 0) continue;
            float blowTo = (e.getY() + 180f) % 360f;
            pts.add(new Entry(e.getX(), 0.5f,
                    arrowIcon(chart.getContext(), blowTo, color, size)));
        }

        LineDataSet s = new LineDataSet(pts, "kryptis");
        s.setColor(Color.TRANSPARENT);
        s.setLineWidth(0f);
        s.setDrawCircles(false);
        s.setDrawValues(false);
        s.setDrawFilled(false);
        s.setDrawIcons(true);
        s.setHighlightEnabled(false);

        chart.setData(new LineData(s));
        chart.invalidate();
    }

    // ------------------------------------------------------------ grafikai

    private void bindChart(LineChart chart, List<Entry> entries, Metric m, LocalDate start) {
        int gray = Color.parseColor("#5F7A8C");
        int grid = Color.parseColor("#E3EDF3");

        chart.clear();
        chart.setTouchEnabled(false);
        chart.getDescription().setEnabled(false);
        chart.getLegend().setEnabled(false);
        chart.getAxisRight().setEnabled(false);
        chart.setExtraRightOffset(14f);
        chart.setExtraTopOffset(16f);
        chart.setMaxVisibleValueCount(2000);

        // ---- Y ašis ----
        float dataMin = Float.MAX_VALUE, dataMax = -Float.MAX_VALUE;
        for (Entry e : entries) {
            dataMin = Math.min(dataMin, e.getY());
            dataMax = Math.max(dataMax, e.getY());
        }
        float[] ax = computeAxis(m, dataMin, dataMax);

        YAxis left = chart.getAxisLeft();
        left.setTextColor(gray);
        left.setGridColor(grid);
        left.setDrawAxisLine(false);
        left.setAxisMinimum(ax[0]);
        left.setAxisMaximum(ax[1]);
        left.setLabelCount(Math.round((ax[1] - ax[0]) / ax[2]) + 1, true);
        if (isTempLike(m)) {
            left.setDrawZeroLine(true);
            left.setZeroLineColor(gray);
            left.setZeroLineWidth(1.2f);
        }

        // ---- X ašis ----
        XAxis x = chart.getXAxis();
        x.setPosition(XAxis.XAxisPosition.BOTTOM);
        x.setTextColor(gray);
        x.setTextSize(10f);
        x.setDrawGridLines(true);
        x.setGridColor(grid);
        x.setAxisLineColor(grid);
        x.setAxisMinimum(0f);
        configureX(x, start);

        // ---- Duomenys ----
        Entry lo = entries.get(0), hi = entries.get(0);
        for (Entry e : entries) {
            if (e.getY() < lo.getY()) lo = e;
            if (e.getY() > hi.getY()) hi = e;
        }

        LineData data = new LineData();
        if (isTempLike(m)) {
            for (List<Entry> part : splitBySign(entries)) {
                LineDataSet s = makeSet(part, tempColor(part, m), m, true);
                markExtremes(s, part, lo, hi);
                data.addDataSet(s);
            }
        } else {
            LineDataSet s = makeSet(entries, Color.parseColor(m.color), m, false);
            if (noMarkers(m)) {
                s.setDrawCircles(false);
                s.setDrawValues(false);
            } else {
                markExtremes(s, entries, lo, hi);
            }
            data.addDataSet(s);
        }
        chart.setData(data);
        chart.invalidate();
    }

    private void configureX(XAxis x, LocalDate start) {
        switch (mode) {
            case WEEK:
                x.setAxisMaximum(7f);
                x.setGranularity(1f);
                x.setLabelCount(8, true);
                x.setValueFormatter(new ValueFormatter() {
                    @Override
                    public String getFormattedValue(float value) {
                        int d = Math.round(value);
                        if (d < 0 || d >= 7) return "";
                        return WEEKDAY_FMT.format(start.plusDays(d));
                    }
                });
                break;
            case MONTH:
                final int len = start.lengthOfMonth();
                x.setAxisMaximum(len);
                x.setGranularity(1f);
                x.setLabelCount(7, false);
                x.setValueFormatter(new ValueFormatter() {
                    @Override
                    public String getFormattedValue(float value) {
                        int d = (int) value;
                        if (d < 0 || d >= len) return "";
                        return String.valueOf(d + 1);
                    }
                });
                break;
            default:
                x.setAxisMaximum(23f);
                x.setGranularity(3f);
                x.setLabelCount(8, false);
                x.setValueFormatter(new ValueFormatter() {
                    @Override
                    public String getFormattedValue(float value) {
                        return String.format(Locale.US, "%02d:00", (int) value);
                    }
                });
        }
    }

    /** Grąžina {ašies min, ašies max, žymių žingsnis}. */
    private float[] computeAxis(Metric m, float dMin, float dMax) {
        float lo, hi;
        float ts = m.step;

        if (m.fromZero) {
            lo = 0f;
            hi = Math.max(m.minSpan, dMax);
        } else {
            float span = Math.max(m.minSpan, dMax - dMin);
            float center = (dMin + dMax) / 2f;
            lo = center - span / 2f;
            hi = center + span / 2f;
        }

        while ((hi - lo) / ts > 6.01f) ts *= 2f;

        if (!m.fromZero) lo = (float) Math.floor(lo / ts) * ts;
        hi = lo + (float) Math.ceil((hi - lo) / ts - 0.0001f) * ts;
        if (hi < dMax) hi += ts * (float) Math.ceil((dMax - hi) / ts);

        return new float[]{lo, hi, ts};
    }

    private LineDataSet makeSet(List<Entry> list, int color, Metric m, boolean linear) {
        LineDataSet set = new LineDataSet(list, m.title);
        set.setColor(color);
        set.setLineWidth(mode == ViewMode.MONTH ? 1.6f : 2.2f);
        set.setDrawCircles(false);
        set.setDrawValues(false);
        set.setDrawFilled(mode != ViewMode.MONTH);
        set.setFillColor(color);
        set.setFillAlpha(50);
        if (linear) {
            set.setMode(LineDataSet.Mode.LINEAR);
            set.setFillFormatter((ds, provider) -> 0f);
        } else {
            set.setMode(isStepped(m)
                    ? LineDataSet.Mode.STEPPED
                    : (mode == ViewMode.DAY ? LineDataSet.Mode.CUBIC_BEZIER
                    : LineDataSet.Mode.LINEAR));
        }
        return set;
    }

    /** Apskritimas ir reikšmė rodomi tik ties mažiausiu ir didžiausiu tašku. */
    private void markExtremes(LineDataSet set, List<Entry> list,
                              final Entry lo, final Entry hi) {
        int dark = Color.parseColor("#0D2A3F");
        List<Integer> circleColors = new ArrayList<>();
        for (Entry e : list) {
            circleColors.add(isSame(e, lo) || isSame(e, hi) ? dark : Color.TRANSPARENT);
        }
        set.setDrawCircles(true);
        set.setCircleColors(circleColors);
        set.setCircleRadius(4f);
        set.setDrawCircleHole(false);

        set.setDrawValues(true);
        set.setValueTextSize(10f);
        set.setValueTextColor(dark);
        set.setValueFormatter(new ValueFormatter() {
            @Override
            public String getPointLabel(Entry e) {
                if (!isSame(e, lo) && !isSame(e, hi)) return "";
                return String.format(Locale.US, "%.1f", e.getY());
            }
        });
    }

    private static boolean isSame(Entry a, Entry b) {
        return a.getX() == b.getX() && a.getY() == b.getY();
    }

    private int tempColor(List<Entry> part, Metric m) {
        for (Entry e : part) {
            if (e.getY() > 0) return Color.parseColor(m.color);
            if (e.getY() < 0) return Color.parseColor(COLD_COLOR);
        }
        return Color.parseColor(m.color);
    }

    /** Padalina kreivę į dalis ties 0 °C (kirtimo taške arba ties lygiai 0.0 reikšme). */
    private List<List<Entry>> splitBySign(List<Entry> entries) {
        List<List<Entry>> parts = new ArrayList<>();
        List<Entry> cur = new ArrayList<>();
        Entry prev = null;
        for (Entry e : entries) {
            if (prev != null && prev.getY() * e.getY() < 0f) {
                float cx = prev.getX() + (0f - prev.getY())
                        * (e.getX() - prev.getX()) / (e.getY() - prev.getY());
                cur.add(new Entry(cx, 0f));
                parts.add(cur);
                cur = new ArrayList<>();
                cur.add(new Entry(cx, 0f));
            }
            cur.add(e);
            if (e.getY() == 0f && cur.size() > 1) {
                parts.add(cur);
                cur = new ArrayList<>();
                cur.add(e);
            }
            prev = e;
        }
        if (cur.size() > 1 || parts.isEmpty()) parts.add(cur);
        return parts;
    }

    @Override
    public int getItemCount() {
        return COUNT;
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView tvDay, tvMessage;
        final ProgressBar progress;
        final LinearLayout charts;
        final NestedScrollView scroll;
        LocalDate date;

        VH(@NonNull View v) {
            super(v);
            tvDay = v.findViewById(R.id.tvDay);
            tvMessage = v.findViewById(R.id.tvMessage);
            progress = v.findViewById(R.id.progress);
            charts = v.findViewById(R.id.charts);
            scroll = v.findViewById(R.id.scroll);
        }
    }
}