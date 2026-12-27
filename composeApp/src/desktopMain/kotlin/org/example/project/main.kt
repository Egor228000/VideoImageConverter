package org.example.project

import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.kdroidfilter.platformtools.darkmodedetector.windows.setWindowsAdaptiveTitleBar
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import org.example.project.Theme.DarkColors
import org.example.project.Theme.LightColors
import org.example.project.Theme.MyAppTheme
import org.example.project.Theme.rememberSystemDarkTheme
import org.jetbrains.compose.resources.painterResource
import videoimageconverter.composeapp.generated.resources.Res
import videoimageconverter.composeapp.generated.resources.icons
import java.awt.Dimension

fun main() = application {
    val state = rememberWindowState(
        position = WindowPosition(Alignment.Center),
        size = DpSize(600.dp, 800.dp),
    )
    Window(
        onCloseRequest = ::exitApplication,
        title = "VideoImageConverter",
        state = state,
        icon = painterResource(Res.drawable.icons),
    ) {
        window.minimumSize = Dimension(560, 640)

        val isDarkTheme = rememberSystemDarkTheme()
        window.setWindowsAdaptiveTitleBar(isDarkTheme)

        val dialogSettings = remember { FileKitDialogSettings() }
        val appViewModel = remember { AppViewModel() }

        MyAppTheme(
            colorScheme = if (isDarkTheme) DarkColors else LightColors,
        ) {
            App(appViewModel, dialogSettings)
        }
    }
}
