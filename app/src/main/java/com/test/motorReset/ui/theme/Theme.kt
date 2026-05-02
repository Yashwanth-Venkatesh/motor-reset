package com.test.motorReset.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalDarkTheme = compositionLocalOf { false }

// ── Light ─────────────────────────────────────────────────────────────────────
// Primary: vivid blue  |  Secondary: emerald (used by DoneBanner)
// Background: near-white with a faint blue tint
private val LightColorScheme = lightColorScheme(
    primary              = Color(0xFF1D4ED8), // blue-700
    onPrimary            = Color.White,
    primaryContainer     = Color(0xFFDBEAFE), // blue-100
    onPrimaryContainer   = Color(0xFF1E3A8A), // blue-900
    secondary            = Color(0xFF059669), // emerald-600
    onSecondary          = Color.White,
    secondaryContainer   = Color(0xFFD1FAE5), // emerald-100
    onSecondaryContainer = Color(0xFF064E3B), // emerald-900
    background           = Color(0xFFF8FAFF),
    onBackground         = Color(0xFF1E293B), // slate-800
    surface              = Color(0xFFFFFFFF),
    onSurface            = Color(0xFF1E293B),
    surfaceVariant       = Color(0xFFEFF2F9), // slate-100 tinted
    onSurfaceVariant     = Color(0xFF475569), // slate-600
    outline              = Color(0xFF94A3B8), // slate-400
    error                = Color(0xFFDC2626), // red-600
    onError              = Color.White,
    errorContainer       = Color(0xFFFEE2E2), // red-100
    onErrorContainer     = Color(0xFF7F1D1D), // red-900
)

// ── Dark ──────────────────────────────────────────────────────────────────────
// Primary: sky-blue-300 — MUST be light so it's visible against dark surfaces.
// The AppBar and buttons use this directly; dark text (onPrimary) sits on top.
// Background: slate-900 deep navy (not pure black — softer on eyes).
private val DarkColorScheme = darkColorScheme(
    primary              = Color(0xFF93C5FD), // blue-300
    onPrimary            = Color(0xFF1E3A8A), // blue-900 — dark text on light bg
    primaryContainer     = Color(0xFF1E40AF), // blue-800
    onPrimaryContainer   = Color(0xFFBFDBFE), // blue-200
    secondary            = Color(0xFF6EE7B7), // emerald-300
    onSecondary          = Color(0xFF064E3B), // emerald-900
    secondaryContainer   = Color(0xFF065F46), // emerald-900 deep
    onSecondaryContainer = Color(0xFF6EE7B7), // emerald-300
    background           = Color(0xFF0F172A), // slate-900
    onBackground         = Color(0xFFE2E8F0), // slate-200
    surface              = Color(0xFF1E293B), // slate-800
    onSurface            = Color(0xFFE2E8F0),
    surfaceVariant       = Color(0xFF334155), // slate-700
    onSurfaceVariant     = Color(0xFFCBD5E1), // slate-300
    outline              = Color(0xFF64748B), // slate-500
    error                = Color(0xFFF87171), // red-400
    onError              = Color(0xFF7F1D1D),
    errorContainer       = Color(0xFF7F1D1D), // red-900
    onErrorContainer     = Color(0xFFFECACA), // red-200
)

@Composable
fun MotorResetAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            content = content
        )
    }
}
