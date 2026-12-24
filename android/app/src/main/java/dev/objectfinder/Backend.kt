package dev.objectfinder

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** One person in view: where, as fractions of the picture, their temporary number and any age range guessed. */
data class Person(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val number: Int? = null,
    val age: String? = null,
)

/** Who the wearer is looking at, and how far through the wait they are, from 0 to 1. */
data class Looking(val number: Int, val progress: Float)

data class Answer(val text: String, val time: Double)

data class Count(val count: Int, val people: List<Person>, val looking: Looking?, val answer: Answer?)

/** Talks to the Python backend. `adb reverse` maps this address to the computer. */
class Backend(private val baseUrl: String = "http://127.0.0.1:8000") {

  /** Throws [IOException] if there is no usable answer. Cancelling drops the request at once. */
  suspend fun count(jpeg: ByteArray, age: Boolean): Count = coroutineScope {
    val connection = URL("$baseUrl/count").openConnection() as HttpURLConnection
    val answer = async(Dispatchers.IO) { send(connection, jpeg, age) }
    try {
      answer.await()
    } catch (e: CancellationException) {
      // A blocked read does not notice cancelling, and could hold up the next start for 10 seconds.
      withContext(NonCancellable + Dispatchers.IO) { connection.disconnect() }
      throw e
    }
  }

  private fun send(connection: HttpURLConnection, jpeg: ByteArray, age: Boolean): Count {
    val boundary = UUID.randomUUID().toString()
    val head = "--$boundary\r\nContent-Disposition: form-data; name=\"age\"\r\n\r\n$age\r\n" +
        "--$boundary\r\nContent-Disposition: form-data; name=\"image\"; filename=\"frame.jpg\"\r\n" +
        "Content-Type: image/jpeg\r\n\r\n"
    val text = post(connection, boundary, head.toByteArray() + jpeg + "\r\n--$boundary--\r\n".toByteArray())
    return try {
      read(JSONObject(text))
    } catch (e: JSONException) {
      throw IOException("The backend sent an answer the app can't read", e)
    }
  }

  private fun read(json: JSONObject): Count {
    val people = json.getJSONArray("people")
    return Count(
        json.getInt("count"),
        List(people.length()) { i ->
          val person = people.getJSONObject(i)
          val box = person.getJSONArray("box")
          fun side(at: Int) = box.getDouble(at).toFloat()
          Person(
              side(0), side(1), side(2), side(3),
              number = if (person.isNull("number")) null else person.getInt("number"),
              age = if (person.isNull("age")) null else person.getString("age"),
          )
        },
        json.optJSONObject("looking")?.let { Looking(it.getInt("number"), it.getDouble("progress").toFloat()) },
        json.optJSONObject("answer")?.let { Answer(it.getString("text"), it.getDouble("time")) },
    )
  }

  private fun post(connection: HttpURLConnection, boundary: String, body: ByteArray): String {
    val (code, text) = try {
      connection.requestMethod = "POST"
      connection.connectTimeout = 3_000
      connection.readTimeout = 10_000
      connection.doOutput = true
      connection.setFixedLengthStreamingMode(body.size)
      connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
      connection.outputStream.use { it.write(body) }
      val reply = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
      connection.responseCode to reply?.use { it.readBytes().decodeToString() }.orEmpty()
    } catch (e: IOException) {
      throw IOException("Can't reach the backend. Check that run.sh is running.", e)
    } finally {
      connection.disconnect()
    }
    if (code in 200..299) return text
    val detail = try { JSONObject(text).getString("detail") } catch (_: JSONException) { null }
    throw IOException(detail ?: "The backend returned $code")
  }
}
