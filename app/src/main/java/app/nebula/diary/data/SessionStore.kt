package app.nebula.diary.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Токен сессии и идентификаторы ученика. Хранится в зашифрованных настройках (Android Keystore). */
class SessionStore(context: Context) {

    private val prefs: SharedPreferences = runCatching {
        val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            context, "session_secure", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrElse { context.getSharedPreferences("session_fallback", Context.MODE_PRIVATE) }

    var at: String?
        get() = prefs.getString("at", null)
        set(v) = prefs.edit { putString("at", v) }

    /** Долгоживущий ключ СГО: по нему сессия перевыпускается без Госуслуг. */
    var refreshToken: String?
        get() = prefs.getString("rt", null)
        set(v) = prefs.edit { putString("rt", v) }

    /** SHA-256 кода-пароля (4 цифры) с солью; null — код не задан. */
    var pinHash: String?
        get() = prefs.getString("pinHash", null)
        set(v) = prefs.edit { putString("pinHash", v) }

    var cookies: String?
        get() = prefs.getString("cookies", null)
        set(v) = prefs.edit { putString("cookies", v) }

    var userAgent: String?
        get() = prefs.getString("ua", null)
        set(v) = prefs.edit { putString("ua", v) }

    var studentId: Int
        get() = prefs.getInt("studentId", 0)
        set(v) = prefs.edit { putInt("studentId", v) }

    var schoolId: Int
        get() = prefs.getInt("schoolId", 0)
        set(v) = prefs.edit { putInt("schoolId", v) }

    var yearId: Int
        get() = prefs.getInt("yearId", 0)
        set(v) = prefs.edit { putInt("yearId", v) }

    var userName: String
        get() = prefs.getString("userName", "") ?: ""
        set(v) = prefs.edit { putString("userName", v) }

    var schoolName: String
        get() = prefs.getString("schoolName", "") ?: ""
        set(v) = prefs.edit { putString("schoolName", v) }

    var className: String
        get() = prefs.getString("className", "") ?: ""
        set(v) = prefs.edit { putString("className", v) }

    /** Роль ЕСИА, через которую входили (1 — ученик, 2 — родитель) — для тихого автовхода. */
    var esiaRole: Int
        get() = prefs.getInt("esiaRole", 1)
        set(v) = prefs.edit { putInt("esiaRole", v) }

    /** Когда получена текущая сессия (для замера её реального времени жизни). */
    var loginAt: Long
        get() = prefs.getLong("loginAt", 0L)
        set(v) = prefs.edit { putLong("loginAt", v) }

    /** Последнее успешное продление сессии хранителем. */
    var lastPingOkAt: Long
        get() = prefs.getLong("lastPingOkAt", 0L)
        set(v) = prefs.edit { putLong("lastPingOkAt", v) }

    /** Сервер запретил вход по ключу (школа пускает только через Госуслуги) — не тратим на него время. */
    var refreshBlocked: Boolean
        get() = prefs.getBoolean("refreshBlocked", false)
        set(v) = prefs.edit { putBoolean("refreshBlocked", v) }

    val isLoggedIn: Boolean get() = !at.isNullOrBlank() && studentId != 0

    /** Была ли сессия (можно попробовать восстановить без участия пользователя). */
    val canRestore: Boolean get() = studentId != 0

    /** Сессия истекла: токен убираем, профиль оставляем для автовхода. */
    fun expire() {
        at = null
    }

    fun clear() {
        val ua = userAgent
        prefs.edit { clear() }
        userAgent = ua
    }
}
