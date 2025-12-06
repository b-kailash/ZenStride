package com.zenstride

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Looper
import android.os.Parcelable
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.google.android.gms.location.*
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*
import com.zenstride.ui.theme.ZenStrideTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.parcelize.Parcelize
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt
import com.google.android.gms.location.Priority

@Parcelize
data class LocationPoint(val latitude: Double, val longitude: Double, val phase: String) : Parcelable
data class WalkHistory(val date: String, val duration: String, val path: List<LocationPoint> = emptyList())

sealed class Screen(val route: String, val title: String) {
    object Main : Screen("main", AppConstants.UI_TEXT_APP_NAME)
    object Settings : Screen("settings", AppConstants.UI_TEXT_SETTINGS)
    object History : Screen("history", AppConstants.UI_TEXT_HISTORY)
    object Map : Screen("map/{historyDate}", "Walk Map") {
        fun createRoute(historyDate: String): String {
            val encodedDate = URLEncoder.encode(historyDate, "UTF-8")
            return "map/$encodedDate"
        }
    }
}

object AppConstants {
    // App
    const val UI_TEXT_APP_NAME = "ZenStride"
    const val PREFS_NAME = "ZenStridePrefs"
    const val DATE_FORMAT = "yyyy-MM-dd HH:mm:ss.SSS"
    
    // Phases
    const val PHASE_WARMUP = "Warm-up"
    const val PHASE_BRISK = "Brisk Walk"
    const val PHASE_SLOW = "Slow Walk"

    // Settings Defaults
    const val DEFAULT_BRISK_DURATION = 3
    const val DEFAULT_SLOW_DURATION = 3
    const val DEFAULT_TOTAL_INTERVALS = 10
    const val DEFAULT_WARMUP_DURATION = 10

    // Time
    const val MILLISECONDS_IN_SECOND = 1000L
    const val SECONDS_IN_MINUTE = 60
    const val BEEP_THRESHOLD_MS = 10000L

    // Location
    const val LOCATION_UPDATE_INTERVAL_MS = 10000L
    const val FASTEST_LOCATION_UPDATE_INTERVAL_MS = 5000L

    // Settings Keys
    const val KEY_BRISK_DURATION = "briskDuration"
    const val KEY_SLOW_DURATION = "slowDuration"
    const val KEY_TOTAL_INTERVALS = "totalIntervals"
    const val KEY_START_WITH_BRISK = "startWithBrisk"
    const val KEY_ENABLE_WARMUP = "enableWarmUp"
    const val KEY_WARMUP_DURATION = "warmUpDuration"
    
    // History Keys
    const val KEY_HISTORY = "history"
    const val KEY_DATE = "date"
    const val KEY_DURATION = "duration"
    const val KEY_PATH = "path"
    const val KEY_LAT = "lat"
    const val KEY_LNG = "lng"
    const val KEY_PHASE = "phase"
    
