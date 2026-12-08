package com.example.morpheenum

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Scaffold
import androidx.compose.material.Text
import androidx.compose.material.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.morpheenum.ui.DoneScreen
import com.example.morpheenum.ui.HomeScreen
import com.example.morpheenum.ui.MainViewModel
import com.example.morpheenum.ui.Phase
import com.example.morpheenum.ui.QueueScreen
import com.example.morpheenum.ui.ReviewScreen
import com.example.morpheenum.ui.theme.MorpheEnumTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // The add queue advances when the user returns from Morphe.
        lifecycle.addObserver(LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> vm.onHostStopped()
                Lifecycle.Event.ON_RESUME -> vm.onHostResumed()
                else -> Unit
            }
        })

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.launchRequests.collect(::openInMorphe)
            }
        }

        setContent {
            MorpheEnumTheme {
                val state by vm.state.collectAsStateWithLifecycle()

                BackHandler(enabled = state.phase == Phase.REVIEW) { vm.backToHome() }
                BackHandler(enabled = state.phase == Phase.DONE) { vm.finish() }

                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text(stringResource(R.string.app_name)) },
                            windowInsets = WindowInsets.statusBars,
                            backgroundColor = if (MaterialTheme.colors.isLight) MaterialTheme.colors.primary
                            else MaterialTheme.colors.surface,
                        )
                    },
                    modifier = Modifier.fillMaxSize(),
                ) { innerPadding ->
                    val content = Modifier
                        .padding(innerPadding)
                        .navigationBarsPadding()
                    when (state.phase) {
                        Phase.HOME, Phase.SCANNING, Phase.FETCHING -> HomeScreen(state, vm, content)
                        Phase.REVIEW -> ReviewScreen(state, vm, content)
                        Phase.ADDING -> QueueScreen(state, vm, content)
                        Phase.DONE -> DoneScreen(state, vm, content)
                    }
                }
            }
        }
    }

    /**
     * Opens the add-source link in Morphe Manager directly. The web page itself only redirects to
     * an intent for the same https URL with package [MORPHE_PACKAGE], so we skip the browser.
     * If Morphe isn't installed (or doesn't take the link), fall back to the browser page.
     */
    private fun openInMorphe(deepLink: String) {
        val view = Intent(Intent.ACTION_VIEW, deepLink.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
        val launched = listOf(Intent(view).setPackage(MORPHE_PACKAGE), view).any { intent ->
            try {
                startActivity(intent)
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }
        if (launched) vm.onLaunched(deepLink) else vm.onLaunchFailed(deepLink)
    }

    private companion object {
        const val MORPHE_PACKAGE = "app.morphe.manager"
    }
}
