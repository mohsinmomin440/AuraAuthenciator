package com.mohsinmomin440.auraauth.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohsinmomin440.auraauth.data.AuraAccount
import com.mohsinmomin440.auraauth.totp.TotpGenerator
import com.mohsinmomin440.auraauth.ui.glass.GlassBottomSheet
import com.mohsinmomin440.auraauth.ui.glass.GlassButton
import com.mohsinmomin440.auraauth.ui.glass.GlassColors
import com.mohsinmomin440.auraauth.ui.glass.GlassPanel
import com.mohsinmomin440.auraauth.ui.glass.GlassSectionHeader
import com.mohsinmomin440.auraauth.ui.glass.GlassSheetActionRow
import com.mohsinmomin440.auraauth.ui.glass.GlassAlertDialog
import com.mohsinmomin440.auraauth.ui.glass.GlassIconButton
import com.mohsinmomin440.auraauth.ui.glass.GlassRadius
import com.mohsinmomin440.auraauth.ui.glass.GlassToastHost
import com.mohsinmomin440.auraauth.ui.glass.GlassToastState
import com.mohsinmomin440.auraauth.ui.glass.GradientIconCircle
import com.mohsinmomin440.auraauth.ui.glass.HeaderProgressRing
import com.mohsinmomin440.auraauth.ui.glass.glassBorderOutlined
import com.mohsinmomin440.auraauth.ui.glass.pressScale
import com.mohsinmomin440.auraauth.ui.glass.rememberGlassToastState
import com.mohsinmomin440.auraauth.ui.glass.SecondsRing
import com.mohsinmomin440.auraauth.ui.theme.LocalGlassPalette
import androidx.compose.ui.text.font.FontFamily
import com.mohsinmomin440.auraauth.viewmodel.AuraViewModel
import kotlinx.coroutines.launch

/**
 * Main screen: big title + search + live TOTP cards + floating glass dock.
 * Tap card -> copy + toast. Long-press -> context menu. Swipe left -> delete.
 */
