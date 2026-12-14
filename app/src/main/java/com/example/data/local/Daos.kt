package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AiAccountDao {
    @Query("SELECT * FROM ai_accounts ORDER BY shortcutIndex ASC, createdAt DESC")
    fun observeAll(): Flow<List<AiAccountEntity>>

    @Query("SELECT * FROM ai_accounts")
    suspend fun getAllOnce(): List<AiAccountEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: AiAccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(accounts: List<AiAccountEntity>)

    @Query("DELETE FROM ai_accounts WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface AgentGroupDao {
    @Query("SELECT * FROM agent_groups ORDER BY createdAt DESC")
    fun observeGroups(): Flow<List<AgentGroupEntity>>

    @Query("SELECT * FROM agent_groups")
    suspend fun getGroupsOnce(): List<AgentGroupEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGroup(group: AgentGroupEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGroups(groups: List<AgentGroupEntity>)

    @Query("DELETE FROM agent_groups WHERE id = :groupId")
    suspend fun deleteGroup(groupId: String)

    @Query("SELECT * FROM group_members ORDER BY stepOrder ASC")
    fun observeAllMembers(): Flow<List<GroupMemberEntity>>

    @Query("SELECT * FROM group_members WHERE groupId = :groupId ORDER BY stepOrder ASC")
    suspend fun getMembersForGroupOnce(groupId: String): List<GroupMemberEntity>

    @Query("SELECT * FROM group_members")
    suspend fun getAllMembersOnce(): List<GroupMemberEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMember(member: GroupMemberEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMembers(members: List<GroupMemberEntity>)

    @Query("DELETE FROM group_members WHERE id = :memberId")
    suspend fun deleteMember(memberId: String)

    @Query("DELETE FROM group_members WHERE groupId = :groupId")
    suspend fun deleteMembersByGroup(groupId: String)

    @Query("SELECT * FROM group_messages WHERE groupId = :groupId ORDER BY timestamp ASC")
    fun observeMessages(groupId: String): Flow<List<GroupMessageEntity>>

    @Query("SELECT * FROM group_messages")
    suspend fun getAllMessagesOnce(): List<GroupMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: GroupMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<GroupMessageEntity>)

    @Query("DELETE FROM group_messages WHERE groupId = :groupId")
    suspend fun clearMessages(groupId: String)
}

@Dao
interface ProxyDao {
    @Query("SELECT * FROM proxy_nodes ORDER BY isGlobalRelay DESC, poolName ASC, name ASC")
    fun observeAll(): Flow<List<ProxyNodeEntity>>

    @Query("SELECT * FROM proxy_nodes")
    suspend fun getAllOnce(): List<ProxyNodeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(proxy: ProxyNodeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(proxies: List<ProxyNodeEntity>)

    @Query("DELETE FROM proxy_nodes WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface NotebookDao {
    @Query("SELECT * FROM notebook_entries ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<NotebookEntryEntity>>

    @Query("SELECT * FROM notebook_entries")
    suspend fun getAllOnce(): List<NotebookEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: NotebookEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<NotebookEntryEntity>)

    @Query("DELETE FROM notebook_entries WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface PromptShortcutDao {
    @Query("SELECT * FROM prompt_shortcuts ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PromptShortcutEntity>>

    @Query("SELECT * FROM prompt_shortcuts")
    suspend fun getAllOnce(): List<PromptShortcutEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(shortcut: PromptShortcutEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(shortcuts: List<PromptShortcutEntity>)

    @Query("DELETE FROM prompt_shortcuts WHERE id = :id")
    suspend fun deleteById(id: String)
}
