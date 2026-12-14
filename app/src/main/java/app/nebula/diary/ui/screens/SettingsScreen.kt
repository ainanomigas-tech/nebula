package app.nebula.diary.ui.screens

import android.webkit.CookieManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.diary.Graph
import app.nebula.diary.data.UiSettings
import app.nebula.diary.ui.components.GlassCard
import app.nebula.diary.ui.components.MarkBadge
import app.nebula.diary.ui.components.MarkShape
import app.nebula.diary.ui.components.NebulaBackground
import app.nebula.diary.ui.components.ParticleColor
import app.nebula.diary.ui.components.ParticleStyle
import app.nebula.diary.ui.components.Pill
import app.nebula.diary.ui.components.ScreenHeader
import app.nebula.diary.ui.components.SectionLabel
import app.nebula.diary.ui.components.appear
import app.nebula.diary.ui.components.bounceClick
import app.nebula.diary.ui.components.rounded
import app.nebula.diary.ui.theme.Accents
import app.nebula.diary.ui.theme.FullTheme
import app.nebula.diary.ui.theme.LocalAccent
import app.nebula.diary.ui.theme.LocalPalette
import app.nebula.diary.ui.theme.MarkPalette
import app.nebula.diary.ui.theme.NebulaColors
import app.nebula.diary.ui.theme.paletteOf
import app.nebula.diary.work.Background
import app.nebula.diary.work.MarksWorker
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(settings: UiSettings) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = Graph.settings

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top + 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { ScreenHeader("Настройки", if (Graph.repo.isParent) "Настройте Nebula под себя" else "Сделай Nebula своей") }
        item { Box(Modifier.appear(0)) { ProfileCard() } }

        // ---------------- Тема ----------------
        item { SectionLabel("Тема") }
        item {
            GlassCard(Modifier.fillMaxWidth().appear(1)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FullTheme.entries.forEach { t ->
                        ThemeTile(t, FullTheme.of(settings.theme) == t, Modifier.weight(1f)) {
                            store.update { it.copy(theme = t.name) }
                        }
                    }
                }
            }
        }

        // ---------------- Акцент ----------------
        item { SectionLabel("Акцент") }
        item {
            GlassCard(Modifier.fillMaxWidth().appear(2), padding = PaddingValues(vertical = 16.dp)) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(Accents) { i, a ->
                        val selected = settings.accent == i
                        val ring by animateDpAsState(if (selected) 3.dp else 0.dp, label = "ring")
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.bounceClick(0.88f) { store.update { it.copy(accent = i) } },
                        ) {
                            Box(
                                Modifier
                                    .size(52.dp)
                                    .border(ring, NebulaColors.Text, CircleShape)
                                    .padding(5.dp)
                                    .clip(CircleShape)
                                    .background(a.brush),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(a.name, style = MaterialTheme.typography.labelSmall, color = if (selected) NebulaColors.Text else NebulaColors.TextDim)
                        }
                    }
                }
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Spacer(Modifier.height(10.dp))
                    ToggleRow("Окрашивать тему", "Акцент слегка проникает в фон и панели", settings.accentTint) { v ->
                        store.update { it.copy(accentTint = v) }
                    }
                    AnimatedVisibility(settings.accentTint, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                        SliderRow("Сила оттенка", settings.accentTintAmount, 0.1f..1f, "${(settings.accentTintAmount * 100).toInt()}%") { v ->
                            store.update { it.copy(accentTintAmount = v) }
                        }
                    }
                }
            }
        }

        // ---------------- Панели ----------------
        item { SectionLabel("Панели") }
        item {
            GlassCard(Modifier.fillMaxWidth().appear(3)) {
                ChoiceRow(
                    title = "Вид панелей",
                    options = listOf("Glass" to "Стекло", "Solid" to "Сплошные"),
                    selected = settings.panelStyle,
                ) { v -> store.update { it.copy(panelStyle = v) } }
                AnimatedVisibility(settings.panelStyle == "Glass", enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    Column {
                        ChoiceRow(
                            title = "Эффект стекла",
                            options = listOf("false" to "Матовое", "true" to "Жидкое"),
                            selected = settings.glassLiquid.toString(),
                        ) { v -> store.update { it.copy(glassLiquid = v.toBoolean()) } }
                        SliderRow("Сила стекла", settings.glass, 0f..1f) { v -> store.update { it.copy(glass = v) } }
                    }
                }
                SliderRow("Скругление углов", settings.cornerScale, 0.2f..1.6f, "${(settings.cornerScale * 100).toInt()}%") { v ->
                    store.update { it.copy(cornerScale = v) }
                }
                ToggleRow("Аврора", "Цветное свечение на фоне", settings.aurora) { v -> store.update { it.copy(aurora = v) } }
            }
        }

        // ---------------- Движение ----------------
        item { SectionLabel("Движение") }
        item {
            GlassCard(Modifier.fillMaxWidth().appear(4)) {
                ToggleRow("Анимации", "Пружинные переходы, каскады, «жидкий» док", settings.animations) { v ->
                    store.update { it.copy(animations = v) }
                }
            }
        }

        // ---------------- Частицы ----------------
        item { SectionLabel("Частицы") }
        item {
            GlassCard(Modifier.fillMaxWidth().appear(5), padding = PaddingValues(vertical = 16.dp)) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    ToggleRow("Живой фон", "Частицы за интерфейсом", settings.particles) { v -> store.update { it.copy(particles = v) } }
                }
                AnimatedVisibility(settings.particles, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    Column {
                        Spacer(Modifier.height(8.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(ParticleStyle.entries.toList()) { style ->
                                StyleTile(
                                    style = style,
                                    selected = ParticleStyle.of(settings.particleStyle) == style,
                                    settings = settings,
                                    onClick = { store.update { it.copy(particleStyle = style.name) } },
                                )
                            }
                        }
                        Column(Modifier.padding(horizontal = 16.dp)) {
                            Spacer(Modifier.height(10.dp))
                            ChoiceRow(
                                title = "Цвет",
                                options = ParticleColor.entries.map { it.name to it.title },
                                selected = settings.particleColor,
                            ) { v -> store.update { it.copy(particleColor = v) } }
                            SliderRow("Количество", settings.particleDensity, 0.3f..2.2f) { v -> store.update { it.copy(particleDensity = v) } }
                            SliderRow("Скорость", settings.particleSpeed, 0.2f..2.5f) { v -> store.update { it.copy(particleSpeed = v) } }
                            if (ParticleStyle.of(settings.particleStyle) == ParticleStyle.Constellation) {
                                ToggleRow("Линии созвездий", "Соединять близкие звёзды", settings.particleLinks) { v -> store.update { it.copy(particleLinks = v) } }
                            }
                            ToggleRow("Реакция на касания", "Частицы отзываются на палец", settings.particleTouch) { v -> store.update { it.copy(particleTouch = v) } }
                        }
                    }
                }
            }
        }

        // ---------------- Оценки ----------------
        item { SectionLabel("Оценки") }
        item {
            GlassCard(Modifier.fillMaxWidth().appear(6)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(5, 4, 3, 2).forEach { MarkBadge(it, size = 40.dp, weight = if (settings.showWeights) 10 else null) }
                }
                Spacer(Modifier.height(12.dp))
                ChoiceRow(
                    title = "Форма",
                    options = MarkShape.entries.map { it.name to it.title },
                    selected = settings.markShape,
                ) { v -> store.update { it.copy(markShape = v) } }
                ChoiceRow(
                    title = "Палитра",
                    options = MarkPalette.entries.map { it.name to it.title },
                    selected = settings.markPalette,
                ) { v -> store.update { it.copy(markPalette = v) } }
                ToggleRow("Показывать вес", "Маленький значок веса у оценки", settings.showWeights) { v ->
                    store.update { it.copy(showWeights = v) }
                }
            }
        }

        // ---------------- Интерфейс ----------------
        item { SectionLabel("Интерфейс") }
        item {
            GlassCard(Modifier.fillMaxWidth().appear(7)) {
                SliderRow("Размер текста", settings.fontScale, 0.85f..1.25f, "${(settings.fontScale * 100).toInt()}%") { v ->
                    store.update { it.copy(fontScale = v) }
                }
                ToggleRow("Приветствие", "«Доброе утро, …» вместо «Дневник»", settings.greeting) { v -> store.update { it.copy(greeting = v) } }
                ChoiceRow(
                    title = "Открывать при запуске",
                    options = Tab.entries.map { it.name to it.title },
                    selected = settings.startTab,
                ) { v -> store.update { it.copy(startTab = v) } }
            }
        }

        // ---------------- Уведомления ----------------
        item { SectionLabel("Уведомления") }
        item {
            GlassCard(Modifier.fillMaxWidth().appear(8)) {
                ToggleRow("Новые оценки", "Проверка каждые 30 минут", settings.notifications) { v ->
                    store.update { it.copy(notifications = v) }
                    MarksWorker.schedule(context, v)
                }
                ToggleRow(
                    "Не вылетать из аккаунта",
                    "Раз в 10 минут продлевает вход — тихое уведомление «Nebula на связи»",
                    settings.keepSession,
                ) { v ->
                    store.update { it.copy(keepSession = v) }
                    if (v) app.nebula.diary.work.SessionKeeper.start(context) else app.nebula.diary.work.SessionKeeper.stop(context)
                }
                BackgroundStatus()
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .bounceClick {
                            MarksWorker.runNow(context)
                            Toast.makeText(context, "Проверяю новые оценки…", Toast.LENGTH_SHORT).show()
                        }
                        .clip(RoundedCornerShape(rounded(16.dp)))
                        .background(NebulaColors.Overlay.copy(alpha = 0.06f))
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Проверить сейчас", style = MaterialTheme.typography.labelLarge, color = LocalAccent.current.primary)
                }
            }
        }

        // ---------------- Безопасность ----------------
        item { SectionLabel("Безопасность") }
        item { Box(Modifier.appear(9)) { PinSettingsCard() } }

        // ---------------- Диагностика ----------------
        item { SectionLabel("Диагностика") }
        item { Box(Modifier.appear(10)) { DiagnosticsCard() } }

        // ---------------- Аккаунт ----------------
        item { SectionLabel("Аккаунт") }
        item {
            GlassCard(
                Modifier.fillMaxWidth().appear(9),
                onClick = {
                    scope.launch {
                        Graph.repo.logout()
                        Graph.markCache.reset()
                        CookieManager.getInstance().removeAllCookies(null)
                        CookieManager.getInstance().flush()
                    }
                },
            ) {
                Text("Выйти", style = MaterialTheme.typography.titleMedium, color = NebulaColors.Mark2)
                Text("Сессия и кэш будут удалены с устройства", style = MaterialTheme.typography.labelMedium, color = NebulaColors.TextDim)
            }
        }

        item { Column(Modifier.appear(10)) { ResetSettingsCard() } }

        item {
            Text(
                "Nebula 0.3 · неофициальный клиент «Сетевой Город. Образование»\nДанные идут напрямую с sgo.cit73.ru и хранятся только на этом телефоне.",
                style = MaterialTheme.typography.labelSmall,
                color = NebulaColors.TextFaint,
                modifier = Modifier.padding(top = 16.dp, start = 8.dp),
            )
        }
    }
}

