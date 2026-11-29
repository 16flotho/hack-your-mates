package com.hackyourmates.app.ui

import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.hackyourmates.app.BuildConfig
import kotlinx.coroutines.delay

/**
 * Debug builds only: writes the texts visible on screen to logcat (tag `HYM_SCREEN`)
 * whenever they change, plus a heartbeat every 2 s. The pitch deck (`presentation/`)
 * reads them to explain what each phone shows. This is much faster than
 * `uiautomator dump`, which waits for animations to settle (up to ~10 s).
 *
 * Protocol, one logcat line each: `B` (begin), `T <text>` per text, `E` (end).
 */
@Composable
fun ScreenTextReporter() {
    if (!BuildConfig.DEBUG) return
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(view, lifecycle) {
        val root = view as? ViewRootForTest ?: return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last: List<String>? = null
            var lastSent = 0L
            while (true) {
                val texts = runCatching {
                    buildList { collect(root.semanticsOwner.unmergedRootSemanticsNode, this) }
                }.getOrNull()
                val now = SystemClock.uptimeMillis()
                if (texts != null && (texts != last || now - lastSent > HEARTBEAT_MS)) {
                    Log.i(TAG, "B")
                    texts.forEach { Log.i(TAG, "T $it") }
                    Log.i(TAG, "E")
                    last = texts
                    lastSent = now
                }
                delay(POLL_MS)
            }
        }
    }
}

private fun collect(node: SemanticsNode, out: MutableList<String>) {
    val config = node.config
    config.getOrNull(SemanticsProperties.Text)?.forEach { out.addClean(it.text) }
    config.getOrNull(SemanticsProperties.EditableText)?.let { out.addClean(it.text) }
    config.getOrNull(SemanticsProperties.ContentDescription)?.forEach { out.addClean(it) }
    node.children.forEach { collect(it, out) }
}

private fun MutableList<String>.addClean(text: String) {
    val clean = text.replace(Regex("\\s*\\n\\s*"), " ").trim().take(500)
    if (clean.isNotEmpty()) add(clean)
}

private const val TAG = "HYM_SCREEN"
private const val POLL_MS = 250L
private const val HEARTBEAT_MS = 2000L
