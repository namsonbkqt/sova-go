package dev.personal.sovago.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.personal.sovago.AppContainer
import dev.personal.sovago.overlay.HudScreen
import dev.personal.sovago.overlay.OverlayBridge
import kotlinx.coroutines.launch

private enum class SovaTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    DRIVE("Bản đồ", Icons.Rounded.Map, Icons.Outlined.Map),
    ALERTS("Điểm báo", Icons.Rounded.Warning, Icons.Outlined.WarningAmber),
    HUD("HUD", Icons.Rounded.Speed, Icons.Outlined.Speed),
    SETTINGS("Cài đặt", Icons.Rounded.Settings, Icons.Outlined.Settings),
}

@Composable
fun SovaRootScreen(
    container: AppContainer,
    onRequestLocationPermission: () -> Unit,
) {
    var activeTab by remember { mutableStateOf(SovaTab.DRIVE) }
    val settings by container.currentSettings.collectAsState()
    val overlaySnapshot by OverlayBridge.snapshot.collectAsState()
    val statusMsg by container.statusMessage.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(statusMsg) {
        val msg = statusMsg ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        container.clearStatusMessage()
    }

    if (activeTab == SovaTab.HUD) {
        HudScreen(
            snapshot = overlaySnapshot,
            mirrored = settings.hudMirrored,
            onToggleMirror = { scope.launch { container.settingsRepository.setHudMirrored(!settings.hudMirrored) } },
            onExitHud = { activeTab = SovaTab.DRIVE },
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
            ) {
                SovaTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { activeTab = tab },
                        icon = {
                            Icon(
                                if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label,
                            )
                        },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
            when (activeTab) {
                SovaTab.DRIVE -> DriveScreen(
                    container = container,
                    onRequestLocationPermission = onRequestLocationPermission,
                    onOpenAlertsTab = { activeTab = SovaTab.ALERTS },
                )
                SovaTab.ALERTS -> AlertsScreen(container = container)
                SovaTab.SETTINGS -> SettingsScreen(container = container)
                SovaTab.HUD -> Unit
            }
        }
    }
}
