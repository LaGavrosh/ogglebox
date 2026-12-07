package ie.ogglebox.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.Screen
import ie.ogglebox.tv.data.Channel
import ie.ogglebox.tv.data.Resume
import kotlinx.coroutines.delay

private data class WallItem(val title: String, val tag: String, val image: String?, val seed: String, val onClick: () -> Unit)

@Composable
fun HomeScreen(vm: AppViewModel) {
    val cont = vm.continueWatching
    val hero: Resume? = cont.firstOrNull()
    val heroChannel: Channel? = if (hero == null) (vm.recentChannelList.firstOrNull() ?: vm.favouriteChannels.firstOrNull() ?: vm.channels.firstOrNull()) else null
    LaunchedEffect(heroChannel?.streamId) { heroChannel?.let { vm.loadEpg(it) } }

    val wall = buildList {
        if (hero != null) add(WallItem(hero.title, "▶ Resume · ${mins(hero.durationMs - hero.positionMs)} left", hero.image, hero.key) { vm.playResume(hero) })
        else if (heroChannel != null) add(WallItem(vm.nowNext(heroChannel).first?.title ?: heroChannel.name, "● Live · ${heroChannel.name}", heroChannel.icon, heroChannel.name) { vm.playChannel(heroChannel) })
        cont.drop(1).take(2).forEach { r -> add(WallItem(r.title, if (r.kind == "recording") "● Recorded" else r.subtitle, r.image, r.key) { vm.playResume(r) }) }
        vm.recordings.filter { it.status == "done" }.sortedByDescending { it.start }.take(1).forEach { rec ->
            add(WallItem(rec.title, "● Recorded", null, rec.id) { vm.playRecording(rec) })
        }
        (vm.favouriteChannels + vm.recentChannelList).distinctBy { it.streamId }.filter { it != heroChannel }.take(3).forEach { c ->
            add(WallItem(vm.nowNext(c).first?.title ?: c.name, "Live now · ${c.name}", c.icon, c.name) { vm.playChannel(c) })
        }
    }.take(4)

    val resume = remember { FocusRequester() }
    LaunchedEffect(hero?.key, heroChannel?.streamId) { delay(150); runCatching { resume.requestFocus() } }

    Box(Modifier.fillMaxSize().background(P.Bg)) {
        LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
            item { Header(vm) }
            item {
                Row(Modifier.fillMaxWidth().height(300.dp).padding(start = 44.dp, end = 44.dp, top = 34.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    // ---- left: what to pick back up
                    Column(Modifier.width(400.dp).padding(top = 18.dp)) {
                        if (hero == null && heroChannel == null) {
                            Text(if (vm.loading) "LOADING YOUR TELLY…" else "NOTHING HERE YET", color = P.Yellow, fontFamily = P.Display, fontSize = 40.sp)
                            vm.error?.let { Text(it, color = P.Red, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp)) }
                            if (!vm.loading) PopButton("Try again", { vm.refresh() }, Modifier.padding(top = 18.dp), vm, primary = true, focusRequester = resume)
                        } else {
                            Text(
                                if (hero != null) "CARRY ON WATCHING" else "ON NOW",
                                color = P.Ink, fontFamily = P.Display, fontSize = 10.sp,
                                modifier = Modifier.background(P.Pink).padding(horizontal = 7.dp, vertical = 4.dp),
                            )
                            Text(
                                (hero?.title ?: heroChannel?.let { vm.nowNext(it).first?.title ?: it.name } ?: "").uppercase(),
                                color = P.Yellow, fontFamily = P.Display, fontSize = 52.sp, lineHeight = 50.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                style = TextStyle(shadow = Shadow(P.Pink, Offset(7f, 7f), 0f)),
                                modifier = Modifier.padding(top = 12.dp),
                            )
                            Text(
                                if (hero != null) "${hero.subtitle} — you're ${mins(hero.positionMs)} in."
                                else "${heroChannel?.name} · ${vm.categoryName(heroChannel?.categoryId)}",
                                color = P.Paper, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (hero != null) {
                                    PopButton("▶ Resume", { vm.playResume(hero) }, vm = vm, primary = true, focusRequester = resume)
                                    PopButton("Start over", { vm.playResume(hero.copy(positionMs = 0)) }, vm = vm)
                                    if (hero.kind == "episode") PopButton("Episodes", {
                                        hero.ref.split('|').firstOrNull()?.toIntOrNull()?.let { vm.openSeriesById(it, hero.title, hero.image) }
                                    }, vm = vm)
                                } else if (heroChannel != null) {
                                    PopButton("▶ Watch live", { vm.playChannel(heroChannel) }, vm = vm, primary = true, focusRequester = resume)
                                    PopButton("● Record", { vm.recordNow(heroChannel) }, vm = vm)
                                    PopButton("Multiview", { vm.openMultiview(heroChannel) }, vm = vm)
                                }
                            }
                        }
                    }
                    // ---- right: the Pop Wall
                    if (wall.isNotEmpty()) Row(Modifier.width(450.dp).fillMaxHeight().padding(bottom = 26.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        WallTile(vm, wall[0], Modifier.weight(1f).fillMaxHeight(), big = true)
                        if (wall.size > 1) Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            wall.drop(1).forEach { WallTile(vm, it, Modifier.weight(1f).fillMaxWidth(), big = false) }
                        }
                    }
                }
            }
            if (cont.isNotEmpty()) item {
                Row_(vm, "Carry on watching") {
                    items(cont, key = { it.key }) { r ->
                        PrintCard(vm, r.title, r.subtitle, "${mins(r.durationMs - r.positionMs)} left", r.image, r.key, r.progress, { vm.playResume(r) })
                    }
                }
            }
            val done = vm.recordings.filter { it.status == "done" || it.status == "recording" }.sortedByDescending { it.start }
            if (done.isNotEmpty()) item {
                Row_(vm, "Recordings") {
                    items(done, key = { it.id }) { rec ->
                        PrintCard(vm, rec.title, if (rec.status == "recording") "● Recording now" else "● ${rec.channel}", hhmm(rec.start), null, rec.id, null, { vm.playRecording(rec) })
                    }
                }
            }
            val favs = vm.favouriteChannels
            if (favs.isNotEmpty()) item { ChannelRow(vm, "Your channels", favs) }
            val recents = vm.recentChannelList.filter { it.streamId !in vm.favourites }
            if (recents.isNotEmpty()) item { ChannelRow(vm, "Watched lately", recents) }
            items(vm.categories.take(12), key = { "cat" + it.id }) { cat -> ChannelRow(vm, cat.name, vm.channelsIn(cat.id).take(30)) }
        }
    }
}

