package com.g2jackob.tuim.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.g2jackob.tuim.data.local.ShoppingItemEntity
import com.g2jackob.tuim.data.local.TokenStore
import com.g2jackob.tuim.data.network.ListWebSocket
import com.g2jackob.tuim.domain.NumberFormatting
import com.g2jackob.tuim.ui.TuimViewModel

private val itemUnits = listOf(
    "szt" to "szt.",
    "kg" to "kg",
    "g" to "g",
    "l" to "L",
    "ml" to "ml",
    "opak" to "opak."
)

@Composable
fun DetailScreen(
    viewModel: TuimViewModel,
    listId: String,
    tokenStore: TokenStore,
    onBack: () -> Unit
) {
    val items by viewModel.items(listId).collectAsState(initial = emptyList())
    val lists by viewModel.lists.collectAsState(initial = emptyList())
    val message by viewModel.message.collectAsState()
    val listTotal by viewModel.listTotal.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val members by viewModel.members.collectAsState()
    val inviteCode by viewModel.inviteCode.collectAsState()
    val list = lists.firstOrNull { it.id == listId }
    val isArchived = list?.isArchived == true
    val isOwner = list?.role == "owner"

    var showProductEditor by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<ShoppingItemEntity?>(null) }
    var name by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("1") }
    var unit by remember { mutableStateOf("szt") }
    var category by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var estimatedPrice by remember { mutableStateOf("") }
    var unitMenuExpanded by remember { mutableStateOf(false) }
    var targetCurrency by remember(listId) { mutableStateOf("PLN") }
    var showMembers by remember { mutableStateOf(false) }
    var memberIdentifier by remember { mutableStateOf("") }

    LaunchedEffect(listId) {
        viewModel.syncList(listId)
    }

    LaunchedEffect(list?.currency) {
        list?.currency?.let { targetCurrency = it }
    }

    LaunchedEffect(listId, list?.currency, items, targetCurrency) {
        if (list != null && targetCurrency.matches(Regex("[A-Za-z]{3}"))) {
            viewModel.loadListTotal(listId, targetCurrency)
        }
    }

    DisposableEffect(listId) {
        val socket = ListWebSocket(tokenStore) { viewModel.syncList(listId) }
        socket.connect(listId)
        onDispose { socket.disconnect() }
    }

    Scaffold(
        floatingActionButton = {
            if (!isArchived) {
                FloatingActionButton(
                    onClick = {
                        editingItem = null
                        name = ""
                        quantity = "1"
                        unit = "szt"
                        category = ""
                        note = ""
                        estimatedPrice = ""
                        showProductEditor = true
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Dodaj produkt")
                }
            }
        }
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Wstecz")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(list?.name ?: "Lista zakupów", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${items.count { it.purchased }} z ${items.size} kupionych",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = {
                    viewModel.loadMembers(listId)
                    showMembers = true
                }) {
                    Text("Osoby")
                }
            }

            if (isArchived) {
                Text(
                    "Lista zarchiwizowana — tylko do odczytu",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (message.isNotBlank()) {
                Text(
                    message,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.error
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "SZACOWANA SUMA",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            val total = listTotal
                            val converted = total?.converted
                                ?.takeIf { it.currency != total.currency }
                            Text(
                                if (total == null) "—" else {
                                    "${converted?.total ?: total.total} " +
                                        (converted?.currency ?: total.currency)
                                },
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        OutlinedTextField(
                            value = targetCurrency,
                            onValueChange = { targetCurrency = it.uppercase() },
                            label = { Text("Waluta") },
                            singleLine = true,
                            modifier = Modifier.width(112.dp)
                        )
                    }
                    Text(
                        "Ceny produktów w ${list?.currency ?: "PLN"}",
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    listTotal?.let { total ->
                        total.converted?.takeIf { it.currency != total.currency }?.let { converted ->
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 10.dp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f)
                        )
                        Text(
                            "Kurs: 1 ${total.currency} = ${converted.rate} ${converted.currency}" +
                                (converted.rateDate?.let { " · $it" } ?: "") +
                                if (converted.stale) " · dane z cache" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val toBuy = items.filterNot { it.purchased }
                val purchased = items.filter { it.purchased }
                item {
                    ProductSectionTitle("DO KUPIENIA", toBuy.size)
                }
                if (toBuy.isEmpty()) {
                    item {
                        Text(
                            "Wszystko kupione — świetna robota!",
                            modifier = Modifier.padding(vertical = 12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(toBuy, key = { it.id }) { item ->
                    ShoppingItemCard(
                        item = item,
                        currency = list?.currency ?: "PLN",
                        archived = isArchived,
                        onPurchasedChange = {
                            viewModel.setPurchased(listId, item.id, it)
                        },
                        onReservation = {
                            viewModel.setReserved(listId, item.id, item.reservedBy == null)
                        },
                        onEdit = {
                            editingItem = item
                            name = item.name
                            quantity = item.quantity.toString()
                            unit = itemUnits.firstOrNull {
                                it.first == item.unit || it.second == item.unit
                            }?.first ?: "szt"
                            category = item.category
                            note = item.note
                            estimatedPrice = item.estimatedPrice?.toString().orEmpty()
                            showProductEditor = true
                        },
                        onDelete = { viewModel.deleteItem(listId, item.id) }
                    )
                }
                if (purchased.isNotEmpty()) {
                    item {
                        Spacer(Modifier.padding(top = 12.dp))
                        ProductSectionTitle("KUPIONE", purchased.size)
                    }
                    items(purchased, key = { it.id }) { item ->
                        ShoppingItemCard(
                            item = item,
                            currency = list?.currency ?: "PLN",
                            archived = isArchived,
                            onPurchasedChange = {
                                viewModel.setPurchased(listId, item.id, it)
                            },
                            onReservation = {
                                viewModel.setReserved(listId, item.id, item.reservedBy == null)
                            },
                            onEdit = {
                                editingItem = item
                                name = item.name
                                quantity = item.quantity.toString()
                                unit = itemUnits.firstOrNull {
                                    it.first == item.unit || it.second == item.unit
                                }?.first ?: "szt"
                                category = item.category
                                note = item.note
                                estimatedPrice = item.estimatedPrice?.toString().orEmpty()
                                showProductEditor = true
                            },
                            onDelete = { viewModel.deleteItem(listId, item.id) }
                        )
                    }
                }
            }
        }
    }

    if (showProductEditor) {
        AlertDialog(
            onDismissRequest = { showProductEditor = false },
            title = { Text(if (editingItem == null) "Nowy produkt" else "Edytuj produkt") },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nazwa") }
                    )
                    OutlinedTextField(
                        value = quantity,
                        onValueChange = { quantity = it },
                        label = { Text("Ilość") }
                    )
                    UnitSelector(
                        value = unit,
                        expanded = unitMenuExpanded,
                        onExpandedChange = { unitMenuExpanded = it },
                        onSelect = { unit = it }
                    )
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Kategoria") }
                    )
                    OutlinedTextField(
                        value = estimatedPrice,
                        onValueChange = { estimatedPrice = it },
                        label = {
                            Text(
                                "Cena za 1 ${displayUnit(unit)} w ${list?.currency ?: "PLN"} " +
                                    "(opcjonalnie)"
                            )
                        }
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Notatka") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val item = editingItem
                    if (item == null) {
                        viewModel.createItem(
                            listId,
                            name,
                            quantity,
                            unit,
                            category,
                            note,
                            estimatedPrice
                        )
                    } else {
                        viewModel.updateItem(
                            listId,
                            item.id,
                            name,
                            quantity,
                            unit,
                            category,
                            note,
                            estimatedPrice
                        )
                    }
                    showProductEditor = false
                }) {
                    Text(if (editingItem == null) "Dodaj" else "Zapisz")
                }
            },
            dismissButton = {
                TextButton(onClick = { showProductEditor = false }) { Text("Anuluj") }
            }
        )
    }

    if (showMembers) {
        AlertDialog(
            onDismissRequest = { showMembers = false },
            title = { Text("Członkowie listy") },
            text = {
                Column(modifier = Modifier.heightIn(max = 360.dp)) {
                    LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                        items(members, key = { it.user.id.orEmpty() }) { member ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${member.user.label()} · " +
                                        if (member.role == "owner") "Właściciel" else "Członek",
                                    modifier = Modifier.weight(1f)
                                )
                                if (isOwner && member.role != "owner") {
                                    IconButton(onClick = {
                                        member.user.id?.let {
                                            viewModel.removeMember(listId, it)
                                        }
                                    }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Usuń członka"
                                        )
                                    }
                                } else if (
                                    !isOwner &&
                                    member.role == "member" &&
                                    member.user.id == currentUser?.id
                                ) {
                                    TextButton(onClick = {
                                        member.user.id?.let {
                                            viewModel.removeMember(listId, it)
                                        }
                                        showMembers = false
                                        onBack()
                                    }) {
                                        Text("Opuść")
                                    }
                                }
                            }
                        }
                    }
                    if (isOwner) {
                        OutlinedTextField(
                            value = memberIdentifier,
                            onValueChange = { memberIdentifier = it },
                            label = { Text("E-mail lub nazwa użytkownika") }
                        )
                        TextButton(onClick = {
                            viewModel.addMember(listId, memberIdentifier)
                            memberIdentifier = ""
                        }) { Text("Dodaj członka") }
                        TextButton(onClick = { viewModel.createInvite(listId) }) {
                            Text("Utwórz kod zaproszenia")
                        }
                        inviteCode?.let { Text("Kod zaproszenia: $it") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMembers = false }) { Text("Gotowe") }
            }
        )
    }
}

