package com.vsudcst.hayag.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object HayagPalette {
    val Canvas = Color(0xFFF8FAFC)
    val Surface = Color(0xFFFFFFFF)
    val Border = Color(0xFFE2E8F0)
    val BorderStrong = Color(0xFFCBD5E1)
    val Ink = Color(0xFF0F172A)
    val InkSecondary = Color(0xFF475569)
    val InkMuted = Color(0xFF64748B)
    val Teal = Color(0xFF0F766E)
    val TealTint = Color(0xFFF0FDFA)
    val TealTrack = Color(0xFFCCFBF1)
    val LedgerTeal = Color(0xFF075B58)
    val PendingInk = Color(0xFF9A4D00)
    val PendingBg = Color(0xFFFAEFDF)
    val Danger = Color(0xFFDC2626)
    val DangerBg = Color(0xFFFEE2E2)
}

internal val CardRadius = RoundedCornerShape(10.dp)
internal val ControlRadius = RoundedCornerShape(6.dp)

private val ShortDateFormat = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
private val FullDateFormat = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

internal fun pesos(centavos: Long): String =
    String.format(Locale.US, "₱%,.2f", BigDecimal.valueOf(centavos, 2))

internal fun signedPesos(centavos: Long, income: Boolean): String =
    (if (income) "+" else "−") + pesos(centavos)

internal fun parsePesosToCentavos(raw: String): Long? {
    val cleaned = raw.trim().replace(",", "").replace("₱", "")
    if (cleaned.isEmpty()) return null
    val decimal = runCatching { BigDecimal(cleaned) }.getOrNull() ?: return null
    if (decimal <= BigDecimal.ZERO) return null
    if (decimal.scale() > 2) return null
    return runCatching {
        decimal.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
    }.getOrNull()
}

internal fun formatShortDate(isoDate: String): String =
    runCatching { LocalDate.parse(isoDate).format(ShortDateFormat) }.getOrDefault(isoDate)

internal fun formatFullDate(isoDate: String): String =
    runCatching { LocalDate.parse(isoDate).format(FullDateFormat) }.getOrDefault(isoDate)

@Composable
internal fun LedgerPanel(
    modifier: Modifier = Modifier,
    color: Color = HayagPalette.Surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CardRadius,
        color = color,
        border = BorderStroke(1.dp, HayagPalette.Border),
        shadowElevation = 0.dp,
    ) {
        Column(content = content)
    }
}

@Composable
internal fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.semantics { heading() },
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = HayagPalette.Ink,
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                modifier = Modifier
                    .clickable(onClick = onAction)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = HayagPalette.Teal,
            )
        }
    }
}

@Composable
internal fun TabularText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    lineHeight: TextUnit = 20.sp,
    fontWeight: FontWeight = FontWeight.SemiBold,
    color: Color = HayagPalette.Ink,
) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium.copy(
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = fontWeight,
            fontFeatureSettings = "tnum",
        ),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

internal fun statusColor(status: String): Color = when (status.lowercase(Locale.ENGLISH)) {
    "verified", "paid" -> HayagPalette.Teal
    "pending", "unpaid" -> HayagPalette.PendingInk
    else -> HayagPalette.Danger
}

internal fun statusLabel(status: String): String = when (status.lowercase(Locale.ENGLISH)) {
    "voided" -> "Cancelled"
    else -> status.lowercase(Locale.ENGLISH).replaceFirstChar { it.titlecase(Locale.ENGLISH) }
}

@Composable
internal fun UnderlineFilterBar(
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            options.forEach { (key, label) ->
                val active = key == selectedKey
                Column(
                    modifier = Modifier
                        .width(IntrinsicSize.Max)
                        .clickable { onSelect(key) }
                        .heightIn(min = 44.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = label,
                        modifier = Modifier.padding(top = 10.dp, bottom = 8.dp),
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) HayagPalette.Teal else HayagPalette.InkSecondary,
                        maxLines = 1,
                    )
                    Box(
                        modifier = Modifier
                            .height(2.dp)
                            .fillMaxWidth()
                            .background(if (active) HayagPalette.Teal else Color.Transparent)
                    )
                }
            }
        }
        HorizontalDivider(color = HayagPalette.Border)
    }
}

@Composable
internal fun PageTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            modifier = Modifier.semantics { heading() },
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            letterSpacing = (-0.4).sp,
            color = HayagPalette.Ink,
        )
        if (subtitle.isNotBlank()) {
            Caption(subtitle)
        }
    }
}

@Composable
internal fun Caption(value: String, modifier: Modifier = Modifier, color: Color = HayagPalette.InkSecondary) {
    Text(
        text = value,
        modifier = modifier,
        color = color,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )
}

@Composable
internal fun EmptyStateBox(title: String, detail: String, modifier: Modifier = Modifier) {
    LedgerPanel(modifier = modifier, color = HayagPalette.Surface) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = HayagPalette.Ink,
            )
            Caption(detail)
        }
    }
}

@Composable
internal fun FeedbackStrip(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (isError) HayagPalette.DangerBg else HayagPalette.TealTint
    val fg = if (isError) HayagPalette.Danger else HayagPalette.Teal
    val border = if (isError) HayagPalette.Danger.copy(alpha = 0.25f) else HayagPalette.Teal.copy(alpha = 0.25f)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = ControlRadius,
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = fg,
            )
            Text(
                text = "Dismiss",
                modifier = Modifier
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = fg,
            )
        }
    }
}
