package com.rk.tabbed.terminal

import android.app.Activity
import android.os.Bundle
import androidx.annotation.Keep
import com.rk.activities.main.MainActivity
import com.rk.commands.ActionContext
import com.rk.commands.Command
import com.rk.commands.CommandProvider
import com.rk.commands.ToolbarConfiguration
import com.rk.extension.ExtensionAPI
import com.rk.extension.ExtensionContext
import com.rk.icons.Icon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

private const val BUILT_IN = "global.terminal"
private const val BUILT_IN_CLASS = "com.rk.commands.global.TerminalCommand"
private const val OLD_ID = "tabbed_terminal"

@Keep
@Suppress("unused")
class Main(context: ExtensionContext) : ExtensionAPI(context) {
    private var scope: CoroutineScope? = null
    private var builtIn: Command? = null

    private val command =
        object : Command() {
            override val id: String = BUILT_IN

            override fun getLabel(): String = "Terminal"

            override fun getIcon(): Icon = Icon.ResourceIcon(com.rk.resources.drawables.terminal)

            override fun execute(context: ActionContext) {
                if (com.rk.exec.isTerminalInstalled()) {
                    openTab()
                } else {
                    builtIn?.perform(context)
                }
            }
        }

    private fun openTab() {
        val tabManager = MainActivity.instance?.viewModel?.tabManager ?: return
        val used = tabManager.tabs.map { it.name }.toSet()
        val number = generateSequence(1) { it + 1 }.first { "Tab $it" !in used }
        tabManager.addTab(TerminalTab("Tab $number"), switchToTab = true, checkDuplicate = false)
    }

    override fun onActivityCreated(p0: Activity, p1: Bundle?) {
        if (p0.javaClass.name != "com.rk.activities.terminal.Terminal") return
        if (p1 != null || com.rk.exec.pendingCommand != null) return
        if (!com.rk.exec.isTerminalInstalled()) return

        p0.runOnUiThread {
            p0.finish()
            openTab()
        }
    }

    private fun isBuiltIn(other: Command) = other.javaClass.name == BUILT_IN_CLASS

    private fun replaceInToolbar(list: List<Command>) {
        val index = list.indexOfFirst { isBuiltIn(it) }
        if (index < 0) return
        builtIn = list[index]
        ToolbarConfiguration.removeGlobalToolbarCommand(list[index])
        ToolbarConfiguration.addGlobalToolbarCommand(command, index)
    }

    private fun replaceInCommands(list: List<Command>) {
        val original = list.firstOrNull { isBuiltIn(it) } ?: return
        builtIn = original
        CommandProvider.unregisterCommand(original)
    }

    override fun onLoad() {
        ToolbarConfiguration.globalCommands.value
            .filter { it.id == OLD_ID || (it.id == BUILT_IN && !isBuiltIn(it)) }
            .forEach { ToolbarConfiguration.removeGlobalToolbarCommand(it) }
        CommandProvider.commandList.value
            .filter { it.id == OLD_ID || (it.id == BUILT_IN && !isBuiltIn(it)) }
            .forEach { CommandProvider.unregisterCommand(it) }
        ToolbarConfiguration.removeEditorToolbarCommand(OLD_ID)
        ToolbarConfiguration.addEditorToolbarCommand(BUILT_IN)

        CommandProvider.registerCommand(command)

        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        newScope.launch { CommandProvider.commandList.collect { replaceInCommands(it) } }
        newScope.launch { ToolbarConfiguration.globalCommands.collect { replaceInToolbar(it) } }
        scope = newScope
    }

    override fun onDispose() {
        scope?.cancel()
        scope = null

        ToolbarConfiguration.removeGlobalToolbarCommand(command)
        CommandProvider.unregisterCommand(command)
        builtIn?.let {
            CommandProvider.registerCommand(it)
            ToolbarConfiguration.addGlobalToolbarCommand(it, index = 1)
        }
    }
}
