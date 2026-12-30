package com.rk.tabbed.terminal

import android.content.*
import android.graphics.Typeface
import android.os.*
import android.util.Log
import android.view.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.blankj.utilcode.util.ClipboardUtils
import com.blankj.utilcode.util.KeyboardUtils
import com.rk.activities.main.MainActivity
import com.rk.editor.FontCache
import com.rk.file.*
import com.rk.settings.Settings
import com.rk.settings.editor.DEFAULT_TERMINAL_FONT_PATH
import com.rk.settings.terminal.DEFAULT_TERMINAL_EXTRA_KEYS
import com.rk.settings.terminal.TerminalCursorStyle
import com.rk.tabs.base.Tab
import com.rk.terminal.*
import com.rk.terminal.virtualkeys.*
import com.rk.theme.LocalThemeHolder
import com.rk.theme.ThemeHolder
import com.rk.utils.dpToPx
import com.rk.utils.logError
import com.termux.terminal.*
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import java.lang.ref.WeakReference
import java.util.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

class TerminalTab(private val sessionName: String, private val workDir: String? = null) : Tab() {
    override val name: String = sessionName
    override val icon: ImageVector = LucideTerminal
    override var title: String by mutableStateOf(sessionName)

    // Compose state, so the extra keys reconnect once the session is ready
    private var session: TerminalSession? by mutableStateOf(null)
    internal var terminalView: TerminalView? = null
    internal var virtualKeysView: VirtualKeysView? = null

    private var sessionBinder: SessionService.SessionBinder? = null
    private var isBound = false
    private val scope = CoroutineScope(Dispatchers.Main + Job())

