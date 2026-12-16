# Weather History

**Weather History** is an Android application that allows users to explore historical and forecast weather data for selected cities. Weather information is presented through interactive charts, making it easier to analyze weather conditions over different time periods.

## Features

- Search and select cities.
- View weather data for specific dates.
- Switch between daily, weekly, and monthly views.
- Explore weather information through interactive charts.
- Customize chart display settings.
- Save the default city and user preferences.
- View both historical weather data and forecasts.

### Available Weather Metrics

The application provides information about:

- Temperature
- Feels-like temperature
- Wind speed
- Wind gusts
- Wind direction
- Atmospheric pressure
- Precipitation
- Snowfall
- Snow depth
- Cloud cover

## Weather Data

The application uses the **[Open-Meteo API](https://open-meteo.com/)** to retrieve weather information.

The following APIs are used:

- **Geocoding API** – searches for cities and retrieves their coordinates.
- **Historical Weather API** – retrieves historical weather data.
- **Forecast API** – retrieves current and forecast weather data.

Forecast data is available for up to 16 days ahead.

## Technologies Used

- **Java** – main programming language.
- **Android SDK** – Android application development.
- **Gradle (Kotlin DSL)** – project build configuration.
- **AndroidX** – Android compatibility and UI components.
- **Material Components** – user interface elements.
- **MPAndroidChart** – weather data visualization.
- **ViewPager2** – navigation between date-based views.
- **RecyclerView** – efficient list rendering.

## Requirements

- Android Studio
- Android SDK 37
- Minimum Android version: Android 8.0 (API 26)
- Internet connection

## Getting Started

### 1. Clone the repository

```bash
git clone https://github.com/dovydasvaitkevicius05-ux/Weather_history.git
```

### 2. Open the project

Open the cloned project in Android Studio.

### 3. Sync Gradle

Allow Android Studio to download the required dependencies and synchronize the Gradle project.

### 4. Run the application

Connect an Android device or start an emulator, then press **Run** in Android Studio.

Alternatively, build the project from the terminal:

```bash
./gradlew build
```

## How to Use

1. Launch the application.
2. Select or search for a city.
3. Choose a date to explore weather information.
4. Switch between daily, weekly, and monthly views.
5. Analyze weather metrics using the charts.
6. Adjust chart settings according to your preferences.

## Project Structure

```text
Weather_history/
├── app/
│   └── src/
│       └── main/
│           ├── java/
│           │   └── ...
│           ├── res/
│           │   └── ...
│           └── AndroidManifest.xml
├── gradle/
├── build.gradle.kts
├── settings.gradle.kts
└── README.md
```

Main application components include:

- **MainActivity** – manages the main screen, city and date selection, navigation, and user preferences.
- **WeatherApi** – handles API requests and retrieves weather data.
- **DayAdapter** – manages date-based pages and chart presentation.
- **Metric** – defines the available weather metrics.
- **ViewMode** – defines daily, weekly, and monthly display modes.

## Permissions

The application requires internet access to retrieve weather information from Open-Meteo.

```xml
<uses-permission android:name="android.permission.INTERNET" />
```

## License

No license file is currently included in this repository. All rights are reserved by the repository owner unless stated otherwise.
