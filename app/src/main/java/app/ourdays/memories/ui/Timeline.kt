package app.ourdays.memories.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.ourdays.memories.R
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Media
import java.time.YearMonth

@Composable
fun Timeline(media: List<Media>, state: LazyGridState, insets: PaddingValues, favourites: Set<String>, onOpen: (Media) -> Unit) {
    val months = remember(media) { media.groupBy { YearMonth.from(it.date()) } }
    LazyVerticalGrid(
        GridCells.Adaptive(108.dp), Modifier.fillMaxSize(), state, contentPadding = insets,
        verticalArrangement = Arrangement.spacedBy(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        months.forEach { (month, items) ->
            item(month.toString(), { GridItemSpan(maxLineSpan) }, "month") {
                Text(
                    Dates.month(month.atDay(1)), Modifier.padding(start = 20.dp, top = 28.dp, bottom = 12.dp),
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
            items(items, { it.key }, contentType = { "media" }) { m -> Thumb(m, m.key in favourites) { onOpen(m) } }
        }
    }
}

@Composable
private fun Thumb(m: Media, loved: Boolean, onClick: () -> Unit) = Box(Modifier.aspectRatio(1f).clickable(onClick = onClick)) {
    Photo(m, Modifier.fillMaxSize())
    if (m.isVideo) PlayMark(Modifier.align(Alignment.TopEnd).padding(6.dp), 24.dp)
    if (loved) Icon(painterResource(R.drawable.ic_heart), "Favourite", Modifier.align(Alignment.BottomStart).padding(6.dp).size(16.dp), Color.White)
}

@Composable
fun HiddenScreen(media: List<Media>, onOpen: (Media) -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        TopRow("Hidden", onBack)
        if (media.isEmpty()) Text("Nothing is hidden.", Modifier.padding(20.dp), style = MaterialTheme.typography.bodyLarge)
        else Timeline(media, rememberLazyGridState(), PaddingValues(0.dp), emptySet(), onOpen)
    }
}

@Composable
fun TopRow(title: String, onBack: (() -> Unit)?) = Row(Modifier.padding(4.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
    if (onBack != null) RoundButton(R.drawable.ic_back, "Back", onClick = onBack)
    Text(title, Modifier.padding(start = if (onBack == null) 16.dp else 4.dp), style = MaterialTheme.typography.headlineSmall)
}
