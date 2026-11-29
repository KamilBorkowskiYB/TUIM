package com.g2jackob.tuim.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.g2jackob.tuim.data.local.ShoppingListEntity
import com.g2jackob.tuim.data.local.TokenStore
import com.g2jackob.tuim.data.network.UserWebSocket
import com.g2jackob.tuim.ui.TuimViewModel

@Composable
fun ListsScreen(
    viewModel: TuimViewModel,
    tokenStore: TokenStore,
    onOpenList: (String) -> Unit,
    onLogout: () -> Unit
) {
    val lists by viewModel.lists.collectAsState(initial = emptyList())
    val message by viewModel.message.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    var showListEditor by remember { mutableStateOf(false) }
    var editingList by remember { mutableStateOf<ShoppingListEntity?>(null) }
    var listName by remember { mutableStateOf("") }
    var listDescription by remember { mutableStateOf("") }
    var listCurrency by remember { mutableStateOf("PLN") }
    var showAcceptInvite by remember { mutableStateOf(false) }
    var inviteCode by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<ShoppingListEntity?>(null) }
    var showArchived by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.sync()
    }

    DisposableEffect(tokenStore) {
        val socket = UserWebSocket(tokenStore) { viewModel.sync() }
        socket.connect()
        onDispose { socket.disconnect() }
    }

    Scaffold(
        floatingActionButton = {
            if (!showArchived) {
                FloatingActionButton(
                    onClick = {
                        editingList = null
                        listName = ""
                        listDescription = ""
                        listCurrency = "PLN"
                        showListEditor = true
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Utwórz listę")
                }
            }
        }
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Twoje zakupy", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        currentUser?.let {
                            "Cześć, ${it.displayName?.takeIf(String::isNotBlank) ?: it.username}"
                        } ?: "Wspólne listy, zawsze pod ręką",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onLogout) { Text("Wyloguj") }
            }
            Spacer(Modifier.height(20.dp))

            Text("Listy zakupów", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ListFilterChip(
                    label = "Aktywne",
                    selected = !showArchived,
                    onClick = { showArchived = false },
                    modifier = Modifier.weight(1f)
                )
                ListFilterChip(
                    label = "Archiwum",
                    selected = showArchived,
                    onClick = { showArchived = true },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = { showAcceptInvite = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Dołącz do listy kodem")
            }

            if (message.isNotBlank()) {
                Text(
                    message,
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.error
                )
            }

            val visibleLists = lists.filter { it.isArchived == showArchived }
            if (visibleLists.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = 48.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (showArchived) "Archiwum jest puste" else "Nie masz jeszcze list",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        if (showArchived) {
                            "Zarchiwizowane listy pojawią się tutaj."
                        } else {
                            "Utwórz listę przyciskiem + albo dołącz kodem."
                        },
                        modifier = Modifier.padding(top = 6.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(visibleLists, key = { it.id }) { list ->
                        ShoppingListCard(
                            list = list,
                            onOpen = { onOpenList(list.id) },
                            onEdit = {
                                editingList = list
                                listName = list.name
                                listDescription = list.description
                                listCurrency = list.currency
                                showListEditor = true
                            },
                            onArchive = {
                                viewModel.setListArchived(list.id, !list.isArchived)
                            },
                            onDelete = { pendingDelete = list }
                        )
                    }
                }
            }
        }
    }

    if (showListEditor) {
        AlertDialog(
            onDismissRequest = { showListEditor = false },
            title = { Text(if (editingList == null) "Nowa lista" else "Edytuj listę") },
            text = {
                Column {
                    OutlinedTextField(
                        value = listName,
                        onValueChange = { listName = it },
                        label = { Text("Nazwa") }
                    )
                    OutlinedTextField(
                        value = listDescription,
                        onValueChange = { listDescription = it },
                        label = { Text("Opis") }
                    )
                    if (editingList != null) {
                        OutlinedTextField(
                            value = listCurrency,
                            onValueChange = { listCurrency = it.uppercase() },
                            label = { Text("Waluta listy (np. PLN)") }
                        )
                    } else {
                        Text("Waluta domyślna: PLN")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val list = editingList
                    if (list == null) {
                        viewModel.createList(listName, listDescription, "PLN")
                    } else {
                        viewModel.updateList(list.id, listName, listDescription, listCurrency)
                    }
                    showListEditor = false
                }) {
                    Text(if (editingList == null) "Utwórz" else "Zapisz")
                }
            },
            dismissButton = {
                TextButton(onClick = { showListEditor = false }) { Text("Anuluj") }
            }
        )
    }

    if (showAcceptInvite) {
        AlertDialog(
            onDismissRequest = { showAcceptInvite = false },
            title = { Text("Dołącz do listy") },
            text = {
                OutlinedTextField(
                    value = inviteCode,
                    onValueChange = { inviteCode = it },
                    label = { Text("Kod zaproszenia") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.acceptInvite(inviteCode)
                    showAcceptInvite = false
                    inviteCode = ""
                }) { Text("Dołącz") }
            },
            dismissButton = {
                TextButton(onClick = { showAcceptInvite = false }) { Text("Anuluj") }
            }
        )
    }

    pendingDelete?.let { list ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Usunąć listę?") },
            text = { Text("Lista „${list.name}” i jej produkty zostaną usunięte.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteList(list.id)
                    pendingDelete = null
                }) { Text("Usuń") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Anuluj") }
            }
        )
    }
}

@Composable
private fun ListFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
    ) {
        Text(
            label,
            modifier = Modifier.padding(vertical = 10.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
private fun ShoppingListCard(
    list: ShoppingListEntity,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember(list.id) { mutableStateOf(false) }
    val progress = if (list.itemsCount == 0) {
        0f
    } else {
        (list.purchasedCount.toFloat() / list.itemsCount).coerceIn(0f, 1f)
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(list.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${list.currency} · ${if (list.role == "owner") "Właściciel" else "Współdzielona"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (list.role == "owner") {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Opcje listy")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Edytuj") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(if (list.isArchived) "Przywróć" else "Archiwizuj")
                            },
                            leadingIcon = {
                                Icon(
                                    if (list.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onArchive()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Usuń") },
                            leadingIcon = {
                                Icon(Icons.Default.Delete, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
            if (list.description.isNotBlank()) {
                Text(
                    list.description,
                    modifier = Modifier.padding(top = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(16.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(),
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "${list.purchasedCount} z ${list.itemsCount} produktów kupionych" +
                    if (list.isArchived) " · Zarchiwizowana" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
