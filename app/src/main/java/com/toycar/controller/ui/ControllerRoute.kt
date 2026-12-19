package com.toycar.controller.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.toycar.controller.controller.ControllerViewModel

/** Connects the ViewModel to the stateless [ControllerScreen] and app lifecycle. */
@Composable
fun ControllerRoute(
    viewModel: ControllerViewModel = viewModel(
        factory = ControllerViewModel.factory(LocalContext.current.applicationContext),
    ),
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.onHostPause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Refresh paired devices when returning to the app (e.g. after pairing the HC-05).
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                viewModel.refreshPairedDevices()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ControllerScreen(
        ui = ui,
        onPress = viewModel::press,
        onRelease = viewModel::release,
        onAccelerateStart = viewModel::startAccelerating,
        onAccelerateStop = viewModel::stopAccelerating,
        onLedToggle = viewModel::toggleLed,
        onConnectDemo = viewModel::connectDemo,
        onConnectDevice = viewModel::connect,
        onDisconnect = viewModel::disconnect,
        onRefreshDevices = viewModel::refreshPairedDevices,
    )
}
