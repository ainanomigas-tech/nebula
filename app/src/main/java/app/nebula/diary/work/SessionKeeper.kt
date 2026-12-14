package app.nebula.diary.work

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.nebula.diary.Graph
import app.nebula.diary.MainActivity
import app.nebula.diary.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * «Не вылетать из аккаунта».
 *
 * Сессия Сетевого Города живёт, пока к серверу приходят запросы (как у открытого сайта).
 * Перевход по ключу на этом сервере запрещён (только Госуслуги), поэтому главное —
 * не дать сессии простаивать:
 *  • будильник Android раз в ~10 минут (срабатывает и в спящем режиме) пингует сервер;
 *  • тихая фоновая служба не даёт OriginOS выгрузить приложение;
 *  • если сессия всё-таки умерла — сразу пробуем тихий вход через Госуслуги, пока их cookie ещё живы.
 */
object SessionKeeper {
    private const val INTERVAL_MS = 10 * 60_000L
    private const val REQ = 4207
    const val CH_KEEP = "keep"
    private const val NOTIF_ID = 77

    fun enabled() = Graph.settings.state.value.keepSession && Graph.session.canRestore

    /** Включить/обновить: будильник + служба. Вызывать, когда приложение на экране. */
    fun start(context: Context) {
        Graph.init(context)
        if (!enabled()) { stop(context); return }
        scheduleNext(context)
        runCatching { ContextCompat.startForegroundService(context, Intent(context, KeeperService::class.java)) }
            .onFailure { Graph.diag.log("Хранитель сессии: служба не запустилась — ${it.javaClass.simpleName}") }
    }

    fun stop(context: Context) {
        alarm(context).cancel(pending(context))
        context.stopService(Intent(context, KeeperService::class.java))
    }

    fun scheduleNext(context: Context) {
        val at = SystemClock.elapsedRealtime() + INTERVAL_MS
        // Неточный, но «разрешённый в простое» будильник: не требует особых разрешений и будит телефон в Doze
        alarm(context).setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pending(context))
    }

    private fun alarm(context: Context) = context.getSystemService(AlarmManager::class.java)

    private fun pending(context: Context) = PendingIntent.getBroadcast(
        context, REQ, Intent(context, KeepAliveReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    @Volatile private var lastLogAt = 0L
    @Volatile private var fails = 0

    /** Один пинг: продлить сессию, а если умерла — тихо войти снова. */
    suspend fun tick(context: Context) {
        Graph.init(context)
        if (!enabled()) return
        val repo = Graph.repo
        when (withTimeoutOrNull(45_000) { repo.ping() }) {
            true -> {
                fails = 0
                // в журнал — не чаще раза в 2 часа, чтобы не забивать его
                val now = System.currentTimeMillis()
                if (now - lastLogAt > 2 * 3600_000L) {
                    lastLogAt = now
                    Graph.diag.log("Хранитель сессии: сессия жива ✓")
                }
            }
            false -> {
                Graph.diag.log("Хранитель сессии: сессия истекла и тихий вход не удался")
                Notifications.showSessionExpired(context)
            }
            null -> {
                fails++
                if (fails == 3) Graph.diag.log("Хранитель сессии: нет связи с сервером (3 попытки подряд)")
            }
        }
    }

    fun buildNotification(context: Context): Notification {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_KEEP, "Сохранение входа", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Тихое уведомление, пока Nebula держит вход в Сетевой Город. Можно скрыть в настройках канала."
                setShowBadge(false)
            },
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CH_KEEP)
            .setSmallIcon(R.drawable.ic_stat_mark)
            .setContentTitle("Nebula на связи")
            .setContentText("Вход в Сетевой Город сохраняется")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(open)
            .build()
    }

    const val NOTIFICATION_ID = NOTIF_ID
}

/** Будильник: пинг сервера и следующий будильник. */
class KeepAliveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                SessionKeeper.tick(context.applicationContext)
            } finally {
                if (SessionKeeper.enabled()) SessionKeeper.scheduleNext(context.applicationContext)
                pending.finish()
            }
        }
    }
}

/** Тихая служба переднего плана — держит процесс живым, чтобы будильники доходили (OriginOS выгружает фон). */
class KeeperService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = SessionKeeper.buildNotification(this)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(SessionKeeper.NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(SessionKeeper.NOTIFICATION_ID, n)
        }
        Graph.init(this)
        if (!SessionKeeper.enabled()) {
            stopSelf(); return START_NOT_STICKY
        }
        SessionKeeper.scheduleNext(this)
        // сразу один пинг — после перезапуска службы
        scope.launch { SessionKeeper.tick(applicationContext) }
        return START_STICKY
    }

    /** Смахнули Nebula из недавних: процесс живёт ради службы, но код при следующем открытии нужен. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        Graph.init(this)
        Graph.lockIfPin()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        super.onDestroy()
    }
}
