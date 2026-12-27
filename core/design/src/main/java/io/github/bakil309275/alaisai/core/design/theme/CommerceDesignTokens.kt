package io.github.bakil309275.alaisai.core.design.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Exact Alaisai OS Pro v2.33.2 Commerce & Economy (`.eco-*`, `.comm-newdiv`, `.btn-google`)
 * visual tokens copied verbatim from `/reference/Alaisai_OS_Pro_v2.33.2/assets/css/app.css`.
 *
 * Phase 1 provides the exact design tokens & visual surfaces only (no commerce business logic).
 */
object CommerceColors {
    val BtnGold = Color(0xFFB45309)            // .eco-btn-gold
    val BtnGoldInk = Color(0xFFFFFFFF)
    val BtnPurple = Color(0xFF6D28D9)          // .eco-btn-purple
    val BtnPurpleInk = Color(0xFFFFFFFF)
    val ProgressStart = Color(0xFF6D28D9)      // .eco-progress-fill start

    val AlertTint = Color(0x1FFFAA00)          // .eco-alert: rgba(255,170,0,.12)
    val NewDividerBg = Color(0x267C3AED)       // .comm-newdiv: rgba(124,58,237,.15)
    val NewDividerBorder = Color(0x737C3AED)   // .comm-newdiv border: rgba(124,58,237,.45)

    // .eco-vc-item (printable voucher card — always crisp light paper style in both themes)
    val VoucherBg = Color(0xFFFFFFFF)
    val VoucherText = Color(0xFF111827)
    val VoucherBorder = Color(0xFF0A6F9C)
    val VoucherUsedBorder = Color(0xFF94A3B8)
    val VoucherPriceBg = Color(0xFFFEF3C7)
    val VoucherPriceText = Color(0xFF92400E)
    val VoucherPackageText = Color(0xFF334155)
    val VoucherPinBg = Color(0xFFF1F5F9)
    val VoucherPinBorder = Color(0xFFCBD5E1)
    val VoucherPinLabel = Color(0xFF475569)
    val VoucherPinText = Color(0xFF0F172A)

    // .btn-google
    val GoogleBtnBg = Color(0xFFFFFFFF)
    val GoogleBtnHoverBg = Color(0xFFF5F7FA)
    val GoogleBtnText = Color(0xFF1F1F1F)
    val GoogleBtnBorder = Color(0x2E000000)    // rgba(0,0,0,.18)

    fun progressBrush(accent: Color): Brush = Brush.horizontalGradient(
        colors = listOf(ProgressStart, accent),
    )

    fun walletPillBackground(accent: Color, panel2: Color): Color = lerp(panel2, accent, 0.16f)

    fun invoiceBoxBackground(panel: Color): Color = lerp(panel, BtnPurple, 0.10f)

    fun selectedPaymentBackground(accent: Color, panel: Color): Color = lerp(panel, accent, 0.15f)
}

/** Matches `.eco-wallet-pill` (999dp radius, accent 16% over panel-2, 1dp accent border). */
@Composable
fun CommerceWalletPill(
    text: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val g = LocalAlaisaiGlass.current
    val shape = RoundedCornerShape(999.dp)
    Surface(
        shape = shape,
        color = CommerceColors.walletPillBackground(g.accent, g.panel2),
        border = BorderStroke(1.dp, g.accent),
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
            ),
            color = g.text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** Matches `.eco-badge-ok` and `.eco-badge-gold`. */
@Composable
fun CommerceBadge(
    text: String,
    isGold: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    val tint = if (isGold) g.warn else g.success
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = tint.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, tint),
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = tint,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/** Matches `.eco-btn-gold`. */
@Composable
fun CommerceGoldButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = CommerceColors.BtnGold,
            contentColor = CommerceColors.BtnGoldInk,
        ),
        modifier = modifier,
    ) {
        Text(text = text, fontWeight = FontWeight.Bold)
    }
}

/** Matches `.eco-btn-purple`. */
@Composable
fun CommercePurpleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = CommerceColors.BtnPurple,
            contentColor = CommerceColors.BtnPurpleInk,
        ),
        modifier = modifier,
    ) {
        Text(text = text, fontWeight = FontWeight.Bold)
    }
}

/** Matches `.eco-progress` + `.eco-progress-fill` (`linear-gradient(90deg, #6d28d9, var(--accent))`). */
@Composable
fun CommerceProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 10.dp,
) {
    val g = LocalAlaisaiGlass.current
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(999.dp))
            .background(g.border),
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(clamped)
                    .background(CommerceColors.progressBrush(g.accent)),
            )
        }
    }
}

/** Matches `.eco-vc-item` dashed voucher card surface (`#FFFFFF` bg, `#0A6F9C` dashed border). */
@Composable
fun CommerceVoucherCardSurface(
    used: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val strokeColor = if (used) CommerceColors.VoucherUsedBorder else CommerceColors.VoucherBorder
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(CommerceColors.VoucherBg.copy(alpha = if (used) 0.6f else 1f))
            .drawWithContent {
                drawContent()
                val strokeWidth = 1.5.dp.toPx()
                val dash = 5.dp.toPx()
                drawRoundRect(
                    color = strokeColor,
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                    style = Stroke(
                        width = strokeWidth,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash), 0f),
                    ),
                )
            }
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

/** Matches `.btn-google`. */
@Composable
fun GoogleSignInButtonSurface(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = CommerceColors.GoogleBtnBg,
        border = BorderStroke(1.dp, CommerceColors.GoogleBtnBorder),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = CommerceColors.GoogleBtnText,
            )
        }
    }
}
