package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.AgentGroupEntity
import com.example.data.local.AiAccountEntity
import com.example.data.local.GroupMemberEntity
import com.example.data.local.GroupMessageEntity
import com.example.data.local.NotebookEntryEntity
import com.example.data.local.PromptShortcutEntity
import com.example.data.model.GroupMode
import com.example.data.model.isGroupApiConnected
import com.example.data.model.isMuseWebBridge
import com.example.data.network.AttachmentKind
import com.example.data.network.ChatAttachmentDraft
import com.example.data.network.ChatAttachmentHelper
import com.example.ui.components.EmptyWorkspaceCard
import com.example.ui.components.InlineDropdownSelector
import com.example.ui.components.MarkdownText
import com.example.ui.components.NoticeBanner
import com.example.ui.components.SelectorOption
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiAgentScreen(
    groups: List<AgentGroupEntity>,
    selectedGroup: AgentGroupEntity?,
    allMembers: List<GroupMemberEntity>,
    messages: List<GroupMessageEntity>,
    accounts: List<AiAccountEntity>,
    notes: List<NotebookEntryEntity>,
    shortcuts: List<PromptShortcutEntity>,
    runningGroupIds: Set<String>,
    onSelectGroup: (String) -> Unit,
    onSaveGroup: (AgentGroupEntity) -> Unit,
    onDeleteGroup: (String) -> Unit,
    onSaveMember: (GroupMemberEntity) -> Unit,
    onDeleteMember: (String) -> Unit,
    onSendPrompt: (AgentGroupEntity, String, ChatAttachmentDraft?) -> Unit,
    onCancelExecution: (String) -> Unit,
    onClearMessages: (String) -> Unit,
    onSaveMessageToNotebook: (String, String) -> Unit,
    onLoadSampleWorkspace: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var promptInput by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }
    var showGroupEditor by remember { mutableStateOf(false) }
    var editingGroup by remember { mutableStateOf<AgentGroupEntity?>(null) }
    var showMemberManager by remember { mutableStateOf(false) }
    var showOptionsPanel by remember(selectedGroup?.id) { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var pendingAttachment by remember { mutableStateOf<ChatAttachmentDraft?>(null) }
    var isStagingAttachment by remember { mutableStateOf(false) }
    var previewImageAttachment by remember { mutableStateOf<Pair<String, String>?>(null) }

    val handlePickedUri: (Uri?, AttachmentKind) -> Unit = { uri, kind ->
        if (uri != null) {
            scope.launch {
                isStagingAttachment = true
                val staged = ChatAttachmentHelper.stageAttachmentFromUri(context, uri, kind)
                isStagingAttachment = false
                if (staged != null) {
                    pendingAttachment = staged
                } else {
                    Toast.makeText(
                        context,
                        "Gagal membaca lampiran yang dipilih.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        handlePickedUri(uri, AttachmentKind.IMAGE)
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        handlePickedUri(uri, AttachmentKind.VIDEO)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        handlePickedUri(uri, AttachmentKind.FILE)
    }

    val groupMembers = remember(allMembers, selectedGroup) {
        if (selectedGroup == null) emptyList()
        else allMembers.filter { it.groupId == selectedGroup.id }.sortedBy { it.stepOrder }
    }

    val avatarByHandle = remember(groupMembers, accounts) {
        val accMap = accounts.associateBy { it.id }
        groupMembers.associate { m ->
            m.handle to accMap[m.accountId]?.customIconUri.orEmpty()
        }
    }

    val filteredMessages = remember(messages, selectedGroup, searchQuery) {
        val ch = selectedGroup?.activeChannel
        messages.filter { msg ->
            val matchChannel = ch == null || msg.channel == ch
            val matchQuery = searchQuery.isBlank() ||
                msg.content.contains(searchQuery, ignoreCase = true) ||
                msg.senderName.contains(searchQuery, ignoreCase = true) ||
                msg.senderRole.contains(searchQuery, ignoreCase = true) ||
                msg.attachmentName.contains(searchQuery, ignoreCase = true)
            matchChannel && matchQuery
        }
    }

    val isCurrentGroupRunning = selectedGroup != null && selectedGroup.id in runningGroupIds
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    // Auto-scroll to latest message so active chat stays visible above the composer & keyboard
    LaunchedEffect(filteredMessages.size, isCurrentGroupRunning, selectedGroup?.id, isImeVisible) {
        val totalItems = filteredMessages.size + if (isCurrentGroupRunning) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Compact Top Bar & Group Selector
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Grup Multi-AI", style = MaterialTheme.typography.titleMedium)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { showSearchBar = !showSearchBar },
                            modifier = Modifier.testTag("toggle_chat_search_btn")
                        ) {
                            Icon(
                                imageVector = if (showSearchBar) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = "Cari percakapan"
                            )
                        }
                        if (selectedGroup != null) {
                            IconButton(
                                onClick = { showMemberManager = true },
                                modifier = Modifier.testTag("manage_members_btn")
                            ) {
                                Icon(Icons.Filled.PersonAdd, contentDescription = "Undang & Atur Anggota AI")
                            }
                            IconButton(onClick = {
                                editingGroup = selectedGroup
                                showGroupEditor = true
                            }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Ubah Grup")
                            }
                            IconButton(onClick = { onClearMessages(selectedGroup.id) }) {
                                Icon(Icons.Filled.DeleteSweep, contentDescription = "Bersihkan Chat")
                            }
                        }
                        FilledTonalButton(
                            onClick = {
                                editingGroup = null
                                showGroupEditor = true
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("create_group_btn")
                        ) {
                            Icon(Icons.Filled.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Grup")
                        }
                    }
                }

                if (groups.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(groups, key = { it.id }) { grp ->
                                FilterChip(
                                    selected = selectedGroup?.id == grp.id,
                                    onClick = { onSelectGroup(grp.id) },
                                    label = {
                                        Text("${grp.name} (${allMembers.count { it.groupId == grp.id }})")
                                    }
                                )
                            }
                        }
                        if (selectedGroup != null) {
                            AssistChip(
                                onClick = { showOptionsPanel = !showOptionsPanel },
                                label = {
                                    Text(
                                        text = "${selectedGroup.mode.label.removePrefix("Mode ")} • #${selectedGroup.activeChannel}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                trailingIcon = {
                                    Icon(
                                        imageVector = if (showOptionsPanel) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = "Tampilkan atau sembunyikan mode & saluran",
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("toggle_group_options_btn")
                            )
                        }
                    }
                }

                if (showSearchBar) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Cari pesan, file, atau agen...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_search_input")
                    )
                }
            }
        }

        if (selectedGroup == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                EmptyWorkspaceCard(
                    icon = Icons.Filled.Groups,
                    title = "Belum Ada Grup Multi-Agent",
                    subtitle = "Gabungkan beberapa akun AI dalam satu grup untuk bekerja bersama dalam Mode Paralel, Tinjauan, Relai A2A, atau Komandan.",
                    action = {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    editingGroup = null
                                    showGroupEditor = true
                                }
                            ) {
                                Text("Buat Grup AI")
                            }
                            OutlinedButton(onClick = onLoadSampleWorkspace) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Muat Tim Contoh")
                            }
                        }
                    }
                )
            }
        } else {
            // Mode Switcher & Channels: shown when group has no chat yet (and keyboard is closed) or when user taps the mode/channel chip
            val expandControls = showOptionsPanel || (filteredMessages.isEmpty() && !isImeVisible)
            AnimatedVisibility(visible = expandControls) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        GroupMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = selectedGroup.mode == mode,
                                onClick = { onSaveGroup(selectedGroup.copy(mode = mode)) },
                                shape = SegmentedButtonDefaults.itemShape(index, GroupMode.entries.size),
                                modifier = Modifier.testTag("group_mode_${mode.name}")
                            ) {
                                Text(
                                    text = mode.label.removePrefix("Mode "),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }

                    val channels = remember(selectedGroup.channelsCsv) {
                        selectedGroup.channelsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
                            .ifEmpty { listOf("umum") }
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(channels) { ch ->
                            FilterChip(
                                selected = selectedGroup.activeChannel == ch,
                                onClick = { onSaveGroup(selectedGroup.copy(activeChannel = ch)) },
                                label = { Text("#$ch") }
                            )
                        }
                        if (selectedGroup.sharedSkillsCsv.isNotBlank()) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = "Skill: ${selectedGroup.sharedSkillsCsv}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (filteredMessages.isEmpty()) {
                        NoticeBanner(
                            text = stringResource(R.string.notice_firebase_placeholder)
                        )
                    }
                }
            }

            // WhatsApp-style Chat Stream (Right = Saya, Left = AI Agent)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f))
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("group_chat_list"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (filteredMessages.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${selectedGroup.mode.label} • #${selectedGroup.activeChannel}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = selectedGroup.mode.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (groupMembers.isNotEmpty()) {
                                        Text(
                                            text = "Anggota (${groupMembers.size}): " +
                                                groupMembers.joinToString(" -> ") { "${it.roleTitle} (${it.handle})" },
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    } else {
                                        Text(
                                            text = "Belum ada akun AI diundang. Undang akun agar dapat mendengar perintah & menjawab langsung.",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = { showMemberManager = true },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("empty_invite_member_btn")
                                    ) {
                                        Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (groupMembers.isEmpty()) "Undang Akun AI"
                                            else "Kelola Anggota (${groupMembers.size})"
                                        )
                                    }
                                    Text(
                                        text = "Ketuk tombol + di samping kolom ketik untuk melampirkan foto, video, atau file.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredMessages, key = { it.id }) { msg ->
                            WhatsAppChatBubble(
                                message = msg,
                                senderAvatarPath = avatarByHandle[msg.senderHandle].orEmpty(),
                                onSaveToNotebook = {
                                    onSaveMessageToNotebook(msg.senderName, msg.content)
                                },
                                onOpenImagePreview = { uri, name ->
                                    previewImageAttachment = uri to name
                                },
                                onOpenAttachment = { uri, mime ->
                                    val opened = ChatAttachmentHelper.openAttachmentWithSystemViewer(
                                        context = context,
                                        pathOrUri = uri,
                                        mimeType = mime
                                    )
                                    if (!opened) {
                                        Toast.makeText(
                                            context,
                                            "Tidak ada aplikasi pemutar/penampil untuk lampiran ini.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )
                        }
                    }

                    if (isCurrentGroupRunning) {
                        item(key = "typing_indicator_row") {
                            AgentTypingBubble(
                                modeLabel = selectedGroup.mode.label,
                                onStop = { onCancelExecution(selectedGroup.id) }
                            )
                        }
                    }
                }
            }

            // Bottom Composer with Pending Attachment Preview, Mentions, "+" Picker, & Send Button
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isStagingAttachment) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text(
                                    text = "Menyiapkan lampiran...",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    } else if (pendingAttachment != null) {
                        val draft = pendingAttachment!!
                        PendingAttachmentPreview(
                            draft = draft,
                            onRemove = { pendingAttachment = null }
                        )
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            AssistChip(
                                onClick = { promptInput = "$promptInput@semua ".trimStart() },
                                label = { Text("@semua") }
                            )
                        }
                        item {
                            AssistChip(
                                onClick = {
                                    val firstCh = selectedGroup.channelsCsv.split(",").firstOrNull()?.trim() ?: "umum"
                                    promptInput = "$promptInput@$firstCh ".trimStart()
                                },
                                label = { Text("@saluran") }
                            )
                        }
                        items(groupMembers, key = { it.id }) { m ->
                            AssistChip(
                                onClick = { promptInput = "$promptInput${m.handle} ".trimStart() },
                                label = { Text(m.handle) }
                            )
                        }
                        items(shortcuts, key = { it.id }) { sc ->
                            AssistChip(
                                onClick = {
                                    promptInput = if (promptInput.isBlank()) sc.promptBody
                                    else "$promptInput\n${sc.promptBody}"
                                },
                                label = { Text(sc.commandTrigger) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = { showAttachSheet = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_attach_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Tambah foto, video, atau file"
                            )
                        }

                        OutlinedTextField(
                            value = promptInput,
                            onValueChange = { promptInput = it },
                            placeholder = {
                                Text(
                                    if (pendingAttachment != null) "Tambahkan pesan atau keterangan..."
                                    else "Ketik pesan ke agen AI..."
                                )
                            },
                            maxLines = 4,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("group_prompt_input")
                        )

                        FilledIconButton(
                            onClick = {
                                val text = promptInput
                                val draft = pendingAttachment
                                promptInput = ""
                                pendingAttachment = null
                                onSendPrompt(selectedGroup, text, draft)
                            },
                            enabled = (promptInput.isNotBlank() || pendingAttachment != null) && !isStagingAttachment,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("send_group_prompt_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Kirim Pesan")
                        }
                    }
                }
            }
        }
    }

    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            modifier = Modifier.testTag("attachment_picker_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Lampirkan ke Chat AI",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    AttachmentPickerTile(
                        icon = Icons.Filled.Image,
                        label = "Foto",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        testTag = "attach_photo_option",
                        onClick = {
                            showAttachSheet = false
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                    AttachmentPickerTile(
                        icon = Icons.Filled.VideoLibrary,
                        label = "Video",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        testTag = "attach_video_option",
                        onClick = {
                            showAttachSheet = false
                            videoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        }
                    )
                    AttachmentPickerTile(
                        icon = Icons.Filled.AttachFile,
                        label = "File",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        testTag = "attach_file_option",
                        onClick = {
                            showAttachSheet = false
                            filePickerLauncher.launch(arrayOf("*/*"))
                        }
                    )
                }
            }
        }
    }

    if (previewImageAttachment != null) {
        val (imgPath, imgName) = previewImageAttachment!!
        Dialog(
            onDismissRequest = { previewImageAttachment = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = imgName.ifBlank { "Pratinjau Foto" },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row {
                            IconButton(onClick = {
                                ChatAttachmentHelper.openAttachmentWithSystemViewer(
                                    context = context,
                                    pathOrUri = imgPath,
                                    mimeType = "image/*"
                                )
                            }) {
                                Icon(Icons.Filled.OpenInNew, contentDescription = "Buka di galeri")
                            }
                            IconButton(onClick = { previewImageAttachment = null }) {
                                Icon(Icons.Filled.Close, contentDescription = "Tutup pratinjau")
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                        contentAlignment = Alignment.Center
                    ) {
                        val model: Any = remember(imgPath) {
                            val file = File(imgPath)
                            if (file.exists()) file else Uri.parse(imgPath)
                        }
                        AsyncImage(
                            model = model,
                            contentDescription = imgName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

    if (showGroupEditor) {
        GroupEditorDialog(
            initial = editingGroup,
            notes = notes,
            onDismiss = { showGroupEditor = false },
            onDelete = if (editingGroup != null) {
                {
                    onDeleteGroup(editingGroup!!.id)
                    showGroupEditor = false
                }
            } else null,
            onConfirm = { saved ->
                onSaveGroup(saved)
                showGroupEditor = false
            }
        )
    }

    if (showMemberManager && selectedGroup != null) {
        MemberManagerDialog(
            group = selectedGroup,
            members = groupMembers,
            accounts = accounts,
            onDismiss = { showMemberManager = false },
            onSaveMember = onSaveMember,
            onDeleteMember = onDeleteMember
        )
    }
}

@Composable
private fun AttachmentPickerTile(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTag)
    ) {
        Surface(
            color = containerColor,
            contentColor = contentColor,
            shape = CircleShape,
            modifier = Modifier.size(56.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, modifier = Modifier.size(26.dp))
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun PendingAttachmentPreview(
    draft: ChatAttachmentDraft,
    onRemove: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pending_attachment_preview")
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (draft.kind) {
                AttachmentKind.IMAGE -> {
                    AsyncImage(
                        model = File(draft.localFilePath),
                        contentDescription = draft.fileName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
                AttachmentKind.VIDEO -> {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.PlayCircleFilled,
                                contentDescription = "Video",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
                AttachmentKind.FILE -> {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.Description,
                                contentDescription = "File",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = draft.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${draft.kind.label} • ${ChatAttachmentHelper.formatFileSize(draft.sizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("clear_attachment_btn")
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Hapus lampiran")
            }
        }
    }
}

@Composable
private fun WhatsAppChatBubble(
    message: GroupMessageEntity,
    senderAvatarPath: String,
    onSaveToNotebook: () -> Unit,
    onOpenImagePreview: (String, String) -> Unit,
    onOpenAttachment: (String, String) -> Unit
) {
    val isUser = message.isUser
    val formattedTime = remember(message.timestamp) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestamp))
    }

    if (isUser) {
        // Right-aligned user bubble ("Saya")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("user_chat_bubble_${message.id}"),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 4.dp,
                    bottomStart = 16.dp,
                    bottomEnd = 16.dp
                ),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                tonalElevation = 1.dp,
                modifier = Modifier.widthIn(min = 96.dp, max = 300.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Saya • #${message.channel}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    if (message.attachmentUri.isNotBlank()) {
                        BubbleAttachmentBlock(
                            uriString = message.attachmentUri,
                            fileName = message.attachmentName,
                            mimeType = message.attachmentMimeType,
                            typeName = message.attachmentType,
                            sizeBytes = message.attachmentSizeBytes,
                            onImageClick = { onOpenImagePreview(message.attachmentUri, message.attachmentName) },
                            onOtherClick = { onOpenAttachment(message.attachmentUri, message.attachmentMimeType) }
                        )
                    }

                    if (message.content.isNotBlank()) {
                        MarkdownText(markdown = message.content)
                    }

                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.72f)
                        )
                        Icon(
                            imageVector = Icons.Filled.DoneAll,
                            contentDescription = "Terkirim",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    } else {
        // Left-aligned AI Agent bubble
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("agent_chat_bubble_${message.id}"),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.Top
        ) {
            val initial = remember(message.senderName) {
                message.senderName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "A"
            }
            val avatarModel: Any? = remember(senderAvatarPath) {
                if (senderAvatarPath.isBlank()) null
                else {
                    val file = File(senderAvatarPath)
                    if (file.exists()) file else Uri.parse(senderAvatarPath)
                }
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (avatarModel != null) {
                        AsyncImage(
                            model = avatarModel,
                            contentDescription = message.senderName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (message.senderName.equals("Sistem", ignoreCase = true)) {
                        Icon(
                            Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(
                    topStart = 4.dp,
                    topEnd = 16.dp,
                    bottomStart = 16.dp,
                    bottomEnd = 16.dp
                ),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                tonalElevation = 1.dp,
                modifier = Modifier.widthIn(min = 120.dp, max = 310.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = message.senderName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = message.senderHandle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${message.senderRole} • #${message.channel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onSaveToNotebook,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BookmarkAdd,
                                contentDescription = "Simpan hasil AI ke Global Notebook",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    if (message.attachmentUri.isNotBlank()) {
                        BubbleAttachmentBlock(
                            uriString = message.attachmentUri,
                            fileName = message.attachmentName,
                            mimeType = message.attachmentMimeType,
                            typeName = message.attachmentType,
                            sizeBytes = message.attachmentSizeBytes,
                            onImageClick = { onOpenImagePreview(message.attachmentUri, message.attachmentName) },
                            onOtherClick = { onOpenAttachment(message.attachmentUri, message.attachmentMimeType) }
                        )
                    }

                    if (message.isPlaceholderResponse && !message.isUser) {
                        Text(
                            text = "⚠ Belum terhubung",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    MarkdownText(markdown = message.content)

                    Text(
                        text = buildString {
                            if (message.latencyMs > 0) append("${message.latencyMs}ms • ")
                            append(formattedTime)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }
        }
    }
}

@Composable
private fun BubbleAttachmentBlock(
    uriString: String,
    fileName: String,
    mimeType: String,
    typeName: String,
    sizeBytes: Long,
    onImageClick: () -> Unit,
    onOtherClick: () -> Unit
) {
    val saveContext = LocalContext.current
    val saveScope = rememberCoroutineScope()
    val kind = remember(typeName, mimeType, fileName) {
        AttachmentKind.entries.firstOrNull { it.name == typeName }
            ?: ChatAttachmentHelper.resolveKind(mimeType, fileName)
    }

    when (kind) {
        AttachmentKind.IMAGE -> {
            val imageModel: Any = remember(uriString) {
                val file = File(uriString)
                if (file.exists()) file else Uri.parse(uriString)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AsyncImage(
                    model = imageModel,
                    contentDescription = fileName.ifBlank { "Foto terlampir" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 110.dp, max = 210.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onImageClick)
                )
                if (fileName.isNotBlank()) {
                    Text(
                        text = "${fileName} (${ChatAttachmentHelper.formatFileSize(sizeBytes)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TextButton(
                    onClick = {
                        saveScope.launch {
                            val result = com.example.data.network.MediaSaveHelper
                                .saveToDownloads(saveContext, uriString, fileName, mimeType)
                            Toast.makeText(
                                saveContext,
                                result.fold(
                                    onSuccess = { "Tersimpan di Download/$it" },
                                    onFailure = { "Gagal menyimpan: ${it.localizedMessage}" }
                                ),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    modifier = Modifier.testTag("save_media_button")
                ) {
                    Text("Simpan", fontWeight = FontWeight.Bold)
                }
            }
        }

        AttachmentKind.VIDEO -> {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOtherClick)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayCircleFilled,
                        contentDescription = "Putar Video",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = fileName.ifBlank { "Video terlampir" },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Video • ${ChatAttachmentHelper.formatFileSize(sizeBytes)} • Ketuk untuk buka",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            TextButton(
                onClick = {
                    saveScope.launch {
                        val result = com.example.data.network.MediaSaveHelper
                            .saveToDownloads(saveContext, uriString, fileName, mimeType)
                        Toast.makeText(
                            saveContext,
                            result.fold(
                                onSuccess = { "Tersimpan di Download/$it" },
                                onFailure = { "Gagal menyimpan: ${it.localizedMessage}" }
                            ),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                modifier = Modifier.testTag("save_media_button")
            ) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
          }
        }

        AttachmentKind.FILE -> {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOtherClick)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Description,
                        contentDescription = "Buka File",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = fileName.ifBlank { "File terlampir" },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "File • ${ChatAttachmentHelper.formatFileSize(sizeBytes)} • Ketuk untuk buka",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentTypingBubble(
    modeLabel: String,
    onStop: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("agent_typing_bubble"),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(30.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(
                topStart = 4.dp,
                topEnd = 16.dp,
                bottomStart = 16.dp,
                bottomEnd = 16.dp
            ),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    text = "AI sedang membalas ($modeLabel)...",
                    style = MaterialTheme.typography.labelMedium
                )
                TextButton(
                    onClick = onStop,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Filled.StopCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Hentikan")
                }
            }
        }
    }
}

@Composable
private fun GroupEditorDialog(
    initial: AgentGroupEntity?,
    notes: List<NotebookEntryEntity>,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onConfirm: (AgentGroupEntity) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var description by remember { mutableStateOf(initial?.description ?: "") }
    var mode by remember { mutableStateOf(initial?.mode ?: GroupMode.PARALLEL) }
    var channelsCsv by remember { mutableStateOf(initial?.channelsCsv ?: "umum,riset,produksi") }
    var skillsCsv by remember { mutableStateOf(initial?.sharedSkillsCsv ?: "Ringkas Terstruktur,Audit Kualitas") }
    val initialNoteIds = remember(initial) {
        initial?.sharedNotebookIdsCsv?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }?.toSet()
            ?: emptySet()
    }
    var selectedNoteIds by remember { mutableStateOf(initialNoteIds) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Buat Grup Multi-AI" else "Ubah Grup Multi-AI") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Grup") },
                    placeholder = { Text("Mis. Tim Produksi Konten") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Deskripsi Alur Kerja") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Mode Kolaborasi Default", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GroupMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m.label.removePrefix("Mode ")) }
                        )
                    }
                }
                OutlinedTextField(
                    value = channelsCsv,
                    onValueChange = { channelsCsv = it },
                    label = { Text("Saluran Grup (pisahkan koma)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = skillsCsv,
                    onValueChange = { skillsCsv = it },
                    label = { Text("Skill Bersama") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (notes.isNotEmpty()) {
                    Text("Konteks Global Notebook Bersama", style = MaterialTheme.typography.labelMedium)
                    notes.filter { it.allowAiReadWrite }.forEach { note ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedNoteIds = if (note.id in selectedNoteIds) {
                                        selectedNoteIds - note.id
                                    } else {
                                        selectedNoteIds + note.id
                                    }
                                }
                        ) {
                            Checkbox(
                                checked = note.id in selectedNoteIds,
                                onCheckedChange = { checked ->
                                    selectedNoteIds = if (checked) selectedNoteIds + note.id else selectedNoteIds - note.id
                                }
                            )
                            Text(note.title, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Hapus", color = MaterialTheme.colorScheme.error)
                    }
                }
                Button(onClick = {
                    val entity = (initial ?: AgentGroupEntity(
                        name = name.ifBlank { "Grup AI Baru" },
                        description = description
                    )).copy(
                        name = name.trim().ifBlank { "Grup AI Baru" },
                        description = description.trim(),
                        mode = mode,
                        channelsCsv = channelsCsv.trim().ifBlank { "umum" },
                        sharedSkillsCsv = skillsCsv.trim(),
                        sharedNotebookIdsCsv = selectedNoteIds.joinToString(",")
                    )
                    onConfirm(entity)
                }) {
                    Text("Simpan")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MemberManagerDialog(
    group: AgentGroupEntity,
    members: List<GroupMemberEntity>,
    accounts: List<AiAccountEntity>,
    onDismiss: () -> Unit,
    onSaveMember: (GroupMemberEntity) -> Unit,
    onDeleteMember: (String) -> Unit
) {
    var roleTitle by remember { mutableStateOf("") }
    var handle by remember { mutableStateOf("") }
    var systemPrompt by remember { mutableStateOf("") }
    var selectedAccount by remember { mutableStateOf(accounts.firstOrNull()) }
    var accountDropdownExpanded by remember { mutableStateOf(false) }
    val memberContext = LocalContext.current
    val memberScope = rememberCoroutineScope()
    var testingMemberId by remember { mutableStateOf<String?>(null) }
    var memberTestResults by remember { mutableStateOf<Map<String, Pair<Boolean, String>>>(emptyMap()) }

    val availableToInvite = remember(accounts, members) {
        val existingIds = members.map { it.accountId }.toSet()
        accounts.filter { it.id !in existingIds }
    }
    val existingHandles = remember(members) {
        members.map { it.handle.lowercase(Locale.US) }.toSet()
    }

    fun buildSmartHandle(rawBase: String): String {
        val slug = rawBase.lowercase(Locale.US)
            .replace(Regex("""[^a-z0-9]"""), "")
            .take(14)
            .ifBlank { "agen" }
        var candidate = "@$slug"
        var suffix = 2
        while (candidate in existingHandles) {
            candidate = "@$slug$suffix"
            suffix++
        }
        return candidate
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Undang & Kelola Anggota • ${group.name}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (members.isNotEmpty()) {
                    Text("Anggota Aktif (${members.size}) — urutan pertama jadi Komandan di Mode Komandan", style = MaterialTheme.typography.labelMedium)
                    members.forEach { m ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${m.stepOrder}. ${m.roleTitle} (${m.handle})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    val memberAccount = accounts.firstOrNull { it.id == m.accountId }
                                    val accName = memberAccount?.name ?: "Agen Umum"
                                    Text("Akun: $accName", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        text = when {
                                            memberAccount.isGroupApiConnected() ->
                                                "Terhubung via API — menjawab sungguhan di grup"
                                            memberAccount.isMuseWebBridge() ->
                                                "Jembatan protokol Muse — pastikan login di tab Browser"
                                            else ->
                                                "Belum terhubung — gunakan akun Muse atau API"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (memberAccount.isGroupApiConnected() ||
                                            memberAccount.isMuseWebBridge())
                                            MaterialTheme.colorScheme.primary
                                        else
                                            MaterialTheme.colorScheme.error
                                    )
                                    if (memberAccount != null && memberAccount.isGroupApiConnected()) {
                                        TextButton(
                                            onClick = {
                                                testingMemberId = m.id
                                                memberScope.launch {
                                                    val result = com.example.data.network
                                                        .WorkspaceAiRepository(memberContext)
                                                        .testApiConnection(memberAccount)
                                                    testingMemberId = null
                                                    memberTestResults = memberTestResults + (m.id to
                                                        (result.success to
                                                            (if (result.success) "✓ " else "✗ ") +
                                                            result.message + " (${result.latencyMs} ms)"))
                                                }
                                            },
                                            enabled = testingMemberId != m.id,
                                            modifier = Modifier.testTag("test_member_api_${m.id}")
                                        ) {
                                            Text(
                                                if (testingMemberId == m.id) "Mengetes…"
                                                else "Tes koneksi API"
                                            )
                                        }
                                        memberTestResults[m.id]?.let { (ok, text) ->
                                            Text(
                                                text = text,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (ok) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                                IconButton(onClick = { onDeleteMember(m.id) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Filled.Close, contentDescription = "Hapus anggota", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                if (availableToInvite.isNotEmpty()) {
                    Text("Undang Cepat dari Daftar Akun", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(availableToInvite, key = { it.id }) { acc ->
                            AssistChip(
                                onClick = {
                                    val defaultRole = acc.rolesCsv
                                        .split(",")
                                        .firstOrNull()
                                        ?.trim()
                                        ?.ifBlank { null }
                                        ?: "Asisten ${acc.provider.shortCode}"
                                    onSaveMember(
                                        GroupMemberEntity(
                                            groupId = group.id,
                                            accountId = acc.id,
                                            roleTitle = defaultRole,
                                            handle = buildSmartHandle(acc.name),
                                            systemPrompt = "",
                                            stepOrder = members.size + 1
                                        )
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("${acc.name} (${acc.provider.shortCode})") }
                            )
                        }
                    }
                }

                Text("Undang dengan Peran Kustom", style = MaterialTheme.typography.titleSmall)

                InlineDropdownSelector(
                    label = "Pilih Akun AI",
                    selectedText = selectedAccount?.let { "${it.name} (${it.provider.shortCode})" } ?: "Agen Default",
                    expanded = accountDropdownExpanded,
                    onExpandedChange = { accountDropdownExpanded = it },
                    options = accounts.map { acc ->
                        SelectorOption(
                            value = acc.id,
                            title = acc.name,
                            subtitle = acc.provider.displayName
                        )
                    },
                    selectedValue = selectedAccount?.id,
                    onSelect = { id ->
                        selectedAccount = accounts.firstOrNull { it.id == id }
                    }
                )

                OutlinedTextField(
                    value = roleTitle,
                    onValueChange = { roleTitle = it },
                    label = { Text("Peran (mis. AI Editor)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = handle,
                    onValueChange = { handle = it },
                    label = { Text("Handle Mention (mis. @editor)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = systemPrompt,
                    onValueChange = { systemPrompt = it },
                    label = { Text("Instruksi Sistem Peran") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        val acc = selectedAccount
                        val finalRole = roleTitle.trim().ifBlank {
                            acc?.rolesCsv?.split(",")?.firstOrNull()?.trim()?.ifBlank { null }
                                ?: acc?.let { "Asisten ${it.provider.shortCode}" }
                                ?: "AI Asisten"
                        }
                        val rawHandle = handle.trim().ifBlank {
                            buildSmartHandle(acc?.name ?: finalRole)
                        }
                        val finalHandle = if (rawHandle.startsWith("@")) rawHandle else "@$rawHandle"
                        onSaveMember(
                            GroupMemberEntity(
                                groupId = group.id,
                                accountId = acc?.id ?: "",
                                roleTitle = finalRole,
                                handle = finalHandle,
                                systemPrompt = systemPrompt.trim(),
                                stepOrder = members.size + 1
                            )
                        )
                        roleTitle = ""
                        handle = ""
                        systemPrompt = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Undang ke Grup")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Selesai") }
        }
    )
}
