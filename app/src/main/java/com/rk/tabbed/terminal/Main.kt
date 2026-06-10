package com.rk.tabbed.terminal

import android.app.Activity
import android.os.Bundle
import androidx.annotation.Keep
import com.rk.activities.main.MainActivity
import com.rk.commands.ActionContext
import com.rk.commands.Command
import com.rk.commands.CommandProvider
import com.rk.components.GlobalActionManager
import com.rk.extension.ExtensionAPI
import com.rk.extension.ExtensionContext
import com.rk.icons.Icon
import com.rk.tabbed.R
import com.rk.utils.toast
import com.rk.xededitor.BuildConfig

@Keep
@Suppress("unused")
class Main(context: ExtensionContext) : ExtensionAPI(context) {

    val command = object : Command(){
        override val id: String
            get() = "tabbed_terminal"

        override fun getLabel(): String {
            return "Terminal Tab"
        }

        override fun getIcon(): Icon {
            return Icon.VectorIcon(LucideTerminal)
        }

        override fun action(actionContext: ActionContext) {
            if (com.rk.exec.isTerminalInstalled()) {
                MainActivity.instance?.viewModel?.tabManager?.addTab(TerminalTab(), switchToTab = true)
            } else {
                CommandProvider.TerminalCommand.action(actionContext)
            }
        }

    }

    override fun onExtensionLoaded() {
        GlobalActionManager.removeCommand(CommandProvider.TerminalCommand)
        CommandProvider.registerCommand(command)
        GlobalActionManager.addCommand(command,1)
        CommandProvider.addEditorToolbarCommand(command.id, index = 6)

        if (com.rk.xededitor.BuildConfig.DEBUG){
            toast("extension loaded")
        }
    }

    override fun onUninstalled() {
        GlobalActionManager.addCommand(CommandProvider.TerminalCommand,1)
        GlobalActionManager.removeCommand(command)
        CommandProvider.unregisterCommand(command)
        CommandProvider.removeEditorToolbarCommand(command.id)
        CommandProvider.addEditorToolbarCommand(CommandProvider.TerminalCommand.id, index = 6)
    }

    override fun onUpdated() {
        // Called when this extension gets updated by user
    }

    override fun onActivityCreated(
        activity: Activity,
        savedInstanceState: Bundle?
    ) {
        // Will most likely never be called, as activities are usually created before the extensions are loaded
    }

    override fun onActivityDestroyed(activity: Activity) {}

    override fun onActivityPaused(activity: Activity) {}

    override fun onActivityResumed(activity: Activity) {
        GlobalActionManager.removeCommand(CommandProvider.TerminalCommand)
        CommandProvider.registerCommand(command)
        GlobalActionManager.addCommand(command,1)
        CommandProvider.addEditorToolbarCommand(command.id, index = 6)
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

    override fun onActivityStarted(activity: Activity) {}

    override fun onActivityStopped(activity: Activity) {}
}