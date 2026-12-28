package io.github.bakil309275.alaisai.feature.feed.chat

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.io.File
import io.github.bakil309275.alaisai.core.design.component.AlaisaiDialogFrame
import io.github.bakil309275.alaisai.core.design.component.AlaisaiFieldInput
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPanel
import io.github.bakil309275.alaisai.core.design.component.AlaisaiPillButton
import io.github.bakil309275.alaisai.core.design.theme.LocalAlaisaiGlass
import io.github.bakil309275.alaisai.core.design.util.tr
import io.github.bakil309275.alaisai.core.network.model.PublicUserDto

/**
 * Native RTL Friends & Direct Messaging screen styled with v2.33.2 Alaisai glass tokens,
 * mirroring `src/chat.js`. Live voice/video calls are excluded (require a TURN relay server);
 * voice clip playback/upload integrates via callbacks without inventing `push.js`.
 */
@Composable
fun ChatScreen(
    state: ChatUiState,
    onOpenFriend: (PublicUserDto) -> Unit,
    onCloseConversation: () -> Unit,
    onToggleHidePresence: (Boolean) -> Unit,
    onSendText: (String) -> Unit,
    onTypingChanged: (ChatTypingState) -> Unit,
    onDeleteMessage: (Int) -> Unit,
    onPlayVoiceClip: (String) -> Unit = {},
    onSendVoiceClip: ((audioFile: File, durationSeconds: Int) -> Unit)? = null,
    voiceUploading: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val activeFriend = state.activeFriend
    if (activeFriend != null) {
        ChatConversationView(
            friend = activeFriend,
            state = state,
            onBack = onCloseConversation,
            onSendText = onSendText,
            onTypingChanged = onTypingChanged,
            onDeleteMessage = onDeleteMessage,
            onPlayVoiceClip = onPlayVoiceClip,
            onSendVoiceClip = onSendVoiceClip,
            voiceUploading = voiceUploading,
            modifier = modifier,
        )
    } else {
        ChatFriendsListView(
            state = state,
            onOpenFriend = onOpenFriend,
            onToggleHidePresence = onToggleHidePresence,
            modifier = modifier,
        )
    }
}

@Composable
private fun ChatFriendsListView(
    state: ChatUiState,
    onOpenFriend: (PublicUserDto) -> Unit,
    onToggleHidePresence: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(g.panel)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AlaisaiPanel(
            backgroundColor = g.panel2,
            borderColor = g.border,
            contentPadding = 12.dp,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr("الأصدقاء المباشر"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = g.text,
                )
                Surface(
                    color = g.success.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, g.success.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = "${state.onlineCount} ${tr("متصل الآن")}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = g.success,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Text(
                text = "${tr("محادثة نصية ومقاطع صوتية بين الأصدقاء فقط. تُحذف المحادثات تلقائياً بعد")} ${ChatPolicy.RETENTION_DAYS} ${tr("يوماً.")}",
                style = MaterialTheme.typography.bodySmall,
                color = g.muted,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr("إخفاء حالة اتصالي"),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = g.text,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = state.hidePresence,
                    onCheckedChange = onToggleHidePresence,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = g.accentInk,
                        checkedTrackColor = g.accent,
                        uncheckedTrackColor = g.panel,
                        uncheckedBorderColor = g.border,
                    ),
                )
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            AlaisaiPanel(
                backgroundColor = g.danger.copy(alpha = 0.14f),
                borderColor = g.danger.copy(alpha = 0.4f),
                contentPadding = 10.dp,
            ) {
                Text(
                    text = state.errorMessage,
                    color = g.danger,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = g.accent)
            }
        } else if (state.sortedFriends.isEmpty()) {
            AlaisaiPanel(
                backgroundColor = g.panel2,
                borderColor = g.border,
                contentPadding = 20.dp,
            ) {
                Text(
                    text = tr("لا أصدقاء بعد — افتح حساب مستخدم وأرسل طلب صداقة للبدء."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = g.muted,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.sortedFriends, key = { it.user.id }) { row ->
                    FriendListRow(row = row, onClick = { onOpenFriend(row.user) })
                }
            }
        }
    }
}

