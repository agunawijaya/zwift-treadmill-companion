// MainScreen.kt updated with support for goal input and history graph data

package com.juno.zwifttreadmillcompanion

import android.os.VibrationEffect
import android.os.Vibrator
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import kotlin.sequences.toList
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch


@Composable
fun MainScreen(
    isConnected: Boolean,
    onConnectToggle: () -> Unit,
    onSpeedSelected: (Float, Float) -> Unit,
    heightInput: String,
    onHeightChanged: (String) -> Unit,
    currentSpeed: Float,
    totalDistance: Float,
    totalTime: Long,
    averagePace: String,
    currentPace: String,
    onReset: () -> Unit,
    onIncrementSpeed: () -> Unit,
    onDecrementSpeed: () -> Unit,
    progress: Float,
    isPaused: Boolean,
    onPauseResume: () -> Unit,
    selectedTheme: ThemeOption,
    onThemeChange: (ThemeOption) -> Unit,
    goalType: String,
    onGoalTypeChanged: (String) -> Unit,
    goalValue: String,
    onGoalValueChanged: (String) -> Unit,
    intervalList: List<IntervalStep>,
    onAddInterval: (IntervalStep) -> Unit,
    onRemoveInterval: (Int) -> Unit,
    repeatCount: Int,
    onRepeatCountChanged: (Int) -> Unit,
    runForever: Boolean,
    onRunForeverChanged: (Boolean) -> Unit,
    intervalRunning: Boolean,
    intervalPaused: Boolean,
    onIntervalStart: () -> Unit,
    onIntervalPauseResume: () -> Unit,
    onIntervalStop: () -> Unit,
    speedHistory: List<Float>,
    paceHistory: List<Float>,
    currentIntervalIndex: Int,
    currentLoopIndex: Int
) {
    val tabTitles = listOf("Connect", "Play", "Interval", "Reset")
    val tabIcons = listOf(Icons.Default.Build, Icons.Default.PlayArrow, Icons.Default.List, Icons.Default.Clear)
    var selectedTabIndex by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(WindowInsets.safeDrawing.asPaddingValues()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            TabRow(selectedTabIndex = selectedTabIndex) {
                tabTitles.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(title, softWrap = false, maxLines = 1) },
                        icon = { Icon(tabIcons[index], contentDescription = title) }
                    )
                }
            }

            when (selectedTabIndex) {
                0 -> ConnectTabContent(
                    isConnected = isConnected,
                    onConnectToggle = onConnectToggle,
                    heightInput = heightInput,
                    onHeightChanged = onHeightChanged,
                    selectedTheme = selectedTheme,
                    onThemeChange = onThemeChange,
                    goalType = goalType,
                    onGoalTypeChanged = onGoalTypeChanged,
                    goalValue = goalValue,
                    onGoalValueChanged = onGoalValueChanged
                )
                1 -> DashboardTabContent(
                    isConnected,
                    currentSpeed,
                    currentPace,
                    totalDistance,
                    totalTime,
                    averagePace,
                    heightInput,
                    onSpeedSelected,
                    onIncrementSpeed,
                    onDecrementSpeed,
                    progress,
                    isPaused,
                    onPauseResume
                )
                2 -> IntervalTabContent(
                intervalList,
                onAddInterval,
                onRemoveInterval,
                repeatCount,
                onRepeatCountChanged,
                runForever,
                onRunForeverChanged,
                onIntervalStart,
                onIntervalPauseResume,
                onIntervalStop,
                intervalRunning,
                intervalPaused,
                currentIntervalIndex,
                currentLoopIndex
            )
                3 -> ResetTabContent(
                    onReset = onReset,
                    speedHistory = speedHistory,
                    paceHistory = paceHistory
                )
            }
        }

        BannerAdView(adUnitId = BuildConfig.ADMOB_BANNER_AD_UNIT_ID)
    }
}

