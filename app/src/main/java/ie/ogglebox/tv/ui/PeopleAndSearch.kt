package ie.ogglebox.tv.ui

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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.data.Profile
import kotlinx.coroutines.delay

@Composable
private fun fieldColours() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = P.Text, unfocusedTextColor = P.Text,
    focusedBorderColor = Color.White, unfocusedBorderColor = P.Edge,
    focusedLabelColor = P.Text, unfocusedLabelColor = P.Faint, cursorColor = Color.White,
    focusedContainerColor = P.Glass, unfocusedContainerColor = P.Glass,
)

private val fieldText = TextStyle(fontFamily = P.Sans, fontWeight = FontWeight.Medium, fontSize = 16.sp)

@Composable
fun LoginScreen(vm: AppViewModel) {
    var server by remember { mutableStateOf("https://") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(460.dp).glass(false, RoundedCornerShape(28.dp)).padding(34.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Logo(vm, 26.dp)
            Text("Sign in with your IPTV login", color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(top = 8.dp))
            Text("Your details stay on this Shield.", color = P.Faint, fontFamily = P.Sans, fontSize = 13.sp)
            OutlinedTextField(server, { server = it }, label = { Text("Server address") }, singleLine = true, colors = fieldColours(), textStyle = fieldText,
                shape = RoundedCornerShape(14.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().focusRequester(first))
            OutlinedTextField(user, { user = it }, label = { Text("Username") }, singleLine = true, colors = fieldColours(), textStyle = fieldText,
                shape = RoundedCornerShape(14.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth())
            OutlinedTextField(pass, { pass = it }, label = { Text("Password") }, singleLine = true, colors = fieldColours(), textStyle = fieldText,
                shape = RoundedCornerShape(14.dp), visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { vm.login(server, user, pass) }), modifier = Modifier.fillMaxWidth())
            vm.error?.let { Text(it, color = P.Red, fontFamily = P.Sans, fontSize = 13.sp) }
            Pill(if (vm.loading) "Signing in…" else "Sign in", { if (!vm.loading) vm.login(server, user, pass) }, vm = vm, primary = true)
        }
    }
}

/** Who's watching? Each profile keeps its own Carry on watching and favourites. */
@Composable
fun ProfilesScreen(vm: AppViewModel) {
    var editing by remember { mutableStateOf<Profile?>(null) }
    var naming by remember { mutableStateOf<Profile?>(null) } // a Profile with blank id = a new one
    val first = remember { FocusRequester() }
    LaunchedEffect(vm.profiles.size) { delay(150); runCatching { first.requestFocus() } }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            EyesMark(vm, 90.dp)
            Text("Who's watching?", color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, modifier = Modifier.padding(top = 14.dp))
            Text("Hold OK on a profile to change it", color = P.Faint, fontFamily = P.Sans, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.padding(top = 36.dp), horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                vm.profiles.forEachIndexed { i, p ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Tile({ vm.selectProfile(p.id) }, vm = vm, shape = CircleShape, scaleBy = 1.1f,
                            focusRequester = if (p.id == vm.profileId || (i == 0 && vm.profiles.none { it.id == vm.profileId })) first else null,
                            onLongClick = { editing = p }) { Avatar(p, 112.dp) }
                        Text(p.name, color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp))
                    }
                }
                if (vm.profiles.size < 6) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Tile({ naming = Profile("", "", vm.profiles.size % 6) }, vm = vm, shape = CircleShape, scaleBy = 1.1f) { f ->
                        Box(Modifier.size(112.dp).glass(f, CircleShape), contentAlignment = Alignment.Center) {
                            Text("+", color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.Light, fontSize = 48.sp)
                        }
                    }
                    Text("Add profile", color = P.Sub, fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp))
                }
            }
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
    androidx.activity.compose.BackHandler { onDone() }
    fun save() { if (p.id.isBlank()) vm.addProfile(name) else vm.renameProfile(p.id, name); onDone() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.width(400.dp).glass(false, RoundedCornerShape(24.dp)).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(p, 72.dp)
            Text(if (p.id.isBlank()) "New profile" else "Rename", color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            OutlinedTextField(name, { name = it.take(20) }, label = { Text("Name") }, singleLine = true, colors = fieldColours(), textStyle = fieldText,
                shape = RoundedCornerShape(14.dp), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }), modifier = Modifier.fillMaxWidth().focusRequester(f))
            Pill("Save", { save() }, vm = vm, primary = true)
        }
    }
}

/** Search everything: channels, series and films. Type with the remote or press the mic on the keyboard. */
@Composable
fun SearchScreen(vm: AppViewModel) {
    val f = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(150); runCatching { f.requestFocus() } }
    val q = vm.query.trim()
    val ch = vm.searchChannels; val sr = vm.searchSeries; val mv = vm.searchMovies
    Column(Modifier.fillMaxSize()) {
        Header(vm)
        LazyColumn(contentPadding = PaddingValues(bottom = 48.dp)) {
            item {
                Column(Modifier.padding(start = 40.dp, end = 40.dp, top = 26.dp)) {
                    OutlinedTextField(
                        vm.query, { vm.query = it }, singleLine = true, colors = fieldColours(),
                        textStyle = TextStyle(fontFamily = P.Sans, fontWeight = FontWeight.Bold, fontSize = 22.sp),
                        placeholder = { Text("Search channels, series and films", color = P.Faint, fontFamily = P.Sans, fontSize = 18.sp) },
                        leadingIcon = { SearchIcon(P.Sub, 20.dp) },
                        shape = RoundedCornerShape(50), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier.width(640.dp).focusRequester(f),
                    )
                    val status = when {
                        q.length < 2 -> "Type at least two letters."
                        !vm.searchReady -> "Searching your whole library…"
                        ch.isEmpty() && sr.isEmpty() && mv.isEmpty() -> "Nothing found for “$q”."
                        else -> null
                    }
                    if (status != null) Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!vm.searchReady && q.length >= 2) EyesLoader(56.dp)
                        Text(status, color = P.Sub, fontFamily = P.Sans, fontSize = 14.sp)
                    }
                }
            }
            if (ch.isNotEmpty()) item {
                Shelf("Channels") {
                    items(ch, key = { it.streamId }) { c ->
                        val (now, _) = vm.nowNext(c)
                        ArtCard(vm, c.name, now?.title ?: "Live", c.icon, null, { vm.playChannel(c, ch) }, width = 170.dp, height = 96.dp,
                            fit = ContentScale.Fit, onFocused = { vm.loadEpg(c) })
                    }
                }
            }
            if (sr.isNotEmpty()) item {
                Shelf("Series") {
                    items(sr, key = { it.seriesId }) { s -> ArtCard(vm, s.name, null, s.cover, null, { vm.openSeries(s) }, width = 110.dp, height = 165.dp) }
                }
            }
            if (mv.isNotEmpty()) item {
                Shelf("Films") {
                    items(mv, key = { it.streamId }) { m ->
                        val r = vm.resumes.firstOrNull { it.key == "movie:${m.streamId}" }
                        ArtCard(vm, m.name, null, m.poster, r?.takeIf { !it.finished }?.progress, { vm.playMovie(m) }, width = 110.dp, height = 165.dp)
                    }
                }
            }
        }
    }
}
