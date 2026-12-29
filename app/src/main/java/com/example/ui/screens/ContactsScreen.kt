package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ContactEntry
import com.example.data.DirectoryProfile
import com.example.data.UiState
import com.example.ui.components.EmptyIllustrationState
import com.example.ui.components.ReportUserDialog
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatDateOrTime
import com.example.ui.theme.PresenceGreen
import com.example.ui.theme.appStrings

@Composable
fun ContactsScreen(
    directoryState: UiState<List<DirectoryProfile>>,
    contactsState: UiState<List<ContactEntry>>,
    blockedUids: Set<String>,
    onStartChat: (peerUid: String, peerName: String) -> Unit,
    onPlaceCall: (peerUid: String, peerName: String, callType: String) -> Unit,
    onSaveContact: (DirectoryProfile) -> Unit,
    onRemoveContact: (contactUid: String) -> Unit,
    onToggleBlock: (targetUid: String) -> Unit,
    onReport: (reportedUid: String, reason: String, details: String?) -> Unit
) {
    val strings = appStrings
    var query by remember { mutableStateOf("") }
    var reportTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    val savedIds = remember(contactsState) {
        ((contactsState as? UiState.Success)?.data ?: emptyList()).map { it.contactUid }.toSet()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .align(Alignment.TopCenter)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(strings.searchContacts) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = strings.searchContacts) },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("contacts_search_input")
        )

        when (directoryState) {
            is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is UiState.Error -> EmptyIllustrationState(
                title = strings.noContactsTitle,
                subtitle = directoryState.message
            )
            is UiState.Success -> {
                val filtered = remember(directoryState.data, query) {
                    directoryState.data.filter { person ->
                        if (query.isBlank()) true
                        else person.displayName.contains(query, ignoreCase = true) ||
                            person.handle.contains(query, ignoreCase = true) ||
                            person.countryCode.contains(query)
                    }.sortedWith(
                        compareByDescending<DirectoryProfile> { it.userId in savedIds }
                            .thenByDescending { it.online }
                            .thenBy { it.displayName.lowercase() }
                    )
                }

                if (filtered.isEmpty()) {
                    EmptyIllustrationState(
                        title = strings.noContactsTitle,
                        subtitle = strings.noContactsSubtitle,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        item {
                            Text(
                                text = strings.discoverPeople,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                        items(filtered, key = { it.userId }) { person ->
                            val isSaved = person.userId in savedIds
                            val isBlocked = person.userId in blockedUids
                            var menuExpanded by remember { mutableStateOf(false) }

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserAvatar(
                                        name = person.displayName,
                                        avatarUrl = person.avatarUrl,
                                        size = 48.dp,
                                        showOnlineIndicator = true,
                                        online = person.online && !isBlocked
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = person.displayName,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sub = buildString {
                                            append("@${person.handle} · ${person.countryCode}")
                                            if (isBlocked) append(" · ${strings.blockedBadge}")
                                            else if (person.online) append(" · ${strings.online}")
                                            else if (person.lastSeen != null) append(" · ${formatDateOrTime(person.lastSeen)}")
                                        }
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (person.online && !isBlocked) PresenceGreen
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    IconButton(
                                        onClick = { onStartChat(person.userId, person.displayName) },
                                        enabled = !isBlocked
                                    ) {
                                        Icon(
                                            Icons.Filled.ChatBubbleOutline,
                                            contentDescription = strings.navChats,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onPlaceCall(person.userId, person.displayName, "voice") },
                                        enabled = !isBlocked
                                    ) {
                                        Icon(
                                            Icons.Filled.Call,
                                            contentDescription = strings.voiceCalls,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Box {
                                        IconButton(onClick = { menuExpanded = true }) {
                                            Icon(Icons.Filled.MoreVert, contentDescription = "More")
                                        }
                                        DropdownMenu(
                                            expanded = menuExpanded,
                                            onDismissRequest = { menuExpanded = false }
                                        ) {
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Filled.Videocam, contentDescription = null) },
                                                text = { Text(strings.videoCalls) },
                                                enabled = !isBlocked,
                                                onClick = {
                                                    menuExpanded = false
                                                    onPlaceCall(person.userId, person.displayName, "video")
                                                }
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(
                                                        if (isSaved) Icons.Filled.BookmarkAdded else Icons.Filled.BookmarkBorder,
                                                        contentDescription = null
                                                    )
                                                },
                                                text = { Text(if (isSaved) strings.removeContact else strings.addContact) },
                                                onClick = {
                                                    menuExpanded = false
                                                    if (isSaved) onRemoveContact(person.userId) else onSaveContact(person)
                                                }
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Filled.Block, contentDescription = null) },
                                                text = { Text(if (isBlocked) strings.unblockUser else strings.blockUser) },
                                                onClick = {
                                                    menuExpanded = false
                                                    onToggleBlock(person.userId)
                                                }
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Filled.Flag, contentDescription = null) },
                                                text = { Text(strings.reportUser) },
                                                onClick = {
                                                    menuExpanded = false
                                                    reportTarget = person.userId to person.displayName
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    reportTarget?.let { (uid, name) ->
        ReportUserDialog(
            targetName = name,
            onDismiss = { reportTarget = null },
            onSubmit = { reason, details ->
                reportTarget = null
                onReport(uid, reason, details)
            }
        )
    }
}