    // UI Text & Content Descriptions
    const val CD_MENU = "Menu"
    const val CD_BACKGROUND = "Background"
    const val CD_BACK = "Back"
    const val UI_TEXT_HISTORY = "History"
    const val UI_TEXT_SETTINGS = "Settings"
    const val UI_TEXT_START = "Start"
    const val UI_TEXT_RESUME = "Resume"
    const val UI_TEXT_STOP = "Stop"
    const val UI_TEXT_PAUSE = "Pause"
    const val UI_TEXT_CLEAR_HISTORY = "Clear History"
    const val UI_TEXT_TOTAL_TIME = "Total time:"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ZenStrideTheme {
                val navController = rememberNavController()
                NavHost(navController, startDestination = Screen.Main.route) {
                    composable(Screen.Main.route) { MainScreen(navController) }
                    composable(Screen.Settings.route) { SettingsScreen(navController) }
                    composable(Screen.History.route) { HistoryScreen(navController) }
                    composable(
                        route = Screen.Map.route,
                        arguments = listOf(navArgument("historyDate") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val encodedDate = backStackEntry.arguments?.getString("historyDate")
                        MapScreen(navController, encodedDate?.let { URLDecoder.decode(it, "UTF-8") })
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(navController: NavController) {
    val context = LocalContext.current

    var hasLocationPermission by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted -> hasLocationPermission = isGranted }
    )
    
    var isRunning by rememberSaveable { mutableStateOf(false) }
    var isPaused by rememberSaveable { mutableStateOf(false) }
    var currentPhase by rememberSaveable { mutableStateOf(AppConstants.PHASE_WARMUP) }
    var remainingTime by rememberSaveable { mutableLongStateOf(0L) }
    var totalWalkTime by rememberSaveable { mutableLongStateOf(0L) }
    var intervalsCompleted by rememberSaveable { mutableIntStateOf(0) }
    var isWorkoutComplete by rememberSaveable { mutableStateOf(false) }

    var briskDurationMin by remember { mutableIntStateOf(AppConstants.DEFAULT_BRISK_DURATION) }
    var slowDurationMin by remember { mutableIntStateOf(AppConstants.DEFAULT_SLOW_DURATION) }
    var totalIntervalsNum by remember { mutableIntStateOf(AppConstants.DEFAULT_TOTAL_INTERVALS) }
    var startWithBriskPref by remember { mutableStateOf(true) }
    var enableWarmUpPref by remember { mutableStateOf(false) }
    var warmUpDurationMin by remember { mutableIntStateOf(AppConstants.DEFAULT_WARMUP_DURATION) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val locationPath = remember { mutableStateListOf<LocationPoint>() }
    
    val fusedLocationClient = remember { LocationServices.getFusedLocationProviderClient(context) }
    val locationCallback = remember {
        object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                for (location in result.locations) {
                    locationPath.add(LocationPoint(location.latitude, location.longitude, currentPhase))
                }
            }
        }
    }
    
    fun startLocationUpdates() {
        if (!hasLocationPermission) return
        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, AppConstants.LOCATION_UPDATE_INTERVAL_MS).apply {
            setMinUpdateIntervalMillis(AppConstants.FASTEST_LOCATION_UPDATE_INTERVAL_MS)
        }.build()
        try {
            fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            Log.e("LocationProvider", "Lost location permission. Could not request updates.", e)
        }
    }

    fun stopLocationUpdates() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
    }

    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE)
        briskDurationMin = prefs.getInt(AppConstants.KEY_BRISK_DURATION, AppConstants.DEFAULT_BRISK_DURATION)
        slowDurationMin = prefs.getInt(AppConstants.KEY_SLOW_DURATION, AppConstants.DEFAULT_SLOW_DURATION)
        totalIntervalsNum = prefs.getInt(AppConstants.KEY_TOTAL_INTERVALS, AppConstants.DEFAULT_TOTAL_INTERVALS)
        startWithBriskPref = prefs.getBoolean(AppConstants.KEY_START_WITH_BRISK, true)
        enableWarmUpPref = prefs.getBoolean(AppConstants.KEY_ENABLE_WARMUP, false)
        warmUpDurationMin = prefs.getInt(AppConstants.KEY_WARMUP_DURATION, AppConstants.DEFAULT_WARMUP_DURATION)

        if (!isRunning) {
            if (enableWarmUpPref) {
                currentPhase = AppConstants.PHASE_WARMUP
                remainingTime = warmUpDurationMin * AppConstants.SECONDS_IN_MINUTE * AppConstants.MILLISECONDS_IN_SECOND
            } else {
                currentPhase = if (startWithBriskPref) AppConstants.PHASE_BRISK else AppConstants.PHASE_SLOW
                remainingTime = if (startWithBriskPref) (briskDurationMin * AppConstants.SECONDS_IN_MINUTE * AppConstants.MILLISECONDS_IN_SECOND) else (slowDurationMin * AppConstants.SECONDS_IN_MINUTE * AppConstants.MILLISECONDS_IN_SECOND)
            }
        }
    }

    LaunchedEffect(isRunning, isPaused) {
        if (isRunning && !isPaused) {
            if (currentPhase == AppConstants.PHASE_WARMUP) {
                while (remainingTime > 0) {
                    delay(AppConstants.MILLISECONDS_IN_SECOND)
                    if (!(isRunning && !isPaused)) break
                    remainingTime -= AppConstants.MILLISECONDS_IN_SECOND
                    totalWalkTime += AppConstants.MILLISECONDS_IN_SECOND
                    if (remainingTime <= AppConstants.BEEP_THRESHOLD_MS && remainingTime > 0 && remainingTime % AppConstants.MILLISECONDS_IN_SECOND == 0L) { playSound(context, R.raw.beep) }
                }
                if (isRunning && !isPaused) {
                    playSound(context, R.raw.end_interval)
                    currentPhase = if (startWithBriskPref) AppConstants.PHASE_BRISK else AppConstants.PHASE_SLOW
                    remainingTime = if (currentPhase == AppConstants.PHASE_BRISK) (briskDurationMin * AppConstants.SECONDS_IN_MINUTE * AppConstants.MILLISECONDS_IN_SECOND) else (slowDurationMin * AppConstants.SECONDS_IN_MINUTE * AppConstants.MILLISECONDS_IN_SECOND)
                    intervalsCompleted = 0
                } else { return@LaunchedEffect }
            }

            while (intervalsCompleted < totalIntervalsNum && currentPhase != AppConstants.PHASE_WARMUP) {
                while (remainingTime > 0) {
                    delay(AppConstants.MILLISECONDS_IN_SECOND)
                    if (!(isRunning && !isPaused)) break
                    remainingTime -= AppConstants.MILLISECONDS_IN_SECOND
                    totalWalkTime += AppConstants.MILLISECONDS_IN_SECOND
                    if (remainingTime <= AppConstants.BEEP_THRESHOLD_MS && remainingTime > 0 && remainingTime % AppConstants.MILLISECONDS_IN_SECOND == 0L) { playSound(context, R.raw.beep) }
                }
                if (!(isRunning && !isPaused)) break
                intervalsCompleted++
                if (intervalsCompleted < totalIntervalsNum) {
                    currentPhase = if (currentPhase == AppConstants.PHASE_BRISK) AppConstants.PHASE_SLOW else AppConstants.PHASE_BRISK
                    remainingTime = if (currentPhase == AppConstants.PHASE_BRISK) (briskDurationMin * AppConstants.SECONDS_IN_MINUTE * AppConstants.MILLISECONDS_IN_SECOND) else (slowDurationMin * AppConstants.SECONDS_IN_MINUTE * AppConstants.MILLISECONDS_IN_SECOND)
                    playSound(context, R.raw.end_interval)
                } else {
                    isWorkoutComplete = true
                    isRunning = false
                    break
                }
            }
        }
    }

    val saveHistory = { path: List<LocationPoint> ->
        val prefs = context.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE)
        val historyJson = prefs.getString(AppConstants.KEY_HISTORY, "[]")
        val historyArray = JSONArray(historyJson)
        val newEntry = JSONObject().apply {
            put(AppConstants.KEY_DATE, SimpleDateFormat(AppConstants.DATE_FORMAT, Locale.getDefault()).format(Date()))
            put(AppConstants.KEY_DURATION, "${(totalWalkTime.toDouble() / AppConstants.MILLISECONDS_IN_SECOND / AppConstants.SECONDS_IN_MINUTE).roundToInt()} min")
            val pathArray = JSONArray()
            path.forEach { point ->
                pathArray.put(JSONObject().apply {
                    put(AppConstants.KEY_LAT, point.latitude)
                    put(AppConstants.KEY_LNG, point.longitude)
                    put(AppConstants.KEY_PHASE, point.phase)
                })
            }
            put(AppConstants.KEY_PATH, pathArray)
        }
        historyArray.put(newEntry)
        prefs.edit { putString(AppConstants.KEY_HISTORY, historyArray.toString()) }
    }
    
    val resetToIdleState = {
        isRunning = false
        isPaused = false
        isWorkoutComplete = false
        if (enableWarmUpPref) {
            currentPhase = AppConstants.PHASE_WARMUP
            remainingTime = warmUpDurationMin * AppConstants.SECONDS_IN_MINUTE * AppConstants.MILLISECONDS_IN_SECOND
        } else {
            currentPhase = if (startWithBriskPref) AppConstants.PHASE_BRISK else AppConstants.PHASE_SLOW
            remainingTime = if (startWithBriskPref) (briskDurationMin * AppConstants.SECONDS_IN_MINUTE * AppConstants.MILLISECONDS_IN_SECOND) else (slowDurationMin * AppConstants.SECONDS_IN_MINUTE * AppConstants.MILLISECONDS_IN_SECOND)
        }
        totalWalkTime = 0L
        intervalsCompleted = 0
    }

    LaunchedEffect(isWorkoutComplete) {
        if (isWorkoutComplete) {
            stopLocationUpdates()
            saveHistory(locationPath.toList())
            locationPath.clear()
            Toast.makeText(context, "Workout complete!", Toast.LENGTH_SHORT).show()
            resetToIdleState()
        }
    }

    val startWalk: () -> Unit = {
        if (!hasLocationPermission) {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        } else {
            locationPath.clear()
            startLocationUpdates()
            isRunning = true
            isPaused = false
            isWorkoutComplete = false
            totalWalkTime = 0L
            intervalsCompleted = 0
            if (enableWarmUpPref) {
                currentPhase = AppConstants.PHASE_WARMUP
                remainingTime = warmUpDurationMin * AppConstants.SECONDS_IN_MINUTE * AppConstants.MILLISECONDS_IN_SECOND
            } else {
                currentPhase = if (startWithBriskPref) AppConstants.PHASE_BRISK else AppConstants.PHASE_SLOW
                remainingTime = if (startWithBriskPref) (briskDurationMin * AppConstants.SECONDS_IN_MINUTE * AppConstants.MILLISECONDS_IN_SECOND) else (slowDurationMin * AppConstants.SECONDS_IN_MINUTE * AppConstants.MILLISECONDS_IN_SECOND)
            }
        }
    }

    val stopWalk: () -> Unit = {
        stopLocationUpdates()
        if (totalWalkTime > 0 && !isWorkoutComplete) {
            saveHistory(locationPath.toList())
            locationPath.clear()
        }
        resetToIdleState()
    }

    val minutes = (remainingTime / AppConstants.MILLISECONDS_IN_SECOND / AppConstants.SECONDS_IN_MINUTE).toString().padStart(2, '0')
    val seconds = ((remainingTime / AppConstants.MILLISECONDS_IN_SECOND) % AppConstants.SECONDS_IN_MINUTE).toString().padStart(2, '0')
    val totalMinutes = (totalWalkTime / AppConstants.MILLISECONDS_IN_SECOND / AppConstants.SECONDS_IN_MINUTE).toString().padStart(2, '0')
    val totalSeconds = ((totalWalkTime / AppConstants.MILLISECONDS_IN_SECOND) % AppConstants.SECONDS_IN_MINUTE).toString().padStart(2, '0')
    val phaseDisplayText = if (currentPhase == AppConstants.PHASE_WARMUP) AppConstants.PHASE_WARMUP else "$currentPhase (${intervalsCompleted + 1}/$totalIntervalsNum)"
    val textAndTimerColor = Color(0xFF342D7E)
    val backgroundImageRes = when (currentPhase) {
        AppConstants.PHASE_WARMUP -> R.drawable.slow_walk_bg
        AppConstants.PHASE_BRISK -> R.drawable.brisk_walk_bg
        else -> R.drawable.slow_walk_bg
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Spacer(Modifier.height(16.dp))
                NavigationDrawerItem(label = { Text(AppConstants.UI_TEXT_HISTORY) }, selected = false, onClick = { scope.launch { drawerState.close() }; navController.navigate(Screen.History.route) })
                NavigationDrawerItem(label = { Text(AppConstants.UI_TEXT_SETTINGS) }, selected = false, onClick = { scope.launch { drawerState.close() }; navController.navigate(Screen.Settings.route) })
            }
        },
        content = {
            Scaffold(
                topBar = { TopAppBar(title = { Text(Screen.Main.title) }, navigationIcon = { IconButton(onClick = { scope.launch { drawerState.open() } }) { Icon(Icons.Filled.Menu, AppConstants.CD_MENU) } }) }
            ) { padding ->
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(painter = painterResource(id = backgroundImageRes), AppConstants.CD_BACKGROUND, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Column(modifier = Modifier.fillMaxSize().padding(padding), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Top) {
                        Spacer(modifier = Modifier.height(128.dp))
                        Text(phaseDisplayText, fontSize = 32.sp, fontWeight = FontWeight.Bold, color = textAndTimerColor)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("$minutes:$seconds", fontSize = 60.sp, fontWeight = FontWeight.Light, fontFamily = FontFamily.Monospace, color = textAndTimerColor, modifier = Modifier.align(Alignment.CenterHorizontally))
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("${AppConstants.UI_TEXT_TOTAL_TIME} $totalMinutes:$totalSeconds", fontSize = 18.sp, color = textAndTimerColor)
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(60.dp).align(Alignment.BottomCenter).background(Color.White.copy(0.5f)).clickable {
                        if (isRunning) isPaused = !isPaused else startWalk()
                    }) {
                        if (!isRunning) {
                            Text(AppConstants.UI_TEXT_START, Modifier.align(Alignment.Center), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                        } else if (isPaused) {
                            Row(Modifier.fillMaxSize(), Arrangement.SpaceAround, Alignment.CenterVertically) {
                                Text(AppConstants.UI_TEXT_RESUME, Modifier.weight(1f).wrapContentWidth().clickable { isPaused = false }, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                                Spacer(Modifier.fillMaxHeight().width(1.dp).background(Color.Black.copy(0.5f)))
                                Text(AppConstants.UI_TEXT_STOP, Modifier.weight(1f).wrapContentWidth().clickable { stopWalk() }, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                            }
                        } else {
                            Row(Modifier.fillMaxSize(), Arrangement.SpaceAround, Alignment.CenterVertically) {
                                Text(AppConstants.UI_TEXT_PAUSE, Modifier.weight(1f).wrapContentWidth().clickable { isPaused = true }, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                                Spacer(Modifier.fillMaxHeight().width(1.dp).background(Color.Black.copy(0.5f)))
                                Text(AppConstants.UI_TEXT_STOP, Modifier.weight(1f).wrapContentWidth().clickable { stopWalk() }, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                            }
                        }
                    }
                }
            }
        }
    )
}

fun playSound(context: Context, resId: Int) {
    MediaPlayer.create(context, resId)?.apply {
        start()
        setOnCompletionListener { it.release() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(navController: NavController) {
    val focusManager = LocalFocusManager.current
    val saveButtonFocusRequester = remember { FocusRequester() }

    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE) }

    var briskDurationString by rememberSaveable { mutableStateOf(prefs.getInt(AppConstants.KEY_BRISK_DURATION, AppConstants.DEFAULT_BRISK_DURATION).toString()) }
    var slowDurationString by rememberSaveable { mutableStateOf(prefs.getInt(AppConstants.KEY_SLOW_DURATION, AppConstants.DEFAULT_SLOW_DURATION).toString()) }
    var totalIntervals by rememberSaveable { mutableIntStateOf(prefs.getInt(AppConstants.KEY_TOTAL_INTERVALS, AppConstants.DEFAULT_TOTAL_INTERVALS)) }
    var startWithBrisk by rememberSaveable { mutableStateOf(prefs.getBoolean(AppConstants.KEY_START_WITH_BRISK, true)) }
    var enableWarmUp by rememberSaveable { mutableStateOf(prefs.getBoolean(AppConstants.KEY_ENABLE_WARMUP, false)) }
    var warmUpDurationString by rememberSaveable { mutableStateOf(prefs.getInt(AppConstants.KEY_WARMUP_DURATION, AppConstants.DEFAULT_WARMUP_DURATION).toString()) }
    
    val intervalOptions = remember { (4..20).filter { it % 2 == 0 } }
    var expanded by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(AppConstants.UI_TEXT_SETTINGS) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = AppConstants.CD_BACK)
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedTextField(
                value = briskDurationString,
                onValueChange = { newValue -> if (newValue.all { it.isDigit() }) briskDurationString = newValue },
                label = { Text("Brisk Walk Duration (min)") },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) })
            )

            OutlinedTextField(
                value = slowDurationString,
                onValueChange = { newValue -> if (newValue.all { it.isDigit() }) slowDurationString = newValue },
                label = { Text("Slow Walk Duration (min)") },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) })
            )

            ExposedDropdownMenuBox(expanded, { expanded = !expanded }, Modifier.fillMaxWidth()) {
                OutlinedTextField(totalIntervals.toString(), {}, readOnly = true, label = { Text("Total Intervals") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }, modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true).fillMaxWidth())
                ExposedDropdownMenu(expanded, { expanded = false }) {
                    intervalOptions.forEach { selectionOption ->
                        DropdownMenuItem(text = { Text(selectionOption.toString()) }, onClick = { totalIntervals = selectionOption; expanded = false })
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Start with Brisk:", Modifier.weight(1f))
                RadioButton(startWithBrisk, { startWithBrisk = true }); Text("Brisk")
                Spacer(Modifier.width(16.dp))
                RadioButton(!startWithBrisk, { startWithBrisk = false }); Text("Slow")
            }
            
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Enable Warm-up")
                Switch(enableWarmUp, { enableWarmUp = it })
            }

            if (enableWarmUp) {
                OutlinedTextField(
                    value = warmUpDurationString,
                    onValueChange = { newValue -> if (newValue.all { it.isDigit() }) warmUpDurationString = newValue },
                    label = { Text("Warm-up Duration (min)") },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { 
                        focusManager.clearFocus()
                        saveButtonFocusRequester.requestFocus() 
                    })
                )
            }

            Spacer(Modifier.weight(1f))

            Button(
                onClick = {
                    val newBrisk = briskDurationString.toIntOrNull() ?: AppConstants.DEFAULT_BRISK_DURATION
                    val newSlow = slowDurationString.toIntOrNull() ?: AppConstants.DEFAULT_SLOW_DURATION
                    val newWarmUp = warmUpDurationString.toIntOrNull() ?: AppConstants.DEFAULT_WARMUP_DURATION
                    
                    prefs.edit {
                        putInt(AppConstants.KEY_BRISK_DURATION, newBrisk)
                        putInt(AppConstants.KEY_SLOW_DURATION, newSlow)
                        putInt(AppConstants.KEY_TOTAL_INTERVALS, totalIntervals)
                        putBoolean(AppConstants.KEY_START_WITH_BRISK, startWithBrisk)
                        putBoolean(AppConstants.KEY_ENABLE_WARMUP, enableWarmUp)
                        putInt(AppConstants.KEY_WARMUP_DURATION, newWarmUp)
                    }
                    Toast.makeText(context, "Settings saved!", Toast.LENGTH_SHORT).show()
                    navController.popBackStack()
                },
                modifier = Modifier.fillMaxWidth().focusRequester(saveButtonFocusRequester)
            ) { Text("Save and Return") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(navController: NavController) {
    val context = LocalContext.current
    val historyList = remember { mutableStateListOf<WalkHistory>() }

    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE)
        val historyJson = prefs.getString(AppConstants.KEY_HISTORY, "[]") ?: "[]"
        val historyArray = JSONArray(historyJson)
        val loadedHistory = (0 until historyArray.length()).map {
            val entry = historyArray.getJSONObject(it)
            val pathJson = entry.optJSONArray(AppConstants.KEY_PATH)
            val pathList = mutableListOf<LocationPoint>()
            if (pathJson != null) {
                for (i in 0 until pathJson.length()) {
                    val pointJson = pathJson.getJSONObject(i)
                    pathList.add(LocationPoint(pointJson.getDouble(AppConstants.KEY_LAT), pointJson.getDouble(AppConstants.KEY_LNG), pointJson.getString(AppConstants.KEY_PHASE)))
                }
            }
            WalkHistory(entry.getString(AppConstants.KEY_DATE), entry.getString(AppConstants.KEY_DURATION), pathList)
        }.reversed()
        historyList.clear()
        historyList.addAll(loadedHistory)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(AppConstants.UI_TEXT_HISTORY) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = AppConstants.CD_BACK)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (historyList.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No workout history available.", modifier = Modifier.padding(16.dp))
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 16.dp)
                ) {
                    item {
                        Spacer(Modifier.height(16.dp))
                    }
                    items(historyList, key = { it.date }) { entry ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable { navController.navigate(Screen.Map.createRoute(entry.date)) },
                        ) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(entry.date, fontWeight = FontWeight.SemiBold)
                                Text(entry.duration)
                            }
                        }
                    }
                }
                TextButton(
                    onClick = {
                        context.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE).edit {
                            putString(AppConstants.KEY_HISTORY, "[]")
                        }
                        historyList.clear()
                        Toast.makeText(context, "History cleared!", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(16.dp)
                ) {
                    Text(AppConstants.UI_TEXT_CLEAR_HISTORY, color = Color.Red)
                }
            }
        }
    }
}

