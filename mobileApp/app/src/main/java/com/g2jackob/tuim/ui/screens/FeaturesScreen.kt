package com.g2jackob.tuim.ui.screens

import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import coil.compose.AsyncImage
import com.g2jackob.tuim.data.local.ShoppingListEntity
import com.g2jackob.tuim.data.network.RecipeDto
import com.g2jackob.tuim.data.network.RecipeIngredientRequest
import com.g2jackob.tuim.data.network.RecipeRequest
import com.g2jackob.tuim.ui.FeatureViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun FeaturesScreen(
    viewModel: FeatureViewModel,
    lists: List<ShoppingListEntity>,
    onBack: () -> Unit
) {
    val recipes by viewModel.recipes.collectAsState()
    val draft by viewModel.draft.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val message by viewModel.message.collectAsState()
    val activeLists = remember(lists) { lists.filterNot { it.isArchived } }
    var showFavoritesOnly by remember { mutableStateOf(false) }
    val visibleRecipes = remember(recipes, showFavoritesOnly) {
        if (showFavoritesOnly) recipes.filter { it.isFavorite } else recipes
    }

    var showManualRecipe by remember { mutableStateOf(false) }
    var showAiDraft by remember { mutableStateOf(false) }
    var addRecipeToList by remember { mutableStateOf<RecipeDto?>(null) }
    var recipePrompt by remember { mutableStateOf("") }
    var servings by remember { mutableStateOf("2") }
    var restrictions by remember { mutableStateOf("") }
    var draftImageData by remember { mutableStateOf<String?>(null) }
    var draftImageMimeType by remember { mutableStateOf<String?>(null) }
    var draftImageName by remember { mutableStateOf("") }
    var draftImageError by remember { mutableStateOf("") }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val (data, mime) = withContext(Dispatchers.IO) {
                        val contentType = context.contentResolver.getType(uri)
                            ?.takeIf { it in setOf("image/jpeg", "image/png", "image/webp") }
                            ?: error("Wybierz obraz JPEG, PNG lub WebP")
                        val fileSize = context.contentResolver.openAssetFileDescriptor(uri, "r")
                            ?.use { it.length }
                        require(fileSize == null || fileSize <= 0 || fileSize <= 5_000_000) {
                            "Obraz musi mieć maksymalnie 5 MB"
                        }
                        val bytes = context.contentResolver.openInputStream(uri)
                            ?.use { it.readBytes() }
                            ?: error("Nie udało się odczytać obrazu")
                        require(bytes.isNotEmpty() && bytes.size <= 5_000_000) {
                            "Obraz musi mieć maksymalnie 5 MB"
                        }
                        Base64.encodeToString(bytes, Base64.NO_WRAP) to contentType
                    }
                    draftImageData = data
                    draftImageMimeType = mime
                    draftImageName = uri.lastPathSegment.orEmpty()
                    draftImageError = ""
                } catch (error: Exception) {
                    draftImageError = error.message ?: "Nie udało się odczytać obrazu"
                }
            }
        }
    }

    LaunchedEffect(Unit) { viewModel.load() }

    androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Wstecz")
                }
                Text(
                    "Przepisy",
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            Text(
                "Zapisz przepisy i dodaj ich składniki do listy zakupów.",
                modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (message.isNotBlank()) {
                Text(message, color = MaterialTheme.colorScheme.error)
            }
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.padding(vertical = 8.dp))
            }
        }
        item {
            FeatureCard(title = "Twoje przepisy") {
                Text("Dodaj przepis samodzielnie albo poproś Gemini o szkic.")
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OutlinedButton(onClick = { showManualRecipe = true }) {
                        Text("Dodaj przepis")
                    }
                    OutlinedButton(onClick = { showAiDraft = true }) {
                        Text("Szkic z Gemini")
                    }
                    OutlinedButton(onClick = { showFavoritesOnly = !showFavoritesOnly }) {
                        Text(if (showFavoritesOnly) "Wszystkie przepisy" else "Pokaż ulubione")
                    }
                }
                if (visibleRecipes.isEmpty()) {
                    Text(
                        if (showFavoritesOnly) {
                            "Nie masz jeszcze ulubionych przepisów."
                        } else {
                            "Nie masz jeszcze zapisanych przepisów."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        items(visibleRecipes.size, key = { visibleRecipes[it].id }) { index ->
            val recipe = visibleRecipes[index]
            RecipeRow(
                recipe = recipe,
                onFavorite = { viewModel.toggleFavorite(recipe.id) },
                onAdd = { addRecipeToList = recipe },
                onDelete = { viewModel.deleteRecipe(recipe.id) }
            )
        }
        item { Spacer(Modifier.height(20.dp)) }
    }

    if (showManualRecipe) {
        ManualRecipeDialog(
            onDismiss = { showManualRecipe = false },
            onSave = { recipe ->
                viewModel.createRecipe(recipe)
                showManualRecipe = false
            }
        )
    }

    if (showAiDraft) {
        AlertDialog(
            onDismissRequest = { showAiDraft = false },
            title = { Text("Szkic przepisu z Gemini") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 480.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (message.isNotBlank()) {
                        Text(message, color = MaterialTheme.colorScheme.error)
                    }
                    OutlinedTextField(
                        value = recipePrompt,
                        onValueChange = { recipePrompt = it },
                        label = { Text("Na co masz ochotę?") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = servings,
                        onValueChange = { servings = it },
                        label = { Text("Liczba porcji") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = restrictions,
                        onValueChange = { restrictions = it },
                        label = { Text("Dieta lub ograniczenia (opcjonalnie)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = { imagePicker.launch("image/*") }) {
                        Text(if (draftImageData == null) "Dodaj zdjęcie" else "Zmień zdjęcie")
                    }
                    if (draftImageData != null) {
                        Text("Wybrano: $draftImageName")
                        TextButton(onClick = {
                            draftImageData = null
                            draftImageMimeType = null
                            draftImageName = ""
                        }) { Text("Usuń zdjęcie") }
                    }
                    if (draftImageError.isNotBlank()) {
                        Text(draftImageError, color = MaterialTheme.colorScheme.error)
                    }
                    draft?.let { recipe ->
                        Card {
                            Column(Modifier.padding(12.dp)) {
                                Text(recipe.title, style = MaterialTheme.typography.titleMedium)
                                Text(recipe.description)
                                Text("Składniki")
                                recipe.ingredients.forEach {
                                    Text("• ${it.name} ${it.quantity.orEmpty()} ${it.unit}")
                                }
                                Text("Przygotowanie")
                                recipe.instructions.forEachIndexed { index, instruction ->
                                    Text("${index + 1}. $instruction")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (draft != null) {
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                viewModel.saveDraft()
                                showAiDraft = false
                            }
                        ) { Text("Zapisz przepis") }
                    }
                    TextButton(
                        enabled = !busy,
                        onClick = {
                            viewModel.generateDraft(
                                recipePrompt,
                                servings,
                                restrictions,
                                draftImageData,
                                draftImageMimeType
                            )
                        }
                    ) { Text("Generuj") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showAiDraft = false }) { Text("Zamknij") }
            }
        )
    }

    addRecipeToList?.let { recipe ->
        SelectListDialog(
            lists = activeLists,
            title = "Składniki: ${recipe.title}",
            onDismiss = { addRecipeToList = null },
            onSelect = { listId ->
                viewModel.addRecipeToList(recipe.id, listId)
                addRecipeToList = null
            }
        )
    }

}

@Composable
private fun ManualRecipeDialog(
    onDismiss: () -> Unit,
    onSave: (RecipeRequest) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var servings by remember { mutableStateOf("2") }
    var ingredientsText by remember { mutableStateOf("") }
    var instructionsText by remember { mutableStateOf("") }
    var validationMessage by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nowy przepis") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Nazwa przepisu") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Opis (opcjonalnie)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = servings,
                    onValueChange = { servings = it },
                    label = { Text("Liczba porcji") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = ingredientsText,
                    onValueChange = { ingredientsText = it },
                    label = { Text("Składniki — po jednym w wierszu") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = instructionsText,
                    onValueChange = { instructionsText = it },
                    label = { Text("Przygotowanie — krok po kroku") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                if (validationMessage.isNotBlank()) {
                    Text(validationMessage, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val ingredients = ingredientsText.lines()
                    .map(String::trim)
                    .filter(String::isNotBlank)
                    .map { RecipeIngredientRequest(name = it) }
                val instructions = instructionsText.lines()
                    .map(String::trim)
                    .filter(String::isNotBlank)
                val servingsCount = servings.toIntOrNull()
                validationMessage = when {
                    title.isBlank() -> "Podaj nazwę przepisu."
                    servingsCount == null || servingsCount < 1 -> "Liczba porcji musi być dodatnia."
                    ingredients.isEmpty() -> "Dodaj co najmniej jeden składnik."
                    instructions.isEmpty() -> "Dodaj co najmniej jeden krok przygotowania."
                    else -> ""
                }
                if (validationMessage.isBlank()) {
                    onSave(
                        RecipeRequest(
                            title = title.trim(),
                            description = description.trim(),
                            servings = servingsCount!!,
                            ingredients = ingredients,
                            instructions = instructions
                        )
                    )
                }
            }) { Text("Zapisz") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Anuluj") }
        }
    )
}

@Composable
private fun FeatureCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun RecipeRow(
    recipe: RecipeDto,
    onFavorite: () -> Unit,
    onAdd: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (recipe.imageUrl.isNotBlank()) {
                    AsyncImage(
                        model = recipe.imageUrl,
                        contentDescription = "Zdjęcie przepisu ${recipe.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(52.dp)
                    )
                }
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(recipe.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${recipe.ingredients.size} składników · ${recipe.servings} porcji" +
                            (recipe.prepTimeMinutes?.let { " · $it min" } ?: ""),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (recipe.description.isNotBlank()) {
                Text(recipe.description, modifier = Modifier.padding(top = 6.dp))
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TextButton(onClick = onFavorite) {
                    Text(if (recipe.isFavorite) "Usuń z ulubionych" else "Ulubione")
                }
                TextButton(onClick = onAdd) { Text("Składniki do listy") }
                TextButton(onClick = onDelete) { Text("Usuń") }
            }
        }
    }
}

@Composable
private fun SelectListDialog(
    lists: List<ShoppingListEntity>,
    title: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (lists.isEmpty()) {
                    Text("Najpierw utwórz aktywną listę zakupów.")
                } else {
                    lists.forEach { list ->
                        TextButton(
                            onClick = { onSelect(list.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(list.name) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Zamknij") }
        }
    )
}
