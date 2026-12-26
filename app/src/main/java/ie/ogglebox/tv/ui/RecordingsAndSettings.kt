package ie.ogglebox.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.Screen
import ie.ogglebox.tv.data.Category
import ie.ogglebox.tv.rec.Storage
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun day(sec: Long) = SimpleDateFormat("EEE d MMM  ·  HH:mm", Locale.getDefault()).format(Date(sec * 1000))

@Composable
private fun Group(text: String) { Text(text.uppercase(), style = T.Caption, modifier = Modifier.padding(top = 14.dp, bottom = 2.dp)) }

@Composable
private fun RowItem(vm: AppViewModel, title: String, sub: String, action: String?, onClick: () -> Unit, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Tile(onClick, Modifier.weight(1f), vm, RoundedCornerShape(10.dp), scaleBy = 1.01f, ring = false) { f ->
            Column(Modifier.fillMaxWidth().background(if (f) Color.White else P.Card).padding(horizontal = 14.dp, vertical = 9.dp)) {
                Text(title, style = T.Item.copy(fontSize = 13.sp, color = if (f) P.Ink else P.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, style = T.Small.copy(color = if (f) P.Ink.copy(alpha = 0.6f) else P.Faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        Row(Modifier.fillMaxSize().padding(start = H_PAD.dp, end = H_PAD.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(30.dp)) {
            LazyColumn(Modifier.weight(1.4f), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                item { PageTitle("Recordings", modifier = Modifier) }
                item { Text("%.0f GB free on %s".format(Storage.freeGb(ctx), if (ctx.getExternalFilesDirs(null).size > 1) "your drives" else "this Shield"), style = T.Small) }
                if (recs.isEmpty()) item { Text("Nothing recorded yet. In the Guide, pick a programme and press OK to record it.", style = T.Meta, modifier = Modifier.padding(top = 12.dp)) }
                if (now.isNotEmpty()) item { Group("Recording now") }
                items(now, key = { "n" + it.id }) { r -> RowItem(vm, "● ${r.title}", "${r.channel}  ·  until ${hhmm(r.end)}", "Stop", { vm.playRecording(r) }) { vm.stopRecording(r) } }
                if (done.isNotEmpty()) item { Group("Ready to watch") }
                items(done, key = { "d" + it.id }) { r -> RowItem(vm, r.title, "${r.channel}  ·  ${day(r.start)}", "Delete", { vm.playRecording(r) }) { vm.deleteRecording(r) } }
                if (upcoming.isNotEmpty()) item { Group("Coming up") }
                items(upcoming, key = { "u" + it.id }) { r -> RowItem(vm, r.title, "${r.channel}  ·  ${day(r.start)}", "Cancel", {}) { vm.deleteRecording(r) } }
                if (failed.isNotEmpty()) item { Group("Didn't work") }
                items(failed, key = { "f" + it.id }) { r -> RowItem(vm, r.title, "${r.channel}  ·  ${day(r.start)}  ·  stream wasn't available", "Remove", {}) { vm.deleteRecording(r) } }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                item { PageTitle("Series recordings", modifier = Modifier) }
                item { Text("New episodes record by themselves.", style = T.Small) }
                items(vm.rules, key = { it.id }) { rule -> RowItem(vm, rule.match, "on ${rule.channel}", "Stop", {}) { vm.deleteRule(rule) } }
                if (vm.maxConnections <= 1) item { Text("Your plan allows one connection, so you can't watch another channel while something records.", style = T.Small, modifier = Modifier.padding(top = 12.dp)) }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val all = vm.categoriesAll
    var renaming by remember { mutableStateOf<Category?>(null) }
    var editingKey by remember { mutableStateOf(false) }
    var editingTmdb by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!vm.updateChecked) vm.checkUpdate() }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        Header(vm)
        Row(Modifier.fillMaxSize().padding(start = H_PAD.dp, end = H_PAD.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(30.dp)) {
            LazyColumn(Modifier.width(330.dp), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                item { PageTitle("Settings", modifier = Modifier) }

                item { Group("Software update") }
                item {
                    val u = vm.update
                    Text(
                        when {
                            vm.updateProgress != null -> "Downloading… ${((vm.updateProgress ?: 0f) * 100).toInt()}%"
                            u != null -> "Version 1.0.${u.build} is ready (you have 1.0.${vm.installedBuild})."
                            vm.updateChecked -> "You're up to date (version 1.0.${vm.installedBuild})."
                            else -> "Checking…"
                        }, style = T.Meta,
                    )
                }
                if (vm.updateProgress != null) item { ProgressBar(vm.updateProgress ?: 0f, Modifier.fillMaxWidth().height(4.dp)) }
                item {
                    if (vm.update != null) MenuRow(vm, "Update now", { vm.installUpdate() }, trailing = "1.0.${vm.update?.build}")
                    else MenuRow(vm, "Check for updates", { vm.checkUpdate() })
                }

                item { Group("Sound") }
                item {
                    val modes = listOf("Original", "Smart", "Night")
                    MenuRow(vm, "Sound", { vm.changeSoundMode((vm.soundMode + 1) % 3) }, trailing = modes[vm.soundMode.coerceIn(0, 2)])
                }
                item {
                    Text(when (vm.soundMode) {
                        0 -> "Sound as it comes from your provider, just mixed for your speakers. Levels will jump between channels."
                        2 -> "Like Smart, but quiet voices are lifted and bangs and music held back. For late nights."
                        else -> "Every channel, film and show is measured as it plays and steered to the same level, like broadcasters do. Loud adverts are held down, quiet films brought up, and nothing distorts."
                    }, style = T.Small)
                }
                item {
                    val levels = listOf(-22 to "Quieter", -18 to "Normal", -14 to "Louder")
                    val i = levels.indexOfFirst { it.first == vm.targetLufs }.let { if (it < 0) 1 else it }
                    MenuRow(vm, "Level", { vm.changeTargetLufs(levels[(i + 1) % levels.size].first) }, trailing = levels[i].second)
                }
                item { MenuRow(vm, "Clearer dialogue", { vm.changeClearDialogue(!vm.clearDialogue) }, trailing = if (vm.clearDialogue) "On" else "Off") }
                item {
                    val names = listOf("TV speakers", "Soundbar", "Headphones", "Surround system (5.1)")
                    MenuRow(vm, "Speakers", { vm.changeSpeaker((vm.speaker + 1) % names.size) }, trailing = names[vm.speaker.coerceIn(0, 3)])
                }
                item {
                    Text(when (vm.speaker) {
                        0 -> "Tuned for the TV's own speakers: a little more warmth and clearer voices."
                        1 -> "Left natural for a soundbar."
                        2 -> "A touch of each side reaches the other ear, like real speakers, so it's easier on long films."
                        else -> "5.1 programmes go out as 5.1 (still levelled). Only if your amp or soundbar takes 5.1 sound. Takes effect from the next programme."
                    }, style = T.Small)
                }
                item {
                    val names = listOf("Off", "11pm – 7am", "10pm – 7am", "Midnight – 8am")
                    MenuRow(vm, "Night mode automatically", { vm.changeAutoNight((vm.autoNight + 1) % names.size) }, trailing = names[vm.autoNight.coerceIn(0, 3)])
                }
                item {
                    val steps = listOf(0, 40, 80, 120, 160, 200, 300)
                    val i = steps.indexOf(vm.lipSyncMs).let { if (it < 0) 0 else it }
                    MenuRow(vm, "Lip-sync: hold sound back", { vm.changeLipSync(steps[(i + 1) % steps.size]) }, trailing = if (vm.lipSyncMs == 0) "Off" else "${vm.lipSyncMs} ms")
                }
                item { Text("If voices come before lips move, step this up until they match. OTB remembers how loud each channel and film is, so levels are right from the first second.", style = T.Small) }
                item { MenuRow(vm, "Surround passthrough", { vm.changeSurround(!vm.surround) }, trailing = if (vm.surround) "On" else "Off") }
                item { Text(if (vm.surround) "Dolby goes straight to your amplifier. Use the amplifier's own volume." else "The Shield decodes all sound, so the volume buttons always work. Turn on only if you have a surround amplifier.", style = T.Small) }

                item { Group("Ratings") }
                item { MenuRow(vm, "OMDb key", { editingKey = true }, trailing = if (vm.omdbKey != null) "Added" else "Add") }
                item { Text("Shows IMDb, Rotten Tomatoes and Metacritic scores on films and series. Get a free key at omdbapi.com/apikey.aspx and type it here.", style = T.Small) }

                item { Group("Library") }
                item { MenuRow(vm, "Refresh channels, films & series now", { vm.refreshEverything() }, trailing = "OK") }
                item { Text("OTB saves your lists on the box and only fetches new ones from your provider once a day, so it opens fast. Use this if something new hasn't shown up yet.", style = T.Small) }

                item { Group("Films") }
                item { MenuRow(vm, "TMDB key", { editingTmdb = true }, trailing = if (vm.tmdbKey != null) "Added" else "Add") }
                item { Text("Powers genres, Trending, Because you watched, Hidden gems, Surprise me and search by actor. Free at themoviedb.org › Settings › API (pick Personal). Use the \"API Key\", not the long token.", style = T.Small) }

                item { Group("Screensaver") }
                item {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    MenuRow(vm, "Use the OTB screensaver", {
                        runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_DREAM_SETTINGS)) }
                            .onFailure { vm.toast = "Open the Shield's Settings › Device Preferences › Screen saver and pick OTB." }
                    }, trailing = "Open")
                }
                item { Text("Artwork from your films and series, with the telly drifting by. Pick OTB under Screen saver.", style = T.Small) }

                item { Group("Privacy") }
                item { MenuRow(vm, "Count this box anonymously", { vm.changeShareStats(!vm.shareStats) }, trailing = if (vm.shareStats) "On" else "Off") }
                item { Text("Once a day OTB says a nameless hello so its maker can see how many boxes use it and in which countries. No logins, names or what you watch.", style = T.Small) }

                item { Group("Home") }
                item { MenuRow(vm, "Continue watching", { vm.changeShowContinue(!vm.showContinueRow) }, trailing = if (vm.showContinueRow) "Shown" else "Hidden") }
                item { MenuRow(vm, "Switch profile", { vm.go(Screen.Profiles) }) }

                item { Group("Channels") }
                item { MenuRow(vm, "Only show Irish & UK", { vm.onlyIrishAndUk() }) }
                item { MenuRow(vm, "Irish & UK first", { vm.changeHomeFirst(!vm.homeFirst) }, trailing = if (vm.homeFirst) "On" else "Off") }
                item { MenuRow(vm, "Show every group", { vm.showAllCategories() }) }
                if (vm.deadChannels.isNotEmpty()) item { MenuRow(vm, "Bring back dead channels", { vm.restoreDead() }, trailing = "${vm.deadChannels.size}") }
                item {
                    val shown = all.count { it.id !in vm.hiddenCategories }
                    Text("$shown of ${all.size} groups showing. On the right, OK shows or hides a group and holding OK renames it. Channels that keep failing tuck themselves away.", style = T.Small, modifier = Modifier.padding(top = 4.dp))
                }

                item { Group("Account") }
                vm.userInfo?.let { u -> item {
                    Text("${u.status}  ·  ${u.maxConnections} connection${if (u.maxConnections == 1) "" else "s"}" +
                        (u.expires?.let { "  ·  renews ${SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(it * 1000))}" } ?: ""), style = T.Meta)
                } }
                item { MenuRow(vm, "Refresh channels", { vm.refresh() }) }
                item { MenuRow(vm, "Sign out", { vm.signOut() }) }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 40.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(all, key = { it.id }) { c ->
                    val on = c.id !in vm.hiddenCategories
                    MenuRow(vm, c.name, { vm.toggleCategory(c.id) }, trailing = if (on) "Showing" else "Hidden", onLongClick = { renaming = c })
                }
            }
        }
    }
    renaming?.let { c -> RenameSheet(vm, "Rename group", c.name) { name -> vm.renameGroup(c.id, name); renaming = null } }
    if (editingTmdb) RenameSheet(vm, "TMDB key", vm.tmdbKey ?: "", "The API Key from themoviedb.org › Settings › API (32 letters and numbers). Leave empty to turn it off.", 40) { k ->
        if (k != (vm.tmdbKey ?: "")) vm.changeTmdbKey(k)
        editingTmdb = false
    }
    if (editingKey) RenameSheet(vm, "OMDb key", vm.omdbKey ?: "", "The key from your OMDb email, e.g. 1a2b3c4d. Leave it empty to turn scores off.", 40) { k ->
        if (k != (vm.omdbKey ?: "")) vm.changeOmdbKey(k)
        editingKey = false
    }
    }
}

@Composable
fun RenameSheet(vm: AppViewModel, title: String, initial: String, hint: String = "Leave it empty to go back to the tidied-up name.", max: Int = 30, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    val f = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80); runCatching { f.requestFocus() } }
    TvDialog({ onSave(initial) }) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(320.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xF21A1A21)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = T.Title.copy(fontSize = 17.sp))
            Text(hint, style = T.Small)
            androidx.compose.material3.OutlinedTextField(
                name, { name = it.take(max) }, singleLine = true, textStyle = T.Item.copy(fontSize = 14.sp), shape = RoundedCornerShape(10.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedTextColor = P.Text, unfocusedTextColor = P.Text, focusedBorderColor = Color.White,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.15f), cursorColor = Color.White,
                    focusedContainerColor = P.Glass, unfocusedContainerColor = P.Glass,
                ),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onSave(name) }),
                modifier = Modifier.fillMaxWidth().focusRequester(f),
            )
            Pill("Save", { onSave(name) }, vm = vm, primary = true)
        }
    }
    }
}
