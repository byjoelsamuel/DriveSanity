package io.github.byjoelsamuel.drivesanity.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** One thing to do before the first drive: what it is, why, whether it's done, and the button that does it. */
data class SetupStep(val title: String, val detail: String, val done: Boolean, val action: String, val onAction: () -> Unit)

/**
 * The first thing on Home until it's done or hidden: the few steps between installing the app and a first drive,
 * each ticked off as it's done, with the button for it right there rather than somewhere in Settings. Under them,
 * a way to try the app with no car, and a way to put the card away.
 */
@Composable
fun GettingStarted(steps: List<SetupStep>, demoOn: Boolean, onDemo: () -> Unit, onHide: () -> Unit) {
    val done = steps.count { it.done }
    InfoCard(title = "Getting started · $done of ${steps.size} done") {
        steps.forEachIndexed { i, step ->
            if (i > 0) Spacer(Modifier.height(Space.l))
            Row(verticalAlignment = Alignment.Top) {
                StepMark(i + 1, step.done)
                Spacer(Modifier.width(Space.m))
                Column(Modifier.weight(1f)) {
                    Text(
                        step.title,
                        style = Type.headline.copy(fontWeight = if (step.done) FontWeight.Normal else FontWeight.SemiBold),
                        color = if (step.done) Ui.secondaryLabel else Ui.label,
                    )
                    if (!step.done) {
                        Spacer(Modifier.height(2.dp))
                        Text(step.detail, style = Type.subheadline, color = Ui.secondaryLabel)
                        Spacer(Modifier.height(Space.s))
                        SecondaryButton(step.action, step.onAction)
                    }
                }
            }
        }
        Spacer(Modifier.height(Space.m))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            TintButton(if (demoOn) "Stop the Demo" else "Try a Demo Drive", onDemo)
            TintButton("Hide", onHide)
        }
    }
}

/** The step's number in a ring, or a tick on a filled circle once it's done. */
@Composable
private fun StepMark(n: Int, done: Boolean) {
    val label = if (done) "Step $n, done" else "Step $n"
    Box(Modifier.padding(top = 1.dp).size(22.dp).semantics(mergeDescendants = true) { contentDescription = label }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            if (done) {
                drawCircle(Ui.good, r)
                val w = 2.dp.toPx()
                drawLine(Ui.bg, Offset(r * 0.55f, r * 1.02f), Offset(r * 0.88f, r * 1.35f), w, StrokeCap.Round)
                drawLine(Ui.bg, Offset(r * 0.88f, r * 1.35f), Offset(r * 1.48f, r * 0.7f), w, StrokeCap.Round)
            } else {
                val w = 1.5.dp.toPx()
                drawCircle(Ui.dim, r - w / 2, style = Stroke(w))
            }
        }
        if (!done) Text(n.toString(), style = Type.caption1.copy(fontWeight = FontWeight.SemiBold), color = Ui.secondaryLabel)
    }
}
