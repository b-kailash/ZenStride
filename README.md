# ZenStride - Japanese Interval Walking App

ZenStride is an Android application designed to help users practice Japanese interval walking, a health and fitness technique that alternates between brisk and slow walking intervals. The app provides timer functionality, GPS tracking, audio feedback, and visual history with route mapping.

## Features

### Core Functionality

#### 1. Interval Walking Timer
- Configurable brisk and slow walking durations (default: 3 minutes each)
- Adjustable total number of intervals (4-20, even numbers only)
- Optional warm-up phase with customizable duration (default: 10 minutes)
- Real-time countdown display showing current phase and time remaining
- Total workout time tracking
- Visual phase indicators with background images

#### 2. GPS Location Tracking
- Real-time GPS tracking during workouts
- Location updates every 10 seconds (minimum 5 seconds)
- Each GPS coordinate tagged with the current phase (Warm-up, Brisk, or Slow)
- High-accuracy positioning using Google Play Services
- Runtime permission handling for location access

#### 3. Audio Feedback
- Countdown beeps during the last 10 seconds of each interval
- Interval completion sound when transitioning between phases
- Helps users stay focused without constantly checking the screen

#### 4. Workout History
- Automatic saving of completed workouts
- Each entry includes:
  - Date and timestamp
  - Total duration
  - Complete GPS path with phase information
- Chronological list view (newest first)
- One-tap access to view workout routes on map
- Clear all history option

#### 5. Route Visualization
- Interactive Google Maps integration
- Color-coded routes by phase:
  - **Red**: Brisk Walk intervals
  - **Blue**: Slow Walk intervals
  - **Green**: Warm-up phase
- Automatic camera positioning at workout start location
- Zoom and pan controls enabled

#### 6. Customizable Settings
- **Brisk Walk Duration**: Set duration in minutes
- **Slow Walk Duration**: Set duration in minutes
- **Total Intervals**: Choose from 4, 6, 8, 10, 12, 14, 16, 18, or 20 intervals
- **Starting Phase**: Begin with either Brisk or Slow walk
- **Warm-up Toggle**: Enable/disable warm-up phase
- **Warm-up Duration**: Customize warm-up length
- All settings persist across app sessions

## Technical Details

### Architecture
- **Platform**: Android (Min SDK 24, Target SDK 36)
- **Language**: Kotlin 2.2.20
- **UI Framework**: Jetpack Compose with Material 3
- **Architecture Pattern**: Single-Activity with Compose Navigation
- **State Management**: Compose State and rememberSaveable
- **Data Persistence**: SharedPreferences with JSON serialization

### Key Dependencies
- `androidx.core:core-ktx:1.17.0`
- `androidx.compose.material3:material3`
- `androidx.navigation:navigation-compose:2.9.4`
- `com.google.android.gms:play-services-location:21.3.0`
- `com.google.maps.android:maps-compose:6.12.1`
- Compose BOM: `2025.09.00`

### Project Structure
```
app/src/main/java/com/zenstride/
├── MainActivity.kt              # Main application logic
│   ├── MainScreen              # Workout timer screen
│   ├── SettingsScreen          # Configuration screen
│   ├── HistoryScreen           # Workout history list
│   └── MapScreen               # Route visualization
└── ui/theme/                   # Material 3 theming
    ├── Color.kt
    ├── Theme.kt
    └── Type.kt
```

## Setup Instructions

### Prerequisites
- Android Studio Ladybug or later
- Android SDK 36
- JDK 17 or later
- Google Maps API Key

### Installation Steps

1. **Clone the repository**
   ```bash
   git clone <repository-url>
   cd ZenStride
   ```

