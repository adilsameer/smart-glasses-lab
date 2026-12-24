package dev.objectfinder

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiState(
    val counting: Boolean = false,
    val simulated: Boolean = true,
    val scene: Scene = Scene.THREE,
    /** Guess the age range of whoever the wearer keeps looking at. Never remembered: off at every launch. */
    val ages: Boolean = false,
    /** What is in view now; null until the first count. */
    val now: Count? = null,
    val view: Bitmap? = null,
    val error: String = "",
    val history: List<Reading> = emptyList(),
    /** The most people at once on the day of the last change to the log. */
    val most: Reading? = null,
)

/** Glasses video in, backend counts it, changes are logged. */
class Watcher(private val context: Context) {
  private val choices = Choices(context)
  private val scope = MainScope()
  private val simulator = Simulator(context)
  private val backend = Backend()
  private val log = History(context)
  private var job: Job? = null
  private var settler = Settler()
  private val speaker by lazy { Speaker(context) }
  private var lastSaid = 0.0

  val link = GlassesLink()
  val state = MutableStateFlow(UiState(simulated = choices.simulated, scene = choices.scene))

  /** Whether anyone can see the app. Preview pictures are only made if so. */
  val visible = MutableStateFlow(false)

  init {
    scope.launch { reloadHistory() }
  }

  fun start() {
    if (state.value.counting) return
    state.update { it.copy(counting = true, error = "") }
    CountingService.start(context)
    restart()
  }

  fun stop() {
    state.update { it.copy(counting = false) }
    CountingService.stop(context)
    restart()
  }

  fun useSimulator(on: Boolean) {
    choices.simulated = on
    state.update { it.copy(simulated = on) }
    restart()
  }

  fun guessAges(on: Boolean) = state.update { it.copy(ages = on) }

  fun look(scene: Scene) {
    choices.scene = scene
    state.update { it.copy(scene = scene) }
    restart()
  }

  fun clearHistory() {
    scope.launch {
      withContext(Dispatchers.IO) { log.clear() }
      settler = Settler()
      reloadHistory()
    }
  }

  /** Ends the last run completely before the next begins, so two never share the glasses. */
  private fun restart() {
    val old = job
    old?.cancel()
    state.update { it.copy(now = null, view = null, error = "") }
    // Starts at once and waits even if cancelled itself. Otherwise a third run, asked for quickly, would not
    // know the first was still going.
    job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
      withContext(NonCancellable) { old?.join() }
      ensureActive()
      link.problem.value = ""
      settler = Settler()
      if (!state.value.simulated) simulator.stop()
      if (state.value.counting) run()
    }
  }

  private suspend fun run() = coroutineScope {
    if (state.value.simulated) {
      try {
        simulator.wear(state.value.scene)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        state.update { it.copy(error = "The simulator did not start: ${e.message}") }
        return@coroutineScope
      }
    }
    launch { link.run() }
    launch { visible.collectLatest { if (it) preview() } }
    count()
  }

  /** Runs apart from the counting, so the picture stays smooth while the backend works. */
  private suspend fun preview() {
    link.frame.collect { frame ->
      val view = frame?.let { withContext(Dispatchers.Default) { it.toBitmap() } }
      state.update { it.copy(view = view) }
      delay(PREVIEW_INTERVAL_MS)
    }
  }

  /** One frame at a time, always the newest, so a slow backend never builds a backlog. */
  private suspend fun count() {
    link.frame.collect { frame ->
      if (frame == null) {
        settler.interrupt()
        state.update { it.copy(now = null) }
        return@collect
      }
      val started = SystemClock.elapsedRealtime()
      try {
        val count = backend.count(withContext(Dispatchers.Default) { frame.toJpeg() }, state.value.ages)
        state.update { it.copy(now = count, error = "") }
        if (count.answer != null && count.answer.time != lastSaid) {
          lastSaid = count.answer.time
          scope.launch { if (!speaker.say(count.answer.text)) Log.w(TAG, "could not speak") }
        }
        if (settler.offer(count.count, SystemClock.elapsedRealtime())) {
          Log.i(TAG, "logged: ${count.count}")
          withContext(Dispatchers.IO) { log.add(Reading(System.currentTimeMillis(), count.count)) }
          reloadHistory()
        }
      } catch (e: IOException) {
        settler.interrupt()
        state.update { it.copy(now = null, error = e.message.orEmpty()) }
        delay(1_000)
      }
      delay(COUNT_INTERVAL_MS - (SystemClock.elapsedRealtime() - started))
    }
  }

  private suspend fun reloadHistory() {
    val today = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val (readings, most) = withContext(Dispatchers.IO) { log.latest() to log.mostSince(today) }
    state.update { it.copy(history = readings, most = most) }
  }

  private companion object {
    const val COUNT_INTERVAL_MS = 300L
    const val PREVIEW_INTERVAL_MS = 60L
  }
}
