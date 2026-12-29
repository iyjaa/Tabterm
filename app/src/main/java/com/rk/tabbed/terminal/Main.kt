package com.rk.tabbed.terminal

import androidx.annotation.Keep
import com.rk.activities.main.MainActivity
import com.rk.commands.ActionContext
import com.rk.commands.Command
import com.rk.commands.CommandProvider
import com.rk.commands.ToolbarConfiguration
import com.rk.extension.ExtensionAPI
import com.rk.extension.ExtensionContext
import com.rk.icons.Icon

private const val BUILT_IN = "global.terminal"

@Keep
@Suppress("unused")
class Main(context: ExtensionContext) : ExtensionAPI(context) {
    private val command = object : Command() {
        override val id: String = "tabbed_terminal"

        override fun getLabel(): String = "Terminal Tab"

        override fun getIcon(): Icon = Icon.VectorIcon(LucideTerminal)

        override fun execute(context: ActionContext) {
            if (com.rk.exec.isTerminalInstalled()) {
                val tabManager = MainActivity.instance?.viewModel?.tabManager ?: return
                val used = tabManager.tabs.map { it.name }.toSet()
                val number = generateSequence(1) { it + 1 }.first { "Tab $it" !in used }
                tabManager.addTab(
                    TerminalTab("Tab $number"),
                    switchToTab = true,
                    checkDuplicate = false,
                )
            } else {
                CommandProvider.getForId(BUILT_IN)?.perform(context)
            }
        }
    }

    private fun removeStale() {
        ToolbarConfiguration.globalCommands.value
            .filter { it.id == command.id }
            .forEach { ToolbarConfiguration.removeGlobalToolbarCommand(it) }
        CommandProvider.getForId(command.id)?.let { CommandProvider.unregisterCommand(it) }
    }

    override fun onLoad() {
        removeStale()
        CommandProvider.registerCommand(command)
        ToolbarConfiguration.removeGlobalToolbarCommand(BUILT_IN)
        ToolbarConfiguration.addGlobalToolbarCommand(command, index = 1)
        ToolbarConfiguration.removeEditorToolbarCommand(BUILT_IN)
        ToolbarConfiguration.addEditorToolbarCommand(command.id, index = 6)
    }

    override fun onDispose() {
        ToolbarConfiguration.removeGlobalToolbarCommand(command)
        ToolbarConfiguration.removeEditorToolbarCommand(command.id)
        CommandProvider.unregisterCommand(command)
        ToolbarConfiguration.addGlobalToolbarCommand(BUILT_IN, index = 1)
        ToolbarConfiguration.addEditorToolbarCommand(BUILT_IN, index = 6)
    }
}
