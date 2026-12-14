package app.nebula.diary.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.nebula.diary.Graph
import app.nebula.diary.data.AssignmentType
import app.nebula.diary.data.Dashboard
import app.nebula.diary.data.Diary
import app.nebula.diary.data.Lesson
import app.nebula.diary.data.topic
import app.nebula.diary.data.SessionExpiredException
import app.nebula.diary.ui.components.GlassBox
import app.nebula.diary.ui.components.GlassCard
import app.nebula.diary.ui.components.GradientText
import app.nebula.diary.ui.components.MarkBadge
import app.nebula.diary.ui.components.MessageCard
import app.nebula.diary.ui.components.Pill
import app.nebula.diary.ui.components.ScreenHeader
import app.nebula.diary.ui.components.SkeletonCard
import app.nebula.diary.ui.components.LocalUi
import app.nebula.diary.ui.components.appear
import app.nebula.diary.ui.components.bounceClick
import app.nebula.diary.ui.components.rounded
import app.nebula.diary.ui.components.glass
import app.nebula.diary.ui.components.pluralRu
import app.nebula.diary.ui.theme.LocalAccent
import app.nebula.diary.ui.theme.NebulaColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle

data class WeekData(val diary: Diary, val types: Map<Int, AssignmentType>)

class DiaryViewModel : ViewModel() {
    var weekOffset by mutableIntStateOf(0); private set
    var state by mutableStateOf<Load<WeekData>>(Load.Loading); private set
    var dashboard by mutableStateOf<Dashboard?>(null); private set

    val monday: LocalDate get() = LocalDate.now().with(DayOfWeek.MONDAY).plusWeeks(weekOffset.toLong())
    private var job: Job? = null

    init {
        load()
        viewModelScope.launch { dashboard = runCatching { Graph.repo.dashboard() }.getOrNull() }
    }

    /** Какой день открыть после смены недели (свайпом через край). Сбрасывает сам экран. */
    var pendingDay: Int? = null

    fun shift(delta: Int) { weekOffset += delta; load() }
    fun shiftWeekToDay(weekDelta: Int, landDay: Int) { pendingDay = landDay; shift(weekDelta) }
    fun goToday() { if (weekOffset != 0) { weekOffset = 0; load() } }

    /** Идёт ручное обновление (крутится кнопка). */
    var refreshing by mutableStateOf(false); private set
    /** Короткое сообщение после обновления («Обновлено» / ошибка). */
    var toast by mutableStateOf<String?>(null)

    fun refresh() {
        if (refreshing) return
        refreshing = true
        viewModelScope.launch {
            val started = System.currentTimeMillis()
            dashboard = runCatching { Graph.repo.dashboard() }.getOrNull() ?: dashboard
            val ok = loadNow(force = true)
            // крутим хотя бы полсекунды, чтобы было видно, что кнопка сработала
            val spent = System.currentTimeMillis() - started
            if (spent < 600) kotlinx.coroutines.delay(600 - spent)
            refreshing = false
            toast = if (ok) "Обновлено" else "Не удалось обновить"
            kotlinx.coroutines.delay(1800)
            toast = null
        }
    }

