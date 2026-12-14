package app.nebula.diary.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.nebula.diary.Graph
import app.nebula.diary.data.Assignment
import app.nebula.diary.data.MarkItem
import app.nebula.diary.data.ProgressReport
import app.nebula.diary.data.Risk
import app.nebula.diary.data.SubjectProgress
import app.nebula.diary.data.toLocalDate
import app.nebula.diary.ui.components.GlassCard
import app.nebula.diary.ui.components.GradientText
import app.nebula.diary.ui.components.MarkBadge
import app.nebula.diary.ui.components.MessageCard
import app.nebula.diary.ui.components.Pill
import app.nebula.diary.ui.components.ScreenHeader
import app.nebula.diary.ui.components.SectionLabel
import app.nebula.diary.ui.components.SkeletonCard
import app.nebula.diary.ui.components.appear
import app.nebula.diary.ui.components.bounceClick
import app.nebula.diary.ui.components.fmt
import app.nebula.diary.ui.components.pluralRu
import app.nebula.diary.ui.components.rounded
import app.nebula.diary.ui.theme.LocalAccent
import app.nebula.diary.ui.theme.NebulaColors
import app.nebula.diary.ui.theme.averageColor
import app.nebula.diary.ui.theme.markColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Иконка вкладки: линия роста (в material-icons-core её нет). */
val TrendIcon: ImageVector = materialIcon(name = "Rounded.Trend") {
    materialPath {
        moveTo(16f, 6f); lineTo(18.29f, 8.29f); lineTo(13.41f, 13.17f); lineTo(9.41f, 9.17f)
        lineTo(2f, 16.59f); lineTo(3.41f, 18f); lineTo(9.41f, 12f); lineTo(13.41f, 16f)
        lineTo(19.71f, 9.71f); lineTo(22f, 12f); lineTo(22f, 6f); close()
    }
}

class ProgressViewModel : ViewModel() {
    var state by mutableStateOf<Load<ProgressReport>>(Load.Loading); private set

    init { load() }

    fun load() {
        state = Load.Loading
        viewModelScope.launch {
            state = try {
                Load.Ok(Graph.repo.progress())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Load.Error(e.userMessage())
            }
        }
    }
}

private enum class ProgressFilter(val label: String) { Urgent("Срочно"), Improve("Подтянуть"), All("Все") }

