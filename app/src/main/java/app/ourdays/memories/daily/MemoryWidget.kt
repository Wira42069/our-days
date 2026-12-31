package app.ourdays.memories.daily

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import app.ourdays.memories.MainActivity
import app.ourdays.memories.R
import app.ourdays.memories.ourDays
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.max
import kotlin.math.min

class MemoryWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = background(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        background(context)

    private fun background(context: Context) {
        val pending = goAsync()
        context.ourDays.scope.launch {
            try {
                refresh(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val HOURS_PER_PHOTO = 3

        /** Redraws every placed widget. The hour picks the photo, so extra calls change nothing. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, MemoryWidget::class.java))
            if (ids.isEmpty()) return
            val daily = context.ourDays.daily
            val store = context.ourDays.store
            val today = LocalDate.now()
            val photos = daily.widgetSet(daily.pool(), today)
            val notes = store.notes()
            val together = store.together
            val slot = LocalTime.now().hour / HOURS_PER_PHOTO
            ids.forEachIndexed { i, id ->
                val views = RemoteViews(context.packageName, R.layout.widget)
                val shown = photos.getOrNull(if (photos.isEmpty()) -1 else (slot + i) % photos.size)
                val art = shown?.let {
                    val (w, h) = size(context, manager.getAppWidgetOptions(id))
                    WidgetArt(context).draw(photos, slot + i, w, h, today, notes, together)
                }
                views.setViewVisibility(R.id.widget_empty, if (art == null) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.widget_image, if (art == null) View.GONE else View.VISIBLE)
                if (art != null) views.setImageViewBitmap(R.id.widget_image, art)
                val open = Intent(context, MainActivity::class.java)
                    .putExtra(MainActivity.OPEN, shown?.key)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                views.setOnClickPendingIntent(
                    R.id.widget_root,
                    PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
                )
                manager.updateAppWidget(id, views)
            }
        }

        private fun size(context: Context, options: Bundle): Pair<Int, Int> {
            val density = context.resources.displayMetrics.density
            val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 220
            val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 220
            // Launchers reject very large pictures, so cap the longer side.
            val scale = min(density, 1000f / max(w, h))
            return (w * scale).toInt().coerceAtLeast(1) to (h * scale).toInt().coerceAtLeast(1)
        }
    }
}
