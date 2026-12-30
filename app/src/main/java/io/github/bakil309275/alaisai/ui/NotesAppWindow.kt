package io.github.bakil309275.alaisai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bakil309275.alaisai.core.database.entity.NoteItemEntity
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.component.AlaisaiWindowToolbar
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.feature.addons.AddonLocalProfile
import io.github.bakil309275.alaisai.feature.addons.AddonPinVerifyOutcome
import io.github.bakil309275.alaisai.feature.addons.AddonProfileLockStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Exact `.notes` master-detail layout matching `assets/css/app.css` (lines 122–136):
 * - Split side list + live editor (`260dp` side rail on wide screens, `38% / 62%` stacked on phones)
 * - `4dp` cyan active edge indicator on selected note
 * - Works 100% offline via Room.
 */
@Composable
fun NotesAppWindow(
    notes: List<NoteItemEntity>,
    onSave: (id: Long, title: String, body: String, pinned: Boolean) -> Unit,
    onTogglePin: (NoteItemEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onClose: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val addonKey = "notes"
    val store = remember(context) { AddonProfileLockStore(context.filesDir) }
    var localProfile by remember { mutableStateOf(store.loadProfile(addonKey)) }
    var lockEnabled by remember { mutableStateOf(store.isLockEnabled(addonKey)) }
    var unlocked by remember { mutableStateOf(!store.isLockEnabled(addonKey)) }
    var remainingLockSec by remember { mutableStateOf(store.remainingLockSeconds(addonKey)) }
    var unlockBusy by remember { mutableStateOf(false) }
    var unlockError by remember { mutableStateOf<String?>(null) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var activeSplashUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(unlocked) {
        if (unlocked && AddonProfileLockStore.shouldShowSplashOnOpen(localProfile)) {
            activeSplashUrl = localProfile.splashDataUrl
            if (localProfile.splashMode == AddonLocalProfile.SPLASH_MODE_FIRST) {
                localProfile = withContext(Dispatchers.IO) { store.markSplashSeen(addonKey) }
            }
        }
    }

    val isWide = LocalConfiguration.current.screenWidthDp >= 700
    var search by remember { mutableStateOf("") }
    var selectedId by remember { mutableStateOf<Long?>(notes.firstOrNull()?.id) }
    var titleDraft by remember(selectedId, notes) {
        mutableStateOf(notes.firstOrNull { it.id == selectedId }?.title.orEmpty())
    }
    var bodyDraft by remember(selectedId, notes) {
        mutableStateOf(notes.firstOrNull { it.id == selectedId }?.body.orEmpty())
    }
    var pinnedDraft by remember(selectedId, notes) {
        mutableStateOf(notes.firstOrNull { it.id == selectedId }?.pinned ?: false)
    }

    val filtered = remember(notes, search) {
        val q = search.trim()
        if (q.isEmpty()) notes
        else notes.filter { it.title.contains(q, true) || it.body.contains(q, true) }
    }

    val selectedNote = notes.firstOrNull { it.id == selectedId }
    val displayTitle = localProfile.displayName.ifBlank { tr("📝 الملاحظات") }

    if (lockEnabled && !unlocked) {
        AddonLockGateOverlay(
            addonName = displayTitle,
            avatarDataUrl = localProfile.avatarDataUrl,
            emojiFallback = "📝",
            remainingLockSeconds = remainingLockSec,
            busy = unlockBusy,
            errorMessage = unlockError,
            onUnlock = { enteredPin ->
                scope.launch {
                    unlockBusy = true
                    unlockError = null
                    val outcome = withContext(Dispatchers.IO) { store.verifyPin(addonKey, enteredPin) }
                    unlockBusy = false
                    when (outcome) {
                        AddonPinVerifyOutcome.Unlocked,
                        AddonPinVerifyOutcome.NotLocked,
                        -> {
                            unlocked = true
                            remainingLockSec = 0L
                        }
                        is AddonPinVerifyOutcome.LockedOut -> {
                            remainingLockSec = outcome.remainingLockSeconds
                            unlockError = "محاولات كثيرة. انتظر قليلاً."
                        }
                        is AddonPinVerifyOutcome.WrongPin -> {
                            remainingLockSec = outcome.remainingLockSeconds
                            unlockError = "كلمة المرور أو الرمز غير صحيح"
                        }
                    }
                }
            },
            onClose = onClose,
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(g.panel)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(g.panel),
        ) {
            AlaisaiWindowToolbar(
                title = displayTitle,
                onClose = onClose,
                extraActions = {
                    AddonAvatarCircle(
                        name = displayTitle,
                        avatarDataUrl = localProfile.avatarDataUrl,
                        emojiFallback = if (lockEnabled) "🔒" else "👤",
                        size = 30.dp,
                        borderColor = if (lockEnabled) g.success else g.border,
                        bgColor = if (lockEnabled) g.success.copy(alpha = 0.16f) else g.glass,
                        textColor = if (lockEnabled) g.success else g.toolbarInk,
                        modifier = Modifier.clickable { showProfileDialog = true },
                    )
                },
            )

        val listPane: @Composable (Modifier) -> Unit = { mod ->
            Column(modifier = mod.background(g.panel)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AlaisaiFieldInput(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = tr("بحث..."),
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = g.muted,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                    AlaisaiPillButton(
                        text = tr("+ جديدة"),
                        onClick = {
                            selectedId = null
                            titleDraft = ""
                            bodyDraft = ""
                            pinnedDraft = false
                        },
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                    )
                }
                HorizontalDivider(color = g.border)
                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (search.isBlank()) tr("لا توجد ملاحظات بعد") else tr("لا نتائج مطابقة"),
                            style = MaterialTheme.typography.bodySmall,
                            color = g.muted,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 8.dp),
                    ) {
                        items(filtered, key = { it.id }) { note ->
                            val active = note.id == selectedId
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (active) g.glass else g.panel)
                                    .drawBehind {
                                        if (active) {
                                            val w = 4.dp.toPx()
                                            drawRect(
                                                color = g.accent,
                                                topLeft = Offset(size.width - w, 0f),
                                                size = Size(w, size.height),
                                            )
                                        }
                                    }
                                    .clickable {
                                        selectedId = note.id
                                        titleDraft = note.title
                                        bodyDraft = note.body
                                        pinnedDraft = note.pinned
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (note.pinned) "📌 ${note.title}" else note.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = g.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (note.body.isNotBlank()) {
                                    Text(
                                        text = note.body,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = g.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            HorizontalDivider(color = g.border)
                        }
                    }
                }
            }
        }

        val editorPane: @Composable (Modifier) -> Unit = { mod ->
            Column(
                modifier = mod
                    .background(g.panel)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AlaisaiFieldInput(
                    value = titleDraft,
                    onValueChange = { titleDraft = it },
                    placeholder = tr("عنوان الملاحظة..."),
                )
                AlaisaiFieldInput(
                    value = bodyDraft,
                    onValueChange = { bodyDraft = it },
                    placeholder = tr("اكتب ملاحظتك هنا — تُحفظ على جهازك دون اتصال..."),
                    singleLine = false,
                    minLines = 6,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (selectedNote == null) tr("ملاحظة جديدة") else "${bodyDraft.length} ${tr("حرف")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = g.muted,
                        modifier = Modifier.weight(1f),
                    )
                    if (selectedNote != null) {
                        IconButton(
                            onClick = {
                                onTogglePin(selectedNote)
                                pinnedDraft = !pinnedDraft
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = tr("تثبيت"),
                                tint = if (selectedNote.pinned) g.accent else g.muted,
                            )
                        }
                        IconButton(
                            onClick = {
                                onDelete(selectedNote.id)
                                selectedId = null
                                titleDraft = ""
                                bodyDraft = ""
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = tr("حذف"),
                                tint = g.danger,
                            )
                        }
                    }
                    AlaisaiPillButton(
                        text = tr("💾 حفظ"),
                        onClick = {
                            onSave(selectedNote?.id ?: 0L, titleDraft, bodyDraft, pinnedDraft)
                        },
                        enabled = titleDraft.isNotBlank() || bodyDraft.isNotBlank(),
                        containerColor = g.accent,
                        contentColor = g.accentInk,
                        borderColor = g.accent,
                    )
                }
            }
        }

        if (isWide) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                listPane(Modifier.width(260.dp).fillMaxHeight())
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(g.border),
                )
                editorPane(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                listPane(Modifier.weight(0.38f).fillMaxWidth())
                HorizontalDivider(color = g.border)
                editorPane(Modifier.weight(0.62f).fillMaxWidth())
            }
        }
        }

        activeSplashUrl?.let { splash ->
            AddonSplashOverlay(
                splashDataUrl = splash,
                onDismiss = { activeSplashUrl = null },
            )
        }
    }

    if (showProfileDialog) {
        AddonProfileSecurityDialog(
            addonKey = addonKey,
            defaultName = "الملاحظات",
            emojiFallback = "📝",
            initialProfile = localProfile,
            lockEnabled = lockEnabled,
            store = store,
            onProfileSaved = { updated -> localProfile = updated },
            onLockChanged = { enabled ->
                lockEnabled = enabled
                if (!enabled) unlocked = true
            },
            onLockNow = {
                if (lockEnabled) {
                    unlocked = false
                    unlockError = null
                    remainingLockSec = store.remainingLockSeconds(addonKey)
                }
            },
            onPreviewSplash = { url -> activeSplashUrl = url },
            onToast = {},
            onDismiss = { showProfileDialog = false },
        )
    }
}
