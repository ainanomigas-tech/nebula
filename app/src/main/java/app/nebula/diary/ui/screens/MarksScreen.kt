package app.nebula.diary.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nebula.diary.ui.components.glass
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.nebula.diary.Graph
import app.nebula.diary.data.PeriodMarks
import app.nebula.diary.data.SubjectStats
import app.nebula.diary.ui.components.GlassCard
import app.nebula.diary.ui.components.GradientText
import app.nebula.diary.ui.components.MarkBadge
import app.nebula.diary.ui.components.MessageCard
import app.nebula.diary.ui.components.Pill
import app.nebula.diary.ui.components.ScreenHeader
import app.nebula.diary.ui.components.SkeletonCard
import app.nebula.diary.ui.components.appear
import app.nebula.diary.ui.components.bounceClick
import app.nebula.diary.ui.components.fmt
import app.nebula.diary.ui.components.pluralRu
import app.nebula.diary.ui.theme.LocalAccent
import app.nebula.diary.ui.theme.NebulaColors
import app.nebula.diary.ui.theme.averageColor
import app.nebula.diary.ui.theme.markColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MarksViewModel : ViewModel() {
    var state by mutableStateOf<Load<PeriodMarks>>(Load.Loading); private set

    init { load() }

    fun load() {
        state = Load.Loading
        viewModelScope.launch {
            state = try {
                Load.Ok(Graph.repo.periodMarks())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Load.Error(e.userMessage())
            }
        }
    }
}

enum class MarksSort(val label: String) { Name("А–Я"), AvgDesc("Лучшие"), AvgAsc("Проблемные"), Recent("Свежие") }

