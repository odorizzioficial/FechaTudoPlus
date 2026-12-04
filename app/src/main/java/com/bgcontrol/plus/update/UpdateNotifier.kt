package com.bgcontrol.plus.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.bgcontrol.plus.MainActivity
import com.bgcontrol.plus.R

/**
 * Avisa por notificação quando sai uma versão nova — uma vez por versão — e,
 * depois de instalar, "Fecha Tudo Plus atualizado, toque para abrir".
 */
object UpdateNotifier {

    private const val TAG = "UpdateNotifier"
    private const val CHANNEL_ID = "app_updates"
    private const val NOTIFICATION_ID = 4107
    private const val CHANNEL_UPDATED = "app_updated"
    private const val UPDATED_NOTIFICATION_ID = 4108

    fun canNotify(context: Context): Boolean =
        runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }.getOrDefault(false)

    fun cancelAvailable(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
    }

    fun cancelUpdated(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(UPDATED_NOTIFICATION_ID) }
    }

    fun showUpdated(context: Context, version: String): Boolean {
        if (!canNotify(context)) return false
        return try {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_UPDATED,
                    context.getString(R.string.update_done_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
            val open = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pending = PendingIntent.getActivity(
                context, 41, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_UPDATED)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.update_done_title))
                .setContentText(context.getString(R.string.update_done_text, version))
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            manager.notify(UPDATED_NOTIFICATION_ID, notification)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Falha ao mostrar o aviso de atualizado", t)
            false
        }
    }

    fun notifyOnce(context: Context, info: UpdateInfo) {
        val prefs = UpdatePrefs(context)
        if (!prefs.notify || prefs.notifiedVersion == info.version) return
        if (!canNotify(context)) return
        if (show(context, info)) prefs.notifiedVersion = info.version
    }

    private fun show(context: Context, info: UpdateInfo): Boolean = try {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.update_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = context.getString(R.string.update_channel_desc) }
        )
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(UpdateNav.EXTRA_ABRIR_ATUALIZACAO, true)
        val pending = PendingIntent.getActivity(
            context, 40, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = context.getString(R.string.update_notif_text)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.update_notif_title, info.version))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
        true
    } catch (t: Throwable) {
        Log.w(TAG, "Falha ao mostrar a notificação de atualização", t)
        false
    }
}
