package com.juno.zwifttreadmillcompanion

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class ThemeOption { LIGHT, DARK, SYSTEM }
data class IntervalStep(val durationMinutes: Int, val speed: Float)

@Composable
fun AppContent(
    startGattServer: () -> Unit,
    startAdvertising: () -> Unit,
    stopGattServer: () -> Unit,
    stopAdvertising: () -> Unit,
    stopContinuousMeasurement: () -> Unit,
    updateSpeedAndCadence: (Float, Int, Int) -> Unit,
    startContinuousMeasurement: (Float, Int, Int) -> Unit,
    hasRequiredBluetoothPermissions: () -> Boolean
) {
    var isConnected by rememberSaveable { mutableStateOf(false) }
    var isPaused by rememberSaveable { mutableStateOf(false) }
    var currentSpeed by rememberSaveable { mutableStateOf(0f) }
    var speedBeforePause by rememberSaveable { mutableStateOf(0f) }
    var heightInput by rememberSaveable { mutableStateOf("175") }
    var totalDistance by rememberSaveable { mutableStateOf(0f) }
    var totalTime by rememberSaveable { mutableStateOf(0L) }
    var averagePace by rememberSaveable { mutableStateOf("0:00 /km") }
    var currentPace by rememberSaveable { mutableStateOf("0:00 /km") }
    var selectedTheme by rememberSaveable { mutableStateOf(ThemeOption.SYSTEM) }

    var goalType by rememberSaveable { mutableStateOf("Distance") }
    var goalValue by rememberSaveable { mutableStateOf("5") }

    val intervalList = remember { mutableStateListOf<IntervalStep>() }
    var intervalRunning by rememberSaveable { mutableStateOf(false) }
    var intervalPaused by rememberSaveable { mutableStateOf(false) }
    var intervalRepeatCount by rememberSaveable { mutableStateOf(1) }
    var intervalRunForever by rememberSaveable { mutableStateOf(false) }
    var intervalJob: Job? by remember { mutableStateOf(null) }

    val speedHistory = remember { mutableStateListOf<Float>() }
    val paceHistory = remember { mutableStateListOf<Float>() }

    val scope = rememberCoroutineScope()
    var timerJob: Job? by remember { mutableStateOf(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    var currentIntervalIndex by rememberSaveable { mutableStateOf(0) }
    var currentLoopIndex by rememberSaveable { mutableStateOf(1) }

    fun updatePaceValues(speed: Float) {
        currentPace = if (speed > 0f) {
            val paceSecPerKm = (3600 / speed).toInt()
            val paceMin = paceSecPerKm / 60
            val paceSec = paceSecPerKm % 60
            "%d:%02d /km".format(paceMin, paceSec)
        } else {
            "0:00 /km"
        }
    }

    fun trackMetrics(speed: Float) {
        speedHistory.add(speed)
        paceHistory.add(if (speed > 0f) 3600f / speed else 0f)
    }

    fun startRunningIfNeeded(speed: Float, heightCm: Float) {
        val strideM = (heightCm / 100) * 0.415f
        val strideUnits = (strideM * 100).toInt()
        val speedMps = speed / 3.6f
        val cadence = if (strideM > 0) ((speedMps / strideM) * 60).toInt() else 0

        startContinuousMeasurement(speed, cadence, strideUnits)
        updateSpeedAndCadence(speed, cadence, strideUnits)

        if (timerJob?.isActive != true) {
            timerJob = scope.launch {
                while (true) {
                    if (!isPaused && currentSpeed > 0f) {
                        totalTime++
                        totalDistance += currentSpeed / 3600f
                        trackMetrics(currentSpeed)

                        averagePace = if (totalDistance > 0f) {
                            val paceSecPerKm = (totalTime / totalDistance).toInt()
                            val paceMin = paceSecPerKm / 60
                            val paceSec = paceSecPerKm % 60
                            "%d:%02d /km".format(paceMin, paceSec)
                        } else "0:00 /km"
                    }
                    delay(1000)
                }
            }
        }
    }

    fun stopRunning() {
        stopContinuousMeasurement()
        updateSpeedAndCadence(0f, 0, 0)
        timerJob?.cancel()
    }

    fun startIntervalWorkout(heightCm: Float) {
        if (intervalList.isEmpty()) return
        stopRunning()
        intervalRunning = true
        intervalPaused = false

        val totalLoops = if (intervalRunForever) Int.MAX_VALUE else intervalRepeatCount

        intervalJob = scope.launch {
            for (loop in 1..totalLoops) {
                currentLoopIndex = loop
                for ((index, step) in intervalList.withIndex()) {
                    currentIntervalIndex = index
                    val strideM = (heightCm / 100) * 0.415f
                    val strideUnits = (strideM * 100).toInt()
                    val speedMps = step.speed / 3.6f
                    val cadence = if (strideM > 0) ((speedMps / strideM) * 60).toInt() else 0

                    currentSpeed = step.speed
                    updatePaceValues(step.speed)
                    startContinuousMeasurement(step.speed, cadence, strideUnits)

                    val durationMs = step.durationMinutes * 60_000L
                    var elapsed = 0L
                    while (elapsed < durationMs) {
                        if (intervalPaused) {
                            delay(1000)
                            continue
                        }
                        delay(1000)
                        totalTime++
                        totalDistance += step.speed / 3600f
                        trackMetrics(step.speed)

                        averagePace = if (totalDistance > 0f) {
                            val paceSecPerKm = (totalTime / totalDistance).toInt()
                            val paceMin = paceSecPerKm / 60
                            val paceSec = paceSecPerKm % 60
                            "%d:%02d /km".format(paceMin, paceSec)
                        } else "0:00 /km"

                        elapsed += 1000
                    }
                }
            }
            intervalRunning = false
            stopRunning()
        }
    }


    fun pauseIntervalWorkout() { intervalPaused = true }
    fun resumeIntervalWorkout() { intervalPaused = false }
    fun stopIntervalWorkout() {
        intervalPaused = false
        intervalRunning = false
        intervalJob?.cancel()
        intervalJob = null
        stopRunning()
    }

    val progress = when (goalType) {
        "Distance" -> {
            val distanceGoal = goalValue.toFloatOrNull() ?: 5f
            (totalDistance / distanceGoal).coerceIn(0f, 1f)
        }
        "Time" -> {
            val timeGoal = goalValue.toFloatOrNull()?.times(60) ?: 1800f
            (totalTime.toFloat() / timeGoal).coerceIn(0f, 1f)
        }
        else -> 0f
    }

    MaterialTheme(colorScheme = if (
        when (selectedTheme) {
            ThemeOption.LIGHT -> false
            ThemeOption.DARK -> true
            ThemeOption.SYSTEM -> isSystemInDarkTheme()
        }
    ) darkColorScheme() else lightColorScheme()) {
        Scaffold(snackbarHost = { SnackbarHost(hostState = snackbarHostState) }) {
            MainScreen(
                isConnected = isConnected,
                onConnectToggle = {
                    if (!isConnected) {
                        if (hasRequiredBluetoothPermissions()) {
                            startGattServer()
                            startAdvertising()
                            isConnected = true
                            currentSpeed = 0f
                            updateSpeedAndCadence(0f, 0, 0)
                        }
                    } else {
                        stopRunning()
                        stopAdvertising()
                        stopGattServer()
                        isConnected = false
                    }
                },
                onSpeedSelected = { speed, height ->
                    currentSpeed = speed
                    updatePaceValues(speed)
                    if (speed == 0f) {
                        stopRunning()
                    } else {
                        startRunningIfNeeded(speed, height)
                    }
                },
                heightInput = heightInput,
                onHeightChanged = { heightInput = it },
                currentSpeed = currentSpeed,
                totalDistance = totalDistance,
                totalTime = totalTime,
                averagePace = averagePace,
                currentPace = currentPace,
                onReset = {
                    totalDistance = 0f
                    totalTime = 0L
                    averagePace = "0:00 /km"
                    currentSpeed = 0f
                    currentPace = "0:00 /km"
                    speedHistory.clear()
                    paceHistory.clear()
                    stopRunning()
                },
                onIncrementSpeed = {
                    val newSpeed = (currentSpeed + 0.1f).coerceAtMost(20f)
                    val height = heightInput.toFloatOrNull() ?: 175f
                    currentSpeed = newSpeed
                    updatePaceValues(newSpeed)
                    if (newSpeed == 0f) stopRunning() else startRunningIfNeeded(newSpeed, height)
                },
                onDecrementSpeed = {
                    val newSpeed = (currentSpeed - 0.1f).coerceAtLeast(0f)
                    val height = heightInput.toFloatOrNull() ?: 175f
                    currentSpeed = newSpeed
                    updatePaceValues(newSpeed)
                    if (newSpeed == 0f) stopRunning() else startRunningIfNeeded(newSpeed, height)
                },
                progress = progress,
                isPaused = isPaused,
                onPauseResume = {
                    isPaused = !isPaused
                    if (isPaused) {
                        speedBeforePause = currentSpeed
                        currentSpeed = 0f
                        updateSpeedAndCadence(0f, 0, 0)
                    } else {
                        currentSpeed = speedBeforePause
                        updatePaceValues(currentSpeed)
                        val height = heightInput.toFloatOrNull() ?: 175f
                        startRunningIfNeeded(currentSpeed, height)
                    }
                },
                selectedTheme = selectedTheme,
                onThemeChange = { selectedTheme = it },
                goalType = goalType,
                onGoalTypeChanged = { goalType = it },
                goalValue = goalValue,
                onGoalValueChanged = { goalValue = it },
                intervalList = intervalList,
                onAddInterval = { intervalList.add(it) },
                onRemoveInterval = { intervalList.removeAt(it) },
                repeatCount = intervalRepeatCount,
                onRepeatCountChanged = { intervalRepeatCount = it },
                runForever = intervalRunForever,
                onRunForeverChanged = { intervalRunForever = it },
                intervalRunning = intervalRunning,
                intervalPaused = intervalPaused,
                onIntervalStart = {
                    val height = heightInput.toFloatOrNull() ?: 175f
                    startIntervalWorkout(height)
                },
                onIntervalPauseResume = {
                    if (intervalPaused) resumeIntervalWorkout() else pauseIntervalWorkout()
                },
                onIntervalStop = { stopIntervalWorkout() },
                speedHistory = speedHistory,
                paceHistory = paceHistory,
                currentIntervalIndex = currentIntervalIndex,
                currentLoopIndex = currentLoopIndex
            )
        }
    }
}
