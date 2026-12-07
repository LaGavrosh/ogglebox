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
import ie.ogglebox.tv.ui.HomeScreen
import ie.ogglebox.tv.ui.IntroScreen
import ie.ogglebox.tv.ui.LiveScreen
import ie.ogglebox.tv.ui.LoginScreen
import ie.ogglebox.tv.ui.MultiviewScreen
import ie.ogglebox.tv.ui.P
import ie.ogglebox.tv.ui.PlayerScreen
import ie.ogglebox.tv.ui.RecordingsScreen
import ie.ogglebox.tv.ui.SeriesDetailScreen
import ie.ogglebox.tv.ui.SeriesScreen
import ie.ogglebox.tv.ui.SettingsScreen
import kotlinx.coroutines.delay

class OggleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        createRecordingChannel(this)
        SeriesWorker.enqueue(this)
        Scheduler.rearmAll(this)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { OggleBoxApp() }
    }
}

@Composable
fun OggleBoxApp(vm: AppViewModel = viewModel()) {
    MaterialTheme(colorScheme = darkColorScheme(primary = P.Yellow, background = P.Bg, surface = P.Bg, onSurface = P.Paper, onBackground = P.Paper)) {
        Box(Modifier.fillMaxSize().background(P.Bg)) {
            BackHandler(enabled = vm.screen != Screen.Home && vm.screen != Screen.Login && vm.screen != Screen.Intro && vm.screen != Screen.Player) {
                vm.back()
            }
            when (vm.screen) {
                Screen.Intro -> IntroScreen { vm.introDone() }
                Screen.Login -> LoginScreen(vm)
                Screen.Home -> HomeScreen(vm)
                Screen.Live -> LiveScreen(vm)
                Screen.Films -> FilmsScreen(vm)
                Screen.Series -> SeriesScreen(vm)
                Screen.SeriesDetail -> SeriesDetailScreen(vm)
                Screen.Player -> PlayerScreen(vm)
                Screen.Multiview -> MultiviewScreen(vm)
                Screen.Recordings -> RecordingsScreen(vm)
                Screen.Settings -> SettingsScreen(vm)
            }
            vm.toast?.let { msg ->
                LaunchedEffect(msg) { delay(4500); vm.toast = null }
                Text(
                    msg, color = P.Ink, fontSize = 18.sp, fontFamily = P.Display,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp)
                        .background(P.Yellow).padding(horizontal = 22.dp, vertical = 12.dp),
                )
            }
        }
    }
}
