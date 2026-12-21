package app.mise.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.mise.BuildConfig
import app.mise.data.Settings
import app.mise.ui.theme.InkMuted
import app.mise.update.UpdateState
import app.mise.update.Updater

/** Shown over the app when the launch check finds a newer version. */
@Composable
fun UpdateDialog(updater: Updater) {
    if (!updater.prompt) return
    val state = updater.state
    AlertDialog(
        onDismissRequest = updater::dismissPrompt,
        title = { Text("Update Simmer") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { StatusText(state) } },
        confirmButton = {
            when (state) {
                is UpdateState.Available -> TextButton(onClick = updater::proceed) { Text("Update") }
                is UpdateState.Downloading -> TextButton(onClick = updater::cancelDownload) { Text("Cancel") }
                is UpdateState.NeedsPermission -> TextButton(onClick = updater::proceed) { Text("Allow installs") }
                is UpdateState.ReadyToInstall -> TextButton(onClick = updater::proceed) { Text("Install") }
                else -> TextButton(onClick = updater::dismissPrompt) { Text("OK") }
            }
        },
        dismissButton = {
            if (state !is UpdateState.Downloading && state !is UpdateState.Failed && state !is UpdateState.UpToDate) {
                TextButton(onClick = updater::dismissPrompt) { Text("Not now") }
            }
        },
    )
}

/** The "App updates" card in Settings. */
@Composable
fun UpdateSettings(updater: Updater, settings: Settings) {
    val focus = LocalFocusManager.current
    // Saved as they're typed, so nothing is lost by leaving Settings without checking.
    var repo by remember { mutableStateOf(settings.githubRepo) }
    var token by remember { mutableStateOf(settings.githubToken) }
    val state = updater.state

    fun checkNow() {
        focus.clearFocus()
        updater.check()
    }

    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "This phone has version ${BuildConfig.VERSION_NAME}. New versions come from the GitHub repo, " +
                "anywhere this phone is online.",
            style = MaterialTheme.typography.bodyMedium,
            color = InkMuted,
        )
        OutlinedTextField(
            value = repo,
            onValueChange = {
                repo = it
                settings.updateGithubRepo(it)
                updater.sourceChanged()
            },
            label = { Text("GitHub repo") },
            placeholder = { Text("owner/name") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = token,
            onValueChange = {
                token = it
                settings.updateGithubToken(it)
                updater.sourceChanged()
            },
            label = { Text("GitHub token") },
            placeholder = { Text("github_pat_…") },
            supportingText = {
                Text("A fine-grained token with read-only Contents access to this repo. It stays on this phone and is left out of backups.")
            },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { checkNow() }),
            modifier = Modifier.fillMaxWidth(),
        )
        StatusText(state)
        when (state) {
            is UpdateState.Available -> Button(onClick = updater::proceed, modifier = Modifier.fillMaxWidth()) {
                Text("Download and install")
            }
            is UpdateState.Downloading -> OutlinedButton(onClick = updater::cancelDownload, modifier = Modifier.fillMaxWidth()) {
                Text("Cancel")
            }
            is UpdateState.NeedsPermission -> Button(onClick = updater::proceed, modifier = Modifier.fillMaxWidth()) {
                Text("Allow installs")
            }
            is UpdateState.ReadyToInstall -> Button(onClick = updater::proceed, modifier = Modifier.fillMaxWidth()) {
                Text("Install")
            }
            UpdateState.Checking -> OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                Text("Checking…")
            }
            else -> OutlinedButton(onClick = ::checkNow, modifier = Modifier.fillMaxWidth()) {
                Text("Check for updates")
            }
        }
    }
}

@Composable
private fun StatusText(state: UpdateState) {
    val muted = MaterialTheme.typography.bodyMedium
    when (state) {
        UpdateState.Idle, UpdateState.Checking -> Unit
        UpdateState.UpToDate -> Text("Simmer is up to date.", style = muted)
        is UpdateState.Available -> Text("Version ${state.update.versionName} is ready.", style = muted)
        is UpdateState.Downloading -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val progress = state.progress
            Text(
                if (progress != null) "Downloading… ${(progress * 100).toInt()}%" else "Downloading…",
                style = muted,
            )
            if (progress != null) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        is UpdateState.NeedsPermission -> Text(
            "Android needs your OK for Simmer to install its own updates. Turn on \"Allow from this source\", " +
                "then come back.",
            style = muted,
        )
        is UpdateState.ReadyToInstall -> Text(
            "Version ${state.update.versionName} is downloaded. Your recipes stay when it installs.",
            style = muted,
        )
        is UpdateState.Failed -> Text(state.message, style = muted, color = MaterialTheme.colorScheme.error)
    }
}
