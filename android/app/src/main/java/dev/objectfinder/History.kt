package dev.objectfinder

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Reading(val time: Long, val people: Int)

/** The log of counts, kept on the phone. It holds times and numbers only, never pictures. */
class History(context: Context) : SQLiteOpenHelper(context, "history.db", null, 1) {
  override fun onCreate(db: SQLiteDatabase) =
      db.execSQL("CREATE TABLE readings (time INTEGER PRIMARY KEY, people INTEGER NOT NULL)")

  override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = Unit

  fun add(reading: Reading) {
    val row = ContentValues().apply {
      put("time", reading.time)
      put("people", reading.people)
    }
    writableDatabase.insertWithOnConflict("readings", null, row, SQLiteDatabase.CONFLICT_REPLACE)
  }

  /** Newest first. */
  fun latest(limit: Int = 500): List<Reading> =
      readableDatabase.rawQuery("SELECT time, people FROM readings ORDER BY time DESC LIMIT $limit", null).use { rows ->
        buildList { while (rows.moveToNext()) add(Reading(rows.getLong(0), rows.getInt(1))) }
      }

  /** The reading with the most people since [time], however long the log is; the latest one if several tie. */
  fun mostSince(time: Long): Reading? =
      readableDatabase.rawQuery("SELECT time, people FROM readings WHERE time >= $time ORDER BY people DESC, time DESC LIMIT 1", null).use {
        if (it.moveToFirst()) Reading(it.getLong(0), it.getInt(1)) else null
      }

  fun clear() {
    writableDatabase.delete("readings", null, null)
  }
}

/** Decides what is worth logging: a count that has held for a while and differs from the last one logged. */
class Settler(private val holdMs: Long = 3_000) {
  private var candidate = -1
  private var since = 0L
  private var logged = -1

  /** Nothing could be counted for a while, so the wait starts again. */
  fun interrupt() {
    candidate = -1
  }

  fun offer(people: Int, now: Long): Boolean {
    if (people != candidate) {
      candidate = people
      since = now
    }
    if (people == logged || now - since < holdMs) return false
    logged = people
    return true
  }
}
