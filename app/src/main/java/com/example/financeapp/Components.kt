package com.example.financeapp

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Paise are shown only when there are some, so most rows stay short. */
@Composable
internal fun moneyExact(value: Double): String = money(value, if (value % 1.0 == 0.0) 0 else 2)

/** When true every amount on screen is masked. Toggled in Settings or by tapping the amount on the day sheet. */
internal val LocalHideAmounts = compositionLocalOf { false }

private const val MASK = "\u20B9 \u2022\u2022\u2022\u2022"

@Composable
internal fun money(value: Double, decimals: Int = 0): String =
    if (LocalHideAmounts.current) MASK else Money.format(value, decimals)

@Composable
internal fun moneyCompact(value: Double): String =
    if (LocalHideAmounts.current) MASK else Money.compact(value)

/** Amounts: semibold with equal-width digits, so columns of figures line up. */
@Composable
internal fun amountStyle(size: Int = 17): TextStyle =
    MaterialTheme.typography.titleSmall.copy(fontSize = size.sp, lineHeight = (size * 1.4f).sp)

// ------------------------------------------------------------------------- layout

/** The painted band at the top of every screen. */
@Composable
internal fun HeaderBand(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    val t = LocalTokens.current
    Row(
        Modifier.fillMaxWidth().background(t.sky).heightIn(min = 68.dp)
            .padding(start = if (onBack != null) 6.dp else 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            Box(
                Modifier.size(48.dp)
                    .clickable(onClickLabel = "Back", role = Role.Button, onClick = onBack)
                    .semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center
            ) { Glyph(R.drawable.ph_caret_left, 24.dp, t.cream) }
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            color = t.cream,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        actions()
    }
}

/** An action written as words. [onSky] is for the ones that sit on a header. */
@Composable
internal fun WordAction(label: String, onSky: Boolean = false, onClick: () -> Unit) {
    val t = LocalTokens.current
    TextButton(
        onClick = onClick,
        shape = Radius.control,
        colors = ButtonDefaults.textButtonColors(contentColor = if (onSky) t.cream else t.actionText)
    ) { Text(label, textDecoration = if (onSky) TextDecoration.Underline else null) }
}

/** A plain block of content with space above it. */
@Composable
internal fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(top = 8.dp), content = content)
}

@Composable
internal fun RowDivider() {
    HorizontalDivider(color = LocalTokens.current.rule)
}

@Composable
internal fun Caption(text: String, modifier: Modifier = Modifier, color: Color = LocalTokens.current.muted) {
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodySmall, color = color)
}

@Composable
internal fun SectionHeader(title: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
        // the button has 12dp of its own padding, so shift it to line the words up with the amounts below
        if (actionLabel != null) Box(Modifier.offset(x = 12.dp)) { WordAction(actionLabel, onClick = onAction) }
    }
}

// ------------------------------------------------------------------- ledger rows

/** The one row layout for money: a name, a quieter detail beside it, and the amount on the right. */
@Composable
internal fun LedgerItem(
    title: String,
    detail: String,
    amount: String,
    income: Boolean = false,
    note: String = "",
    onClick: (() -> Unit)? = null
) {
    val t = LocalTokens.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(title) }
                    withStyle(SpanStyle(color = t.muted, fontSize = 15.sp)) { append("  $detail") }
                },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (note.isNotEmpty()) Caption(note)
        }
        Text((if (income) "+" else "") + amount, style = amountStyle(), color = if (income) t.income else t.ink, maxLines = 1)
    }
}

@Composable
internal fun LedgerRow(label: String, value: String, valueColor: Color) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = amountStyle(), color = valueColor, maxLines = 1)
    }
}

/** A thick painted bar. [marker] is an upright tick showing how far through the month today is. */
@Composable
internal fun PaintBar(fraction: Float, fill: Color, modifier: Modifier = Modifier, height: Dp = 12.dp, marker: Float? = null) {
    val t = LocalTokens.current
    Canvas(modifier.fillMaxWidth().height(if (marker != null) height + 6.dp else height)) {
        val h = height.toPx()
        val top = (size.height - h) / 2f
        drawRect(t.track, Offset(0f, top), Size(size.width, h))
        drawRect(fill, Offset(0f, top), Size(size.width * fraction.coerceIn(0f, 1f), h))
        if (marker != null) {
            val w = 2.dp.toPx()
            drawRect(t.ink, Offset((size.width * marker - w / 2).coerceIn(0f, size.width - w), 0f), Size(w, size.height))
        }
    }
}

// ----------------------------------------------------------------------- controls

/** Choices written in a row; the chosen one is in the button colour with a line under it. */
@Composable
internal fun <T> TextTabs(
    items: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    scroll: Boolean
) {
    val t = LocalTokens.current
    val row = Modifier.fillMaxWidth()
    Row(
        if (scroll) row.horizontalScroll(rememberScrollState()) else row,
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        items.forEach { (value, label) ->
            val on = value == selected
            Column(
                Modifier
                    .width(IntrinsicSize.Max)
                    .heightIn(min = 48.dp)
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(value) }),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) t.actionText else t.muted,
                    maxLines = 1
                )
                Box(Modifier.padding(top = 2.dp).fillMaxWidth().height(3.dp).background(if (on) t.actionText else Color.Transparent))
            }
        }
    }
}

@Composable
internal fun flatFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    cursorColor = MaterialTheme.colorScheme.primary,
    errorBorderColor = MaterialTheme.colorScheme.error
)

@Composable
internal fun FlatField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    isError: Boolean = false,
    supporting: String? = null,
    secret: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        shape = Radius.control,
        label = { Text(label) },
        isError = isError,
        supportingText = if (supporting != null) { { Text(supporting) } } else null,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else keyboardType),
        colors = flatFieldColors()
    )
}

@Composable
internal fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Message strip pinned to the bottom edge. */
@Composable
internal fun Banner(event: UiEvent, onAction: (UiAction) -> Unit, onDismiss: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .clip(Radius.control)
            .background(MaterialTheme.colorScheme.onSurface)
            .clickable(onClick = onDismiss)
            .padding(start = 14.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(event.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.background, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        val action = event.action
        if (action != null) {
            TextButton(
                onClick = { onAction(action); onDismiss() },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.background)
            ) {
                Text(
                    if (action == UiAction.UNDO_DELETE) "Undo" else "Review",
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = TextDecoration.Underline
                )
            }
        }
    }
}

@Composable
internal fun SkeletonScreen() {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "skeleton-alpha"
    )
    val t = LocalTokens.current
    val tone = t.track.copy(alpha = alpha)
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(384.dp).background(t.sky))
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            SkeletonBlock(tone, 0.4f, 24.dp)
            repeat(4) { SkeletonBlock(tone, 1f, 20.dp) }
        }
    }
}

@Composable
private fun SkeletonBlock(color: Color, fraction: Float, height: Dp) {
    Box(Modifier.fillMaxWidth(fraction).height(height).background(color))
}
