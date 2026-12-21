package app.mise.ui.edit

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.mise.data.RecipeDraft
import app.mise.data.RecipeJson
import app.mise.ui.theme.Card
import app.mise.ui.theme.InkMuted

/**
 * The recipe being edited as [RecipeJson] text. The text is checked as it's typed; Apply shows
 * what will change and then fills the editor's draft, so Save or Discard still decide.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JsonEditDialog(draft: RecipeDraft, onApply: (RecipeDraft) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var text by rememberSaveable { mutableStateOf(RecipeJson.encode(draft)) }
    val result = remember(text, draft) { RecipeJson.decode(text, draft) }
    val changes = remember(result, draft) { (result as? RecipeJson.Result.Ok)?.let { RecipeJson.changes(draft, it.draft) }.orEmpty() }
    var confirming by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Scaffold(
            modifier = Modifier.imePadding(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text("Edit as JSON") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, contentDescription = "Close") }
                    },
                    actions = {
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(RecipeJson.aiPrompt(draft)))
                            Toast.makeText(context, "Copied with instructions for an AI. Paste its answer here.", Toast.LENGTH_LONG).show()
                        }) { Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy for AI") }
                        IconButton(onClick = {
                            val pasted = clipboard.getText()?.text
                            if (pasted.isNullOrBlank()) {
                                Toast.makeText(context, "The clipboard is empty.", Toast.LENGTH_SHORT).show()
                            } else {
                                text = pasted
                            }
                        }) { Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste from clipboard") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
            },
            bottomBar = {
                Surface(color = Card, shadowElevation = 8.dp) {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(52.dp)) { Text("Cancel") }
                        Button(
                            onClick = { confirming = true },
                            enabled = result is RecipeJson.Result.Ok && changes.isNotEmpty(),
                            modifier = Modifier.weight(2f).height(52.dp),
                        ) { Text("Apply", fontWeight = FontWeight.SemiBold) }
                    }
                }
            },
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Status(result, changes)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                    isError = result is RecipeJson.Result.Invalid,
                    shape = MaterialTheme.shapes.small,
                    colors = whiteFieldColors(),
                )
                Text(
                    "Fields you leave out stay as they are; null clears one. Photos, the link and your own notes aren't in the JSON and aren't changed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }

        val ok = result as? RecipeJson.Result.Ok
        if (confirming && ok != null) {
            AlertDialog(
                onDismissRequest = { confirming = false },
                title = { Text("Apply these changes?") },
                text = {
                    Column(
                        Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        changes.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                        ok.warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = InkMuted) }
                        Text(
                            "Nothing is saved until you tap Save.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirming = false
                        onApply(ok.draft)
                    }) { Text("Apply") }
                },
                dismissButton = { TextButton(onClick = { confirming = false }) { Text("Keep editing") } },
            )
        }
    }
}

@Composable
private fun Status(result: RecipeJson.Result, changes: List<String>) {
    val invalid = result as? RecipeJson.Result.Invalid
    val warnings = (result as? RecipeJson.Result.Ok)?.warnings.orEmpty()
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (invalid != null) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (invalid != null) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
            Icon(
                if (invalid != null) Icons.Outlined.ErrorOutline else Icons.Outlined.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Column(Modifier.heightIn(max = 140.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (invalid != null) {
                    Text("Can't apply yet", style = MaterialTheme.typography.labelLarge)
                    invalid.errors.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                } else {
                    Text(
                        when (changes.size) {
                            0 -> "Valid · no changes yet"
                            1 -> "Valid · 1 change"
                            else -> "Valid · ${changes.size} changes"
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                    warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}