@Composable
private fun ProfileCard() {
    val accent = LocalAccent.current
    val name = Graph.repo.userName
    val initials = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }
    GlassCard(Modifier.fillMaxWidth(), corner = 30.dp, padding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(60.dp).clip(CircleShape).background(accent.brush),
                contentAlignment = Alignment.Center,
            ) { Text(initials.ifBlank { "N" }, color = accent.on, fontWeight = FontWeight.Black, fontSize = 22.sp) }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(name.ifBlank { "Ученик" }, style = MaterialTheme.typography.titleLarge, color = NebulaColors.Text)
                Text(
                    listOf(Graph.repo.className, Graph.repo.schoolName).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = NebulaColors.TextDim,
                    maxLines = 2,
                )
            }
        }
    }
}

/** Мини-превью полной темы. */
@Composable
private fun ThemeTile(theme: FullTheme, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = paletteOf(theme)
    val accent = LocalAccent.current
    val shape = RoundedCornerShape(rounded(18.dp))
    val bw by animateDpAsState(if (selected) 2.dp else 1.dp, label = "tb")
    Column(modifier.bounceClick(0.93f, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(shape)
                .background(p.background)
                .border(bw, if (selected) accent.primary else NebulaColors.Overlay.copy(alpha = 0.12f), shape)
                .padding(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(6.dp)).background(p.card))
                Box(Modifier.fillMaxWidth(0.7f).height(8.dp).clip(CircleShape).background(p.text.copy(alpha = 0.8f)))
                Box(Modifier.fillMaxWidth(0.45f).height(8.dp).clip(CircleShape).background(accent.primary))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(theme.title, style = MaterialTheme.typography.labelMedium, color = if (selected) NebulaColors.Text else NebulaColors.TextDim)
    }
}

