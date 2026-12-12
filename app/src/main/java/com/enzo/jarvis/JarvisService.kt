package com.enzo.jarvis

import ai.picovoice.porcupine.Porcupine
import ai.picovoice.porcupine.PorcupineManager
import ai.picovoice.porcupine.PorcupineManagerCallback
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.SpeechService
import org.vosk.android.StorageService
import java.util.Locale
import org.vosk.android.RecognitionListener as VoskListener

class JarvisService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var porcupine: PorcupineManager? = null
    private var vosk: Model? = null
    private var voskService: SpeechService? = null
    private var usaPorcupine = false
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsPronto = false
    private var rodando = false
    private var ocupado = false
    private var player: MediaPlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val canal = NotificationChannel("jarvis", "Jarvis", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
        val n: Notification = Notification.Builder(this, "jarvis")
            .setContentTitle("Jarvis ouvindo")
            .setContentText("Diga \"Jarvis\" para chamar")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(1, n)
        }
        if (!rodando) {
            rodando = true
            iniciarVoz()
            iniciarPalavraDeAtivacao()
        }
        if (intent?.action == "FALAR") main.post { aoSerChamado() }
        return START_STICKY
    }

    private fun iniciarVoz() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("pt", "BR")
                tts?.setSpeechRate(1.05f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { main.post { voltarAEscutar() } }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { main.post { voltarAEscutar() } }
                })
                ttsPronto = true
            }
        }
    }

    /** Com chave da Picovoice usa a Picovoice; sem chave (ou se falhar) usa o Vosk, que é offline e sem conta. */
    private fun iniciarPalavraDeAtivacao() {
        if (Prefs.get(this, "pv").isNotEmpty()) {
            try {
                porcupine = PorcupineManager.Builder()
                    .setAccessKey(Prefs.get(this, "pv"))
                    .setKeyword(Porcupine.BuiltInKeyword.JARVIS)
                    .setSensitivity(0.8f)
                    .build(applicationContext, PorcupineManagerCallback { _ -> main.post { aoSerChamado() } })
                porcupine?.start()
                usaPorcupine = true
                return
            } catch (e: Exception) {
                porcupine = null
            }
        }
        usaPorcupine = false
        StorageService.unpack(
            this, "model", "model",
            { m: Model -> main.post { vosk = m; escutarVosk() } },
            { _: java.io.IOException ->
                main.post { falar("Não consegui carregar a escuta, senhor. Use o botão Falar agora.") }
            }
        )
    }

    private fun escutarVosk() {
        val m = vosk ?: return
        if (voskService != null) return
        try {
            val r = Recognizer(m, 16000.0f, "[\"jarvis\", \"[unk]\"]")
            val s = SpeechService(r, 16000.0f)
            voskService = s
            s.startListening(object : VoskListener {
                override fun onPartialResult(hypothesis: String?) {
                    if (hypothesis != null && hypothesis.contains("jarvis")) main.post { aoSerChamado() }
                }
                override fun onResult(hypothesis: String?) {
                    if (hypothesis != null && hypothesis.contains("jarvis")) main.post { aoSerChamado() }
                }
                override fun onFinalResult(hypothesis: String?) {}
                override fun onError(exception: Exception?) {}
                override fun onTimeout() {}
            })
        } catch (e: Exception) {
            voskService = null
        }
    }

    private fun pararEscuta() {
        try {
            if (usaPorcupine) {
                porcupine?.stop()
            } else {
                voskService?.stop()
                voskService?.shutdown()
            }
        } catch (_: Exception) {}
        voskService = null
    }

    private fun aoSerChamado() {
        if (ocupado) return
        ocupado = true
        pararEscuta()
        try { ToneGenerator(AudioManager.STREAM_MUSIC, 80).startTone(ToneGenerator.TONE_PROP_BEEP, 120) } catch (_: Exception) {}
        main.postDelayed({ ouvirComando() }, 250)
    }

    private fun ouvirComando() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            falar("O reconhecimento de voz do Google não está disponível, senhor.")
            return
        }
        recognizer?.destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val texto = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (texto.isNullOrBlank()) voltarAEscutar() else tratar(texto)
            }
            override fun onError(error: Int) { voltarAEscutar() }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        r.startListening(i)
    }

    private fun tratar(texto: String) {
        Thread {
            val resposta = Local.tryHandle(texto) ?: Brain.ask(this, texto)
            main.post {
                val ok = Actions.run(this, resposta.acao)
                falar(if (ok) resposta.fala else "Não consegui executar isso, senhor.")
            }
        }.start()
    }

    private fun falar(texto: String) {
        if (texto.isBlank()) {
            voltarAEscutar()
            return
        }
        if (Prefs.get(this, "fish").isEmpty()) {
            falarComAndroid(texto)
            return
        }
        Thread {
            val arq = FishVoice.gerar(this, texto)
            main.post { if (arq != null) tocar(arq) else falarComAndroid(texto) }
        }.start()
    }

    private fun tocar(arq: java.io.File) {
        try {
            player?.release()
            val p = MediaPlayer()
            player = p
            p.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            p.setDataSource(arq.absolutePath)
            p.setOnPreparedListener { it.start() }
            p.setOnCompletionListener { voltarAEscutar() }
            p.setOnErrorListener { _, _, _ -> voltarAEscutar(); true }
            p.prepareAsync()
        } catch (e: Exception) {
            voltarAEscutar()
        }
    }

    private fun falarComAndroid(texto: String) {
        val motor = tts
        if (!ttsPronto || motor == null) {
            voltarAEscutar()
            return
        }
        motor.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
    }

    private fun voltarAEscutar() {
        ocupado = false
        try {
            if (usaPorcupine) porcupine?.start() else escutarVosk()
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        pararEscuta()
        try { porcupine?.delete() } catch (_: Exception) {}
        try { vosk?.close() } catch (_: Exception) {}
        recognizer?.destroy()
        player?.release()
        tts?.shutdown()
        super.onDestroy()
    }
}
