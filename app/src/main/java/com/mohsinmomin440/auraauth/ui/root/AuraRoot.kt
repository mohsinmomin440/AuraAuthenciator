package com.mohsinmomin440.auraauth.ui.root

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.mohsinmomin440.auraauth.security.BiometricUnlock
import com.mohsinmomin440.auraauth.security.PinManager
import com.mohsinmomin440.auraauth.ui.components.AmbientBackground
import com.mohsinmomin440.auraauth.ui.screens.AddAccountScreen
import com.mohsinmomin440.auraauth.ui.screens.EditAccountScreen
import com.mohsinmomin440.auraauth.ui.screens.MainScreen
import com.mohsinmomin440.auraauth.ui.screens.PinFlow
import com.mohsinmomin440.auraauth.ui.screens.PinLockScreen
import com.mohsinmomin440.auraauth.ui.screens.ScannerScreen
import com.mohsinmomin440.auraauth.ui.screens.SettingsScreen
import com.mohsinmomin440.auraauth.viewmodel.AuraViewModel
import androidx.fragment.app.FragmentActivity

/**
 * Root of the app:
 *  1. Ambient animated background behind everything.
 *  2. First-run gate -> PIN creation.
 *  3. Lock gate -> PIN / biometric before ANY content exists (the vault list is only
 *     decrypted after a successful unlock, so nothing sensitive is even composed
 *     behind the lock screen).
 *  4. NavHost: main / add / scanner / edit / settings.
 *  5. Auto-lock: ON_STOP records the background time; ON_START re-locks when the grace
 *     period elapsed. Default grace = 0 (lock immediately on background).
 */
@Composable
fun AuraRoot() {
    val viewModel: AuraViewModel = viewModel()
    val locked by viewModel.locked.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val navController = rememberNavController()
    val activity = LocalContext.current as? FragmentActivity
    var backgroundedAt by remember { mutableStateOf(0L) }
    var pinCreatedAtLeastOnce by remember { mutableStateOf(false) }

    // First composition: decide whether a PIN exists (first run?).
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        pinCreatedAtLeastOnce = PinManager.isPinSet(context)
    }

    // Re-evaluate the gate whenever lock state / pin-lock setting changes:
    //  - after Delete All Data the PIN no longer exists -> back to the CREATE flow;
    //  - with "PIN Lock" disabled the app never locks (and any pending lock is lifted).
    LaunchedEffect(locked, settings.pinLockEnabled) {
        pinCreatedAtLeastOnce = PinManager.isPinSet(context)
        if (!settings.pinLockEnabled && locked) {
            viewModel.unlock()
        }
    }

    // Lifecycle-driven auto-lock.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    backgroundedAt = System.currentTimeMillis()
                    viewModel.onAppBackground()
                }
                Lifecycle.Event.ON_START -> {
                    viewModel.onAppForeground(backgroundedAt)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientBackground(
            palette = com.mohsinmomin440.auraauth.ui.theme.ThemePalettes.byId(settings.themeId),
            modifier = Modifier.fillMaxSize(),
        )

        when {
            // ---- First run: create the PIN before anything else exists. ----
            !pinCreatedAtLeastOnce -> {
                PinLockScreen(
                    flow = PinFlow.CREATE,
                    onFinished = {
                        pinCreatedAtLeastOnce = true
                        viewModel.unlock()
                    },
                )
            }

            // ---- Locked: verify gate over the (already dark) ambient background. ----
            locked && settings.pinLockEnabled -> {
                PinLockScreen(
                    flow = PinFlow.VERIFY,
                    onFinished = { viewModel.unlock() },
                    biometricAvailable = activity != null &&
                        settings.biometricEnabled &&
                        settings.pinLockEnabled &&
                        BiometricUnlock.isEnrolled(activity.applicationContext) &&
                        BiometricUnlock.isHardwareAvailable(activity),
                    onBiometricSuccess = { viewModel.unlock() },
                )
            }

            // ---- Unlocked: the app. ----
            else -> {
                OpraNavHost(navController = navController, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun OpraNavHost(navController: NavHostController, viewModel: AuraViewModel) {
    NavHost(
        navController = navController,
        startDestination = "main",
        enterTransition = {
            fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 10 }
        },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(220)) },
        popExitTransition = {
            fadeOut(tween(200)) + slideOutVertically(tween(240)) { it / 10 }
        },
    ) {
        composable("main") {
            MainScreen(
                viewModel = viewModel,
                onScanQr = { navController.navigate("scanner") },
                onManualEntry = { navController.navigate("add") },
                onEdit = { id -> navController.navigate("edit/$id") },
                onOpenSettings = { navController.navigate("settings") },
            )
        }
        composable("add") {
            AddAccountScreen(
                viewModel = viewModel,
                onClose = { navController.popBackStack() },
            )
        }
        composable("scanner") {
            ScannerScreen(
                onClose = { navController.popBackStack() },
                onScanned = { uri ->
                    // URL-encode the otpauth:// URI before passing it as a nav argument.
                    val encoded = android.net.Uri.encode(uri)
                    navController.popBackStack()
                    navController.navigate("add?scanned=$encoded")
                },
            )
        }
        composable(
            route = "add?scanned={scanned}",
            arguments = listOf(
                androidx.navigation.navArgument("scanned") {
                    type = androidx.navigation.NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            val scanned = entry.arguments?.getString("scanned")
            AddAccountScreen(
                viewModel = viewModel,
                onClose = { navController.popBackStack() },
                scannedUri = scanned,
            )
        }
        composable("edit/{accountId}") { entry ->
            val accountId = entry.arguments?.getString("accountId") ?: return@composable
            EditAccountScreen(
                viewModel = viewModel,
                accountId = accountId,
                onClose = { navController.popBackStack() },
            )
        }
        composable("settings") {
            SettingsScreen(
                viewModel = viewModel,
                onClose = { navController.popBackStack() },
            )
        }
    }
}
