package dev.objectfinder

import org.junit.Assert.assertEquals
import org.junit.Test

class SettlerTest {
  @Test
  fun logsOnlyCountsThatHoldAndDiffer() {
    val settler = Settler(holdMs = 3_000)
    val seen = listOf(0 to 4, 1 to 4, 2 to 5, 3 to 4, 5 to 4, 6 to 4, 7 to 4, 8 to 6, 9 to 4, 13 to 4, 14 to 0, 17 to 0)
    val logged = seen.filter { (second, people) -> settler.offer(people, second * 1_000L) }
    assertEquals(listOf(6 to 4, 17 to 0), logged)
  }

  @Test
  fun aBreakInTheVideoStartsTheWaitAgain() {
    val settler = Settler(holdMs = 3_000)
    assertEquals(false, settler.offer(4, 0))
    settler.interrupt()
    assertEquals(false, settler.offer(4, 60_000))
    assertEquals(true, settler.offer(4, 63_000))
  }
}
