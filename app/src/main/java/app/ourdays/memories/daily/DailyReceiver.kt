package app.ourdays.memories.daily

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.util.Size
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.ourdays.memories.MainActivity
import app.ourdays.memories.R
import app.ourdays.memories.data.Edition
import app.ourdays.memories.data.Issue
import app.ourdays.memories.ourDays
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.ZonedDateTime

/** Posts the daily notification and sets itself up again for tomorrow. */
class DailyReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        schedule(context)
        val pending = goAsync()
        context.ourDays.scope.launch {
            try {
                if (intent.action == RING && context.ourDays.store.notify) notify(context)
                MemoryWidget.refresh(context)
            } finally {
                pending.finish()
            }
        }
    }

    private fun notify(context: Context) {
        val allowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        val app = context.ourDays
        val issue = app.daily.issue(app.daily.pool()) ?: return
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Daily memory", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE,
        )
        val (title, text) = words(issue)
        val note = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFFE58AAF.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
        picture(context, issue)?.let {
            note.setLargeIcon(it).setStyle(NotificationCompat.BigPictureStyle().bigPicture(it).bigLargeIcon(null as Bitmap?))
        }
        manager.notify(1, note.build())
    }

    private fun words(issue: Issue): Pair<String, String> = when (issue.edition) {
        Edition.STORY -> issue.headline to "Open today's story."
        Edition.SCRAPBOOK -> "Today is a scrapbook" to "Loose prints, ready to move around."
        Edition.THAT_DAY -> issue.headline to "Go back through that day."
        Edition.THEN_NOW -> "Then and now" to "See how much has changed."
        Edition.GUESS -> "Guess when" to "Do you remember which month this was?"
        Edition.SCRATCH -> "You have a scratch card" to "There's a photo of her under the foil."
        Edition.REEL -> issue.headline to "Today's reel is ready to play."
        Edition.DARKROOM -> "A print in the darkroom" to "Shake your phone to develop today's Polaroid."
        Edition.POSTCARD -> "A postcard is waiting" to "Flip it over to read or leave a handwritten note."
        Edition.COLOR_MATCH -> issue.headline to "Memories across time sharing one colour aura."
        Edition.BRACKET -> "Keep one" to "Pick today's champion in a quick memory bracket."
        Edition.BOOTH -> "Photo booth strip" to "Tilt to catch the shimmer—ready to share."
        Edition.CONSTELLATION -> "Your constellation" to "Trace a comet across a star map of your days."
        Edition.TIME_MACHINE -> "Spin the time machine" to "Turn the dial to jump across your months."
        Edition.SPOTLIGHT -> "Lantern in the dark" to "Sweep through fireflies to wake a memory."
    }

    /** Mystery reveal editions would be spoiled by showing the photo in the notification. */
    private fun picture(context: Context, issue: Issue): Bitmap? =
        if (issue.edition in setOf(Edition.SCRATCH, Edition.DARKROOM, Edition.SPOTLIGHT)) null
        else runCatching { context.contentResolver.loadThumbnail(issue.items.first().uri, Size(900, 900), null) }.getOrNull()

    companion object {
        private const val RING = "app.ourdays.memories.RING"
        private const val CHANNEL = "daily"

        fun schedule(context: Context) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val ring = PendingIntent.getBroadcast(
                context, 0, Intent(context, DailyReceiver::class.java).setAction(RING),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val store = context.ourDays.store
            if (!store.notify) return alarms.cancel(ring)
            val now = ZonedDateTime.now()
            var next = now.with(LocalTime.of(store.notifyAt / 60, store.notifyAt % 60))
            if (!next.isAfter(now)) next = next.plusDays(1)
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), ring)
        }
    }
}
