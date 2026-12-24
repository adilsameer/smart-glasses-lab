package dev.objectfinder

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Speaks through Android's current audio output. Glasses pair with the phone as a Bluetooth
 * headset, so with real glasses connected the voice comes out of them.
 */
class Speaker(context: Context) {
  private val ready = CompletableDeferred<Boolean>()
  private val waiting = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
  private val engine = TextToSpeech(context.applicationContext) { ready.complete(it == TextToSpeech.SUCCESS) }

  init {
    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
      override fun onStart(id: String) = Unit
      override fun onDone(id: String) = finish(id, true)
      override fun onStop(id: String, interrupted: Boolean) = finish(id, false)
      override fun onError(id: String, code: Int) = finish(id, false)
      @Deprecated("Deprecated in Java") override fun onError(id: String) = finish(id, false)
    })
  }

  private fun finish(id: String, spoken: Boolean) {
    waiting.remove(id)?.complete(spoken)
  }

  /** Returns once the sentence has been said; false if it could not be. */
  suspend fun say(words: String): Boolean {
    if (withTimeoutOrNull(10_000) { ready.await() } != true) return false
    engine.setLanguage(Locale.US)
    val id = UUID.randomUUID().toString()
    val done = CompletableDeferred<Boolean>()
    waiting[id] = done
    if (engine.speak(words, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) finish(id, false)
    return withTimeoutOrNull(30_000) { done.await() } ?: run { waiting.remove(id); false }
  }

  fun close() = engine.shutdown()
}