@Composable
fun ConnectTabContent(
    isConnected: Boolean,
    onConnectToggle: () -> Unit,
    heightInput: String,
    onHeightChanged: (String) -> Unit,
    selectedTheme: ThemeOption,
    onThemeChange: (ThemeOption) -> Unit,
    goalType: String,
    onGoalTypeChanged: (String) -> Unit,
    goalValue: String,
    onGoalValueChanged: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var goalMenuExpanded by remember { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { expanded = true }) {
            Text("Theme: ${selectedTheme.name}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ThemeOption.values().forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.name) },
                    onClick = {
                        onThemeChange(option)
                        expanded = false
                    }
                )
            }
        }
    }


    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Button(onClick = onConnectToggle, modifier = Modifier.fillMaxWidth()) {
            Text(if (isConnected) "Disconnect" else "Connect")
        }

        OutlinedTextField(
            value = heightInput,
            onValueChange = onHeightChanged,
            label = { Text("Enter Height (cm)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )



        Text("Goal Type:")

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onGoalTypeChanged("Distance") },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (goalType == "Distance") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
                )
            ) {
                Text("Distance", color = if (goalType == "Distance") MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
            }

            Button(
                onClick = { onGoalTypeChanged("Time") },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (goalType == "Time") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
                )
            ) {
                Text("Time", color = if (goalType == "Time") MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
            }
        }


        val goalLabel = if (goalType == "Distance") "Goal (km)" else "Goal (min)"

        OutlinedTextField(
            value = goalValue,
            onValueChange = onGoalValueChanged,
            label = { Text(goalLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Image(
            painter = painterResource(id = R.drawable.cadence_formula_diagram),
            contentDescription = "Cadence Formula Diagram",
            modifier = Modifier.fillMaxWidth()
        )
    }
}


@Composable
fun DashboardTabContent(
    isConnected: Boolean,
    currentSpeed: Float,
    currentPace: String,
    totalDistance: Float,
    totalTime: Long,
    averagePace: String,
    heightInput: String,
    onSpeedSelected: (Float, Float) -> Unit,
    onIncrementSpeed: () -> Unit,
    onDecrementSpeed: () -> Unit,
    progress: Float,
    isPaused: Boolean,
    onPauseResume: () -> Unit
) {
    if (!isConnected) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Please connect first.")
        }
        return
    }

    val context = LocalContext.current
    val vibrator = context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as Vibrator

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Dashboard(currentSpeed, currentPace, totalDistance, totalTime, averagePace)

        LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth())
        Text("Goal Progress: ${(progress * 100).toInt()}%")

        Text("Select Speed:")
        val speedOptions = listOf(0f, 3f, 5f, 6f, 6.5f, 7f, 7.5f, 8f, 9f)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            speedOptions.chunked(3).forEach { rowSpeeds ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    rowSpeeds.forEach { speed ->
                        val isSelected = speed == currentSpeed
                        val buttonColors = if (isSelected) {
                            ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        } else {
                            ButtonDefaults.buttonColors()
                        }

                        Button(
                            onClick = {
                                vibrator.vibrate(VibrationEffect.createOneShot(30, VibrationEffect.DEFAULT_AMPLITUDE))
                                val height = heightInput.toFloatOrNull() ?: 175f
                                onSpeedSelected(speed, height)
                            },
                            colors = buttonColors,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("$speed", color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(onClick = onDecrementSpeed, modifier = Modifier.weight(1f)) {
                Text("-")
            }
            Button(onClick = onIncrementSpeed, modifier = Modifier.weight(1f)) {
                Text("+")
            }
        }

        Button(onClick = onPauseResume, modifier = Modifier.fillMaxWidth()) {
            Text(if (isPaused) "Resume" else "Pause")
        }
    }
}

@Composable
fun Dashboard(
    currentSpeed: Float,
    currentPace: String,
    totalDistance: Float,
    totalTime: Long,
    averagePace: String
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Text("Current Speed: ${"%.1f".format(currentSpeed)}")
        Text("Current Pace: $currentPace")
        Text("Total Distance: ${"%.2f".format(totalDistance)} km")
        val minutes = totalTime / 60
        val seconds = totalTime % 60
        Text("Total Time: %02d:%02d".format(minutes, seconds))
        Text("Average Pace: $averagePace")
    }
}

@Composable
fun IntervalRunner(
    intervalList: List<IntervalStep>,
    repeatCount: Int,
    runForever: Boolean,
    running: Boolean,
    paused: Boolean,
    onUpdate: (currentStep: IntervalStep, stepIndex: Int, loop: Int) -> Unit,
    onFinish: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var intervalJob: Job? by remember { mutableStateOf<Job?>(null) }
    var lastRunningState by remember { mutableStateOf(false) }

    LaunchedEffect(running, paused) {
        if (running && !lastRunningState) {
            intervalJob?.cancel() // cancel any existing job
            intervalJob = scope.launch {
                val loops = if (runForever) Int.MAX_VALUE else repeatCount
                for (loop in 1..loops) {
                    for ((index, step) in intervalList.withIndex()) {
                        if (!running) break

                        onUpdate(step, index + 1, loop)

                        val totalMs = step.durationMinutes * 60 * 1000L
                        var elapsed = 0L
                        while (elapsed < totalMs) {
                            if (!running) return@launch
                            if (!paused) {
                                delay(1000L)
                                elapsed += 1000L
                            } else {
                                delay(100L)
                            }
                        }
                    }
                }
                onFinish()
            }
        }

        if (!running) {
            intervalJob?.cancel()
            intervalJob = null
        }

        lastRunningState = running
    }
}


