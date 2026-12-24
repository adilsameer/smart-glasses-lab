package dev.objectfinder

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import com.meta.wearable.dat.mockdevice.MockDeviceKit
import com.meta.wearable.dat.mockdevice.api.GlassesModel
import com.meta.wearable.dat.mockdevice.api.MockDeviceKitConfig
import com.meta.wearable.dat.mockdevice.api.MockGlasses
import com.meta.wearable.dat.mockdevice.api.camera.CameraFacing
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the simulated wearer is looking at. */
enum class Scene(val label: String, val asset: String?) {
  CLASSROOM("Classroom", "classroom.mp4"),
  THREE("Three people", "three-people.mp4"),
  CAT("Just a cat", "cat.mp4"),
  CAMERA("Live camera", null),
}

/** Remembers the choices between launches. */
class Choices(private val context: Context) {
  private val saved = context.getSharedPreferences("choices", Context.MODE_PRIVATE)

  var simulated: Boolean
    get() = saved.getBoolean("simulated", true)
    set(value) = saved.edit().putBoolean("simulated", value).apply()

  var scene: Scene
    get() {
      val last = Scene.entries.find { it.name == saved.getString("scene", null) } ?: Scene.THREE
      val cameraAllowed = context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
      return if (last == Scene.CAMERA && !cameraAllowed) Scene.THREE else last
    }
    set(value) = saved.edit().putString("scene", value.name).apply()
}

/** A simulated pair of Ray-Ban Meta glasses, from Meta's Mock Device Kit. */
class Simulator(private val context: Context) {
  private val kit = MockDeviceKit.getInstance(context.applicationContext)
  private var glasses: MockGlasses? = null

  /** Puts on a new pair each time: the kit keeps a running video on its old feed. */
  suspend fun wear(scene: Scene) = withContext(Dispatchers.IO) {
    if (glasses == null) kit.enable(MockDeviceKitConfig(initiallyRegistered = true, initialPermissionsGranted = true))
    glasses?.let { kit.unpairDevice(it) }
    val pair = kit.pairGlasses(GlassesModel.RAYBAN_META).getOrThrow()
    glasses = pair
    pair.powerOn()
    pair.unfold()
    pair.don()
    if (scene.asset == null) pair.services.camera.setCameraFeed(CameraFacing.BACK)
    else pair.services.camera.setCameraFeed(copy(scene.asset))
  }

  fun stop() {
    if (glasses == null) return
    glasses = null
    kit.disable()
  }

  private fun copy(name: String): Uri {
    val file = File(context.cacheDir, name)
    context.assets.open("samples/$name").use { input -> file.outputStream().use { input.copyTo(it) } }
    return Uri.fromFile(file)
  }
}
