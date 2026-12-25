package com.veritasbible.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veritasbible.app.data.CryptoUtils
import com.veritasbible.app.data.Note
import com.veritasbible.app.ui.BibleViewModel
import com.veritasbible.app.ui.LocalAppLanguage
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    viewModel: BibleViewModel,
    modifier: Modifier = Modifier,
    onNavigateToReader: () -> Unit
) {
    val notes by viewModel.allNotes.collectAsState()
    var memoSearchQuery by remember { mutableStateOf("") }
    // 삭제는 되돌릴 수 없으므로 확인을 받는다.
    var noteToDelete by remember { mutableStateOf<Note?>(null) }
    val koToEn by viewModel.bookKoToEn.collectAsState()
    val appLanguage = LocalAppLanguage.current

    // Decrypt and preprocess notes
    val decryptedNotes = remember(notes, memoSearchQuery) {
        notes.map { note ->
            val plainText = CryptoUtils.decrypt(note.content)
            note.copy(content = plainText)
        }.filter { note ->
            if (memoSearchQuery.trim().isEmpty()) true
            else {
                note.content.contains(memoSearchQuery, ignoreCase = true) ||
                        note.book.contains(memoSearchQuery, ignoreCase = true)
            }
        }
    }

    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    text = tr("notes_title"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // Inline search bar for private memos
                OutlinedTextField(
                    value = memoSearchQuery,
                    onValueChange = { memoSearchQuery = it },
                    placeholder = { Text(tr("notes_search_placeholder")) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search notes",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notes_search_input"),
                    shape = RoundedCornerShape(14.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    ),
                    singleLine = true,
                    trailingIcon = {
                        if (memoSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { memoSearchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Outlined.SearchOff,
                                    contentDescription = "Clear",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (decryptedNotes.isEmpty()) {
                // Empty state or search filtering non matching state
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.EditNote,
                        contentDescription = "No memos yet",
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                        modifier = Modifier.size(80.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = tr(if (memoSearchQuery.isNotEmpty()) "notes_empty_filtered_title" else "notes_empty_title"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tr(if (memoSearchQuery.isNotEmpty()) "notes_empty_filtered_desc" else "notes_empty_desc"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text(
                            text = trf("notes_count", decryptedNotes.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }

                    items(decryptedNotes, key = { it.id }) { note ->
                        NoteItemCard(
                            note = note,
                            bookLabel = getBookTranslation(note.book, appLanguage, koToEn),
                            onGoToScripture = {
                                viewModel.openVerse(note.book, note.chapter, note.verse)
                                onNavigateToReader()
                            },
                            onDelete = { noteToDelete = note }
                        )
                    }
                }
            }
        }
    }

    noteToDelete?.let { target ->
        val reference = "${getBookTranslation(target.book, appLanguage, koToEn)} ${target.chapter}:${target.verse}"
        AlertDialog(
            onDismissRequest = { noteToDelete = null },
            title = { Text(tr("notes_delete_confirm_title"), fontWeight = FontWeight.Bold) },
            text = { Text(trf("notes_delete_confirm_desc", reference)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteNote(target.id)
                        noteToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_note_button")
                ) {
                    Text(tr("common_delete"))
                }
            },
            dismissButton = {
                TextButton(onClick = { noteToDelete = null }) {
                    Text(tr("common_cancel"))
                }
            }
        )
    }
}

@Composable
fun NoteItemCard(
    note: Note,
    bookLabel: String,
    onGoToScripture: () -> Unit,
    onDelete: () -> Unit
) {
    val datePattern = tr("notes_date_pattern")
    val dateStr = remember(note.createdAt, datePattern) {
        val sdf = SimpleDateFormat(datePattern, Locale.getDefault())
        sdf.format(Date(note.createdAt))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
            .testTag("note_item_card_${note.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header: Verse citation badge and timestamp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable { onGoToScripture() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$bookLabel ${note.chapter}:${note.verse}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = tr("notes_go_to_verse"),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f)
                        )
                    }
                }

                // Deleting notes icon button
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("delete_note_button_${note.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Delete memo",
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Body content decrypted plain text
            Text(
                text = note.content,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Date stamp indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateStr,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
