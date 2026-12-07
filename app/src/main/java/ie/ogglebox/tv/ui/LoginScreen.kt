package ie.ogglebox.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ie.ogglebox.tv.AppViewModel

@Composable
fun LoginScreen(vm: AppViewModel) {
    var server by remember { mutableStateOf("https://") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    val colors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = P.Paper, unfocusedTextColor = P.Paper,
        focusedBorderColor = P.Yellow, unfocusedBorderColor = P.Line,
        focusedLabelColor = P.Yellow, unfocusedLabelColor = P.Muted, cursorColor = P.Yellow,
    )
    Box(Modifier.fillMaxSize().background(P.Bg), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(470.dp).background(P.Bg).border(3.dp, P.Paper).padding(34.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Logo(vm, height = 32.dp)
            Text("SIGN IN WITH YOUR IPTV LOGIN", color = P.Yellow, fontFamily = P.Display, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
            Text("Your details stay on this Shield.", color = P.Muted, fontSize = 14.sp)
            OutlinedTextField(server, { server = it }, label = { Text("Server address") }, singleLine = true, colors = colors,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().focusRequester(first))
            OutlinedTextField(user, { user = it }, label = { Text("Username") }, singleLine = true, colors = colors,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth())
            OutlinedTextField(pass, { pass = it }, label = { Text("Password") }, singleLine = true, colors = colors,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { vm.login(server, user, pass) }),
                modifier = Modifier.fillMaxWidth())
            vm.error?.let { Text(it, color = P.Red, fontSize = 14.sp) }
            PopButton(if (vm.loading) "Signing in…" else "Sign in", { if (!vm.loading) vm.login(server, user, pass) }, vm = vm, primary = true)
        }
    }
}
