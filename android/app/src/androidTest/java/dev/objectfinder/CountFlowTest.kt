package dev.objectfinder

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Simulated glasses to real backend to the log on the phone. Needs ./run.sh to be running. */
@RunWith(AndroidJUnit4::class)
class CountFlowTest {
  @get:Rule val rule = createAndroidComposeRule<MainActivity>()
  private val watcher get() = (rule.activity.application as ObjectFinderApp).watcher

  private fun waitFor(what: SemanticsMatcher) =
      rule.waitUntil(40_000) { rule.onAllNodes(what).fetchSemanticsNodes().isNotEmpty() }

  private fun press(button: String) = rule.onNodeWithContentDescription(button).performClick()

  private fun lookAt(scene: String) {
    press("Settings")
    waitFor(hasText("Looking at"))
    rule.onNode(hasText(scene) and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Selected)).performClick()
  }

  @Test
  fun countsLogsStopsAndStartsAgain() {
    val start = System.currentTimeMillis()
    lookAt("Classroom")
    rule.waitUntil(40_000) { (watcher.state.value.now?.count ?: 0) >= 8 }
    rule.waitUntil(15_000) { watcher.state.value.history.any { it.time > start && it.people >= 8 } }

    lookAt("Just a cat")
    waitFor(hasContentDescription("0 people in view"))
    rule.waitUntil(15_000) { watcher.state.value.history.first().people == 0 }

    press("History")
    waitFor(hasText("Today"))
    androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)

    press("Stop counting")
    waitFor(hasText("Counting is stopped"))
    rule.waitUntil(5_000) { watcher.link.frame.value == null }
    assertEquals(null, watcher.state.value.now)

    press("Start counting")
    waitFor(hasContentDescription("0 people in view"))
    assertTrue(watcher.state.value.counting)
    rule.onNodeWithText("Counting").assertExists()
  }

  @Test
  fun quickTapsLeaveOneRunGoing() {
    lookAt("Classroom")
    rule.waitUntil(40_000) { watcher.state.value.now != null }
    rule.runOnUiThread { repeat(5) { watcher.stop(); watcher.start() } }
    rule.runOnUiThread { watcher.look(Scene.CAT) }
    waitFor(hasContentDescription("0 people in view"))
    rule.runOnUiThread { watcher.start(); watcher.stop() }
    rule.waitUntil(5_000) { watcher.link.frame.value == null }
    Thread.sleep(3_000) // a run left behind would bring the picture back
    assertEquals(null, watcher.link.frame.value)
    assertEquals(null, watcher.state.value.now)
  }

  @Test
  fun guessesAgeOnlyWhenSwitchedOnAndLookedAt() {
    lookAt("Three people")
    waitFor(hasContentDescription("2 people in view") or hasContentDescription("3 people in view"))
    // The view pans, so all three are only in it for part of each 15 seconds.
    rule.waitUntil(20_000) { watcher.state.value.now?.people?.count { it.number != null } == 3 }
    assertTrue(watcher.state.value.now!!.people.all { it.age == null })

    press("Settings")
    waitFor(hasText("Guess ages"))
    rule.onNodeWithText("Guess ages").performClick()
    androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
    waitFor(hasText("about", substring = true))
    val aged = watcher.state.value.now!!.people.count { it.age != null }
    assertTrue("$aged", aged in 1..2) // one at a time, not everyone at once

    rule.runOnUiThread { watcher.guessAges(false) }
    rule.waitUntil(5_000) { watcher.state.value.now?.let { now -> now.answer == null && now.people.all { it.age == null } } == true }
  }
}
