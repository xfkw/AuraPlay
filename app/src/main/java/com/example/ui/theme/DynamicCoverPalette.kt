package com.example.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import com.example.R
import com.example.data.local.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import kotlin.math.cos
import kotlin.math.sin

data class CoverPaletteColors(
    val deepBase: Color = Color(0xFF0A0B12),
    val orbPrimary: Color = Color(0xFF881337),
    val orbSecondary: Color = Color(0xFF0C4A6E),
    val accentGlow: Color = Color(0xFFFA2D48)
)

@Composable
fun rememberDynamicCoverPalette(
    thumbnailPath: String?,
    mediaType: MediaType
): CoverPaletteColors {
    val context = LocalContext.current
    var target by remember { mutableStateOf(CoverPaletteColors()) }

    LaunchedEffect(thumbnailPath, mediaType) {
        val extracted = withContext(Dispatchers.IO) {
            val bitmap = loadSmallBitmap(context, thumbnailPath, mediaType)
            if (bitmap != null) {
                val palette = Palette.from(bitmap).maximumColorCount(16).generate()
                bitmap.recycle()
                buildCoverPalette(palette)
            } else {
                CoverPaletteColors()
            }
        }
        target = extracted
    }

    val spec = tween<Color>(durationMillis = 750)
    val deepBase by animateColorAsState(target.deepBase, animationSpec = spec, label = "cover_deep")
    val orbPrimary by animateColorAsState(target.orbPrimary, animationSpec = spec, label = "cover_orb1")
    val orbSecondary by animateColorAsState(target.orbSecondary, animationSpec = spec, label = "cover_orb2")
    val accentGlow by animateColorAsState(target.accentGlow, animationSpec = spec, label = "cover_glow")

    return CoverPaletteColors(
        deepBase = deepBase,
        orbPrimary = orbPrimary,
        orbSecondary = orbSecondary,
        accentGlow = accentGlow
    )
}

private fun loadSmallBitmap(
    context: android.content.Context,
    thumbnailPath: String?,
    mediaType: MediaType
): Bitmap? {
    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
    if (!thumbnailPath.isNullOrBlank()) {
        if (thumbnailPath.startsWith("http://") || thumbnailPath.startsWith("https://")) {
            val remote = runCatching {
                URL(thumbnailPath).openStream().use { BitmapFactory.decodeStream(it, null, opts) }
            }.getOrNull()
            if (remote != null) return remote
        } else {
            val file = File(thumbnailPath)
            if (file.exists()) {
                val local = runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
                if (local != null) return local
            }
        }
    }
    val fallbackRes = if (mediaType == MediaType.VIDEO) {
        R.drawable.img_cinema_hero_1797644463962
    } else {
        R.drawable.img_default_album_art_1797644463625
    }
    return runCatching {
        BitmapFactory.decodeResource(context.resources, fallbackRes, opts)
    }.getOrNull()
}

private fun buildCoverPalette(palette: Palette): CoverPaletteColors {
    val vibrant = palette.vibrantSwatch?.rgb
        ?: palette.lightVibrantSwatch?.rgb
        ?: palette.dominantSwatch?.rgb
        ?: AppleCrimson.toArgb()

    val darkVibrant = palette.darkVibrantSwatch?.rgb
        ?: palette.darkMutedSwatch?.rgb
        ?: ColorUtils.blendARGB(vibrant, android.graphics.Color.BLACK, 0.65f)

    val secondary = palette.mutedSwatch?.rgb
        ?: palette.lightMutedSwatch?.rgb
        ?: palette.dominantSwatch?.rgb
        ?: LuminousCyan.toArgb()

    val deepBase = Color(ColorUtils.blendARGB(darkVibrant, android.graphics.Color.BLACK, 0.72f))
    val orb1 = Color(ColorUtils.blendARGB(vibrant, android.graphics.Color.BLACK, 0.28f))
    val orb2 = Color(ColorUtils.blendARGB(secondary, android.graphics.Color.BLACK, 0.32f))
    val glow = ensureReadableGlow(Color(vibrant))

    return CoverPaletteColors(
        deepBase = deepBase,
        orbPrimary = orb1,
        orbSecondary = orb2,
        accentGlow = glow
    )
}

private fun ensureReadableGlow(color: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[1] = hsl[1].coerceIn(0.45f, 0.92f)
    hsl[2] = hsl[2].coerceIn(0.54f, 0.72f)
    return Color(ColorUtils.HSLToColor(hsl))
}

/**
 * Apple Music-inspired living liquid-mesh gradient background that slowly drifts
 * and smoothly morphs its ambient colors based on the active album artwork.
 */
@Composable
fun ImmersiveCoverMeshBackground(
    palette: CoverPaletteColors,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "apple_mesh_drift")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isPlaying) 14_000 else 28_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mesh_angle"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRect(color = palette.deepBase)

        val orb1Center = Offset(
            x = w * (0.28f + 0.16f * cos(drift)),
            y = h * (0.24f + 0.12f * sin(drift))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.orbPrimary.copy(alpha = 0.72f), Color.Transparent),
                center = orb1Center,
                radius = maxOf(w, h) * 0.72f
            ),
            radius = maxOf(w, h) * 0.72f,
            center = orb1Center
        )

        val orb2Center = Offset(
            x = w * (0.76f + 0.14f * sin(drift * 0.8f)),
            y = h * (0.68f + 0.14f * cos(drift * 0.8f))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.orbSecondary.copy(alpha = 0.65f), Color.Transparent),
                center = orb2Center,
                radius = maxOf(w, h) * 0.76f
            ),
            radius = maxOf(w, h) * 0.76f,
            center = orb2Center
        )

        val orb3Center = Offset(
            x = w * (0.50f + 0.12f * cos(drift * 1.2f + 1.2f)),
            y = h * (0.45f + 0.10f * sin(drift * 1.2f + 1.2f))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.accentGlow.copy(alpha = 0.22f), Color.Transparent),
                center = orb3Center,
                radius = maxOf(w, h) * 0.55f
            ),
            radius = maxOf(w, h) * 0.55f,
            center = orb3Center
        )

        // Subtle dark vignette for crisp Apple-style lyric and label contrast
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.24f),
                    Color.Black.copy(alpha = 0.18f),
                    Color.Black.copy(alpha = 0.58f)
                )
            )
        )
    }
}
