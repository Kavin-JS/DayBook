package com.example.financeapp

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private fun weightFor(selected: Boolean) = if (selected) FontWeight.SemiBold else FontWeight.Normal

// ----------------------------------------------------------------------- appearance

@Composable
internal fun AppearanceScreen(
    appearance: Appearance,
    onChange: (Appearance) -> Unit,
    onBack: () -> Unit
) {
    val dark = resolveDark(appearance.mode, isSystemInDarkTheme())

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        ScreenHeader("Appearance", onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Panel {
            Text("Colour theme", style = MaterialTheme.typography.titleMedium)
            Palette.values().forEach { p ->
                PaletteRow(p, dark, p == appearance.palette) { onChange(appearance.copy(palette = p)) }
            }

            }

            Panel {
            Text("Light or dark", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            TextTabs(
                ThemeMode.values().map { it to it.label },
                appearance.mode,
                { onChange(appearance.copy(mode = it)) },
                scroll = false
            )

            }

            Panel {
            Text("App icon", style = MaterialTheme.typography.titleMedium)
            Text(
                "The icon on your home screen can take a few seconds to change.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AppIcon.values().forEach { i ->
                IconRow(i, i == appearance.icon) { onChange(appearance.copy(icon = i)) }
            }
            }
        }
    }
}

@Composable
private fun PaletteRow(palette: Palette, dark: Boolean, selected: Boolean, onClick: () -> Unit) {
    val (bg, ink, accent) = paletteSwatches(palette, dark)
    val outline = MaterialTheme.colorScheme.outline
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            listOf(bg, ink, accent).forEach { c ->
                Box(Modifier.size(24.dp).background(c).border(1.dp, outline))
            }
        }
        Column(Modifier.padding(start = 14.dp)) {
            Text(palette.label, style = MaterialTheme.typography.bodyLarge, fontWeight = weightFor(selected))
            Text(
                palette.blurb,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun IconRow(icon: AppIcon, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Box(
            Modifier.size(56.dp)
                .clip(Radius.control)
                .background(icon.background)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, Radius.control)
        ) {
            Image(
                painter = painterResource(icon.foreground),
                contentDescription = null,
                modifier = Modifier.size(56.dp).graphicsLayer { scaleX = 1.5f; scaleY = 1.5f }
            )
        }
        Column(Modifier.padding(start = 14.dp)) {
            Text(icon.label, style = MaterialTheme.typography.bodyLarge, fontWeight = weightFor(selected))
            Text(
                icon.blurb,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ----------------------------------------------------------------------- categories

@Composable
internal fun CategoriesScreen(
    infos: List<CategoryInfo>,
    removed: List<String>,
    onBack: () -> Unit,
    onAdd: (name: String, keywords: String, sortExisting: Boolean) -> Unit,
    onRemove: (String) -> Unit,
    onRestore: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var keywords by remember { mutableStateOf("") }
    var sortExisting by remember { mutableStateOf(true) }
    var confirm by remember { mutableStateOf<CategoryInfo?>(null) }

    val clean = name.trim()
    val clash = clean.isNotEmpty() && infos.any { it.name.equals(clean, ignoreCase = true) }
    val valid = clean.length >= 2 && !clash

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        ScreenHeader("Categories", onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                "Add your own categories or remove the ones you do not use. " +
                    "Payments in a removed category move to Other.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Panel {
            Text("Add a category", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            FlatField(
                name, { name = it }, "Category name",
                isError = clash,
                supporting = if (clash) "That category already exists" else null
            )
            FlatField(
                keywords, { keywords = it }, "Keywords to sort automatically (optional)",
                supporting = "Separate with commas, for example mess, canteen, tuck shop"
            )
            if (keywords.isNotBlank()) {
                OptionRow("Also sort existing payments that match", sortExisting) { sortExisting = true }
                OptionRow("Only sort new payments", !sortExisting) { sortExisting = false }
            }
            Button(
                onClick = {
                    onAdd(clean, keywords, sortExisting)
                    name = ""
                    keywords = ""
                },
                enabled = valid,
                shape = Radius.control
            ) { Text("Add category") }
            }

            Panel {
            Text("Your categories", style = MaterialTheme.typography.titleMedium)
            infos.forEach { info -> CategoryRow(info) { confirm = info } }
            }

            if (removed.isNotEmpty()) {
                Panel {
                Text("Removed built-in categories", style = MaterialTheme.typography.titleMedium)
                removed.forEach { r ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(r, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        TextButton(
                            onClick = { onRestore(r) },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                        ) { Text("Add back") }
                    }
                }
                }
            }
        }
    }

    confirm?.let { c ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Remove ${c.name}?") },
            text = {
                Text(
                    "${c.count} payments move to Other. Any budget or payee rule for this category is removed too."
                )
            },
            confirmButton = {
                TextButton(onClick = { onRemove(c.name); confirm = null }) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun CategoryRow(info: CategoryInfo, onRemove: () -> Unit) {
    val detail = when (info.kind) {
        CategoryKind.CUSTOM -> "Your category, ${info.count} payments" +
            if (info.keywords.isNotEmpty()) ". Matches: ${info.keywords}" else ""
        CategoryKind.BUILT_IN -> "Built in, ${info.count} payments"
        CategoryKind.REQUIRED -> "Required, ${info.count} payments"
    }
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            SignBoard(info.name)
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                Text(info.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    detail,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (info.kind != CategoryKind.REQUIRED) {
                TextButton(
                    onClick = onRemove,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Remove") }
            }
        }
    }
}
