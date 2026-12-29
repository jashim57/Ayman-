package com.example.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.InternationalCountryCodes
import com.example.data.UserPrivate
import com.example.ui.theme.appStrings

@Composable
fun ProfileSetupDialog(
    existingProfile: UserPrivate?,
    defaultName: String,
    defaultHandleSeed: String,
    dismissable: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        displayName: String,
        handle: String,
        countryCode: String,
        phoneNumber: String?,
        bio: String?,
        discoverable: Boolean
    ) -> Unit
) {
    val strings = appStrings
    var displayName by remember(existingProfile) {
        mutableStateOf(existingProfile?.displayName?.ifBlank { defaultName } ?: defaultName)
    }
    var handle by remember(existingProfile) {
        mutableStateOf(
            existingProfile?.handle?.ifBlank { defaultHandleSeed } ?: defaultHandleSeed
        )
    }
    var countryCode by remember(existingProfile) {
        mutableStateOf(existingProfile?.countryCode ?: "+880")
    }
    var phone by remember(existingProfile) {
        mutableStateOf(existingProfile?.phoneNumber ?: "")
    }
    var bio by remember(existingProfile) {
        mutableStateOf(existingProfile?.bio ?: "")
    }
    var discoverable by remember(existingProfile) {
        mutableStateOf(existingProfile?.discoverable ?: true)
    }
    var menuExpanded by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = { if (dismissable) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = dismissable,
            dismissOnClickOutside = dismissable,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (existingProfile == null) strings.completeProfileTitle else strings.editProfile,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = strings.completeProfileSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it.take(60) },
                    label = { Text(strings.displayName) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input")
                )

                OutlinedTextField(
                    value = handle,
                    onValueChange = { raw ->
                        handle = raw.lowercase().replace(Regex("[^a-z0-9_]"), "").take(30)
                    },
                    label = { Text(strings.handleLabel) },
                    prefix = { Text("@") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_handle_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val currentCountry = InternationalCountryCodes.firstOrNull { it.dialCode == countryCode }
                    Column {
                        OutlinedButton(
                            onClick = { menuExpanded = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(56.dp)
                                .testTag("country_code_button")
                        ) {
                            Text("${currentCountry?.flag ?: "🌐"} $countryCode")
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            InternationalCountryCodes.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text("${option.flag}  ${option.name} (${option.dialCode})") },
                                    onClick = {
                                        countryCode = option.dialCode
                                        menuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it.filter { ch -> ch.isDigit() || ch == '+' || ch == '-' || ch == ' ' }.take(20) },
                        label = { Text(strings.internationalPhone) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("profile_phone_input")
                    )
                }

                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it.take(160) },
                    label = { Text(strings.bioLabel) },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_bio_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.discoverableLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = discoverable,
                        onCheckedChange = { discoverable = it },
                        modifier = Modifier.testTag("profile_discoverable_switch")
                    )
                }

                if (localError != null) {
                    Text(
                        text = localError ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (dismissable) {
                        TextButton(onClick = onDismiss) {
                            Text(strings.cancel)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Button(
                        onClick = {
                            val cleanHandle = handle.trim().lowercase()
                            when {
                                displayName.trim().isEmpty() -> localError = "Please enter your name"
                                cleanHandle.length < 3 -> localError = "Handle needs at least 3 characters"
                                else -> {
                                    localError = null
                                    val fullPhone = phone.trim().takeIf { it.isNotEmpty() }?.let { p ->
                                        if (p.startsWith("+")) p else "$countryCode$p"
                                    }
                                    onSave(
                                        displayName.trim(),
                                        cleanHandle,
                                        countryCode,
                                        fullPhone,
                                        bio.trim().takeIf { it.isNotEmpty() },
                                        discoverable
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("profile_save_button")
                    ) {
                        Text(strings.save)
                    }
                }
            }
        }
    }
}
