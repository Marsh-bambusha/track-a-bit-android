package dev.track

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.track.data.RecipeDraft
import dev.track.data.parseRecipeDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun RecipeImportScreen(close: () -> Unit, review: (RecipeDraft) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true
            error = ""
            scope.launch {
                try {
                    text = readRecipeDocument(context, uri)
                    if (text.isBlank()) error = "No text found. Paste the recipe or try a clearer file."
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IllegalArgumentException) {
                    error = e.message ?: "File could not be read."
                } catch (_: Exception) {
                    error = "File could not be read. Try a clear image, an unlocked PDF, or paste the text."
                } finally {
                    busy = false
                }
            }
        }
    }
    Title("Import recipe")
    Text("Paste a recipe or upload a text file, PDF, or photo. Review any recognized text before matching ingredients.")
    OutlinedButton({ choose.launch(arrayOf("text/plain", "application/pdf", "image/*")) }, enabled = !busy) {
        Text("Choose recipe file")
    }
    if (busy) CircularProgressIndicator()
    if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
    OutlinedTextField(text, { text = it.take(32000) }, label = { Text("Recipe text") },
        modifier = Modifier.fillMaxWidth(), minLines = 4, maxLines = 10)
    Button({
        val draft = parseRecipeDraft(text)
        if (draft.ingredients.isEmpty()) error = "No ingredient lines found. Check the recipe text."
        else review(draft)
    }, enabled = text.isNotBlank() && !busy) { Text("Review ingredients") }
    TextButton(close) { Text("Cancel import") }
}
