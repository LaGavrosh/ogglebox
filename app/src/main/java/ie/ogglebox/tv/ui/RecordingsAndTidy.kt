package ie.ogglebox.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.rec.Storage
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun day(sec: Long) = SimpleDateFormat("EEE d MMM · HH:mm", Locale.getDefault()).format(Date(sec * 1000))

@Composable
private fun BigTitle(text: String) {
    Text(text.uppercase(), color = P.Yellow, fontFamily = P.Display, fontSize = 26.sp,
        style = TextStyle(shadow = Shadow(P.Pink, Offset(5f, 5f), 0f)))
}

@Composable
private fun RowItem(vm: AppViewModel, title: String, sub: String, action: String?, onClick: () -> Unit, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile(onClick, Modifier.weight(1f), vm, scaleBy = 1.01f) { focused ->
            Column(Modifier.fillMaxWidth().background(if (focused) P.Yellow else P.Ink).padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(title, color = if (focused) P.Ink else P.Paper, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, color = if (focused) P.Ink else P.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (action != null && onAction != null) PopButton(action, onAction, vm = vm)
    }
}

@Composable
fun RecordingsScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { while (true) { vm.refreshRecordings(); delay(5000) } }
    val recs = vm.recordings.sortedByDescending { it.start }
    val now = recs.filter { it.status == "recording" }
    val done = recs.filter { it.status == "done" }
    val upcoming = recs.filter { it.status == "scheduled" }.sortedBy { it.start }
    val failed = recs.filter { it.status == "failed" }
    Column(Modifier.fillMaxSize().background(P.Bg)) {
        Header(vm)
        Row(Modifier.fillMaxSize().padding(start = 44.dp, end = 44.dp, top = 22.dp), horizontalArrangement = Arrangement.spacedBy(34.dp)) {
            LazyColumn(Modifier.weight(1.4f), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item { BigTitle("Recordings") }
                item { Text("%.0f GB free on %s".format(Storage.freeGb(ctx), if (ctx.getExternalFilesDirs(null).size > 1) "your drives" else "this Shield"),
                    color = P.Dim, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp)) }
                if (recs.isEmpty()) item { Text("Nothing recorded yet. While watching live TV, press OK and choose Record.", color = P.Muted, fontSize = 14.sp) }
                items(now, key = { "n" + it.id }) { r -> RowItem(vm, "● ${r.title}", "Recording now on ${r.channel} · until ${hhmm(r.end)}", "Stop", { vm.playRecording(r) }) { vm.stopRecording(r) } }
                items(done, key = { "d" + it.id }) { r -> RowItem(vm, r.title, "${r.channel} · ${day(r.start)}", "Delete", { vm.playRecording(r) }) { vm.deleteRecording(r) } }
                if (upcoming.isNotEmpty()) item { Text("COMING UP", color = P.Paper, fontFamily = P.Display, fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp)) }
                items(upcoming, key = { "u" + it.id }) { r -> RowItem(vm, r.title, "${r.channel} · ${day(r.start)}", "Cancel", {}) { vm.deleteRecording(r) } }
                if (failed.isNotEmpty()) item { Text("DIDN'T WORK", color = P.Paper, fontFamily = P.Display, fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp)) }
                items(failed, key = { "f" + it.id }) { r -> RowItem(vm, r.title, "${r.channel} · ${day(r.start)} · the stream wasn't available", "Remove", {}) { vm.deleteRecording(r) } }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item { BigTitle("Series recordings") }
                item { Text("Every new episode records by itself. Set one up from live TV: press OK, then Record the series.",
                    color = P.Dim, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp)) }
                items(vm.rules, key = { it.id }) { rule -> RowItem(vm, rule.match, "on ${rule.channel}", "Stop", {}) { vm.deleteRule(rule) } }
                if (vm.maxConnections <= 1) item {
                    Text("Heads-up: your plan allows one connection, so you can't watch a different channel while something records.",
                        color = P.Yellow, fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp))
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val all = vm.categoriesAll
    Column(Modifier.fillMaxSize().background(P.Bg)) {
        Header(vm)
        Row(Modifier.fillMaxSize().padding(start = 44.dp, end = 44.dp, top = 22.dp), horizontalArrangement = Arrangement.spacedBy(34.dp)) {
            Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BigTitle("Tidy my channels")
                Text("Hide the groups you never watch. Channels that keep failing get tucked away by themselves.", color = P.Muted, fontSize = 13.sp)
                val shown = all.count { it.id !in vm.hiddenCategories }
                Text("$shown of ${all.size} groups showing · ${vm.channels.size} channels", color = P.Paper, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                PopButton(if (vm.homeFirst) "Irish & UK first: on" else "Irish & UK first: off", { vm.changeHomeFirst(!vm.homeFirst) }, vm = vm, primary = vm.homeFirst)
                PopButton("Show every group", { vm.showAllCategories() }, vm = vm)
                val dead = vm.deadChannels.size
                if (dead > 0) PopButton("Bring back $dead dead channels", { vm.restoreDead() }, vm = vm)
                Box(Modifier.padding(top = 18.dp)) { BigTitle("Account") }
                vm.userInfo?.let { u ->
                    Text("${u.status} · ${u.maxConnections} connection${if (u.maxConnections == 1) "" else "s"}" +
                        (u.expires?.let { " · renews ${SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(it * 1000))}" } ?: ""),
                        color = P.Muted, fontSize = 13.sp)
                }
                PopButton("Refresh channels", { vm.refresh() }, vm = vm)
                PopButton("Sign out", { vm.signOut() }, vm = vm)
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                items(all, key = { it.id }) { c ->
                    val on = c.id !in vm.hiddenCategories
                    Tile({ vm.toggleCategory(c.id) }, Modifier.fillMaxWidth(), vm, scaleBy = 1.01f) { focused ->
                        Row(
                            Modifier.fillMaxWidth().background(if (focused) P.Yellow else Color.Transparent).padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(c.name, color = if (focused) P.Ink else if (on) P.Paper else P.Dim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(if (on) "SHOWING" else "HIDDEN", color = if (focused) P.Ink else if (on) P.Mint else P.Dim, fontFamily = P.Display, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}