@Composable
private fun StyleTile(style: ParticleStyle, selected: Boolean, settings: UiSettings, onClick: () -> Unit) {
    val accent = LocalAccent.current
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(rounded(22.dp))
    val borderW by animateDpAsState(if (selected) 2.dp else 1.dp, label = "bw")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.bounceClick(0.92f, onClick = onClick)) {
        Box(
            Modifier
                .size(width = 92.dp, height = 124.dp)
                .clip(shape)
                .background(NebulaColors.Background)
                .border(borderW, if (selected) NebulaColors.Text.copy(alpha = 0.9f) else NebulaColors.Overlay.copy(alpha = 0.12f), shape),
        ) {
            NebulaBackground(
                style = style,
                colorMode = ParticleColor.of(settings.particleColor),
                primary = accent.primary,
                secondary = accent.secondary,
                particles = true,
                amount = 1.6f,
                speed = settings.particleSpeed,
                links = settings.particleLinks,
                aurora = false,
                ink = if (palette.isLight) Color(0xFF2A2A33) else Color.White,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(style.title, style = MaterialTheme.typography.labelMedium, color = if (selected) NebulaColors.Text else NebulaColors.TextDim)
    }
}

@Composable
private fun ChoiceRow(title: String, options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = NebulaColors.Text)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (key, label) ->
                Box(Modifier.bounceClick { onSelect(key) }) { Pill(label, filled = key == selected) }
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val accent = LocalAccent.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = NebulaColors.Text)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelMedium, color = NebulaColors.TextDim)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = accent.on,
                checkedTrackColor = accent.primary,
                uncheckedThumbColor = NebulaColors.TextDim,
                uncheckedTrackColor = NebulaColors.Overlay.copy(alpha = 0.08f),
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String? = null,
    onChange: (Float) -> Unit,
) {
    val accent = LocalAccent.current
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = NebulaColors.Text, modifier = Modifier.weight(1f))
            if (valueText != null) Text(valueText, style = MaterialTheme.typography.labelLarge, color = NebulaColors.TextDim)
        }
        val colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = accent.primary,
            inactiveTrackColor = NebulaColors.Overlay.copy(alpha = 0.08f),
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = colors,
            thumb = {
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFE8E8EE))))
                        .border(1.dp, Color.Black.copy(alpha = 0.12f), CircleShape),
                )
            },
            track = { state ->
                SliderDefaults.Track(
                    sliderState = state,
                    modifier = Modifier.height(10.dp),
                    colors = colors,
                    drawStopIndicator = null,
                    thumbTrackGapSize = 0.dp,
                )
            },
        )
    }
}