@Composable
private fun WallTile(vm: AppViewModel, w: WallItem, modifier: Modifier, big: Boolean) {
    val light = P.print(w.seed).second
    Tile(w.onClick, modifier, vm) {
        Box(Modifier.fillMaxSize().border(2.dp, P.Ink)) {
            PrintedArt(w.image, w.seed, Modifier.fillMaxSize())
            Text(w.tag.uppercase(), color = light, fontFamily = P.Display, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(8.dp).background(P.Ink).padding(horizontal = 5.dp, vertical = 3.dp))
            Text(
                w.title.uppercase(), color = light, fontFamily = P.Display, fontSize = if (big) 30.sp else 16.sp, lineHeight = if (big) 29.sp else 16.sp,
                maxLines = if (big) 3 else 2, overflow = TextOverflow.Ellipsis,
                style = TextStyle(shadow = Shadow(P.Ink, Offset(4f, 4f), 0f)),
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
            )
        }
    }
}

@Composable
private fun Row_(vm: AppViewModel, title: String, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Column(Modifier.padding(top = 22.dp)) {
        SectionTitle(title, Modifier.padding(start = 44.dp, bottom = 10.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 44.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(17.dp), content = content)
    }
}

@Composable
fun ChannelRow(vm: AppViewModel, title: String, list: List<Channel>) {
    Row_(vm, title) {
        items(list, key = { it.streamId }) { c ->
            val (now, _) = vm.nowNext(c)
            PrintCard(
                vm, c.name, "Live · ${c.num}", now?.title ?: " ", c.icon, c.name,
                now?.progress(System.currentTimeMillis() / 1000), { vm.playChannel(c, list) },
                onFocused = { vm.loadEpg(c) },
            )
        }
    }
}
