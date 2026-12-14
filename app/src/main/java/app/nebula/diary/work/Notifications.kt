package app.nebula.diary.work

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.nebula.diary.MainActivity
import app.nebula.diary.R
import app.nebula.diary.data.MarkItem

object Notifications {
    private const val CH_MARKS = "marks"
    private const val CH_SYSTEM = "system"
    private const val GROUP_MARKS = "nebula.marks"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_MARKS, "Новые оценки", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Уведомления о новых и исправленных оценках"
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_SYSTEM, "Служебные", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Сессия, ошибки синхронизации"
            },
        )
    }

    private fun canNotify(context: Context) =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    const val EXTRA_NAV = "nebula.nav"

    /** Открывает приложение сразу на нужной вкладке ("marks", "diary"). */
    private fun openApp(context: Context, nav: String = "marks", requestCode: Int = 0) = PendingIntent.getActivity(
        context, requestCode,
        Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_NAV, nav)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun markEmoji(m: MarkItem) = when {
        m.duty -> "⚠️"
        m.mark == 5 -> "🌟"
        m.mark == 4 -> "✨"
        m.mark == 3 -> "🌤"
        else -> "🌧"
    }

    @SuppressLint("MissingPermission")
    fun showMarks(context: Context, marks: List<MarkItem>) {
        if (!canNotify(context) || marks.isEmpty()) return
        val nm = NotificationManagerCompat.from(context)
        marks.take(6).forEach { m ->
            val value = if (m.duty) "долг" else m.mark?.toString() ?: "•"
            val type = m.typeName.ifBlank { "Оценка" }
            val body = buildString {
                append(type)
                if (m.weight > 0) append(" · вес ${m.weight}")
                if (m.title.isNotBlank() && m.title != ".") append("\n").append(m.title)
            }
            val n = NotificationCompat.Builder(context, CH_MARKS)
                .setSmallIcon(R.drawable.ic_stat_mark)
                .setContentTitle("${markEmoji(m)} ${m.subject}: $value")
                .setContentText(body.lineSequence().first())
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setColor(0xFF8B7CFF.toInt())
                .setGroup(GROUP_MARKS)
                .setAutoCancel(true)
                .setContentIntent(openApp(context, "marks", m.assignmentId.hashCode()))
                .build()
            nm.notify(m.assignmentId.hashCode(), n)
        }
        if (marks.size > 1) {
            val summary = NotificationCompat.Builder(context, CH_MARKS)
                .setSmallIcon(R.drawable.ic_stat_mark)
                .setContentTitle("Новых оценок: ${marks.size}")
                .setColor(0xFF8B7CFF.toInt())
                .setGroup(GROUP_MARKS)
                .setGroupSummary(true)
                .setAutoCancel(true)
                .setContentIntent(openApp(context))
                .build()
            nm.notify(1, summary)
        }
    }

    @SuppressLint("MissingPermission")
    fun showSessionExpired(context: Context) {
        if (!canNotify(context)) return
        val n = NotificationCompat.Builder(context, CH_SYSTEM)
            .setSmallIcon(R.drawable.ic_stat_mark)
            .setContentTitle("Nebula: нужен повторный вход")
            .setContentText("Сессия Сетевого Города истекла — откройте приложение, чтобы снова получать оценки.")
            .setAutoCancel(true)
            .setContentIntent(openApp(context, "diary", 2))
            .build()
        NotificationManagerCompat.from(context).notify(2, n)
    }
}
