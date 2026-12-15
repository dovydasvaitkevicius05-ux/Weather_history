package com.example.weather_history;

import java.util.EnumSet;
import java.util.Set;

public enum Metric {
    //  api                      pavadinimas      vnt.    spalva     min.amplit. žingsnis nuo nulio dayOnly defaultOn
    TEMP("temperature_2m",       "Temperatūra",   "°C",   "#F76707",  8f,  2f,   false, false, true),
    APPARENT("apparent_temperature","Pojūtis",    "°C",   "#D9480F",  8f,  2f,   false, true,  false),
    WIND("wind_speed_10m",       "Vėjas",         "m/s",  "#1C7ED6",  15f,  5f,   true,  false, true),
    GUSTS("wind_gusts_10m",      "Vėjo gūsiai",   "m/s",  "#1864AB",  15f,  5f,   true,  true,  false),
    WIND_DIR("wind_direction_10m","Vėjo kryptis", "°",    "#7048E8", 360f, 90f,   true,  true,  false),
    PRESSURE("surface_pressure", "Slėgis",        "hPa",  "#0CA678",  25f,  5f,   false, false, true),
    PRECIP("precipitation",      "Krituliai",     "mm/h", "#4263EB",   5f,  1f,   true,  false, true),
    SNOWFALL("snowfall",         "Sniego kiekis", "cm/h", "#74C0FC",   1f,  0.5f, true,  true,  false),
    SNOW_DEPTH("snow_depth",     "Sniego danga",  "cm",   "#91A7FF",  10f,  5f,   true,  true,  false),
    CLOUDS("cloud_cover",        "Debesuotumas",  "%",    "#868E96", 100f, 25f,   true,  false, false);

    public final String api, title, unit, color;
    public final float minSpan, step;
    public final boolean fromZero, dayOnly, defaultOn;

    Metric(String api, String title, String unit, String color,
           float minSpan, float step, boolean fromZero, boolean dayOnly, boolean defaultOn) {
        this.api = api;
        this.title = title;
        this.unit = unit;
        this.color = color;
        this.minSpan = minSpan;
        this.step = step;
        this.fromZero = fromZero;
        this.dayOnly = dayOnly;
        this.defaultOn = defaultOn;
    }

    public static Set<Metric> defaults() {
        Set<Metric> s = EnumSet.noneOf(Metric.class);
        for (Metric m : values()) if (m.defaultOn) s.add(m);
        return s;
    }
}