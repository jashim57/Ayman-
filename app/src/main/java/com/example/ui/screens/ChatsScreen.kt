package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ChatRoom
import com.example.data.DirectoryProfile
import com.example.data.UiState
import com.example.ui.components.EmptyIllustrationState
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatDateOrTime
import com.example.ui.theme.appStrings

@Composable
fun ChatsScreen(
    currentUserId: String,
    chatsState: UiState<List<ChatRoom>>,
    directoryState: UiState<List<DirectoryProfile>>,
    blockedUids: Set<String>,
    onOpenChat: (chatId: String, peerUid: String, peerName: String) -> Unit,
    onStartChatWithUser: (peerUid: String, peerName: String) -> Unit,
    onBrowseContacts: () -> Unit
) {
    val strings = appStrings
    var search by remember { mutableStateOf("") }

    val directory = (directoryState as? UiState.Success)?.data ?: emptyList()
    val directoryMap = remember(directory) { directory.associateBy { it.userId } }
    val onlinePeople = remember(directory, blockedUids) {
        directory.filter { it.online && it.userId !in blockedUids }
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
            // Search bar
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text(strings.searchChats) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = strings.searchChats
                    )
                },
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
                    .testTag("chats_search_input")
            )

            // Online people horizontal strip
            if (onlinePeople.isNotEmpty()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = strings.onlineNow,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(onlinePeople, key = { it.userId }) { person ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(68.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onStartChatWithUser(person.userId, person.displayName)
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                UserAvatar(
                                    name = person.displayName,
                                    avatarUrl = person.avatarUrl,
                                    size = 54.dp,
                                    showOnlineIndicator = true,
                                    online = true
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = person.displayName.substringBefore(" "),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            when (chatsState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    EmptyIllustrationState(
                        title = strings.noChatsTitle,
                        subtitle = chatsState.message,
                        actionLabel = strings.startChat,
                        onAction = onBrowseContacts
                    )
                }
                is UiState.Success -> {
                    val filtered = remember(chatsState.data, search, blockedUids) {
                        chatsState.data.filter { room ->
                            val peerUid = room.participantUids.firstOrNull { it != currentUserId } ?: ""
                            if (peerUid in blockedUids) return@filter false
                            if (search.isBlank()) true
                            else {
                                val peerName = room.participantNames[peerUid] ?: ""
                                peerName.contains(search, ignoreCase = true) ||
                                    room.lastMessageText.contains(search, ignoreCase = true)
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        EmptyIllustrationState(
                            title = strings.noChatsTitle,
                            subtitle = strings.noChatsSubtitle,
                            actionLabel = strings.startChat,
                            onAction = onBrowseContacts,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filtered, key = { it.id }) { room ->
                                val peerUid = room.participantUids.firstOrNull { it != currentUserId } ?: ""
                                val peerProfile = directoryMap[peerUid]
                                val peerName = peerProfile?.displayName
                                    ?: room.participantNames[peerUid]
                                    ?: "Contact"

                                Surface(
                                    onClick = { onOpenChat(room.id, peerUid, peerName) },
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("chat_item_${room.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        UserAvatar(
                                            name = peerName,
                                            avatarUrl = peerProfile?.avatarUrl,
                                            size = 52.dp,
                                            showOnlineIndicator = true,
                                            online = peerProfile?.online == true
                                        )
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = peerName,
                                                    style = MaterialTheme.typography.titleMedium.copy(
                                                        fontWeight = FontWeight.SemiBold
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = formatDateOrTime(room.updatedAt),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                when (room.lastMessageType) {
                                                    "image" -> Icon(
                                                        Icons.Filled.Photo,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(14.dp),
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                    "voice" -> Icon(
                                                        Icons.Filled.Mic,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(14.dp),
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                Text(
                                                    text = room.lastMessageText.ifBlank { strings.startChat },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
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

        FloatingActionButton(
            onClick = onBrowseContacts,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("new_chat_fab")
        ) {
            Icon(
                imageVector = Icons.Filled.ChatBubble,
                contentDescription = strings.startChat
            )
        }
    }
}
