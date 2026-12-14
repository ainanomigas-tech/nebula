package app.nebula.diary.ui.screens

import java.time.format.DateTimeFormatter
import java.util.Locale

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
    data class Error(val message: String) : Load<Nothing>
}

val RU: Locale = Locale("ru")
val DayMonth: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", RU)
val DayMonthShort: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", RU)
val WeekdayFull: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE", RU)

fun String.capitalizeRu(): String = replaceFirstChar { if (it.isLowerCase()) it.titlecase(RU) else it.toString() }

fun Throwable.userMessage(): String = when (this) {
    is java.net.UnknownHostException -> "Нет подключения к интернету"
    is java.net.SocketTimeoutException -> "Сервер долго не отвечает"
    else -> message ?: "Что-то пошло не так"
}