@Composable
fun MarksScreen(showWeights: Boolean, vm: MarksViewModel = viewModel()) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val uiSettings by Graph.settings.state.collectAsStateWithLifecycle()
    val compact = uiSettings.marksCompact
    var sort by rememberSaveable { mutableStateOf(MarksSort.Name) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }

    val data = (vm.state as? Load.Ok)?.value
    val subtitle = data?.let { d ->
        d.periodName + (d.daysLeft?.takeIf { it >= 0 }?.let { " · осталось $it ${pluralRu(it, "день", "дня", "дней")}" } ?: "")
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top + 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScreenHeader("Оценки", subtitle, Modifier.weight(1f))
                // Переключатель компактного вида предметов
                Box(
                    Modifier
                        .size(44.dp)
                        .glass(CircleShape)
                        .bounceClick { Graph.settings.update { it.copy(marksCompact = !it.marksCompact) } },
                    contentAlignment = Alignment.Center,
                ) { ViewModeIcon(compact) }
            }
        }

        when (val s = vm.state) {
            Load.Loading -> items(5) { SkeletonCard(if (it == 0) 150.dp else 96.dp, Modifier.appear(it)) }
            is Load.Error -> item { MessageCard("🛰️", "Не удалось загрузить", s.message, "Повторить", vm::load) }
            is Load.Ok -> {
                val pm = s.value
                if (pm.subjects.isEmpty()) {
                    item { MessageCard("🌱", "Пока нет оценок", "В этом периоде ещё ничего не выставили.") }
                } else {
                    item { Box(Modifier.appear(0)) { SummaryCard(pm) } }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp).horizontalScroll(rememberScrollState())) {
                            MarksSort.entries.forEach { m ->
                                Box(Modifier.bounceClick { sort = m }) { Pill(m.label, filled = sort == m) }
                            }
                        }
                    }
                    val sorted = when (sort) {
                        MarksSort.Name -> pm.subjects.sortedBy { it.subject }
                        MarksSort.AvgDesc -> pm.subjects.sortedByDescending { it.average ?: 0.0 }
                        MarksSort.AvgAsc -> pm.subjects.sortedBy { it.average ?: 9.0 }
                        MarksSort.Recent -> pm.subjects.sortedByDescending { st -> st.marks.maxOfOrNull { it.date } }
                    }
                    itemsIndexed(sorted, key = { _, it -> it.subject }) { i, st ->
                        SubjectCard(
                            st,
                            expanded = expanded == st.subject,
                            showWeights = showWeights,
                            compact = compact,
                            modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null).appear(i + 1),
                            onClick = { expanded = if (expanded == st.subject) null else st.subject },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryCard(pm: PeriodMarks) {
    val all = pm.all.filter { it.mark != null }
    // 1 — отдельной категорией (показывается, только если единицы есть)
    val counts = (5 downTo 1).associateWith { m -> all.count { (it.mark ?: 0).coerceAtLeast(1) == m } }
        .filter { (m, c) -> m >= 2 || c > 0 }
    val total = counts.values.sum().coerceAtLeast(1)
    val animatedOverall by animateFloatAsState(
        (pm.overall ?: 0.0).toFloat(), spring(dampingRatio = 0.9f, stiffness = 60f), label = "overall",
    )
    GlassCard(Modifier.fillMaxWidth(), corner = 30.dp, padding = PaddingValues(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Средний балл", style = MaterialTheme.typography.labelLarge, color = NebulaColors.TextDim)
                GradientText(
                    if (pm.overall == null) "—" else animatedOverall.toDouble().fmt(2),
                    MaterialTheme.typography.displayLarge,
                    brush = Brush.linearGradient(listOf(averageColor(pm.overall), LocalAccent.current.secondary)),
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${all.size}", style = MaterialTheme.typography.headlineSmall, color = NebulaColors.Text)
                Text(pluralRu(all.size, "оценка", "оценки", "оценок"), style = MaterialTheme.typography.labelMedium, color = NebulaColors.TextDim)
                Spacer(Modifier.height(6.dp))
                Text("${pm.subjects.size}", style = MaterialTheme.typography.headlineSmall, color = NebulaColors.Text)
                Text(pluralRu(pm.subjects.size, "предмет", "предмета", "предметов"), style = MaterialTheme.typography.labelMedium, color = NebulaColors.TextDim)
            }
        }
        Spacer(Modifier.height(14.dp))
        // распределение оценок
        Row(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape)) {
            counts.forEach { (m, c) ->
                if (c > 0) Box(Modifier.weight(c.toFloat() / total).fillMaxHeight().background(distColor(m)))
            }
        }
        Spacer(Modifier.height(8.dp))
        // Легенда переносится целыми пунктами («1 — 1» не разваливается в столбик)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            counts.forEach { (m, c) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(distColor(m)))
                    Spacer(Modifier.width(5.dp))
                    Text("$m — $c", style = MaterialTheme.typography.labelMedium, color = NebulaColors.TextDim, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** Цвет категории в распределении: единица — тёмно-красная, чтобы отличалась от двойки. */
@Composable
private fun distColor(m: Int): Color =
    if (m <= 1) androidx.compose.ui.graphics.lerp(markColor(2), Color.Black, 0.35f) else markColor(m)

/** Иконка режима: в обычном виде показывает «компактный» (4 строки), в компактном — «обычный» (2 блока). */
@Composable
internal fun ViewModeIcon(compact: Boolean) {
    val color = NebulaColors.Text
    AnimatedContent(
        targetState = compact,
        transitionSpec = {
            (fadeIn(tween(180)) + scaleIn(spring(dampingRatio = 0.6f, stiffness = 500f), initialScale = 0.6f))
                .togetherWith(fadeOut(tween(120)) + scaleOut(targetScale = 0.6f))
        },
        label = "viewmode",
    ) { isCompact ->
        Canvas(Modifier.size(20.dp)) {
            val w = size.width
            val h = size.height
            if (!isCompact) {
                val bar = h * 0.11f
                repeat(4) { i ->
                    val y = h * (0.12f + i * 0.25f)
                    drawRoundRect(color, Offset(0f, y), Size(w, bar), CornerRadius(bar / 2))
                }
            } else {
                val block = h * 0.40f
                drawRoundRect(color, Offset(0f, h * 0.05f), Size(w, block), CornerRadius(h * 0.12f))
                drawRoundRect(color, Offset(0f, h * 0.55f), Size(w, block), CornerRadius(h * 0.12f))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectCard(
    st: SubjectStats,
    expanded: Boolean,
    showWeights: Boolean,
    compact: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val avg = st.average
    val color = averageColor(avg)
    val progress by animateFloatAsState(((avg ?: 0.0) / 5.0).toFloat(), spring(dampingRatio = 0.7f), label = "avg")
    val shownAvg by animateFloatAsState((avg ?: 0.0).toFloat(), spring(dampingRatio = 0.9f, stiffness = 80f), label = "sa")
    val avgText = if (avg == null) "—" else shownAvg.toDouble().fmt(2)
    // Один источник анимации размера (SizeTransform) + плавные отступы и скругление — без рывков
    val sizeSpring = spring(dampingRatio = 1f, stiffness = 420f, visibilityThreshold = androidx.compose.ui.unit.IntSize(1, 1))
    val padH by androidx.compose.animation.core.animateDpAsState(if (compact) 14.dp else 16.dp, spring(dampingRatio = 1f, stiffness = 420f), label = "ph")
    val padV by androidx.compose.animation.core.animateDpAsState(if (compact) 10.dp else 16.dp, spring(dampingRatio = 1f, stiffness = 420f), label = "pv")
    val corner by androidx.compose.animation.core.animateDpAsState(if (compact) 20.dp else 26.dp, spring(dampingRatio = 1f, stiffness = 420f), label = "cr")
    GlassCard(
        modifier.fillMaxWidth(),
        corner = corner,
        padding = PaddingValues(horizontal = padH, vertical = padV),
        onClick = onClick,
    ) {
        AnimatedContent(
            targetState = compact,
            transitionSpec = {
                fadeIn(tween(200)).togetherWith(fadeOut(tween(140)))
                    .using(SizeTransform(clip = true) { _, _ -> sizeSpring })
            },
            contentAlignment = Alignment.TopStart,
            label = "compact",
        ) { isCompact ->
            if (isCompact) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(st.subject, style = MaterialTheme.typography.titleMedium, color = NebulaColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(6.dp))
                        // Затухание к правому краю — только если оценки не влезли и дальше есть ещё
                        val scroll = rememberScrollState()
                        val fade by animateFloatAsState(if (scroll.canScrollForward) 1f else 0f, tween(180), label = "fade")
                        Row(
                            Modifier
                                .graphicsLayer { compositingStrategy = if (fade > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
                                .drawWithContent {
                                    drawContent()
                                    if (fade > 0f) drawRect(
                                        Brush.horizontalGradient(0.85f to Color.Black, 1f to Color.Black.copy(alpha = 1f - fade)),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                                .horizontalScroll(scroll),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            st.marks.forEach { MarkBadge(it.mark, it.duty, 22.dp) }
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(avgText, fontSize = 20.sp, fontWeight = FontWeight.Black, color = color)
                }
            } else {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(st.subject, style = MaterialTheme.typography.titleMedium, color = NebulaColors.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${st.marks.size} ${pluralRu(st.marks.size, "оценка", "оценки", "оценок")}",
                                style = MaterialTheme.typography.labelMedium,
                                color = NebulaColors.TextDim,
                            )
                        }
                        Text(avgText, fontSize = 26.sp, fontWeight = FontWeight.Black, color = color)
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(NebulaColors.Overlay.copy(alpha = 0.06f))) {
                        Box(
                            Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.45f), color))),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(if (showWeights) 10.dp else 6.dp),
                        verticalArrangement = Arrangement.spacedBy(if (showWeights) 10.dp else 6.dp),
                    ) {
                        st.marks.forEach { MarkBadge(it.mark, it.duty, 30.dp, if (showWeights) it.weight else null) }
                    }
                    st.fivesToNext?.let { (target, n) ->
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "До ${target.fmt(1)} — ещё $n ${pluralRu(n, "пятёрка", "пятёрки", "пятёрок")} (вес 10)",
                            style = MaterialTheme.typography.labelMedium,
                            color = LocalAccent.current.primary,
                        )
                    }
                }
            }
        }
        AnimatedVisibility(expanded, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                st.marks.sortedByDescending { it.date }.forEach { m ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MarkBadge(m.mark, m.duty, 30.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                m.title.takeIf { it.isNotBlank() && it != "." } ?: m.typeName,
                                style = MaterialTheme.typography.bodySmall,
                                color = NebulaColors.Text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${m.date.format(DayMonthShort)} · ${m.typeName.ifBlank { "оценка" }} · вес ${m.weight}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NebulaColors.TextFaint,
                            )
                        }
                    }
                }
            }
        }
    }
}
