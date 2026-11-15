package com.mohsinmomin440.auraauth.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.app.FragmentActivity
import com.mohsinmomin440.auraauth.backup.BackupManager
import com.mohsinmomin440.auraauth.data.AccountRepository
import com.mohsinmomin440.auraauth.data.SettingsRepository
import com.mohsinmomin440.auraauth.security.BiometricUnlock
import com.mohsinmomin440.auraauth.ui.glass.GlassAlertDialog
import com.mohsinmomin440.auraauth.ui.glass.GlassButton
import com.mohsinmomin440.auraauth.ui.glass.GlassButtonVariant
import com.mohsinmomin440.auraauth.ui.glass.GlassColors
import com.mohsinmomin440.auraauth.ui.glass.GlassIconButton
import com.mohsinmomin440.auraauth.ui.glass.GlassPanel
import com.mohsinmomin440.auraauth.ui.glass.GlassSectionHeader
import com.mohsinmomin440.auraauth.ui.glass.GlassSegmented
import com.mohsinmomin440.auraauth.ui.glass.GlassSwitch
import com.mohsinmomin440.auraauth.ui.glass.GlassTextField
import com.mohsinmomin440.auraauth.ui.glass.GlassToastHost
import com.mohsinmomin440.auraauth.ui.glass.rememberGlassToastState
import com.mohsinmomin440.auraauth.ui.theme.LocalGlassPalette
import com.mohsinmomin440.auraauth.ui.theme.ThemePalettes
import com.mohsinmomin440.auraauth.viewmodel.AuraViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SettingsPinGate { NONE, DELETE_ALL, CHANGE_PIN }

/**
 * Process-wide handoff for the backup flows (export + import).
 *
 * WHY: opening the system file picker backgrounds Opra, and with auto-lock "Now"
 * (the default) the app locks immediately and disposes the whole Settings
 * composition — every remember { } state, including a pending export password,
 * died while the picker was open, so the SAF result found nothing and the
 * pre-created document stayed 0 bytes. Parking the flow state here survives
 * composition disposal, activity recreation and lock cycles. Parked bytes are
 * ALWAYS password-encrypted payloads (never plaintext) and are wiped after use;
 * a process kill simply discards them.
 */
private object BackupFlow {
    @Volatile var pendingExportBytes: ByteArray? = null
    @Volatile var pendingImportBytes: ByteArray? = null
    @Volatile var pendingToast: String? = null
}

/**
 * Settings. Includes the requested THEME COLOR SWITCHER: the app is always dark, but the
 * accent palette (Aurora / Ultraviolet / Blossom / Lagoon / Verdant / Ember) can be
 * changed here at any time and is stored encrypted with the rest of the settings.
 */
