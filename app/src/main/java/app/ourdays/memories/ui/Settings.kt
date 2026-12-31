package app.ourdays.memories.ui

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.ourdays.memories.AppModel
import app.ourdays.memories.daily.MemoryWidget
import app.ourdays.memories.data.Access
import app.ourdays.memories.data.Dates
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

@Composable
fun SettingsScreen(model: AppModel, onAlbums: () -> Unit, onHidden: () -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val store = model.store
    var name by remember { mutableStateOf(store.name) }
    var birthday by remember { mutableStateOf(store.birthday) }
    var together by remember { mutableStateOf(store.together) }
    var notify by remember { mutableStateOf(store.notify) }
    var notifyAt by remember { mutableIntStateOf(store.notifyAt) }
    var onlyLoved by remember { mutableStateOf(store.widgetFavouritesOnly) }
    var startOnFeed by remember { mutableStateOf(store.startTab == "feed") }
    var pickingTime by remember { mutableStateOf(false) }

    fun setNotify(on: Boolean) {
        notify = on
        store.notify = on
        model.remindersChanged()
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { setNotify(it) }
    val appSettings = {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
        TopRow("Settings", onBack)
        if (model.access == Access.SOME) {
            Line("The app can only see some of your photos", "Tap, open Permissions, then allow all photos and videos.", appSettings)
        }
        Line("Albums", "${Dates.count(model.pool.size, "item")} in ${Dates.count(model.chosen.size, "album")}", onAlbums)
        Line("Hidden", if (model.hiddenMedia.isEmpty()) "Nothing hidden" else Dates.count(model.hiddenMedia.size, "item"), onHidden)

        Heading("Special days")
        OutlinedTextField(
            name, { name = it; store.name = it.trim() }, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            label = { Text("Her name") }, singleLine = true,
        )
        DateLine("Her birthday", birthday) { birthday = it; store.birthday = it }
        val togetherExtra = together?.let { d ->
            val days = Dates.daysTogether(d, LocalDate.now())
            if (days > 0) " · Day %,d".format(Locale.ENGLISH, days) else ""
        }.orEmpty()
        DateLine("Together since", together, suffix = togetherExtra) {
            together = it
            store.together = it
            model.refreshWidgets()
        }

        Heading("Experience")
        Toggle("Open straight on Feed", "Start on the vertical TikTok-style stream instead of Today.", startOnFeed) {
            startOnFeed = it
            store.startTab = if (it) "feed" else "today"
        }
        Toggle("Feed video sound", "Start vertical Feed videos unmuted.", model.feedSound) {
            model.setFeedSoundOn(it)
        }
        Toggle("Motion effects", "Shake to develop Polaroids and 3D tilt parallax & shimmer.", model.motionEffects) {
            model.setMotionEffectsOn(it)
        }
        Toggle("Shake to shuffle", "Give the phone a firm shake on Today to deal another edition.", model.shakeToShuffle) {
            model.setShakeToShuffleOn(it)
        }

        Heading("Every day")
        Toggle("Daily notification", "Tells you what kind of edition is waiting.", notify) { on ->
            if (on && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else setNotify(on)
        }
        if (notify) Line("Time", String.format(Locale.ROOT, "%d:%02d", notifyAt / 60, notifyAt % 60)) { pickingTime = true }

        Heading("Widget")
        Line("Add to home screen", "Hold and drag its edges afterwards to resize it.") {
            context.getSystemService(AppWidgetManager::class.java)
                .requestPinAppWidget(ComponentName(context, MemoryWidget::class.java), null, null)
        }
        Toggle("Favourites only", "The widget uses photos you've marked with a heart.", onlyLoved) {
            onlyLoved = it
            store.widgetFavouritesOnly = it
            model.refreshWidgets()
        }
        Line("Keep it updating", "On a Samsung, tap here, open Battery and choose Unrestricted.", appSettings)
    }

    if (pickingTime) {
        val state = rememberTimePickerState(notifyAt / 60, notifyAt % 60, DateFormat.is24HourFormat(context))
        AlertDialog(
            { pickingTime = false },
            confirmButton = {
                TextButton({
                    notifyAt = state.hour * 60 + state.minute
                    store.notifyAt = notifyAt
                    model.remindersChanged()
                    pickingTime = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton({ pickingTime = false }) { Text("Cancel") } },
            text = { TimePicker(state) },
        )
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, Modifier.padding(start = 20.dp, top = 28.dp, bottom = 4.dp), style = MaterialTheme.typography.titleLarge)

@Composable
private fun Line(title: String, detail: String, onClick: () -> Unit) =
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(detail, style = MaterialTheme.typography.bodyMedium)
    }

@Composable
private fun Toggle(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(end = 16.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(detail, style = MaterialTheme.typography.bodyMedium)
    }
    Switch(on, null)
}

@Composable
private fun DateLine(title: String, value: LocalDate?, suffix: String = "", onChange: (LocalDate?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Line(title, value?.let { Dates.long(it) + suffix } ?: "Not set") { open = true }
    if (!open) return
    val state = rememberDatePickerState(value?.atStartOfDay()?.toInstant(ZoneOffset.UTC)?.toEpochMilli(), yearRange = 1950..LocalDate.now().year)
    DatePickerDialog(
        { open = false },
        confirmButton = {
            TextButton({
                onChange(state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() })
                open = false
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton({ onChange(null); open = false }) { Text("Clear") }
        },
    ) { DatePicker(state) }
}
