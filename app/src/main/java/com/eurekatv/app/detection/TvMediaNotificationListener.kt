package com.eurekatv.app.detection

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import com.eurekatv.app.data.ServiceStateStore

class TvMediaNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        ServiceStateStore.setNotificationListenerConnected(true)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        ServiceStateStore.setNotificationListenerConnected(false)
    }

    companion object {
        fun componentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, TvMediaNotificationListener::class.java)

        fun isEnabled(context: Context): Boolean {
            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val target = componentName(context).flattenToString()
            return enabledListeners.split(':').any { entry ->
                entry.equals(target, ignoreCase = true) ||
                    ComponentName.unflattenFromString(entry) == componentName(context)
            }
        }
    }
}