@Composable
fun SettingsScreen(
    viewModel: AuraViewModel,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    // Application context: survives activity recreation, so the SAF result callbacks
    // below stay valid even if the system rebuilt the Activity while the file picker
    // was open.
    val appContext = context.applicationContext
    val activity = context as? FragmentActivity
    val palette = LocalGlassPalette.current
    val settings by viewModel.settings.collectAsState()
    val toast = rememberGlassToastState()
    val scope = rememberCoroutineScope()

    var pinGate by remember { mutableStateOf(SettingsPinGate.NONE) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }
    var exportPasswordDialog by remember { mutableStateOf(false) }
    var importPasswordDialog by remember { mutableStateOf(false) }

    val biometricReady = activity != null && BiometricUnlock.isHardwareAvailable(activity)

    // ---- Export: SAF launcher. The password-encrypted payload is parked in
    // BackupFlow BEFORE the picker opens, because the picker backgrounds the app —
    // with auto-lock "Now" the app locks, the Settings composition is disposed and
    // remember { } state dies. Reading the payload from BackupFlow here makes the
    // write survive the lock cycle and activity recreation.
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val bytes = BackupFlow.pendingExportBytes
        BackupFlow.pendingExportBytes = null
        if (bytes == null) {
            // The app process was killed while the picker was open — payload gone.
            BackupFlow.pendingToast = "Backup session expired — try again"
        } else if (uri == null) {
            bytes.fill(0) // user cancelled the picker
        } else {
            // One-shot IO scope: the remembered composition scope may already be
            // cancelled (the app can lock while the picker is open), so the write
            // must not depend on it.
            CoroutineScope(Dispatchers.IO).launch {
                val ok = try {
                    appContext.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                        out.write(bytes)
                        out.flush()
                    } != null
                } catch (t: Throwable) {
                    false
                } finally {
                    bytes.fill(0)
                }
                BackupFlow.pendingToast = if (ok) "Backup Saved" else "Backup failed — try again"
            }
        }
    }

    // ---- Import: SAF launcher. The picked file's bytes (already password-encrypted
    // at rest) are parked in BackupFlow and the password dialog is raised from there,
    // so an auto-lock during the picker can no longer lose the flow.
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            CoroutineScope(Dispatchers.IO).launch {
                val bytes = try {
                    appContext.contentResolver.openInputStream(uri)
                        ?.let { BackupManager.readBackupBytes(it) }
                } catch (t: Throwable) {
                    null
                }
                if (bytes == null) {
                    BackupFlow.pendingToast = "Could not read file"
                } else {
                    BackupFlow.pendingImportBytes = bytes
                    importPasswordDialog = true
                }
            }
        }
    }

    // If a picker result arrived while the app was locked (the Settings composition
    // was disposed), finish the flow now that the user is back: flush the deferred
    // toast and raise the pending import password dialog.
    LaunchedEffect(Unit) {
        BackupFlow.pendingToast?.let {
            BackupFlow.pendingToast = null
            toast.show(it)
        }
        if (BackupFlow.pendingImportBytes != null) importPasswordDialog = true
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(onClick = onClose) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.size(12.dp))
                Text("Settings", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            }

            Column(modifier = Modifier.padding(horizontal = 20.dp)) {

                // ================= SECURITY =================
                GlassSectionHeader("Security")
                GlassPanel {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        SettingsRow(
                            icon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = palette.accentSoft, modifier = Modifier.size(20.dp)) },
                            title = "PIN Lock",
                            subtitle = "Require the PIN when opening Opra",
                            onClick = null,
                        ) {
                            GlassSwitch(
                                checked = settings.pinLockEnabled,
                                onCheckedChange = { enabled ->
                                    SettingsRepository.update { it.copy(pinLockEnabled = enabled) }
                                },
                            )
                        }
                        RowDivider()
                        SettingsRow(
                            icon = { Icon(Icons.Filled.Key, contentDescription = null, tint = palette.accentSoft, modifier = Modifier.size(20.dp)) },
                            title = "Change PIN",
                            subtitle = "Verify current PIN, then set a new one",
                            onClick = { pinGate = SettingsPinGate.CHANGE_PIN },
                        ) {
                            Chevron()
                        }
                        RowDivider()
                        SettingsRow(
                            icon = { Icon(Icons.Filled.Fingerprint, contentDescription = null, tint = palette.accentSoft, modifier = Modifier.size(20.dp)) },
                            title = "Biometric Unlock",
                            subtitle = if (biometricReady) "Fingerprint / Face instead of the PIN" else "No biometric hardware detected",
                            onClick = null,
                        ) {
                            GlassSwitch(
                                checked = settings.biometricEnabled,
                                enabled = settings.pinLockEnabled && biometricReady,
                                onCheckedChange = { enabled ->
                                    val act = activity
                                    if (act != null && enabled) {
                                        BiometricUnlock.authenticate(
                                            activity = act,
                                            onSuccess = {
                                                BiometricUnlock.enable(context)
                                                SettingsRepository.update { it.copy(biometricEnabled = true) }
                                                toast.show("Biometric Unlock On")
                                            },
                                            onFailure = {
                                                toast.show("Biometric setup failed")
                                            },
                                        )
                                    } else if (act != null && !enabled) {
                                        BiometricUnlock.disable(context)
                                        SettingsRepository.update { it.copy(biometricEnabled = false) }
                                        toast.show("Biometric Unlock Off")
                                    }
                                },
                            )
                        }
                        RowDivider()
                        SettingsRow(
                            icon = { Icon(Icons.Filled.Timer, contentDescription = null, tint = palette.accentSoft, modifier = Modifier.size(20.dp)) },
                            title = "Auto-Lock",
                            subtitle = "Lock when Opra goes to the background",
                            onClick = null,
                        ) {
                            Chevron()
                        }
                        Column(modifier = Modifier.padding(vertical = 10.dp)) {
                            GlassSegmented(
                                options = SettingsRepository.AUTO_LOCK_CHOICES,
                                selected = settings.autoLockSeconds,
                                onSelect = { seconds ->
                                    SettingsRepository.update { it.copy(autoLockSeconds = seconds) }
                                },
                                label = { seconds ->
                                    when (seconds) {
                                        0 -> "Now"
                                        30 -> "30s"
                                        60 -> "1m"
                                        else -> "5m"
                                    }
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))

                // ================= APPEARANCE =================
                GlassSectionHeader("Appearance")
                GlassPanel {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Palette, contentDescription = null, tint = palette.accentSoft, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Theme Color", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "Always dark — pick your accent",
                                    color = GlassColors.secondaryText,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            ThemePalettes.ALL.forEach { candidate ->
                                val selected = candidate.id == settings.themeId
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        SettingsRepository.update { it.copy(themeId = candidate.id) }
                                    }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(
                                                    colors = listOf(candidate.accentSoft, candidate.accent, candidate.accentDeep)
                                                )
                                            )
                                            .then(
                                                if (selected) {
                                                    Modifier.border(
                                                        width = 2.5.dp,
                                                        brush = Brush.linearGradient(listOf(Color.White, Color.White.copy(alpha = 0.6f))),
                                                        shape = CircleShape,
                                                    )
                                                } else {
                                                    Modifier
                                                }
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = "Selected",
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = candidate.name,
                                        color = if (selected) Color.White else GlassColors.secondaryText,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Active: ${ThemePalettes.byId(settings.themeId).name}",
                            color = palette.accentSoft,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                // ================= DATA =================
                GlassSectionHeader("Data")
                GlassPanel {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        SettingsRow(
                            icon = { Icon(Icons.Filled.Save, contentDescription = null, tint = palette.accentSoft, modifier = Modifier.size(20.dp)) },
                            title = "Export Encrypted Backup",
                            subtitle = "Password-protected .opra file",
                            onClick = { exportPasswordDialog = true },
                        ) {
                            Chevron()
                        }
                        RowDivider()
                        SettingsRow(
                            icon = { Icon(Icons.Filled.OpenInNew, contentDescription = null, tint = palette.accentSoft, modifier = Modifier.size(20.dp)) },
                            title = "Import Encrypted Backup",
                            subtitle = "Restore accounts from a .opra file",
                            onClick = {
                                viewModel.suspendAutoLockForPicker()
                                importLauncher.launch(arrayOf("*/*"))
                            },
                        ) {
                            Chevron()
                        }
                        RowDivider()
                        SettingsRow(
                            icon = { Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = GlassColors.destructive, modifier = Modifier.size(20.dp)) },
                            title = "Delete All Data",
                            subtitle = "Erase every account and the PIN",
                            titleColor = GlassColors.destructive,
                            onClick = { pinGate = SettingsPinGate.DELETE_ALL },
                        ) {
                            Chevron(destructive = true)
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))

                // ================= CREDITS =================
                GlassSectionHeader("Credits")
                GlassPanel {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        Row(
                            modifier = Modifier.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Info, contentDescription = null, tint = palette.accentSoft, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Made by Mohsinali Momin", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Text("Lead Developer • AuraAuth", color = GlassColors.secondaryText, fontSize = 12.sp)
                            }
                        }
                        RowDivider()
                        SettingsRow(
                            icon = { Icon(Icons.Filled.OpenInNew, contentDescription = null, tint = palette.accentSoft, modifier = Modifier.size(20.dp)) },
                            title = "GitHub Profile",
                            subtitle = "github.com/mohsinmomin440",
                            onClick = {
                                val intent = android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://github.com/mohsinmomin440/AuraAuthenciator")
                                )
                                context.startActivity(intent)
                            },
                        ) {
                            Chevron()
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))

                // ================= ABOUT =================
                GlassSectionHeader("About")
                GlassPanel {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Info, contentDescription = null, tint = palette.accentSoft, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Aura Authenticator", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Text("Version 1.0.0 • by Mohsinali Momin", color = GlassColors.secondaryText, fontSize = 12.sp)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "100% offline • No internet permission • No analytics • No ads. Codes are generated on-device from your device clock (RFC 6238). Everything is encrypted with Android Keystore + AES-256-GCM with Argon2id PIN security.",
                            color = GlassColors.secondaryText,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                    }
                }

                Spacer(Modifier.height(32.dp))
            }
        }

        GlassToastHost(
            state = toast,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp),
        )

        // ---- PIN gate overlays ----
        when (pinGate) {
            SettingsPinGate.DELETE_ALL -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xE605060B)),
                ) {
                    PinLockScreen(
                        flow = PinFlow.VERIFY,
                        onFinished = {
                            pinGate = SettingsPinGate.NONE
                            showDeleteAllConfirm = true
                        },
                        onCancel = { pinGate = SettingsPinGate.NONE },
                    )
                }
            }
            SettingsPinGate.CHANGE_PIN -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xE605060B)),
                ) {
                    PinLockScreen(
                        flow = PinFlow.CHANGE,
                        onFinished = {
                            pinGate = SettingsPinGate.NONE
                            toast.show("PIN Updated")
                        },
                        onCancel = { pinGate = SettingsPinGate.NONE },
                    )
                }
            }
            SettingsPinGate.NONE -> Unit
        }
    }

    // ---- Delete All confirmation (after PIN verification) ----
    if (showDeleteAllConfirm) {
        GlassAlertDialog(
            title = "Delete All Data?",
            message = "Every account, the PIN and biometric enrollment will be erased. This cannot be undone.",
            confirmLabel = "Delete",
            dismissLabel = "Cancel",
            destructive = true,
            onConfirm = {
                showDeleteAllConfirm = false
                BiometricUnlock.disable(context)
                viewModel.deleteAllData {
                    toast.show("All Data Deleted")
                    onClose()
                }
            },
            onDismiss = { showDeleteAllConfirm = false },
        )
    }

    // ---- Export password dialog: build the encrypted payload BEFORE the picker ----
    if (exportPasswordDialog) {
        BackupPasswordDialog(
            title = "Export Backup",
            message = "Choose a password (4+ characters). It encrypts the .opra file and is never stored — losing it means losing the backup.",
            confirmLabel = "Choose File",
            requireConfirm = true,
            onConfirm = { passwordChars ->
                exportPasswordDialog = false
                scope.launch {
                    val accounts = AccountRepository.exportSnapshot(context)
                    if (accounts.isEmpty()) {
                        accounts.forEach { it.wipeSecret() }
                        passwordChars.fill('0')
                        toast.show("No accounts to export")
                    } else {
                        val bytes = withContext(Dispatchers.IO) {
                            BackupManager.buildBackupBytes(context, accounts, passwordChars)
                        }
                        accounts.forEach { it.wipeSecret() }
                        passwordChars.fill('0')
                        if (bytes == null) {
                            toast.show("Backup failed")
                        } else {
                            // Park the ENCRYPTED payload, then open the picker. Auto-lock
                            // is suspended for the detour — and the SAF callback writes
                            // the parked bytes even if the app locked in between anyway.
                            BackupFlow.pendingExportBytes = bytes
                            viewModel.suspendAutoLockForPicker()
                            exportLauncher.launch(suggestedBackupName())
                        }
                    }
                }
            },
            onDismiss = { exportPasswordDialog = false },
        )
    }

    // ---- Import password dialog: decrypt the parked bytes and restore ----
    if (importPasswordDialog) {
        BackupPasswordDialog(
            title = "Import Backup",
            message = "Enter the password used when this backup was created.",
            confirmLabel = "Unlock",
            requireConfirm = false,
            onConfirm = { passwordChars ->
                importPasswordDialog = false
                val bytes = BackupFlow.pendingImportBytes
                BackupFlow.pendingImportBytes = null
                if (bytes == null) {
                    passwordChars.fill('0')
                    toast.show("Import session expired — pick the file again")
                } else {
                    val accounts = BackupManager.parseBackupBytes(bytes, passwordChars)
                    passwordChars.fill('0')
                    when {
                        accounts == null -> {
                            bytes.fill(0)
                            toast.show("Wrong password or damaged file")
                        }
                        accounts.isEmpty() -> {
                            bytes.fill(0)
                            toast.show("Backup is empty")
                        }
                        else -> {
                            val count = accounts.size
                            scope.launch {
                                AccountRepository.upsertAll(context, accounts)
                                accounts.forEach { it.wipeSecret() }
                                viewModel.reload()
                                toast.show("Imported $count accounts")
                                bytes.fill(0)
                            }
                        }
                    }
                }
            },
            onDismiss = {
                importPasswordDialog = false
                BackupFlow.pendingImportBytes?.fill(0)
                BackupFlow.pendingImportBytes = null
            },
        )
    }
}

