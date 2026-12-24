package dev.objectfinder

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What the screen can ask for. */
class Actions(
    val toggle: () -> Unit,
    val simulated: (Boolean) -> Unit,
    val ages: (Boolean) -> Unit,
    val look: (Scene) -> Unit,
    val connect: () -> Unit,
    val allowCamera: () -> Unit,
    val clearHistory: () -> Unit,
)

private enum class Sheet { HISTORY, SETTINGS }

private val clock = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val calendar = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

private fun Reading.at() = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())

@Composable
fun Screen(state: UiState, problem: String, actions: Actions) {
  var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
  Column(
      Modifier.fillMaxSize().background(Shell).safeDrawingPadding().padding(horizontal = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Header(state) { sheet = Sheet.SETTINGS }
    Stage(state, state.error.ifEmpty { problem }, Modifier.weight(1f).fillMaxWidth())
    Spacer(Modifier.height(4.dp))
    Total(state)
    Controls(state, actions.toggle) { sheet = it }
  }
  when (sheet) {
    Sheet.HISTORY -> HistorySheet(state.history, actions.clearHistory) { sheet = null }
    Sheet.SETTINGS -> SettingsSheet(state, actions) { sheet = null }
    null -> Unit
  }
}

@Composable
private fun Header(state: UiState, openSettings: () -> Unit) {
  Row(
      Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Orb(Modifier.size(24.dp), turning = false)
    Text("Smart Glasses Lab", Modifier.weight(1f), Color.White, style = MaterialTheme.typography.titleMedium)
    Row(
        Modifier.clip(CircleShape).background(Raised).clickable(onClickLabel = "Change glasses", role = Role.Button, onClick = openSettings)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(Modifier.size(8.dp).background(if (state.now == null) OnShellSoft else Online, CircleShape))
      Text(
          if (state.simulated) state.scene.label else "Ray-Ban Meta",
          color = Color.White, style = MaterialTheme.typography.labelLarge,
      )
    }
  }
}

@Composable
private fun Stage(state: UiState, error: String, modifier: Modifier) {
  Box(modifier.clip(RoundedCornerShape(32.dp)).background(Color.White)) {
    Crossfade(state.view != null, animationSpec = tween(450), label = "stage") { showing ->
      if (showing && state.view != null) View(state.view, state.now) else Idle(state)
    }
    if (error.isNotEmpty() && state.counting) {
      Text(
          error,
          Modifier.align(Alignment.BottomCenter).padding(14.dp).background(Shell.copy(alpha = 0.92f), RoundedCornerShape(20.dp))
              .padding(horizontal = 18.dp, vertical = 12.dp),
          Alert, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun Idle(state: UiState) {
  Column(
      Modifier.fillMaxSize().drawBehind {
        val reach = size.maxDimension * 0.55f
        drawRect(Brush.radialGradient(listOf(Color(0xFFC4EEF4), Color.Transparent), Offset(0f, size.height * 0.4f), reach))
        drawRect(Brush.radialGradient(listOf(Color(0xFFFFCFD5), Color.Transparent), Offset(size.width, size.height * 0.42f), reach))
      }.padding(28.dp),
      verticalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterVertically),
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Orb(Modifier.size(196.dp), turning = state.counting)
    Text(
        if (state.counting) "Connecting to your glasses" else "Counting is stopped",
        style = MaterialTheme.typography.titleLarge, color = Ink, textAlign = TextAlign.Center,
    )
  }
}

/** The view from the glasses, filling the card, with a dot on each person. */
@Composable
private fun View(view: Bitmap, now: Count?) {
  val measurer = rememberTextMeasurer()
  val numberStyle = MaterialTheme.typography.labelLarge.copy(color = Color.White, fontSize = 12.sp)
  val ageStyle = MaterialTheme.typography.labelLarge.copy(color = Ink)
  Box(Modifier.fillMaxSize().background(Shell)) {
    Image(view.asImageBitmap(), "View from the glasses", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Canvas(Modifier.fillMaxSize()) {
      val scale = maxOf(size.width / view.width, size.height / view.height)
      val width = view.width * scale
      val height = view.height * scale
      val left = (size.width - width) / 2
      val top = (size.height - height) / 2
      now?.people?.forEach {
        // Just under the face, whether the whole body shows or only the shoulders.
        val head = Offset(left + (it.left + it.width / 2) * width, top + it.top * height + minOf(it.height * height, it.width * width) * 0.5f)
        drawCircle(Color.Black.copy(alpha = 0.35f), 13.dp.toPx(), head)
        drawCircle(Color.White, 11.5.dp.toPx(), head)
        drawCircle(Dot, 9.5.dp.toPx(), head)
        it.number?.let { number ->
          val text = measurer.measure("$number", numberStyle)
          drawText(text, topLeft = head - Offset(text.size.width / 2f, text.size.height / 2f))
        }
        if (it.number != null && it.number == now.looking?.number) {
          val ring = 20.dp.toPx()
          val corner = head - Offset(ring, ring)
          drawCircle(Color.Black.copy(alpha = 0.35f), ring, head, style = Stroke(6.dp.toPx()))
          drawArc(Color.White, -90f, 360f * now.looking.progress, false, corner, Size(ring * 2, ring * 2), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
        }
        it.age?.let { age ->
          val text = measurer.measure(age, ageStyle)
          val pad = Offset(10.dp.toPx(), 4.dp.toPx())
          val pill = Size(text.size.width + pad.x * 2, text.size.height + pad.y * 2)
          // Kept inside the card, so someone near its edge still shows their range.
          val x = (head.x - pill.width / 2).coerceIn(8.dp.toPx(), size.width - pill.width - 8.dp.toPx())
          val corner = Offset(x, head.y + 18.dp.toPx())
          drawRoundRect(Color.White, corner, pill, CornerRadius(pill.height / 2))
          drawText(text, topLeft = corner + pad)
        }
      }
    }
  }
}

@Composable
private fun Total(state: UiState) {
  val most = state.most?.takeIf { it.at().toLocalDate() == LocalDate.now() }
  Row(
      Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Color.White).padding(horizontal = 24.dp, vertical = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    AnimatedContent(
        state.now?.count,
        Modifier.clearAndSetSemantics { contentDescription = state.now?.count?.let(::inView) ?: "No count yet" },
        transitionSpec = {
          val up = (targetState ?: 0) >= (initialState ?: 0)
          (slideInVertically(tween(260)) { if (up) it / 2 else -it / 2 } + fadeIn(tween(260))) togetherWith
              (slideOutVertically(tween(200)) { if (up) -it / 2 else it / 2 } + fadeOut(tween(160)))
        },
        label = "count",
    ) { Text(it?.toString() ?: "–", style = MaterialTheme.typography.displayLarge, color = if (it == null) Color(0xFFC4C4CA) else Ink) }
    Column {
      Text(if (state.now?.count == 1) "person in view" else "people in view", style = MaterialTheme.typography.titleLarge, color = Ink)
      Text(
          state.now?.answer?.text ?: most?.let { "Most today: ${it.people} at ${clock.format(it.at())}" } ?: "Nothing logged today",
          style = if (state.now?.answer != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
          color = if (state.now?.answer != null) Dot else InkSoft,
      )
    }
  }
}

@Composable
private fun Controls(state: UiState, toggle: () -> Unit, open: (Sheet) -> Unit) {
  Text(
      when {
        !state.counting -> "Stopped"
        state.now == null -> "Connecting"
        state.ages && state.now.looking != null -> "Keep looking at person ${state.now.looking.number}"
        state.ages -> "Look at someone for 2 seconds"
        else -> "Counting"
      },
      Modifier.padding(top = 14.dp, bottom = 10.dp), OnShellSoft, style = MaterialTheme.typography.labelLarge,
  )
  Row(
      Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, bottom = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    RoundButton(R.drawable.ic_history, "History") { open(Sheet.HISTORY) }
    MainButton(state.counting, toggle)
    RoundButton(R.drawable.ic_settings, "Settings") { open(Sheet.SETTINGS) }
  }
}

@Composable
private fun RoundButton(icon: Int, label: String, onClick: () -> Unit) {
  Box(
      Modifier.size(54.dp).clip(CircleShape).background(Raised).clickable(role = Role.Button, onClick = onClick),
      contentAlignment = Alignment.Center,
  ) { Icon(painterResource(icon), label, Modifier.size(23.dp), Color.White) }
}

@Composable
private fun MainButton(counting: Boolean, onClick: () -> Unit) {
  val touch = remember { MutableInteractionSource() }
  val pressed by touch.collectIsPressedAsState()
  val squeeze by animateFloatAsState(if (pressed) 0.93f else 1f, label = "press")
  Box(
      Modifier.size(96.dp).scale(squeeze).clip(CircleShape).background(Raised)
          .clickable(touch, null, role = Role.Button, onClick = onClick),
      contentAlignment = Alignment.Center,
  ) {
    Box(Modifier.size(78.dp).background(Color.White, CircleShape))
    Box(Modifier.size(60.dp).background(Shell, CircleShape))
    Icon(
        painterResource(if (counting) R.drawable.ic_pause else R.drawable.ic_play),
        if (counting) "Stop counting" else "Start counting", Modifier.size(28.dp), Color.White,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(close: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color.White, content = content)

@Composable
private fun HistorySheet(history: List<Reading>, clear: () -> Unit, close: () -> Unit) = Sheet(close) {
  Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Text("History", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
    if (history.isNotEmpty()) TextButton(clear) { Text("Clear all") }
  }
  if (history.isEmpty()) {
    Text(
        "Each time the number of people changes and holds for 3 seconds, it's logged here.",
        Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 48.dp), InkSoft, style = MaterialTheme.typography.bodyLarge,
    )
    return@Sheet
  }
  val most = history.maxOf { it.people }.coerceAtLeast(1)
  val today = LocalDate.now()
  LazyColumn(Modifier.padding(horizontal = 24.dp)) {
    history.groupBy { it.at().toLocalDate() }.forEach { (day, readings) ->
      item(key = day.toString()) {
        Text(
            if (day == today) "Today" else calendar.format(day),
            Modifier.padding(top = 16.dp, bottom = 6.dp), InkSoft, style = MaterialTheme.typography.labelLarge,
        )
      }
      items(readings, key = { it.time }) { HistoryRow(it, most) }
    }
    item { Spacer(Modifier.height(32.dp)) }
  }
}

@Composable
private fun HistoryRow(reading: Reading, most: Int) {
  Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(clock.format(reading.at()), Modifier.width(92.dp), InkSoft, style = MaterialTheme.typography.bodyMedium)
    Box(Modifier.weight(1f)) {
      Box(Modifier.fillMaxWidth(reading.people.toFloat() / most).height(10.dp).background(Ink, CircleShape))
    }
    Text("${reading.people}", Modifier.width(52.dp), Ink, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.End)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsSheet(state: UiState, actions: Actions, close: () -> Unit) = Sheet(close) {
  Column(
      Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Text("Settings", style = MaterialTheme.typography.titleLarge)
    SwitchRow("Guess ages", "Look at someone for 2 seconds. Only use it with people who have agreed. Never saved.", state.ages, actions.ages)
    SwitchRow("Simulated glasses", "Try the app without real glasses", state.simulated, actions.simulated)
    if (state.simulated) {
      Text("Looking at", style = MaterialTheme.typography.titleMedium)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Scene.entries.forEach { scene ->
          FilterChip(scene == state.scene, { actions.look(scene); close() }, { Text(scene.label) }, shape = CircleShape)
        }
      }
    } else {
      Text("Set up your glasses", style = MaterialTheme.typography.titleMedium)
      Text("Turn on Developer Mode in the Meta AI app first. You only need to do these once.", color = InkSoft)
      Button(actions.connect, Modifier.fillMaxWidth().heightIn(min = 54.dp)) { Text("Connect to Meta AI") }
      OutlinedButton(actions.allowCamera, Modifier.fillMaxWidth().heightIn(min = 54.dp)) { Text("Allow glasses camera") }
    }
  }
}

@Composable
private fun SwitchRow(title: String, detail: String, on: Boolean, change: (Boolean) -> Unit) {
  Row(
      Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).padding(vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Column(Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleMedium)
      Text(detail, color = InkSoft, style = MaterialTheme.typography.bodyMedium)
    }
    Switch(on, null)
  }
}
