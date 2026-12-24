package app.ourdays.memories.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.ourdays.memories.data.Dates
import app.ourdays.memories.data.Issue
import app.ourdays.memories.data.Media
import app.ourdays.memories.data.Picker
import java.time.YearMonth
import kotlin.random.Random

@Composable
fun GuessEdition(issue: Issue, pool: List<Media>) {
    var round by rememberSaveable(issue.id) { mutableIntStateOf(0) }
    var right by rememberSaveable(issue.id) { mutableIntStateOf(0) }
    var picked by rememberSaveable(issue.id, round) { mutableStateOf<String?>(null) }
    val dye = LocalDye.current

    if (round >= issue.items.size) {
        Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Text("$right of ${issue.items.size}", style = MaterialTheme.typography.displaySmall)
            Text(
                when {
                    right == issue.items.size -> "You remember every one."
                    right * 2 >= issue.items.size -> "You know your days well."
                    else -> "More reason to look back."
                },
                style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            )
            MainButton("Play again") { round = 0; right = 0 }
        }
        return
    }

    val m = issue.items[round]
    val answer = YearMonth.from(m.date())
    val options = remember(issue.id, round) {
        Picker.monthOptions(answer, pool.map { YearMonth.from(it.date()) }, Random((issue.id + round).hashCode()))
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(dye.raised)) {
            Photo(m, Modifier.fillMaxSize())
            androidx.compose.animation.AnimatedVisibility(picked != null, Modifier.align(Alignment.BottomEnd), enter = fadeIn(tween(700))) {
                DateStamp(m, Modifier.padding(20.dp), 24.dp)
            }
        }
        Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
            options.chunked(2).forEach { two ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    two.forEach { month ->
                        val correct = picked != null && month == answer
                        val wrong = picked == month.toString() && !correct
                        Box(
                            Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (correct) dye.accent else dye.raised.copy(alpha = if (wrong) 0.4f else 1f))
                                .clickable(enabled = picked == null) {
                                    picked = month.toString()
                                    if (month == answer) right++
                                },
                            Alignment.Center,
                        ) {
                            Text(
                                Dates.month(month.atDay(1)),
                                color = if (correct) dye.ground else dye.ink.copy(alpha = if (wrong) 0.6f else 1f),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                    if (two.size == 1) Box(Modifier.weight(1f))
                }
            }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val said = when (picked) {
                null -> "Photo ${round + 1} of ${issue.items.size}"
                answer.toString() -> "That's right"
                else -> "It was ${Dates.month(answer.atDay(1))}"
            }
            Text(said, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (picked != null) TextButton({ round++ }) {
                Text(if (round == issue.items.lastIndex) "See score" else "Next photo", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
