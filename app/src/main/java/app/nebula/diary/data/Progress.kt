package app.nebula.diary.data

import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Насколько срочно нужно заняться предметом. */
enum class Risk(val title: String) { Urgent("Срочно"), Improve("Подтянуть"), Good("В порядке") }

data class Advice(val text: String, val strong: Boolean = false)

data class SubjectProgress(
    val subject: String,
    val stats: SubjectStats,
    val risk: Risk,
    /** Двойки, тройки и долги — свежие сверху. */
    val bad: List<MarkItem>,
    /** Разница «последние оценки − средний»: > 0 растёт, < 0 падает. */
    val trend: Double?,
    val advice: List<Advice>,
    /** Темы, за которые были плохие оценки. */
    val weakTopics: List<String>,
)

data class ProgressReport(
    val periodName: String,
    val daysLeft: Int?,
    val overall: Double?,
    val overallTrend: Double?,
    val subjects: List<SubjectProgress>,
    val overdue: List<Assignment>,
    val count1: Int,
    val count2: Int,
    val count3: Int,
    val dutyCount: Int,
) {
    val urgent: List<SubjectProgress> get() = subjects.filter { it.risk == Risk.Urgent }
    val improve: List<SubjectProgress> get() = subjects.filter { it.risk == Risk.Improve }
    val strong: List<SubjectProgress> get() = subjects.filter { it.risk == Risk.Good && (it.stats.average ?: 0.0) >= 4.5 }
}

/**
 * Разбор успеваемости по правилам — только из реальных оценок СГО, без выдумок:
 * где двойки и тройки, за какие темы, что падает, сколько пятёрок нужно до следующей оценки.
 */
object ProgressAnalyzer {
    private val ru = Locale("ru")
    private val dm = DateTimeFormatter.ofPattern("d MMM", ru)

    fun build(pm: PeriodMarks, overdue: List<Assignment>, parent: Boolean = false): ProgressReport {
        val subjects = pm.subjects.map { analyze(it, parent) }
            .sortedWith(compareBy<SubjectProgress> { it.risk.ordinal }.thenBy { it.stats.average ?: 9.0 })
        val all = pm.all
        val graded = all.filter { it.mark != null }.sortedBy { it.date }
        return ProgressReport(
            periodName = pm.periodName,
            daysLeft = pm.daysLeft,
            overall = pm.overall,
            overallTrend = trendOf(graded, pm.overall, last = 5),
            subjects = subjects,
            overdue = overdue.filter { isMeaningfulText(it.assignmentName) || it.subjectName.isNotBlank() },
            count1 = all.count { it.mark != null && it.mark <= 1 },
            count2 = all.count { it.mark == 2 },
            count3 = all.count { it.mark == 3 },
            dutyCount = all.count { it.duty },
        )
    }

    private fun trendOf(sorted: List<MarkItem>, avg: Double?, last: Int): Double? {
        if (avg == null || sorted.size < last + 1) return null
        val recent = sorted.takeLast(last).mapNotNull { it.mark }
        if (recent.isEmpty()) return null
        return recent.average() - avg
    }

