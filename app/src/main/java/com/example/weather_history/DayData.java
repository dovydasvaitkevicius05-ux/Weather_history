package com.example.weather_history;

import com.github.mikephil.charting.data.Entry;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class DayData {
    public final Map<Metric, List<Entry>> values = new EnumMap<>(Metric.class);
}
