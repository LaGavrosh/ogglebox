package ie.ogglebox.tv.ui

import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.Playable
import kotlinx.coroutines.delay
import java.util.Locale

/** One audio or subtitle track the viewer can pick. */
class TrackOpt(val name: String, val detail: String, val selected: Boolean, val playable: Boolean, val group: Tracks.Group, val index: Int)

fun tracksOf(player: Player, type: Int): List<TrackOpt> {
    var n = 0
    return player.currentTracks.groups.filter { it.type == type }.flatMap { g ->
        (0 until g.length).map { i ->
            n++
            val f = g.getTrackFormat(i)
            TrackOpt(language(f) ?: "Track $n", detail(f, type), g.isTrackSelected(i), g.getTrackSupport(i) == C.FORMAT_HANDLED, g, i)
        }
    }
}

private fun language(f: Format): String? {
    f.label?.takeIf { it.isNotBlank() }?.let { return it }
    val code = f.language?.takeIf { it.isNotBlank() && it !in setOf("und", "unk", "mis", "zxx", "qaa") } ?: return null
    val name = Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH)
    return if (name.isBlank() || name.equals(code, true)) code.uppercase() else name
}

private fun detail(f: Format, type: Int): String = buildList {
    if (type == C.TRACK_TYPE_AUDIO) {
        add(
            when (f.sampleMimeType) {
                MimeTypes.AUDIO_AC3 -> "Dolby Digital"
                MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> "Dolby Digital Plus"
                MimeTypes.AUDIO_AC4 -> "Dolby AC-4"
                MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_HD -> "DTS"
                MimeTypes.AUDIO_AAC -> "AAC"
                MimeTypes.AUDIO_MPEG -> "MP3"
                MimeTypes.AUDIO_MPEG_L2 -> "MP2"
                MimeTypes.AUDIO_OPUS -> "Opus"
                else -> f.sampleMimeType?.substringAfter('/')?.uppercase() ?: ""
            },
        )
        add(
            when (f.channelCount) {
                1 -> "Mono"; 2 -> "Stereo"; 6 -> "5.1"; 8 -> "7.1"
                Format.NO_VALUE -> ""
                else -> "${f.channelCount} ch"
            },
        )
        if (f.roleFlags and C.ROLE_FLAG_DESCRIBES_VIDEO != 0) add("Audio description")
    } else {
        if (f.roleFlags and C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND != 0) add("SDH")
        if (f.selectionFlags and C.SELECTION_FLAG_FORCED != 0) add("Forced")
    }
}.filter { it.isNotBlank() }.joinToString("  ·  ")

fun pickTrack(player: Player, t: TrackOpt, type: Int) {
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(type, false)
        .setOverrideForType(TrackSelectionOverride(t.group.mediaTrackGroup, t.index))
        .build()
}

fun subtitlesOff(player: Player) {
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        .build()
}

private class Row(val label: String, val trailing: String?, val action: () -> Unit)

/** The ▼ panel in the player: audio, subtitles, version, and record/favourite/multiview for live TV. */
@Composable
fun PlayerOptions(vm: AppViewModel, player: Player, item: Playable, tracksTick: Int, extra: List<Triple<String, String?, () -> Unit>> = emptyList(), onClose: () -> Unit) {
    var page by remember { mutableStateOf("main") }

    @Suppress("UNUSED_EXPRESSION") tracksTick // recompose when tracks change
    val audio = tracksOf(player, C.TRACK_TYPE_AUDIO)
    val subs = tracksOf(player, C.TRACK_TYPE_TEXT)
    val textOff = C.TRACK_TYPE_TEXT in player.trackSelectionParameters.disabledTrackTypes
    val ch = item.channel
    val versions = ch?.let { vm.versionsOf(it) } ?: emptyList()

    val rows: List<Row> = when (page) {
        "audio" -> audio.map { t ->
            Row((if (t.selected) "✓  " else "     ") + t.name, t.detail + if (!t.playable) "  ·  can't play" else "") {
                pickTrack(player, t, C.TRACK_TYPE_AUDIO); page = "main"
            }
        }
        "subs" -> listOf(Row((if (textOff || subs.none { it.selected }) "✓  " else "     ") + "Off", null) { subtitlesOff(player); page = "main" }) +
            subs.map { t ->
                Row((if (t.selected && !textOff) "✓  " else "     ") + t.name, t.detail.ifBlank { null }) {
                    pickTrack(player, t, C.TRACK_TYPE_TEXT); page = "main"
                }
            }
        "version" -> versions.map { v ->
            Row((if (v.streamId == ch?.streamId) "✓  " else "     ") + (v.quality ?: "Standard") + " version", "No. ${v.num}") {
                if (v.streamId != ch?.streamId) { vm.switchChannel(v); onClose() } else page = "main"
            }
        }
        else -> buildList {
            extra.forEach { (label, trailing, act) -> add(Row(label, trailing) { act(); onClose() }) }
            val a = audio.firstOrNull { it.selected }
            add(Row("Audio", a?.let { it.name + (if (it.detail.isNotBlank()) "  ·  ${it.detail}" else "") } ?: if (audio.isEmpty()) "None" else "Not playing") { if (audio.isNotEmpty()) page = "audio" })
            val s = subs.firstOrNull { it.selected }?.takeIf { !textOff }
            add(Row("Subtitles", if (subs.isEmpty()) "None available" else s?.name ?: "Off") { if (subs.isNotEmpty()) page = "subs" })
            if (versions.size > 1) add(Row("Version", (ch?.quality ?: "Standard") + "  ·  ${versions.size} available") { page = "version" })
            if (ch != null) {
                val (now, _) = vm.nowNext(ch)
                add(Row("● Record this", null) { vm.recordNow(ch); onClose() })
                if (now != null) add(Row("Record the series", now.title) { vm.recordSeries(ch, now.title); onClose() })
                add(Row(if (ch.streamId in vm.favourites) "Remove from My channels" else "Add to My channels", null) { vm.toggleFavourite(ch) })
                add(Row("Multiview", null) { onClose(); vm.openMultiview(ch) })
            }
        }
    }

    val first = remember(page) { FocusRequester() }
    LaunchedEffect(page) { delay(70); runCatching { first.requestFocus() } }
    val title = when (page) { "audio" -> "Audio"; "subs" -> "Subtitles"; "version" -> "Version"; else -> "Options" }

    TvDialog({ if (page == "main") onClose() else page = "main" }) {
    Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(340.dp).padding(14.dp).glass(false, RoundedCornerShape(24.dp)).background(Color(0xE612121A))) {
        Column(Modifier.padding(start = 16.dp, top = 20.dp, end = 14.dp)) {
            Text(title, color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            Text(if (page == "main") "OK to choose  ·  Back to close" else "Back for options", color = P.Faint, fontFamily = P.Sans, fontSize = 11.sp)
            LazyColumn(contentPadding = PaddingValues(top = 12.dp, bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                itemsIndexed(rows, key = { i, r -> "$page$i${r.label}" }) { i, r ->
                    Column {
                        MenuRow(vm, r.label, r.action, if (i == 0) first else null, trailing = r.trailing)
                    }
                }
            }
        }
    }
}
}
