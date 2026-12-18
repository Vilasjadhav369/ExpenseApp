package com.example.ui.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.example.data.db.CategoryEntity
import com.example.ui.components.AppleInsetDivider
import com.example.ui.components.AppleSheetHeader
import com.example.ui.components.CategoryVisuals
import com.example.ui.components.SquircleIconBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryManagerDialog(
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onAddCategory: (String, String, Long) -> Unit,
    onUpdateCategory: (CategoryEntity) -> Unit,
    onToggleArchived: (Long, Boolean) -> Unit
) {
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var nameInput by remember { mutableStateOf("") }
    var selectedIconKey by remember { mutableStateOf(CategoryVisuals.availableIcons.first().first) }
    var selectedColorArgb by remember { mutableLongStateOf(CategoryVisuals.availableColors.first()) }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppleSheetHeader(
                title = "Manage Categories",
                subtitle = "Create, customize, or archive expense categories."
            )

            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                label = { Text(if (editingCategory != null) "Edit Category Name" else "New Category Name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("category_name_input")
            )

            Text(
                text = "Icon",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CategoryVisuals.availableIcons) { (key, icon) ->
                    val selected = selectedIconKey == key
                    val shape = RoundedCornerShape(12.dp)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(42.dp)
                            .clip(shape)
                            .background(
                                if (selected) Color(selectedColorArgb.toInt()).copy(alpha = 0.2f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .border(
                                width = if (selected) 2.dp else 0.dp,
                                color = if (selected) Color(selectedColorArgb.toInt()) else Color.Transparent,
                                shape = shape
                            )
                            .clickable { selectedIconKey = key },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = key,
                            tint = if (selected) Color(selectedColorArgb.toInt()) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Text(
                text = "Color",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(CategoryVisuals.availableColors) { argb ->
                    val selected = selectedColorArgb == argb
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(argb.toInt()))
                            .clickable { selectedColorArgb = argb },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected color",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (editingCategory != null) {
                    TextButton(onClick = {
                        editingCategory = null
                        nameInput = ""
                    }) {
                        Text("Cancel Edit")
                    }
                }
                Button(
                    enabled = nameInput.isNotBlank(),
                    shape = RoundedCornerShape(999.dp),
                    onClick = {
                        val current = editingCategory
                        if (current != null) {
                            onUpdateCategory(
                                current.copy(
                                    name = nameInput.trim(),
                                    iconKey = selectedIconKey,
                                    colorArgb = selectedColorArgb
                                )
                            )
                            editingCategory = null
                        } else {
                            onAddCategory(nameInput.trim(), selectedIconKey, selectedColorArgb)
                        }
                        nameInput = ""
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("category_save_button")
                ) {
                    Text(if (editingCategory != null) "Update" else "Add Category")
                }
            }

            AppleInsetDivider(startIndent = 0.dp)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(categories, key = { it.id }) { cat ->
                    val color = Color(cat.colorArgb.toInt())
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            SquircleIconBadge(
                                icon = CategoryVisuals.iconForKey(cat.iconKey),
                                tint = color.copy(alpha = if (cat.isArchived) 0.45f else 1f),
                                contentDescription = cat.name,
                                size = 36.dp,
                                cornerRadius = 11.dp,
                                iconSize = 18.dp
                            )
                            Column {
                                Text(
                                    text = cat.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (cat.isArchived) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                if (cat.isArchived) {
                                    Text(
                                        text = "Archived",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    editingCategory = cat
                                    nameInput = cat.name
                                    selectedIconKey = cat.iconKey
                                    selectedColorArgb = cat.colorArgb
                                }
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit category")
                            }
                            IconButton(
                                onClick = { onToggleArchived(cat.id, !cat.isArchived) }
                            ) {
                                Icon(
                                    imageVector = if (cat.isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                                    contentDescription = if (cat.isArchived) "Unarchive" else "Archive"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
