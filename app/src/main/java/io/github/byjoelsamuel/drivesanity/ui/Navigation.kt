package io.github.byjoelsamuel.drivesanity.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * How you move around the phone app, the iOS way: a tab bar at the bottom, a large title at the top of each tab
 * that shrinks into a thin bar as you scroll, and pages that open with a "‹ Back" label naming where you came from.
 */

/** The bar at the bottom: an icon and a word for each tab. The chosen one is in the tint colour; there's no pill behind it. */
@Composable
fun TabBar(items: List<Pair<String, TabIcon>>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Ui.bg.copy(alpha = 0.97f))) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Ui.separator))
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(56.dp).selectableGroup()) {
            items.forEachIndexed { i, (label, icon) ->
                val on = i == selected
                val color = if (on) Ui.tint else Ui.secondaryLabel
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("tab:$label")
                        .selectable(
                            selected = on,
                            role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(i) },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    TabGlyph(icon, color)
                    Spacer(Modifier.height(3.dp))
                    Text(label, style = Type.caption2.copy(fontWeight = FontWeight.Medium), color = color)
                }
            }
        }
    }
}

/**
 * A tab's screen: a large title (and an optional line under it), then the content, scrolling together. Once the
 * title has scrolled away, a thin bar with the title in small type stays at the top, so you still know where you are.
 * [overlay] sits on top, fixed, for something like the record button.
 */
@Composable
fun TabScreen(
    title: String,
    subtitle: String? = null,
    bottomPadding: Dp = Space.xxl,
    scroll: ScrollState = rememberScrollState(),
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val threshold = with(LocalDensity.current) { 48.dp.toPx() }
    val collapsed by remember { derivedStateOf { scroll.value > threshold } }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = Space.margin)) {
            Spacer(Modifier.height(Space.l))
            Text(
                title,
                style = Type.largeTitle,
                color = Ui.label,
                modifier = Modifier.padding(start = Space.xs).semantics { heading() },
            )
            if (subtitle != null) {
                Text(subtitle, style = Type.subheadline, color = Ui.secondaryLabel, modifier = Modifier.padding(start = Space.xs))
            }
            content()
            Spacer(Modifier.height(bottomPadding))
        }
        AnimatedVisibility(collapsed, enter = fadeIn(tween(150)), exit = fadeOut(tween(150))) {
            InlineBar { Text(title, style = Type.headline, color = Ui.label, maxLines = 1) }
        }
        overlay()
    }
}

/** The thin bar across the top: content in the middle, a hairline under it. */
@Composable
private fun InlineBar(start: @Composable BoxScope.() -> Unit = {}, middle: @Composable BoxScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Ui.bg.copy(alpha = 0.97f))) {
        Box(Modifier.fillMaxWidth().height(48.dp)) {
            Box(Modifier.align(Alignment.Center).padding(horizontal = 96.dp)) { middle() }
            Box(Modifier.align(Alignment.CenterStart)) { start() }
        }
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Ui.separator))
    }
}

/** The top of a page opened from a list: "‹ [backLabel]" on the left, the page's name in the middle. */
@Composable
fun NavBar(title: String, backLabel: String, onBack: () -> Unit) {
    InlineBar(
        start = {
            Row(
                Modifier
                    .heightIn(min = 44.dp)
                    .clickable(onClick = onBack)
                    .semantics { contentDescription = "Back" }
                    .padding(start = Space.s, end = Space.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackChevron()
                Spacer(Modifier.width(4.dp))
                Text(backLabel, style = Type.body, color = Ui.tint, maxLines = 1)
            }
        },
    ) {
        Text(title, style = Type.headline, color = Ui.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A page under a [NavBar]: the content scrolls beneath the bar. */
@Composable
fun NavPage(title: String, backLabel: String, onBack: () -> Unit, bottomPadding: Dp = Space.xxl, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        NavBar(title, backLabel, onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.margin)) {
            content()
            Spacer(Modifier.height(bottomPadding))
        }
    }
}

@Composable
private fun BackChevron() {
    Canvas(Modifier.size(12.dp, 20.dp)) {
        val w = size.width
        val h = size.height
        val p = Path().apply { moveTo(w * 0.85f, h * 0.12f); lineTo(w * 0.2f, h * 0.5f); lineTo(w * 0.85f, h * 0.88f) }
        drawPath(p, Ui.tint, style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
