package com.hackyourmates.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hackyourmates.app.data.AppDeepLink
import com.hackyourmates.app.data.DeepLinkParser
import com.hackyourmates.app.ui.AppViewModel
import com.hackyourmates.app.ui.HackYourMatesAppRoot
import com.hackyourmates.app.ui.ScreenTextReporter
import com.hackyourmates.app.ui.theme.HackYourMatesTheme
import com.hackyourmates.app.calls.IncomingCalls

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()
    private var pendingDeepLink by mutableStateOf<AppDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        pendingDeepLink = DeepLinkParser.parse(intent?.dataString)
        handleIncomingCall(intent)

        setContent {
            HackYourMatesTheme {
                HackYourMatesAppRoot(
                    viewModel = viewModel,
                    pendingDeepLink = pendingDeepLink,
                    onDeepLinkHandled = { pendingDeepLink = null },
                )
                ScreenTextReporter()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingCall(intent)
        val parsed = DeepLinkParser.parse(intent.dataString)
        if (parsed != null) {
            pendingDeepLink = parsed
        }
    }

    private fun handleIncomingCall(intent: Intent?) {
        val id = intent?.getStringExtra(IncomingCalls.EXTRA_ID) ?: return
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        viewModel.openPushedCall(id, intent.getBooleanExtra(IncomingCalls.EXTRA_ANSWER, false))
        intent.removeExtra(IncomingCalls.EXTRA_ID)
    }

    override fun onStart() {
        super.onStart()
        IncomingCalls.appVisible = true
    }

    override fun onStop() {
        IncomingCalls.appVisible = false
        setShowWhenLocked(false)
        setTurnScreenOn(false)
        super.onStop()
    }
}