2. **Configure Google Maps API Key**

   a. Obtain an API key from [Google Cloud Console](https://console.cloud.google.com/):
      - Create or select a project
      - Enable "Maps SDK for Android"
      - Create an API key
      - Restrict the key to Android apps (optional but recommended)

   b. Update `app/src/main/AndroidManifest.xml`:
   ```xml
   <meta-data
       android:name="com.google.android.geo.API_KEY"
       android:value="YOUR_ACTUAL_API_KEY_HERE" />
   ```

3. **Build the project**
   ```bash
   ./gradlew build
   ```

4. **Run on device or emulator**
   - Connect an Android device or start an emulator
   - Click "Run" in Android Studio or use:
   ```bash
   ./gradlew installDebug
   ```

### Permissions Required
- `ACCESS_FINE_LOCATION`: Required for GPS tracking during workouts

## Usage Guide

### Starting a Workout

1. Launch ZenStride
2. Tap the menu icon (☰) to access Settings if you want to customize intervals
3. Grant location permission when prompted (first time only)
4. Tap "Start" to begin your workout
5. Follow the on-screen timer and audio cues
6. Tap "Pause" if you need to take a break
7. Tap "Stop" to end the workout early (automatically saves if you've walked for more than 0 seconds)

### Viewing History

1. Tap the menu icon (☰) and select "History"
2. View your past workouts with date and duration
3. Tap any workout to view the route on a map
4. Use "Clear History" to delete all records

### Customizing Settings

1. Tap the menu icon (☰) and select "Settings"
2. Adjust durations and intervals as needed
3. Toggle warm-up on/off
4. Choose your preferred starting phase
5. Tap "Save and Return" to apply changes

## How Japanese Interval Walking Works

Japanese interval walking alternates between brisk walking (fast pace) and slow walking (relaxed pace). Research suggests this method can:
- Improve cardiovascular fitness
- Increase muscle strength
- Boost endurance
- Be more effective than constant-pace walking

### Recommended Guidelines
- **Brisk Pace**: Walk at 70-80% of your maximum capacity
- **Slow Pace**: Walk at a comfortable, relaxed pace
- **Duration**: 3 minutes per phase is standard (customizable)
- **Total Time**: 30 minutes is a good target (10 intervals × 3 minutes)

## Known Issues and Limitations

### Current Issues

1. **Map Crash Without API Key**: The app will crash when viewing historical workouts on the map if the Google Maps API key is not properly configured. See "Bug Fix" section below.

2. **Background Tracking**: Location tracking stops when the app is backgrounded. Keep the screen on during workouts.

3. **No Data Export**: Workout data cannot be exported to external formats (CSV, GPX, etc.)

### Limitations

- **Storage**: Uses SharedPreferences (may not scale well for hundreds of workouts)
- **No Cloud Sync**: Data is stored locally only
- **Single Language**: No internationalization support
- **No Statistics**: No aggregate stats or progress tracking
- **Battery Usage**: GPS tracking continuously during workouts uses battery

## Bug Fix

### MapScreen Crash Issue

**Problem**: The app crashes when clicking on a historical activity to view the route on a map. This started happening after GPS coordinate tracking was implemented.

**Root Causes**:
1. Missing or invalid Google Maps API key in AndroidManifest.xml
2. No error handling for JSON parsing failures
3. No graceful degradation when map fails to load

**Solution**: Apply the following fix to `MainActivity.kt`:

Replace the `MapScreen` function (lines 646-696) with the improved version that includes:
- Try-catch blocks around JSON parsing
- Error state management
- Loading indicators
- Graceful error messages
- Safe null handling with `optString` and `mapNotNull`

The complete fixed code is provided in the "Bug Analysis" section of the project documentation.

**Immediate Actions Required**:
1. Configure a valid Google Maps API key (see Setup Instructions)
2. Apply the MapScreen bug fix
3. Test by creating a workout and viewing it in history

## Data Storage Format

### SharedPreferences Structure

**Settings**:
```
ZenStridePrefs:
  - briskDuration: Int (minutes)
  - slowDuration: Int (minutes)
  - totalIntervals: Int (count)
  - startWithBrisk: Boolean
  - enableWarmUp: Boolean
  - warmUpDuration: Int (minutes)
```

**History** (JSON Array stored as String):
```json
[
  {
    "date": "2025-10-28 14:30:15.123",
    "duration": "30 min",
    "path": [
      {"lat": 35.6762, "lng": 139.6503, "phase": "Warm-up"},
      {"lat": 35.6763, "lng": 139.6504, "phase": "Brisk Walk"},
      {"lat": 35.6764, "lng": 139.6505, "phase": "Slow Walk"}
    ]
  }
]
```

## Future Enhancements

### Potential Features
- [ ] Background service for continued tracking when app is minimized
- [ ] Statistics dashboard (total distance, calories, trends)
- [ ] Achievement system and goal tracking
- [ ] Export workouts to GPX/CSV formats
- [ ] Cloud backup and sync
- [ ] Social sharing of routes
- [ ] Voice announcements for interval transitions
- [ ] Integration with health apps (Google Fit, Samsung Health)
- [ ] Dark mode optimization
- [ ] Widget for quick workout start
- [ ] Offline map caching
- [ ] Heart rate monitor integration
- [ ] Custom interval patterns

### Architecture Improvements
- [ ] Migrate to MVVM architecture with ViewModels
- [ ] Replace SharedPreferences with Room database
- [ ] Implement Repository pattern for data layer
- [ ] Add dependency injection (Hilt/Koin)
- [ ] Comprehensive error handling
- [ ] Unit and integration tests
- [ ] Crashlytics integration
- [ ] ProGuard/R8 optimization

## Contributing

Contributions are welcome! Please follow these guidelines:
1. Fork the repository
2. Create a feature branch
3. Follow Kotlin coding conventions
4. Test thoroughly on multiple devices
5. Submit a pull request with a clear description

## License

[Specify your license here]

## Credits

**Developer**: [Your Name]
**Version**: 1.0
**Last Updated**: October 2025

## Support

For issues, questions, or feature requests, please [open an issue](link-to-issues) on the project repository.

---

**Disclaimer**: This app is for fitness and wellness purposes. Consult with a healthcare provider before starting any new exercise program.
