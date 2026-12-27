package io.github.bakil309275.alaisai.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bakil309275.alaisai.R
import io.github.bakil309275.alaisai.core.design.theme.AlaisaiSplashBackground
import io.github.bakil309275.alaisai.core.design.theme.TajawalFontFamily
import kotlinx.coroutines.delay
import io.github.bakil309275.alaisai.core.design.util.tr

/**
 * Exact reconstruction of `#splash` from `/reference/Alaisai_OS_Pro_v2.33.2/index.html`:
 * - Solid `#0B1124` background
 * - Original `icon-192.png` rendered at `96dp x 96dp` with `22dp` corner radius
 * - Title `"العيسائي برو"` in Tajawal Bold (`22sp`, white), `14dp` gap
 * - `splash-pop` (`700ms`, scale `0.8 -> 1.0`, alpha `0 -> 1`)
 * - `splash-out` (`500ms` fade out after `1200ms` delay)
 * - Respects system reduced motion (`ANIMATOR_DURATION_SCALE == 0f`)
 */
@Composable
fun AlaisaiSplashOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    staticFrameForTest: Boolean = false,
) {
    val context = LocalContext.current
    val reducedMotion = remember(context, staticFrameForTest) {
        if (staticFrameForTest) {
            true
        } else {
            runCatching {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                ) == 0f
            }.getOrDefault(false)
        }
    }

    val logoScale = remember { Animatable(if (reducedMotion) 1f else 0.8f) }
    val logoAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val overlayAlpha = remember { Animatable(1f) }

    LaunchedEffect(reducedMotion, staticFrameForTest) {
        if (staticFrameForTest) return@LaunchedEffect
        if (reducedMotion) {
            delay(600L)
            overlayAlpha.animateTo(0f, animationSpec = tween(durationMillis = 10))
        } else {
            logoAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            )
            // Keep logo visible until t = 1200ms matching `animation: splash-out .5s ease 1.2s forwards`
            delay(500L)
            overlayAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
            )
        }
        onFinished()
    }

    LaunchedEffect(reducedMotion) {
        if (!reducedMotion) {
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(AlaisaiSplashBackground),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.alaisai_splash_logo),
                contentDescription = tr("العيسائي برو"),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(96.dp)
                    .graphicsLayer {
                        scaleX = logoScale.value
                        scaleY = logoScale.value
                        alpha = logoAlpha.value
                    }
                    .clip(RoundedCornerShape(22.dp)),
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = tr("العيسائي برو"),
                fontFamily = TajawalFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = Color.White,
            )
        }
    }
}