@Composable
fun ProgressScreen(showWeights: Boolean, vm: ProgressViewModel = viewModel()) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var filter by rememberSaveable { mutableStateOf(ProgressFilter.Urgent) }
    val data = (vm.state as? Load.Ok)?.value
    val subtitle = data?.let { d ->
        d.periodName + (d.daysLeft?.takeIf { it >= 0 }?.let { " · осталось $it ${pluralRu(it, "день", "дня", "дней")}" } ?: "")
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top + 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { ScreenHeader("Прогресс", subtitle ?: "Что подтянуть и как") }

        when (val s = vm.state) {
            Load.Loading -> items(4) { SkeletonCard(if (it == 0) 170.dp else 110.dp, Modifier.appear(it)) }
            is Load.Error -> item { MessageCard("🛰️", "Не удалось загрузить", s.message, "Повторить", vm::load) }
            is Load.Ok -> {
                val r = s.value
                if (r.subjects.isEmpty()) {
                    item { MessageCard("🌱", "Пока нет оценок", "Статистика появится, когда в периоде будут оценки.") }
                    return@LazyColumn
                }
                item { Box(Modifier.appear(0)) { OverviewCard(r) } }

                if (r.overdue.isNotEmpty()) {
                    item { SectionLabel("Не сдано", Modifier.padding(top = 6.dp)) }
                    item { Box(Modifier.appear(1)) { OverdueCard(r.overdue) } }
                }

                val focus = r.urgent + r.improve
                if (focus.isNotEmpty()) {
                    item { SectionLabel("План: с чего начать", Modifier.padding(top = 6.dp)) }
                    item { Box(Modifier.appear(2)) { PlanCard(focus) } }
                }

                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                    ) {
                        ProgressFilter.entries.forEach { f ->
                            val n = when (f) {
                                ProgressFilter.Urgent -> r.urgent.size
                                ProgressFilter.Improve -> r.improve.size
                                ProgressFilter.All -> r.subjects.size
                            }
                            Box(Modifier.clip(CircleShape).bounceClick { filter = f }) { Pill("${f.label} · $n", filled = filter == f) }
                        }
                    }
                }

                val shown = when (filter) {
                    ProgressFilter.Urgent -> r.urgent
                    ProgressFilter.Improve -> r.improve
                    ProgressFilter.All -> r.subjects
                }
                if (shown.isEmpty()) {
                    item(key = "empty-$filter") {
                        if (filter == ProgressFilter.Urgent) MessageCard("🏆", "Срочного ничего нет", "Нет долгов, двоек при низком среднем и средних ниже 3,5.")
                        else MessageCard("✨", "Здесь пусто", "Предметов в этой группе нет.")
                    }
                }
                itemsIndexed(shown, key = { _, it -> it.subject }) { i, sp ->
                    SubjectProgressCard(
                        sp,
                        expanded = expanded == sp.subject,
                        showWeights = showWeights,
                        modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null).appear(i + 3),
                        onClick = { expanded = if (expanded == sp.subject) null else sp.subject },
                    )
                }

                if (r.strong.isNotEmpty()) {
                    item { SectionLabel("Сильные стороны", Modifier.padding(top = 6.dp)) }
                    item {
                        GlassCard(Modifier.fillMaxWidth()) {
                            r.strong.forEach { sp ->
                                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(sp.subject, style = MaterialTheme.typography.bodyMedium, color = NebulaColors.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(sp.stats.average?.fmt(2) ?: "—", style = MaterialTheme.typography.titleSmall, color = averageColor(sp.stats.average))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun riskColor(risk: Risk): Color = when (risk) {
    Risk.Urgent -> Color(0xFFFF5A6E)
    Risk.Improve -> Color(0xFFFFB648)
    Risk.Good -> Color(0xFF4ADE80)
}

@Composable
private fun OverviewCard(r: ProgressReport) {
    GlassCard(Modifier.fillMaxWidth(), corner = 30.dp, padding = PaddingValues(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Общий средний", style = MaterialTheme.typography.labelLarge, color = NebulaColors.TextDim)
                GradientText(
                    r.overall?.fmt(2) ?: "—",
                    MaterialTheme.typography.displayMedium,
                    brush = androidx.compose.ui.graphics.Brush.linearGradient(listOf(averageColor(r.overall), LocalAccent.current.secondary)),
                )
                r.overallTrend?.let { t -> TrendLine(t) }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (r.count1 > 0) CountChip(r.count1, pluralRu(r.count1, "единица", "единицы", "единиц"), markColor(1))
                CountChip(r.count2, "двоек", markColor(2))
                CountChip(r.count3, "троек", markColor(3))
                if (r.dutyCount > 0) CountChip(r.dutyCount, "долгов", markColor(null, duty = true))
            }
        }
        Spacer(Modifier.height(14.dp))
        // Сводка по уровням риска
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RiskTile(r.urgent.size, "срочно", riskColor(Risk.Urgent), Modifier.weight(1f))
            RiskTile(r.improve.size, "подтянуть", riskColor(Risk.Improve), Modifier.weight(1f))
            RiskTile(r.subjects.count { it.risk == Risk.Good }, "в порядке", riskColor(Risk.Good), Modifier.weight(1f))
        }
    }
}

@Composable
private fun TrendLine(t: Double) {
    val (txt, col) = when {
        t >= 0.25 -> "↗ последние оценки выше среднего" to riskColor(Risk.Good)
        t <= -0.25 -> "↘ последние оценки ниже среднего" to riskColor(Risk.Urgent)
        else -> "→ стабильно" to NebulaColors.TextDim
    }
    Text(txt, style = MaterialTheme.typography.labelMedium, color = col)
}

@Composable
private fun CountChip(n: Int, label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$n", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if (n > 0) color else NebulaColors.TextFaint)
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = NebulaColors.TextDim)
    }
}

@Composable
private fun RiskTile(n: Int, label: String, color: Color, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(rounded(16.dp)))
            .background(color.copy(alpha = 0.12f))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("$n", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = NebulaColors.TextDim)
    }
}

@Composable
private fun OverdueCard(list: List<Assignment>) {
    GlassCard(Modifier.fillMaxWidth()) {
        list.take(8).forEachIndexed { i, a ->
            if (i > 0) Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.padding(top = 5.dp).size(8.dp).clip(CircleShape).background(riskColor(Risk.Urgent)))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.subjectName.ifBlank { "Предмет" }, style = MaterialTheme.typography.labelLarge, color = NebulaColors.Text)
                    if (a.assignmentName.isNotBlank()) {
                        Text(a.assignmentName, style = MaterialTheme.typography.bodySmall, color = NebulaColors.TextDim, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
                runCatching { a.dueDate.toLocalDate().format(DayMonthShort) }.getOrNull()?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = NebulaColors.TextFaint)
                }
            }
        }
        if (list.size > 8) {
            Spacer(Modifier.height(8.dp))
            Text("и ещё ${list.size - 8}", style = MaterialTheme.typography.labelMedium, color = NebulaColors.TextDim)
        }
    }
}

