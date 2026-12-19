package io.github.byjoelsamuel.drivesanity.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.byjoelsamuel.drivesanity.CarReport
import io.github.byjoelsamuel.drivesanity.PhoneCheck

/**
 * A short list of what the phone needs, ticked or crossed, with a button to fix each thing. It
 * checks again once a second, so it updates when you come back from Android's settings.
 */
@Composable
fun PhoneCheckCard(tick: Long) {
    val ctx = LocalContext.current
    val items = remember(tick / 10) { PhoneCheck.items(ctx) }
    val tip = remember { PhoneCheck.brandTip() }
    val allGood = items.all { it.ok }
    InfoCard {
        Text(
            if (allGood) "Everything the app needs is on." else "A few things need fixing so the app keeps working while you drive.",
            style = MaterialTheme.typography.bodyMedium,
            color = if (allGood) Ui.good else Ui.sand,
        )
        for (item in items) CheckRow(item)
        if (tip != null) {
            Spacer(Modifier.height(14.dp))
            Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("On this phone", style = MaterialTheme.typography.labelLarge, color = Ui.dim)
                Text(tip, style = MaterialTheme.typography.bodyMedium, color = Ui.fg)
            }
        }
    }
}

/** How the car side is doing: Android Auto, Shizuku, whether the car has opened the app, and any error it hit. */
@Composable
fun CarCheckCard(tick: Long) {
    val ctx = LocalContext.current
    val items = remember(tick / 10) { PhoneCheck.carItems(ctx) }
    val allGood = items.all { it.ok }
    InfoCard(title = "Car") {
        Text(
            if (allGood) "The car side looks fine." else "Something on the car side needs a look.",
            style = MaterialTheme.typography.bodyMedium,
            color = if (allGood) Ui.good else Ui.sand,
        )
        for (item in items) CheckRow(item)
    }
}

@Composable
private fun CheckRow(item: PhoneCheck.Item) {
    val ctx = LocalContext.current
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(if (item.ok) "✓" else "✕", color = if (item.ok) Ui.good else Ui.red, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge, color = Ui.fg)
            Text(item.detail, style = MaterialTheme.typography.bodyMedium, color = Ui.dim)
            val fix = item.fix
            if (!item.ok && fix != null) {
                Spacer(Modifier.height(6.dp))
                SecondaryButton(item.fixLabel, { PhoneCheck.fix(ctx, fix) })
            }
        }
    }
}

/**
 * The car report: what Android Auto, the adapter and the phone did on the last few car sessions, as plain text to
 * share after a test drive. Nothing leaves the phone until Share is pressed.
 */
@Composable
fun CarReportCard(tick: Long) {
    val ctx = LocalContext.current
    var showing by remember { mutableStateOf(false) }
    InfoCard(title = "Car report") {
        Text(
            "What the car screen, the adapter and the phone did on your last few drives with Android Auto. After a test drive, share it and paste it into the chat.",
            style = MaterialTheme.typography.bodyMedium,
            color = Ui.dim,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Share Report", {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "DriveSanity car report")
                    .putExtra(Intent.EXTRA_TEXT, CarReport.text(ctx))
                runCatching { ctx.startActivity(Intent.createChooser(send, "Share the car report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            })
            SecondaryButton(if (showing) "Hide Report" else "Show Report", { showing = !showing })
        }
        if (showing) {
            val text = remember(tick / 10) { CarReport.text(ctx) }
            Spacer(Modifier.height(12.dp))
            SelectionContainer {
                Text(text, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = Ui.fg)
            }
        }
    }
}
