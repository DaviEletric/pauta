package com.pauta.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pauta.app.ui.HomeScreen
import com.pauta.app.ui.PageScreen
import com.pauta.app.ui.PautaTheme
import com.pauta.app.ui.SearchScreen
import com.pauta.app.ui.SettingsScreen
import com.pauta.app.ui.TrashScreen

class MainActivity : ComponentActivity() {

    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PautaTheme(vm.themeMode, vm.appFont) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppRoot(vm)
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        vm.saveNow()
    }
}

@Composable
fun AppRoot(vm: AppViewModel) {
    if (vm.showLogin) {
        com.pauta.app.ui.LoginScreen(vm)
        return
    }
    val screen = vm.screen
    BackHandler(enabled = vm.markerMode || screen !is Screen.Home) {
        if (!vm.back()) vm.tab(Screen.Home)
    }
    when (screen) {
        is Screen.Editor -> PageScreen(vm, screen.pageId)
        Screen.Trash -> TrashScreen(vm)
        else -> {
            androidx.compose.material3.Scaffold(
                bottomBar = { BottomTabs(vm) },
            ) { pad ->
                when (screen) {
                    Screen.Search -> SearchScreen(vm, pad)
                    Screen.Settings -> SettingsScreen(vm, pad)
                    else -> HomeScreen(vm, pad)
                }
            }
        }
    }
}

@Composable
private fun BottomTabs(vm: AppViewModel) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        val items = listOf(
            Triple(Screen.Home, Icons.Filled.Home, "Início"),
            Triple(Screen.Search, Icons.Filled.Search, "Buscar"),
            Triple(Screen.Settings, Icons.Filled.Settings, "Ajustes"),
        )
        items.forEach { (s, icon, label) ->
            NavigationBarItem(
                selected = vm.screen == s,
                onClick = { vm.tab(s) },
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            )
        }
    }
}