@OptIn(MapsComposeExperimentalApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(navController: NavController, historyDate: String?) {
    val context = LocalContext.current
    var walkHistory by remember { mutableStateOf<WalkHistory?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(historyDate) {
        if (historyDate == null) {
            errorMessage = "No history date provided"
            return@LaunchedEffect
        }

        try {
            val prefs = context.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE)
            val historyJson = prefs.getString(AppConstants.KEY_HISTORY, "[]") ?: "[]"
            val historyArray = JSONArray(historyJson)

            var entry: JSONObject? = null
            for (i in 0 until historyArray.length()) {
                val currentEntry = historyArray.getJSONObject(i)
                if (currentEntry.getString(AppConstants.KEY_DATE) == historyDate) {
                    entry = currentEntry
                    break
                }
            }

            entry?.let {
                val pathList = it.optJSONArray(AppConstants.KEY_PATH)?.let { pathJson ->
                    (0 until pathJson.length()).mapNotNull { i ->
                        try {
                            val p = pathJson.getJSONObject(i)
                            LocationPoint(
                                p.getDouble(AppConstants.KEY_LAT),
                                p.getDouble(AppConstants.KEY_LNG),
                                p.optString(AppConstants.KEY_PHASE, AppConstants.PHASE_BRISK)
                            )
                        } catch (e: Exception) {
                            Log.e("MapScreen", "Error parsing location point: ${e.message}")
                            null // Skip malformed points
                        }
                    }
                } ?: emptyList()
                walkHistory = WalkHistory(
                    it.getString(AppConstants.KEY_DATE),
                    it.getString(AppConstants.KEY_DURATION),
                    pathList
                )
            } ?: run {
                errorMessage = "Workout not found"
            }
        } catch (e: Exception) {
            Log.e("MapScreen", "Error loading history: ${e.message}", e)
            errorMessage = "Error loading workout data: ${e.message}"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(walkHistory?.date ?: "Walk Map") },
                navigationIcon = {
                    IconButton({ navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, AppConstants.CD_BACK)
                    }
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when {
                errorMessage != null -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(errorMessage!!, color = Color.Red, modifier = Modifier.padding(16.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "Please check your Google Maps API configuration",
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
                walkHistory == null -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        CircularProgressIndicator()
                    }
                }
                walkHistory!!.path.isEmpty() -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text("No location data recorded for this walk.")
                    }
                }
                else -> {
                    val history = walkHistory!!
                    val cameraPositionState = rememberCameraPositionState {
                        position = CameraPosition.fromLatLngZoom(
                            LatLng(history.path.first().latitude, history.path.first().longitude),
                            15f
                        )
                    }
                    GoogleMap(
                        modifier = Modifier.fillMaxSize(),
                        cameraPositionState = cameraPositionState,
                        uiSettings = MapUiSettings(zoomControlsEnabled = true)
                    ) {
                        history.path.zipWithNext().forEach { (start, end) ->
                            Polyline(
                                points = listOf(
                                    LatLng(start.latitude, start.longitude),
                                    LatLng(end.latitude, end.longitude)
                                ),
                                color = when (start.phase) {
                                    AppConstants.PHASE_BRISK -> Color.Red
                                    AppConstants.PHASE_SLOW -> Color.Blue
                                    AppConstants.PHASE_WARMUP -> Color.Green
                                    else -> Color.Gray
                                },
                                width = 10f
                            )
                        }
                    }
                }
            }
        }
    }
}
