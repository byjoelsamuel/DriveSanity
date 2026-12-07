package io.github.byjoelsamuel.drivesanity.nav

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import io.github.byjoelsamuel.drivesanity.DriveEngine

/** What the phone's speech box is asked. */
fun speechIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    .putExtra(RecognizerIntent.EXTRA_PROMPT, "Where to?")

/** The first thing the speech box heard, or null. */
fun spokenWords(data: Intent?): String? =
    data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }

/** MainActivity puts its speech launcher here, so the dialogs can open it. */
var openSpeech: (() -> Unit)? = null

private fun speak(activity: Activity) {
    val open = openSpeech
    if (open == null) {
        Toast.makeText(activity, "Voice isn't ready", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        open()
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(activity, "This phone has no voice typing", Toast.LENGTH_LONG).show()
    }
}

/** Phone dialogs: "where to?", pick a search result, or end the current route. */
fun showNavigate(activity: Activity) {
    val dest = Nav.destination
    if (dest != null) {
        AlertDialog.Builder(activity)
            .setTitle("Navigating")
            .setMessage(dest.name)
            .setPositiveButton("End route") { _, _ -> Nav.stop() }
            .setNeutralButton("New destination") { _, _ -> askDestination(activity) }
            .setNegativeButton("Close", null)
            .show()
        return
    }
    askDestination(activity)
}

private fun askDestination(activity: Activity) {
    val input = EditText(activity).apply {
        hint = "Address or place"
        setSingleLine()
        imeOptions = EditorInfo.IME_ACTION_SEARCH
    }
    val pad = (20 * activity.resources.displayMetrics.density).toInt()
    val box = FrameLayout(activity).apply {
        setPadding(pad, pad / 2, pad, 0)
        addView(input)
    }
    val dialog = AlertDialog.Builder(activity)
        .setTitle("Where to?")
        .setView(box)
        .setPositiveButton("Search") { _, _ -> searchFor(activity, input.text.toString()) }
        .setNeutralButton("Speak") { _, _ -> speak(activity) }
        .setNegativeButton("Cancel", null)
        .create()
    input.setOnEditorActionListener { _, action, _ ->
        if (action == EditorInfo.IME_ACTION_SEARCH) {
            dialog.dismiss()
            searchFor(activity, input.text.toString())
            true
        } else {
            false
        }
    }
    dialog.show()
}

fun searchFor(activity: Activity, query: String) {
    if (query.isBlank()) return
    Toast.makeText(activity, "Searching…", Toast.LENGTH_SHORT).show()
    Nav.search(query.trim(), DriveEngine.snapshot().position) { result ->
        if (activity.isFinishing) return@search
        result.onFailure {
            Toast.makeText(activity, "Search didn't work: ${it.message}", Toast.LENGTH_LONG).show()
        }.onSuccess { places ->
            if (places.isEmpty()) {
                Toast.makeText(activity, "Nothing found for \"$query\"", Toast.LENGTH_SHORT).show()
                return@onSuccess
            }
            AlertDialog.Builder(activity)
                .setTitle("Pick a destination")
                .setItems(places.map { it.name }.toTypedArray()) { _, i ->
                    Nav.start(places[i])
                    Toast.makeText(activity, "Finding a route…", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }
}
