package com.slatelauncher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slatelauncher.ui.components.SlateOutlinedButton
import com.slatelauncher.ui.components.SlateSolidButton
import com.slatelauncher.ui.theme.SlateColors
import com.slatelauncher.ui.theme.SlateTheme
import java.io.File

/**
 * Standalone exported Quick Note Activity so BOOX's left programmable hardware button
 * can launch it directly without requiring launcher KeyEvent interception.
 *
 * Persists strokes locally on every pen-up. Phase 3 can swap in Onyx raw inking SDK
 * (`TouchHelper`) for ultra-low-latency InkSense Plus hardware strokes.
 */
class QuickNoteActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val noteFile = File(filesDir, "quick_note_strokes.txt")

        setContent {
            SlateTheme {
                QuickNoteScreen(
                    noteFile = noteFile,
                    onDone = { finish() }
                )
            }
        }
    }
}

@Composable
private fun QuickNoteScreen(
    noteFile: File,
    onDone: () -> Unit
) {
    val strokes = remember {
        mutableStateListOf<List<Offset>>().apply {
            addAll(loadStrokes(noteFile))
        }
    }
    var activeStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var lastInputType by remember { mutableStateOf("Ready") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateColors.Paper)
            .systemBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Quick Note", color = SlateColors.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Autosave · $lastInputType", color = SlateColors.InkMuted, fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SlateOutlinedButton("Clear") {
                    strokes.clear()
                    activeStroke = emptyList()
                    noteFile.delete()
                }
                SlateSolidButton("Done", onClick = onDone)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.5.dp).background(SlateColors.Ink))

        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(SlateColors.Paper)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        lastInputType = when (down.type) {
                            PointerType.Stylus -> "Stylus"
                            PointerType.Touch -> "Touch"
                            else -> down.type.toString()
                        }
                        val current = mutableListOf(down.position)
                        activeStroke = current.toList()
                        down.consume()

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (!change.pressed) {
                                if (current.size >= 2) {
                                    strokes.add(current.toList())
                                    saveStrokes(noteFile, strokes)
                                }
                                activeStroke = emptyList()
                                break
                            }
                            current.add(change.position)
                            activeStroke = current.toList()
                            change.consume()
                        }
                    }
                }
        ) {
            // Subtle notebook rules
            val step = 36.dp.toPx()
            var y = step
            while (y < size.height) {
                drawLine(
                    color = SlateColors.RuleSoft,
                    start = Offset(16.dp.toPx(), y),
                    end = Offset(size.width - 16.dp.toPx(), y),
                    strokeWidth = 1f
                )
                y += step
            }

            fun drawStroke(points: List<Offset>) {
                if (points.size < 2) return
                val path = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 1 until points.size) {
                        lineTo(points[i].x, points[i].y)
                    }
                }
                drawPath(
                    path = path,
                    color = SlateColors.Ink,
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            strokes.forEach(::drawStroke)
            drawStroke(activeStroke)
        }
    }
}

private fun saveStrokes(file: File, strokes: List<List<Offset>>) {
    runCatching {
        val text = strokes.joinToString("\n") { stroke ->
            stroke.joinToString(";") { "${it.x},${it.y}" }
        }
        file.writeText(text)
    }
}

private fun loadStrokes(file: File): List<List<Offset>> {
    if (!file.exists()) return emptyList()
    return runCatching {
        file.readLines().mapNotNull { line ->
            val pts = line.split(";").mapNotNull { pair ->
                val xy = pair.split(",")
                if (xy.size == 2) {
                    val x = xy[0].toFloatOrNull() ?: return@mapNotNull null
                    val y = xy[1].toFloatOrNull() ?: return@mapNotNull null
                    Offset(x, y)
                } else null
            }
            pts.takeIf { it.size >= 2 }
        }
    }.getOrDefault(emptyList())
}