/** Фоновая работа: без неё OriginOS усыпляет проверку оценок. */
@Composable
private fun BackgroundStatus() {
    val context = LocalContext.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var unrestricted by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(Background.isUnrestricted(context)) }
    // Обновляем статус, когда пользователь вернулся из системных настроек
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) unrestricted = Background.isUnrestricted(context)
        }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs) }
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (unrestricted) NebulaColors.Mark5 else NebulaColors.Mark3))
        Spacer(Modifier.width(8.dp))
        Text(
            if (unrestricted) "Работа в фоне разрешена" else "Фон ограничен — уведомления могут не приходить",
            style = MaterialTheme.typography.labelMedium,
            color = NebulaColors.TextDim,
        )
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!unrestricted) {
            Box(Modifier.bounceClick { Background.requestUnrestricted(context) }) { Pill("Разрешить фон", filled = true) }
        }
        Box(Modifier.bounceClick { Background.openAutostart(context) }) { Pill("Автозапуск vivo") }
    }
}

@Composable
private fun DiagnosticsCard() {
    val events by Graph.diag.events.collectAsStateWithLifecycle()
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val session = Graph.session
    GlassCard(Modifier.fillMaxWidth(), onClick = { open = !open }) {
        Text("Журнал входа и уведомлений", style = MaterialTheme.typography.titleMedium, color = NebulaColors.Text)
        Text(
            "Ключ СГО: " + (if (session.refreshToken.isNullOrBlank()) "нет" else "есть") +
                " · записей: ${events.size} · " + (if (Graph.repo.isParent) "нажмите" else "нажми") + ", чтобы " + (if (open) "свернуть" else "раскрыть"),
            style = MaterialTheme.typography.labelMedium,
            color = NebulaColors.TextDim,
        )
        AnimatedVisibility(open, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (events.isEmpty()) Text("Пока пусто", style = MaterialTheme.typography.bodySmall, color = NebulaColors.TextFaint)
                events.take(30).forEach {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = NebulaColors.TextDim)
                }
                Spacer(Modifier.height(6.dp))
                val diagScope = androidx.compose.runtime.rememberCoroutineScope()
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.bounceClick { diagScope.launch { Graph.repo.testRefreshKey() } }) { Pill("Проверить ключ", filled = true) }
                    Box(Modifier.bounceClick { MarksWorker.runNow(Graph.appContext) }) { Pill("Проверить оценки") }
                    Box(Modifier.bounceClick { Graph.diag.clear() }) { Pill("Очистить") }
                }
            }
        }
    }
}
