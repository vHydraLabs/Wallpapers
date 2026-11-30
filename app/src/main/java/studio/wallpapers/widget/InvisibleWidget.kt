package studio.wallpapers.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import studio.wallpapers.R

class InvisibleWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val confirm = PendingIntent.getActivity(context, 0,
            Intent(context, HoldActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val views = RemoteViews(context.packageName, R.layout.invisible_widget).apply {
            setOnClickPendingIntent(R.id.invisible_shortcut, confirm)
        }
        ids.forEach { manager.updateAppWidget(it, views) }
    }
}