@Composable
fun MainScreen(
    viewModel: AuraViewModel,
    onScanQr: () -> Unit,
    onManualEntry: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val accounts by viewModel.accounts.collectAsState()
    val tick by viewModel.tick.collectAsState()
    val toast = rememberGlassToastState()
    val palette = LocalGlassPalette.current

    var query by remember { mutableStateOf("") }
    var menuAccount by remember { mutableStateOf<AuraAccount?>(null) }
    var deleteTarget by remember { mutableStateOf<AuraAccount?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }

    val filtered = accounts.filter { account ->
        query.isBlank() ||
            account.issuer.contains(query, ignoreCase = true) ||
            account.accountName.contains(query, ignoreCase = true)
    }

    val secondsRemaining = TotpGenerator.secondsRemaining(nowMillis = tick)
    val fractionElapsed = TotpGenerator.fractionElapsed(nowMillis = tick)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // ---- Header ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "AuraAuth",
                        color = Color.White,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(palette.accent)
                        )
                        Text(
                            text = "OFFLINE VAULT",
                            color = GlassColors.secondaryText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                HeaderProgressRing(
                    secondsRemaining = secondsRemaining,
                    fractionElapsed = fractionElapsed,
                    palette = palette,
                )
            }

            // ---- Search ----
            GlassSearchBar(
                query = query,
                onQueryChange = { query = it },
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            Spacer(Modifier.height(14.dp))

            // ---- List ----
            if (filtered.isEmpty()) {
                EmptyState(
                    isSearching = query.isNotBlank(),
                    onAdd = { showAddSheet = true },
                    modifier = Modifier.weight(1f),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 20.dp, end = 20.dp, top = 4.dp, bottom = 132.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(filtered, key = { _, it -> it.id }) { _, account ->
                        SwipeableAccountCard(
                            account = account,
                            nowMillis = tick,
                            onCopyCode = {
                                viewModel.copyCode(account)
                                toast.show("Code Copied")
                            },
                            onLongPress = { menuAccount = account },
                            onDeleteRequest = { deleteTarget = account },
                        )
                    }
                }
            }
        }

        // ---- Floating glass dock ----
        FloatingDock(
            onKeys = { query = "" },
            onAdd = { showAddSheet = true },
            onSettings = onOpenSettings,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp),
        )

        // ---- Toast ----
        GlassToastHost(
            state = toast,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 64.dp),
        )
    }

    // ---- Long-press context menu ----
    menuAccount?.let { target ->
        GlassBottomSheet(onDismiss = { menuAccount = null }) {
            GlassSectionHeader(target.issuer.ifBlank { target.accountName })
            GlassSheetActionRow(
                icon = {
                    Icon(Icons.Filled.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                },
                title = "Edit",
                onClick = {
                    menuAccount = null
                    onEdit(target.id)
                },
            )
            GlassSheetActionRow(
                icon = {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                },
                title = "Copy Secret",
                onClick = {
                    menuAccount = null
                    viewModel.copySecret(target)
                    toast.show("Secret Copied")
                },
            )
            GlassSheetActionRow(
                icon = {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = GlassColors.destructive, modifier = Modifier.size(22.dp))
                },
                title = "Delete",
                destructive = true,
                onClick = {
                    menuAccount = null
                    deleteTarget = target
                },
            )
            Spacer(Modifier.height(14.dp))
        }
    }

    // ---- Add sheet (two ways) ----
    if (showAddSheet) {
        GlassBottomSheet(onDismiss = { showAddSheet = false }) {
            GlassSectionHeader("Add Account")
            GlassSheetActionRow(
                icon = {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null, tint = palette.accentSoft, modifier = Modifier.size(24.dp))
                },
                title = "Scan QR Code",
                onClick = {
                    showAddSheet = false
                    onScanQr()
                },
            )
            GlassSheetActionRow(
                icon = {
                    Icon(Icons.Filled.Key, contentDescription = null, tint = palette.accentSoft, modifier = Modifier.size(24.dp))
                },
                title = "Enter Setup Key",
                onClick = {
                    showAddSheet = false
                    onManualEntry()
                },
            )
            Spacer(Modifier.height(14.dp))
        }
    }

    // ---- Delete confirmation (iOS alert style) ----
    deleteTarget?.let { target ->
        GlassAlertDialog(
            title = "Delete ${target.issuer.ifBlank { "account" }}?",
            message = "This account and its codes will be removed permanently.",
            confirmLabel = "Delete",
            dismissLabel = "Cancel",
            destructive = true,
            onConfirm = {
                viewModel.deleteAccount(target.id) { }
                deleteTarget = null
                toast.show("Account Deleted")
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

// ---------------------------------------------------------------------------
// Search bar
// ---------------------------------------------------------------------------

@Composable
private fun GlassSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.07f))))
            .glassBorderOutlined(GlassColors.borderStrong),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = GlassColors.secondaryText,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search accounts",
                        color = GlassColors.tertiaryText,
                        fontSize = 15.sp,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(LocalGlassPalette.current.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                GlassIconButton(onClick = { onQueryChange("") }, sizeDp = 32) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Clear search",
                        tint = GlassColors.secondaryText,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Empty state
// ---------------------------------------------------------------------------

@Composable
private fun EmptyState(
    isSearching: Boolean,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (isSearching) {
            Text("No matches", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text("Try a different search.", color = GlassColors.secondaryText, fontSize = 14.sp)
        } else {
            Text("No accounts yet", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text("Tap + to add your first TOTP account", color = GlassColors.secondaryText, fontSize = 14.sp)
        }
        Spacer(Modifier.height(24.dp))
        GlassButton(
            text = "Add Account",
            onClick = onAdd,
            modifier = Modifier.fillMaxWidth(),
            variant = com.mohsinmomin440.auraauth.ui.glass.GlassButtonVariant.ACCENT,
        )
    }
}

// ---------------------------------------------------------------------------
// Swipeable account card: tap = copy, long-press = menu, swipe left = delete.
// ---------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwipeableAccountCard(
    account: AuraAccount,
    nowMillis: Long,
    onCopyCode: () -> Unit,
    onLongPress: () -> Unit,
    onDeleteRequest: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val swipeDistancePx = with(density) { 88.dp.toPx() }

    val swipeOffset = remember { Animatable(0f) }
    var swipedOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Direct conversion (no extra animation layer): dragging uses snapTo so the card
    // tracks the finger 1:1; releasing uses animateTo for the springy settle.
    val cardOffsetDp = with(density) { swipeOffset.value.toDp() }
    val deleteRevealAlpha = ((-swipeOffset.value) / swipeDistancePx).coerceIn(0f, 1f)

    val secondsRemaining = account.secondsRemaining(nowMillis)
    val fractionElapsed = TotpGenerator.fractionElapsed(account.periodSeconds, nowMillis)
    // Code is remembered per cycle so it only regenerates when the period rolls over.
    val cycleIndex = remember(account.id, nowMillis / (account.periodSeconds * 1000L)) {
        account.code(nowMillis / 1000L)
    }
    val displayCode = cycleIndex ?: "------"
    val formatted = buildString {
        append(displayCode.take(3))
        append(' ')
        append(displayCode.drop(3))
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(84.dp),
    ) {
        // Red glass delete button revealed behind the card (swipe left).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = deleteRevealAlpha }
                .clip(RoundedCornerShape(GlassRadius))
                .background(
                    Brush.horizontalGradient(
                        listOf(GlassColors.destructive.copy(alpha = 0.28f), GlassColors.destructive.copy(alpha = 0.45f))
                    )
                )
                .glassBorderOutlined(GlassColors.destructive.copy(alpha = 0.5f)),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Row(
                modifier = Modifier
                    .padding(end = 18.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = swipedOpen,
                    ) {
                        onDeleteRequest()
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete",
                    tint = GlassColors.destructive,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        GlassPanel(
            modifier = Modifier
                .fillMaxSize()
                .offset(x = cardOffsetDp)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        // + delta: the card FOLLOWS the finger. Swiping left (negative
                        // delta) slides the card left and reveals the delete button
                        // waiting behind its right edge.
                        val next = (swipeOffset.value + delta).coerceIn(-swipeDistancePx, 0f)
                        scope.launch { swipeOffset.snapTo(next) }
                    },
                    onDragStopped = {
                        val shouldOpen = swipeOffset.value <= -swipeDistancePx * 0.55f
                        swipedOpen = shouldOpen
                        scope.launch {
                            swipeOffset.animateTo(
                                if (shouldOpen) -swipeDistancePx else 0f,
                                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                            )
                        }
                        if (shouldOpen) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (swipedOpen) {
                                scope.launch { swipeOffset.animateTo(0f, spring(stiffness = Spring.StiffnessMedium)) }
                                swipedOpen = false
                            } else {
                                onCopyCode()
                            }
                        },
                        onLongClick = onLongPress,
                    )
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GradientIconCircle(
                    letter = account.issuer.firstOrNull()?.uppercase()?.take(1) ?: "#",
                    palette = palette,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.issuer.ifBlank { "Unknown" },
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = account.accountName,
                        color = GlassColors.secondaryText,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = formatted,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp,
                )
                Spacer(Modifier.width(10.dp))
                SecondsRing(
                    secondsRemaining = secondsRemaining,
                    fractionElapsed = fractionElapsed,
                    palette = palette,
                    sizeDp = 30.dp,
                    textSize = 10.sp,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// FloatingDock — glass bar with two items and a raised center FAB.
// ---------------------------------------------------------------------------

@Composable
private fun FloatingDock(
    onKeys: () -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        GlassPanel(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth(),
            cornerRadius = 32.dp,
            fillTopAlpha = 0.20f,
            fillBottomAlpha = 0.13f,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 26.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DockItem(
                    icon = { Icon(Icons.Filled.Key, contentDescription = "Keys", tint = Color.White, modifier = Modifier.size(22.dp)) },
                    label = "Keys",
                    onClick = onKeys,
                    modifier = Modifier.weight(1f),
                )
                // Fixed opening in the middle so the FAB never covers an item.
                Spacer(Modifier.width(72.dp))
                DockItem(
                    icon = { Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = Color.White, modifier = Modifier.size(22.dp)) },
                    label = "Settings",
                    onClick = onSettings,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Center FAB raised above the dock. The drop shadow uses the standard
        // Modifier.shadow (clipped to the circle); the previous raw
        // graphicsLayer shadow (shape + clip = false) left a stray lighter
        // outline artifact visible inside the blue circle on some GPUs.
        val interaction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .offset(y = (-10).dp)
                .size(60.dp)
                .shadow(
                    elevation = 12.dp,
                    shape = CircleShape,
                    clip = true,
                    ambientColor = Color(0x46000000),
                    spotColor = Color(0x66000000),
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(listOf(palette.accent, palette.accentDeep))
                )
                .pressScale(interaction)
                .clickable(interactionSource = interaction, indication = null, onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "Add account",
                tint = Color.White,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

@Composable
private fun DockItem(
    icon: @Composable () -> Unit,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .pressScale(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        icon()
        Spacer(Modifier.height(3.dp))
        Text(text = label, color = GlassColors.secondaryText, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}