    private val serviceConnection =
        object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                sessionBinder = service as SessionService.SessionBinder
                initTerminal()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                sessionBinder = null
            }
        }

    override fun onTabAdded() {
        val context = MainActivity.instance?.applicationContext ?: return
        val intent = Intent(context, SessionService::class.java)
        isBound = context.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    override fun onTabRemoved() {
        scope.cancel()
        // If registering with the service failed, it cannot stop the shell for us
        val registered = sessionBinder?.getSession(sessionName) != null
        if (registered) sessionBinder?.terminateSession(sessionName) else session?.finishIfRunning()
        session = null
        sessionBinder = null

        val context = MainActivity.instance?.applicationContext ?: return
        if (isBound) {
            isBound = false
            runCatching { context.unbindService(serviceConnection) }
                .onFailure { logError("Failed to unbind service: ${it.message}") }
        }
    }

    internal fun close() {
        MainActivity.instance?.viewModel?.tabManager?.removeTab(this)
    }

    private fun initTerminal() {
        val binder = sessionBinder ?: return
        val activity = MainActivity.instance ?: return
        val client = TabTerminalClient(WeakReference(this))

        val existingSession = binder.getSession(sessionName)
        if (existingSession != null) {
            session = existingSession
            session?.updateTerminalSessionClient(client)
        } else {
            // Reusing refactored MkSession.createSession which now takes Context
            val (newSession, pwd) =
                MkSession.createSession(
                    context = activity,
                    sessionClient = client,
                    sessionId = sessionName,
                )

            session = newSession
            // Register the session in the background service to keep it alive
            registerSessionInService(binder, session!!, workDir ?: pwd)
        }

        terminalView?.let {
            // FIX: Set client before attaching session to prevent NullPointerException
            it.setTerminalViewClient(client)
            it.attachSession(session)
        }
    }

    private fun registerSessionInService(
        binder: SessionService.SessionBinder,
        session: TerminalSession,
        pwd: String,
    ) {
        runCatching {
                val service = binder.getService()

                // Access private sessions map in SessionService via reflection
                val sessionsField =
                    service.javaClass.getDeclaredField("sessions").apply { isAccessible = true }
                @Suppress("UNCHECKED_CAST")
                (sessionsField.get(service) as MutableMap<String, TerminalSession>)[sessionName] =
                    session

                // The session list is a StateFlow
                val sessionListField =
                    service.javaClass.getDeclaredField("_sessionList").apply { isAccessible = true }
                @Suppress("UNCHECKED_CAST")
                val sessionList = sessionListField.get(service) as MutableStateFlow<List<String>>
                sessionList.value = sessionList.value + sessionName

                // Access private sessionWorkDirs in SessionService
                val sessionWorkDirsField =
                    service.javaClass.getDeclaredField("sessionWorkDirs").apply {
                        isAccessible = true
                    }
                @Suppress("UNCHECKED_CAST")
                (sessionWorkDirsField.get(service) as MutableMap<String, String>)[sessionName] = pwd

                // Update notification to show the new session count
                val updateNotificationMethod =
                    service.javaClass.getDeclaredMethod("updateNotification").apply {
                        isAccessible = true
                    }
                updateNotificationMethod.invoke(service)
            }
            .onFailure {
                logError("Failed to register session in Service: ${it.message}")
                it.printStackTrace()
            }
    }

    @Composable
    override fun Content() {
        val isDarkMode = isSystemInDarkTheme()
        val currentTheme = LocalThemeHolder.current
        val surfaceColor = MaterialTheme.colorScheme.surface.toArgb()
        val onSurfaceColor = MaterialTheme.colorScheme.onSurface.toArgb()

        Column(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    TerminalView(ctx, null).apply {
                        terminalView = this
                        setTextSize(dpToPx(Settings.terminal_font_size.toFloat(), ctx))
                        val fontPath = Settings.terminal_font_path
                        val font =
                            if (fontPath.isNotEmpty()) {
                                FontCache.getTypeface(
                                    ctx,
                                    fontPath,
                                    Settings.is_terminal_font_asset,
                                )
                            } else {
                                FontCache.getTypeface(ctx, DEFAULT_TERMINAL_FONT_PATH, true)
                            }
                        setTypeface(font ?: Typeface.MONOSPACE)

                        // If session is already initialized, attach it safely
                        session?.let {
                            setTerminalViewClient(
                                TabTerminalClient(WeakReference(this@TerminalTab))
                            )
                            attachSession(it)
                        }

                        post {
                            requestFocus()
                        }
                    }
                },
                modifier = Modifier.weight(1f),
                update = { view ->
                    applyColors(view, isDarkMode, currentTheme, surfaceColor, onSurfaceColor)
                },
            )

            AndroidView(
                factory = { ctx ->
                    VirtualKeysView(ctx, null).apply {
                        virtualKeysView = this
                        buttonTextColor = onSurfaceColor
                        runCatching {
                                reload(
                                    VirtualKeysInfo(
                                        Settings.terminal_extra_keys,
                                        "",
                                        VirtualKeysConstants.CONTROL_CHARS_ALIASES,
                                    )
                                )
                            }
                            .onFailure {
                                reload(
                                    VirtualKeysInfo(
                                        DEFAULT_TERMINAL_EXTRA_KEYS,
                                        "",
                                        VirtualKeysConstants.CONTROL_CHARS_ALIASES,
                                    )
                                )
                            }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(75.dp),
                update = { view ->
                    session?.let { view.virtualKeysViewClient = VirtualKeysListener(it) }
                },
            )
        }
    }

    private fun applyColors(
        view: TerminalView,
        isDarkMode: Boolean,
        currentTheme: ThemeHolder,
        surfaceColor: Int,
        onSurfaceColor: Int,
    ) {
        val terminalColors =
            if (isDarkMode) currentTheme.darkTerminalColors else currentTheme.lightTerminalColors
        view.onScreenUpdated()
        view.mEmulator?.mColors?.reset()
        TerminalColors.COLOR_SCHEME.updateWith(terminalColors)
        view.mEmulator?.mColors?.mCurrentColors?.apply {
            set(TextStyle.COLOR_INDEX_FOREGROUND, onSurfaceColor)
            set(TextStyle.COLOR_INDEX_BACKGROUND, surfaceColor)
            set(TextStyle.COLOR_INDEX_CURSOR, onSurfaceColor)
        }
        view.invalidate()
    }
}

