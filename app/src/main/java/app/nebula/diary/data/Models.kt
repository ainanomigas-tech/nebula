package app.nebula.diary.data

import kotlinx.serialization.Serializable
import java.time.LocalDate

// ---------- Ответы /webapi (формат проверен на sgo.cit73.ru v5.59.1) ----------

@Serializable
data class NamedRef(val id: Long = 0, val name: String = "")

@Serializable
data class SgoContext(
    val userId: Int = 0,
    val schoolId: Int = 0,
    val schoolYearId: Int = 0,
    val organizationName: String? = null,
    val organization: NamedRef? = null,
    val user: NamedRef? = null,
)

@Serializable
data class Student(val studentId: Int, val nickName: String = "")

@Serializable
data class DiaryInit(
    val students: List<Student> = emptyList(),
    val currentStudentId: Int = 0,
    val maxMark: Int = 5,
    val weight: Boolean = true,
)

@Serializable
data class SchoolYear(val id: Int, val name: String = "", val startDate: String? = null, val endDate: String? = null)

@Serializable
data class Diary(
    val weekStart: String = "",
    val weekEnd: String = "",
    val weekDays: List<WeekDay> = emptyList(),
    val termName: String? = null,
    val className: String? = null,
)

@Serializable
data class WeekDay(val date: String, val lessons: List<Lesson> = emptyList()) {
    val localDate: LocalDate get() = date.toLocalDate()
}

@Serializable
data class Lesson(
    val classmeetingId: Long = 0,
    val day: String = "",
    val number: Int = 0,
    val room: String? = null,
    val startTime: String = "",
    val endTime: String = "",
    val subjectName: String = "",
    val isDistanceLesson: Boolean = false,
    val assignments: List<Assignment> = emptyList(),
)

@Serializable
data class Assignment(
    val id: Long,
    val typeId: Int = 0,
    val assignmentName: String = "",
    val weight: Int = 10,
    val dueDate: String = "",
    val subjectName: String = "",
    val modifyDate: String? = null,
    val issueClassMeetingId: Long? = null,
    val mark: Mark? = null,
) {
    val isHomework: Boolean get() = typeId == TYPE_HOMEWORK
    val hasMark: Boolean get() = mark?.mark != null || mark?.dutyMark == true
}

@Serializable
data class Mark(
    val mark: Int? = null,
    val dutyMark: Boolean = false,
    val resultScore: Double? = null,
    val modifyDate: String? = null,
)

@Serializable
data class AssignmentType(val id: Int, val name: String = "", val abbr: String = "")

@Serializable
data class AssignDetails(
    val id: Long,
    val assignmentName: String = "",
    val description: String? = null,
    val weight: Int = 0,
    val teachers: List<NamedRef> = emptyList(),
    val markStats: List<MarkStat> = emptyList(),
    val averageMark: Double? = null,
)

@Serializable
data class MarkStat(val mark: Int, val count: Int = 0, val percentage: Int = 0)

@Serializable
data class Dashboard(val vacationPeriods: List<StudyPeriod> = emptyList())

@Serializable
data class StudyPeriod(
    val name: String,
    val typeName: String = "",
    val startDate: String,
    val endDate: String,
    val daysLeft: Int = 0,
)

const val TYPE_HOMEWORK = 3

fun String.toLocalDate(): LocalDate = LocalDate.parse(take(10))

// ---------- Модели приложения ----------

data class MarkItem(
    val assignmentId: Long,
    val subject: String,
    val date: LocalDate,
    val mark: Int?,
    val duty: Boolean,
    val weight: Int,
    val typeAbbr: String,
    val typeName: String,
    val title: String,
    val typeId: Int = 0,
    /** Тема урока, на котором поставлена оценка (может быть пустой). */
    val lessonTopic: String = "",
) {
    /** Ключ для поиска новых оценок в фоне. */
    val key: String get() = "$assignmentId:${mark ?: "d"}:$duty"

    /** Что именно оценивали: своё название задания, а для ДЗ и пустых названий — тема урока. */
    val topic: String
        get() = when {
            typeId != TYPE_HOMEWORK && isMeaningfulText(title) -> title
            lessonTopic.isNotBlank() -> lessonTopic
            isMeaningfulText(title) -> title
            else -> ""
        }

    val isBad: Boolean get() = duty || (mark != null && mark <= 3)
    val isControl: Boolean get() = typeId in CONTROL_TYPES
}

/** Контрольные, тематические, диктанты, тесты, ДКР — «тяжёлые» работы. */
val CONTROL_TYPES = setOf(2, 4, 8, 14, 15, 16)
const val TYPE_LESSON_ANSWER = 10
const val TYPE_THEME_WORK = 2

private val junkTexts = setOf(
    ".", "-", "—", "нет", "не задано", "не задано.", "не предусмотрено", "без задания",
    "задание выдано на уроке", "выдано на уроке", "задание на уроке", "задано на уроке", "см. в классе", "в классе",
)

/** Текст задания не пустышка вроде «.» или «не предусмотрено». */
fun isMeaningfulText(s: String?): Boolean = !s.isNullOrBlank() && s.trim().trimEnd('.').lowercase() !in junkTexts && s.trim().lowercase() !in junkTexts

/**
 * Тема урока. Отдельного поля в СГО нет: тему пишут в задании «Ответ на уроке» или
 * «Тематическая работа», а если их нет — в любом другом классном (не домашнем) задании.
 */
fun Lesson.topic(): String? {
    val byType = assignments.firstOrNull { (it.typeId == TYPE_LESSON_ANSWER || it.typeId == TYPE_THEME_WORK) && isMeaningfulText(it.assignmentName) }
    if (byType != null) return byType.assignmentName.trim()
    return assignments.firstOrNull { !it.isHomework && isMeaningfulText(it.assignmentName) }?.assignmentName?.trim()
}

data class SubjectStats(
    val subject: String,
    val marks: List<MarkItem>,
) {
    private val graded = marks.filter { it.mark != null }
    val weightSum: Int = graded.sumOf { it.weight.coerceAtLeast(1) }
    val average: Double? =
        if (weightSum == 0) null else graded.sumOf { it.mark!! * it.weight.coerceAtLeast(1) }.toDouble() / weightSum

    /** Сколько пятёрок (вес 10) нужно до следующего порога округления. */
    val fivesToNext: Pair<Double, Int>?
        get() {
            val avg = average ?: return null
            val target = listOf(2.5, 3.5, 4.5).firstOrNull { avg < it } ?: return null
            val s = graded.sumOf { it.mark!! * it.weight.coerceAtLeast(1) }.toDouble()
            val n = kotlin.math.ceil((target * weightSum - s) / (10 * (5 - target))).toInt().coerceAtLeast(1)
            return target to n
        }
}

data class PeriodMarks(
    val periodName: String,
    val daysLeft: Int?,
    val subjects: List<SubjectStats>,
) {
    val all: List<MarkItem> get() = subjects.flatMap { it.marks }
    val overall: Double?
        get() = subjects.mapNotNull { it.average }.takeIf { it.isNotEmpty() }?.average()
}
