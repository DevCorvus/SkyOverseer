package com.example.skyoverseer

import android.Manifest
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import com.example.skyoverseer.models.WeatherViewModel
import com.example.skyoverseer.repositories.DailyWeatherData
import com.example.skyoverseer.repositories.HourlyWeatherData
import com.example.skyoverseer.ui.theme.SkyOverseerTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.skyoverseer.data.WMO_WEATHER_CODES
import com.example.skyoverseer.data.WMO_WEATHER_CODE_ICONS
import com.example.skyoverseer.models.LocationLookupViewModel
import com.example.skyoverseer.repositories.CityLookupData
import com.example.skyoverseer.repositories.WeatherData
import com.example.skyoverseer.workers.WeatherWorker
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.isActive
import org.ocpsoft.prettytime.PrettyTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.minutes

@AndroidEntryPoint
class MainActivity : ComponentActivity(), DeviceLocationManager.LocationResultListener {
    private var isInitialLaunch: Boolean = true

    private lateinit var sharedPreferences: SharedPreferences
    private lateinit var workManager: WorkManager

    private lateinit var requestLocationPermissionLauncher: ActivityResultLauncher<String>
    private lateinit var requestPostNotificationsPermissionLauncher: ActivityResultLauncher<String>
    private lateinit var deviceLocationManager: DeviceLocationManager

    private var showLocationFormModal by mutableStateOf(false)
    private var canReopenLocationFormModal by mutableStateOf(false)

    private val weatherViewModel: WeatherViewModel by viewModels<WeatherViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        sharedPreferences = this.getPreferences(MODE_PRIVATE)
        workManager = WorkManager.getInstance(this)

        requestLocationPermissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { isGranted: Boolean ->
            if (isGranted) {
                with(sharedPreferences.edit()) {
                    putBoolean(KEY_SHOULD_USE_MANUAL_LOCATION, false)
                    apply()
                }
                requestPostNotificationsPermissionIfNeeded()
                lifecycleScope.launch {
                    deviceLocationManager.requestLocation()
                }
            } else {
                showLocationFormModal = true
                canReopenLocationFormModal = false
            }
        }

        requestPostNotificationsPermissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { isGranted: Boolean ->
            if (isGranted) {
                Toast.makeText(
                    applicationContext, "Thanks! We will try not to be annoying", Toast.LENGTH_SHORT
                ).show()
            } else {
                Toast.makeText(applicationContext, "No problemo", Toast.LENGTH_SHORT).show()
                with(sharedPreferences.edit()) {
                    putBoolean(KEY_SHOULD_REQUEST_POST_NOTIFICATIONS, false)
                    apply()
                }
            }
        }

        deviceLocationManager = DeviceLocationManager(this.applicationContext).apply {
            setLocationResultListener(this@MainActivity)
        }

        val weatherAppCacheFlow = weatherViewModel.getCacheAsFlow()

