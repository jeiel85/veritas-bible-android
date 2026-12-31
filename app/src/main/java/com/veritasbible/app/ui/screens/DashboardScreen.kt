package com.veritasbible.app.ui.screens

import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veritasbible.app.data.ReadingGoal
import com.veritasbible.app.data.ReadingLog
import com.veritasbible.app.ui.BibleViewModel
import com.veritasbible.app.ui.chapel.*
import com.veritasbible.app.ui.isEnglishUi
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** 통독 기록: 성경 전체가 담긴 창과 읽은 시간. */
@Composable
fun DashboardScreen(viewModel: BibleViewModel, modifier: Modifier = Modifier) {
    val chapel = LocalChapel.current
    val accent = MaterialTheme.colorScheme.primary
    val logs by viewModel.readingLogs.collectAsState()
    val goal by viewModel.readingGoal.collectAsState()
    val read by viewModel.readChapters.collectAsState()
    val windows = rememberWindows()
    val total = remember(windows) { windows.values.sumOf { it.chapters } }
    val done = read.values.sumOf { it.size }
    val streak = computeStreak(logs)
    val minutes = logs.sumOf { it.sessionDurationSec } / 60
    var editing by remember { mutableStateOf(false) }

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val whole = @Composable { m: Modifier -> WholeWindow(read, trf("whole_a11y", total, done), m) }
    val record: LazyListScope.() -> Unit = {
            item {
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(number(done), style = TextStyle(fontFamily = TitleLight, fontSize = 84.sp, lineHeight = 90.sp, letterSpacing = (-3).sp, color = chapel.ink), modifier = Modifier.testTag("whole_done"))
                        Text(
                            trf("whole_of", number(total)), modifier = Modifier.padding(start = 12.dp, bottom = 18.dp).semantics { heading() },
                            style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 26.sp, color = chapel.soft)
                        )
                    }
                    if (done == 0) Text(tr(if (logs.any { it.countChapters > 0 }) "whole_empty_before" else "whole_empty"), style = MaterialTheme.typography.bodyMedium, color = chapel.soft)
                    Spacer(Modifier.height(30.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        Figure(number(streak), tr("dash_streak_days"), Modifier.weight(1f).testTag("streak_tracker_card"))
                        Figure(number(logs.sumOf { it.countVerses }), tr("dash_verses"), Modifier.weight(1f))
                        Figure(if (minutes >= 600) number((minutes / 60).toInt()) else number(minutes.toInt()), tr(if (minutes >= 600) "dash_hours" else "dash_minutes"), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(38.dp))
                    SectionLabel(tr("dash_week"))
                    WeekPanes(logs, accent)
                    Spacer(Modifier.height(38.dp))
                    goal?.let { GoalStrip(it, accent) { editing = true } }
                    Spacer(Modifier.height(38.dp))
                    SectionLabel(tr("dash_days"))
                    if (logs.isEmpty()) Text(tr("dash_days_empty"), style = MaterialTheme.typography.bodyMedium, color = chapel.soft)
                }
            }
            items(logs.take(14), key = { it.id }) { log ->
                Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(dayLabel(log.dateString), style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = chapel.ink), modifier = Modifier.weight(1f))
                    Text(if (log.countChapters > 0) trf("dash_day_line_chapters", log.countChapters, log.countVerses, log.sessionDurationSec / 60) else trf("dash_day_line", log.countVerses, log.sessionDurationSec / 60), style = WholeWords.copy(fontFamily = Ui, fontSize = 14.sp, color = chapel.soft))
                }
            }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth > maxHeight && maxWidth >= 720.dp) {
            // 눕힌 화면: 창은 왼쪽 벽에 통째로 서고 기록만 오른쪽에서 흐른다.
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight().padding(start = 28.dp, end = 12.dp, top = top + 12.dp, bottom = 16.dp), contentAlignment = Alignment.Center) {
                    whole(Modifier.fillMaxHeight().aspectRatio(WHOLE_ASPECT, matchHeightConstraintsFirst = true))
                }
                LazyColumn(
                    Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally,
                    contentPadding = PaddingValues(start = 24.dp, end = 36.dp, top = top + 22.dp, bottom = 40.dp), content = record
                )
            }
        } else LazyColumn(
            Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = top + 22.dp, bottom = 40.dp)
        ) {
            item {
                whole(Modifier.widthIn(max = 520.dp).fillMaxWidth().aspectRatio(WHOLE_ASPECT))
                Spacer(Modifier.height(26.dp))
            }
            record()
        }
    }

    if (editing) {
        var text by remember { mutableStateOf((goal?.targetChapters ?: 50).toString()) }
        val value = text.toIntOrNull()?.takeIf { it in 1..99_999 }
        AlertDialog(
            onDismissRequest = { editing = false }, modifier = Modifier.aboveKeyboard(), properties = TypingDialog, containerColor = chapel.raised,
            title = { Text(tr("dash_goal_title"), style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(
                    text, { text = it.filter(Char::isDigit).take(5) }, singleLine = true, label = { Text(tr("dash_goal_field")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth().testTag("goal_chapters_input")
                )
            },
            confirmButton = { TextButton(onClick = { value?.let(viewModel::setReadingGoal); editing = false }, enabled = value != null, modifier = Modifier.testTag("confirm_goal_button")) { Text(tr("common_save")) } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text(tr("common_cancel")) } }
        )
    }
}

private fun number(n: Int): String = NumberFormat.getIntegerInstance(Locale.US).format(n)

@Composable
internal fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier = modifier.padding(bottom = 14.dp).semantics { heading() },
        style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 27.sp, color = LocalChapel.current.ink)
    )
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier) {
    val chapel = LocalChapel.current
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = TextStyle(fontFamily = TitleLight, fontSize = 40.sp, lineHeight = 46.sp, letterSpacing = (-1).sp, color = chapel.ink), maxLines = 1)
        Text(label, style = WholeWords.copy(fontFamily = Ui, fontSize = 13.sp, lineHeight = 18.sp, color = chapel.soft))
    }
}

