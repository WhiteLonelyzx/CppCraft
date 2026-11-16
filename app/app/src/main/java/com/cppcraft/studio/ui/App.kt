package com.cppcraft.studio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.cppcraft.studio.data.HardwareKeyboardWatcher
import com.cppcraft.studio.data.PointerWatcher
import com.cppcraft.studio.i18n.I18n
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cppcraft.studio.IdeViewModel
import com.cppcraft.studio.MainActivity
import com.cppcraft.studio.Screen
import kotlinx.coroutines.launch

@Composable
fun CppCraftApp(vm: IdeViewModel = viewModel()) {
    I18n.apply(vm.settings.language)
    LaunchedEffect(Unit) {
        val prompt = MainActivity.pendingAiPrompt
        if (prompt != null) {
            MainActivity.pendingAiPrompt = null
            vm.openAiWithPrompt(prompt)
        }
    }
    val systemDark = isSystemInDarkTheme()
    val dark = when (vm.settings.themeMode) {
        "light" -> false
        "system" -> systemDark
        else -> vm.settings.darkTheme
    }
    CppCraftTheme(dark = dark) {
        val palette = if (dark) DarkEditor else LightEditor
        val context = LocalContext.current
        val keyboardWatcher = remember { HardwareKeyboardWatcher(context) }
        val pointerWatcher = remember { PointerWatcher(context) }
        val applyFocusMode: () -> Unit = {
            val activity = context as? android.app.Activity
            if (activity != null) {
                val mode = if (vm.effectiveHideSoftKeyboard) {
                    android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or
                        android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                } else {
                    android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                }
                activity.window.setSoftInputMode(mode)
            }
        }
        DisposableEffect(Unit) {
            fun apply(connected: Boolean) {
                vm.updateHardwareKeyboard(connected)
                applyFocusMode()
            }
            vm.updatePointer(pointerWatcher.isPointerConnected())
            pointerWatcher.start { connected -> vm.updatePointer(connected) }
            apply(keyboardWatcher.isConnected())
            keyboardWatcher.start { connected -> apply(connected) }
            onDispose {
                keyboardWatcher.stop()
                pointerWatcher.stop()
                (context as? android.app.Activity)?.window?.setSoftInputMode(
                    android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
                )
            }
        }
        LaunchedEffect(vm.effectiveHideSoftKeyboard) { applyFocusMode() }
        val snackbarHostState = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()

        LaunchedEffect(vm.snackbarNonce) {
            vm.message?.let { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
                vm.clearMessage()
            }
        }

        BackHandler(enabled = vm.screen != Screen.Projects && vm.screen != Screen.Toolchain && vm.screen != Screen.Boot) {
            when (vm.screen) {
                Screen.Workspace -> vm.closeProject()
                Screen.Settings, Screen.About -> vm.go(Screen.Projects)
                Screen.BuildOptions -> vm.go(Screen.Workspace)
                Screen.Ai -> vm.go(if (vm.project != null) Screen.Workspace else Screen.Projects)
                else -> Unit
            }
        }

        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            when (vm.screen) {
                Screen.Boot -> BootScreen()
                Screen.Toolchain -> ToolchainScreen(vm)
                Screen.Projects -> ProjectsScreen(vm)
                Screen.Workspace -> WorkspaceScreen(vm, palette)
                Screen.BuildOptions -> BuildOptionsScreen(vm)
                Screen.Settings -> SettingsScreen(vm)
                Screen.About -> AboutScreen(vm)
                Screen.Ai -> AiScreen(vm)
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) { data ->
                Snackbar(data, containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHighest)
            }
        }
        }
    }
}
