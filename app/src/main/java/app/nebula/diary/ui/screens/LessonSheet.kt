package app.nebula.diary.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.nebula.diary.Graph
import app.nebula.diary.data.AssignDetails
import app.nebula.diary.data.Assignment
import app.nebula.diary.data.AssignmentType
import app.nebula.diary.data.Lesson
import app.nebula.diary.ui.components.LocalHazeState
import app.nebula.diary.ui.components.MarkBadge
import app.nebula.diary.ui.components.rounded
import app.nebula.diary.ui.components.Pill
import app.nebula.diary.ui.components.fmt
import app.nebula.diary.ui.theme.NebulaColors
import app.nebula.diary.ui.theme.averageColor
import app.nebula.diary.ui.theme.markColor
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LessonSheet(lesson: Lesson, date: LocalDate, types: Map<Int, AssignmentType>, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = NebulaColors.Sheet,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        shape = RoundedCornerShape(topStart = rounded(32.dp), topEnd = rounded(32.dp)),
    ) {
        // Внутри шторки (отдельное окно) размытие фона недоступно — используем плоское стекло
        CompositionLocalProvider(LocalHazeState provides null) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
            ) {
                Text(lesson.subjectName, style = MaterialTheme.typography.headlineSmall, color = NebulaColors.Text)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${lesson.number} урок · ${lesson.startTime}–${lesson.endTime}" +
                        (lesson.room?.takeIf { it.isNotBlank() }?.let { " · каб. $it" } ?: "") +
                        " · ${date.format(DayMonth)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NebulaColors.TextDim,
                )
                Spacer(Modifier.height(18.dp))
                if (lesson.assignments.isEmpty()) {
                    Text("Заданий нет", color = NebulaColors.TextDim)
                }
                lesson.assignments.sortedByDescending { it.hasMark }.forEach { a ->
                    AssignmentBlock(a, types[a.typeId])
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun AssignmentBlock(a: Assignment, type: AssignmentType?) {
    var details by remember(a.id) { mutableStateOf<AssignDetails?>(null) }
    LaunchedEffect(a.id) {
        if (a.hasMark || a.isHomework) details = runCatching { Graph.repo.details(a.id) }.getOrNull()
    }
    val shape = RoundedCornerShape(rounded(22.dp))
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(NebulaColors.Overlay.copy(alpha = 0.04f))
            .border(1.dp, NebulaColors.Overlay.copy(alpha = 0.07f), shape)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(type?.name ?: "Задание")
                    if (a.weight > 0) Pill("вес ${a.weight}")
                }
            }
            if (a.hasMark) MarkBadge(a.mark?.mark, a.mark?.dutyMark == true, 44.dp)
        }
        if (a.assignmentName.isNotBlank() && a.assignmentName != ".") {
            Spacer(Modifier.height(10.dp))
            Text(a.assignmentName, style = MaterialTheme.typography.bodyLarge, color = NebulaColors.Text)
        }
        val d = details
        d?.description?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = NebulaColors.TextDim)
        }
        if (d != null && d.teachers.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                d.teachers.joinToString { it.name },
                style = MaterialTheme.typography.labelMedium,
                color = NebulaColors.TextFaint,
            )
        }
        if (d != null && d.markStats.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            ClassStats(d)
        }
    }
}

@Composable
private fun ClassStats(d: AssignDetails) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Как написал класс", style = MaterialTheme.typography.labelLarge, color = NebulaColors.TextDim, modifier = Modifier.weight(1f))
        d.averageMark?.let {
            Text("ср. ${it.fmt(2)}", style = MaterialTheme.typography.labelLarge, color = averageColor(it), fontWeight = FontWeight.Bold)
        }
    }
    Spacer(Modifier.height(10.dp))
    val max = d.markStats.maxOf { it.count }.coerceAtLeast(1)
    d.markStats.sortedByDescending { it.mark }.forEach { s ->
        val fraction by animateFloatAsState(s.count.toFloat() / max, tween(700), label = "bar")
        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${s.mark}", color = markColor(s.mark), fontWeight = FontWeight.Black, modifier = Modifier.width(18.dp))
            Box(
                Modifier
                    .weight(1f)
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(NebulaColors.Overlay.copy(alpha = 0.05f)),
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction.coerceAtLeast(0.02f))
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(markColor(s.mark).copy(alpha = 0.5f), markColor(s.mark)))),
                )
            }
            Text(
                "${s.count}",
                style = MaterialTheme.typography.labelMedium,
                color = NebulaColors.TextDim,
                modifier = Modifier.width(34.dp).padding(start = 8.dp),
            )
        }
    }
}
