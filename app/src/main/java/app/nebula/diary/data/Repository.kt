package app.nebula.diary.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class Repository(private val api: SgoApi, private val session: SessionStore) {

    private val _loggedIn = MutableStateFlow(session.isLoggedIn)
    val loggedIn: StateFlow<Boolean> = _loggedIn.asStateFlow()

    /** Сообщение на экране входа (например, «сессия истекла»). */
    val loginNotice = MutableStateFlow<String?>(null)

    @Volatile private var types: Map<Int, AssignmentType> = emptyMap()
    private val weekCache = mutableMapOf<LocalDate, Diary>()

    // ---------- Сессия ----------

    /** Тихий автовход (задаётся в Graph — нужен Android-контекст для WebView). */
    var silentRelogin: (suspend () -> SilentLogin.Result?)? = null
    private val reloginMutex = Mutex()
    @Volatile private var lastRelogin = 0L

    /** Журнал диагностики (задаётся в Graph). */
    var diag: Diag? = null

    /**
     * Пробует получить новую сессию без участия пользователя:
     *  1) по refresh-токену СГО — обычный HTTP-запрос, работает и в фоне;
     *  2) скрытым браузером через сохранённый вход Госуслуг.
     */
    suspend fun tryRelogin(): Boolean = reloginMutex.withLock {
        if (System.currentTimeMillis() - lastRelogin < 60_000 && session.isLoggedIn) return@withLock true
        if (!session.canRestore) return@withLock false

        session.refreshToken?.takeIf { !session.refreshBlocked }?.let { rt ->
            val r = runCatching { api.refreshLogin(rt) }
            r.onSuccess { res ->
                session.at = res.at
                session.cookies = res.cookies
                if (!res.refreshToken.isNullOrBlank()) session.refreshToken = res.refreshToken
                diag?.log("Перевход по ключу СГО: успешно" + if (res.refreshToken != null) " (ключ обновлён)" else "")
                return@withLock markRelogged()
            }
            r.onFailure {
                val msg = it.message.orEmpty()
                diag?.log("Перевход по ключу СГО: ошибка — $msg")
                // «Вход … по логину и паролю невозможен. Используйте … Госуслуги» — сервер не пустит по ключу никогда
                if ("Госуслуг" in msg || "логину и паролю" in msg) {
                    session.refreshBlocked = true
                    diag?.log("Ключ СГО: сервер пускает только через Госуслуги — дальше держим сессию живой и входим через Госуслуги")
                }
            }
        } ?: diag?.log(if (session.refreshBlocked) "Ключ СГО запрещён сервером — вхожу через Госуслуги" else "Ключа СГО нет — пробую через Госуслуги")

        val r = runCatching { silentRelogin?.invoke() }.getOrNull()
        if (r == null) {
            diag?.log("Тихий вход через Госуслуги: не удался (нужен вход вручную)")
            return@withLock false
        }
        session.at = r.at
        session.cookies = r.cookies
        if (!r.refreshToken.isNullOrBlank()) session.refreshToken = r.refreshToken
        diag?.log("Тихий вход через Госуслуги: успешно" + if (r.refreshToken.isNullOrBlank()) ", ключа СГО нет" else ", ключ СГО получен")
        markRelogged()
    }

    /** Проверка из «Диагностики»: перевыпустить сессию по ключу СГО и убедиться, что она рабочая. */
    suspend fun testRefreshKey(): Boolean = reloginMutex.withLock {
        val rt = session.refreshToken
        if (rt.isNullOrBlank()) {
            diag?.log("Проверка ключа: ключа нет"); return@withLock false
        }
        val res = runCatching { api.refreshLogin(rt) }.getOrElse {
            diag?.log("Проверка ключа: вход по ключу не удался — ${it.message}"); return@withLock false
        }
        session.at = res.at
        session.cookies = res.cookies
        if (!res.refreshToken.isNullOrBlank()) session.refreshToken = res.refreshToken
        val ok = runCatching { api.context() }.isSuccess
        diag?.log(
            "Проверка ключа: " + (if (ok) "сессия выпущена и работает ✓" else "сессия выпущена, но запрос не прошёл ✗") +
                if (res.refreshToken.isNullOrBlank()) "" else " (ключ обновлён)",
        )
        if (ok) markRelogged()
        ok
    }

    private fun markRelogged(): Boolean {
        lastRelogin = System.currentTimeMillis()
        session.loginAt = lastRelogin
        session.lastPingOkAt = lastRelogin
        loginNotice.value = null
        _loggedIn.value = true
        return true
    }

    /** Восстановление после «сессия истекла» на экране входа. */
    suspend fun restoreSession(): Boolean = tryRelogin()

    suspend fun keepAlive() {
        if (session.isLoggedIn) runCatching { api.keepAlive() }
    }

    /**
     * Пинг для «хранителя сессии»: true — сессия жива (или восстановлена тихим входом),
     * false — умерла и восстановить не вышло, null — нет связи.
     */
    suspend fun ping(): Boolean? {
        if (!session.isLoggedIn) return if (session.canRestore && tryRelogin()) true else false
        return try {
            api.keepAlive()
            api.context() // лёгкий «настоящий» запрос — сервер точно считает сессию активной
            session.lastPingOkAt = System.currentTimeMillis()
            true
        } catch (e: SessionExpiredException) {
            diag?.log("Хранитель сессии: сервер закрыл сессию — пробую войти снова")
            if (tryRelogin()) true else { onExpired(); false }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    val canRestore: Boolean get() = session.canRestore

    suspend fun completeLogin(at: String, cookies: String, userAgent: String?, role: Int = 1, refreshToken: String? = null) {
        session.esiaRole = role
        session.at = at
        if (!refreshToken.isNullOrBlank()) session.refreshToken = refreshToken
        diag?.log("Вход через Госуслуги: успешно, ключ СГО " + if (refreshToken.isNullOrBlank()) "НЕ получен" else "получен")
        session.cookies = cookies
        if (!userAgent.isNullOrBlank()) session.userAgent = userAgent
        val ctx = api.context()
        session.schoolId = ctx.schoolId
        session.schoolName = (ctx.organization?.name?.trim('"', ' ')?.takeIf { it.isNotBlank() } ?: ctx.organizationName).orEmpty()
        val init = api.diaryInit()
        val student = init.students.getOrNull(init.currentStudentId) ?: init.students.firstOrNull()
            ?: error("В аккаунте не найден ученик")
        session.studentId = student.studentId
        session.loginAt = System.currentTimeMillis()
        session.lastPingOkAt = session.loginAt
        session.userName = student.nickName
        session.yearId = api.currentYear().id
        loginNotice.value = null
        _loggedIn.value = true
    }

    suspend fun logout() {
        api.logout()
        session.clear()
        weekCache.clear()
        _loggedIn.value = false
    }

    private fun minutesText(ms: Long): String {
        val m = ms / 60_000
        return if (m >= 60) "${m / 60} ч ${m % 60} мин" else "$m мин"
    }

    private fun onExpired() {
        // Уже отмечено (несколько запросов упали одновременно) — не дублируем запись в журнале
        if (session.at == null && !_loggedIn.value) return
        val now = System.currentTimeMillis()
        // Замер: сколько на самом деле прожила сессия и когда её последний раз удалось продлить
        if (session.loginAt > 0) {
            diag?.log(
                "Сессия прожила ${minutesText(now - session.loginAt)}" +
                    (if (session.lastPingOkAt > 0) ", последнее продление ${minutesText(now - session.lastPingOkAt)} назад" else ""),
            )
            session.loginAt = 0
        }
        diag?.log("Сессия потеряна — нужен вход вручную")
        session.expire()
        loginNotice.value = "Сессия истекла. Войдите снова — это займёт пару секунд."
        _loggedIn.value = false
    }

    /** Запрос с автоматическим тихим перевходом при истёкшей сессии. */
    private suspend fun <T> guarded(block: suspend () -> T): T =
        try {
            block()
        } catch (e: SessionExpiredException) {
            if (tryRelogin()) {
                try {
                    block()
                } catch (e2: SessionExpiredException) {
                    onExpired(); throw e2
                }
            } else {
                onExpired(); throw e
            }
        }

    // ---------- Данные ----------

    val userName get() = session.userName
    val schoolName: String
        get() = session.schoolName.let { n -> Regex("«(.+)»").find(n)?.groupValues?.get(1) ?: n }
    val className get() = session.className

    /** Вход через роль «родитель» — тексты пишем про ученика, а не на «ты». */
    val isParent: Boolean get() = session.esiaRole == 2

    suspend fun types(): Map<Int, AssignmentType> {
        if (types.isEmpty()) types = guarded { api.assignmentTypes() }.associateBy { it.id }
        return types
    }

    suspend fun week(monday: LocalDate, force: Boolean = false): Diary {
        if (!force) weekCache[monday]?.let { return it }
        val d = guarded { api.diary(monday, monday.plusDays(6)) }
        d.className?.let { if (it.isNotBlank()) session.className = it }
        weekCache[monday] = d
        return d
    }

    suspend fun dashboard(): Dashboard = guarded { api.dashboard() }

    suspend fun details(id: Long): AssignDetails = guarded { api.assignDetails(id) }

    /** Отчёт «Прогресс»: оценки периода + просроченные задания → разбор слабых мест. */
    suspend fun progress(): ProgressReport {
        val pm = periodMarks()
        val today = LocalDate.now()
        val overdue = runCatching { guarded { api.pastMandatory(today.minusDays(70), today) } }
            .getOrElse { if (it is SessionExpiredException) throw it else emptyList() }
        return ProgressAnalyzer.build(pm, overdue, parent = isParent)
    }

    /** Оценки за текущий учебный период (триместр/четверть), сгруппированные по предметам. */
    suspend fun periodMarks(): PeriodMarks {
        val today = LocalDate.now()
        val periods = runCatching { dashboard().vacationPeriods }.getOrElse {
            if (it is SessionExpiredException) throw it else emptyList()
        }
        val period = periods
            .filter { it.startDate.toLocalDate() <= today && today <= it.endDate.toLocalDate() }
            .minByOrNull { ChronoUnit.DAYS.between(it.startDate.toLocalDate(), it.endDate.toLocalDate()) }
            ?: periods.firstOrNull()

        val start = period?.startDate?.toLocalDate()
            ?: LocalDate.of(if (today.monthValue >= 9) today.year else today.year - 1, 9, 1)
        val end = minOf(period?.endDate?.toLocalDate() ?: today, today.plusDays(7))

        val diaries: List<Diary> = try {
            listOf(guarded { api.diary(start, end) })
        } catch (e: SessionExpiredException) {
            throw e
        } catch (e: Exception) {
            // запасной путь: по неделям
            val weeks = mutableListOf<Diary>()
            var monday = start.with(DayOfWeek.MONDAY)
            while (monday <= end) {
                weeks += week(monday)
                monday = monday.plusWeeks(1)
            }
            weeks
        }
        val marks = extractMarks(diaries, types())
        val subjects = marks.groupBy { it.subject }
            .map { (s, list) -> SubjectStats(s, list.sortedBy { it.date }) }
            .sortedBy { it.subject }
        return PeriodMarks(period?.name ?: "Учебный год", period?.daysLeft, subjects)
    }

    companion object {
        fun extractMarks(diaries: List<Diary>, types: Map<Int, AssignmentType>): List<MarkItem> =
            diaries.asSequence()
                .flatMap { it.weekDays }
                .flatMap { day -> day.lessons.asSequence().map { day to it } }
                .flatMap { (day, lesson) -> lesson.assignments.asSequence().filter { it.hasMark }.map { Triple(day, lesson, it) } }
                .distinctBy { it.third.id }
                .map { (day, lesson, a) ->
                    val t = types[a.typeId]
                    MarkItem(
                        assignmentId = a.id,
                        subject = lesson.subjectName.ifBlank { a.subjectName },
                        date = day.localDate,
                        mark = a.mark?.mark,
                        duty = a.mark?.dutyMark == true,
                        weight = a.weight,
                        typeAbbr = t?.abbr.orEmpty(),
                        typeName = t?.name.orEmpty(),
                        title = a.assignmentName,
                        typeId = a.typeId,
                        lessonTopic = lesson.topic().orEmpty(),
                    )
                }
                .toList()
    }
}
