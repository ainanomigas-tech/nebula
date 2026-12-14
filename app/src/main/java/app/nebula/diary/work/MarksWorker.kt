package app.nebula.diary.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.nebula.diary.Graph
import app.nebula.diary.data.Repository
import app.nebula.diary.data.SessionExpiredException
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Раз в 30 минут проверяет дневник за прошлую и текущую неделю и уведомляет о новых оценках. */
class MarksWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        Graph.init(applicationContext)
        // если OriginOS выгрузил хранителя сессии — поднимаем снова (служба + будильник)
        if (SessionKeeper.enabled()) runCatching { SessionKeeper.start(applicationContext) }
        if (!Graph.session.isLoggedIn && !Graph.repo.tryRelogin()) {
            Graph.diag.log("Фон: проверка пропущена — нет сессии")
            return Result.success()
        }
        return try {
            Graph.repo.keepAlive()
            val monday = LocalDate.now().with(DayOfWeek.MONDAY)
            val repo = Graph.repo
            val diaries = listOf(repo.week(monday.minusWeeks(1), force = true), repo.week(monday, force = true))
            val marks = Repository.extractMarks(diaries, repo.types())
            val fresh = Graph.markCache.diff(marks)
            Notifications.showMarks(applicationContext, fresh)
            Graph.diag.log("Фон: проверено ${marks.size} оценок, новых — ${fresh.size}")
            Result.success()
        } catch (e: SessionExpiredException) {
            Graph.diag.log("Фон: сессия истекла, перевход не удался")
            Notifications.showSessionExpired(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Graph.diag.log("Фон: ошибка — ${e.message}")
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val PERIODIC = "nebula-marks"
        private const val NOW = "nebula-marks-now"

        private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(PERIODIC); return
            }
            val req = PeriodicWorkRequestBuilder<MarksWorker>(30, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun runNow(context: Context) {
            val req = OneTimeWorkRequestBuilder<MarksWorker>().setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, req)
        }
    }
}
