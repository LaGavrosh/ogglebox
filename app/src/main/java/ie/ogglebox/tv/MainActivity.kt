package ie.ogglebox.tv

import android.app.Application
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import ie.ogglebox.tv.rec.SeriesWorker
import ie.ogglebox.tv.rec.Scheduler
import ie.ogglebox.tv.rec.createRecordingChannel
import ie.ogglebox.tv.ui.FilmsScreen
import ie.ogglebox.tv.ui.FilmDetailScreen
import ie.ogglebox.tv.ui.HomeScreen
import ie.ogglebox.tv.ui.IntroScreen
import ie.ogglebox.tv.ui.LiveScreen
import ie.ogglebox.tv.ui.LoginScreen
import ie.ogglebox.tv.ui.MultiviewScreen
import ie.ogglebox.tv.ui.P
import ie.ogglebox.tv.ui.ProfilesScreen
import ie.ogglebox.tv.ui.GuideScreen
import ie.ogglebox.tv.ui.ProfileMenu
import ie.ogglebox.tv.ui.SearchScreen
import ie.ogglebox.tv.ui.glass
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import ie.ogglebox.tv.ui.PlayerScreen
import ie.ogglebox.tv.ui.RecordingsScreen
import ie.ogglebox.tv.ui.SeriesDetailScreen
import ie.ogglebox.tv.ui.SeriesScreen
import ie.ogglebox.tv.ui.SettingsScreen
import kotlinx.coroutines.delay

class OggleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ie.ogglebox.tv.data.Xtream.cacheDir = java.io.File(filesDir, "lists").apply { mkdirs() }
        createRecordingChannel(this)
        SeriesWorker.enqueue(this)
        Scheduler.rearmAll(this)
    }
}

class MainActivity : ComponentActivity() {
    /**
     * The OK button, sorted once for the whole app:
     *  - a held OK sends a stream of repeat presses; those are dropped, so whatever gets focus
     *    when a menu opens can never be "pressed" by the same hold;
     *  - after a hold has opened a menu, the release of OK is swallowed too.
     */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val k = event.keyCode
        if (k == android.view.KeyEvent.KEYCODE_DPAD_CENTER || k == android.view.KeyEvent.KEYCODE_ENTER ||
            k == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER || k == android.view.KeyEvent.KEYCODE_BUTTON_A
        ) {
            if (event.action == android.view.KeyEvent.ACTION_DOWN) {
                if (event.repeatCount > 0) return true
                OkGuard.swallowRelease = false
            } else if (event.action == android.view.KeyEvent.ACTION_UP && OkGuard.swallowRelease) {
                OkGuard.swallowRelease = false
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { OggleBoxApp() }
    }
}

@Composable
fun OggleBoxApp(vm: AppViewModel = viewModel()) {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) vm.onLeave()
            if (e == androidx.lifecycle.Lifecycle.Event.ON_START) vm.onReturn()
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    MaterialTheme(colorScheme = darkColorScheme(primary = P.Text, background = P.Bg, surface = P.Bg, onSurface = P.Text, onBackground = P.Text)) {
        Box(Modifier.fillMaxSize().background(P.Bg)) {
            BackHandler(enabled = vm.screen != Screen.Home && vm.screen != Screen.Login && vm.screen != Screen.Intro && vm.screen != Screen.Player && vm.options == null && !vm.profileMenu) {
                vm.back()
            }
            when (vm.screen) {
                Screen.Intro -> IntroScreen { vm.introDone() }
                Screen.Login -> LoginScreen(vm)
                Screen.Profiles -> ProfilesScreen(vm)
                Screen.Search -> SearchScreen(vm)
                Screen.Home -> HomeScreen(vm)
                Screen.Live -> LiveScreen(vm)
                Screen.Guide -> GuideScreen(vm)
                Screen.Films -> FilmsScreen(vm)
                Screen.Series -> SeriesScreen(vm)
                Screen.SeriesDetail -> SeriesDetailScreen(vm)
                Screen.FilmDetail -> FilmDetailScreen(vm)
                Screen.Player -> PlayerScreen(vm)
                Screen.Multiview -> MultiviewScreen(vm)
                Screen.Recordings -> RecordingsScreen(vm)
                Screen.Settings -> SettingsScreen(vm)
            }
            if (vm.profileMenu) ProfileMenu(vm)
            vm.toast?.let { msg ->
                LaunchedEffect(msg) { delay(4500); vm.toast = null }
                Text(
                    msg, color = P.Text, fontSize = 12.sp, fontFamily = P.Sans, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp)
                        .glass(true, CircleShape).background(P.Bg.copy(alpha = 0.6f)).padding(horizontal = 22.dp, vertical = 12.dp),
                )
            }
        }
    }
}


/** Set when holding OK has opened a menu, so letting go of OK doesn't also pick something in it. */
object OkGuard { @Volatile var swallowRelease = false }
