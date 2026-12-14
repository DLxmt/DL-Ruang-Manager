package com.example.data.repository

import com.example.data.crypto.AesGcmCrypto
import com.example.data.crypto.BackupSerializer
import com.example.data.crypto.ClashProxyParser
import com.example.data.crypto.DlamBackupBundle
import com.example.data.crypto.decryptedFromStorage
import com.example.data.crypto.encryptedForStorage
import com.example.data.crypto.hasPlaintextCredentials
import com.example.data.local.AgentGroupEntity
import com.example.data.local.AiAccountEntity
import com.example.data.local.AppDatabase
import com.example.data.local.GroupMemberEntity
import com.example.data.local.GroupMessageEntity
import com.example.data.local.NotebookEntryEntity
import com.example.data.local.PromptShortcutEntity
import com.example.data.local.ProxyNodeEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.WorkspaceSettings
import com.example.data.model.AccountStatus
import com.example.data.model.AuthMethod
import com.example.data.model.GroupMode
import com.example.data.model.NoteCategory
import com.example.data.model.ProxyProtocol
import com.example.data.model.ServiceProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class WorkspaceRepository(
    private val db: AppDatabase,
    private val settingsStore: SettingsDataStore
) {
    val accountsFlow: Flow<List<AiAccountEntity>> =
        db.aiAccountDao().observeAll().map { list -> list.map { it.decryptedFromStorage() } }
    val groupsFlow: Flow<List<AgentGroupEntity>> = db.agentGroupDao().observeGroups()
    val membersFlow: Flow<List<GroupMemberEntity>> = db.agentGroupDao().observeAllMembers()
    val proxiesFlow: Flow<List<ProxyNodeEntity>> =
        db.proxyDao().observeAll().map { list -> list.map { it.decryptedFromStorage() } }
    val notesFlow: Flow<List<NotebookEntryEntity>> = db.notebookDao().observeAll()
    val shortcutsFlow: Flow<List<PromptShortcutEntity>> = db.promptShortcutDao().observeAll()
    val settingsFlow: Flow<WorkspaceSettings> = settingsStore.settingsFlow

    fun observeGroupMessages(groupId: String): Flow<List<GroupMessageEntity>> =
        db.agentGroupDao().observeMessages(groupId)

    suspend fun upsertAccount(account: AiAccountEntity) =
        db.aiAccountDao().upsert(account.encryptedForStorage())

    /** One-time upgrade: re-encrypt credentials stored as plaintext by older versions. */
    suspend fun migratePlaintextCredentials() {
        db.aiAccountDao().getAllOnce()
            .filter { it.hasPlaintextCredentials() }
            .forEach { db.aiAccountDao().upsert(it.encryptedForStorage()) }
        db.proxyDao().getAllOnce()
            .filter { it.hasPlaintextCredentials() }
            .forEach { db.proxyDao().upsert(it.encryptedForStorage()) }
    }
    suspend fun deleteAccount(id: String) = db.aiAccountDao().deleteById(id)

    suspend fun setActiveAccount(id: String?) = settingsStore.setActiveAccountId(id)

    suspend fun updateSettings(transform: (WorkspaceSettings) -> WorkspaceSettings) =
        settingsStore.updateSettings(transform)

    suspend fun upsertGroup(group: AgentGroupEntity) = db.agentGroupDao().upsertGroup(group)
    suspend fun deleteGroup(groupId: String) {
        db.agentGroupDao().deleteMembersByGroup(groupId)
        db.agentGroupDao().clearMessages(groupId)
        db.agentGroupDao().deleteGroup(groupId)
    }

    suspend fun upsertMember(member: GroupMemberEntity) = db.agentGroupDao().upsertMember(member)
    suspend fun deleteMember(memberId: String) = db.agentGroupDao().deleteMember(memberId)

    suspend fun insertMessage(message: GroupMessageEntity) = db.agentGroupDao().insertMessage(message)
    suspend fun clearGroupMessages(groupId: String) = db.agentGroupDao().clearMessages(groupId)

    suspend fun upsertProxy(proxy: ProxyNodeEntity) = db.proxyDao().upsert(proxy.encryptedForStorage())
    suspend fun deleteProxy(id: String) = db.proxyDao().deleteById(id)

    suspend fun importProxies(rawInput: String, poolName: String): Int {
        val parsed = ClashProxyParser.parseInput(rawInput, poolName)
        if (parsed.isNotEmpty()) {
            db.proxyDao().upsertAll(parsed.map { it.encryptedForStorage() })
        }
        return parsed.size
    }

    suspend fun upsertNote(entry: NotebookEntryEntity) = db.notebookDao().upsert(entry)
    suspend fun deleteNote(id: String) = db.notebookDao().deleteById(id)

    suspend fun upsertShortcut(shortcut: PromptShortcutEntity) = db.promptShortcutDao().upsert(shortcut)
    suspend fun deleteShortcut(id: String) = db.promptShortcutDao().deleteById(id)

    suspend fun exportEncryptedDlam(passphrase: String): String {
        val bundle = DlamBackupBundle(
            // Backup must be portable: decrypt device-bound values before the
            // passphrase encryption in AesGcmCrypto takes over.
            accounts = db.aiAccountDao().getAllOnce().map { it.decryptedFromStorage() },
            proxies = db.proxyDao().getAllOnce().map { it.decryptedFromStorage() },
            groups = db.agentGroupDao().getGroupsOnce(),
            members = db.agentGroupDao().getAllMembersOnce(),
            notes = db.notebookDao().getAllOnce(),
            shortcuts = db.promptShortcutDao().getAllOnce()
        )
        val json = BackupSerializer.toJson(bundle)
        return AesGcmCrypto.encrypt(json, passphrase)
    }

    suspend fun importEncryptedDlam(
        dlamText: String,
        passphrase: String,
        mergeAccounts: Boolean = true,
        mergeProxies: Boolean = true,
        mergeGroups: Boolean = true,
        mergeNotes: Boolean = true
    ): DlamBackupBundle {
        val plain = AesGcmCrypto.decrypt(dlamText, passphrase)
        val bundle = BackupSerializer.fromJson(plain)
        if (mergeAccounts && bundle.accounts.isNotEmpty())
            db.aiAccountDao().upsertAll(bundle.accounts.map { it.encryptedForStorage() })
        if (mergeProxies && bundle.proxies.isNotEmpty())
            db.proxyDao().upsertAll(bundle.proxies.map { it.encryptedForStorage() })
        if (mergeGroups) {
            if (bundle.groups.isNotEmpty()) db.agentGroupDao().upsertGroups(bundle.groups)
            if (bundle.members.isNotEmpty()) db.agentGroupDao().upsertMembers(bundle.members)
        }
        if (mergeNotes && bundle.notes.isNotEmpty()) db.notebookDao().upsertAll(bundle.notes)
        if (bundle.shortcuts.isNotEmpty()) db.promptShortcutDao().upsertAll(bundle.shortcuts)
        return bundle
    }

    /**
     * Optional 1-tap sample workspace loader requested explicitly by user via button.
     */
    suspend fun loadSampleWorkspace() {
        val proxy1 = ProxyNodeEntity(
            id = "proxy_sg_1",
            name = "SG-Edge-01",
            poolName = "Pool Asia Cepat",
            protocol = ProxyProtocol.VLESS,
            host = "1.1.1.1",
            port = 443,
            credentialsOrUri = "vless://sample@1.1.1.1:443#SG-Edge-01",
            isGlobalRelay = true,
            autoRotateEnabled = true
        )
        val proxy2 = ProxyNodeEntity(
            id = "proxy_jp_2",
            name = "JP-Tokyo-02",
            poolName = "Pool Asia Cepat",
            protocol = ProxyProtocol.TROJAN,
            host = "8.8.8.8",
            port = 443,
            credentialsOrUri = "trojan://sample@8.8.8.8:443#JP-Tokyo-02",
            isTwoHopEntry = true,
            twoHopExitProxyId = "proxy_sg_1",
            autoRotateEnabled = true
        )
        db.proxyDao().upsertAll(listOf(proxy1, proxy2).map { it.encryptedForStorage() })

        val acc1 = AiAccountEntity(
            id = "acc_gpt_1",
            name = "ChatGPT Kerja",
            provider = ServiceProvider.CHATGPT_DOT,
            authMethod = AuthMethod.OAUTH,
            status = AccountStatus.ACTIVE,
            endpointOrUrl = "https://chatgpt.com",
            creditsBalance = "18.50 Credits",
            quotaUsed = 34,
            quotaLimit = 100,
            proxyId = proxy1.id,
            shortcutIndex = 1
        )
        val acc2 = AiAccountEntity(
            id = "acc_claude_web",
            name = "Claude Studio",
            provider = ServiceProvider.CUSTOM_SITE,
            authMethod = AuthMethod.WEB_ISOLATED,
            status = AccountStatus.ACTIVE,
            endpointOrUrl = "https://claude.ai",
            quotaUsed = 12,
            quotaLimit = 50,
            shortcutIndex = 2
        )
        val acc3 = AiAccountEntity(
            id = "acc_cue_role",
            name = "Cue Multi-Peran",
            provider = ServiceProvider.CUE,
            authMethod = AuthMethod.SESSION_TOKEN,
            status = AccountStatus.ACTIVE,
            rolesCsv = "Editor,Analis,Kritikus",
            quotaUsed = 20,
            quotaLimit = 120,
            shortcutIndex = 3
        )
        val acc4 = AiAccountEntity(
            id = "acc_muse_1",
            name = "Muse Kreatif",
            provider = ServiceProvider.MUSE,
            authMethod = AuthMethod.SESSION_TOKEN,
            status = AccountStatus.ACTIVE,
            quotaUsed = 15,
            quotaLimit = 80,
            shortcutIndex = 4
        )
        db.aiAccountDao().upsertAll(listOf(acc1, acc2, acc3, acc4).map { it.encryptedForStorage() })
        settingsStore.setActiveAccountId(acc1.id)

        val note1 = NotebookEntryEntity(
            id = "note_story_brief",
            title = "Panduan Gaya Naskah & Produksi",
            category = NoteCategory.PROJECT_INFO,
            contentMarkdown = "# Panduan Produksi Konten\n- Nada bahasa: **Informatif & Mengalir**\n- Target audiens: Kreator teknologi Indonesia\n- Format akhir: Ringkasan eksekutif + 3 poin aksi.",
            allowAiReadWrite = true,
            tagsCsv = "produksi,gaya,utama"
        )
        val note2 = NotebookEntryEntity(
            id = "note_prompt_tpl",
            title = "Template Evaluasi Tajam",
            category = NoteCategory.PROMPT_TEMPLATE,
            contentMarkdown = "## Checklist Evaluasi\n1. Kejelasan alur\n2. Akurasi fakta\n3. Keaslian sudut pandang",
            allowAiReadWrite = true,
            tagsCsv = "template,evaluasi"
        )
        db.notebookDao().upsertAll(listOf(note1, note2))

        val group = AgentGroupEntity(
            id = "grp_story_studio",
            name = "Tim Produksi Konten",
            description = "Alur kerja Multi-Agent: Penulis Cerita, Editor, Penerjemah, dan Pemeriksa Kualitas.",
            mode = GroupMode.A2A_RELAY,
            channelsCsv = "umum,naskah,qa",
            activeChannel = "umum",
            sharedSkillsCsv = "Struktur Narasi,Audit Kualitas,Lokalisasi ID",
            sharedNotebookIdsCsv = note1.id
        )
        db.agentGroupDao().upsertGroup(group)

        val members = listOf(
            GroupMemberEntity(
                id = "mem_writer",
                groupId = group.id,
                accountId = acc4.id,
                roleTitle = "AI Penulis Cerita",
                handle = "@penulis",
                systemPrompt = "Buat konsep cerita yang kuat dan terstruktur.",
                stepOrder = 1
            ),
            GroupMemberEntity(
                id = "mem_editor",
                groupId = group.id,
                accountId = acc1.id,
                roleTitle = "AI Editor",
                handle = "@editor",
                systemPrompt = "Sempurnakan alur, kejelasan, dan gaya kalimat.",
                stepOrder = 2
            ),
            GroupMemberEntity(
                id = "mem_translator",
                groupId = group.id,
                accountId = acc2.id,
                roleTitle = "AI Penerjemah",
                handle = "@penerjemah",
                systemPrompt = "Adaptasi istilah secara alami ke Bahasa Indonesia.",
                stepOrder = 3
            ),
            GroupMemberEntity(
                id = "mem_qa",
                groupId = group.id,
                accountId = acc3.id,
                roleTitle = "AI Pemeriksa Kualitas",
                handle = "@qa",
                systemPrompt = "Berikan kritik konstruktif dan skor kesiapan publikasi.",
                stepOrder = 4
            )
        )
        db.agentGroupDao().upsertMembers(members)

        db.promptShortcutDao().upsertAll(
            listOf(
                PromptShortcutEntity(
                    id = "sc_1",
                    title = "Ringkas Terstruktur",
                    commandTrigger = "/ringkas",
                    promptBody = "Ringkas materi berikut menjadi poin kunci, risiko utama, dan langkah lanjutan."
                ),
                PromptShortcutEntity(
                    id = "sc_2",
                    title = "Review Tiga Lapis",
                    commandTrigger = "/tinjau",
                    promptBody = "Evaluasi dari sisi kejelasan logika, gaya bahasa, dan kelengkapan data."
                )
            )
        )
    }
}
