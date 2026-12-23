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
                setTextViewText(R.id.widget_toggle, if (enabled) "ВЫКЛЮЧИТЬ" else "ВКЛЮЧИТЬ")
                val intent = Intent(context, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_WIDGET_TOGGLE
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pending = PendingIntent.getActivity(
                    context, 7101, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setOnClickPendingIntent(R.id.widget_toggle, pending)
                setOnClickPendingIntent(R.id.widget_root, pending)
            }
            manager.updateAppWidget(id, views)
        }
    }
}