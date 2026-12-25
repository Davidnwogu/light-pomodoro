package io.github.davidnwogu.pomodoro

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.viewModelScope
import com.thelightphone.sdk.InitialScreen
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.LightViewModel
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.audio.DefaultLightAudio
import com.thelightphone.sdk.audio.LightAudioUsage
import com.thelightphone.sdk.rememberPermissionRequestLauncher
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTheme
import com.thelightphone.sdk.ui.LightThemeController
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Why the end of the interval can't reach the user while the tool is closed. */
enum class AlertProblem { NOT_ALLOWED, REFUSED }

class PomodoroViewModel(
    private val timer: PomodoroTimer,
    settingsStore: SettingsStore,
    private val canNotify: () -> Boolean,
) : LightViewModel<Unit>() {

    private val _uiState = MutableStateFlow<PomodoroUiState?>(null)
    /** Null until the saved cycle is loaded. */
    val uiState: StateFlow<PomodoroUiState?> = _uiState.asStateFlow()

    private val _alertProblem = MutableStateFlow<AlertProblem?>(null)
    val alertProblem: StateFlow<AlertProblem?> = _alertProblem.asStateFlow()

    val settings: StateFlow<PomodoroSettings?> =
        settingsStore.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private var ticker: Job? = null
    private var lastActionMs = 0L

    override fun onScreenShow(screen: SimpleLightScreen<Unit>) {
        super.onScreenShow(screen)
        viewModelScope.launch { IntervalAlerts.signalIfDue() }
        startTicking()
    }

    override fun onScreenHide(screen: SimpleLightScreen<Unit>) {
        super.onScreenHide(screen)
        ticker?.cancel()
    }

    override fun onAppPause() {
        super.onAppPause()
        ticker?.cancel()
    }

    /** False if the tap was ignored: a double tap would otherwise hit the button that replaced this one. */
    fun onAction(action: PomodoroAction): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastActionMs in 0 until DOUBLE_TAP_MS) return false
        lastActionMs = now
        viewModelScope.launch {
            show(timer.perform(action))
            startTicking()
        }
        return true
    }

    private fun startTicking() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            show(timer.resume())
            while (true) {
                val cycle = timer.current()
                show(cycle)
                delay(
                    if (cycle.isRunning) TimeFormat.msUntilNextSecond(cycle.remainingMs(System.currentTimeMillis()))
                    else IDLE_REFRESH_MS
                )
            }
        }
    }

    private fun show(cycle: PomodoroCycle) {
        _uiState.value = PomodoroUiState.from(cycle, System.currentTimeMillis())
        _alertProblem.value = when {
            cycle.phase == PomodoroPhase.READY -> null
            !canNotify() -> AlertProblem.NOT_ALLOWED
            cycle.isRunning && timer.alarmRefused -> AlertProblem.REFUSED
            else -> null
        }
    }

    private companion object {
        const val DOUBLE_TAP_MS = 400L
        const val IDLE_REFRESH_MS = 15_000L
    }
}

@InitialScreen
class PomodoroScreen(sealedActivity: SealedLightActivity) :
    LightScreen<Unit, PomodoroViewModel>(sealedActivity) {

    private val settingsStore = SettingsStore(lightContext.dataStore)

    init {
        val audio = DefaultLightAudio(sealedActivity)
        val sampleRate = audio.capabilities.sampleRate
        IntervalAlerts.attach(
            AlertSignals(
                vibrator = sealedActivity.vibrator,
                voice = audio.newVoice(LightAudioUsage.Alarm, sampleRate),
                sampleRate = sampleRate,
                settings = settingsStore::current,
            )
        )
    }

    // Asked at most once per visit, so a refusal doesn't bring the prompt back on every start.
    private var askedToNotify = false

    override val viewModelClass: Class<PomodoroViewModel>
        get() = PomodoroViewModel::class.java

    override fun createViewModel() = PomodoroViewModel(
        timer = PomodoroTimer(
            store = DataStoreCycleStore(lightContext.dataStore),
            alarm = LightIntervalAlarm(lightContext.notifications),
            settings = settingsStore::current,
            now = System::currentTimeMillis,
        ),
        settingsStore = settingsStore,
        canNotify = lightContext.notifications::canPostNotifications,
    )

    @Composable
    override fun Content() {
        val themeColors by LightThemeController.colors.collectAsState()
        val uiState by viewModel.uiState.collectAsState()
        val settings by viewModel.settings.collectAsState()
        val alertProblem by viewModel.alertProblem.collectAsState()
        val notifyPermission = rememberPermissionRequestLauncher(Manifest.permission.POST_NOTIFICATIONS)

        fun act(action: PomodoroAction) {
            if (!viewModel.onAction(action)) return
            val starts = action == PomodoroAction.START_FOCUS || action == PomodoroAction.START_BREAK
            if (starts && !askedToNotify && !lightContext.notifications.canPostNotifications()) {
                askedToNotify = true
                notifyPermission?.launch()
            }
        }

        LightTheme(colors = themeColors) {
            WithHaptics(settings) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LightThemeTokens.colors.background),
                ) {
                    val state = uiState ?: return@Column
                    LightTopBar(
                        leftButton = LightBarButton.LightIcon(
                            icon = LightIcons.SETTINGS,
                            contentDescription = "Settings",
                            onClick = { navigateTo(::SettingsScreen) },
                        ),
                        center = LightTopBarCenter.Text("Pomodoro"),
                        rightButton = if (state.canReset) {
                            LightBarButton.Text(text = "RESET", onClick = { act(PomodoroAction.RESET) })
                        } else {
                            null
                        },
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 1f.gridUnitsAsDp()),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LightText(text = state.interval, variant = LightTextVariant.Subheading)
                        LightText(text = state.readout, variant = LightTextVariant.Title, monospace = true)
                        state.status?.let { Line(it) }
                        Line(state.count, lighten = true)
                        when (alertProblem) {
                            AlertProblem.NOT_ALLOWED -> Line(
                                "Alerts are off. Tap to allow notifications.",
                                modifier = Modifier.lightClickable { notifyPermission?.launch() },
                            )
                            AlertProblem.REFUSED -> Line("No alert for this one: the phone refused it.")
                            null -> Unit
                        }
                    }
                    LightBottomBar(
                        items = state.actions.map { action ->
                            LightBarButton.Text(
                                text = action.label(sharesBar = state.actions.size > 1),
                                onClick = { act(action) },
                            )
                        },
                    )
                }
            }
        }
    }

    @Composable
    private fun Line(text: String, modifier: Modifier = Modifier, lighten: Boolean = false) {
        LightText(
            text = text,
            variant = LightTextVariant.Detail,
            align = TextAlign.Center,
            lighten = lighten,
            modifier = modifier.padding(top = 1f.gridUnitsAsDp()),
        )
    }
}

// Two buttons side by side fit about 10 letters each; "START BREAK" gets cut off.
private fun PomodoroAction.label(sharesBar: Boolean): String = when (this) {
    PomodoroAction.START_FOCUS -> if (sharesBar) "NEXT FOCUS" else "START FOCUS"
    PomodoroAction.START_BREAK -> "TAKE BREAK"
    PomodoroAction.SKIP_BREAK -> "SKIP BREAK"
    PomodoroAction.STOP -> "STOP"
    PomodoroAction.DISMISS -> "DISMISS"
    PomodoroAction.RESET -> "RESET"
}
