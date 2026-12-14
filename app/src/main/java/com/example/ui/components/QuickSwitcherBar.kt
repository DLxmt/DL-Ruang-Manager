package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.net.Uri
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.AiAccountEntity
import com.example.data.model.AccountStatus
import com.example.data.model.ServiceProvider
import java.io.File
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.EmeraldHealthy
import com.example.ui.theme.RoseAlert

@Composable
fun QuickSwitcherBar(
    accounts: List<AiAccountEntity>,
    activeAccount: AiAccountEntity?,
    selectedFilter: ServiceProvider?,
    searchQuery: String,
    onSelectAccount: (AiAccountEntity) -> Unit,
    onFilterChange: (ServiceProvider?) -> Unit,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSearchAndFilter by remember { mutableStateOf(false) }

    val filteredAccounts = remember(accounts, selectedFilter, searchQuery) {
        accounts.filter { acc ->
            val matchesProvider = selectedFilter == null || acc.provider == selectedFilter
            val matchesQuery = searchQuery.isBlank() ||
                acc.name.contains(searchQuery, ignoreCase = true) ||
                acc.provider.displayName.contains(searchQuery, ignoreCase = true)
            matchesProvider && matchesQuery
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (filteredAccounts.isEmpty()) {
                    Text(
                        text = if (accounts.isEmpty()) {
                            "Belum ada akun AI."
                        } else {
                            "Tidak ada akun yang cocok dengan filter."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
                    )
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(start = 16.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                    itemsIndexed(filteredAccounts, key = { _, acc -> acc.id }) { index, account ->
                        val isActive = activeAccount?.id == account.id
                        val shortcutNumber = if (account.shortcutIndex in 1..9) account.shortcutIndex else (index + 1).takeIf { it <= 9 }
                        val statusColor = when (account.status) {
                            AccountStatus.ACTIVE -> EmeraldHealthy
                            AccountStatus.RATE_LIMITED -> AmberWarn
                            AccountStatus.EXPIRED, AccountStatus.OFFLINE -> RoseAlert
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isActive) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            },
                            border = BorderStroke(
                                width = if (isActive) 1.5.dp else 1.dp,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                }
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectAccount(account) }
                                .testTag("quick_chip_${account.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (account.customIconUri.isNotBlank()) {
                                    val avatarModel: Any = remember(account.customIconUri) {
                                        val file = File(account.customIconUri)
                                        if (file.exists()) file else Uri.parse(account.customIconUri)
                                    }
                                    AsyncImage(
                                        model = avatarModel,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Text(
                                    text = account.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = account.provider.shortCode,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (shortcutNumber != null) {
                                    Text(
                                        text = "#$shortcutNumber",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isActive) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Aktif",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                }
                IconButton(
                    onClick = { showSearchAndFilter = !showSearchAndFilter },
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(34.dp)
                        .testTag("quick_switcher_filter_toggle")
                ) {
                    Icon(
                        imageVector = if (showSearchAndFilter) Icons.Filled.Close else Icons.Filled.FilterList,
                        contentDescription = "Saring Akun",
                        tint = if (selectedFilter != null || searchQuery.isNotBlank()) {
                            MaterialTheme.colorScheme.primary
                        } else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (showSearchAndFilter) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Cari chip akun AI...") },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("quick_switcher_search_input")
                )

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 4.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedFilter == null,
                            onClick = { onFilterChange(null) },
                            label = { Text("Semua") }
                        )
                    }
                    itemsIndexed(ServiceProvider.entries) { _, provider ->
                        FilterChip(
                            selected = selectedFilter == provider,
                            onClick = {
                                onFilterChange(if (selectedFilter == provider) null else provider)
                            },
                            label = { Text(provider.shortCode) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }
            }
        }
    }
}
