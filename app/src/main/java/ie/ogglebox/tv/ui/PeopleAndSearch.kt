package ie.ogglebox.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.Screen
import ie.ogglebox.tv.data.Profile
import kotlinx.coroutines.delay

@Composable
private fun fieldColours() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = P.Text, unfocusedTextColor = P.Text,
    focusedBorderColor = Color.White, unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
    focusedLabelColor = P.Text, unfocusedLabelColor = P.Faint, cursorColor = Color.White,
    focusedContainerColor = P.Glass, unfocusedContainerColor = P.Glass,
)

@Composable
fun LoginScreen(vm: AppViewModel) {
    var server by remember { mutableStateOf("https://") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.width(380.dp).clip(RoundedCornerShape(20.dp)).background(P.Card).border(1.dp, P.Edge, RoundedCornerShape(20.dp)).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Logo(vm, 18.dp)
            Text("Sign in", style = T.Title, modifier = Modifier.padding(top = 6.dp))
            Text("Use your IPTV login. It stays on this Shield.", style = T.Meta)
            OutlinedTextField(server, { server = it }, label = { Text("Server address") }, singleLine = true, colors = fieldColours(), textStyle = T.Item.copy(fontSize = 14.sp),
                shape = RoundedCornerShape(10.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth().focusRequester(first))
            OutlinedTextField(user, { user = it }, label = { Text("Username") }, singleLine = true, colors = fieldColours(), textStyle = T.Item.copy(fontSize = 14.sp),
                shape = RoundedCornerShape(10.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(pass, { pass = it }, label = { Text("Password") }, singleLine = true, colors = fieldColours(), textStyle = T.Item.copy(fontSize = 14.sp),
                shape = RoundedCornerShape(10.dp), visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { vm.login(server, user, pass) }), modifier = Modifier.fillMaxWidth())
            vm.error?.let { Text(it, style = T.Meta.copy(color = P.Red)) }
            Pill(if (vm.loading) "Signing in…" else "Sign in", { if (!vm.loading) vm.login(server, user, pass) }, vm = vm, primary = true)
        }
    }
}

/** Who's watching? */
@Composable
fun ProfilesScreen(vm: AppViewModel) {
    var editing by remember { mutableStateOf<Profile?>(null) }
    var naming by remember { mutableStateOf<Profile?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(vm.profiles.size) { delay(150); runCatching { first.requestFocus() } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Who's watching?", style = T.Display)
            Row(Modifier.padding(top = 30.dp), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                vm.profiles.forEachIndexed { i, p ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Tile({ vm.selectProfile(p.id) }, vm = vm, shape = CircleShape, scaleBy = 1.1f,
                            focusRequester = if (p.id == vm.profileId || (i == 0 && vm.profiles.none { it.id == vm.profileId })) first else null,
                            onLongClick = { editing = p }) { Avatar(p, 88.dp) }
                        Text(p.name, style = T.Item.copy(fontSize = 13.sp), modifier = Modifier.padding(top = 10.dp))
                    }
                }
                if (vm.profiles.size < 6) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Tile({ naming = Profile("", "", vm.profiles.size % 6) }, vm = vm, shape = CircleShape, scaleBy = 1.1f) { f ->
                        Box(Modifier.size(88.dp).background(if (f) Color.White else P.Glass, CircleShape), contentAlignment = Alignment.Center) {
                            Text("+", style = T.Display.copy(fontWeight = FontWeight.Normal, color = if (f) P.Ink else P.Text))
                        }
                    }
                    Text("Add profile", style = T.Item.copy(fontSize = 13.sp, color = P.Sub), modifier = Modifier.padding(top = 10.dp))
                }
            }
            Text("Hold OK on a profile to edit it", style = T.Small, modifier = Modifier.padding(top = 26.dp))
        }
        editing?.let { p ->
            OptionsSheet(vm, p.name, "Profile", buildList<Pair<String, () -> Unit>> {
                add("Rename" to { naming = p })
                add("Change colour" to { vm.recolourProfile(p.id) })
                if (vm.profiles.size > 1) add("Delete profile" to { vm.deleteProfile(p.id) })
            }) { editing = null }
        }
        naming?.let { p -> NameSheet(vm, p) { naming = null } }
    }
}

@Composable
private fun NameSheet(vm: AppViewModel, p: Profile, onDone: () -> Unit) {
    var name by remember { mutableStateOf(p.name) }
    val f = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80); runCatching { f.requestFocus() } }
    fun save() { if (p.id.isBlank()) vm.addProfile(name) else vm.renameProfile(p.id, name); onDone() }
    TvDialog({ onDone() }) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(320.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xF21A1A21)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(p, 60.dp)
            Text(if (p.id.isBlank()) "New profile" else "Rename", style = T.Title.copy(fontSize = 17.sp))
            OutlinedTextField(name, { name = it.take(20) }, label = { Text("Name") }, singleLine = true, colors = fieldColours(), textStyle = T.Item.copy(fontSize = 14.sp),
                shape = RoundedCornerShape(10.dp), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }), modifier = Modifier.fillMaxWidth().focusRequester(f))
            Pill("Save", { save() }, vm = vm, primary = true)
        }
    }
    }
}

