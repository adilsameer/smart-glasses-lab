package dev.objectfinder

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.PowerManager
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Keeps the app counting with the screen off, and shows the count in a notification. */
class CountingService : Service() {
  private val scope = MainScope()
  private val watcher get() = (application as ObjectFinderApp).watcher
  private val awake by lazy {
    getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PeopleCounter:counting")
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    val notices = getSystemService(NotificationManager::class.java)
    notices.createNotificationChannel(NotificationChannel(CHANNEL, "Counting", NotificationManager.IMPORTANCE_LOW))
    startForeground(NOTICE, notice(null))
    running = true
    awake.acquire()
    scope.launch {
      watcher.state.map { it.now?.count }.distinctUntilChanged().collect { notices.notify(NOTICE, notice(it)) }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, id: Int): Int {
    if (intent?.action == STOP) watcher.stop()
    if (!watcher.state.value.counting) stopSelf() // stopped before the service was up
    return START_NOT_STICKY
  }

  override fun onDestroy() {
    running = false
    scope.cancel()
    // An update sent while stopping can bring the notice back after Android has removed it.
    getSystemService(NotificationManager::class.java).cancel(NOTICE)
    awake.release()
    super.onDestroy()
  }

  private fun notice(people: Int?): Notification {
    val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    val stop = PendingIntent.getService(this, 0, Intent(this, CountingService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
    return Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_people)
        .setContentTitle(people?.let(::inView) ?: "Waiting for the glasses")
        .setContentIntent(open)
        .addAction(Notification.Action.Builder(null, "Stop counting", stop).build())
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .build()
  }

  companion object {
    private const val CHANNEL = "counting"
    private const val NOTICE = 1
    private const val STOP = "stop"
    private var running = false

    /** Android only allows this kind of service once the app may use Bluetooth, which real glasses need anyway. */
    fun start(context: Context) {
      if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
        context.startForegroundService(Intent(context, CountingService::class.java))
      }
    }

    /** Android crashes the app if a service is stopped before it is up. In that case it stops itself. */
    fun stop(context: Context) {
      if (running) context.stopService(Intent(context, CountingService::class.java))
    }
  }
}

fun inView(people: Int) = if (people == 1) "1 person in view" else "$people people in view"