        enableEdgeToEdge()
        setContent {
            val weatherAppCacheState = weatherAppCacheFlow.collectAsState(null)

            LaunchedEffect(weatherAppCacheState.value) {
                val cache = weatherAppCacheState.value

                if (cache != null) {
                    val isValid = weatherViewModel.setStateFromCacheIfValid(cache)
                    val isFresh = weatherViewModel.isCurrentStateFresh()

                    Log.d("State (onCacheChange)", "Is Fresh = $isFresh")

                    val shouldUseManualLocation =
                        sharedPreferences.getBoolean(KEY_SHOULD_USE_MANUAL_LOCATION, false)

                    canReopenLocationFormModal = shouldUseManualLocation

                    if (isValid && isFresh) {
                        initOrRestartWeatherWorker()
                    } else {
                        fetchLastData()
                    }
                }
            }


            val weatherUiState = weatherViewModel.uiState.collectAsState()

            val showCurrentWeather = weatherUiState.value.showCurrentWeather
            val currentWeather = weatherUiState.value.currentWeather
            val currentHourWeather = weatherUiState.value.currentHourWeather
            val currentHourWeatherDisplayed = weatherUiState.value.currentHourWeatherDisplayed
            val threats = weatherUiState.value.currentWeather?.threats
            val rangeOfHours = weatherUiState.value.rangeOfHours
            val weekWeather = weatherUiState.value.weekWeather
            val updatedAt = weatherUiState.value.updatedAt

            LaunchedEffect(currentHourWeatherDisplayed, currentHourWeather) {
                if (currentHourWeatherDisplayed == null && currentHourWeather != null) {
                    weatherViewModel.setCurrentHourWeatherDisplayed(currentHourWeather)
                }
            }

            val backgroundDayColors = listOf(Color(0xFF62CFF4), Color(0xFF2C67F2))
            val backgroundNightColors = listOf(Color(0xFF0A2342), Color(0xFF283E51))

            val dynamicTextColor = if (currentHourWeatherDisplayed?.isDay == true) {
                Color.White
            } else {
                Color.White
            }

            var isThreatsSliderTimeout by remember { mutableStateOf(false) }

            SkyOverseerTheme {
                CompositionLocalProvider(LocalContentColor provides dynamicTextColor) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    if (weatherUiState.value.currentHourWeatherDisplayed?.isDay == true) backgroundDayColors else backgroundNightColors
                                )
                            )
                    ) {
                        Scaffold(
                            modifier = Modifier.fillMaxSize(), containerColor = Color.Transparent
                        ) { innerPadding ->
                            val scope = rememberCoroutineScope()

                            if (showLocationFormModal) {
                                CitySelectionModal(
                                    onLocationSelected = { it ->
                                        weatherViewModel.setCurrentCity(it.name)
                                        weatherViewModel.setCurrentLocation(it.location)
                                        showLocationFormModal = false

                                        lifecycleScope.launch {
                                            try {
                                                weatherViewModel.fetchAndUpdateWeather()
                                                weatherViewModel.fetchAndUpdateWeekWeather()
                                                val success =
                                                    weatherViewModel.updateCacheFromCurrentStateIfValid()

                                                if (success) {
                                                    with(sharedPreferences.edit()) {
                                                        putBoolean(
                                                            KEY_SHOULD_USE_MANUAL_LOCATION, true
                                                        )
                                                        apply()
                                                    }
                                                    canReopenLocationFormModal = true
                                                }
                                            } catch (_: Exception) {
                                                Toast.makeText(
                                                    applicationContext,
                                                    "Could not fetch last weather data",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    },
                                    onReconsideringPermission = { openAppSettings() },
                                    closable = canReopenLocationFormModal,
                                    onClose = { showLocationFormModal = false })
                            }

                            PullToRefreshBox(
                                isRefreshing = weatherUiState.value.isRefreshing,
                                onRefresh = {
                                    scope.launch {
                                        weatherViewModel.setIsRefreshing(true)
                                        fetchLastData()
                                        weatherViewModel.setCurrentHourWeatherDisplayed(
                                            currentHourWeather
                                        )
                                        weatherViewModel.setIsRefreshing(false)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Transparent),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    TopBar(
                                        currentCity = weatherUiState.value.currentCity,
                                        onTapLocation = {
                                            if (canReopenLocationFormModal) {
                                                showLocationFormModal = true
                                            }
                                        })

                                    if (currentWeather != null && currentHourWeatherDisplayed != null) {
                                        val configuration = LocalConfiguration.current
                                        val isLandscape =
                                            configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

                                        Spacer(modifier = Modifier.height(8.dp))

                                        MainStatus(
                                            isThreatsSliderTimeout,
                                            showCurrentWeather,
                                            dynamicTextColor,
                                            currentWeather,
                                            currentHourWeather,
                                            currentHourWeatherDisplayed,
                                            rangeOfHours,
                                            threats,
                                            modifier = if (!isLandscape) Modifier.weight(1f) else Modifier
                                        )
                                    } else if (currentHourWeatherDisplayed == null) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier
                                                    .width(64.dp)
                                                    .offset(y = (-20).dp),
                                                color = dynamicTextColor,
                                                trackColor = dynamicTextColor.copy(0.5f)
                                            )
                                        }
                                    }

                                    if (currentHourWeatherDisplayed != null) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            LastSyncTimestamp(updatedAt, dynamicTextColor)
                                            DaySummary(
                                                onUserChange = {
                                                    scope.launch {
                                                        isThreatsSliderTimeout = true
                                                        delay(5000L)
                                                        isThreatsSliderTimeout = false
                                                    }
                                                })
                                            if (!weekWeather.isNullOrEmpty()) {
                                                WeekSummary(weekWeather)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()

        if (showLocationFormModal) {
            if (deviceLocationManager.hasPermissions()) {
                showLocationFormModal = false
                canReopenLocationFormModal = false
                lifecycleScope.launch {
                    deviceLocationManager.requestLocation()
                }
            }
        } else {
            val shouldUseManualLocation =
                sharedPreferences.getBoolean(KEY_SHOULD_USE_MANUAL_LOCATION, false)
            val hasPermissions = deviceLocationManager.hasPermissions()

            if (shouldUseManualLocation && hasPermissions || !shouldUseManualLocation && !hasPermissions) {
                canReopenLocationFormModal = false
                lifecycleScope.launch {
                    deviceLocationManager.requestLocation()
                }
            }
        }

        if (isInitialLaunch) {
            isInitialLaunch = false
        } else {
            lifecycleScope.launch {
                val success = weatherViewModel.updateCurrentStateIfStaleFromFreshCache()
                Log.d("State (onResume)", "From Cache = $success")
            }
        }
    }

    fun initOrRestartWeatherWorker() {
        workManager.enqueueUniquePeriodicWork(
            KEY_WEATHER_WORKER_NAME,
            ExistingPeriodicWorkPolicy.REPLACE,
            getRefreshWeatherWorkerRequest(),
        )
    }

    suspend fun fetchLastData() {
        val hasLocationPermission = deviceLocationManager.hasPermissions()
        val shouldUseManualLocation =
            sharedPreferences.getBoolean(KEY_SHOULD_USE_MANUAL_LOCATION, false)

        if (!hasLocationPermission && !shouldUseManualLocation) {
            showLocationFormModal = true
            canReopenLocationFormModal = false
            return
        }

        if (hasLocationPermission) {
            deviceLocationManager.requestLocation()

            if (shouldUseManualLocation) {
                canReopenLocationFormModal = false
                with(sharedPreferences.edit()) {
                    putBoolean(KEY_SHOULD_USE_MANUAL_LOCATION, false)
                    apply()
                }
            }
        } else {
            try {
                weatherViewModel.fetchAndUpdateWeather()
                weatherViewModel.fetchAndUpdateWeekWeather()
                weatherViewModel.updateCacheFromCurrentStateIfValid()
                canReopenLocationFormModal = true
            } catch (_: Exception) {
                Toast.makeText(
                    applicationContext, "Could not fetch last weather data", Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun getRefreshWeatherWorkerRequest(id: UUID? = null): PeriodicWorkRequest {
        val duration: Long = 30
        val timeUnit = TimeUnit.MINUTES

        val refreshWeatherWorkerRequestBuilder =
            PeriodicWorkRequestBuilder<WeatherWorker>(duration, timeUnit).setInitialDelay(
                duration,
                timeUnit,
            ).setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED)
                    .setRequiresBatteryNotLow(true).build()
            )

        if (id != null) {
            refreshWeatherWorkerRequestBuilder.setId(id)
        }

        return refreshWeatherWorkerRequestBuilder.build()
    }

    override fun onLocationDisabled() {
        Toast.makeText(applicationContext, "Turn on location", Toast.LENGTH_SHORT).show()
        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        startActivity(intent)
    }

    override fun onLocationReceived(location: Location) {
        weatherViewModel.setCurrentLocation(location)

        lifecycleScope.launch {
            try {
                weatherViewModel.fetchAndUpdateWeather()
                weatherViewModel.fetchAndUpdateWeekWeather()
                val success = weatherViewModel.updateCacheFromCurrentStateIfValid()
                Log.d("Cache (onLocationReceived)", "From State = $success")
            } catch (_: Exception) {
                Toast.makeText(
                    applicationContext, "Could not fetch last weather data", Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onCityNameReceived(cityName: String) {
        weatherViewModel.setCurrentCity(cityName)

        lifecycleScope.launch {
            val success = weatherViewModel.updateCacheFromCurrentStateIfValid()
            Log.d("Cache (onCityNameReceived)", "From State = $success")
        }
    }

    override fun onLocationError(message: String) {
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
    }

    override fun onRequestLocationPermission() {
        requestLocationPermissionLauncher.launch(
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }

    companion object {
        const val KEY_WEATHER_WORKER_NAME = "weather"
        const val KEY_SHOULD_USE_MANUAL_LOCATION = "KEY_SHOULD_USE_MANUAL_LOCATION"
        const val KEY_SHOULD_REQUEST_POST_NOTIFICATIONS = "KEY_SHOULD_REQUEST_POST_NOTIFICATIONS"
    }

    fun requestPostNotificationsPermissionIfNeeded() {
        val shouldRequestPostNotifications =
            sharedPreferences.getBoolean(KEY_SHOULD_REQUEST_POST_NOTIFICATIONS, true)

        if (shouldRequestPostNotifications && !hasPostNotificationsPermission()) {
            requestPostNotificationsPermissionLauncher.launch(
                Manifest.permission.POST_NOTIFICATIONS
            )
        }
    }

    fun hasPostNotificationsPermission(): Boolean {
        return ActivityCompat.checkSelfPermission(
            applicationContext, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        ).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
            addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
        }
        startActivity(intent)
    }
}

@Composable
fun TopBar(currentCity: String?, onTapLocation: () -> Unit = {}) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text("Sky Overseer")

        if (currentCity != null) {
            Row(Modifier.clickable { onTapLocation() }) {
                Text(currentCity)
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    painter = painterResource(R.drawable.outline_home_pin_24),
                    contentDescription = "Location Icon",
                )
            }
        }
    }
}

@Composable
fun RelativeTimeSpan(time: LocalDateTime, modifier: Modifier = Modifier) {
    var relativeTimeSpanString by remember { mutableStateOf("") }

    val prettyTime = PrettyTime(Locale.of("en"))

    LaunchedEffect(time) {
        val zoneId = ZoneId.systemDefault()

        while (isActive) {
            val timeInstant = time.atZone(zoneId).toInstant()
            val timeInMillis = timeInstant.toEpochMilli()

            relativeTimeSpanString = prettyTime.format(Date(timeInMillis))

            delay(1.minutes)
        }
    }

    Text(relativeTimeSpanString, modifier = modifier)
}

@Composable
fun WeatherIcon(weatherCode: Int, isDay: Boolean, modifier: Modifier = Modifier) {
    val icons = WMO_WEATHER_CODE_ICONS[weatherCode]
    val selectedIcon = (if (isDay) icons?.first else icons?.second) ?: R.drawable.clear

    Image(
        modifier = modifier,
        painter = painterResource(selectedIcon),
        contentDescription = "Weather Icon",
    )
}

@Composable
fun MainStatus(
    isThreatsSliderTimeout: Boolean,
    showCurrentWeather: Boolean,
    dynamicTextColor: Color,
    currentWeather: WeatherData?,
    currentHourWeather: HourlyWeatherData?,
    currentHourWeatherDisplayed: HourlyWeatherData?,
    rangeOfHours: List<HourlyWeatherData>?,
    threats: List<HourlyWeatherData>?,
    modifier: Modifier = Modifier
) {
    MainStatusTabs(
        showCurrentWeather, dynamicTextColor, currentHourWeather, threatsCount = threats?.size ?: 0
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (showCurrentWeather) {
            MainWeatherStatus(
                showCurrentWeather = true,
                currentWeather,
                currentHourWeatherDisplayed,
                rangeOfHours,
            )
        } else {
            MainWeatherThreatsStatus(
                isThreatsSliderTimeout,
                currentWeather,
                currentHourWeatherDisplayed,
                rangeOfHours,
                threats,
            )
        }
    }
}

@Composable
fun MainStatusTabs(
    showCurrentWeather: Boolean,
    dynamicTextColor: Color,
    currentHourWeather: HourlyWeatherData?,
    threatsCount: Int,
    weatherViewModel: WeatherViewModel = viewModel()
) {
    val selectedTabIndex = if (showCurrentWeather) 0 else 1

    val context = LocalContext.current

    SecondaryTabRow(
        selectedTabIndex = selectedTabIndex,
        containerColor = Color.Transparent,
        contentColor = dynamicTextColor,
        indicator = {
            TabRowDefaults.SecondaryIndicator(
                modifier = Modifier.tabIndicatorOffset(
                    selectedTabIndex
                ), color = dynamicTextColor
            )
        },
        divider = {
            HorizontalDivider(
                color = dynamicTextColor.copy(
                    0.5f
                )
            )
        },
    ) {
        Tab(
            selected = showCurrentWeather,
            onClick = {
                weatherViewModel.setCurrentHourWeatherDisplayed(currentHourWeather)
                weatherViewModel.setShowCurrentWeather(true)
            },
            text = { Text("Current") }
        )
        Tab(
            selected = !showCurrentWeather,
            onClick = {
                if (threatsCount > 0) {
                    weatherViewModel.setShowCurrentWeather(false)
                } else {
                    Toast.makeText(context, "Nothing to worry about for now", Toast.LENGTH_SHORT)
                        .show()
                }
            },
            text = { Text("Threats ($threatsCount)") }
        )
    }
}

@Composable
fun MainWeatherThreatsStatus(
    isThreatsSliderTimeout: Boolean,
    currentWeather: WeatherData?,
    currentHourWeatherDisplayed: HourlyWeatherData?,
    rangeOfHours: List<HourlyWeatherData>?,
    threats: List<HourlyWeatherData>?,
    weatherViewModel: WeatherViewModel = viewModel(),
) {
    if (threats == null) {
        return
    } else if (threats.isEmpty()) {
        weatherViewModel.setShowCurrentWeather(true)
        return
    }

    var isTimeout by remember { mutableStateOf(false) }
    var threatIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(isTimeout, isThreatsSliderTimeout) {
        if (!isTimeout && !isThreatsSliderTimeout) {
            while (true) {
                delay(5000L)
                if (threatIndex == threats.lastIndex) {
                    threatIndex = 0
                } else {
                    threatIndex++
                }
            }
        }
    }

    LaunchedEffect(threatIndex) {
        weatherViewModel.setCurrentHourWeatherDisplayed(threats[threatIndex])
    }

    LaunchedEffect(isThreatsSliderTimeout) {
        if (currentHourWeatherDisplayed != null) {
            val selectedIndex =
                threats.indexOfFirst { it -> it.time.isEqual(currentHourWeatherDisplayed.time) }

            if (selectedIndex != -1) {
                threatIndex = selectedIndex
            }
        }
    }

    val scope = rememberCoroutineScope()

    MainWeatherStatus(
        showCurrentWeather = false,
        currentWeather,
        currentHourWeatherDisplayed,
        rangeOfHours,
        onUserSwipe = { page ->
            threatIndex = page
            scope.launch {
                isTimeout = true
                delay(6000L)
                isTimeout = false
            }
        })
}

@Composable
fun MainWeatherStatus(
    showCurrentWeather: Boolean,
    currentWeather: WeatherData?,
    currentHourWeatherDisplayed: HourlyWeatherData?,
    rangeOfHours: List<HourlyWeatherData>?,
    onUserSwipe: (Int) -> Unit = {},
    weatherViewModel: WeatherViewModel = viewModel(),
) {
    if (currentWeather == null || currentHourWeatherDisplayed == null || rangeOfHours == null) {
        return
    }

    val pagerState = rememberPagerState(
        pageCount = { if (showCurrentWeather) rangeOfHours.size else currentWeather.threats.size },
        initialPage = if (showCurrentWeather) rangeOfHours.size / 2 else 0
    )

    LaunchedEffect(pagerState.currentPage) {
        val page = pagerState.currentPage
        val hour = if (showCurrentWeather) rangeOfHours[page] else currentWeather.threats[page]

        if (!hour.time.isEqual(currentHourWeatherDisplayed.time)) {
            weatherViewModel.setCurrentHourWeatherDisplayed(hour)
        }
    }

    LaunchedEffect(currentHourWeatherDisplayed.time, pagerState.isScrollInProgress) {
        if (!pagerState.isScrollInProgress) {
            val page = if (showCurrentWeather) {
                rangeOfHours.indexOfFirst { it.time.isEqual(currentHourWeatherDisplayed.time) }
            } else {
                currentWeather.threats.indexOfFirst { it.time.isEqual(currentHourWeatherDisplayed.time) }
            }

            if (page != -1 && page != pagerState.currentPage) {
                pagerState.animateScrollToPage(page)
            }
        }
    }

    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()
    var isUserSwipe by remember { mutableStateOf(false) }

    LaunchedEffect(isDragged) {
        if (isDragged) {
            isUserSwipe = true
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { settledPage ->
            if (isUserSwipe) {
                onUserSwipe(settledPage)
                isUserSwipe = false
            }
        }
    }

    HorizontalPager(
        state = pagerState, pageSize = PageSize.Fill, modifier = Modifier.fillMaxWidth()
    ) { page ->
        val hour = if (showCurrentWeather) rangeOfHours[page] else currentWeather.threats[page]

        Column(
            modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally
        ) {
            WeatherIcon(
                weatherCode = hour.weatherCode, isDay = hour.isDay, modifier = Modifier.size(150.dp)
            )
            Text(hour.time.toDisplayString(), fontSize = 32.sp)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                WMO_WEATHER_CODES[hour.weatherCode] ?: "Unknown",
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            MainWeatherStats(hour)
        }
    }
}

@Composable
fun MainWeatherStats(data: HourlyWeatherData) {
    var showAltStats by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(3000L)
            showAltStats = !showAltStats
        }
    }

    val slideTransition =
        (slideInVertically { height -> height } + fadeIn()).togetherWith(slideOutVertically { height -> -height } + fadeOut())

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(R.drawable.thermometer_celsius),
                contentDescription = "Temperature Icon",
            )
            AnimatedContent(
                targetState = showAltStats,
                transitionSpec = { slideTransition },
                label = "TemperatureStatAnimation",
            ) { isAltStats ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (isAltStats) {
                        Text("${data.feltTemperature}")
                        Text("(Feels ${data.feltTemperatureStatus})", fontSize = 8.sp)
                    } else {
                        Text(data.temperature.toString())
                        Text("(${data.temperatureStatus})", fontSize = 8.sp)
                    }
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(if (data.humidity >= 60) R.drawable.raindrops else R.drawable.raindrop),
                contentDescription = "Humidity Icon",
            )
            Text("${data.humidity}%")
            Text("(${data.humidityStatus})", fontSize = 8.sp)
        }
        AnimatedContent(
            targetState = showAltStats,
            transitionSpec = { slideTransition },
            label = "WindStatAnimation",
        ) { isAltStats ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (isAltStats) {
                    Image(
                        painter = painterResource(R.drawable.wind),
                        contentDescription = "Wind Gusts Icon",
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(data.windGustSpeed.toString() + " km/h")
                        Text("(${data.windGustSpeedStatus})", fontSize = 8.sp)
                    }
                } else {
                    Image(
                        painter = painterResource(R.drawable.windsock),
                        contentDescription = "Wind Icon",
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(data.windSpeed.toString() + " km/h")
                        Text("(${data.windSpeedStatus})", fontSize = 8.sp)
                    }
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                modifier = Modifier.rotate(data.windDirection.toFloat()),
                painter = painterResource(R.drawable.compass),
                contentDescription = "Wind Direction Icon",
            )

            val directions = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
            val directionAngleWithOffset = data.windDirection + 22.5
            val directionIndex = (directionAngleWithOffset / 45.0).toInt() % directions.size
            val direction = directions[directionIndex]

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${data.windDirection}°")
                Text("($direction)", fontSize = 8.sp)
            }
        }
    }
}

@Composable
fun DaySummary(onUserChange: () -> Unit = {}, weatherViewModel: WeatherViewModel = viewModel()) {
    var isInitialComposition by remember { mutableStateOf(true) }
    var isPressed by remember { mutableStateOf(false) }
    var isTimeout by remember { mutableStateOf(false) }

    val weatherUiState = weatherViewModel.uiState.collectAsState()

    val showCurrentWeather = weatherUiState.value.showCurrentWeather
    val currentHourWeatherDisplayed = weatherUiState.value.currentHourWeatherDisplayed ?: return
    val rangeOfHours = weatherUiState.value.rangeOfHours ?: return

    val listState = rememberLazyListState()

    val density = LocalDensity.current
    val columnSize = 44.dp
    val columnSizeInPx = with(density) { columnSize.toPx() }

    val currentHourIndexFromRange = (rangeOfHours.size / 2)
    val currentHourDisplayedIndexFromRange = rangeOfHours.indexOfFirst {
        it.time.isEqual(currentHourWeatherDisplayed.time)
    }

    val dayColors = listOf(Color(0xFF62CFF4), Color(0xFF2C67F2))
    val nightColors = listOf(Color(0xFF0A2342), Color(0xFF283E51))
    val twilightColor = Color(0xFFe18957)

    val twilightChanges = rangeOfHours.indices.drop(1)
        .filter { i -> rangeOfHours[i].isDay != rangeOfHours[i - 1].isDay }
        .map { i -> Pair(i - 1, i) }

    LaunchedEffect(Unit) {
        if (isInitialComposition) {
            listState.scrollToItem(
                index = currentHourDisplayedIndexFromRange,
                scrollOffset = -listState.layoutInfo.viewportSize.width / 2 + columnSizeInPx.toInt() / 2
            )
            isInitialComposition = false
        }
    }

    LaunchedEffect(currentHourDisplayedIndexFromRange) {
        if (!isInitialComposition && !isTimeout) {
            listState.animateScrollToItem(
                index = currentHourDisplayedIndexFromRange,
                scrollOffset = -listState.layoutInfo.viewportSize.width / 2 + columnSizeInPx.toInt() / 2
            )
        }
    }

    LaunchedEffect(isPressed) {
        isTimeout = true
        delay(3000L)
        isTimeout = false
    }

    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { offset ->
                        isPressed = true
                        try {
                            awaitRelease()
                        } finally {
                            isPressed = false
                        }
                    })
            },
    ) {
        itemsIndexed(rangeOfHours) { i, hour ->
            val twilightChange = twilightChanges.find { it.first == i || it.second == i }
            val isTransitive = twilightChange != null
            val isSunrise =
                if (twilightChange != null) rangeOfHours[twilightChange.second].isDay else false

            val isPast = i < currentHourIndexFromRange

            var textColor = when {
                i == currentHourDisplayedIndexFromRange -> Color(0xFF32CD32)
                hour.isThreat -> Color.Yellow
                else -> if (hour.isDay) Color.Black else Color.White
            }.copy(if (isPast) 0.7f else 1.0f)

            if (!showCurrentWeather) {
                textColor = textColor.copy(if (!hour.isThreat || isPast) 0.5f else 1.0f)
            }

            val animatedTextColor by animateColorAsState(
                targetValue = textColor, label = "TextColorAnimation"
            )

            val fontWeight = when {
                i == currentHourIndexFromRange || i == currentHourDisplayedIndexFromRange -> FontWeight.SemiBold
                else -> FontWeight.Normal
            }

            Column(
                modifier = Modifier
                    .clickable {
                        if (showCurrentWeather || hour.isThreat && !isPast) {
                            weatherViewModel.setCurrentHourWeatherDisplayed(hour)
                            onUserChange()
                        }
                    }
                    .width(columnSize)
                    .then(
                        when {
                            isTransitive && isSunrise && !hour.isDay -> Modifier
                                .background(
                                    Brush.verticalGradient(
                                        nightColors
                                    )
                                )
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color.Transparent, twilightColor)
                                    )
                                )

                            isTransitive && isSunrise && hour.isDay -> Modifier
                                .background(
                                    Brush.verticalGradient(
                                        dayColors
                                    )
                                )
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(twilightColor, Color.Transparent)
                                    )
                                )

                            isTransitive && !isSunrise && hour.isDay -> Modifier
                                .background(
                                    Brush.verticalGradient(
                                        dayColors
                                    )
                                )
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color.Transparent, twilightColor)
                                    )
                                )

                            isTransitive && !isSunrise && !hour.isDay -> Modifier
                                .background(
                                    Brush.verticalGradient(
                                        nightColors
                                    )
                                )
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(twilightColor, Color.Transparent)
                                    )
                                )

                            else -> if (hour.isDay) Modifier.background(
                                Brush.verticalGradient(dayColors)
                            )
                            else Modifier.background(Brush.verticalGradient(nightColors))
                        }
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(4.dp))
                    WeatherIcon(
                        hour.weatherCode,
                        hour.isDay,
                        modifier = Modifier.size(24.dp),
                    )
                }
                CompositionLocalProvider(
                    LocalTextStyle provides LocalTextStyle.current.copy(
                        color = animatedTextColor,
                        fontWeight = fontWeight,
                    )
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            hour.temperature.toString(),
                            style = LocalTextStyle.current.copy(fontSize = 10.sp),
                        )
                        Text(
                            hour.time.format(DateTimeFormatter.ofPattern("h a")),
                            style = LocalTextStyle.current.copy(fontSize = 8.sp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WeekSummary(daily: List<DailyWeatherData>) {
    val dayOfWeekFormatter = DateTimeFormatter.ofPattern("E")

    CompositionLocalProvider(LocalContentColor provides Color.Black.copy(0.8f)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(2.dp)
                .horizontalScroll(rememberScrollState()),
        ) {
            for (day in daily) {
                Column(
                    modifier = Modifier
                        .padding(2.dp)
                        .shadow(
                            elevation = 2.dp, shape = RoundedCornerShape(10.dp)
                        )
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    WeatherIcon(
                        day.weatherCode,
                        true,
                    )
                    Text(day.temperature.toString())
                    Text(day.time.format(dayOfWeekFormatter))
                }
            }
        }
    }
}

@Composable
fun LastSyncTimestamp(updatedAt: LocalDateTime?, dynamicTextColor: Color) {
    if (updatedAt == null) return

    val dimmedColor = dynamicTextColor.copy(0.3f)

    val uriHandler = LocalUriHandler.current

    CompositionLocalProvider(
        LocalTextStyle provides LocalTextStyle.current.copy(
            fontSize = 12.sp, color = dimmedColor
        )
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center
        ) {
            Row {
                Text("Last sync ")
                RelativeTimeSpan(updatedAt)
                Text(" from ")
                Text(
                    "Open-Meteo",
                    style = LocalTextStyle.current.copy(textDecoration = TextDecoration.Underline),
                    modifier = Modifier.clickable {
                        uriHandler.openUri("https://open-meteo.com/")
                    },
                )
            }
        }
    }
}

