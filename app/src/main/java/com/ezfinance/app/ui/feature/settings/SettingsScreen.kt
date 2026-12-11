package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.layout.heightIn

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import com.ezfinance.app.ui.common.EZSegmentedSelector
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.theme.DockMaterial
import com.ezfinance.app.ui.theme.parseDockMaterial
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.GlassCard
import com.ezfinance.app.ui.common.GlassPuck
import com.ezfinance.app.ui.common.GlassSurface
import com.ezfinance.app.ui.common.EZField
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.shapes.Capsule
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.ezfinance.app.ui.theme.GlassPrefs
import com.ezfinance.app.ui.theme.LocalGlassPrefs
import com.ezfinance.app.ui.theme.Palette
import com.ezfinance.app.ui.theme.PaletteTokens
import com.ezfinance.app.ui.theme.ThemeMode
import com.ezfinance.app.ui.theme.toGlassPrefs
import kotlinx.coroutines.launch

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        Switch(checked = checked, onCheckedChange = onChange)
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    LazyColumn(
        modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(12.dp),
     contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp) ) {

        item {
            GlassCard {
                Text("Appearance", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Palette.entries.forEach { palette ->
                        Column(
                            Modifier.clickable { viewModel.setPalette(palette) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val selected = state.theme.palette == palette
                            Box(
                                Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .border(
                                        if (selected) 3.dp else 1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline,
                                        CircleShape,
                                    )
                                    .padding(3.dp)
                                    .background(PaletteTokens.get(palette, false, false).accent, CircleShape)
                                    .clickable { viewModel.setPalette(palette) },
                            )
                            Text(
                                palette.name.lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                EZSegmentedSelector(
                    options = ThemeMode.entries,
                    selected = state.theme.mode,
                    onSelect = viewModel::setMode,
                    label = { mode -> mode.name.lowercase().replaceFirstChar { it.uppercase() } },
                )
                Spacer(Modifier.height(8.dp))
                ToggleRow("AMOLED (dark only)", state.theme.amoled) { viewModel.setAmoled(it) }
                ToggleRow("Reduce motion", state.theme.reduceMotion) { viewModel.setReduceMotion(it) }
                ToggleRow("Reduce transparency", state.theme.reduceTransparency) { viewModel.setReduceTransparency(it) }
            }
        }

        item {
            var draft by remember { mutableStateOf(state.theme.toGlassPrefs()) }
            var draggingGlass by remember { mutableStateOf(false) }
            androidx.compose.runtime.LaunchedEffect(state.theme) {
                if (!draggingGlass) draft = state.theme.toGlassPrefs()
            }
            GlassCard {
                Text("Glass", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                GlassPreview(draft)
                Spacer(Modifier.height(8.dp))
                Text(
                    "These controls change only the glass paint — never size or tap targets. List cards stay solid for performance. Reduce transparency above always wins.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ToggleRow("Refraction", draft.refraction) {
                    draft = draft.copy(refraction = it)
                    viewModel.setGlassRefraction(it)
                }
                GlassSliderRow(
                    label = "Blur ${draft.blurPct}%",
                    value = draft.blurPct.toFloat(),
                    valueRange = 0f..100f,
                    onDragStart = { draggingGlass = true },
                    onValueChange = { draft = draft.copy(blurPct = it.toInt()) },
                    onValueChangeFinished = {
                        draggingGlass = false
                        viewModel.setGlassBlurPct(draft.blurPct)
                    },
                )
                GlassSliderRow(
                    label = "Rim ${"%.1f".format(draft.rimDp)}dp",
                    value = draft.rimDp,
                    valueRange = 0.5f..3f,
                    onDragStart = { draggingGlass = true },
                    onValueChange = { draft = draft.copy(rimDp = it) },
                    onValueChangeFinished = {
                        draggingGlass = false
                        viewModel.setGlassRimDp(draft.rimDp)
                    },
                )
                GlassSliderRow(
                    label = "Tint darkness ${draft.tintPct}%",
                    value = draft.tintPct.toFloat(),
                    valueRange = 0f..100f,
                    onDragStart = { draggingGlass = true },
                    onValueChange = { draft = draft.copy(tintPct = it.toInt()) },
                    onValueChangeFinished = {
                        draggingGlass = false
                        viewModel.setGlassTintPct(draft.tintPct)
                    },
                )
            }
        }

        item {
            var thickDraft by remember(state.theme.munimEdgeThicknessDp) {
                androidx.compose.runtime.mutableFloatStateOf(state.theme.munimEdgeThicknessDp)
            }
            var heightDraft by remember(state.theme.munimEdgeHeightDp) {
                androidx.compose.runtime.mutableFloatStateOf(state.theme.munimEdgeHeightDp)
            }
            GlassCard {
                Text("Dock & Munim edges", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Dock material applies everywhere. Complete opaque is the default.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                EZPillRow(
                    options = DockMaterial.entries,
                    selected = parseDockMaterial(state.theme.dockMaterial),
                    onSelect = viewModel::setDockMaterial,
                    label = { it.label },
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Munim lives on the screen-edge lines at dock height. Pull inward from either line and release past halfway to open it. Thickness 2–10dp, height 40–200dp.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                ToggleRow("Left edge line", state.theme.munimEdgeLeftEnabled) { viewModel.setMunimEdgeLeftEnabled(it) }
                ToggleRow("Right edge line", state.theme.munimEdgeRightEnabled) { viewModel.setMunimEdgeRightEnabled(it) }
                Spacer(Modifier.height(4.dp))
                Text("Line thickness ${"%.1f".format(thickDraft)}dp", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                Slider(
                    value = thickDraft,
                    onValueChange = { thickDraft = it },
                    onValueChangeFinished = { viewModel.setMunimEdgeThicknessDp(thickDraft) },
                    valueRange = 2f..10f,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Line height ${heightDraft.toInt()}dp", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                Slider(
                    value = heightDraft,
                    onValueChange = { heightDraft = it },
                    onValueChangeFinished = { viewModel.setMunimEdgeHeightDp(heightDraft) },
                    valueRange = 40f..200f,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item {
            GlassCard {
                Text("Notifications", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                ToggleRow("Expenses", state.notifications.expenses) { viewModel.setNotification("expenses", it) }
                ToggleRow("Settlements", state.notifications.settlements) { viewModel.setNotification("settlements", it) }
                ToggleRow("Comments", state.notifications.comments) { viewModel.setNotification("comments", it) }
                ToggleRow("Members", state.notifications.members) { viewModel.setNotification("members", it) }
                ToggleRow("Other", state.notifications.other) { viewModel.setNotification("other", it) }
            }
        }

        item {
            AutoCaptureSection()
        }

        item {
            GlassCard {
                Text("Security", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                EZField("Current password", state.currentPassword, viewModel::onCurrentPasswordChange, password = true)
                EZField("New password", state.newPassword, viewModel::onNewPasswordChange, password = true)
                EZField("Confirm password", state.confirmPassword, viewModel::onConfirmPasswordChange, password = true)
                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                }
                state.message?.let {
                    Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                }
                EZButton("Change password", viewModel::changePassword, enabled = !state.isSaving)
            }
        }

        item {
            com.ezfinance.app.ui.feature.munim.MunimSettingsSection()
        }

        item {
            EZButton("Sign out", onClick = viewModel::signOut)
        }
    }
}

/** AutoCapture sources (plan §3.1): each toggle is independent, parsing stays on-device. */
@Composable
private fun AutoCaptureSection() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context) { com.ezfinance.app.data.capture.CapturePrefs(context) }
    val state by prefs.preferences.collectAsState(
        com.ezfinance.app.data.capture.CapturePreferences(),
    )
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var permissionNote by remember { mutableStateOf<String?>(null) }
    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        permissionNote = if (result.values.any { it }) {
            "SMS permission granted. Turn on the toggles below, then scan from Inbox."
        } else {
            "SMS permission denied — notification capture still works on its own."
        }
    }
    GlassCard {
        Text("AutoCapture (Inbox)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Text(
            "Detected payments from SMS and bank/UPI notifications appear in Inbox for your review — nothing is posted automatically. Parsing happens only on this device, and message text is deleted once you add or dismiss an item.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        ToggleRow("SMS inbox scan", state.smsBackfillEnabled) {
            scope.launch { prefs.setSmsBackfillEnabled(it) }
        }
        ToggleRow("Live SMS detection", state.liveSmsEnabled) {
            scope.launch { prefs.setLiveSmsEnabled(it) }
        }
        ToggleRow("App notification detection", state.notificationListenerEnabled) {
            scope.launch { prefs.setNotificationListenerEnabled(it) }
        }
        Spacer(Modifier.height(4.dp))
        EZButton(
            "Grant SMS permission",
            onClick = {
                permissionLauncher.launch(
                    arrayOf(
                        android.Manifest.permission.READ_SMS,
                        android.Manifest.permission.RECEIVE_SMS,
                    ),
                )
            },
        )
        Spacer(Modifier.height(8.dp))
        EZButton(
            "Allow notification access",
            onClick = {
                context.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                )
            },
        )
        permissionNote?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Live miniature dock repainting with the draft glass prefs as sliders move. */
@Composable
private fun GlassPreview(prefs: GlassPrefs) {
    val backdrop = rememberLayerBackdrop()
    val colors = com.ezfinance.app.ui.theme.LocalAppColors.current
    CompositionLocalProvider(LocalGlassPrefs provides prefs) {
        Box(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.background)
                    .background(
                        Brush.verticalGradient(
                            listOf(colors.accentSoft.copy(alpha = 0.45f), Color.Transparent),
                        ),
                    )
                    .layerBackdrop(backdrop),
            )
            Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                GlassSurface(backdrop = backdrop, shape = Capsule()) {
                    Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(84.dp).height(48.dp)) {
                            GlassPuck(backdrop = backdrop, modifier = Modifier.fillMaxSize()) {
                                Text(
                                    "Home",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Finance",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Ledger",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Preview — dock puck + glass bar",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GlassSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onDragStart: () -> Unit,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    Slider(
        value = value,
        onValueChange = { onDragStart(); onValueChange(it) },
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        modifier = Modifier.fillMaxWidth(),
    )
}

