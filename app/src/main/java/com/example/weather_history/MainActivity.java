package com.example.weather_history;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.button.MaterialButtonToggleGroup;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS = "settings";
    private static final String KEY_CITY = "default_city";
    private static final String KEY_PLACE = "default_place";
    private static final String KEY_CHARTS = "default_charts";

    private EditText etCity, etDate;
    private Button btnSearch, btnNewSearch, btnCharts;
    private TextView tvStatus, tvDefaultCity;
    private TextView tvDefaultCharts;
    private ImageButton btnEditCharts;
    private View searchPanel, resultBar;
    private ImageButton btnMenu, btnEditCity;
    private DrawerLayout drawer;
    private ViewPager2 viewPager;
    private MaterialButtonToggleGroup toggleMode;
    private DayAdapter adapter;
    private SharedPreferences prefs;

    private LocalDate selectedDate = LocalDate.now();
    private ViewMode selectedMode = ViewMode.DAY;
    private Set<Metric> selectedMetrics = Metric.defaults();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        etCity = findViewById(R.id.etCity);
        etDate = findViewById(R.id.etDate);
        btnSearch = findViewById(R.id.btnSearch);
        btnNewSearch = findViewById(R.id.btnNewSearch);
        btnCharts = findViewById(R.id.btnCharts);
        tvStatus = findViewById(R.id.tvStatus);
        tvDefaultCity = findViewById(R.id.tvDefaultCity);
        searchPanel = findViewById(R.id.searchPanel);
        resultBar = findViewById(R.id.resultBar);
        btnMenu = findViewById(R.id.btnMenu);
        btnEditCity = findViewById(R.id.btnEditCity);
        tvDefaultCharts = findViewById(R.id.tvDefaultCharts);
        btnEditCharts = findViewById(R.id.btnEditCharts);
        drawer = findViewById(R.id.drawerLayout);
        viewPager = findViewById(R.id.viewPager);
        toggleMode = findViewById(R.id.toggleMode);

        selectedMetrics = loadDefaultMetrics();
        updateDefaultChartsText();
        adapter = new DayAdapter();
        adapter.setSelected(selectedMetrics);
        viewPager.setAdapter(adapter);
        viewPager.setOffscreenPageLimit(1);
        viewPager.setCurrentItem(DayAdapter.CENTER, false);
        viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageScrollStateChanged(int state) {
                if (state != ViewPager2.SCROLL_STATE_IDLE) {
                    adapter.syncScroll();
                }
            }

            @Override
            public void onPageSelected(int position) {
                adapter.setCurrentPosition(position);
                adapter.syncScroll();
            }
        });

        toggleMode.check(R.id.btnModeDay);
        toggleMode.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            if (checkedId == R.id.btnModeWeek) selectedMode = ViewMode.WEEK;
            else if (checkedId == R.id.btnModeMonth) selectedMode = ViewMode.MONTH;
            else selectedMode = ViewMode.DAY;
        });

        etDate.setText(selectedDate.toString());
        etDate.setOnClickListener(v -> showDatePicker());
        btnSearch.setOnClickListener(v -> search());
        btnNewSearch.setOnClickListener(v -> showPanel(true));
        btnCharts.setOnClickListener(v -> showChartsDialog());

        // Meniu
        btnMenu.setOnClickListener(v -> drawer.openDrawer(GravityCompat.START));
        btnEditCity.setOnClickListener(v -> showCityDialog(false));
        btnEditCharts.setOnClickListener(v -> showDefaultChartsDialog());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (drawer.isDrawerOpen(GravityCompat.START)) {
                    drawer.closeDrawers();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });

        // Numatytasis miestas
        String savedCity = prefs.getString(KEY_CITY, null);
        if (savedCity == null) {
            tvStatus.setText("Pasirinkite miestą");
            showCityDialog(true);
        } else {
            applyDefaultCity(savedCity, prefs.getString(KEY_PLACE, savedCity));
            search();
        }
    }

    // ------------------------------------------------------------ numatytieji grafikai

    private Set<Metric> loadDefaultMetrics() {
        String s = prefs.getString(KEY_CHARTS, null);
        if (s == null) return Metric.defaults();
        Set<Metric> set = EnumSet.noneOf(Metric.class);
        for (String token : s.split(",")) {
            try {
                set.add(Metric.valueOf(token.trim()));
            } catch (IllegalArgumentException ignored) {
                // pasenęs pavadinimas (pvz. pašalinta drėgmė)
            }
        }
        return set.isEmpty() ? Metric.defaults() : set;
    }

    private void saveDefaultMetrics(Set<Metric> set) {
        StringBuilder sb = new StringBuilder();
        for (Metric m : set) {
            if (sb.length() > 0) sb.append(',');
            sb.append(m.name());
        }
        prefs.edit().putString(KEY_CHARTS, sb.toString()).apply();
    }

    private void updateDefaultChartsText() {
        Set<Metric> defaults = loadDefaultMetrics();
        StringBuilder sb = new StringBuilder();
        for (Metric m : Metric.values()) {
            if (!defaults.contains(m)) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(m.title);
        }
        tvDefaultCharts.setText(sb.toString());
    }

    private void showDefaultChartsDialog() {
        final Metric[] all = Metric.values();
        final Set<Metric> current = loadDefaultMetrics();
        String[] names = new String[all.length];
        final boolean[] checked = new boolean[all.length];
        for (int i = 0; i < all.length; i++) {
            names[i] = all[i].title;
            checked[i] = current.contains(all[i]);
        }

        new AlertDialog.Builder(this)
                .setTitle("Numatytieji grafikai")
                .setMultiChoiceItems(names, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Gerai", (d, w) -> {
                    Set<Metric> chosen = EnumSet.noneOf(Metric.class);
                    for (int i = 0; i < all.length; i++) {
                        if (checked[i]) chosen.add(all[i]);
                    }
                    if (chosen.isEmpty()) {
                        Toast.makeText(this, "Pasirinkite bent vieną grafiką",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    saveDefaultMetrics(chosen);
                    updateDefaultChartsText();
                    selectedMetrics = chosen;
                    adapter.setSelected(chosen);
                    drawer.closeDrawers();
                })
                .setNegativeButton("Atšaukti", null)
                .show();
    }

    // ------------------------------------------------------------ grafikų pasirinkimas

    private void showChartsDialog() {
        final List<Metric> items = new ArrayList<>();
        for (Metric m : Metric.values()) {
            if (m.dayOnly && selectedMode != ViewMode.DAY) continue;
            items.add(m);
        }
        String[] names = new String[items.size()];
        final boolean[] checked = new boolean[items.size()];
        for (int i = 0; i < items.size(); i++) {
            names[i] = items.get(i).title;
            checked[i] = selectedMetrics.contains(items.get(i));
        }

        new AlertDialog.Builder(this)
                .setTitle("Rodomi grafikai")
                .setMultiChoiceItems(names, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Gerai", (d, w) -> {
                    Set<Metric> copy = EnumSet.noneOf(Metric.class);
                    copy.addAll(selectedMetrics);
                    for (int i = 0; i < items.size(); i++) {
                        if (checked[i]) copy.add(items.get(i));
                        else copy.remove(items.get(i));
                    }
                    selectedMetrics = copy;
                    adapter.setSelected(copy);
                })
                .setNegativeButton("Atšaukti", null)
                .show();
    }

    // ------------------------------------------------------------ numatytasis miestas

    private void applyDefaultCity(String city, String placeName) {
        etCity.setText(city);
        tvDefaultCity.setText(placeName);
    }

    private void showCityDialog(boolean firstRun) {
        final EditText input = new EditText(this);
        input.setHint("Miestas (pvz. Vilnius)");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setSingleLine(true);
        if (!firstRun) input.setText(prefs.getString(KEY_CITY, ""));

        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        FrameLayout box = new FrameLayout(this);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(firstRun ? "Sveiki! Pasirinkite numatytąjį miestą"
                        : "Keisti numatytąjį miestą")
                .setView(box)
                .setCancelable(!firstRun)
                .setPositiveButton("Patvirtinti", null);
        if (firstRun) {
            b.setMessage("Šis miestas bus rodomas paleidus programėlę. "
                    + "Vėliau jį galėsite pakeisti meniu (☰).");
        } else {
            b.setNegativeButton("Atšaukti", null);
        }

        final AlertDialog dialog = b.create();
        dialog.show();

        final Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        ok.setOnClickListener(v -> {
            final String city = input.getText().toString().trim();
            if (city.isEmpty()) {
                input.setError("Įveskite miestą");
                return;
            }
            ok.setEnabled(false);
            ok.setText("Tikrinama…");

            executor.execute(() -> {
                try {
                    WeatherApi.Place p = WeatherApi.geocode(city);
                    LocalDate today = LocalDate.now();
                    WeatherApi.fetch(p, today, today, ViewMode.DAY);

                    runOnUiThread(() -> {
                        prefs.edit()
                                .putString(KEY_CITY, city)
                                .putString(KEY_PLACE, p.name)
                                .apply();
                        applyDefaultCity(city, p.name);
                        dialog.dismiss();
                        drawer.closeDrawers();
                        search();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        input.setError(e.getMessage());
                        ok.setEnabled(true);
                        ok.setText("Patvirtinti");
                    });
                }
            });
        });
    }

    // ------------------------------------------------------------ UI

    private void showPanel(boolean show) {
        searchPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        resultBar.setVisibility(show ? View.GONE : View.VISIBLE);
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
            focus.clearFocus();
        }
    }

    private void showDatePicker() {
        new DatePickerDialog(this, (view, year, month, day) -> {
            selectedDate = LocalDate.of(year, month + 1, day);
            etDate.setText(selectedDate.toString());
        }, selectedDate.getYear(), selectedDate.getMonthValue() - 1,
                selectedDate.getDayOfMonth()).show();
    }

    private String modeName(ViewMode m) {
        switch (m) {
            case WEEK: return "savaitės";
            case MONTH: return "mėnesiai";
            default: return "dienos";
        }
    }

    private void search() {
        String city = etCity.getText().toString().trim();
        if (city.isEmpty()) {
            etCity.setError("Įveskite miestą");
            showPanel(true);
            return;
        }
        hideKeyboard();
        btnSearch.setEnabled(false);
        tvStatus.setText("Ieškoma…");

        final LocalDate date = selectedDate;
        final ViewMode mode = selectedMode;
        executor.execute(() -> {
            try {
                WeatherApi.Place p = WeatherApi.geocode(city);
                runOnUiThread(() -> {
                    adapter.setSearch(p, date, mode);
                    viewPager.setCurrentItem(DayAdapter.CENTER, false);
                    adapter.setCurrentPosition(DayAdapter.CENTER);
                    tvStatus.setText(p.name + "  •  " + modeName(mode));
                    btnSearch.setEnabled(true);
                    showPanel(false);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    Toast.makeText(this, "Klaida: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    btnSearch.setEnabled(true);
                    showPanel(true);
                });
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
        adapter.shutdown();
    }
}