package com.mypriority.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class MyPriorityWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { updateOne(context, manager, it) }
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, MyPriorityWidgetProvider::class.java)
            manager.getAppWidgetIds(component).forEach { updateOne(context, manager, it) }
        }

        private fun updateOne(context: Context, manager: AppWidgetManager, id: Int) {
            val enabled = context.getSharedPreferences("mypriority_local", Context.MODE_PRIVATE)
                .getBoolean("monitoring_enabled", false)
            val views = RemoteViews(context.packageName, R.layout.widget_mypriority).apply {
                setTextViewText(R.id.widget_state, if (enabled) "MyPriority активен" else "MyPriority выключен")
                setImageViewResource(R.id.widget_toggle, if (enabled) R.drawable.ic_widget_power else R.drawable.ic_widget_power_off)
                setInt(R.id.widget_toggle, "setBackgroundResource",
                    if (enabled) R.drawable.widget_button_background else R.drawable.widget_button_background_off)
                val intent = Intent(context, MyPriorityWidgetToggleReceiver::class.java).apply {
                    action = MyPriorityWidgetToggleReceiver.ACTION_TOGGLE
                }
                val pending = PendingIntent.getBroadcast(
                    context, 7101, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setOnClickPendingIntent(R.id.widget_toggle, pending)
                setOnClickPendingIntent(R.id.widget_root, null)
            }
            manager.updateAppWidget(id, views)
        }
    }
}