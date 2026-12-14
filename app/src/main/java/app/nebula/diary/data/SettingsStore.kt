package app.nebula.diary.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UiSettings(
    val accent: Int = 0,
    val particles: Boolean = true,
    val particleStyle: String = "Constellation",
    val particleColor: String = "White",
    val particleDensity: Float = 1f,
    val particleSpeed: Float = 1f,
    val particleLinks: Boolean = true,
    val particleTouch: Boolean = true,
    val aurora: Boolean = false,
    val glass: Float = 0.6f,
    val notifications: Boolean = true,
    val showWeights: Boolean = true,
    val theme: String = "Black",
    val accentTint: Boolean = false,
    val accentTintAmount: Float = 0.5f,
    val panelStyle: String = "Glass",
    val glassLiquid: Boolean = false,
    val cornerScale: Float = 1f,
    val animations: Boolean = true,
    val fontScale: Float = 1f,
    val markShape: String = "Tile",
    val markPalette: String = "Classic",
    val greeting: Boolean = true,
    val startTab: String = "Diary",
    val marksCompact: Boolean = true,
    val diaryCompact: Boolean = false,
    /** Не вылетать из аккаунта: пинговать сервер раз в 10 минут (тихое уведомление). */
    val keepSession: Boolean = true,
)

class SettingsStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("ui_settings", Context.MODE_PRIVATE)
    private val backupPrefs = context.getSharedPreferences("ui_settings_backup", Context.MODE_PRIVATE)

    /** Есть сохранённая копия настроек (сделана перед последним сбросом). */
    val hasBackup: Boolean get() = backupPrefs.getString("json", null) != null

    /**
     * Сброс к настройкам по умолчанию. Перед сбросом текущие настройки сохраняются:
     * внутри приложения (для «Вернуть прежние») и JSON-файлом в папке приложения
     * Android/data/app.nebula.diary/files/backup/.
     */
    fun resetToDefaults(): java.io.File? {
        // сохраняем то, что видит пользователь (включая значения по умолчанию)
        update { it }
        val json = org.json.JSONObject()
        prefs.all.forEach { (k, v) -> json.put(k, v) }
        backupPrefs.edit { putString("json", json.toString()); putLong("at", System.currentTimeMillis()) }
        val file = runCatching {
            val dir = java.io.File(context.getExternalFilesDir(null), "backup").apply { mkdirs() }
            val stamp = java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm", java.util.Locale.US).format(java.util.Date())
            java.io.File(dir, "nebula-settings-$stamp.json").apply { writeText(json.toString(2)) }
        }.getOrNull()
        prefs.edit { clear() }
        _state.value = UiSettings()
        update { it }
        return file
    }

    private val floatKeys = setOf("particleDensity", "particleSpeed", "glass", "accentTintAmount", "cornerScale", "fontScale")

    /** Вернуть настройки, сохранённые перед последним сбросом. */
    fun restoreBackup(): Boolean {
        val raw = backupPrefs.getString("json", null) ?: return false
        val json = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: return false
        prefs.edit {
            clear()
            json.keys().forEach { k ->
                val v = json.get(k)
                // JSON теряет тип числа (1.0 → 1), поэтому дробные ключи восстанавливаем явно
                if (k in floatKeys && v is Number) { putFloat(k, v.toFloat()); return@forEach }
                when (v) {
                    is Boolean -> putBoolean(k, v)
                    is Int -> putInt(k, v)
                    is Long -> putLong(k, v)
                    is Double -> putFloat(k, v.toFloat())
                    is Float -> putFloat(k, v)
                    is String -> putString(k, v)
                }
            }
        }
        _state.value = load()
        return true
    }

    private val _state = MutableStateFlow(load())
    val state: StateFlow<UiSettings> = _state.asStateFlow()

    init { writeMirror() }

    /** Текущие настройки JSON-файлом в папке приложения (Android/data/…/files/settings-current.json). */
    private fun writeMirror() {
        runCatching {
            val json = org.json.JSONObject()
            prefs.all.forEach { (k, v) -> json.put(k, v) }
            java.io.File(context.getExternalFilesDir(null), "settings-current.json").writeText(json.toString(2))
        }
    }

    private fun load(): UiSettings {
        val def = UiSettings()
        return UiSettings(
            accent = prefs.getInt("accent", def.accent),
            particles = prefs.getBoolean("particles", def.particles),
            particleStyle = prefs.getString("particleStyle", def.particleStyle) ?: def.particleStyle,
            particleColor = prefs.getString("particleColor", def.particleColor) ?: def.particleColor,
            particleDensity = prefs.getFloat("particleDensity", def.particleDensity),
            particleSpeed = prefs.getFloat("particleSpeed", def.particleSpeed),
            particleLinks = prefs.getBoolean("particleLinks", def.particleLinks),
            particleTouch = prefs.getBoolean("particleTouch", def.particleTouch),
            aurora = prefs.getBoolean("aurora2", def.aurora),
            glass = prefs.getFloat("glass", def.glass),
            notifications = prefs.getBoolean("notifications", def.notifications),
            showWeights = prefs.getBoolean("showWeights", def.showWeights),
            theme = prefs.getString("theme", def.theme) ?: def.theme,
            accentTint = prefs.getBoolean("accentTint", def.accentTint),
            accentTintAmount = prefs.getFloat("accentTintAmount", def.accentTintAmount),
            panelStyle = prefs.getString("panelStyle", def.panelStyle) ?: def.panelStyle,
            glassLiquid = prefs.getBoolean("glassLiquid", def.glassLiquid),
            cornerScale = prefs.getFloat("cornerScale", def.cornerScale),
            animations = prefs.getBoolean("animations", def.animations),
            fontScale = prefs.getFloat("fontScale", def.fontScale),
            markShape = prefs.getString("markShape", def.markShape) ?: def.markShape,
            markPalette = prefs.getString("markPalette", def.markPalette) ?: def.markPalette,
            greeting = prefs.getBoolean("greeting", def.greeting),
            startTab = prefs.getString("startTab", def.startTab) ?: def.startTab,
            marksCompact = prefs.getBoolean("marksCompact", def.marksCompact),
            diaryCompact = prefs.getBoolean("diaryCompact", def.diaryCompact),
            keepSession = prefs.getBoolean("keepSession", def.keepSession),
        )
    }

    fun update(change: (UiSettings) -> UiSettings) {
        val s = change(_state.value)
        prefs.edit {
            putInt("accent", s.accent)
            putBoolean("particles", s.particles)
            putString("particleStyle", s.particleStyle)
            putString("particleColor", s.particleColor)
            putFloat("particleDensity", s.particleDensity)
            putFloat("particleSpeed", s.particleSpeed)
            putBoolean("particleLinks", s.particleLinks)
            putBoolean("particleTouch", s.particleTouch)
            putBoolean("aurora2", s.aurora)
            putFloat("glass", s.glass)
            putBoolean("notifications", s.notifications)
            putBoolean("showWeights", s.showWeights)
            putString("theme", s.theme)
            putBoolean("accentTint", s.accentTint)
            putFloat("accentTintAmount", s.accentTintAmount)
            putString("panelStyle", s.panelStyle)
            putBoolean("glassLiquid", s.glassLiquid)
            putFloat("cornerScale", s.cornerScale)
            putBoolean("animations", s.animations)
            putFloat("fontScale", s.fontScale)
            putString("markShape", s.markShape)
            putString("markPalette", s.markPalette)
            putBoolean("greeting", s.greeting)
            putString("startTab", s.startTab)
            putBoolean("marksCompact", s.marksCompact)
            putBoolean("diaryCompact", s.diaryCompact)
            putBoolean("keepSession", s.keepSession)
        }
        _state.value = s
        writeMirror()
    }
}

/** Уже известные оценки — чтобы уведомлять только о новых. */
class MarkCache(context: Context) {
    private val prefs = context.getSharedPreferences("mark_cache", Context.MODE_PRIVATE)

    /** Возвращает новые оценки и запоминает текущий набор. Первый запуск — без уведомлений. */
    fun diff(current: List<MarkItem>): List<MarkItem> {
        val known = prefs.getStringSet("known", emptySet()).orEmpty()
        val initialized = prefs.getBoolean("initialized", false)
        val fresh = if (initialized) current.filter { it.key !in known } else emptyList()
        val merged = (known + current.map { it.key }).toList().takeLast(3000).toSet()
        prefs.edit {
            putStringSet("known", merged)
            putBoolean("initialized", true)
        }
        return fresh
    }

    fun reset() = prefs.edit { clear() }
}