@Composable
private fun FriendListRow(
    row: ChatFriendRow,
    onClick: () -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(g.panel2)
            .border(BorderStroke(1.dp, if (row.isOnline) g.success.copy(alpha = 0.45f) else g.border), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(g.accent.copy(alpha = 0.16f))
                    .border(BorderStroke(1.dp, g.accent.copy(alpha = 0.35f)), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = row.user.name.ifBlank { "ص" }.take(1),
                    color = g.accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                )
            }
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(if (row.isOnline) g.success else g.muted.copy(alpha = 0.55f))
                    .border(BorderStroke(1.5.dp, g.panel2), CircleShape),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.user.name.ifBlank { tr("صديق") },
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = g.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (row.isOnline) tr("متصل الآن") else tr("غير متصل"),
                style = MaterialTheme.typography.labelSmall,
                color = if (row.isOnline) g.success else g.muted,
            )
        }
        if (row.unreadCount > 0) {
            Surface(
                color = g.danger,
                shape = CircleShape,
            ) {
                Text(
                    text = row.unreadCount.toString(),
                    color = g.text,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun ChatConversationView(
    friend: PublicUserDto,
    state: ChatUiState,
    onBack: () -> Unit,
    onSendText: (String) -> Unit,
    onTypingChanged: (ChatTypingState) -> Unit,
    onDeleteMessage: (Int) -> Unit,
    onPlayVoiceClip: (String) -> Unit,
    onSendVoiceClip: ((audioFile: File, durationSeconds: Int) -> Unit)?,
    voiceUploading: Boolean,
    modifier: Modifier = Modifier,
) {
    val g = LocalAlaisaiGlass.current
    val context = LocalContext.current
    var draftText by remember { mutableStateOf("") }
    var pendingDeleteId by remember { mutableStateOf<Int?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var recordedSeconds by remember { mutableIntStateOf(0) }
    var recorderRef by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var recorderError by remember { mutableStateOf<String?>(null) }

    fun releaseRecorder(deleteFile: Boolean) {
        val rec = recorderRef
        recorderRef = null
        if (rec != null) {
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        val f = recordingFile
        recordingFile = null
        if (deleteFile) {
            f?.delete()
        }
        isRecording = false
        recordedSeconds = 0
        onTypingChanged(ChatTypingState.IDLE)
    }

    fun startRecording() {
        recorderError = null
        val dir = File(context.cacheDir, "chat_voice").apply { mkdirs() }
        val out = File(dir, "voice_${System.currentTimeMillis()}.m4a")
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        runCatching {
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioEncodingBitRate(64_000)
            rec.setAudioSamplingRate(44_100)
            rec.setMaxDuration(ChatPolicy.MAX_VOICE_SECONDS * 1_000)
            rec.setOutputFile(out.absolutePath)
            rec.prepare()
            rec.start()
            recorderRef = rec
            recordingFile = out
            isRecording = true
            recordedSeconds = 0
            onTypingChanged(ChatTypingState.RECORDING_VOICE)
        }.onFailure {
            runCatching { rec.release() }
            out.delete()
            recorderError = "تعذر بدء التسجيل الصوتي — تحقق من صلاحية الميكروفون"
        }
    }

    fun stopAndSendRecording() {
        val duration = recordedSeconds.coerceAtLeast(1)
        val outFile = recordingFile
        val rec = recorderRef
        recorderRef = null
        recordingFile = null
        isRecording = false
        recordedSeconds = 0
        onTypingChanged(ChatTypingState.IDLE)
        if (rec != null) {
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        if (outFile != null && outFile.isFile && outFile.length() > 0L) {
            onSendVoiceClip?.invoke(outFile, duration)
        } else {
            outFile?.delete()
            recorderError = "لم يُلتقط صوت كافٍ — حاول مرة أخرى"
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startRecording()
        } else {
            recorderError = "يلزم السماح باستخدام الميكروفون لتسجيل رسالة صوتية"
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            while (isRecording && recordedSeconds < ChatPolicy.MAX_VOICE_SECONDS) {
                delay(1_000L)
                recordedSeconds += 1
            }
            if (isRecording && recordedSeconds >= ChatPolicy.MAX_VOICE_SECONDS) {
                stopAndSendRecording()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            releaseRecorder(deleteFile = true)
        }
    }

    Column(modifier = modifier.fillMaxSize().background(g.panel)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(g.toolbarBg)
                .border(BorderStroke(1.dp, g.border))
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = tr("رجوع للأصدقاء"),
                    tint = g.toolbarInk,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = friend.name.ifBlank { tr("صديق") },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = g.toolbarInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val statusText = ChatPolicy.statusLabel(
                    peerTyping = state.peerTypingState,
                    peerOnline = state.peerOnline,
                    peerLastSeenAtMs = state.peerLastSeenAtMs,
                )
                if (statusText.isNotEmpty()) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = g.accent,
                    )
                }
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(g.danger.copy(alpha = 0.14f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = state.errorMessage,
                    color = g.danger,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.messages, key = { it.id }) { msg ->
                ChatMessageBubble(
                    message = msg,
                    onRequestDelete = { if (msg.id > 0) pendingDeleteId = msg.id },
                    onPlayVoiceClip = onPlayVoiceClip,
                )
            }
        }

        if (!recorderError.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(g.danger.copy(alpha = 0.14f))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = recorderError.orEmpty(),
                    color = g.danger,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        if (isRecording) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(g.panel2)
                    .border(BorderStroke(1.dp, g.danger.copy(alpha = 0.45f)))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = null,
                    tint = g.danger,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "${tr("جارٍ التسجيل...")} ${ChatPolicy.formatDuration(recordedSeconds)} / ${ChatPolicy.formatDuration(ChatPolicy.MAX_VOICE_SECONDS)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = g.text,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { releaseRecorder(deleteFile = true) },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = tr("إلغاء التسجيل"),
                        tint = g.muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Surface(
                    color = g.accent,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(40.dp)
                        .clickable { stopAndSendRecording() },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = tr("إرسال التسجيل الصوتي"),
                            tint = g.accentInk,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(g.panel2)
                    .border(BorderStroke(1.dp, g.border))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AlaisaiFieldInput(
                    value = draftText,
                    onValueChange = { updated ->
                        if (updated.length <= ChatPolicy.MAX_MESSAGE_CHARS) {
                            draftText = updated
                            onTypingChanged(
                                if (updated.isNotBlank()) ChatTypingState.TYPING else ChatTypingState.IDLE,
                            )
                        }
                    },
                    placeholder = if (voiceUploading) tr("جارٍ رفع المقطع الصوتي...") else tr("اكتب رسالة…"),
                    singleLine = false,
                    minLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (draftText.isBlank() && onSendVoiceClip != null) {
                    Surface(
                        color = g.panel,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, g.accent.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .size(42.dp)
                            .clickable(enabled = !voiceUploading) {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    startRecording()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (voiceUploading) {
                                CircularProgressIndicator(
                                    color = g.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = tr("تسجيل رسالة صوتية"),
                                    tint = g.accent,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        color = if (draftText.isNotBlank()) g.accent else g.panel,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, if (draftText.isNotBlank()) g.accent else g.border),
                        modifier = Modifier
                            .size(42.dp)
                            .clickable {
                                val toSend = draftText
                                if (toSend.isNotBlank()) {
                                    draftText = ""
                                    onTypingChanged(ChatTypingState.IDLE)
                                    onSendText(toSend)
                                }
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = tr("إرسال"),
                                tint = if (draftText.isNotBlank()) g.accentInk else g.muted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    val deleteId = pendingDeleteId
    if (deleteId != null) {
        Dialog(
            onDismissRequest = { pendingDeleteId = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(g.dialogScrim)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable { pendingDeleteId = null }
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                AlaisaiDialogFrame {
                    Text(
                        text = tr("حذف الرسالة"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = g.text,
                    )
                    Text(
                        text = tr("حذف هذه الرسالة عند الطرفين؟"),
                        style = MaterialTheme.typography.bodySmall,
                        color = g.muted,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AlaisaiPillButton(
                            text = tr("حذف"),
                            onClick = {
                                pendingDeleteId = null
                                onDeleteMessage(deleteId)
                            },
                            containerColor = g.dangerBtn,
                            contentColor = g.text,
                            borderColor = g.danger.copy(alpha = 0.5f),
                            modifier = Modifier.weight(1f),
                        )
                        AlaisaiPillButton(
                            text = tr("إلغاء"),
                            onClick = { pendingDeleteId = null },
                            containerColor = g.panel2,
                            contentColor = g.text,
                            borderColor = g.border,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessageItem,
    onRequestDelete: () -> Unit,
    onPlayVoiceClip: (String) -> Unit,
) {
    val g = LocalAlaisaiGlass.current
    val alignment = if (message.isMine) Alignment.Start else Alignment.End
    val containerColor = if (message.isMine) g.accent.copy(alpha = 0.18f) else g.panel2
    val borderColor = if (message.isMine) g.accent.copy(alpha = 0.45f) else g.border

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment,
    ) {
        Surface(
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (message.isMine) 4.dp else 14.dp,
                bottomEnd = if (message.isMine) 14.dp else 4.dp,
            ),
            modifier = Modifier.fillMaxWidth(0.84f),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                val voice = message.voiceAttachment
                if (voice != null && voice.id.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(g.panel)
                            .border(BorderStroke(1.dp, g.border), RoundedCornerShape(10.dp))
                            .clickable { onPlayVoiceClip(voice.id) }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = tr("تشغيل المقطع الصوتي"),
                            tint = g.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${tr("مقطع صوتي")} ${ChatPolicy.formatDuration(voice.dur)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = g.text,
                        )
                    }
                    if (message.text.isNotBlank()) Spacer(modifier = Modifier.padding(top = 4.dp))
                }
                if (message.text.isNotBlank()) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = g.text,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val receipt = when {
                        message.isPending -> "…"
                        message.isMine && message.isReadByPeer -> "✓✓"
                        message.isMine -> "✓"
                        else -> ""
                    }
                    Text(
                        text = receipt,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (message.isMine && message.isReadByPeer) g.accent else g.muted,
                    )
                    if (message.isMine && !message.isPending) {
                        IconButton(
                            onClick = onRequestDelete,
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = tr("حذف الرسالة"),
                                tint = g.danger,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
