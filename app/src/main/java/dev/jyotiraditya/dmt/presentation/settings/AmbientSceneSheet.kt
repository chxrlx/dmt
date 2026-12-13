package dev.jyotiraditya.dmt.presentation.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.DmtSheet
import dev.jyotiraditya.dmt.ui.components.SheetHeader
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.LocalAccent
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.ui.theme.Night
import dev.jyotiraditya.dmt.ui.theme.NightInk
import dev.jyotiraditya.dmt.ui.theme.Surface2
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled

@get:StringRes
internal val AmbientScene.title: Int
    get() =
        when (this) {
            AmbientScene.NONE -> R.string.ambient_scene_none
            AmbientScene.AUTO -> R.string.ambient_scene_auto
            AmbientScene.STORM -> R.string.ambient_scene_storm
            AmbientScene.NEBULA -> R.string.ambient_scene_nebula
            AmbientScene.AURORA -> R.string.ambient_scene_aurora
            AmbientScene.WINDOW_RAIN -> R.string.ambient_scene_window_rain
            AmbientScene.RAINY_CHILL -> R.string.ambient_scene_rainy_chill
            AmbientScene.SUNLIT -> R.string.ambient_scene_sunlit
            AmbientScene.EMBERS -> R.string.ambient_scene_embers
            AmbientScene.SNOWFALL -> R.string.ambient_scene_snowfall
        }

@get:StringRes
private val AmbientScene.hint: Int
    get() =
        when (this) {
            AmbientScene.NONE -> R.string.ambient_scene_none_hint
            AmbientScene.AUTO -> R.string.ambient_scene_auto_hint
            AmbientScene.STORM -> R.string.ambient_scene_storm_hint
            AmbientScene.NEBULA -> R.string.ambient_scene_nebula_hint
            AmbientScene.AURORA -> R.string.ambient_scene_aurora_hint
            AmbientScene.WINDOW_RAIN -> R.string.ambient_scene_window_rain_hint
            AmbientScene.RAINY_CHILL -> R.string.ambient_scene_rainy_chill_hint
            AmbientScene.SUNLIT -> R.string.ambient_scene_sunlit_hint
            AmbientScene.EMBERS -> R.string.ambient_scene_embers_hint
            AmbientScene.SNOWFALL -> R.string.ambient_scene_snowfall_hint
        }

/** Sheet with live-styled previews for picking an ambient environment layered on the player. */
@Composable
internal fun AmbientSceneSheet(
    current: AmbientScene,
    tintWithCover: Boolean,
    onToggleTint: () -> Unit,
    onPick: (AmbientScene) -> Unit,
    onDismiss: () -> Unit,
) {
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    DmtSheet(onDismiss = onDismiss) {
        SheetHeader(title = stringResource(R.string.settings_ambient_scene))
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            ToggleRow(
                label = stringResource(R.string.ambient_scene_tint),
                hint = stringResource(R.string.ambient_scene_tint_hint),
                checked = tintWithCover,
                onToggle = onToggleTint,
            )
            AmbientScene.entries.forEach { scene ->
                AmbientSceneRow(
                    scene = scene,
                    chosen = scene == current,
                    onClick = {
                        DmtHaptics.detent(view, haptics)
                        onPick(scene)
                    },
                )
            }
        }
    }
}

@Composable
private fun AmbientSceneRow(
    scene: AmbientScene,
    chosen: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(scene.title)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.fillMaxWidth()
                .pressable(onClick = onClick, sink = 0.99f, label = label)
                .padding(horizontal = Margin, vertical = 12.dp),
    ) {
        AmbientSceneSwatch(scene = scene, modifier = Modifier.size(width = 52.dp, height = 38.dp))
        Column(modifier = Modifier.weight(1f).padding(start = 16.dp, end = 12.dp)) {
            Text(text = label, style = MaterialTheme.typography.titleMedium, color = Ink)
            Text(
                text = stringResource(scene.hint),
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
            )
        }
        if (chosen) {
            DmtIcon(icon = DmtIcons.Check, tint = Ink, size = 22.dp)
        }
    }
}

