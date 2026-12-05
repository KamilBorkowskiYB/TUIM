package com.g2jackob.tuim.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ArrowDownward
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.g2jackob.tuim.data.local.ShoppingItemEntity
import com.g2jackob.tuim.data.local.TokenStore
import com.g2jackob.tuim.data.network.ListWebSocket
import com.g2jackob.tuim.data.network.UserCategoryDto
import com.g2jackob.tuim.domain.NumberFormatting
import com.g2jackob.tuim.ui.TuimViewModel
import com.g2jackob.tuim.ui.FeatureViewModel
import kotlinx.coroutines.delay

private val itemUnits = listOf(
    "szt" to "szt.",
    "kg" to "kg",
    "g" to "g",
    "l" to "L",
    "ml" to "ml",
    "opak" to "opak."
)

private val categoryColors = listOf(
    "Czerwony" to "#E57373",
    "Pomarańczowy" to "#FFB74D",
    "Żółty" to "#FFF176",
    "Zielony" to "#81C784",
    "Turkusowy" to "#4DB6AC",
    "Niebieski" to "#64B5F6",
    "Fioletowy" to "#BA68C8",
    "Różowy" to "#F06292",
    "Szary" to "#90A4AE"
)

@Composable
fun DetailScreen(
    viewModel: TuimViewModel,
    featureViewModel: FeatureViewModel,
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
    val privateCategories by featureViewModel.categories.collectAsState()
    val suggestions by featureViewModel.suggestions.collectAsState()
    val featureMessage by featureViewModel.message.collectAsState()
    val featureBusy by featureViewModel.busy.collectAsState()
    val priceHistory by featureViewModel.priceHistory.collectAsState()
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
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var categoryEditorOpen by remember { mutableStateOf(false) }
    var categoryName by remember { mutableStateOf("") }
    var selectedCategoryColor by remember { mutableStateOf(categoryColors.first().second) }
    var editingCategoryId by remember { mutableStateOf<Int?>(null) }
    var showSuggestionMenu by remember { mutableStateOf(false) }
    var historyItem by remember { mutableStateOf<ShoppingItemEntity?>(null) }
    var targetCurrency by remember(listId) { mutableStateOf("PLN") }
    var itemSort by remember(listId) { mutableStateOf("manual") }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var showMembers by remember { mutableStateOf(false) }
    var memberIdentifier by remember { mutableStateOf("") }
    val context = LocalContext.current
    val barcodeScanner = remember(context) { GmsBarcodeScanning.getClient(context) }

    LaunchedEffect(listId, itemSort) {
        viewModel.syncList(listId, itemSort)
    }
    LaunchedEffect(listId) {
        featureViewModel.loadCategories()
    }

    LaunchedEffect(name, showProductEditor, editingItem) {
        if (showProductEditor && editingItem == null && name.trim().length >= 2) {
            delay(300)
            featureViewModel.searchSuggestions(name)
        } else {
            featureViewModel.searchSuggestions("")
        }
    }

    LaunchedEffect(list?.currency) {
        list?.currency?.let { targetCurrency = it }
    }

    LaunchedEffect(listId, list?.currency, items, targetCurrency) {
        if (list != null && targetCurrency.matches(Regex("[A-Za-z]{3}"))) {
            viewModel.loadListTotal(listId, targetCurrency)
        }
    }

    DisposableEffect(listId, itemSort) {
        val socket = ListWebSocket(tokenStore) { viewModel.syncList(listId, itemSort) }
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
                        showSuggestionMenu = false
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

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sortowanie", style = MaterialTheme.typography.labelLarge)
                Box {
                    TextButton(onClick = { sortMenuExpanded = true }) {
                        Text(
                            when (itemSort) {
                                "alphabetical" -> "Alfabetycznie"
                                "category" -> "Według kategorii"
                                else -> "Ręcznie"
                            }
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        listOf(
                            "manual" to "Ręcznie",
                            "alphabetical" to "Alfabetycznie",
                            "category" to "Według kategorii"
                        ).forEach { (value, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    itemSort = value
                                    sortMenuExpanded = false
                                }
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
                        categoryColor = categoryColorFor(item.category, privateCategories),
                        archived = isArchived,
                        onShowPriceHistory = {
                            historyItem = item
                            featureViewModel.loadPriceHistory(item.name)
                        },
                        onPurchasedChange = {
                            viewModel.setPurchased(listId, item.id, it)
                        },
                        onReservation = {
                            viewModel.setReserved(listId, item.id, item.reservedBy == null)
                        },
                        onMoveUp = {
                            moveItem(items.map { it.id }, item.id, -1)?.let {
                                viewModel.reorderItems(listId, it)
                            }
                        },
                        onMoveDown = {
                            moveItem(items.map { it.id }, item.id, 1)?.let {
                                viewModel.reorderItems(listId, it)
                            }
                        },
                        showReorder = itemSort == "manual" && !isArchived,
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
                            showSuggestionMenu = false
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
                            categoryColor = categoryColorFor(item.category, privateCategories),
                            archived = isArchived,
                            onShowPriceHistory = {
                                historyItem = item
                                featureViewModel.loadPriceHistory(item.name)
                            },
                            onPurchasedChange = {
                                viewModel.setPurchased(listId, item.id, it)
                            },
                            onReservation = {
                                viewModel.setReserved(listId, item.id, item.reservedBy == null)
                            },
                            onMoveUp = {
                                moveItem(items.map { it.id }, item.id, -1)?.let {
                                    viewModel.reorderItems(listId, it)
                                }
                            },
                            onMoveDown = {
                                moveItem(items.map { it.id }, item.id, 1)?.let {
                                    viewModel.reorderItems(listId, it)
                                }
                            },
                            showReorder = itemSort == "manual" && !isArchived,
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
                                showSuggestionMenu = false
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
                Column(
                    modifier = Modifier
                        .heightIn(max = 480.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (featureMessage.isNotBlank()) {
                        Text(featureMessage, color = MaterialTheme.colorScheme.error)
                    }
                    Box {
                        OutlinedTextField(
                            value = name,
                            onValueChange = {
                                name = it
                                showSuggestionMenu = true
                            },
                            label = { Text("Nazwa produktu") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        DropdownMenu(
                            expanded = showSuggestionMenu && suggestions.isNotEmpty(),
                            onDismissRequest = { showSuggestionMenu = false },
                            modifier = Modifier.heightIn(max = 280.dp)
                        ) {
                            suggestions.forEach { suggestion ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(suggestion.name)
                                            Text(
                                                "${suggestion.purchaseCount} zakupów" +
                                                    (suggestion.lastPrice?.let {
                                                        " · ostatnio $it ${suggestion.currency.orEmpty()}"
                                                    } ?: ""),
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    },
                                    onClick = {
                                        name = suggestion.name
                                        unit = itemUnits.firstOrNull {
                                            it.first == suggestion.unit ||
                                                it.second == suggestion.unit
                                        }?.first ?: "szt"
                                        category = suggestion.category
                                        estimatedPrice = suggestion.lastPrice.orEmpty()
                                        showSuggestionMenu = false
                                        featureViewModel.searchSuggestions("")
                                    }
                                )
                            }
                        }
                    }
                    if (editingItem == null) {
                        Text(
                            "Podpowiedzi pochodzą z Twojej historii zakupów.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            enabled = !featureBusy,
                            onClick = {
                                val amount = quantity.replace(',', '.').toDoubleOrNull()
                                if (amount == null || amount <= 0) {
                                    featureViewModel.message.value =
                                        "Ilość musi być większa od zera"
                                } else {
                                    barcodeScanner.startScan()
                                        .addOnSuccessListener { result ->
                                            val barcode = result.rawValue
                                            if (barcode.isNullOrBlank()) {
                                                featureViewModel.message.value =
                                                    "Nie udało się odczytać kodu"
                                            } else {
                                                featureViewModel.addBarcodeProduct(
                                                    barcode,
                                                    listId,
                                                    amount
                                                ) {
                                                    viewModel.syncList(listId)
                                                    showProductEditor = false
                                                }
                                            }
                                        }
                                        .addOnFailureListener { error ->
                                            featureViewModel.message.value =
                                                error.localizedMessage
                                                    ?: "Nie udało się uruchomić skanera"
                                        }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Skanuj kod kreskowy i dodaj produkt")
                        }
                    }
                    OutlinedTextField(
                        value = quantity,
                        onValueChange = { quantity = it },
                        label = { Text("Ilość") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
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
                        label = { Text("Kategoria") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box {
                            OutlinedButton(
                                enabled = privateCategories.isNotEmpty(),
                                onClick = { categoryMenuExpanded = true }
                            ) {
                                Text("Zapisane kategorie")
                            }
                            DropdownMenu(
                                expanded = categoryMenuExpanded,
                                onDismissRequest = { categoryMenuExpanded = false }
                            ) {
                                privateCategories.forEach { savedCategory ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                CategorySwatch(savedCategory.color)
                                                Text(
                                                    savedCategory.name,
                                                    modifier = Modifier.padding(start = 8.dp)
                                                )
                                            }
                                        },
                                        onClick = {
                                            category = savedCategory.name
                                            categoryMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        TextButton(onClick = {
                            categoryEditorOpen = true
                            categoryName = ""
                            editingCategoryId = null
                        }) {
                            Text("Dodaj kategorię")
                        }
                    }
                    OutlinedTextField(
                        value = estimatedPrice,
                        onValueChange = { estimatedPrice = it },
                        label = {
                            Text(
                                "Cena za 1 ${displayUnit(unit)} w ${list?.currency ?: "PLN"} " +
                                    "(opcjonalnie)"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Notatka") },
                        modifier = Modifier.fillMaxWidth()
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

    if (categoryEditorOpen) {
        AlertDialog(
            onDismissRequest = { categoryEditorOpen = false },
            title = {
                Text(if (editingCategoryId == null) "Nowa kategoria" else "Edytuj kategorię")
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = categoryName,
                        onValueChange = { categoryName = it },
                        label = { Text("Nazwa kategorii") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Kolor")
                    categoryColors.chunked(3).forEach { rowColors ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            rowColors.forEach { (label, colorCode) ->
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { selectedCategoryColor = colorCode },
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        if (selectedCategoryColor == colorCode) 2.dp else 1.dp,
                                        if (selectedCategoryColor == colorCode) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        }
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        CategorySwatch(colorCode, size = 20.dp)
                                        Text(
                                            label,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowColors.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    if (featureMessage.isNotBlank()) {
                        Text(featureMessage, color = MaterialTheme.colorScheme.error)
                    }
                    privateCategories.forEach { savedCategory ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CategorySwatch(savedCategory.color)
                            Text(
                                savedCategory.name,
                                modifier = Modifier.weight(1f).padding(start = 8.dp)
                            )
                            TextButton(onClick = {
                                editingCategoryId = savedCategory.id
                                categoryName = savedCategory.name
                                selectedCategoryColor = savedCategory.color
                                    .takeIf { color -> categoryColors.any { it.second == color } }
                                    ?: categoryColors.first().second
                            }) { Text("Edytuj") }
                            TextButton(onClick = {
                                featureViewModel.deleteCategory(savedCategory.id)
                                if (category == savedCategory.name) category = ""
                            }) { Text("Usuń") }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = categoryName.isNotBlank(),
                    onClick = {
                        featureViewModel.saveCategory(
                            editingCategoryId,
                            categoryName,
                            selectedCategoryColor
                        )
                        category = categoryName.trim()
                        categoryName = ""
                        selectedCategoryColor = categoryColors.first().second
                        editingCategoryId = null
                        categoryEditorOpen = false
                    }
                ) {
                    Text(if (editingCategoryId == null) "Dodaj" else "Zapisz")
                }
            },
            dismissButton = {
                TextButton(onClick = { categoryEditorOpen = false }) { Text("Gotowe") }
            }
        )
    }

    historyItem?.let { selectedItem ->
        AlertDialog(
            onDismissRequest = { historyItem = null },
            title = { Text("Historia cen: ${selectedItem.name}") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val result = priceHistory
                    if (result == null) {
                        Text(
                            featureMessage.ifBlank { "Pobieranie historii cen…" },
                            color = if (featureMessage.isBlank()) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    } else if (result.results.isEmpty()) {
                        Text(
                            "Historia pojawi się po oznaczeniu produktu jako kupionego z podaną ceną."
                        )
                    } else {
                        result.spendingByCurrency.forEach { stats ->
                            Text(
                                "Wydano ${stats.totalSpent} ${stats.currency} · " +
                                    "${stats.purchaseCount} zakupów"
                            )
                        }
                        result.results.forEach { record ->
                            Card {
                                Column(Modifier.padding(12.dp)) {
                                    Text(
                                        "${record.totalPrice} ${record.currency}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        "${record.quantity} ${displayUnit(record.unit)} · " +
                                            "${record.purchasedAt}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { historyItem = null }) { Text("Zamknij") }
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
private fun CategorySwatch(colorCode: String, size: androidx.compose.ui.unit.Dp = 18.dp) {
    val swatch = remember(colorCode) {
        runCatching { Color(android.graphics.Color.parseColor(colorCode)) }
            .getOrDefault(Color.Gray)
    }
    Surface(
        color = swatch,
        shape = CircleShape,
        modifier = Modifier.size(size),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {}
}

private fun categoryColorFor(
    categoryName: String,
    categories: List<UserCategoryDto>
): String? {
    val normalizedName = categoryName.trim()
    if (normalizedName.isEmpty()) return null
    return categories.firstOrNull {
        it.name.equals(normalizedName, ignoreCase = true)
    }?.color?.takeIf(String::isNotBlank)
        ?: categoryColors[
            normalizedName.lowercase(java.util.Locale.ROOT).hashCode().ushr(1) %
                categoryColors.size
        ].second
}

@Composable
private fun ShoppingItemCard(
    item: ShoppingItemEntity,
    currency: String,
    categoryColor: String?,
    archived: Boolean,
    onShowPriceHistory: () -> Unit,
    onPurchasedChange: (Boolean) -> Unit,
    onReservation: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    showReorder: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember(item.id) { mutableStateOf(false) }
    val baseContainerColor = if (item.purchased) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val categoryTint = remember(categoryColor) {
        categoryColor?.let { color ->
            runCatching { Color(android.graphics.Color.parseColor(color)) }.getOrNull()
        }
    }
    val cardContainerColor = if (!item.purchased && categoryTint != null) {
        lerp(baseContainerColor, categoryTint, 0.3f)
    } else {
        baseContainerColor
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = cardContainerColor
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
            item.imageUrl?.takeIf(String::isNotBlank)?.let { imageUrl ->
                AsyncImage(
                    model = imageUrl,
                    contentDescription = "Zdjęcie produktu ${item.name}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
                )
            }
            if (showReorder) {
                Column {
                    IconButton(onClick = onMoveUp) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "Przenieś wyżej")
                    }
                    IconButton(onClick = onMoveDown) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = "Przenieś niżej")
                    }
                }
            }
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
                Text(
                    "${NumberFormatting.quantity(item.quantity)} ${displayUnit(item.unit)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (item.category.isNotBlank()) {
                    val fallbackCategoryTint = MaterialTheme.colorScheme.secondaryContainer
                    Surface(
                        color = (categoryTint ?: fallbackCategoryTint).copy(alpha = 0.18f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(top = 3.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (categoryColor != null) {
                                CategorySwatch(categoryColor, size = 10.dp)
                            }
                            Text(
                                item.category,
                                modifier = Modifier.padding(start = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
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
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Opcje produktu")
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Historia cen") },
                        onClick = {
                            menuExpanded = false
                            onShowPriceHistory()
                        }
                    )
                    if (!archived) {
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

private fun moveItem(itemIds: List<String>, itemId: String, delta: Int): List<String>? {
    val oldIndex = itemIds.indexOf(itemId)
    val newIndex = oldIndex + delta
    if (oldIndex < 0 || newIndex !in itemIds.indices) return null
    return itemIds.toMutableList().apply {
        add(newIndex, removeAt(oldIndex))
    }
}
