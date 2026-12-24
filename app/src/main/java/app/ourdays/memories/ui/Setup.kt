package app.ourdays.memories.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.ourdays.memories.AppModel
import app.ourdays.memories.R
import app.ourdays.memories.data.Access
import app.ourdays.memories.data.Dates

@Composable
fun Welcome(model: AppModel) {
    val context = LocalContext.current
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        model.refresh()
        refused = model.gallery.access() == Access.NONE
    }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(28.dp),
        Arrangement.spacedBy(16.dp, Alignment.Bottom),
    ) {
        Text("See her every day", style = MaterialTheme.typography.displaySmall)
        Text(
            if (refused) "The app needs photo access to work. Open its settings, tap Permissions, then allow all photos and videos."
            else "Our Days brings back photos and videos from the albums you choose, laid out differently each day. When asked, tap Allow all. Nothing leaves your phone.",
            style = MaterialTheme.typography.bodyLarge,
        )
        if (refused) MainButton("Open settings", Modifier.fillMaxWidth()) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        } else MainButton("Allow photos", Modifier.fillMaxWidth()) { ask.launch(model.gallery.permissions) }
    }
}

@Composable
fun Albums(model: AppModel, first: Boolean, onDone: () -> Unit) {
    BackHandler(!first, onDone)
    var picked by remember { mutableStateOf(model.chosen) }
    val dye = LocalDye.current
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        model.store.notify = ok
        model.remindersChanged()
    }
    LaunchedEffect(model.access) { model.loadAlbums() }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        TopRow(if (first) "Which albums is she in?" else "Albums", if (first) null else onDone)
        val albums = model.albums
        if (albums?.isEmpty() == true) {
            Text("No photos found on this phone.", Modifier.padding(20.dp).weight(1f), style = MaterialTheme.typography.bodyLarge)
        } else LazyVerticalGrid(
            GridCells.Adaptive(150.dp), Modifier.weight(1f), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(albums.orEmpty(), { it.id }) { album ->
                val on = album.id in picked
                Column(Modifier.toggleable(on) { picked = if (it) picked + album.id else picked - album.id }) {
                    Box {
                        Photo(
                            album.cover,
                            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                                .then(if (on) Modifier.border(4.dp, dye.accent, RoundedCornerShape(16.dp)) else Modifier),
                        )
                        if (on) Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(28.dp).background(dye.accent, CircleShape), Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), dye.ground)
                        }
                    }
                    Text(album.name, Modifier.padding(top = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    Text(Dates.count(album.count, "item"), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        MainButton(if (first) "Start" else "Save", Modifier.fillMaxWidth().padding(16.dp), picked.isNotEmpty()) {
            if (first) {
                if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                else { model.store.notify = true; model.remindersChanged() }
            }
            if (picked != model.chosen) model.choose(picked)
            onDone()
        }
    }
}
