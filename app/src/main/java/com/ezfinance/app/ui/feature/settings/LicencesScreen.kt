package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.R
import com.ezfinance.app.ui.common.Pressable

/**
 * One shipped third-party dependency in the licences list (Phase 6).
 * Licence identifiers were verified against each artifact's POM metadata in the
 * local Gradle cache; versions come from `android/gradle/libs.versions.toml` /
 * the Compose/Supabase BOMs. Test-only dependencies are not shipped and excluded.
 */
internal data class LicenceEntry(
    val name: String,
    val version: String,
    val spdx: String,
    val summary: String,
    /** "apache" / "mit" load the bundled full licence text; null shows summary only. */
    val fullTextKey: String? = null,
)

internal val LICENCE_ENTRIES: List<LicenceEntry> = listOf(
    LicenceEntry(
        "AndroidX Activity Compose", "1.12.2", "Apache-2.0",
        "Compose activity hosts and recreation/view-model glue.",
        fullTextKey = "apache",
    ),
    LicenceEntry(
        "AndroidX Compose BOM", "2026.11.01", "Apache-2.0",
        "Version alignment platform for the Compose artifacts below.",
        fullTextKey = "apache",
    ),
    LicenceEntry(
        "AndroidX Compose UI", "via Compose BOM", "Apache-2.0",
        "Recomposition runtime, graphics, text and tooling preview support.",
        fullTextKey = "apache",
    ),
    LicenceEntry(
        "AndroidX Core KTX", "1.13.1", "Apache-2.0",
        "Kotlin extensions for AndroidX Core (intents, resources, permissions).",
        fullTextKey = "apache",
    ),
    LicenceEntry(
        "AndroidX DataStore Preferences", "1.3.0", "Apache-2.0",
        "Typed on-device preferences storage used for settings and PIN-lock data.",
        fullTextKey = "apache",
    ),
    LicenceEntry(
        "AndroidX Glance", "1.2.0", "Apache-2.0",
        "Home-screen widget toolkit (core, app-widget and Material3 theming artifacts).",
        fullTextKey = "apache",
    ),
    LicenceEntry(
        "AndroidX Lifecycle ViewModel Compose", "2.11.1", "Apache-2.0",
        "ViewModel integration for Compose screens.",
        fullTextKey = "apache",
    ),
    LicenceEntry(
        "AndroidX Material3", "via Compose BOM", "Apache-2.0",
        "Material Design 3 components, typography, colour schemes and shapes.",
        fullTextKey = "apache",
    ),
    LicenceEntry(
        "AndroidX Material Icons Core", "via Compose BOM", "Apache-2.0",
        "Core Material icon set used across the app chrome.",
        fullTextKey = "apache",
    ),
    LicenceEntry(
        "AndroidX Navigation Compose", "2.10.2", "Apache-2.0",
        "Compose navigation host and back-stack handling.",
        fullTextKey = "apache",
    ),
    LicenceEntry(
        "Ktor Client OkHttp", "3.6.0", "Apache-2.0",
        "HTTP engine used by the Supabase client.",
        fullTextKey = "apache",
    ),
    LicenceEntry(
        "Kyant Backdrop", "2.0.1", "Apache-2.0",
        "Liquid-glass backdrop rendering (blur/lens/highlight) for dock and chrome.",
        fullTextKey = "apache",
    ),
    LicenceEntry(
        "Kyant Shapes", "1.2.0", "Apache-2.0",
        "Shape primitives (capsule/rounded forms) used by the glass surfaces.",
        fullTextKey = "apache",
    ),
    LicenceEntry(
        "Kotlinx Coroutines (transitive)", "via AndroidX lifecycle", "Apache-2.0",
        "Structured concurrency runtime pulled in by AndroidX lifecycle components.",
        fullTextKey = "apache",
    ),
    LicenceEntry(
        "Kotlinx Serialization JSON", "1.13.0", "Apache-2.0",
        "JSON encoding/decoding for Supabase rows and settings sync.",
        fullTextKey = "apache",
    ),
    LicenceEntry(
        "ML Kit Text Recognition", "16.0.1", "ML Kit Terms of Service",
        "Bundled offline Latin OCR used by receipt scanning. Distributed under Google's " +
            "ML Kit terms rather than an open-source licence; investigate the terms before redistribution.",
    ),
    LicenceEntry(
        "Supabase Auth-KT", "3.9.0", "MIT",
        "Supabase authentication client (Copyright Jan Tennert).",
        fullTextKey = "mit",
    ),
    LicenceEntry(
        "Supabase Postgrest-KT", "3.9.0", "MIT",
        "Supabase PostgREST client (Copyright Jan Tennert).",
        fullTextKey = "mit",
    ),
)

private const val MIT_FULL_TEXT = """MIT License

Copyright (c) Jan Tennert

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE."""

private fun fullTextFor(key: String?, apacheText: String): String? = when (key) {
    "apache" -> apacheText.takeIf { it.isNotBlank() }
    "mit" -> MIT_FULL_TEXT
    else -> null
}

/** Licences sub-screen (Phase 6): shipped third-party notices, expandable per entry. */
@Composable
fun LicencesSettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val apacheText = remember(context) {
        runCatching {
            context.resources.openRawResource(R.raw.apache_2_0)
                .bufferedReader().use { it.readText() }
        }.getOrDefault("")
    }
    var expanded by remember { mutableStateOf<String?>(null) }
    val entries = remember { LICENCE_ENTRIES.sortedBy { it.name.lowercase() } }
    SettingsList(modifier) {
        item {
            SettingsFootnote(
                "EZfinance is built with the open-source components below. " +
                    "Licence identifiers were verified from each artifact's published metadata.",
            )
        }
        item {
            SettingsCardGroup {
                entries.forEachIndexed { index, entry ->
                    if (index > 0) SettingsDivider()
                    val isOpen = expanded == entry.name
                    Pressable(onClick = { expanded = if (isOpen) null else entry.name }) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SettingsTextTile(profileInitials(entry.name))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${entry.name} · ${entry.version}",
                                    fontSize = 16.sp,
                                    lineHeight = 21.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    entry.spdx,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                if (isOpen) "−" else "+",
                                fontSize = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                    if (isOpen) {
                        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                            Text(
                                entry.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            fullTextFor(entry.fullTextKey, apacheText)?.let { full ->
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    full,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            SettingsFootnote(
                "Transitive dependencies are included under their own licences and covered " +
                    "by the summaries above. Test-only dependencies are not shipped in the app.",
            )
        }
    }
}
