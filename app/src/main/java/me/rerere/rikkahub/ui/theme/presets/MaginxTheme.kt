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
            primary = Color(0xFF135DEE),
            primaryContainer = Color(0xFFE2EAFF),
            onPrimaryContainer = Color(0xFF193785),
            secondary = Color(0xFF526294),
            secondaryContainer = Color(0xFFEDF2FF),
            onSecondaryContainer = Color(0xFF213269),
            tertiary = Color(0xFF6653CE),
            tertiaryContainer = Color(0xFFEAE6FF),
            onTertiaryContainer = Color(0xFF302670),
            background = Color(0xFFFFFFFF),
            surface = Color(0xFFFFFFFF),
            onBackground = Color(0xFF101114),
            onSurface = Color(0xFF101114),
            surfaceVariant = Color(0xFFEDF2FF),
            onSurfaceVariant = Color(0xFF5D6780),
            surfaceContainerLow = Color(0xFFF7F9FF),
            surfaceContainer = Color(0xFFF7F7F9),
            surfaceContainerHigh = Color(0xFFF0F1F4),
            surfaceContainerHighest = Color(0xFFE7EDF8),
            surfaceTint = Color(0xFF135DEE),
            outline = Color(0xFF818DA8),
            outlineVariant = Color(0xFFDFE5F3),
        ),
        standardDark = MinimalThemePreset.standardDark.copy(
            primary = Color(0xFF609BFF),
            onPrimary = Color(0xFF001836),
            primaryContainer = Color(0xFF293F7B),
            secondary = Color(0xFFB5C3EE),
            secondaryContainer = Color(0xFF1E2A47),
            onSecondaryContainer = Color(0xFFD5E3FF),
            tertiary = Color(0xFFB3A5FF),
            onTertiary = Color(0xFF231852),
            tertiaryContainer = Color(0xFF30266B),
            onTertiaryContainer = Color(0xFFE0DCFF),
            background = Color(0xFF000000),
            onBackground = Color(0xFFFFFFFF),
            surface = Color(0xFF18191C),
            onSurface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFF292A2F),
            onSurfaceVariant = Color(0xFFB8BBC3),
            surfaceContainerLow = Color(0xFF101114),
            surfaceContainer = Color(0xFF18191C),
            surfaceContainerHigh = Color(0xFF242528),
            surfaceContainerHighest = Color(0xFF303135),
            surfaceTint = Color(0xFF609BFF),
            outline = Color(0xFF7783A1),
            outlineVariant = Color(0xFF393B40),
        ),
    )
}
