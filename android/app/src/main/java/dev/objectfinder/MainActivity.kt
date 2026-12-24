package dev.objectfinder

import android.Manifest
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.types.Permission

class MainActivity : ComponentActivity() {
  private val watcher get() = (application as ObjectFinderApp).watcher

  private val phoneCamera =
      registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) watcher.look(Scene.CAMERA)
        else Toast.makeText(this, "Allow the camera in Android's settings to use it here", Toast.LENGTH_LONG).show()
      }
  private val bluetooth =
      registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it[Manifest.permission.BLUETOOTH_CONNECT] == true) {
          if (watcher.state.value.counting) CountingService.start(this)
          Wearables.startRegistration(this)
        }
      }
  private val glassesCamera = registerForActivityResult(Wearables.RequestPermissionContract()) {}

  private val actions = Actions(
      toggle = { if (watcher.state.value.counting) watcher.stop() else watcher.start() },
      simulated = { watcher.useSimulator(it) },
      ages = { watcher.guessAges(it) },
      look = { if (it == Scene.CAMERA) phoneCamera.launch(Manifest.permission.CAMERA) else watcher.look(it) },
      connect = {
        val notices = if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()
        bluetooth.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT) + notices)
      },
      allowCamera = { glassesCamera.launch(Permission.CAMERA) },
      clearHistory = { watcher.clearHistory() },
  )

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    if (savedInstanceState == null) {
      // Sent by run.sh --webcam. Saved before the watcher exists, so the glasses start on the camera.
      if (intent.getBooleanExtra("live_camera", false)) Choices(this).scene = Scene.CAMERA
      watcher.start()
    }
    setContent {
      PeopleCounterTheme {
        val state by watcher.state.collectAsStateWithLifecycle()
        val problem by watcher.link.problem.collectAsStateWithLifecycle()
        Screen(state, problem, actions)
      }
    }
  }

  override fun onStart() {
    super.onStart()
    watcher.visible.value = true
  }

  override fun onStop() {
    watcher.visible.value = false
    super.onStop()
  }
}
