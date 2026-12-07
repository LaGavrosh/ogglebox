package ie.ogglebox.tv.ui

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.Screen
import ie.ogglebox.tv.rec.Storage
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun day(sec: Long) = SimpleDateFormat("EEE d MMM · HH:mm", Locale.getDefault()).format(Date(sec * 1000))

@Composable
private fun Group(text: String) {
    Text(text, color = P.Faint, fontFamily = P.Sans, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
}

@Composable
private fun RowItem(vm: AppViewModel, title: String, sub: String, action: String?, onClick: () -> Unit, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile(onClick, Modifier.weight(1f), vm, RoundedCornerShape(14.dp), scaleBy = 1.01f, ring = false) { focused ->
            Column(Modifier.fillMaxWidth().glass(focused, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(title, color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, color = P.Sub, fontFamily = P.Sans, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (action != null && onAction != null) Pill(action, onAction, vm = vm, small = true)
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
    Column(Modifier.fillMaxSize()) {
        Header(vm)
        Row(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 26.dp), horizontalArrangement = Arrangement.spacedBy(34.dp)) {
            LazyColumn(Modifier.weight(1.4f), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { PageTitle("Recordings", modifier = Modifier) }
                item {
                    Text("%.0f GB free on %s".format(Storage.freeGb(ctx), if (ctx.getExternalFilesDirs(null).size > 1) "your drives" else "this Shield"),
                        color = P.Faint, fontFamily = P.Sans, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
                }
                if (recs.isEmpty()) item { Text("Nothing recorded yet. While watching live TV, press OK and choose Record.", color = P.Sub, fontFamily = P.Sans, fontSize = 14.sp) }
                if (now.isNotEmpty()) item { Group("RECORDING NOW") }
                items(now, key = { "n" + it.id }) { r -> RowItem(vm, "● ${r.title}", "${r.channel} · until ${hhmm(r.end)}", "Stop", { vm.playRecording(r) }) { vm.stopRecording(r) } }
                if (done.isNotEmpty()) item { Group("READY TO WATCH") }
                items(done, key = { "d" + it.id }) { r -> RowItem(vm, r.title, "${r.channel} · ${day(r.start)}", "Delete", { vm.playRecording(r) }) { vm.deleteRecording(r) } }
                if (upcoming.isNotEmpty()) item { Group("COMING UP") }
                items(upcoming, key = { "u" + it.id }) { r -> RowItem(vm, r.title, "${r.channel} · ${day(r.start)}", "Cancel", {}) { vm.deleteRecording(r) } }
                if (failed.isNotEmpty()) item { Group("DIDN'T WORK") }
                items(failed, key = { "f" + it.id }) { r -> RowItem(vm, r.title, "${r.channel} · ${day(r.start)} · the stream wasn't available", "Remove", {}) { vm.deleteRecording(r) } }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { PageTitle("Series recordings", modifier = Modifier) }
                item { Text("New episodes record by themselves. Set one up from live TV: press OK, then Record the series.",
                    color = P.Faint, fontFamily = P.Sans, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp)) }
                items(vm.rules, key = { it.id }) { rule -> RowItem(vm, rule.match, "on ${rule.channel}", "Stop", {}) { vm.deleteRule(rule) } }
                if (vm.maxConnections <= 1) item {
                    Text("Your plan allows one connection, so you can't watch a different channel while something records.",
                        color = P.Sub, fontFamily = P.Sans, fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp))
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val all = vm.categoriesAll
    Column(Modifier.fillMaxSize()) {
        Header(vm)
        Row(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 26.dp), horizontalArrangement = Arrangement.spacedBy(34.dp)) {
            LazyColumn(Modifier.width(380.dp), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { PageTitle("Settings", modifier = Modifier) }
                item { Group("HOME") }
                item { Pill(if (vm.showContinueRow) "Carry on watching: shown" else "Carry on watching: hidden", { vm.changeShowContinue(!vm.showContinueRow) }, vm = vm, selected = vm.showContinueRow) }
                item { Pill("Switch profile", { vm.go(Screen.Profiles) }, vm = vm) }
                item { Group("TIDY MY CHANNELS") }
                item {
                    val shown = all.count { it.id !in vm.hiddenCategories }
                    Text("$shown of ${all.size} groups showing · ${vm.channels.size} channels. Pick groups on the right to hide them. Channels that keep failing tuck themselves away.",
                        color = P.Sub, fontFamily = P.Sans, fontSize = 12.sp, lineHeight = 17.sp)
                }
                item { Pill(if (vm.homeFirst) "Irish & UK first: on" else "Irish & UK first: off", { vm.changeHomeFirst(!vm.homeFirst) }, vm = vm, selected = vm.homeFirst) }
                item { Pill("Show every group", { vm.showAllCategories() }, vm = vm) }
                if (vm.deadChannels.isNotEmpty()) item { Pill("Bring back ${vm.deadChannels.size} dead channels", { vm.restoreDead() }, vm = vm) }
                item { Group("ACCOUNT") }
                vm.userInfo?.let { u -> item {
                    Text("${u.status} · ${u.maxConnections} connection${if (u.maxConnections == 1) "" else "s"}" +
                        (u.expires?.let { " · renews ${SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(it * 1000))}" } ?: ""),
                        color = P.Sub, fontFamily = P.Sans, fontSize = 13.sp)
                } }
                item { Pill("Refresh channels", { vm.refresh() }, vm = vm) }
                item { Pill("Sign out", { vm.signOut() }, vm = vm) }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(all, key = { it.id }) { c ->
                    val on = c.id !in vm.hiddenCategories
                    Tile({ vm.toggleCategory(c.id) }, Modifier.fillMaxWidth(), vm, RoundedCornerShape(12.dp), scaleBy = 1.01f, ring = false) { focused ->
                        Row(
                            Modifier.fillMaxWidth().then(if (focused) Modifier.glass(true, RoundedCornerShape(12.dp)) else Modifier).padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(c.name, color = if (on) P.Text else P.Faint, fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Box(Modifier.glass(on, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp)) {
                                Text(if (on) "Showing" else "Hidden", color = if (on) P.Text else P.Faint, fontFamily = P.Sans, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