@Composable
fun CitySelectionModal(
    onLocationSelected: (CityLookupData) -> Unit,
    onReconsideringPermission: () -> Unit,
    closable: Boolean,
    onClose: () -> Unit,
    locationLookupViewModel: LocationLookupViewModel = viewModel(),
) {
    val locationLookupUiState = locationLookupViewModel.uiState.collectAsState()

    val isLookupLoading = locationLookupUiState.value.isLoading
    val isLookupTimeout = locationLookupUiState.value.isTimeout
    val lastLookup = locationLookupUiState.value.lastLookup
    val lookupResults = locationLookupUiState.value.results

    var input by remember { mutableStateOf("") }
    var selectedResult by remember { mutableStateOf<Int?>(null) }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    Dialog(
        onDismissRequest = {
            if (closable) {
                onClose()
            }
        }, properties = DialogProperties(
            dismissOnBackPress = closable,
            dismissOnClickOutside = closable,
        )
    ) {
        Card(
            modifier = Modifier
                .wrapContentSize()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Search Your City")
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Lookup data from ",
                        fontSize = 12.sp,
                    )
                    Text(
                        text = "OpenStreetMap",
                        style = TextStyle(textDecoration = TextDecoration.Underline),
                        fontSize = 12.sp,
                        modifier = Modifier.clickable {
                            uriHandler.openUri("https://www.openstreetmap.org/copyright")
                        },
                    )
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { "City Name" },
                    modifier = Modifier.fillMaxWidth(1f)
                )
                Button(
                    onClick = {
                        scope.launch {
                            try {
                                locationLookupViewModel.lookupCity(input)
                            } catch (_: Exception) {
                                Toast.makeText(context, "Could not lookup city", Toast.LENGTH_SHORT)
                                    .show()
                            }
                        }
                    },
                    enabled = input.isNotBlank() && !isLookupLoading && !isLookupTimeout && input != lastLookup,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Lookup")
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        painter = painterResource(R.drawable.outline_map_search_24),
                        contentDescription = "Location Lookup Icon",
                    )
                }
                if (lookupResults != null) {
                    Spacer(Modifier.height(12.dp))
                    if (lookupResults.isNotEmpty()) {
                        LazyColumn(
                            state = rememberLazyListState(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.heightIn(max = 200.dp)
                        ) {
                            itemsIndexed(lookupResults) { i, cityLookup ->
                                Row(
                                    Modifier.selectable(
                                        selected = i == selectedResult,
                                        onClick = { selectedResult = i },
                                    )
                                ) {
                                    RadioButton(
                                        selected = i == selectedResult,
                                        onClick = { selectedResult = i },
                                    )
                                    Text(cityLookup.descriptiveName)
                                }
                            }
                        }
                        if (selectedResult != null) {
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    val selectedCityIndex = selectedResult
                                    if (selectedCityIndex != null) {
                                        onLocationSelected(lookupResults[selectedCityIndex])
                                        locationLookupViewModel.reset()
                                    }
                                },
                                enabled = selectedResult != null,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Confirm Selection")
                            }
                        }
                    } else {
                        Text("No results")
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { onReconsideringPermission() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Changed my mind")
                        Text("(Grant Location Permission)", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}