@Composable
fun IntervalTabContent(
    intervalList: List<IntervalStep>,
    onAddInterval: (IntervalStep) -> Unit,
    onRemoveInterval: (Int) -> Unit,
    repeatCount: Int,
    onRepeatCountChanged: (Int) -> Unit,
    runForever: Boolean,
    onRunForeverChanged: (Boolean) -> Unit,
    onStart: () -> Unit,
    onPauseResume: () -> Unit,
    onStop: () -> Unit,
    intervalRunning: Boolean,
    intervalPaused: Boolean,
    currentIntervalIndex: Int,
    currentLoopIndex: Int
) {
    var durationInput by remember { mutableStateOf("") }
    var speedInput by remember { mutableStateOf("") }


    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Define Intervals")

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = durationInput,
                onValueChange = { durationInput = it },
                label = { Text("Duration (min)") },
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = speedInput,
                onValueChange = { speedInput = it },
                label = { Text("Speed (km/h)") },
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                val dur = durationInput.toIntOrNull()
                val spd = speedInput.toFloatOrNull()
                if (dur != null && spd != null) {
                    onAddInterval(IntervalStep(dur, spd))
                    durationInput = ""
                    speedInput = ""
                }
            }) {
                Text("Add")
            }
        }

        Text("Intervals:")
        intervalList.forEachIndexed { i, step ->
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("• ${step.durationMinutes} min @ ${step.speed} km/h")
                IconButton(onClick = { onRemoveInterval(i) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove")
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = repeatCount.toString(),
                onValueChange = { onRepeatCountChanged(it.toIntOrNull() ?: 1) },
                label = { Text("Repeat") },
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = runForever, onCheckedChange = onRunForeverChanged)
                Text("Repeat Forever")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onStart,
                enabled = intervalList.isNotEmpty() && !intervalRunning,
                modifier = Modifier.weight(1f)
            ) { Text("Start") }

            Button(
                onClick = onPauseResume,
                enabled = intervalRunning,
                modifier = Modifier.weight(1f)
            ) { Text(if (intervalPaused) "Resume" else "Pause") }

            Button(
                onClick = onStop,
                enabled = intervalRunning,
                modifier = Modifier.weight(1f)
            ) { Text("Stop") }
        }


        if (intervalRunning) {
            Text("Loop: $currentLoopIndex", style = MaterialTheme.typography.bodyLarge)
            Text("Step: ${currentIntervalIndex + 1} of ${intervalList.size}", style = MaterialTheme.typography.bodyLarge)
        }



    }
}

@Composable
fun ResetTabContent(
    onReset: () -> Unit,
    speedHistory: List<Float>,
    paceHistory: List<Float>
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Button(onClick = onReset, modifier = Modifier.fillMaxWidth()) {
            Text("Reset Dashboard")
        }

        Text("Speed Over Time")
        LineChart(speedHistory)

        Text("Pace Over Time")
        LineChart(paceHistory)
    }
}

@Composable
fun LineChart(
    data: List<Float>,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    yLabel: String = "",
    valueFormatter: (Float) -> String = { "%.1f".format(it) }
) {
    if (data.isEmpty()) return

    val padding = 32.dp
    val spacingPx = with(LocalDensity.current) { padding.toPx() }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .padding(horizontal = padding)
    ) {
        val max = data.maxOrNull() ?: 1f
        val min = data.minOrNull() ?: 0f
        val range = (max - min).takeIf { it > 0 } ?: 1f

        val stepY = size.height / 4
        val stepValue = range / 4

        val labelPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.GRAY
            textSize = 28f
        }

        for (i in 0..4) {
            val y = size.height - i * stepY
            drawLine(
                color = Color.LightGray,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1f
            )
            drawContext.canvas.nativeCanvas.drawText(
                valueFormatter(min + i * stepValue),
                0f,
                y - 4f,
                labelPaint
            )
        }

        val spacing = size.width / (data.size - 1).coerceAtLeast(1)
        val points = data.mapIndexed { i, value ->
            val x = i * spacing
            val y = size.height - ((value - min) / range) * size.height
            Offset(x, y)
        }

        for (i in 1 until points.size) {
            drawLine(
                color = lineColor,
                start = points[i - 1],
                end = points[i],
                strokeWidth = 4f
            )
        }
    }
}



@Composable
fun BannerAdView(adUnitId: String) {
    AndroidView(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        factory = { context ->
            MobileAds.initialize(context)
            AdView(context).apply {
                setAdSize(AdSize.BANNER)
                this.adUnitId = adUnitId
                loadAd(AdRequest.Builder().build())
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
        }
    )
}
