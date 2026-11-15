package com.mohsinmomin440.auraauth.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import com.mohsinmomin440.auraauth.ui.glass.GlassBottomSheet
import com.mohsinmomin440.auraauth.ui.glass.GlassButton
import com.mohsinmomin440.auraauth.ui.glass.GlassColors
import com.mohsinmomin440.auraauth.ui.glass.GlassSectionHeader
import com.mohsinmomin440.auraauth.ui.glass.GlassTextField
import com.mohsinmomin440.auraauth.ui.glass.GlassToastHost
import com.mohsinmomin440.auraauth.ui.glass.GlassToastState
import com.mohsinmomin440.auraauth.ui.glass.rememberGlassToastState
import com.mohsinmomin440.auraauth.ui.theme.LocalGlassPalette
import com.mohsinmomin440.auraauth.viewmodel.AuraViewModel

/**
 * Add account, two ways:
 *  1. [scannedUri] non-empty -> confirmation sheet prefilled from the parsed otpauth://
 *     URI (issuer + name editable, secret read-only, hidden with an eye toggle).
 *  2. Manual entry -> issuer, account name, secret (auto-uppercase, spaces removed,
 *     live Base32 validation, eye toggle).
 *
 * Secrets typed here live in local String states only while editing (a keyboard cannot
 * produce CharArray-only input); they are converted to CharArray on save and the save
 * path wipes the temporary objects.
 */
@Composable
fun AddAccountScreen(
    viewModel: AuraViewModel,
    onClose: () -> Unit,
    scannedUri: String? = null,
) {
    val toast = rememberGlassToastState()
    val palette = LocalGlassPalette.current

    var issuer by remember { mutableStateOf("") }
    var accountName by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var secretError by remember { mutableStateOf<String?>(null) }
    var confirmParsed by remember { mutableStateOf<AuraAccount?>(null) }
    var showInvalidUriDialog by remember { mutableStateOf(false) }

    // Parse the scanned URI once: open the confirmation sheet prefilled.
    LaunchedEffect(scannedUri) {
        scannedUri?.takeIf { it.isNotBlank() }?.let { uri ->
            val parsed = AuraAccount.parseOtpAuthUri(uri)
            if (parsed != null) {
                confirmParsed = parsed
            } else {
                showInvalidUriDialog = true
            }
        }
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
                com.mohsinmomin440.auraauth.ui.glass.GlassIconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.size(12.dp))
                Text(
                    text = "Add Account",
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
                    placeholder = "Google, GitHub…",
                )
                Spacer(Modifier.height(16.dp))
                GlassSectionHeader("Account Name")
                GlassTextField(
                    value = accountName,
                    onValueChange = { accountName = it },
                    placeholder = "you@example.com",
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
                    placeholder = "JBSW Y3DP EHPK 3PXP",
                    isSecret = true,
                    autoUppercaseNoSpaces = true,
                    isError = secretError != null,
                    errorText = secretError,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Paste the setup key your service shows in its 2-step settings. Opra stores it encrypted on this device only.",
                    color = GlassColors.secondaryText,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 4.dp),
                )
                Spacer(Modifier.height(28.dp))
                val canSave = issuer.isNotBlank() &&
                    (accountName.isNotBlank() || issuer.isNotBlank()) &&
                    TotpGenerator.isValidBase32(secret)
                GlassButton(
                    text = "Add Account",
                    onClick = {
                        val finalName = accountName.ifBlank { issuer }
                        val account = AuraAccount(
                            id = AuraAccount.newId(),
                            issuer = issuer.trim(),
                            accountName = finalName.trim(),
                            secret = secret.toCharArray(),
                        )
                        viewModel.addAccount(account) { success ->
                            if (success) {
                                toast.show("Account Added")
                                onClose()
                            } else {
                                toast.show("Could not save account")
                            }
                        }
                        // Wipe the editing copies immediately; state resets on close.
                        secret = ""
                        issuer = ""
                        accountName = ""
                    },
                    variant = com.mohsinmomin440.auraauth.ui.glass.GlassButtonVariant.ACCENT,
                    enabled = canSave,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.navigationBarsPadding())
                Spacer(Modifier.height(24.dp))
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

    // ---- Confirmation sheet after a successful scan ----
    confirmParsed?.let { parsed ->
        var sheetIssuer by remember(parsed.id) { mutableStateOf(parsed.issuer) }
        var sheetName by remember(parsed.id) { mutableStateOf(parsed.accountName) }
        GlassBottomSheet(onDismiss = { confirmParsed = null }) {
            GlassSectionHeader("Confirm Account")
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                GlassTextField(
                    value = sheetIssuer,
                    onValueChange = { sheetIssuer = it },
                    placeholder = "Issuer",
                )
                Spacer(Modifier.height(12.dp))
                GlassTextField(
                    value = sheetName,
                    onValueChange = { sheetName = it },
                    placeholder = "Account name",
                )
                Spacer(Modifier.height(12.dp))
                // Secret is read-only here; the eye toggle reveals it.
                GlassTextField(
                    value = String(parsed.secret),
                    onValueChange = {},
                    placeholder = "Secret",
                    isSecret = true,
                    enabled = false,
                )
                Spacer(Modifier.height(18.dp))
                GlassButton(
                    text = "Add Account",
                    onClick = {
                        val final = parsed.copy(
                            issuer = sheetIssuer.trim().ifBlank { parsed.issuer },
                            accountName = sheetName.trim().ifBlank { parsed.accountName },
                        )
                        viewModel.addAccount(final) { success ->
                            if (success) {
                                toast.show("Account Added")
                            } else {
                                toast.show("Could not save account")
                            }
                        }
                        confirmParsed = null
                        onClose()
                    },
                    variant = com.mohsinmomin440.auraauth.ui.glass.GlassButtonVariant.ACCENT,
                    enabled = sheetIssuer.isNotBlank() || sheetName.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.navigationBarsPadding())
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showInvalidUriDialog) {
        GlassAlertDialog(
            title = "Unsupported QR Code",
            message = "Opra reads otpauth://totp QR codes (HMAC-SHA1, SHA-256 or SHA-512). This code was not a valid TOTP key.",
            confirmLabel = "Try Again",
            dismissLabel = "Close",
            onConfirm = {
                showInvalidUriDialog = false
                onClose()
            },
            onDismiss = {
                showInvalidUriDialog = false
                onClose()
            },
        )
    }
}