@Composable
private fun AmbientSceneSwatch(scene: AmbientScene, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current.highlight
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (scene) {
            AmbientScene.NONE -> {
                drawRect(color = Surface2)
                drawLine(
                    color = Muted.copy(alpha = 0.45f),
                    start = Offset(w * 0.28f, h * 0.68f),
                    end = Offset(w * 0.72f, h * 0.32f),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            AmbientScene.AUTO -> {
                drawRect(color = Color(0xFF0A0D16))
                drawRect(
                    brush =
                        Brush.sweepGradient(
                            0.0f to accent.copy(alpha = 0.55f),
                            0.33f to Color(0xFF28F0A4).copy(alpha = 0.48f),
                            0.66f to Color(0xFFF2A452).copy(alpha = 0.48f),
                            1.0f to accent.copy(alpha = 0.55f),
                            center = Offset(w * 0.5f, h * 0.5f),
                        ),
                    alpha = 0.55f,
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = 5.dp.toPx(),
                    center = Offset(w * 0.5f, h * 0.5f),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                drawCircle(
                    color = accent,
                    radius = 2.dp.toPx(),
                    center = Offset(w * 0.5f, h * 0.5f),
                )
            }

            AmbientScene.STORM -> {
                drawRect(color = Color(0xFF0A0D14))
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF3E5A80).copy(alpha = 0.55f), Color.Transparent),
                            center = Offset(w * 0.48f, h * 0.18f),
                            radius = w * 0.58f,
                        ),
                )
                val rainColor = Color(0xFFCDE2FF).copy(alpha = 0.55f)
                for (rx in listOf(0.22f, 0.36f, 0.68f, 0.80f)) {
                    drawLine(
                        color = rainColor,
                        start = Offset(w * rx, h * 0.18f),
                        end = Offset(w * (rx - 0.08f), h * 0.82f),
                        strokeWidth = 1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                val boltPath =
                    Path().apply {
                        moveTo(w * 0.56f, h * 0.14f)
                        lineTo(w * 0.46f, h * 0.46f)
                        lineTo(w * 0.54f, h * 0.48f)
                        lineTo(w * 0.45f, h * 0.78f)
                    }
                drawPath(
                    path = boltPath,
                    color = Color(0xFF7CC6FF).copy(alpha = 0.55f),
                    style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawPath(
                    path = boltPath,
                    color = Color.White,
                    style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawCircle(
                    color = Color(0xFFFFC15E),
                    radius = 1.5.dp.toPx(),
                    center = Offset(w * 0.51f, h * 0.76f),
                )
                drawCircle(
                    color = Color(0xFFFFC15E),
                    radius = 1.2.dp.toPx(),
                    center = Offset(w * 0.39f, h * 0.80f),
                )
            }

            AmbientScene.NEBULA -> {
                drawRect(color = Night)
                drawRect(
                    brush =
                        Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.65f), Color.Transparent),
                            center = Offset(w * 0.34f, h * 0.44f),
                            radius = w * 0.54f,
                        ),
                )
                drawRect(
                    brush =
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF7C3AED).copy(alpha = 0.60f), Color.Transparent),
                            center = Offset(w * 0.70f, h * 0.62f),
                            radius = w * 0.50f,
                        ),
                )
                drawCircle(color = NightInk, radius = 1.2.dp.toPx(), center = Offset(w * 0.25f, h * 0.28f))
                drawCircle(color = NightInk, radius = 1.4.dp.toPx(), center = Offset(w * 0.62f, h * 0.30f))
                drawCircle(color = NightInk.copy(alpha = 0.8f), radius = 1.dp.toPx(), center = Offset(w * 0.78f, h * 0.72f))
                drawCircle(color = NightInk.copy(alpha = 0.75f), radius = 0.9.dp.toPx(), center = Offset(w * 0.38f, h * 0.76f))
            }

            AmbientScene.AURORA -> {
                drawRect(color = Color(0xFF060E14))
                drawRect(
                    brush =
                        Brush.verticalGradient(
                            0f to Color(0xFF9050EB).copy(alpha = 0.55f),
                            0.55f to Color(0xFF24C2EB).copy(alpha = 0.52f),
                            1f to Color(0xFF28F0A4).copy(alpha = 0.65f),
                        ),
                    alpha = 0.72f,
                )
                drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 1.dp.toPx(), center = Offset(w * 0.24f, h * 0.22f))
                drawCircle(color = Color.White.copy(alpha = 0.75f), radius = 1.1.dp.toPx(), center = Offset(w * 0.74f, h * 0.28f))
            }

            AmbientScene.WINDOW_RAIN -> {
                drawRect(color = Color(0xFF090C13))
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            colors = listOf(Color(0xFFF2A452).copy(alpha = 0.50f), Color.Transparent),
                            center = Offset(w * 0.30f, h * 0.36f),
                            radius = w * 0.26f,
                        ),
                )
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.50f), Color.Transparent),
                            center = Offset(w * 0.72f, h * 0.64f),
                            radius = w * 0.26f,
                        ),
                )
                drawLine(
                    color = Color(0xFFCAE0FF).copy(alpha = 0.45f),
                    start = Offset(w * 0.54f, h * 0.16f),
                    end = Offset(w * 0.54f, h * 0.64f),
                    strokeWidth = 1.1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 2.dp.toPx(), center = Offset(w * 0.54f, h * 0.66f))
                drawCircle(color = Color.White.copy(alpha = 0.7f), radius = 1.2.dp.toPx(), center = Offset(w * 0.28f, h * 0.68f))
            }

            AmbientScene.RAINY_CHILL -> {
                drawRect(color = Color(0xFF0C1018))
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            colors = listOf(Color(0xFFDCA060).copy(alpha = 0.45f), Color.Transparent),
                            center = Offset(w * 0.28f, h * 0.34f),
                            radius = w * 0.28f,
                        ),
                )
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.42f), Color.Transparent),
                            center = Offset(w * 0.74f, h * 0.62f),
                            radius = w * 0.26f,
                        ),
                )
                val mist = Color(0xFFD6E6FA).copy(alpha = 0.50f)
                for (rx in listOf(0.24f, 0.46f, 0.66f, 0.82f)) {
                    drawLine(
                        color = mist,
                        start = Offset(w * rx, h * 0.20f),
                        end = Offset(w * (rx - 0.04f), h * 0.76f),
                        strokeWidth = 0.9.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(color = Color.White.copy(alpha = 0.8f), radius = 1.6.dp.toPx(), center = Offset(w * 0.55f, h * 0.56f))
            }

            AmbientScene.SUNLIT -> {
                drawRect(color = Color(0xFF18110B))
                drawRect(
                    brush =
                        Brush.radialGradient(
                            colors = listOf(Color(0xFFFFD898).copy(alpha = 0.72f), accent.copy(alpha = 0.25f), Color.Transparent),
                            center = Offset(w * 0.86f, h * 0.14f),
                            radius = w * 0.85f,
                        ),
                )
                for (i in 0..2) {
                    val sx = w * (0.86f - i * 0.10f)
                    drawLine(
                        color = Color(0xFFFFE5B4).copy(alpha = 0.26f),
                        start = Offset(sx, 0f),
                        end = Offset(sx - w * 0.48f, h),
                        strokeWidth = 3.5.dp.toPx(),
                    )
                }
                drawCircle(color = Color(0xFFFFF8E8), radius = 1.3.dp.toPx(), center = Offset(w * 0.42f, h * 0.55f))
                drawCircle(color = Color(0xFFFFE5B4), radius = 1.dp.toPx(), center = Offset(w * 0.64f, h * 0.38f))
            }

            AmbientScene.EMBERS -> {
                drawRect(color = Color(0xFF100A08))
                drawRect(
                    brush =
                        Brush.radialGradient(
                            colors = listOf(Color(0xFFE8641C).copy(alpha = 0.65f), Color.Transparent),
                            center = Offset(w * 0.5f, h * 1.05f),
                            radius = w * 0.68f,
                        ),
                )
                drawCircle(color = Color(0xFFFFF5D6), radius = 1.5.dp.toPx(), center = Offset(w * 0.44f, h * 0.52f))
                drawCircle(color = Color(0xFFFFB347), radius = 1.3.dp.toPx(), center = Offset(w * 0.62f, h * 0.36f))
                drawCircle(color = Color(0xFFFF5722), radius = 1.2.dp.toPx(), center = Offset(w * 0.30f, h * 0.68f))
                drawCircle(color = Color(0xFFFFB347), radius = 1.0.dp.toPx(), center = Offset(w * 0.72f, h * 0.64f))
            }

            AmbientScene.SNOWFALL -> {
                drawRect(color = Color(0xFF0B111C))
                drawRect(
                    brush =
                        Brush.radialGradient(
                            colors = listOf(Color(0xFFBBD6FF).copy(alpha = 0.38f), Color.Transparent),
                            center = Offset(w * 0.78f, h * 0.20f),
                            radius = w * 0.60f,
                        ),
                )
                drawCircle(color = Color.White, radius = 1.6.dp.toPx(), center = Offset(w * 0.30f, h * 0.34f))
                drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 1.3.dp.toPx(), center = Offset(w * 0.58f, h * 0.24f))
                drawCircle(color = Color.White.copy(alpha = 0.9f), radius = 1.7.dp.toPx(), center = Offset(w * 0.72f, h * 0.62f))
                drawCircle(color = Color.White.copy(alpha = 0.7f), radius = 1.1.dp.toPx(), center = Offset(w * 0.44f, h * 0.72f))
            }
        }
    }
}
