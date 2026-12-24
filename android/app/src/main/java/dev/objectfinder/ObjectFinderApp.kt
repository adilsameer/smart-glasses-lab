package dev.objectfinder

import android.app.Application
import android.util.Log
import com.meta.wearable.dat.core.Wearables

class ObjectFinderApp : Application() {
  /** Lives as long as the process, so counting does not depend on the screen being open. */
  val watcher by lazy { Watcher(this) }

  override fun onCreate() {
    super.onCreate()
    Wearables.initialize(this).onFailure { error, _ -> Log.e(TAG, "SDK did not start: ${error.description}") }
  }
}

const val TAG = "PeopleCounter"