/** The profile menu: switch person, settings, updates. */
@Composable
fun ProfileMenu(vm: AppViewModel) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(60); runCatching { first.requestFocus() } }
    fun go(a: () -> Unit) { vm.profileMenu = false; a() }
    TvDialog({ vm.profileMenu = false }) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))) {
        Column(
            Modifier.align(Alignment.TopEnd).padding(top = 50.dp, end = H_PAD.dp - 8.dp).width(250.dp)
                .clip(RoundedCornerShape(16.dp)).background(Color(0xF71A1A21)).border(1.dp, P.Edge, RoundedCornerShape(16.dp)).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Avatar(vm.profile, 30.dp)
                Column {
                    Text(vm.profile?.name ?: "", style = T.Item.copy(fontSize = 13.sp))
                    Text("Watching now", style = T.Small)
                }
            }
            if (vm.update != null) MenuRow(vm, "Update OTB", { go { vm.go(Screen.Settings) } }, first, "New")
            MenuRow(vm, "Switch profile", { go { vm.go(Screen.Profiles) } }, if (vm.update == null) first else null)
            MenuRow(vm, "Settings", { go { vm.go(Screen.Settings) } })
            MenuRow(vm, "Multiview", { go { vm.openMultiview() } })
        }
    }
    }
}

/** Search everything: channels, series and films. */
@Composable
fun SearchScreen(vm: AppViewModel) {
    val f = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(150); runCatching { f.requestFocus() } }
    val q = vm.query.trim()
    val ch = vm.searchChannels; val sr = vm.searchSeries; val mv = vm.searchMovies
    LaunchedEffect(q) { vm.searchPerson(q) }
    Column(Modifier.fillMaxSize()) {
        Header(vm)
        LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
            item {
                Column(Modifier.padding(start = H_PAD.dp, end = H_PAD.dp, top = 18.dp, bottom = 10.dp)) {
                    OutlinedTextField(
                        vm.query, { vm.query = it }, singleLine = true, colors = fieldColours(),
                        textStyle = T.Title.copy(fontSize = 18.sp),
                        placeholder = { Text("Channels, series, films, actors…", style = T.Title.copy(fontSize = 18.sp, color = P.Faint, fontWeight = FontWeight.SemiBold)) },
                        leadingIcon = { SearchIcon(P.Sub, 16.dp) },
                        shape = RoundedCornerShape(50), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier.width(520.dp).focusRequester(f),
                    )
                    val status = when {
                        q.length < 2 -> "Type at least two letters, or use the mic on the keyboard."
                        !vm.searchReady -> "Searching your whole library…"
                        ch.isEmpty() && sr.isEmpty() && mv.isEmpty() -> "Nothing found for “$q”."
                        else -> null
                    }
                    if (status != null) Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!vm.searchReady && q.length >= 2) EyesLoader(44.dp)
                        Text(status, style = T.Meta)
                    }
                }
            }
            vm.person?.let { (name, found) ->
                val (films, shows) = found
                if (films.isNotEmpty()) item { Shelf("Films with $name") { items(films, key = { "p" + it.key }) { g -> FilmTile(vm, g) } } }
                if (shows.isNotEmpty()) item { Shelf("Series with $name") { items(shows, key = { "ps" + it.seriesId }) { s -> ArtCard(vm, s.name, s.name, s.cover, null, { vm.openSeries(s) }, width = 92.dp, height = 138.dp) } } }
            }
            if (ch.isNotEmpty()) item {
                Shelf("Channels") {
                    items(ch, key = { it.streamId }) { c ->
                        val (now, _) = vm.nowNext(c)
                        ChannelCard(vm, c.name, c.icon, now?.title, null, { vm.playChannel(c, ch) }, onFocused = { vm.loadEpg(c) }, quality = c.badge)
                    }
                }
            }
            if (sr.isNotEmpty()) item {
                Shelf("Series") { items(sr, key = { it.seriesId }) { s -> ArtCard(vm, s.name, s.name, s.cover, null, { vm.openSeries(s) }, width = 92.dp, height = 138.dp) } }
            }
            if (mv.isNotEmpty()) item {
                Shelf("Films") {
                    items(mv, key = { it.streamId }) { m ->
                        val r = vm.resumes.firstOrNull { it.key == "movie:${m.streamId}" }
                        ArtCard(vm, m.name, m.name, m.poster, r?.takeIf { !it.finished }?.progress, { vm.openFilm(m) }, width = 92.dp, height = 138.dp)
                    }
                }
            }
        }
    }
}