/** 지난 이레를 창 일곱으로. 오래 읽은 날일수록 유리가 높이까지 맑다. */
@Composable
private fun WeekPanes(logs: List<ReadingLog>, accent: Color) {
    val chapel = LocalChapel.current
    val english = isEnglishUi()
    val days = remember(logs) {
        val key = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val calendar = Calendar.getInstance().apply { add(Calendar.DATE, -6) }
        List(7) {
            val seconds = logs.firstOrNull { l -> l.dateString == key.format(calendar.time) }?.sessionDurationSec ?: 0L
            val weekday = calendar.get(Calendar.DAY_OF_WEEK)
            calendar.add(Calendar.DATE, 1)
            weekday to seconds
        }
    }
    val most = maxOf(days.maxOf { it.second }, 600L)
    val oak = rememberOak()
    val names = if (english) listOf("S", "M", "T", "W", "T", "F", "S") else listOf("일", "월", "화", "수", "목", "금", "토")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        days.forEach { (weekday, seconds) ->
            val minutes = seconds / 60
            val label = "${names[weekday - 1]} " + trf("dash_minutes_value", minutes)
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = label }, horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.fillMaxWidth().height(118.dp)) {
                    val edge = 3.dp.toPx()
                    val inner = Size(size.width - edge * 2, size.height - edge * 2)
                    drawHungShadow(chapel, size, 5.dp.toPx())
                    drawCasing(chapel, oak, size, edge)
                    translate(edge, edge) {
                        drawRect(if (chapel.dark) Color(0xFF39404A) else Color(0xFFDDE0DB), size = inner)
                        val fill = inner.height * (seconds.toFloat() / most)
                        if (fill > 0f) drawRect(
                            Brush.verticalGradient(listOf(lerp(accent, Color.White, .62f), lerp(accent, Color.White, .22f), accent), inner.height - fill, inner.height),
                            Offset(0f, inner.height - fill), Size(inner.width, fill)
                        )
                        drawMuntins(chapel, oak, DaySash, inner)
                    }
                }
                Spacer(Modifier.height(7.dp))
                Text(names[weekday - 1], style = WholeWords.copy(fontFamily = Ui, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = chapel.ink))
                Text(if (minutes > 0) minutes.toString() else " ", style = WholeWords.copy(fontFamily = Ui, fontSize = 11.sp, color = chapel.soft))
            }
        }
    }
}

private val DaySash = Sash.grid(2, 4)

@Composable
private fun GoalStrip(goal: ReadingGoal, accent: Color, onChange: () -> Unit) {
    val chapel = LocalChapel.current
    val oak = rememberOak()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            SectionLabel(tr("dash_goal_title"), Modifier.padding(bottom = 0.dp))
        }
        TextButton(onClick = onChange, modifier = Modifier.testTag("change_goal_button")) { Text(tr("dash_goal_edit")) }
    }
    Canvas(Modifier.fillMaxWidth().height(30.dp)) {
        val n = goal.targetChapters.coerceIn(1, 40)
        val clear = goal.completedChapters.toFloat() / goal.targetChapters.coerceAtLeast(1) * n
        val edge = 3.dp.toPx()
        val inner = Size(size.width - edge * 2, size.height - edge * 2)
        drawHungShadow(chapel, size, 5.dp.toPx())
        drawCasing(chapel, oak, size, edge)
        translate(edge, edge) {
            drawRect(if (chapel.dark) Color(0xFF39404A) else Color(0xFFDDE0DB), size = inner)
            val fill = inner.width * (clear / n).coerceIn(0f, 1f)
            if (fill > 0f) drawRect(Brush.verticalGradient(listOf(lerp(accent, Color.White, .55f), accent), 0f, inner.height), size = Size(fill, inner.height))
            drawMuntins(chapel, oak, Sash.grid(n, 1), inner)
        }
    }
    Spacer(Modifier.height(8.dp))
    Text(trf("dash_goal_progress_desc", goal.targetChapters, goal.completedChapters), style = WholeWords.copy(fontFamily = Ui, fontSize = 14.sp, color = chapel.soft))
}

@Composable
private fun dayLabel(date: String): String {
    val english = isEnglishUi()
    return remember(date, english) {
        try {
            val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)
            if (d == null) date else SimpleDateFormat(if (english) "EEE, MMM d" else "M월 d일 EEEE", if (english) Locale.ENGLISH else Locale.KOREAN).format(d)
        } catch (_: java.text.ParseException) {
            date
        }
    }
}

// Compute active consecutive days spent studying
fun computeStreak(logs: List<ReadingLog>): Int {
    if (logs.isEmpty()) return 0
    val datesSet = logs.map { it.dateString }.toSet()
    var streak = 0
    val calendar = java.util.Calendar.getInstance()
    // 기록을 남길 때와 같은 형식·로캘(BibleRepository.todayString)로 맞춘다.
    val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)

    // Start checking from today backwards
    while (true) {
        val checkDate = sdf.format(calendar.time)
        if (datesSet.contains(checkDate)) {
            streak++
            calendar.add(java.util.Calendar.DATE, -1)
        } else {
            // If today is empty, check yesterday as well. If yesterday is also empty, streak breaks.
            if (streak == 0) {
                calendar.add(java.util.Calendar.DATE, -1)
                val checkYest = sdf.format(calendar.time)
                if (datesSet.contains(checkYest)) {
                    streak++
                    calendar.add(java.util.Calendar.DATE, -1)
                    continue
                }
            }
            break
        }
    }
    return streak
}
