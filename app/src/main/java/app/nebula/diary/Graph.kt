package app.nebula.diary

import android.app.Application
import android.content.Context
import kotlinx.coroutines.launch
import app.nebula.diary.data.Diag
import app.nebula.diary.data.MarkCache
import app.nebula.diary.data.Pin
import app.nebula.diary.data.Repository
import app.nebula.diary.data.SessionStore
import app.nebula.diary.data.SettingsStore
import app.nebula.diary.data.SilentLogin
import app.nebula.diary.data.SgoApi
import app.nebula.diary.work.MarksWorker
import app.nebula.diary.work.Notifications

/** Простой контейнер зависимостей. */
object Graph {
    lateinit var session: SessionStore; private set
    lateinit var api: SgoApi; private set
    lateinit var repo: Repository; private set
    lateinit var settings: SettingsStore; private set
    lateinit var markCache: MarkCache; private set
    lateinit var diag: Diag; private set
    lateinit var appContext: Context; private set

    /** Куда перейти по нажатию на уведомление: "marks" и т.п. */
    val navRequest = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** Экран блокировки кодом. */
    val locked = kotlinx.coroutines.flow.MutableStateFlow(false)
    @Volatile var backgroundAt = 0L

    /** Сколько можно провести в фоне без повторного ввода кода. */
    const val PIN_GRACE_MS = 7 * 60_000L

    /** Заблокировать кодом, если он включён и есть профиль. */
    fun lockIfPin() {
        if (Pin.isSet(session) && session.canRestore) locked.value = true
    }

    @Volatile private var ready = false

    /** Область задач уровня приложения — не отменяется, когда экран уходит из композиции. */
    val appScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)

    /** Запустить полный сброс в фоне приложения (экран настроек при этом закроется — сброс не прервётся). */
    fun startReset() { appScope.launch { resetAll() } }

    /** Идёт полный сброс (показывается экран «Сброс настроек»). */
    val resetting = kotlinx.coroutines.flow.MutableStateFlow(false)

    /**
     * Сброс настроек: копия текущих настроек → настройки по умолчанию → выход из аккаунта.
     * Экран загрузки держится не меньше пары секунд, чтобы переход был понятным.
     */
    suspend fun resetAll() {
        if (resetting.value) return
        resetting.value = true
        val started = System.currentTimeMillis()
        try {
            val file = settings.resetToDefaults()
            diag.log("Сброс настроек: копия сохранена" + (file?.let { " (${it.name})" } ?: ""))
            kotlinx.coroutines.withTimeoutOrNull(5_000) { runCatching { repo.logout() } }
            markCache.reset()
            locked.value = false
            navRequest.value = null
            MarksWorker.schedule(appContext, settings.state.value.notifications)
        } finally {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                val spent = System.currentTimeMillis() - started
                if (spent < 2200) kotlinx.coroutines.delay(2200 - spent)
                resetting.value = false
            }
        }
    }

    fun init(context: Context) {
        if (ready) return
        synchronized(this) {
            if (ready) return
            val app = context.applicationContext
            session = SessionStore(app)
            api = SgoApi(session)
            repo = Repository(api, session)
            settings = SettingsStore(app)
            markCache = MarkCache(app)
            appContext = app
            diag = Diag(app)
            repo.diag = diag
            locked.value = Pin.isSet(session) && session.canRestore
            val silent = SilentLogin(app) { diag.log(it) }
            repo.silentRelogin = { silent.obtain(session.esiaRole, session.userAgent) }
            ready = true
        }
    }
}

class NebulaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        Notifications.createChannels(this)
        MarksWorker.schedule(this, Graph.settings.state.value.notifications)
    }
}