    private suspend fun loadNow(force: Boolean): Boolean {
        val m = monday
        val r: Load<WeekData> = try {
            Load.Ok(WeekData(Graph.repo.week(m, force), Graph.repo.types()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Load.Error(e.userMessage())
        }
        // при ошибке ручного обновления оставляем уже загруженные данные
        if (r is Load.Ok || state !is Load.Ok) state = r
        return r is Load.Ok
    }

    fun load(force: Boolean = false) {
        job?.cancel()
        if (state !is Load.Ok || force.not()) state = Load.Loading
        job = viewModelScope.launch { loadNow(force) }
    }
}

private fun greetingNow(): String = when (LocalTime.now().hour) {
    in 5..11 -> "Доброе утро"
    in 12..16 -> "Добрый день"
    in 17..22 -> "Добрый вечер"
    else -> "Доброй ночи"
}

private val junkTexts = setOf(".", "-", "—", "нет", "не задано", "не предусмотрено", "без задания")
private fun meaningful(s: String) = s.isNotBlank() && s.trim().lowercase() !in junkTexts

@Composable
fun DiaryScreen(showWeights: Boolean, greeting: Boolean = true, vm: DiaryViewModel = viewModel()) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val monday = vm.monday
    val today = LocalDate.now()
    var selected by remember(monday) {
        val landed = vm.pendingDay
        vm.pendingDay = null
        mutableIntStateOf(landed ?: if (vm.weekOffset == 0) (today.dayOfWeek.value - 1).coerceAtMost(5) else 0)
    }
    var opened by remember { mutableStateOf<Pair<Lesson, LocalDate>?>(null) }
    val uiSettings by Graph.settings.state.collectAsStateWithLifecycle()
    val compact = uiSettings.diaryCompact
    var lastToast by remember { mutableStateOf("") }
    LaunchedEffect(vm.toast) { vm.toast?.let { lastToast = it } }

    val data = (vm.state as? Load.Ok)?.value
    val days = data?.diary?.weekDays.orEmpty().associateBy { it.localDate }
    val dayCount = if (days.keys.any { it.dayOfWeek == DayOfWeek.SUNDAY }) 7 else 6
    val selectedDate = monday.plusDays(selected.toLong())
    val lessons = days[selectedDate]?.lessons.orEmpty().sortedBy { it.number }

    val subtitle = buildList {
        data?.diary?.className?.takeIf { it.isNotBlank() }?.let { add(it) }
        data?.diary?.termName?.takeIf { it.isNotBlank() }?.let { add(it) }
    }.joinToString(" · ").ifBlank { Graph.repo.userName }
    val firstName = Graph.repo.userName.split(" ").getOrNull(1) ?: Graph.repo.userName
    val title = if (greeting) greetingNow() else "Дневник"
    // Родитель видит дневник ученика: приветствие не по имени ребёнка, а «Ученик: …»
    val headerSubtitle = when {
        Graph.repo.isParent -> listOf(if (firstName.isNotBlank()) "Ученик: $firstName" else "", subtitle).filter { it.isNotBlank() }.joinToString(" · ")
        greeting -> listOf(firstName, subtitle).filter { it.isNotBlank() }.joinToString(" · ")
        else -> subtitle
    }

    // Листание дней свайпом влево/вправо, с переходом через край недели
    val dayCountNow by rememberUpdatedState(dayCount)
    val selectedNow by rememberUpdatedState(selected)
    val onSwipe by rememberUpdatedState<(Int) -> Unit> { delta ->
        val next = selectedNow + delta
        when {
            next in 0 until dayCountNow -> selected = next
            next < 0 -> vm.shiftWeekToDay(-1, 5) // прошлая неделя, суббота
            else -> vm.shiftWeekToDay(1, 0) // следующая неделя, понедельник
        }
    }
    LazyColumn(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        val threshold = 56.dp.toPx()
                        if (total <= -threshold) onSwipe(1) else if (total >= threshold) onSwipe(-1)
                    },
                ) { change, dragAmount ->
                    total += dragAmount
                    if (kotlin.math.abs(total) > 8f) change.consume()
                }
            },
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top + 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScreenHeader(title, headerSubtitle, Modifier.weight(1f))
                // Обновить: иконка крутится, пока идёт загрузка
                val spin = remember { androidx.compose.animation.core.Animatable(0f) }
                LaunchedEffect(vm.refreshing) {
                    if (vm.refreshing) {
                        while (true) {
                            spin.animateTo(spin.value + 360f, tween(700, easing = androidx.compose.animation.core.LinearEasing))
                        }
                    } else {
                        // докручиваем до целого оборота, без рывка
                        val rest = (360f - spin.value % 360f) % 360f
                        spin.animateTo(spin.value + rest, spring(dampingRatio = 0.8f, stiffness = 300f))
                    }
                }
                Box(
                    Modifier.size(44.dp).glass(CircleShape).bounceClick { vm.refresh() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Refresh, "Обновить", tint = NebulaColors.Text,
                        modifier = Modifier.graphicsLayer { rotationZ = spin.value },
                    )
                }
            }
        }

        vm.dashboard?.vacationPeriods?.minByOrNull { it.daysLeft }?.takeIf { it.daysLeft in 0..60 }?.let { p ->
            item {
                GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GradientText("${p.daysLeft}", MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "${pluralRu(p.daysLeft, "день", "дня", "дней")} ${pluralRu(p.daysLeft, "остался", "осталось", "осталось")} в ${p.typeName.ifBlank { p.name }}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = NebulaColors.TextDim,
                        )
                    }
                }
            }
        }

        item { WeekSwitcher(monday, vm.weekOffset, onPrev = { vm.shift(-1) }, onNext = { vm.shift(1) }, onToday = vm::goToday) }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(dayCount) { i ->
                    val date = monday.plusDays(i.toLong())
                    val dayData = days[date]
                    val hasMarks = dayData?.lessons?.any { l -> l.assignments.any { it.hasMark } } == true
                    DayChip(
                        date = date,
                        selected = i == selected,
                        isToday = date == today,
                        hasMarks = hasMarks,
                        modifier = Modifier.weight(1f),
                        onClick = { selected = i },
                    )
                }
            }
        }

        item {
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${selectedDate.format(WeekdayFull).capitalizeRu()}, ${selectedDate.format(DayMonth)}" +
                        if (lessons.isNotEmpty()) " · ${lessons.size} ${pluralRu(lessons.size, "урок", "урока", "уроков")}" else "",
                    style = MaterialTheme.typography.labelLarge,
                    color = NebulaColors.TextDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 6.dp),
                )
                // Компактный / обычный вид уроков
                Box(
                    Modifier
                        .size(38.dp)
                        .glass(CircleShape)
                        .bounceClick { Graph.settings.update { it.copy(diaryCompact = !it.diaryCompact) } },
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { ViewModeIcon(compact) } }
            }
        }

        when (val s = vm.state) {
            Load.Loading -> items(4) { SkeletonCard(modifier = Modifier.appear(it)) }
            is Load.Error -> item {
                MessageCard("🛰️", "Не удалось загрузить", s.message, "Повторить") { vm.load(force = true) }
            }
            is Load.Ok -> item(key = "day-content") {
                // Смена дня/недели — горизонтальный пружинный перелив, как в OriginOS
                val anim = LocalUi.current.animations
                AnimatedContent(
                    targetState = selectedDate,
                    transitionSpec = {
                        if (!anim) return@AnimatedContent EnterTransition.None.togetherWith(ExitTransition.None)
                        val dir = if (targetState > initialState) 1 else -1
                        val sp = spring(dampingRatio = 0.85f, stiffness = 320f, visibilityThreshold = IntOffset(1, 1))
                        (slideInHorizontally(sp) { it / 3 * dir } + fadeIn(tween(220, 40)))
                            .togetherWith(slideOutHorizontally(sp) { -it / 4 * dir } + fadeOut(tween(140)))
                            .using(SizeTransform(clip = false))
                    },
                    label = "day",
                ) { date ->
                    val dayLessons = days[date]?.lessons.orEmpty().sortedBy { it.number }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
                    ) {
                        if (dayLessons.isEmpty()) {
                            Box(Modifier.appear()) {
                                MessageCard(
                                    "🌙",
                                    if (date.dayOfWeek == DayOfWeek.SUNDAY) "Выходной" else "Уроков нет",
                                    "Можно отдохнуть — звёзды подождут.",
                                )
                            }
                        } else {
                            dayLessons.forEachIndexed { i, lesson ->
                                LessonCard(
                                    lesson = lesson,
                                    date = date,
                                    types = s.value.types,
                                    showWeights = showWeights,
                                    compact = compact,
                                    modifier = Modifier.appear(i),
                                    onClick = { opened = lesson to date },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Всплывашка «Обновлено» поверх экрана, не сдвигает список
    Box(Modifier.fillMaxWidth().padding(top = top + 6.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            vm.toast != null,
            enter = fadeIn(tween(160)) + androidx.compose.animation.slideInVertically(spring(dampingRatio = 0.75f, stiffness = 420f)) { -it },
            exit = fadeOut(tween(220)) + androidx.compose.animation.slideOutVertically(tween(220)) { -it / 2 },
        ) {
            Box(
                Modifier
                    .glass(CircleShape)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    (if (vm.toast == "Обновлено" || lastToast == "Обновлено") "✓ " else "") + (vm.toast ?: lastToast),
                    style = MaterialTheme.typography.labelLarge,
                    color = NebulaColors.Text,
                )
            }
        }
    }

    opened?.let { (lesson, date) ->
        val types = data?.types.orEmpty()
        LessonSheet(lesson, date, types, onDismiss = { opened = null })
    }
}

@Composable
private fun WeekSwitcher(monday: LocalDate, offset: Int, onPrev: () -> Unit, onNext: () -> Unit, onToday: () -> Unit) {
    val sunday = monday.plusDays(6)
    val label = if (monday.month == sunday.month) "${monday.dayOfMonth} – ${sunday.format(DayMonth)}"
    else "${monday.format(DayMonthShort)} – ${sunday.format(DayMonthShort)}"
    GlassBox(Modifier.fillMaxWidth(), corner = 24.dp) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).bounceClick(onClick = onPrev), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Назад", tint = NebulaColors.Text)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, style = MaterialTheme.typography.titleMedium, color = NebulaColors.Text)
                Text(
                    when (offset) {
                        0 -> "Эта неделя"; -1 -> "Прошлая неделя"; 1 -> "Следующая неделя"
                        else -> if (offset < 0) "${-offset} нед. назад" else "Через $offset нед."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = NebulaColors.TextDim,
                )
            }
            if (offset != 0) {
                Box(Modifier.padding(end = 4.dp).bounceClick(onClick = onToday)) { Pill("Сегодня", filled = true) }
            }
            Box(Modifier.size(40.dp).clip(CircleShape).bounceClick(onClick = onNext), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Вперёд", tint = NebulaColors.Text)
            }
        }
    }
}

@Composable
private fun DayChip(
    date: LocalDate,
    selected: Boolean,
    isToday: Boolean,
    hasMarks: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val accent = LocalAccent.current
    val shape = RoundedCornerShape(rounded(20.dp))
    val textColor by animateColorAsState(if (selected) accent.on else NebulaColors.Text, label = "dc")
    Column(
        modifier
            .bounceClick(0.9f, onClick = onClick)
            .then(
                if (selected) Modifier.clip(shape).background(accent.brush)
                else Modifier.glass(shape, highlight = isToday),
            )
            // Сегодня — обводка цветом акцента (видно, даже если выбран другой день)
            .then(if (isToday && !selected) Modifier.border(1.5.dp, accent.brush, shape) else Modifier)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            date.dayOfWeek.getDisplayName(TextStyle.SHORT, RU).capitalizeRu(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isToday) FontWeight.Bold else null,
            color = when {
                selected -> accent.on.copy(alpha = 0.75f)
                isToday -> accent.primary
                else -> NebulaColors.TextDim
            },
        )
        Text("${date.dayOfMonth}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = textColor)
        Box(
            Modifier
                .padding(top = 3.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(
                    when {
                        !hasMarks -> Color.Transparent
                        selected -> accent.on.copy(alpha = 0.5f)
                        else -> NebulaColors.TextFaint
                    },
                ),
        )
    }
}

@Composable
private fun LessonCard(
    lesson: Lesson,
    date: LocalDate,
    types: Map<Int, AssignmentType>,
    showWeights: Boolean,
    compact: Boolean = false,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val accent = LocalAccent.current
    val now = LocalTime.now()
    val isNow = date == LocalDate.now() && runCatching {
        now >= LocalTime.parse(lesson.startTime) && now <= LocalTime.parse(lesson.endTime)
    }.getOrDefault(false)

    val homework = lesson.assignments.filter { it.isHomework && meaningful(it.assignmentName) }
    val lessonTopic = lesson.topic()
    val marks = lesson.assignments.filter { it.hasMark }

    // Один GlassCard на оба вида: плавно меняются отступы, скругление и размер, содержимое — перекрёстно
    val sp = spring(dampingRatio = 1f, stiffness = 420f, visibilityThreshold = 0.1.dp)
    val corner by androidx.compose.animation.core.animateDpAsState(if (compact) 20.dp else 26.dp, sp, label = "lc")
    val padH by androidx.compose.animation.core.animateDpAsState(if (compact) 12.dp else 14.dp, sp, label = "lh")
    val padV by androidx.compose.animation.core.animateDpAsState(if (compact) 9.dp else 14.dp, sp, label = "lv")
    GlassCard(
        modifier
            .fillMaxWidth()
            .then(if (isNow) Modifier.border(1.5.dp, accent.brush, RoundedCornerShape(rounded(corner))) else Modifier),
        corner = corner,
        onClick = onClick,
        padding = PaddingValues(horizontal = padH, vertical = padV),
    ) {
        AnimatedContent(
            targetState = compact,
            transitionSpec = {
                fadeIn(tween(200)).togetherWith(fadeOut(tween(140)))
                    .using(SizeTransform(clip = true) { _, _ -> spring(dampingRatio = 1f, stiffness = 420f, visibilityThreshold = androidx.compose.ui.unit.IntSize(1, 1)) })
            },
            contentAlignment = Alignment.TopStart,
            label = "lessonCompact",
        ) { isCompact ->
            if (isCompact) {
                // Предмет — на одной линии с номером урока (выравнивание по базовой линии), как в обычном виде
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.width(40.dp).alignByBaseline(), horizontalAlignment = Alignment.CenterHorizontally) {
                        GradientText("${lesson.number}", MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black))
                        Text(lesson.startTime, fontSize = 10.sp, color = NebulaColors.TextDim)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f).alignByBaseline()) {
                        Text(lesson.subjectName, style = MaterialTheme.typography.titleSmall, color = NebulaColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val line = homework.firstOrNull()?.let { "ДЗ: " + it.assignmentName } ?: lessonTopic
                        line?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (homework.isNotEmpty()) NebulaColors.Text.copy(alpha = 0.8f) else NebulaColors.TextDim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (marks.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            marks.forEach { a -> MarkBadge(a.mark?.mark, a.mark?.dutyMark == true, 28.dp) }
                        }
                    }
                    if (isNow) {
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.size(8.dp).clip(CircleShape).background(accent.primary))
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.width(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        GradientText("${lesson.number}", MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black))
                        Text(lesson.startTime, style = MaterialTheme.typography.labelSmall, color = NebulaColors.TextDim)
                        Text(lesson.endTime, style = MaterialTheme.typography.labelSmall, color = NebulaColors.TextFaint)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                lesson.subjectName,
                                style = MaterialTheme.typography.titleMedium,
                                color = NebulaColors.Text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (isNow) {
                                Spacer(Modifier.width(8.dp)); Pill("сейчас", filled = true)
                            }
                        }
                        lesson.room?.takeIf { it.isNotBlank() }?.let {
                            Text("каб. $it", style = MaterialTheme.typography.labelMedium, color = NebulaColors.TextDim)
                        }
                        // Тема урока — всегда, даже если есть ДЗ или оценка за тему
                        lessonTopic?.let { t ->
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.Top) {
                                Text("Тема", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = NebulaColors.TextDim, modifier = Modifier.padding(top = 2.dp, end = 6.dp))
                                Text(
                                    t,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NebulaColors.TextDim,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        homework.forEach { hw ->
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.Top) {
                                Box(
                                    Modifier
                                        .padding(top = 2.dp)
                                        .clip(RoundedCornerShape(rounded(6.dp)))
                                        .background(accent.primary.copy(alpha = 0.18f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                ) {
                                    Text("ДЗ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accent.primary)
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    hw.assignmentName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NebulaColors.Text.copy(alpha = 0.85f),
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (marks.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
                            marks.forEach { a ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    MarkBadge(a.mark?.mark, a.mark?.dutyMark == true, 38.dp, if (showWeights) a.weight else null)
                                    types[a.typeId]?.abbr?.let {
                                        Text(it, style = MaterialTheme.typography.labelSmall, color = NebulaColors.TextFaint)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
