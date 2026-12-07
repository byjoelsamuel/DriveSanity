package io.github.byjoelsamuel.drivesanity.car

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.media.CarAudioRecord
import androidx.car.app.model.Action
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Template
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import io.github.byjoelsamuel.drivesanity.CarHealth
import java.util.concurrent.atomic.AtomicBoolean

/**
 * "Say where to": records from the car's microphone and has the phone's speech recogniser turn it into
 * words, which [SearchScreen] then looks up. The car microphone is the only one Android Auto lets an app
 * use while it runs, and feeding it to the recogniser needs Android 13.
 */
class VoiceScreen(carContext: CarContext) : Screen(carContext), DefaultLifecycleObserver {
    private var message = "Listening… say a place or address"
    private var recognizer: SpeechRecognizer? = null
    private val recording = AtomicBoolean(false)
    private var focus: AudioFocusRequest? = null
    private var started = false

    init {
        lifecycle.addObserver(this)
    }

    override fun onGetTemplate(): Template = MessageTemplate.Builder(message)
        .setTitle("Where to?")
        .setHeaderAction(Action.BACK)
        .build()

    override fun onStart(owner: LifecycleOwner) {
        if (started || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        started = true
        if (carContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            listen()
        } else {
            say("Allow the microphone on your phone (park first)")
            carContext.requestPermissions(listOf(Manifest.permission.RECORD_AUDIO)) { granted, _ ->
                if (granted.isEmpty()) say("The microphone isn't allowed") else listen()
            }
        }
    }

    /** Android Auto stops the screen for a call or the Assistant. Listen again when it comes back. */
    override fun onStop(owner: LifecycleOwner) {
        started = false
        release()
    }

    @SuppressLint("MissingPermission") // only reached once RECORD_AUDIO is granted
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun listen() {
        say("Listening… say a place or address")
        try {
            val audio = carContext.getSystemService(AudioManager::class.java)
            focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE).build()
                .also { audio.requestAudioFocus(it) }
            val (read, write) = ParcelFileDescriptor.createPipe()
            val mic = CarAudioRecord.create(carContext)
            mic.startRecording()
            recording.set(true)
            Thread {
                val buffer = ByteArray(CarAudioRecord.AUDIO_CONTENT_BUFFER_SIZE)
                runCatching {
                    ParcelFileDescriptor.AutoCloseOutputStream(write).use { out ->
                        while (recording.get()) {
                            val n = mic.read(buffer, 0, buffer.size)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                        }
                    }
                }
                runCatching { mic.stopRecording() }
            }.apply { name = "car-mic" }.start()

            val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, read)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, CarAudioRecord.AUDIO_CONTENT_SAMPLING_RATE)
            recognizer = SpeechRecognizer.createSpeechRecognizer(carContext).apply {
                setRecognitionListener(listener)
                startListening(ask)
            }
        } catch (e: Exception) {
            CarHealth.error(carContext, "voice search", e)
            release()
            say("Voice didn't start. Use the magnifier instead")
        }
    }

    private val listener = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            release()
            if (words.isNullOrBlank()) {
                say("Didn't catch that. Go back and try again")
                return
            }
            screenManager.push(SearchScreen(carContext, words))
            screenManager.remove(this@VoiceScreen)
        }

        override fun onError(error: Int) {
            release()
            say("Didn't catch that. Go back and try again")
            CarToast.makeText(carContext, "Voice error $error", CarToast.LENGTH_SHORT).show()
        }

        override fun onEndOfSpeech() = recording.set(false)
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun say(words: String) {
        message = words
        invalidate()
    }

    private fun release() {
        recording.set(false)
        recognizer?.destroy()
        recognizer = null
        focus?.let { carContext.getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
    }

    companion object {
        /** Android 13 to feed the car's audio to the recogniser, Car API 5 for the car's microphone. */
        fun supported(context: CarContext): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && context.carAppApiLevel >= 5 &&
                SpeechRecognizer.isRecognitionAvailable(context)
    }
}
