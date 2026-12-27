package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.disc.FormatUtils
import com.example.core.model.DiscContainerFormat
import com.example.core.model.DiscVerificationState
import com.example.core.model.HashProgress
import com.example.editors.contract.EditorReadiness
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberHot
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.CrimsonBorder
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianStroke
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianTile
import com.example.ui.theme.ObsidianTileBorder
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningBorder
import com.example.ui.theme.WarningContainer
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun StudioBrandEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1F2633), Color(0xFF0E1218), Color(0xFF2B1709))
                )
            )
            .border(1.5.dp, AmberPrimary.copy(alpha = 0.85f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(5.dp)) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val hexR = minOf(w, h) * 0.46f

            val hexPath = Path().apply {
                for (i in 0 until 6) {
                    val angle = Math.toRadians((60 * i - 90).toDouble())
                    val px = cx + (hexR * cos(angle)).toFloat()
                    val py = cy + (hexR * sin(angle)).toFloat()
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(
                path = hexPath,
                color = Color(0xFF161C26),
            )
            drawPath(
                path = hexPath,
                brush = Brush.linearGradient(listOf(AmberSoft, AmberHot)),
                style = Stroke(width = 2.4f),
            )

            val discR = minOf(w, h) * 0.31f
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(AmberHot, Color(0xFF3E4A5E), AmberSoft, Color(0xFF232B38), AmberHot),
                    center = Offset(cx, cy),
                ),
                radius = discR,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = ObsidianVoid,
                radius = discR * 0.42f,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = InkPrimary,
                radius = discR * 0.16f,
                center = Offset(cx, cy),
            )
            // Optical track arc accents
            drawArc(
                color = AmberPrimary,
                startAngle = -55f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(cx - discR * 0.72f, cy - discR * 0.72f),
                size = Size(discR * 1.44f, discR * 1.44f),
                style = Stroke(width = 2f, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
fun DiscArtworkBadge(
    format: DiscContainerFormat,
    verificationState: DiscVerificationState,
    modifier: Modifier = Modifier,
    size: Dp = 76.dp,
) {
    val accent = verificationColor(verificationState)
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.25f), Color(0xFF12161E), ObsidianVoid)
                )
            )
            .border(1.dp, accent.copy(alpha = 0.55f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val outerR = minOf(w, h) * 0.48f

            // Subtle technical grid ring
            drawCircle(
                color = ObsidianStroke,
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.5f),
            )

            // Metallic disc surface
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color(0xFF2B3342),
                        accent.copy(alpha = 0.85f),
                        Color(0xFF475266),
                        Color(0xFF1C222D),
                        accent.copy(alpha = 0.55f),
                        Color(0xFF2B3342),
                    ),
                    center = Offset(cx, cy),
                ),
                radius = outerR * 0.84f,
                center = Offset(cx, cy),
            )

            // Specular highlight arcs
            drawArc(
                color = Color.White.copy(alpha = 0.25f),
                startAngle = -140f,
                sweepAngle = 55f,
                useCenter = false,
                topLeft = Offset(cx - outerR * 0.62f, cy - outerR * 0.62f),
                size = Size(outerR * 1.24f, outerR * 1.24f),
                style = Stroke(width = 3f, cap = StrokeCap.Round),
            )
            drawArc(
                color = accent,
                startAngle = 25f,
                sweepAngle = 80f,
                useCenter = false,
                topLeft = Offset(cx - outerR * 0.68f, cy - outerR * 0.68f),
                size = Size(outerR * 1.36f, outerR * 1.36f),
                style = Stroke(width = 2.5f, cap = StrokeCap.Round),
            )

            // Spindle hub
            drawCircle(
                color = ObsidianVoid,
                radius = outerR * 0.30f,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = accent.copy(alpha = 0.7f),
                radius = outerR * 0.22f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.5f),
            )
            drawCircle(
                color = InkPrimary,
                radius = outerR * 0.11f,
                center = Offset(cx, cy),
            )
        }
        Surface(
            color = ObsidianVoid.copy(alpha = 0.88f),
            shape = RoundedCornerShape(4.dp),
            border = BorderStroke(0.8.dp, accent.copy(alpha = 0.6f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp),
        ) {
            Text(
                text = format.label,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    dotColor: Color,
    containerColor: Color,
    borderColor: Color,
    textColor: Color = dotColor,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = textColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun DiscStatusPill(
    state: DiscVerificationState?,
    isBusy: Boolean = false,
    modifier: Modifier = Modifier,
) {
    when {
        isBusy -> StatusPill(
            label = "PROCESANDO",
            dotColor = AmberPrimary,
            containerColor = AmberContainer,
            borderColor = AmberBorder,
            modifier = modifier,
        )
        state == null -> StatusPill(
            label = "SIN ROM",
            dotColor = InkTertiary,
            containerColor = ObsidianElevated,
            borderColor = ObsidianStroke,
            textColor = InkSecondary,
            modifier = modifier,
        )
        state == DiscVerificationState.HASH_VERIFIED -> StatusPill(
            label = "LISTO",
            dotColor = EmeraldReady,
            containerColor = EmeraldContainer,
            borderColor = EmeraldBorder,
            modifier = modifier,
        )
        state == DiscVerificationState.HEADER_VALID -> StatusPill(
            label = "CABECERA OK",
            dotColor = AmberPrimary,
            containerColor = AmberContainer,
            borderColor = AmberBorder,
            modifier = modifier,
        )
        state == DiscVerificationState.RVZ_PARTIAL -> StatusPill(
            label = "RVZ PARCIAL",
            dotColor = WarningAmber,
            containerColor = WarningContainer,
            borderColor = WarningBorder,
            modifier = modifier,
        )
        else -> StatusPill(
            label = state.badgeLabel,
            dotColor = CrimsonError,
            containerColor = CrimsonContainer,
            borderColor = CrimsonBorder,
            modifier = modifier,
        )
    }
}

@Composable
fun StudioSectionHeader(
    title: String,
    trailingText: String? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = AmberPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium,
                color = InkSecondary,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun StudioMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = InkPrimary,
) {
    Surface(
        modifier = modifier,
        color = ObsidianTile,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, ObsidianTileBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun StudioStorageBar(
    usedFraction: Float,
    modifier: Modifier = Modifier,
) {
    val clamped = usedFraction.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(9.dp)
            .clip(RoundedCornerShape(50))
            .background(ObsidianVoid)
            .border(0.75.dp, ObsidianTileBorder, RoundedCornerShape(50)),
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(clamped.coerceAtLeast(0.03f))
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(AmberHot, AmberPrimary, AmberSoft)
                        )
                    ),
            )
        }
    }
}

