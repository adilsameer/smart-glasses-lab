package dev.objectfinder

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import com.meta.wearable.dat.camera.addCamera
import com.meta.wearable.dat.camera.types.StreamConfiguration
import com.meta.wearable.dat.camera.types.StreamState
import com.meta.wearable.dat.camera.types.VideoFrame
import com.meta.wearable.dat.camera.types.VideoQuality
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.selectors.AutoDeviceSelector
import com.meta.wearable.dat.core.session.DeviceSession
import com.meta.wearable.dat.core.session.DeviceSessionState
import com.meta.wearable.dat.core.types.RegistrationState
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Video from the glasses, real or simulated. */
class GlassesLink {
  /** The newest video frame; null while there is no video. */
  val frame = MutableStateFlow<Frame?>(null)
  val problem = MutableStateFlow("")

  /** Stays connected, reconnecting after drops, until cancelled. */
  suspend fun run() {
    Wearables.registrationState.first { it == RegistrationState.REGISTERED }
    while (true) {
      Wearables.devices.first { it.isNotEmpty() }
      try {
        holdSession()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        problem.value = e.message.orEmpty()
      }
      delay(2_000)
    }
  }

  /** Throws when the session ends. */
  private suspend fun holdSession() {
    var opened: DeviceSession? = null
    Wearables.createSession(AutoDeviceSelector())
        .onSuccess { opened = it }
        .onFailure { error, _ -> throw IOException(error.description) }
    val session = opened ?: return
    try {
      coroutineScope {
        val failure = CompletableDeferred<String>()
        val errors = launch { session.errors.collect { failure.complete(it.description) } }
        session.start()
        val started = launch {
          session.state.first { it == DeviceSessionState.STARTED }
          startCamera(session)
          awaitCancellation()
        }
        // The state starts at IDLE, so STOPPED always means this session is over.
        session.state.first { it == DeviceSessionState.STOPPED }
        started.cancel()
        val reason = withTimeoutOrNull(200) { failure.await() }
        errors.cancel()
        throw IOException(reason ?: "The glasses disconnected")
      }
    } finally {
      frame.value = null
      session.stop()
    }
  }

  private fun CoroutineScope.startCamera(session: DeviceSession) {
    // People across a room are small, so detail matters more than smooth motion.
    session.addCamera(StreamConfiguration(videoQuality = VideoQuality.HIGH, frameRate = 7, compressVideo = false))
        .onSuccess { camera ->
          launch(Dispatchers.Default) {
            camera.stream.videoStream.collect { if (!it.isCompressed) frame.value = it.toFrame() }
          }
          launch { camera.stream.errorStream.collect { problem.value = "Camera: ${it.description}" } }
          launch {
            camera.stream.state.collect {
              // Paused from the touchpad, say. An old frame must not go on being counted.
              if (it == StreamState.STREAMING) problem.value = "" else frame.value = null
            }
          }
          camera.stream.start().onFailure { error, _ -> problem.value = "Camera: ${error.description}" }
        }
        .onFailure { error, _ -> problem.value = "Camera: ${error.description}" }
  }
}

/** A video frame in NV21, copied out because the SDK may reuse its buffer. */
class Frame(private val nv21: ByteArray, private val width: Int, private val height: Int) {
  fun toJpeg(): ByteArray =
      ByteArrayOutputStream().also {
        YuvImage(nv21, ImageFormat.NV21, width, height, null).compressToJpeg(Rect(0, 0, width, height), 85, it)
      }.toByteArray()

  fun toBitmap(): Bitmap = toJpeg().let { BitmapFactory.decodeByteArray(it, 0, it.size) }
}

/** The SDK sends I420 (all U, then all V); Android's JPEG encoder wants NV21 (V and U interleaved). */
private fun VideoFrame.toFrame(): Frame {
  val source = buffer.duplicate().apply { rewind() }
  val luma = width * height
  val chroma = luma / 4
  val i420 = ByteArray(luma + chroma * 2).also { source.get(it) }
  val nv21 = i420.copyOf()
  for (i in 0 until chroma) {
    nv21[luma + i * 2] = i420[luma + chroma + i]
    nv21[luma + i * 2 + 1] = i420[luma + i]
  }
  return Frame(nv21, width, height)
}
