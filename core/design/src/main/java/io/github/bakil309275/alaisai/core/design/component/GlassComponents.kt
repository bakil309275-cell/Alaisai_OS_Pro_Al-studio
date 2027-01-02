package io.github.bakil309275.alaisai.core.design.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr

/**
 * Full-screen 135-degree linear gradient background matching `--bg-main` in `assets/css/app.css`:
 * - Dark: `linear-gradient(135deg, #1a1a2e, #16213e, #0f3460)`
 * - Light: `linear-gradient(135deg, #e6f0ff, #f3eaff, #e3f6ff)`
 */
@Composable
fun AlaisaiBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = g.backgroundGradientStops(),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ),
                )
            },
        content = content,
    )
}

/**
 * Translucent glass surface mirroring `var(--glass)` + `1px solid var(--border)` + `--shadow`.
 *
 * Note: Compose `Modifier.blur()` blurs the node's own content (including text) rather than
 * compositing behind-window pixels, so we intentionally render crisp translucent glass fill +
 * subtle top-edge sheen + hairline border + elevation shadow without blurring readable text.
 */
@Composable
fun AlaisaiGlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    heavy: Boolean = false,
    elevation: Dp = 0.dp,
    borderColor: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val fill = if (heavy) g.glassHeavy else g.glass
    val stroke = borderColor ?: g.border
    val elevatedModifier = if (elevation > 0.dp) {
        modifier.shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = g.shadowColor,
            spotColor = g.shadowColor,
        )
    } else {
        modifier
    }
    Box(
        modifier = elevatedModifier
            .clip(shape)
            .background(fill)
            .border(BorderStroke(1.dp, stroke), shape),
        content = content,
    )
}

/**
 * Exact `.icon-box` desktop tile icon container from `index.html` + `assets/css/app.css`:
 * `68x68dp`, `rounded 18dp`, `var(--glass)`, `1dp solid var(--glass-heavy)`, subtle shadow.
 */
@Composable
fun AlaisaiGlassIconBox(
    modifier: Modifier = Modifier,
    size: Dp = 68.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = if (g.isDark) 8.dp else 4.dp,
                shape = shape,
                ambientColor = g.shadowColor,
                spotColor = g.shadowColor,
            )
            .clip(shape)
            .background(g.glass)
            .border(BorderStroke(1.dp, g.glassHeavy), shape),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Exact `#app-search` pill glass search field:
 * `rounded 999dp`, `max-width 420dp`, `var(--glass)`, `1dp solid var(--border)`.
 */
@Composable
fun AlaisaiGlassSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(g.glass)
            .border(BorderStroke(1.dp, g.border), shape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = g.muted,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = g.muted,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = g.text),
                cursorBrush = SolidColor(g.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = tr("مسح"),
                tint = g.muted,
                modifier = Modifier
                    .size(18.dp)
                    .clickable { onValueChange("") },
            )
        }
    }
}

/**
 * Exact `#sync-indicator` glowing connection status dot from `index.html` + `app.css`.
 * Light theme offline state omits glow, matching `html[data-theme=light] #sync-indicator.offline`.
 */
@Composable
fun AlaisaiStatusDot(
    online: Boolean,
    modifier: Modifier = Modifier,
    dotSize: Dp = 10.dp,
) {
    val g = LocalAlaisaiGlass.current
    val dotColor = if (online) g.onlineDot else g.offlineDot
    val showGlow = online || g.offlineGlow
    Box(
        modifier = modifier
            .size(dotSize + 10.dp)
            .drawBehind {
                if (showGlow) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(dotColor.copy(alpha = 0.55f), Color.Transparent),
                            center = center,
                            radius = size.minDimension / 2f,
                        ),
                        radius = size.minDimension / 2f,
                    )
                }
                drawCircle(
                    color = dotColor,
                    radius = dotSize.toPx() / 2f,
                    center = center,
                )
            },
    )
}

enum class AlaisaiToastKind {
    INFO,
    SUCCESS,
    ERROR,
    WARN,
}

/**
 * Exact `.toast` banner from `assets/css/app.css`:
 * `#111118` background, white text, `12dp` radius, `4dp` accent stripe on start/right edge.
 */
@Composable
fun AlaisaiToastBanner(
    message: String,
    kind: AlaisaiToastKind = AlaisaiToastKind.INFO,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    autoDismissMs: Long? = when (kind) {
        AlaisaiToastKind.INFO -> 3_500L
        AlaisaiToastKind.SUCCESS -> 3_500L
        AlaisaiToastKind.WARN -> 5_000L
        AlaisaiToastKind.ERROR -> 6_500L
    },
) {
    val g = LocalAlaisaiGlass.current
    androidx.compose.runtime.LaunchedEffect(message, kind, autoDismissMs) {
        if (autoDismissMs != null && autoDismissMs > 0L) {
            kotlinx.coroutines.delay(autoDismissMs)
            onDismiss()
        }
    }
    val stripeColor = when (kind) {
        AlaisaiToastKind.INFO -> g.accent
        AlaisaiToastKind.SUCCESS -> g.success
        AlaisaiToastKind.ERROR -> g.danger
        AlaisaiToastKind.WARN -> g.warn
    }
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation = 8.dp, shape = shape, ambientColor = g.shadowColor, spotColor = g.shadowColor)
            .clip(shape)
            .background(g.toolbarBg)
            .drawBehind {
                val w = 4.dp.toPx()
                drawRect(
                    color = stripeColor,
                    topLeft = Offset(size.width - w, 0f),
                    size = androidx.compose.ui.geometry.Size(w, size.height),
                )
            }
            .padding(start = 10.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
            color = g.toolbarInk,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = tr("إغلاق"),
                tint = g.toolbarInk.copy(alpha = 0.8f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * Exact `.window-frame` container inside `#stage-overlay`:
 * - On compact screens (`<=600dp`), fills width/height with `0dp` radius.
 * - On larger screens, floats centered (`maxWidth = 1200dp`, `18dp` radius, `1dp` border, shadow).
 */
@Composable
fun AlaisaiStageWindowFrame(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val isCompact = LocalConfiguration.current.screenWidthDp <= 600
    val frameShape = if (isCompact) RoundedCornerShape(0.dp) else RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (isCompact) g.panel else g.stageScrim),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .then(
                    if (isCompact) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxWidth(0.96f)
                            .widthIn(max = 1200.dp)
                            .padding(vertical = 20.dp)
                            .shadow(elevation = g.shadowElevation, shape = frameShape)
                            .border(BorderStroke(1.dp, g.border), frameShape)
                    },
                )
                .clip(frameShape)
                .background(g.panel),
            content = content,
        )
    }
}

