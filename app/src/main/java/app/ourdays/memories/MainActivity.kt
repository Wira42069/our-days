package app.ourdays.memories

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import app.ourdays.memories.daily.WidgetArt
import app.ourdays.memories.data.Access
import app.ourdays.memories.data.Edition
import app.ourdays.memories.ui.App
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val model by viewModels<AppModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handle(intent)
        setContent { App(model) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onStart() {
        super.onStart()
        model.refresh()
    }

    override fun onStop() {
        super.onStop()
        model.refreshWidgets()
    }

    private fun handle(intent: Intent) {
        intent.getStringExtra(OPEN)?.let { model.open(it) }
        // Test builds can be told which edition to show, so each one can be photographed.
        if (BuildConfig.DEBUG && intent.hasExtra("widgets")) ourDays.scope.launch { drawEveryWidget() }
        if (BuildConfig.DEBUG) intent.getStringExtra("edition")?.let { name ->
            lifecycleScope.launch {
                while (!model.ready || model.access == Access.NONE) delay(100)
                model.another(Edition.valueOf(name))
            }
        }
    }

    /** Saves each widget style in a square and a wide shape, for checking by eye. */
    private fun drawEveryWidget() {
        val photos = ourDays.daily.widgetSet(ourDays.daily.pool())
        val sampleNotes = photos.firstOrNull()?.let { mapOf(it.key to "Best afternoon") } ?: emptyMap()
        val sampleTogether = ourDays.store.together ?: LocalDate.now().minusDays(420)
        val count = WidgetArt.Style.entries.size
        for ((name, w, h) in listOf(Triple("square", 700, 760), Triple("wide", 1000, 460))) {
            repeat(count) { i ->
                val art = WidgetArt(this).draw(photos, i, w, h, LocalDate.now().plusDays(i.toLong()), sampleNotes, sampleTogether) ?: return@repeat
                File(getExternalFilesDir(null), "widget-$name-$i.png").outputStream().use { art.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    companion object {
        const val OPEN = "open"
    }
}
