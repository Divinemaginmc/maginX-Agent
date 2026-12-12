package me.rerere.rikkahub.ui.theme.presets

import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.theme.PresetTheme

/** Share the neutral theme's status colors, with the same ink and cobalt as the web client. */
val MaginxThemePreset by lazy {
    PresetTheme(
        id = "maginx",
        name = { Text(stringResource(R.string.app_name)) },
        standardLight = MinimalThemePreset.standardLight.copy(
            primary = Color(0xFF345FF5),
            primaryContainer = Color(0xFFE2EAFF),
            onPrimaryContainer = Color(0xFF193785),
            secondary = Color(0xFF526294),
            secondaryContainer = Color(0xFFEDF2FF),
            onSecondaryContainer = Color(0xFF213269),
            tertiary = Color(0xFF6653CE),
            tertiaryContainer = Color(0xFFEAE6FF),
            onTertiaryContainer = Color(0xFF302670),
            background = Color(0xFFFCFDFF),
            onBackground = Color(0xFF151928),
            onSurface = Color(0xFF151928),
            surfaceVariant = Color(0xFFEDF2FF),
            onSurfaceVariant = Color(0xFF5D6780),
            surfaceContainerLow = Color(0xFFF7F9FF),
            surfaceContainer = Color(0xFFF3F6FC),
            surfaceContainerHigh = Color(0xFFEDF2FB),
            surfaceContainerHighest = Color(0xFFE7EDF8),
            surfaceTint = Color(0xFF345FF5),
            outline = Color(0xFF818DA8),
            outlineVariant = Color(0xFFDFE5F3),
        ),
        standardDark = MinimalThemePreset.standardDark.copy(
            primary = Color(0xFF92AEFF),
            onPrimary = Color(0xFF142659),
            primaryContainer = Color(0xFF293F7B),
            secondary = Color(0xFFB5C3EE),
            secondaryContainer = Color(0xFF1E2A47),
            onSecondaryContainer = Color(0xFFD5E3FF),
            tertiary = Color(0xFFB3A5FF),
            onTertiary = Color(0xFF231852),
            tertiaryContainer = Color(0xFF30266B),
            onTertiaryContainer = Color(0xFFE0DCFF),
            background = Color(0xFF0E111B),
            onBackground = Color(0xFFF1F4FF),
            surface = Color(0xFF191F30),
            onSurface = Color(0xFFF1F4FF),
            surfaceVariant = Color(0xFF243152),
            onSurfaceVariant = Color(0xFFA5AFC6),
            surfaceContainerLow = Color(0xFF141927),
            surfaceContainer = Color(0xFF191F30),
            surfaceContainerHigh = Color(0xFF20283D),
            surfaceContainerHighest = Color(0xFF28324B),
            surfaceTint = Color(0xFF92AEFF),
            outline = Color(0xFF7783A1),
            outlineVariant = Color(0xFF303852),
        ),
    )
}