/**
 * Exact `.dialog` frame inside `.dialog-overlay` (`rgba(0,0,0,.60)` scrim, `--panel`, `16dp` radius).
 */
@Composable
fun AlaisaiDialogFrame(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val maxDialogHeight = (LocalConfiguration.current.screenHeightDp * 0.86f).dp
    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = g.panel,
        contentColor = g.text,
        border = BorderStroke(1.dp, g.border),
        shadowElevation = g.shadowElevation,
        modifier = modifier
            .widthIn(max = 460.dp)
            .heightIn(max = maxDialogHeight)
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {},
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/** Exact `#news-btn .news-n` circular red counter badge (`#B3261E`, `#FFFFFF`, `18dp` min). */
@Composable
fun AlaisaiCountBadge(
    count: Int,
    modifier: Modifier = Modifier,
) {
    if (count <= 0) return
    val g = LocalAlaisaiGlass.current
    val text = if (count > 99) "99+" else count.toString()
    Box(
        modifier = modifier
            .heightIn(min = 18.dp)
            .widthIn(min = 18.dp)
            .clip(CircleShape)
            .background(g.newsBadgeRed)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = g.toolbarInk,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 14.sp,
        )
    }
}

/**
 * Exact `.window-toolbar` header bar used inside `#stage-overlay` (`.window-frame`):
 * `#111118` background, bold white title on start/right, optional compact actions,
 * and signature red `#B3134F` close button on end/left.
 */
@Composable
fun AlaisaiWindowToolbar(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    extraActions: @Composable () -> Unit = {},
) {
    val g = LocalAlaisaiGlass.current
    Surface(color = g.toolbarBg, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                ),
                color = g.toolbarInk,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            extraActions()
            Surface(
                color = g.dangerBtn,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.clickable(onClick = onClose),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = tr("إغلاق"),
                        tint = g.toolbarInk,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = tr("إغلاق"),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = g.toolbarInk,
                    )
                }
            }
        }
    }
}

/**
 * Exact `.panel` container from `assets/css/app.css` (`--panel-2`, `1dp solid var(--border)`, `12dp` radius).
 */
@Composable
fun AlaisaiPanel(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    backgroundColor: Color? = null,
    contentPadding: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(backgroundColor ?: g.panel2)
            .border(BorderStroke(1.dp, borderColor ?: g.border), shape)
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/**
 * Exact `.field` input container from `assets/css/app.css` (`--field`, `--field-text`, `10dp` radius).
 */
@Composable
fun AlaisaiFieldInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    enabled: Boolean = true,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation =
        androidx.compose.ui.text.input.VisualTransformation.None,
    leadingContent: (@Composable () -> Unit)? = null,
) {
    val g = LocalAlaisaiGlass.current
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (enabled) g.field else g.field.copy(alpha = 0.45f))
            .border(BorderStroke(1.dp, g.border), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (leadingContent != null) {
            leadingContent()
        }
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = g.muted,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = singleLine,
                minLines = minLines,
                visualTransformation = visualTransformation,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = if (enabled) g.fieldText else g.muted,
                ),
                cursorBrush = SolidColor(g.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (enabled && value.isNotEmpty() && singleLine) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = tr("مسح"),
                tint = g.muted,
                modifier = Modifier
                    .size(16.dp)
                    .clickable { onValueChange("") },
            )
        }
    }
}

/**
 * Exact `.btn` / `.btn-primary` / `.btn-success` / `.btn-danger` action button from `assets/css/app.css`.
 */
@Composable
fun AlaisaiPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    contentColor: Color? = null,
    borderColor: Color? = null,
    enabled: Boolean = true,
) {
    val g = LocalAlaisaiGlass.current
    val shape = RoundedCornerShape(10.dp)
    val bg = (containerColor ?: g.glass).let { if (enabled) it else it.copy(alpha = 0.45f) }
    val fg = (contentColor ?: g.text).let { if (enabled) it else it.copy(alpha = 0.55f) }
    val stroke = borderColor ?: g.border
    Surface(
        shape = shape,
        color = bg,
        contentColor = fg,
        border = BorderStroke(1.dp, stroke),
        modifier = modifier
            .heightIn(min = 40.dp)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = fg,
                maxLines = 1,
            )
        }
    }
}

