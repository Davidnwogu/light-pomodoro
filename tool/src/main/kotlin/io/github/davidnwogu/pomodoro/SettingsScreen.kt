package io.github.davidnwogu.pomodoro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.viewModelScope
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.LightViewModel
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcon
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTheme
import com.thelightphone.sdk.ui.LightThemeController
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.LocalHapticsEnabled
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val store: SettingsStore) : LightViewModel<Unit>() {
    /** Null until loaded, so a switch never shows the wrong way round first. */
    val settings: StateFlow<PomodoroSettings?> =
        store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun toggle(option: PomodoroOption) {
        viewModelScope.launch { store.toggle(option) }
    }
}

class SettingsScreen(sealedActivity: SealedLightActivity) :
    LightScreen<Unit, SettingsViewModel>(sealedActivity) {

    private val alertsWhenOpened = IntervalAlerts.arrivals.value

    override val viewModelClass: Class<SettingsViewModel>
        get() = SettingsViewModel::class.java

    override fun createViewModel() = SettingsViewModel(SettingsStore(lightContext.dataStore))

    @Composable
    override fun Content() {
        val themeColors by LightThemeController.colors.collectAsState()
        val settings by viewModel.settings.collectAsState()

        // An interval ended: LightOS brings the tool forward, and the timer is what must show.
        LaunchedEffect(Unit) {
            IntervalAlerts.arrivals.first { it != alertsWhenOpened }
            goBack()
        }

        LightTheme(colors = themeColors) {
            WithHaptics(settings) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LightThemeTokens.colors.background),
                ) {
                    LightTopBar(
                        leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, onClick = { goBack() }),
                        center = LightTopBarCenter.Text("Settings"),
                    )
                    val loaded = settings ?: return@Column
                    PomodoroOption.entries.forEach { option ->
                        OptionRow(option.label, on = loaded[option]) { viewModel.toggle(option) }
                    }
                }
            }
        }
    }

    @Composable
    private fun OptionRow(label: String, on: Boolean, onClick: () -> Unit) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .lightClickable(role = Role.Switch, onClick = onClick)
                .padding(horizontal = 1f.gridUnitsAsDp(), vertical = 1.25f.gridUnitsAsDp()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LightText(
                text = label,
                variant = LightTextVariant.Copy,
                modifier = Modifier.weight(1f).padding(end = 1f.gridUnitsAsDp()),
            )
            LightIcon(
                icon = if (on) LightIcons.TOGGLE_STATE_ON else LightIcons.TOGGLE_STATE_OFF,
                contentDescription = if (on) "On" else "Off",
            )
        }
    }
}

/** Applies the tool's haptic feedback option on top of the LightOS one. */
@Composable
fun WithHaptics(settings: PomodoroSettings?, content: @Composable () -> Unit) {
    val wanted = settings == null || settings[PomodoroOption.HAPTIC_FEEDBACK]
    CompositionLocalProvider(
        LocalHapticsEnabled provides (LocalHapticsEnabled.current && wanted),
        content = content,
    )
}

private val PomodoroOption.label: String
    get() = when (this) {
        PomodoroOption.START_AFTER_SKIP -> "Start focus after skipping a break"
        PomodoroOption.ALERT_VIBRATION -> "Vibrate when time is up"
        PomodoroOption.ALERT_SOUND -> "Sound when time is up"
        PomodoroOption.HAPTIC_FEEDBACK -> "Haptic feedback"
    }
