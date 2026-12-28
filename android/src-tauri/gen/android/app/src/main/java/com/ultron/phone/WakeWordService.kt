package com.ultron.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.app.NotificationCompat
import java.util.Locale
import java.util.UUID

/**
 * Opt-in hands-free wake listener.
 *
 * Android only permits a microphone foreground service to be started while the
 * app is visible (Android 14+). The user starts it from Settings; the persistent
 * notification exposes a stop action. Recognition is delegated to Android's
 * speech service and may use the network depending on the installed provider.
 */
class WakeWordService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var awaitingCommand = false
    private var destroyed = false
    private var retry = false
    private var restarting = false
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val notification = notification()
        wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Ultron:WakeWord")
            .also { it.acquire() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (!destroyed) startRecognition()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "Ultron hands-free", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Shows when Ultron is listening for its wake word."
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(message: String = "Diga “Ultron” para chamar o assistente. Toque para abrir; use Parar para desligar."): Notification {
        val open = packageManager.getLaunchIntentForPackage(packageName)
        val pendingOpen = open?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
        val stop = PendingIntent.getService(
            this, 1, Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Ultron está em espera")
            .setContentText(message)
            .setOngoing(true)
            .setContentIntent(pendingOpen)
            .addAction(android.R.drawable.ic_media_pause, "Parar", stop)
            .build()
    }

    private fun startRecognition() {
        if (destroyed || restarting) return
        main.post {
            if (destroyed || restarting) return@post
            try {
                if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                    Log.w(TAG, "No Android speech recognizer is available")
                    scheduleRetry()
                    return@post
                }
                recognizer?.destroy()
                recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { speech ->
                    speech.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {}
                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() {}
                        override fun onPartialResults(partialResults: Bundle?) {}
                        override fun onEvent(eventType: Int, params: Bundle?) {}
                        override fun onResults(results: Bundle) {
                            val phrase = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                            handlePhrase(phrase)
                        }
                        override fun onError(error: Int) {
                            if (!destroyed) scheduleRetry()
                        }
                    })
                    val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                        putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, arrayListOf("Ultron"))
                    }
                    speech.startListening(request)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not start wake listener", e)
                scheduleRetry()
            }
        }
    }

    private fun handlePhrase(raw: String) {
        val phrase = raw.trim()
        if (awaitingCommand) {
            awaitingCommand = false
            if (phrase.isNotBlank()) {
                saveCommand(phrase)
            }
            startRecognition()
            return
        }
        val wake = WakeWordRules.parse(phrase)
        if (wake.activated) {
            if (wake.command.isNotBlank()) {
                saveCommand(wake.command)
                awaitingCommand = false
            } else {
                awaitingCommand = true
            }
            speakAcknowledgement()
        } else {
            startRecognition()
        }
    }


    private fun saveCommand(phrase: String) {
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_COMMAND, phrase.take(1000))
            .putLong(KEY_COMMAND_AT, System.currentTimeMillis())
            .apply()
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, notification("Comando capturado. Toque aqui para abrir o Ultron."))
        // Bring the UI forward only after the user has explicitly invoked Ultron.
        val open = packageManager.getLaunchIntentForPackage(packageName)
        open?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        try { if (open != null) startActivity(open) } catch (_: Exception) {}
    }

    private fun speakAcknowledgement() {
        val engine = tts
        if (engine == null || !ttsReady) {
            startRecognition()
            return
        }
        val id = "wake-${UUID.randomUUID()}"
        restarting = true
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                restarting = false
                startRecognition()
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                restarting = false
                startRecognition()
            }
        })
        engine.speak("Sim, senhor. Estou te escutando.", TextToSpeech.QUEUE_FLUSH, null, id)
        // Avoid remaining stuck if a broken TTS engine never calls onDone.
        main.postDelayed({
            if (restarting) {
                restarting = false
                startRecognition()
            }
        }, 5000)
    }

    private fun scheduleRetry() {
        if (retry || destroyed) return
        retry = true
        main.postDelayed({
            retry = false
            startRecognition()
        }, 1500)
    }

    override fun onDestroy() {
        destroyed = true
        main.removeCallbacksAndMessages(null)
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null

    companion object {
        const val PREFS = "ultron_wake"
        const val KEY_COMMAND = "pending_command"
        const val KEY_COMMAND_AT = "pending_command_at"
        const val ACTION_STOP = "com.ultron.phone.WAKE_STOP"
        private const val CHANNEL = "ultron_wake"
        private const val NOTIFICATION_ID = 1909
        private const val TAG = "UltronWake"
    }
}
