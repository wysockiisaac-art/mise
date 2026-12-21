package app.mise.ui.cook

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import app.mise.ui.recipe.RatingPrompt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mise.MiseApp
import app.mise.data.RecipeWithDetails
import app.mise.domain.Sections
import app.mise.domain.Shopping
import app.mise.domain.StepTimer
import app.mise.domain.Timers
import app.mise.domain.Units
import app.mise.ui.Format
import app.mise.ui.IngredientPhoto
import app.mise.ui.miseViewModel
import kotlinx.coroutines.launch

private val Night = Color(0xFF0E0E0D)
private val NightCard = Color(0xFF1F1F1D)
private val NightLine = Color(0xFF3A3B37)
private val Paper = Color(0xFFF4F4F1)
private val Mint = Color(0xFF8FD3AE)
private val Muted = Color(0xFFB9B9B4)

/** Words too general to tie an ingredient to a step ("extract", "powder", "purpose"). */
private val GENERIC_WORDS = setOf(
    "extract", "powder", "sauce", "paste", "purpose", "white", "black", "green", "dark", "light", "brown",
    "chip", "chips", "leaves", "leaf", "juice", "fillet", "fillets", "large", "small", "semisweet",
)

class CookViewModel(
    private val app: MiseApp,
    recipeId: Long,
    val scale: Double,
    val metric: Boolean,
) : ViewModel() {
    var details by mutableStateOf<RecipeWithDetails?>(null)
        private set
    var step by mutableStateOf(0)
        private set
    /** All running timers, including ones started from other recipes. */
    val timers get() = CookTimers.timers
    var voiceOn by mutableStateOf(false)
    var readAloud by mutableStateOf(app.settings.readStepsAloud)
        private set

    /** True after the last step, while "How was it?" is showing. */
    var finishing by mutableStateOf(false)

    val keeperStars: Int get() = app.settings.keeperStars
    val askAfterCooking: Boolean get() = app.settings.askAfterCooking

    /** Counts this cook (with stars, without, or as "not for us"), then closes. */
    fun recordMade(stars: Int?, notForUs: Boolean, done: () -> Unit) = viewModelScope.launch {
        details?.recipe?.id?.let { app.recipes.recordMade(it, stars, notForUs) }
        done()
    }

    init {
        viewModelScope.launch { details = app.recipes.getRecipe(recipeId) }
    }

    val stepCount: Int get() = details?.steps?.size ?: 0

    fun stepText(index: Int = step): String =
        details?.orderedSteps?.getOrNull(index)?.text?.let { Units.convertTemperatures(it, metric) }.orEmpty()

    fun stepTimers(): List<StepTimer> = Timers.find(details?.orderedSteps?.getOrNull(step)?.text.orEmpty())

    /**
     * Ingredients mentioned in the current step, with amounts at the chosen scale. Any distinctive
     * word counts, so "stir in vanilla" finds "vanilla extract" and "add the sugars" finds "brown sugar".
     */
    /** The step's ingredients as (name, line to show) pairs. */
    fun stepIngredients(): List<Pair<String, String>> {
        val d = details ?: return emptyList()
        val words = stepText().lowercase().split(Regex("""[^a-z]+""")).filter { it.isNotEmpty() }
            .flatMap { listOf(it, it.removeSuffix("es"), it.removeSuffix("s")) }.toSet()
        return d.orderedIngredients.filter { ing ->
            Shopping.key(ing.name).split(' ', '-').any { it.length >= 3 && it !in GENERIC_WORDS && it in words }
        }.map { ing ->
            val amount = Format.amount(ing, scale, metric)
            ing.name to (if (amount != null) "$amount ${ing.name}" else ing.raw)
        }
    }

    /** Every ingredient line, under its group's name when the recipe has groups. */
    fun allIngredients(): List<Pair<String?, List<String>>> =
        Sections.group(details?.orderedIngredients.orEmpty()) { it.section }.map { g ->
            g.name to g.items.map { (_, ing) ->
                val amount = Format.amount(ing, scale, metric)
                if (amount != null) "$amount ${ing.name}" else ing.raw
            }
        }

    /** The group the current step is in ("Frosting"), if the recipe has groups. */
    fun stepSection(): String? = details?.orderedSteps?.getOrNull(step)?.section?.takeIf { it.isNotBlank() }

    fun next() {
        if (step < stepCount - 1) step += 1
    }

    fun back() {
        if (step > 0) step -= 1
    }

    fun toggleReadAloud() {
        readAloud = !readAloud
        app.settings.updateReadStepsAloud(readAloud)
    }

    fun startTimer(timer: StepTimer, context: Context) {
        CookTimers.start(context.applicationContext, details?.recipe?.title.orEmpty(), "Step ${step + 1} · ${timer.label}", timer.seconds)
    }

    fun startFirstTimer(context: Context) {
        stepTimers().firstOrNull()?.let { startTimer(it, context) }
    }

    fun togglePause(timer: RunningTimer, context: Context) {
        if (timer.running) CookTimers.pause(context.applicationContext, timer) else CookTimers.resume(context.applicationContext, timer)
    }

    fun cancel(timer: RunningTimer, context: Context) = CookTimers.remove(context.applicationContext, timer)

    fun pauseAll(context: Context) = CookTimers.pauseAll(context.applicationContext)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CookModeScreen(recipeId: Long, scale: Double, metric: Boolean, onClose: () -> Unit) {
    val vm = miseViewModel(key = "cook-$recipeId") { CookViewModel(it, recipeId, scale, metric) }
    val context = LocalContext.current
    val view = LocalView.current
    var showIngredients by remember { mutableStateOf(false) }

    // Keep the screen on while cooking.
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val reader = remember { StepReader(context) }
    val voice = remember {
        VoiceControl(
            context,
            onUnavailable = {
                vm.voiceOn = false
                android.widget.Toast.makeText(
                    context,
                    "Voice commands need this phone's offline speech pack. Download it in Android Settings › " +
                        "System › Languages › Speech, then try again.",
                    android.widget.Toast.LENGTH_LONG,
                ).show()
            },
        ) { command ->
            when (command) {
                VoiceCommand.NEXT -> vm.next()
                VoiceCommand.BACK -> vm.back()
                VoiceCommand.REPEAT -> reader.speak(vm.stepText())
                VoiceCommand.START_TIMER -> vm.startFirstTimer(context)
                VoiceCommand.STOP_TIMER -> vm.pauseAll(context)
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            voice.destroy()
            reader.shutdown()
        }
    }
    LaunchedEffect(vm.voiceOn) { if (vm.voiceOn) voice.start() else voice.stop() }
    LaunchedEffect(vm.step, vm.readAloud, vm.details) {
        if (vm.readAloud && vm.details != null) reader.speak(vm.stepText()) else reader.stop()
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.voiceOn = granted
    }
    // Asked the first time a timer is started, so a finished timer can ring with the phone locked.
    // The timer starts either way; without notifications it beeps while the app is open.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    var askedForNotifications by remember { mutableStateOf(false) }
    fun startTimer(start: () -> Unit) {
        start()
        if (!askedForNotifications && TimerAlarms.needsPermission(context)) {
            askedForNotifications = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun toggleVoice() {
        if (vm.voiceOn) {
            vm.voiceOn = false
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            vm.voiceOn = true
        } else {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Surface(color = Night, contentColor = Paper, modifier = Modifier.fillMaxSize()) {
        val details = vm.details
        if (details == null) return@Surface
        val count = vm.stepCount
        val last = vm.step >= count - 1

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(onClick = onClose, shape = CircleShape, color = NightCard, contentColor = Paper, modifier = Modifier.size(44.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Close, contentDescription = "Exit cook mode", modifier = Modifier.size(20.dp))
                    }
                }
                Text(
                    details.recipe.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                IconButton(onClick = vm::toggleReadAloud) {
                    Icon(
                        if (vm.readAloud) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                        contentDescription = if (vm.readAloud) "Stop reading steps aloud" else "Read steps aloud",
                    )
                }
                if (voice.available) {
                    IconButton(onClick = ::toggleVoice) {
                        Icon(
                            if (vm.voiceOn) Icons.Outlined.Mic else Icons.Outlined.MicOff,
                            contentDescription = if (vm.voiceOn) "Turn off voice commands" else "Turn on voice commands",
                            tint = if (vm.voiceOn) Mint else Paper,
                        )
                    }
                }
            }
            if (count in 1..24) {
                // One segment per step.
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(count) { i ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(if (i <= vm.step || vm.finishing) Mint else NightLine),
                        )
                    }
                }
            } else if (count > 0) {
                LinearProgressIndicator(
                    progress = { (vm.step + 1f) / count },
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    color = Mint,
                    trackColor = NightLine,
                )
            }
            if (count > 0 && !vm.finishing) {
                Text(
                    ("Step ${vm.step + 1} of $count" + (vm.stepSection()?.let { " · $it" } ?: "")).uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Mint,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            if (vm.voiceOn) {
                Row(
                    Modifier
                        .padding(top = 10.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1E3328))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Outlined.Mic, contentDescription = null, tint = Mint, modifier = Modifier.size(14.dp))
                    Text("Listening · say “next”, “back”, “repeat” or “start timer”", style = MaterialTheme.typography.labelMedium, color = Color(0xFFB5E5CA))
                }
            }

            if (vm.finishing) {
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Text("Nice work.", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
                    Text(details.recipe.title, style = MaterialTheme.typography.titleMedium, color = Muted)
                    RatingPrompt(
                        keeperStars = vm.keeperStars,
                        onRate = { vm.recordMade(it, notForUs = false, done = onClose) },
                        onSkip = { vm.recordMade(null, notForUs = false, done = onClose) },
                        onNotAgain = { vm.recordMade(null, notForUs = true, done = onClose) },
                        onCancel = { vm.finishing = false },
                        dark = true,
                    )
                }
                return@Column
            }

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                val stepTimers = vm.stepTimers()
                Text(
                    highlightTimes(vm.stepText().ifBlank { "This recipe has no steps yet." }, stepTimers.map { it.label }),
                    fontSize = 29.sp,
                    lineHeight = 39.sp,
                    fontWeight = FontWeight.SemiBold,
                )

                val forStep = vm.stepIngredients()
                if (forStep.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("For this step", style = MaterialTheme.typography.labelLarge, color = Muted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            forStep.forEach { (name, line) ->
                                Row(
                                    Modifier
                                        .background(NightCard, CircleShape)
                                        .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    IngredientPhoto(name, size = 32.dp, shape = CircleShape, alwaysLight = true)
                                    Text(line, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                }

                stepTimers.forEach { timer ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(NightCard, RoundedCornerShape(22.dp))
                            .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(Icons.Outlined.Timer, contentDescription = null, tint = Mint, modifier = Modifier.size(26.dp))
                        Column(Modifier.weight(1f)) {
                            Text(Timers.clock(timer.seconds), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                            Text(timer.label, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = { startTimer { vm.startTimer(timer, context) } },
                            colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Color(0xFF10231A)),
                            modifier = Modifier.height(48.dp),
                        ) { Text("Start timer", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    }
                }

                vm.timers.forEach { t ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(if (t.done) MaterialTheme.colorScheme.tertiary else NightCard, MaterialTheme.shapes.large)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (t.recipe == details.recipe.title) t.label else "${t.recipe} · ${t.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (t.done) Paper else Muted,
                            )
                            Text(
                                if (t.done) "Done!" else Timers.clock(t.remaining),
                                fontSize = 28.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (!t.done) {
                            TextButton(onClick = { vm.togglePause(t, context) }) { Text(if (t.running) "Pause" else "Resume", color = Paper) }
                        }
                        TextButton(onClick = { vm.cancel(t, context) }) { Text(if (t.done) "Dismiss" else "Cancel", color = Paper) }
                    }
                }

                // No start padding, so it lines up with the text above it.
                TextButton(onClick = { showIngredients = true }, contentPadding = PaddingValues(start = 0.dp, end = 12.dp)) {
                    Text("All ingredients", color = Mint, style = MaterialTheme.typography.labelLarge)
                }
            }

            Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = vm::back,
                    enabled = vm.step > 0,
                    shape = CircleShape,
                    border = null,
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = NightCard, contentColor = Paper),
                    modifier = Modifier
                        .weight(1f)
                        .height(64.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
                    Text("Back", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        when {
                            !last -> vm.next()
                            vm.askAfterCooking -> vm.finishing = true
                            else -> vm.recordMade(null, notForUs = false, done = onClose)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Paper, contentColor = Night),
                    shape = CircleShape,
                    modifier = Modifier.weight(2f).height(64.dp),
                ) {
                    Text(if (last) "Finish" else "Next step", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    if (!last) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }
        }
    }

    if (showIngredients) {
        ModalBottomSheet(onDismissRequest = { showIngredients = false }) {
            Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ingredients", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                vm.allIngredients().forEach { (section, lines) ->
                    section?.let { Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
                    lines.forEach { Text("•  $it", style = MaterialTheme.typography.bodyLarge) }
                }
            }
        }
    }
}

/** The step text with each timer it mentions ("50 minutes") in mint, so times stand out. */
private fun highlightTimes(text: String, labels: List<String>): AnnotatedString = buildAnnotatedString {
    append(text)
    labels.forEach { label ->
        var from = 0
        while (true) {
            val at = text.indexOf(label, from, ignoreCase = true)
            if (at < 0) break
            addStyle(SpanStyle(color = Mint), at, at + label.length)
            from = at + label.length
        }
    }
}