@Composable
fun ActiveOperationBanner(
    progress: HashProgress,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pct = (progress.fraction * 100f).toInt().coerceIn(0, 100)
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = AmberContainer.copy(alpha = 0.72f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = progress.stageLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val byteSummary = if (progress.totalBytes > 100L) {
                        "${FormatUtils.formatBytes(progress.bytesProcessed)} / ${FormatUtils.formatBytes(progress.totalBytes)} ($pct%)"
                    } else {
                        "$pct% completado"
                    }
                    Text(
                        text = byteSummary,
                        style = MaterialTheme.typography.labelMedium,
                        color = AmberSoft,
                    )
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("cancel_operation_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cancelar operación",
                        tint = InkPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress.fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = AmberPrimary,
                trackColor = ObsidianVoid,
            )
        }
    }
}

@Composable
fun StudioReadinessChip(
    readiness: EditorReadiness,
    modifier: Modifier = Modifier,
) {
    val (bg, stroke, ink) = when (readiness) {
        EditorReadiness.FST_INSPECTION_READY -> Triple(EmeraldContainer, EmeraldBorder, EmeraldReady)
        EditorReadiness.WRITE_PENDING -> Triple(AmberContainer, AmberBorder, AmberSoft)
        EditorReadiness.NATIVE_PENDING -> Triple(WarningContainer, WarningBorder, WarningAmber)
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(0.8.dp, stroke),
    ) {
        Text(
            text = readiness.badgeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = ink,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
fun StudioEmptyBanner(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianStroke),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AmberContainer)
                    .border(1.dp, AmberBorder, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = AmberPrimary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = InkPrimary,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary,
            )
            if (action != null) {
                Spacer(modifier = Modifier.height(4.dp))
                action()
            }
        }
    }
}

@Composable
fun StudioConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianElevated,
        titleContentColor = InkPrimary,
        textContentColor = InkSecondary,
        title = {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Text(text = message, style = MaterialTheme.typography.bodyMedium)
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = CrimsonError),
            ) {
                Text(text = confirmLabel, style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = InkSecondary),
            ) {
                Text(text = "CANCELAR", style = MaterialTheme.typography.labelLarge)
            }
        },
    )
}

@Composable
fun ModuleIconContainer(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(AmberContainer)
            .border(1.dp, AmberBorder, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = AmberPrimary,
            modifier = Modifier.size(22.dp),
        )
    }
}

fun verificationColor(state: DiscVerificationState?): Color = when (state) {
    DiscVerificationState.HASH_VERIFIED -> EmeraldReady
    DiscVerificationState.HEADER_VALID -> AmberPrimary
    DiscVerificationState.RVZ_PARTIAL -> WarningAmber
    DiscVerificationState.INVALID_MAGIC,
    DiscVerificationState.ERROR -> CrimsonError
    DiscVerificationState.UNVERIFIED, null -> InkTertiary
}

fun verificationStatusLabel(state: DiscVerificationState?): String = when (state) {
    DiscVerificationState.HASH_VERIFIED -> "CRC32 OK"
    DiscVerificationState.HEADER_VALID -> "CABECERA OK"
    DiscVerificationState.RVZ_PARTIAL -> "RVZ PARCIAL"
    DiscVerificationState.INVALID_MAGIC -> "NO VÁLIDO"
    DiscVerificationState.ERROR -> "ERROR FST"
    DiscVerificationState.UNVERIFIED -> "SIN VERIFICAR"
    null -> "SIN ROM"
}