/** Короткий план: топ-3 предмета и по одному главному шагу для каждого. */
@Composable
private fun PlanCard(focus: List<SubjectProgress>) {
    GlassCard(Modifier.fillMaxWidth()) {
        focus.take(3).forEachIndexed { i, sp ->
            if (i > 0) Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(26.dp).clip(CircleShape).background(riskColor(sp.risk).copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) { Text("${i + 1}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = riskColor(sp.risk)) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(sp.subject, style = MaterialTheme.typography.titleSmall, color = NebulaColors.Text)
                    sp.advice.firstOrNull()?.let {
                        Text(it.text, style = MaterialTheme.typography.bodySmall, color = NebulaColors.TextDim, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (focus.size > 3) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Ещё ${focus.size - 3} ${pluralRu(focus.size - 3, "предмет", "предмета", "предметов")} ниже — по ним тоже есть советы.",
                style = MaterialTheme.typography.labelMedium, color = NebulaColors.TextFaint,
            )
        }
    }
}

@Composable
private fun SubjectProgressCard(
    sp: SubjectProgress,
    expanded: Boolean,
    showWeights: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val rc = riskColor(sp.risk)
    GlassCard(modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(sp.subject, style = MaterialTheme.typography.titleMedium, color = NebulaColors.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill(sp.risk.title, color = rc)
                    sp.trend?.let { t ->
                        when {
                            t >= 0.4 -> Pill("↗ растёт", color = riskColor(Risk.Good))
                            t <= -0.4 -> Pill("↘ падает", color = riskColor(Risk.Urgent))
                            else -> {}
                        }
                    }
                }
            }
            Text(
                sp.stats.average?.fmt(2) ?: "—",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = averageColor(sp.stats.average),
            )
        }

        // Плохие оценки — всегда видны первые три, остальные по нажатию
        if (sp.bad.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                "Плохие оценки · ${sp.bad.size}",
                style = MaterialTheme.typography.labelMedium, color = NebulaColors.TextDim,
            )
            Spacer(Modifier.height(6.dp))
            val visible = if (expanded) sp.bad else sp.bad.take(3)
            visible.forEachIndexed { i, m ->
                if (i > 0) Spacer(Modifier.height(8.dp))
                BadMarkRow(m, showWeights)
            }
            if (!expanded && sp.bad.size > 3) {
                Spacer(Modifier.height(6.dp))
                Text("ещё ${sp.bad.size - 3} — " + (if (Graph.repo.isParent) "нажмите" else "нажми") + ", чтобы раскрыть", style = MaterialTheme.typography.labelSmall, color = NebulaColors.TextFaint)
            }
        } else {
            Spacer(Modifier.height(8.dp))
            Text("Двоек, троек и долгов нет", style = MaterialTheme.typography.bodySmall, color = NebulaColors.TextDim)
        }

        AnimatedVisibility(
            expanded,
            enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = 380f)) + fadeIn(tween(200)),
            exit = shrinkVertically(spring(dampingRatio = 0.95f, stiffness = 500f)) + fadeOut(tween(120)),
        ) {
            Column {
                if (sp.weakTopics.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Text("Пробелы по темам", style = MaterialTheme.typography.labelMedium, color = NebulaColors.TextDim)
                    Spacer(Modifier.height(4.dp))
                    sp.weakTopics.take(8).forEach { t ->
                        Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                            Text("•", color = rc, modifier = Modifier.padding(end = 6.dp))
                            Text(t, style = MaterialTheme.typography.bodySmall, color = NebulaColors.Text)
                        }
                    }
                }
                if (sp.advice.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Text("Что делать", style = MaterialTheme.typography.labelMedium, color = NebulaColors.TextDim)
                    Spacer(Modifier.height(6.dp))
                    sp.advice.forEach { a ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(rounded(12.dp)))
                                .background((if (a.strong) rc else LocalAccent.current.primary).copy(alpha = 0.10f))
                                .padding(10.dp),
                        ) {
                            Text(a.text, style = MaterialTheme.typography.bodySmall, color = NebulaColors.Text)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "${sp.stats.marks.count { it.mark != null }} ${pluralRu(sp.stats.marks.count { it.mark != null }, "оценка", "оценки", "оценок")} в периоде",
                    style = MaterialTheme.typography.labelSmall, color = NebulaColors.TextFaint,
                )
            }
        }
        if (!expanded && (sp.advice.isNotEmpty() || sp.weakTopics.isNotEmpty()) && sp.bad.size <= 3) {
            Spacer(Modifier.height(6.dp))
            Text((if (Graph.repo.isParent) "Нажмите" else "Нажми") + " — пробелы и что делать", style = MaterialTheme.typography.labelSmall, color = NebulaColors.TextFaint)
        }
    }
}

@Composable
private fun BadMarkRow(m: MarkItem, showWeights: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        MarkBadge(m.mark, m.duty, 32.dp, if (showWeights) m.weight else null)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                m.topic.ifBlank { "Тема не указана" },
                style = MaterialTheme.typography.bodySmall,
                color = if (m.topic.isBlank()) NebulaColors.TextFaint else NebulaColors.Text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(
                    m.date.format(DayMonthShort),
                    m.typeName.takeIf { it.isNotBlank() },
                    if (m.duty) "долг" else null,
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = NebulaColors.TextFaint,
            )
        }
    }
}
