package com.example.weather_history;

import com.github.mikephil.charting.data.Entry;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class WeatherApi {

    private static final String ARCHIVE = "https://archive-api.open-meteo.com/v1/archive";
    private static final String FORECAST = "https://api.open-meteo.com/v1/forecast";

    public static class Place {
        public String name;
        public double lat, lon;
    }

    public static Place geocode(String city) throws Exception {
        String url = "https://geocoding-api.open-meteo.com/v1/search?count=1&language=lt&name="
                + URLEncoder.encode(city, "UTF-8");
        JSONArray found = new JSONObject(httpGet(url)).optJSONArray("results");
        if (found == null || found.length() == 0) throw new Exception("miestas nerastas");
        JSONObject o = found.getJSONObject(0);
        Place p = new Place();
        p.name = o.getString("name");
        String country = o.optString("country", "");
        if (!country.isEmpty()) p.name += ", " + country;
        p.lat = o.getDouble("latitude");
        p.lon = o.getDouble("longitude");
        return p;
    }

    /** Paima [start, end] laikotarpio valandinius duomenis ir paruošia taškus pagal rodinį. */
    public static DayData fetch(Place p, LocalDate start, LocalDate end, ViewMode mode)
            throws Exception {
        LocalDate today = LocalDate.now();
        if (ChronoUnit.DAYS.between(today, start) > 15) {
            throw new Exception("prognozė pasiekiama tik 16 dienų į priekį");
        }
        LocalDate lastForecast = today.plusDays(15);
        if (end.isAfter(lastForecast)) end = lastForecast;
        LocalDate archiveEnd = today.minusDays(8); // paskutinė diena, kurią imame iš archyvo

        Map<Metric, List<Double>> raw = new EnumMap<>(Metric.class);
        for (Metric m : Metric.values()) raw.put(m, new ArrayList<>());

        if (!end.isAfter(archiveEnd)) {
            request(ARCHIVE, p, start, end, raw, mode);
        } else if (start.isAfter(archiveEnd)) {
            request(FORECAST, p, start, end, raw, mode);
        } else {
            request(ARCHIVE, p, start, archiveEnd, raw, mode);
            request(FORECAST, p, archiveEnd.plusDays(1), end, raw, mode);
        }
        return build(raw, mode, start);
    }

    /** Savaitės ir mėnesio rodiniams dienos parametrų neprašome. */
    private static boolean used(Metric m, ViewMode mode) {
        return !m.dayOnly || mode == ViewMode.DAY;
    }

    private static void request(String base, Place p, LocalDate start, LocalDate end,
                                Map<Metric, List<Double>> raw, ViewMode mode) throws Exception {
        StringBuilder vars = new StringBuilder();
        for (Metric m : Metric.values()) {
            if (!used(m, mode)) continue;
            if (vars.length() > 0) vars.append(',');
            vars.append(m.api);
        }
        String url = base + String.format(Locale.US,
                "?latitude=%.4f&longitude=%.4f&start_date=%s&end_date=%s&hourly=%s"
                        + "&wind_speed_unit=ms&timezone=auto",
                p.lat, p.lon, start, end, vars);

        JSONObject hourly = new JSONObject(httpGet(url)).getJSONObject("hourly");
        int n = hourly.getJSONArray("time").length();
        for (Metric m : Metric.values()) {
            if (!used(m, mode)) continue;
            JSONArray arr = hourly.optJSONArray(m.api);
            List<Double> list = raw.get(m);
            for (int i = 0; i < n; i++) {
                if (arr == null || arr.isNull(i)) {
                    list.add(null);
                } else {
                    double val = arr.getDouble(i);
                    if (m == Metric.SNOW_DEPTH) val *= 100.0; // m → cm
                    list.add(val);
                }
            }
        }
    }

    private static DayData build(Map<Metric, List<Double>> raw, ViewMode mode, LocalDate start)
            throws Exception {
        DayData d = new DayData();
        boolean any = false;
        for (Metric m : Metric.values()) {
            List<Double> v = raw.get(m);
            List<Entry> list = new ArrayList<>();

            // mėnesiui imame kas 3-ią valandą, kitiems režimams visas
            int stride = mode == ViewMode.MONTH ? 3 : 1;

            for (int i = 0; i < v.size(); i += stride) {
                double val;
                if (mode == ViewMode.MONTH && m == Metric.PRECIP) {
                    // krituliams: 3 valandų suma, kad nedingtų lietus tarp taškų
                    double sum = 0;
                    boolean has = false;
                    for (int k = i; k < Math.min(i + stride, v.size()); k++) {
                        if (v.get(k) != null) {
                            sum += v.get(k);
                            has = true;
                        }
                    }
                    if (!has) continue;
                    val = sum / stride; // mm/h vidurkis per 3 val.
                } else {
                    if (v.get(i) == null) continue;
                    val = v.get(i);
                }
                // diena: x = valanda (0..23); savaitė ir mėnuo: x = dienos
                float x = mode == ViewMode.DAY ? i : i / 24f;
                list.add(new Entry(x, (float) val));
            }

            if (!list.isEmpty()) any = true;
            d.values.put(m, list);
        }
        if (!any) throw new Exception("šio laikotarpio duomenų nėra");
        return d;
    }

    private static String httpGet(String urlStr) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(urlStr).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(60000);
        int code = c.getResponseCode();
        InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
        BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        c.disconnect();
        if (code >= 400) throw new Exception("API (" + code + ")");
        return sb.toString();
    }
}