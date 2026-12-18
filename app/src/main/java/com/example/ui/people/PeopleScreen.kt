package com.example.ui.people

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.MoneyFormatter
import com.example.ui.components.AppleDisclosureChevron
import com.example.ui.components.AppleInsetDivider
import com.example.ui.components.AppleLargeTitleHeader
import com.example.ui.components.AppleSectionHeader
import com.example.ui.components.AppleSheetHeader
import com.example.ui.components.CategoryVisuals
import com.example.ui.components.LedgerCard
import com.example.ui.components.LedgerDateFormatter
import com.example.ui.components.LedgerEmptyState
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MoneyCaptionStyle
import com.example.ui.theme.MoneyRowStyle
import com.example.ui.theme.MoneyTitleStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleScreen(
    state: PeopleUiState,
    onOpenPerson: (Long) -> Unit,
    onAddPerson: (String, String, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddSheet by remember { mutableStateOf(false) }
    val ledgerColors = LocalLedgerColors.current

    if (showAddSheet) {
        AddPersonSheet(
            onDismiss = { showAddSheet = false },
            onConfirm = { name, phone, color ->
                onAddPerson(name, phone, color)
                showAddSheet = false
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AppleLargeTitleHeader(
                title = "People",
                subtitleBadge = if (state.people.isNotEmpty()) "${state.people.size} contacts" else null
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                modifier = Modifier.testTag("people_add_fab")
            ) {
                Icon(Icons.Rounded.PersonAdd, contentDescription = "Add Person")
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Net Summary Card
                item(key = "people_net_summary") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppleSectionHeader("Net Balances")
                        LedgerCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Owed to You",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = MoneyFormatter.formatPaise(state.summary.totalOwedToMePaise),
                                        style = MoneyTitleStyle,
                                        color = ledgerColors.owesMe,
                                        modifier = Modifier.testTag("people_total_owed_to_me")
                                    )
                                }
                                VerticalDivider(
                                    modifier = Modifier
                                        .height(36.dp)
                                        .padding(horizontal = 14.dp),
                                    color = ledgerColors.hairlineBorder
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        text = "You Owe",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = MoneyFormatter.formatPaise(state.summary.totalIOwePaise),
                                        style = MoneyTitleStyle,
                                        color = ledgerColors.iOwe,
                                        modifier = Modifier.testTag("people_total_i_owe")
                                    )
                                }
                            }
                        }
                    }
                }

                if (state.people.isEmpty()) {
                    item(key = "people_empty") {
                        LedgerEmptyState(
                            icon = Icons.Rounded.Groups,
                            title = "No People Added Yet",
                            subtitle = "Add friends, roommates, or family to track money lent, borrowed, and shared expenses.",
                            actionLabel = "Add Person",
                            actionTestTag = "people_empty_add_button",
                            onAction = { showAddSheet = true }
                        )
                    }
                } else {
                    item(key = "people_list") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            AppleSectionHeader("Contacts")
                            LedgerCard(modifier = Modifier.fillMaxWidth()) {
                                state.people.forEachIndexed { idx, person ->
                                    if (idx > 0) {
                                        AppleInsetDivider(startIndent = 72.dp)
                                    }
                                    val avatarColor = Color(person.avatarColorArgb.toInt())
                                    val balanceColor = when {
                                        person.balancePaise > 0L -> ledgerColors.owesMe
                                        person.balancePaise < 0L -> ledgerColors.iOwe
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    val balanceSubtitle = when {
                                        person.balancePaise > 0L -> "owes you"
                                        person.balancePaise < 0L -> "you owe"
                                        else -> "settled up"
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenPerson(person.id) }
                                            .padding(start = 16.dp, end = 12.dp, top = 13.dp, bottom = 13.dp)
                                            .testTag("person_row_${person.id}"),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val squircleShape = RoundedCornerShape(14.dp)
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(squircleShape)
                                                .background(avatarColor.copy(alpha = 0.14f))
                                                .border(1.dp, avatarColor.copy(alpha = 0.24f), squircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = person.name.take(2).uppercase(),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = avatarColor
                                            )
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = person.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val detail = when {
                                                person.nextDueDateMillis != null ->
                                                    "Due ${LedgerDateFormatter.formatShortDate(person.nextDueDateMillis)}"
                                                person.phoneNote.isNotBlank() -> person.phoneNote
                                                else -> "Tap to view ledger & settle"
                                            }
                                            Text(
                                                text = detail,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = MoneyFormatter.formatPaise(
                                                    if (person.balancePaise < 0L) -person.balancePaise else person.balancePaise
                                                ),
                                                style = MoneyRowStyle,
                                                color = balanceColor
                                            )
                                            Text(
                                                text = balanceSubtitle,
                                                style = MoneyCaptionStyle,
                                                color = balanceColor
                                            )
                                        }

                                        AppleDisclosureChevron()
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddPersonSheet(
    onDismiss: () -> Unit,
    onConfirm: (String, String, Long) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phoneNote by remember { mutableStateOf("") }
    var colorArgb by remember { mutableLongStateOf(CategoryVisuals.availableColors.first()) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AppleSheetHeader(
                title = "Add Person",
                subtitle = "Create a contact to split expenses and track IOUs."
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_person_name_input")
            )

            OutlinedTextField(
                value = phoneNote,
                onValueChange = { phoneNote = it },
                label = { Text("Phone or Note (optional)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Avatar Color",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(CategoryVisuals.availableColors) { argb ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(argb.toInt()))
                                .clickable { colorArgb = argb },
                            contentAlignment = Alignment.Center
                        ) {
                            if (colorArgb == argb) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    enabled = name.isNotBlank(),
                    onClick = { onConfirm(name.trim(), phoneNote.trim(), colorArgb) },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("add_person_save_button")
                ) {
                    Text("Add Person")
                }
            }
        }
    }
}