    /**
     * [p] — читает родитель: советы про ученика («ученику стоит…»), а не на «ты».
     */
    private fun analyze(st: SubjectStats, p: Boolean): SubjectProgress {
        fun v(student: String, parent: String) = if (p) parent else student
        val sorted = st.marks.sortedBy { it.date }
        val graded = sorted.filter { it.mark != null }
        val avg = st.average
        val twos = graded.filter { it.mark!! <= 2 }
        val threes = graded.filter { it.mark == 3 }
        val duty = sorted.filter { it.duty }
        val bad = sorted.filter { it.isBad }.sortedByDescending { it.date }
        val trend = if (graded.size >= 4) trendOf(graded, avg, last = 3) else null
        val lastMark = graded.lastOrNull()?.mark

        val risk = when {
            duty.isNotEmpty() -> Risk.Urgent
            avg != null && avg < 3.5 -> Risk.Urgent
            twos.isNotEmpty() && (avg ?: 5.0) < 4.0 -> Risk.Urgent
            avg != null && avg < 4.5 -> Risk.Improve
            twos.isNotEmpty() -> Risk.Improve
            trend != null && trend <= -0.6 -> Risk.Improve
            lastMark != null && lastMark <= 3 -> Risk.Improve
            else -> Risk.Good
        }

        val advice = mutableListOf<Advice>()

        // 1. Долги — самое срочное
        duty.take(3).forEach { m ->
            advice += Advice(
                "Не сдано: «${m.topic.ifBlank { m.typeName.ifBlank { "задание" } }}» (${m.date.format(dm)}). " +
                    v("Сдай как можно скорее", "Ученику нужно сдать это как можно скорее") + " — пока висит долг, он портит итог.",
                strong = true,
            )
        }

        // 2. Двойки: что именно разобрать и пересдать
        twos.sortedByDescending { it.date }.take(3).forEach { m ->
            val what = m.topic.ifBlank { "эту работу" }
            val type = m.typeName.ifBlank { "работа" }.lowercase(ru)
            val tail = if (m.isControl || m.weight >= 20) {
                " Это $type с весом ${m.weight} — пересдача поднимет средний сильнее всего."
            } else {
                " " + v("Попроси учителя пересдать или исправить.", "Стоит договориться с учителем о пересдаче.")
            }
            val word = if ((m.mark ?: 2) <= 1) "Единица" else "Двойка"
            advice += Advice("$word за «$what» ($type, ${m.date.format(dm)}). " + v("Разбери тему заново.", "Ученику стоит разобрать тему заново.") + tail, strong = true)
        }

        // 3. Сколько пятёрок до следующей оценки
        st.fivesToNext?.let { (target, n) ->
            val grade = when {
                target >= 4.5 -> 5
                target >= 3.5 -> 4
                else -> 3
            }
            advice += Advice(
                "До «$grade» в итоге: средний должен стать ${fmt(target)}. Нужно ещё $n ${plural(n, "пятёрка", "пятёрки", "пятёрок")} за обычные работы (вес 10).",
            )
        }

        // 4. Оценки падают
        if (trend != null && trend <= -0.5 && graded.size >= 4) {
            val recentTopics = graded.takeLast(3).mapNotNull { it.topic.takeIf(String::isNotBlank) }.distinct()
            advice += Advice(
                "Оценки снижаются: последние в среднем на ${fmt(abs(trend))} " + v("ниже твоего среднего.", "ниже среднего по предмету.") +
                    if (recentTopics.isNotEmpty()) " " + v("Повтори", "Ученику стоит повторить") + " последние темы: ${recentTopics.joinToString("; ") { "«$it»" }}." else "",
            )
        }

        // 5. Повторяющиеся тройки по типу работы
        val threesByType = threes.groupBy { it.typeId }
        threesByType[TYPE_LESSON_ANSWER]?.takeIf { it.size >= 2 }?.let {
            advice += Advice("${it.size} ${plural(it.size, "тройка", "тройки", "троек")} за ответы на уроке — " + v("перечитывай параграф перед уроком и готовь устный ответ.", "ученику стоит перечитывать параграф перед уроком и готовить устный ответ."))
        }
        threesByType[TYPE_HOMEWORK]?.takeIf { it.size >= 2 }?.let {
            advice += Advice("${it.size} ${plural(it.size, "тройка", "тройки", "троек")} за домашние задания — " + v("делай ДЗ подробнее и проверяй перед сдачей.", "ученику стоит делать ДЗ подробнее и проверять перед сдачей."))
        }
        val controlThrees = threes.filter { it.isControl }
        if (controlThrees.size >= 2) {
            advice += Advice(
                "Тройки за контрольные (${controlThrees.size}) — перед следующей контрольной " +
                    v("реши пробные задания по теме и спроси, что будет на проверке.", "ученику стоит решить пробные задания по теме и узнать у учителя, что будет на проверке."),
            )
        }

        // 6. Мало оценок — каждая весит много
        if (graded.size in 1..2 && risk != Risk.Good) {
            advice += Advice("Пока всего ${graded.size} ${plural(graded.size, "оценка", "оценки", "оценок")} — одна плохая сильно тянет средний. " + v("Постарайся ответить на ближайших уроках.", "Ученику стоит постараться ответить на ближайших уроках."))
        }

        if (advice.isEmpty() && risk != Risk.Good) {
            advice += Advice(v("Держи темп", "Ученику стоит держать темп") + ": ещё пара четвёрок и пятёрок закрепят результат.")
        }

        val weakTopics = bad.mapNotNull { it.topic.takeIf(String::isNotBlank) }.distinct()
        return SubjectProgress(st.subject, st, risk, bad, trend, advice, weakTopics)
    }

    private fun fmt(d: Double) = String.format(ru, "%.2f", d).trimEnd('0').trimEnd(',')

    private fun plural(n: Int, one: String, few: String, many: String): String {
        val m10 = n % 10
        val m100 = n % 100
        return when {
            m10 == 1 && m100 != 11 -> one
            m10 in 2..4 && m100 !in 12..14 -> few
            else -> many
        }
    }
}
