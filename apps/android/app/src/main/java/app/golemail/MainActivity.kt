package app.golemail

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.golemail.ui.ComposeScreen
import app.golemail.ui.GolemailTheme
import app.golemail.ui.InboxScreen
import app.golemail.ui.SetupScreen
import app.golemail.ui.ThreadScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: MailViewModel by viewModels()

    private val consentLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        viewModel.onConsentResult(it.resultCode, it.data)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.consentRequests.collect { intent ->
                    consentLauncher.launch(IntentSenderRequest.Builder(intent).build())
                }
            }
        }
        setContent {
            GolemailTheme {
                App(viewModel)
            }
        }
    }
}

@Composable
private fun App(viewModel: MailViewModel) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.notices.collect { notice ->
            snackbar.currentSnackbarData?.dismiss()
            launch {
                val result = snackbar.showSnackbar(
                    message = notice.message,
                    actionLabel = if (notice.undo != null) "Undo" else null,
                    duration = SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) notice.undo?.invoke()
            }
        }
    }
    BackHandler(enabled = viewModel.canGoBack) { viewModel.back() }
    val host: @Composable () -> Unit = { SnackbarHost(snackbar) }

    when (val screen = viewModel.screen) {
        Screen.Setup -> SetupScreen(viewModel, host)
        Screen.Inbox -> InboxScreen(viewModel, host)
        is Screen.Thread -> ThreadScreen(viewModel, screen.id, host)
        is Screen.Compose -> ComposeScreen(viewModel, screen.draft, host)
    }
}
