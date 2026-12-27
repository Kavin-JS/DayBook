package com.example.financeapp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The tab bar and Back use outline icons (Phosphor, MIT licence), bundled as `ph_*` drawables. */
@Composable
internal fun Glyph(icon: Int, size: Dp = 20.dp, tint: Color = LocalTokens.current.muted) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(size), tint = tint)
}

/** A category's shop sign, the same one that hangs on the street. Made-up categories show their first letter. */
@Composable
internal fun SignBoard(category: String, modifier: Modifier = Modifier) {
    val t = LocalTokens.current
    val marks = Pictures.of(category)
    Box(
        modifier.size(width = 44.dp, height = 32.dp)
            .background(if (t.dark) t.track else t.road)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center
    ) {
        if (marks != null) {
            Canvas(Modifier.size(24.dp)) {
                drawMarks(marks, size.width / 24f) {
                    when (it) {
                        Ink.ACCENT -> t.ochre
                        Ink.CUT -> if (t.dark) t.track else t.road
                        else -> t.street(Ink.PAPER)
                    }
                }
            }
        } else {
            Text(category.take(1).uppercase(), style = MaterialTheme.typography.titleSmall, color = t.street(Ink.PAPER))
        }
    }
}
