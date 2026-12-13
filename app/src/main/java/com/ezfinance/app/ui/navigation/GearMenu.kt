package com.ezfinance.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.ui.common.EZSegmentedSelector
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.GlassSurface
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.feature.settings.SettingsIconTile
import com.ezfinance.app.ui.theme.DockMaterial
import com.ezfinance.app.ui.theme.Palette
import com.ezfinance.app.ui.theme.PaletteTokens
import com.ezfinance.app.ui.theme.ThemeMode
import com.ezfinance.app.ui.theme.ThemePreferences
import com.kyant.backdrop.Backdrop

/**
 * Long-press gear popup (Settings redesign): liquid-glass quick settings anchored
 * to the header gear. Theme/mode, privacy, Munim, dock material and sign-out.
 * The host animates it in from the gear corner (origin top-end); toggles and
 * swatches apply live and keep the menu open, navigation rows dismiss first.
 */
@Composable
fun GearMenu(
    backdrop: Backdrop,
    theme: ThemePreferences,
    systemDark: Boolean,
    onPalette: (Palette) -> Unit,
    onMode: (ThemeMode) -> Unit,
    onAmoled: (Boolean) -> Unit,
    onDockMaterial: (DockMaterial) -> Unit,
    onOpenPrivacy: () -> Unit,
    onToggleMunim: (Boolean) -> Unit,
    onOpenMunimSettings: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sound = rememberFeedbackSound()
    val effectiveDark = when (theme.mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }
    GlassSurface(
        backdrop = backdrop,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.width(304.dp),
        glassPrefsOverride = com.ezfinance.app.ui.theme.StandardGlassPrefs,
    ) {
        Column(
            Modifier
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Quick settings",
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Close quick settings", modifier = Modifier.size(18.dp))
                }
            }

            MenuLabel("Theme")
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                Palette.entries.forEach { palette ->
                    val selected = theme.palette == palette
                    val label = palette.name.lowercase().replaceFirstChar { it.uppercase() }
                    Pressable(
                        onClick = { onPalette(palette) },
                        modifier = Modifier.semantics { contentDescription = "$label theme" },
                    ) {
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape,
                                )
                                .padding(3.dp)
                                .background(PaletteTokens.get(palette, false, false).accent, CircleShape),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            EZSegmentedSelector(
                options = ThemeMode.entries,
                selected = theme.mode,
                onSelect = onMode,
                label = { mode -> mode.name.lowercase().replaceFirstChar { it.uppercase() } },
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "AMOLED",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (effectiveDark) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        if (effectiveDark) "Pure black in dark themes." else "Dark only — try Dark or System-dark.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = theme.amoled,
                    onCheckedChange = { value -> onAmoled(value); sound(FeedbackSound.Tick) },
                    enabled = effectiveDark,
                )
            }

            MenuDivider()
            Pressable(onClick = onOpenPrivacy) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsIconTile(Icons.Filled.Lock, "Privacy & Lock")
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Privacy & Lock", fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        Text("PIN · fingerprint · timeout", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SettingsIconTile(Icons.Filled.Star, "Munim AI")
                Spacer(Modifier.width(12.dp))
                Pressable(onClick = onOpenMunimSettings, modifier = Modifier.weight(1f)) {
                    Column {
                        Text("Munim AI", fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            if (theme.munimEnabled) "On — tap to open its settings" else "Off — tap to set up your AI key",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = theme.munimEnabled,
                    onCheckedChange = { value -> onToggleMunim(value); sound(FeedbackSound.Tick) },
                )
            }

            MenuLabel("Dock material")
            DockMaterial.entries.forEach { material ->
                val selected = material.name == theme.dockMaterial
                Pressable(onClick = { onDockMaterial(material) }) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(18.dp).clip(CircleShape)
                                .border(1.5.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                                .padding(3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Box(
                                    Modifier.size(8.dp).clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            material.label,
                            fontSize = 15.sp,
                            lineHeight = 19.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            MenuDivider()
            Pressable(onClick = onSignOut) {
                Text(
                    "Sign out",
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "Long-press the gear any time for this menu. Tap opens full Settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MenuLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
    )
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        modifier = Modifier.padding(vertical = 10.dp),
    )
}