class TabTerminalClient(private val tabRef: WeakReference<TerminalTab>) :
    TerminalViewClient, TerminalSessionClient {
    override fun onTextChanged(changedSession: TerminalSession) {
        tabRef.get()?.terminalView?.onScreenUpdated()
    }

    override fun onTitleChanged(changedSession: TerminalSession) {
        tabRef.get()?.let { tab -> changedSession.title?.let { tab.title = it } }
    }

    // Close on a clean exit. After an error the tab stays so the output can be read.
    override fun onSessionFinished(finishedSession: TerminalSession) {
        tabRef.get()?.terminalView?.onScreenUpdated()
        if (finishedSession.exitStatus == 0) tabRef.get()?.close()
    }

    override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
        ClipboardUtils.copyText("Terminal", text)
    }

    override fun onPasteTextFromClipboard(session: TerminalSession?) {
        val clip = ClipboardUtils.getText().toString()
        if (clip.isNotBlank()) session?.write(clip)
    }

    override fun onBell(session: TerminalSession) {}

    override fun onColorsChanged(session: TerminalSession) {}

    override fun onTerminalCursorStateChange(state: Boolean) {}

    override fun setTerminalShellPid(session: TerminalSession, pid: Int) {}

    override fun getTerminalCursorStyle(): Int =
        when (Settings.terminal_cursor_style) {
            TerminalCursorStyle.BAR.value -> TerminalEmulator.TERMINAL_CURSOR_STYLE_BAR
            TerminalCursorStyle.UNDERLINE.value -> TerminalEmulator.TERMINAL_CURSOR_STYLE_UNDERLINE
            else -> TerminalEmulator.TERMINAL_CURSOR_STYLE_BLOCK
        }

    override fun logError(tag: String?, message: String?) {
        Log.e(tag, message.toString())
    }

    override fun logWarn(tag: String?, message: String?) {
        Log.w(tag, message.toString())
    }

    override fun logInfo(tag: String?, message: String?) {
        Log.i(tag, message.toString())
    }

    override fun logDebug(tag: String?, message: String?) {
        Log.d(tag, message.toString())
    }

    override fun logVerbose(tag: String?, message: String?) {
        Log.v(tag, message.toString())
    }

    override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) {
        Log.e(tag, message, e)
    }

    override fun logStackTrace(tag: String?, e: Exception?) {
        e?.printStackTrace()
    }

    override fun onScale(scale: Float): Float {
        val fontScale = scale.coerceIn(11f, 45f)
        tabRef.get()?.terminalView?.setTextSize(fontScale.toInt())
        return fontScale
    }

    override fun onSingleTapUp(e: MotionEvent) {
        tabRef.get()?.terminalView?.let {
            it.requestFocus()
            KeyboardUtils.showSoftInput(it)
        }
    }

    override fun shouldBackButtonBeMappedToEscape(): Boolean = false

    override fun shouldEnforceCharBasedInput(): Boolean = true

    override fun shouldUseCtrlSpaceWorkaround(): Boolean = true

    override fun shouldSupportClipboardKeybindings(): Boolean =
        Settings.terminal_clipboard_keybindings

    override fun isTerminalViewSelected(): Boolean = true

    override fun copyModeChanged(copyMode: Boolean) {}

    // Enter closes a tab whose shell has already ended
    override fun onKeyDown(keyCode: Int, e: KeyEvent, session: TerminalSession): Boolean {
        if (keyCode != KeyEvent.KEYCODE_ENTER || session.isRunning) return false
        tabRef.get()?.close()
        return true
    }

    override fun onKeyUp(keyCode: Int, e: KeyEvent): Boolean = false

    override fun onLongPress(event: MotionEvent): Boolean = false

    override fun readControlKey(): Boolean =
        tabRef.get()?.virtualKeysView?.readSpecialButton(SpecialButton.CTRL, true) ?: false

    override fun readAltKey(): Boolean =
        tabRef.get()?.virtualKeysView?.readSpecialButton(SpecialButton.ALT, true) ?: false

    override fun readShiftKey(): Boolean =
        tabRef.get()?.virtualKeysView?.readSpecialButton(SpecialButton.SHIFT, true) ?: false

    override fun readFnKey(): Boolean =
        tabRef.get()?.virtualKeysView?.readSpecialButton(SpecialButton.FN, true) ?: false

    // The soft keyboard sends Enter as a code point instead of a key event
    override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession): Boolean {
        if (codePoint != '\r'.code || session.isRunning) return false
        tabRef.get()?.close()
        return true
    }

    override fun onEmulatorSet() {
        tabRef.get()?.terminalView?.setTerminalCursorBlinkerState(true, true)
    }
}