@Composable
private fun UnitSelector(
    value: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (String) -> Unit
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { onExpandedChange(true) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Jednostka: ${itemUnits.first { it.first == value }.second}")
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) }
        ) {
            itemUnits.forEach { (unit, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        onSelect(unit)
                        onExpandedChange(false)
                    }
                )
            }
        }

    }
}

@Composable
private fun ProductSectionTitle(title: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(
            "  $count",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ShoppingItemCard(
    item: ShoppingItemEntity,
    currency: String,
    archived: Boolean,
    onPurchasedChange: (Boolean) -> Unit,
    onReservation: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember(item.id) { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (item.purchased) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = item.purchased,
                enabled = !archived,
                onCheckedChange = onPurchasedChange
            )
            Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                Text(
                    item.name,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (item.purchased) TextDecoration.LineThrough else null,
                    color = if (item.purchased) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                val categoryAndAmount = buildList {
                    add("${NumberFormatting.quantity(item.quantity)} ${displayUnit(item.unit)}")
                    if (item.category.isNotBlank()) add(item.category)
                }.joinToString(" · ")
                Text(
                    categoryAndAmount,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                item.estimatedPrice?.let {
                    Text(
                        "${NumberFormatting.price(it)} $currency / ${displayUnit(item.unit)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                item.reservedBy?.let {
                    Text(
                        "Rezerwuje: $it",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                if (item.note.isNotBlank()) {
                    Text(
                        item.note,
                        modifier = Modifier.padding(top = 5.dp),
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (!archived) {
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Opcje produktu")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (item.reservedBy == null) "Rezerwuj" else "Zwolnij rezerwację") },
                            onClick = {
                                menuExpanded = false
                                onReservation()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Edytuj") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Usuń") },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun displayUnit(value: String): String =
    itemUnits.firstOrNull { it.first == value || it.second == value }?.second ?: value
