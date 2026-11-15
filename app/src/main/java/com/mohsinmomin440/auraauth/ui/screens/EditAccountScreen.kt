package com.mohsinmomin440.auraauth.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohsinmomin440.auraauth.data.AuraAccount
import com.mohsinmomin440.auraauth.totp.TotpGenerator
import com.mohsinmomin440.auraauth.ui.glass.GlassAlertDialog
import com.mohsinmomin440.auraauth.ui.glass.GlassButton
import com.mohsinmomin440.auraauth.ui.glass.GlassButtonVariant
import com.mohsinmomin440.auraauth.ui.glass.GlassColors
import com.mohsinmomin440.auraauth.ui.glass.GlassIconButton
import com.mohsinmomin440.auraauth.ui.glass.GlassSectionHeader
import com.mohsinmomin440.auraauth.ui.glass.GlassTextField
import com.mohsinmomin440.auraauth.ui.glass.GlassToastHost
import com.mohsinmomin440.auraauth.ui.glass.rememberGlassToastState
import com.mohsinmomin440.auraauth.viewmodel.AuraViewModel

/**
 * Edit an account: issuer + account name are freely editable; the secret is locked and
 * only becomes editable after the explicit "Editing secret will break codes" warning.
 */
@Composable
fun EditAccountScreen(
    viewModel: AuraViewModel,
    accountId: String,
    onClose: () -> Unit,
) {
    val toast = rememberGlassToastState()

    val loaded = remember(accountId) { viewModel.findAccount(accountId) }
    var issuer by remember { mutableStateOf(loaded?.issuer ?: "") }
    var accountName by remember { mutableStateOf(loaded?.accountName ?: "") }
    var secret by remember { mutableStateOf(loaded?.secret?.let { String(it) } ?: "") }
    var secretUnlocked by remember { mutableStateOf(false) }
    var secretError by remember { mutableStateOf<String?>(null) }
    var showSecretWarning by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // If the account vanished (deleted elsewhere / locked mid-edit), leave the screen.
    LaunchedEffect(loaded) {
        if (loaded == null) onClose()
    }
    loaded ?: return

    fun save() {
        val edited = loaded.copy(
            issuer = issuer.trim(),
            accountName = accountName.trim().ifBlank { issuer.trim() },
            secret = secret.toCharArray(),
        )
        viewModel.updateAccount(edited) { success ->
            if (success) {
                toast.show("Changes Saved")
                onClose()
            } else {
                toast.show("Could not save changes")
            }
        }
        secret = ""
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .imePadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.size(12.dp))
                Text(
                    text = "Edit Account",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(10.dp))
                GlassSectionHeader("Issuer")
                GlassTextField(
                    value = issuer,
                    onValueChange = { issuer = it },
                    placeholder = "Issuer",
                )
                Spacer(Modifier.height(16.dp))
                GlassSectionHeader("Account Name")
                GlassTextField(
                    value = accountName,
                    onValueChange = { accountName = it },
                    placeholder = "Account name",
                )
                Spacer(Modifier.height(16.dp))
                GlassSectionHeader("Secret Key")
                GlassTextField(
                    value = secret,
                    onValueChange = { next ->
                        secret = next
                        secretError = if (next.isBlank() || TotpGenerator.isValidBase32(next)) {
                            null
                        } else {
                            "Not a valid Base32 secret"
                        }
                    },
                    placeholder = "Base32 secret",
                    isSecret = true,
                    autoUppercaseNoSpaces = true,
                    enabled = secretUnlocked,
                    isError = secretError != null,
                    errorText = secretError,
                )
                if (!secretUnlocked) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Locked. Tap “Edit Secret” to change it.",
                        color = GlassColors.tertiaryText,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    GlassButton(
                        text = "Edit Secret",
                        onClick = { showSecretWarning = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(28.dp))
                val canSave = issuer.isNotBlank() &&
                    if (secretUnlocked) TotpGenerator.isValidBase32(secret) else true
                GlassButton(
                    text = "Save Changes",
                    onClick = { save() },
                    variant = GlassButtonVariant.ACCENT,
                    enabled = canSave,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                GlassButton(
                    text = "Delete Account",
                    onClick = { showDeleteConfirm = true },
                    variant = GlassButtonVariant.DESTRUCTIVE,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(28.dp))
            }
        }

        GlassToastHost(
            state = toast,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp),
        )
    }

    if (showSecretWarning) {
        GlassAlertDialog(
            title = "Edit Secret?",
            message = "Editing the secret will break codes for this account until it matches the server again.",
            confirmLabel = "Continue",
            dismissLabel = "Cancel",
            destructive = true,
            onConfirm = {
                showSecretWarning = false
                secretUnlocked = true
            },
            onDismiss = { showSecretWarning = false },
        )
    }

    if (showDeleteConfirm) {
        GlassAlertDialog(
            title = "Delete ${loaded.issuer.ifBlank { "account" }}?",
            message = "This account and its codes will be removed permanently.",
            confirmLabel = "Delete",
            dismissLabel = "Cancel",
            destructive = true,
            onConfirm = {
                viewModel.deleteAccount(loaded.id) { }
                showDeleteConfirm = false
                toast.show("Account Deleted")
                onClose()
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}
