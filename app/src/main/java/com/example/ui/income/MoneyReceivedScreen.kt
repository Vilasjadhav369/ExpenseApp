package com.example.ui.income

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.MoneyReceivedEntity
import com.example.domain.MoneyFormatter
import com.example.domain.MoneyReceivedSource
import com.example.ui.components.AppleInsetDivider
import com.example.ui.components.AppleLargeTitleHeader
import com.example.ui.components.ApplePillChip
import com.example.ui.components.LedgerCard
import com.example.ui.components.LedgerDateFormatter
import com.example.ui.components.LedgerEmptyState
import com.example.ui.components.MoneySourceVisuals
import com.example.ui.components.SquircleIconBadge
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MoneyCaptionStyle
import com.example.ui.theme.MoneyHeroStyle
import com.example.ui.theme.MoneyRowStyle
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyReceivedScreen(
    state: MoneyReceivedUiState,
    onBack: () -> Unit,
    onAddReceived: () -> Unit,
    onEditReceived: (Long) -> Unit,
    onSelectSourceFilter: (MoneyReceivedSource?) -> Unit,
    onSoftDelete: (Long) -> Unit,
    onRestore: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val ledgerColors = LocalLedgerColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val groupedEntries = remember(state.entries) {
        state.entries.groupBy { LedgerDateFormatter.dayBucketKey(it.timestampMillis) }
            .toList()
            .sortedByDescending { it.first }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppleLargeTitleHeader(
                title = "Money Received",
                subtitleBadge = "Inflows",
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("money_received_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddReceived,
                icon = { Icon(Icons.Rounded.Add, contentDescription = "Log Money Received") },
                text = { Text("Log Received") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(999.dp),
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                modifier = Modifier.testTag("money_received_add_fab")
            )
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "received_hero") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                        border = BorderStroke(1.dp, ledgerColors.heroGlassBorder),
                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        listOf(ledgerColors.heroStart, ledgerColors.heroEnd)
                                    )
                                )
                                .drawBehind {
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                ledgerColors.heroGlow.copy(alpha = 0.22f),
                                                Color.Transparent
                                            ),
                                            center = Offset(size.width * 0.9f, size.height * 0.15f),
                                            radius = size.maxDimension * 0.6f
                                        ),
                                        center = Offset(size.width * 0.9f, size.height * 0.15f),
                                        radius = size.maxDimension * 0.6f
                                    )
                                }
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "RECEIVED IN ${state.currentMonth.displayTitle().uppercase()}",
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                                    color = ledgerColors.heroTextMuted
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = ledgerColors.heroGlassSurface,
                                    border = BorderStroke(1.dp, ledgerColors.heroGlassBorder)
                                ) {
                                    Text(
                                        text = "No Debt",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ledgerColors.heroPositive,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = "+${MoneyFormatter.formatPaise(state.monthTotalPaise)}",
                                style = MoneyHeroStyle,
                                color = ledgerColors.heroPositive,
                                modifier = Modifier.testTag("money_received_month_total")
                            )
                            Text(
                                text = "Tracked separately from People IOUs — parents & allowances never create debt.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ledgerColors.heroTextMuted
                            )
                        }
                    }
                }

                item(key = "source_filters") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item(key = "filter_all") {
                            ApplePillChip(
                                label = "All",
                                selected = state.selectedSourceFilter == null,
                                onClick = { onSelectSourceFilter(null) },
                                modifier = Modifier.testTag("received_filter_all")
                            )
                        }
                        items(MoneyReceivedSource.entries, key = { it.name }) { source ->
                            ApplePillChip(
                                label = source.displayLabel,
                                selected = state.selectedSourceFilter == source,
                                onClick = {
                                    onSelectSourceFilter(
                                        if (state.selectedSourceFilter == source) null else source
                                    )
                                },
                                modifier = Modifier.testTag("received_filter_${source.name.lowercase()}")
                            )
                        }
                    }
                }

                if (groupedEntries.isEmpty()) {
                    item(key = "received_empty") {
                        LedgerEmptyState(
                            icon = Icons.Rounded.AccountBalanceWallet,
                            title = if (state.selectedSourceFilter == null) {
                                "No Money Received Yet"
                            } else {
                                "No ${state.selectedSourceFilter.displayLabel} Entries"
                            },
                            subtitle = "Log monthly transfers from parents, stipends, or refunds to track your true remaining balance.",
                            actionLabel = "Log Money from Parents",
                            actionTestTag = "money_received_empty_add",
                            onAction = onAddReceived
                        )
                    }
                } else {
                    groupedEntries.forEach { (dayBucket, itemsForDay) ->
                        item(key = "day_header_$dayBucket") {
                            val daySum = itemsForDay.sumOf { it.amountPaise }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = LedgerDateFormatter.formatDateGroupHeader(dayBucket),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = ledgerColors.owesMe.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = "+${MoneyFormatter.formatPaise(daySum, trimZeroPaise = true)}",
                                        style = MoneyCaptionStyle,
                                        color = ledgerColors.owesMe,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        item(key = "day_card_$dayBucket") {
                            LedgerCard(modifier = Modifier.fillMaxWidth()) {
                                itemsForDay.forEachIndexed { idx, entry ->
                                    if (idx > 0) {
                                        AppleInsetDivider(startIndent = 72.dp)
                                    }
                                    MoneyReceivedRow(
                                        entry = entry,
                                        onClick = { onEditReceived(entry.id) },
                                        onDelete = {
                                            onSoftDelete(entry.id)
                                            scope.launch {
                                                val result = snackbarHostState.showSnackbar(
                                                    message = "Entry deleted",
                                                    actionLabel = "Undo",
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    onRestore(entry.id)
                                                }
                                            }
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

@Composable
private fun MoneyReceivedRow(
    entry: MoneyReceivedEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val source = MoneyReceivedSource.fromStorage(entry.source)
    val accent = MoneySourceVisuals.accentColorFor(source)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
            .testTag("money_received_row_${entry.id}"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SquircleIconBadge(
            icon = MoneySourceVisuals.iconFor(source),
            tint = accent,
            contentDescription = source.displayLabel
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = entry.note.ifBlank { source.displayLabel },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${source.displayLabel} · ${entry.paymentMethod}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = LedgerDateFormatter.formatRelativeDateTime12h(entry.timestampMillis),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Text(
            text = "+${MoneyFormatter.formatPaise(entry.amountPaise, trimZeroPaise = true)}",
            style = MoneyRowStyle,
            color = ledgerColors.owesMe
        )

        IconButton(
            onClick = onDelete,
            modifier = Modifier.testTag("money_received_delete_${entry.id}")
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete entry",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
