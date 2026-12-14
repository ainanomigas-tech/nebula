package app.nebula.diary.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Журнал диагностики: вход, перевход, фоновые проверки оценок.
 * Хранится только на телефоне, показывается в «Настройки → Диагностика».
 * Токены и личные данные сюда не пишутся.
 */
class Diag(context: Context) {
    private val prefs = context.getSharedPreferences("diag", Context.MODE_PRIVATE)
    /** Копия журнала в папке приложения (Android/data/…/files/diag.log) — для разбора проблем по USB. */
    private val mirror = runCatching { java.io.File(context.getExternalFilesDir(null), "diag.log") }.getOrNull()
    private val fmt = DateTimeFormatter.ofPattern("dd.MM HH:mm:ss")
    private val _events = MutableStateFlow(load())
    val events: StateFlow<List<String>> = _events.asStateFlow()

    init { writeMirror(_events.value) }

    private fun writeMirror(list: List<String>) {
        runCatching { mirror?.writeText(list.joinToString("\n")) }
    }

    private fun load(): List<String> =
        prefs.getString("log", "").orEmpty().split('\n').filter { it.isNotBlank() }

    @Synchronized
    fun log(message: String) {
        val line = "${LocalDateTime.now().format(fmt)}  $message"
        val list = (listOf(line) + _events.value).take(200)
        prefs.edit { putString("log", list.joinToString("\n")) }
        _events.value = list
        writeMirror(list)
    }

    fun clear() {
        prefs.edit { remove("log") }
        _events.value = emptyList()
    }
}
