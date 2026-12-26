package com.liquidisland.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liquidisland.app.ui.calibrator.CalibratorViewModel
import com.liquidisland.app.ui.calibrator.CutoutCalibratorScreen
import com.liquidisland.app.ui.modules.ModulesScreen
import com.liquidisland.app.ui.modules.ModulesViewModel
import com.liquidisland.app.ui.setup.SetupViewModel
import com.liquidisland.app.ui.setup.SetupWizardScreen
import com.liquidisland.app.ui.theme.AccentCyan
import com.liquidisland.app.ui.theme.ObsidianBackground
import com.liquidisland.app.ui.theme.SurfaceCard
import com.liquidisland.app.ui.theme.SurfaceElevated
import com.liquidisland.app.ui.theme.TextPrimary
import com.liquidisland.app.ui.theme.TextSecondary

private enum class AppTab(val label: String) {
    SETUP("Setup"),
    CALIBRATE("Calibrate"),
    MODULES("Modules")
}

@Composable
fun MainScreen(
    setupViewModel: SetupViewModel = viewModel(),
    calibratorViewModel: CalibratorViewModel = viewModel(),
    modulesViewModel: ModulesViewModel = viewModel()
) {
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.SETUP) }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Refresh permission checks automatically whenever user returns from system Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                setupViewModel.refreshPermissions()
                modulesViewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Scaffold(
        containerColor = ObsidianBackground,
        bottomBar = {
            NavigationBar(
                containerColor = SurfaceElevated,
                contentColor = TextPrimary
            ) {
                NavigationBarItem(
                    selected = selectedTab == AppTab.SETUP,
                    onClick = { selectedTab = AppTab.SETUP },
                    icon = { Icon(Icons.Rounded.VerifiedUser, contentDescription = "Setup") },
                    label = { Text(AppTab.SETUP.label) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AccentCyan,
                        selectedTextColor = AccentCyan,
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary,
                        indicatorColor = SurfaceCard
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == AppTab.CALIBRATE,
                    onClick = { selectedTab = AppTab.CALIBRATE },
                    icon = { Icon(Icons.Rounded.Tune, contentDescription = "Calibrate") },
                    label = { Text(AppTab.CALIBRATE.label) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AccentCyan,
                        selectedTextColor = AccentCyan,
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary,
                        indicatorColor = SurfaceCard
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == AppTab.MODULES,
                    onClick = { selectedTab = AppTab.MODULES },
                    icon = { Icon(Icons.Rounded.Extension, contentDescription = "Modules") },
                    label = { Text(AppTab.MODULES.label) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AccentCyan,
                        selectedTextColor = AccentCyan,
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary,
                        indicatorColor = SurfaceCard
                    )
                )
            }
        }
    ) { innerPadding ->
        when (selectedTab) {
            AppTab.SETUP -> SetupWizardScreen(
                viewModel = setupViewModel,
                onNavigateToCalibrator = { selectedTab = AppTab.CALIBRATE },
                modifier = Modifier
                    .background(Color.Transparent)
                    .padding(innerPadding)
            )

            AppTab.CALIBRATE -> CutoutCalibratorScreen(
                viewModel = calibratorViewModel,
                modifier = Modifier
                    .background(Color.Transparent)
                    .padding(innerPadding)
            )

            AppTab.MODULES -> ModulesScreen(
                viewModel = modulesViewModel,
                modifier = Modifier
                    .background(Color.Transparent)
                    .padding(innerPadding)
            )
        }
    }
}