// ---------------------------------------------------------------------------
// Backup password dialog (export / import)
// ---------------------------------------------------------------------------

/**
 * Glass password prompt for the .opra backup flows. Export asks for the password
 * twice (4+ characters); import asks once. The field content is turned into a
 * CharArray on confirm and the editing Strings are cleared immediately.
 */
@Composable
private fun BackupPasswordDialog(
    title: String,
    message: String,
    confirmLabel: String,
    requireConfirm: Boolean,
    onConfirm: (CharArray) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val confirmEnabled = if (requireConfirm) {
        password.length >= 4 && password == confirmation
    } else {
        password.isNotEmpty()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(GlassColors.scrim),
            contentAlignment = Alignment.Center,
        ) {
            GlassPanel(
                modifier = Modifier
                    .padding(horizontal = 32.dp)
                    .fillMaxWidth(),
                fillTopAlpha = 0.20f,
                fillBottomAlpha = 0.14f,
            ) {
                Column(modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp)) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message,
                        color = GlassColors.secondaryText,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(16.dp))
                    GlassTextField(
                        value = password,
                        onValueChange = { password = it },
                        placeholder = if (requireConfirm) "Password (4+ characters)" else "Backup password",
                        isSecret = true,
                        imeAction = if (requireConfirm) ImeAction.Next else ImeAction.Done,
                    )
                    if (requireConfirm) {
                        Spacer(Modifier.height(12.dp))
                        GlassTextField(
                            value = confirmation,
                            onValueChange = { confirmation = it },
                            placeholder = "Repeat password",
                            isSecret = true,
                            imeAction = ImeAction.Done,
                            isError = confirmation.isNotEmpty() && confirmation != password,
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        GlassButton(
                            text = "Cancel",
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                        )
                        GlassButton(
                            text = confirmLabel,
                            onClick = {
                                val chars = password.toCharArray()
                                password = ""
                                confirmation = ""
                                onConfirm(chars)
                            },
                            modifier = Modifier.weight(1f),
                            variant = GlassButtonVariant.ACCENT,
                            enabled = confirmEnabled,
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Rows / helpers
// ---------------------------------------------------------------------------

@Composable
private fun SettingsRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?,
    titleColor: Color = Color.White,
    trailing: @Composable () -> Unit,
) {
    val clickableModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick,
        )
    } else {
        Modifier
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(clickableModifier)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                color = titleColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                color = GlassColors.secondaryText,
                fontSize = 13.sp,
                maxLines = 1,
            )
        }
        Spacer(Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun Chevron(destructive: Boolean = false) {
    Text(
        text = ">",
        color = if (destructive) GlassColors.destructive else GlassColors.secondaryText,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun RowDivider() {
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.10f)),
    )
}

private fun suggestedBackupName(): String =
    "AuraAuth_Backup_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())}.auth"


