package app.mise.ui.tools

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mise.domain.Conversions
import app.mise.domain.NutritionCalculator
import app.mise.domain.Timers
import app.mise.ui.MiseChip
import app.mise.ui.RoundIconButton
import app.mise.ui.Segment
import app.mise.ui.SmallCapsLabel
import app.mise.ui.Stepper
import app.mise.ui.UnderlineTabs
import app.mise.ui.WhiteCard
import app.mise.ui.cook.CookTimers
import app.mise.ui.cook.RunningTimer
import app.mise.ui.cook.TimerAlarms
import app.mise.ui.edit.whiteFieldColors
import app.mise.ui.theme.Herb
import app.mise.ui.theme.InkMuted
import app.mise.ui.theme.Line
import app.mise.ui.theme.Hairline
import app.mise.ui.theme.Tomato

private enum class Tool(val label: String) { TIMER("Timer"), CONVERT("Convert"), WEIGH("Cups ⇄ grams") }

/** Kitchen timer, unit converter and cups ⇄ grams, for cooking without a recipe open. */
@Composable
fun KitchenToolsScreen(onBack: () -> Unit) {
    var tool by rememberSaveable { mutableStateOf(Tool.TIMER) }
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
            Text("Kitchen tools", style = MaterialTheme.typography.headlineSmall)
        }
        UnderlineTabs(
            tabs = Tool.entries.map { Segment(it.label) },
            selectedIndex = tool.ordinal,
            onSelect = { tool = Tool.entries[it] },
        )
        when (tool) {
            Tool.TIMER -> TimerTool()
            Tool.CONVERT -> ConvertTool()
            Tool.WEIGH -> WeighTool()
        }
    }
    }
}

private val PRESETS = listOf(1, 3, 5, 10, 15, 20, 30, 45, 60)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimerTool() {
    val context = LocalContext.current
    var minutes by rememberSaveable { mutableIntStateOf(10) }
    var seconds by rememberSaveable { mutableIntStateOf(0) }
    var label by rememberSaveable { mutableStateOf("") }
    // As in cook mode: asked the first time, so a finished timer can ring with the phone locked.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    var asked by remember { mutableStateOf(false) }
    fun start(total: Int, name: String) {
        CookTimers.start(context.applicationContext, "Kitchen timer", name, total)
        if (!asked && TimerAlarms.needsPermission(context)) {
            asked = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    WhiteCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                Timers.clock(minutes * 60 + seconds),
                fontSize = 56.sp,
                lineHeight = 60.sp,
                letterSpacing = (-1.5).sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Stepper(
                    modifier = Modifier.weight(1f),
                    expand = true,
                    label = "$minutes min",
                    onDecrease = { minutes = (minutes - 1).coerceAtLeast(0) },
                    onIncrease = { minutes = (minutes + 1).coerceAtMost(600) },
                    canDecrease = minutes > 0,
                    canIncrease = minutes < 600,
                    decreaseDescription = "One minute less",
                    increaseDescription = "One minute more",
                )
                Stepper(
                    modifier = Modifier.weight(1f),
                    expand = true,
                    label = "$seconds sec",
                    onDecrease = { seconds = (seconds - 15).coerceAtLeast(0) },
                    onIncrease = { seconds = (seconds + 15).coerceAtMost(45) },
                    canDecrease = seconds > 0,
                    canIncrease = seconds < 45,
                    decreaseDescription = "15 seconds less",
                    increaseDescription = "15 seconds more",
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PRESETS.forEach { m ->
                    MiseChip(
                        label = if (m == 60) "1 hr" else "$m min",
                        selected = minutes == m && seconds == 0,
                        onClick = {
                            minutes = m
                            seconds = 0
                        },
                    )
                }
            }
            OutlinedTextField(
                value = label,
                onValueChange = { label = it.take(40) },
                label = { Text("What's it for? (optional)") },
                placeholder = { Text("e.g. Eggs") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                colors = whiteFieldColors(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            )
            val total = minutes * 60 + seconds
            Button(
                onClick = { start(total, label.trim().ifEmpty { Timers.clock(total) + " timer" }) },
                enabled = total > 0,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text("Start timer", fontWeight = FontWeight.Bold) }
        }
    }

    val running = CookTimers.timers
    if (running.isNotEmpty()) {
        SmallCapsLabel("Running")
        WhiteCard(Modifier.fillMaxWidth()) {
            Column {
                running.forEachIndexed { i, t ->
                    if (i > 0) HorizontalDivider(color = Hairline)
                    RunningTimerRow(t)
                }
            }
        }
        Text(
            "Timers keep going if you leave this screen or lock the phone, and ring when they're done.",
            style = MaterialTheme.typography.bodySmall,
            color = InkMuted,
        )
    }
}

@Composable
private fun RunningTimerRow(t: RunningTimer) {
    val context = LocalContext.current.applicationContext
    Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                if (t.recipe == "Kitchen timer") t.label else "${t.recipe} · ${t.label}",
                style = MaterialTheme.typography.labelMedium,
                color = InkMuted,
            )
            Text(
                if (t.done) "Done!" else Timers.clock(t.remaining),
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = if (t.done) Tomato else MaterialTheme.colorScheme.onSurface,
            )
        }
        if (!t.done) {
            TextButton(onClick = { if (t.running) CookTimers.pause(context, t) else CookTimers.resume(context, t) }) {
                Text(if (t.running) "Pause" else "Resume")
            }
        }
        TextButton(onClick = { CookTimers.remove(context, t) }) { Text(if (t.done) "Dismiss" else "Cancel") }
    }
}

/** Text the cook typed as a number: "1.5", "1,5", "1 1/2", "3/4" or "½". */
internal fun parseAmount(text: String): Double? {
    val t = text.trim().replace(',', '.')
    if (t.isEmpty()) return null
    val glyphs = mapOf('½' to 0.5, '⅓' to 1.0 / 3, '⅔' to 2.0 / 3, '¼' to 0.25, '¾' to 0.75, '⅛' to 0.125)
    glyphs[t.last()]?.let { frac ->
        val whole = t.dropLast(1).trim()
        return if (whole.isEmpty()) frac else whole.toDoubleOrNull()?.plus(frac)
    }
    val parts = t.split(Regex("""\s+"""))
    fun one(p: String): Double? = if ('/' in p) {
        val (a, b) = p.split('/', limit = 2)
        val d = b.toDoubleOrNull()
        if (d == null || d == 0.0) null else a.toDoubleOrNull()?.div(d)
    } else {
        p.toDoubleOrNull()
    }
    return when (parts.size) {
        1 -> one(parts[0])
        2 -> one(parts[0])?.let { w -> one(parts[1])?.let { w + it } }
        else -> null
    }
}

@Composable
private fun AmountField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(12)) },
        label = { Text("Amount") },
        singleLine = true,
        isError = value.isNotBlank() && parseAmount(value) == null,
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        colors = whiteFieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitChips(units: List<String>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        units.forEach { u -> MiseChip(label = u, selected = u == selected, onClick = { onSelect(u) }) }
    }
}

private const val FAHRENHEIT = "°F"
private const val CELSIUS = "°C"

@Composable
private fun ConvertTool() {
    var amount by rememberSaveable { mutableStateOf("1") }
    var unit by rememberSaveable { mutableStateOf("cup") }
    val value = parseAmount(amount)

    AmountField(amount, { amount = it }, Modifier.fillMaxWidth())
    SmallCapsLabel("Volume")
    UnitChips(Conversions.VOLUME_UNITS, unit) { unit = it }
    SmallCapsLabel("Weight")
    UnitChips(Conversions.WEIGHT_UNITS, unit) { unit = it }
    SmallCapsLabel("Oven")
    UnitChips(listOf(FAHRENHEIT, CELSIUS), unit) { unit = it }

    if (value == null) return
    val rows: List<String> = when (unit) {
        FAHRENHEIT -> {
            val c = Conversions.fahrenheitToCelsius(value)
            listOfNotNull("${Conversions.number(c)} °C", Conversions.gasMark(c)?.let { "Gas mark $it" })
        }
        CELSIUS -> listOfNotNull(
            "${Conversions.number(Conversions.celsiusToFahrenheit(value))} °F",
            Conversions.gasMark(value)?.let { "Gas mark $it" },
        )
        else -> Conversions.equivalents(value, unit).map { Conversions.amount(it.quantity, it.unit!!) }
    }
    ResultCard("${amount.trim()} $unit is", rows)
}

@Composable
private fun ResultCard(title: String, rows: List<String>, footnote: String? = null) {
    WhiteCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = InkMuted, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
            rows.forEachIndexed { i, row ->
                if (i > 0) HorizontalDivider(color = Hairline)
                Text(row, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
            }
            footnote?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
            }
        }
    }
}

private val WEIGH_UNITS = listOf("cup", "tbsp", "tsp", "g", "oz")

@Composable
private fun WeighTool() {
    val foods = NutritionCalculator.cupWeights
    var search by rememberSaveable { mutableStateOf("") }
    var foodName by rememberSaveable { mutableStateOf(foods.firstOrNull { it.first == "flour" }?.first ?: foods.first().first) }
    var amount by rememberSaveable { mutableStateOf("1") }
    var unit by rememberSaveable { mutableStateOf("cup") }
    val food = foods.firstOrNull { it.first == foodName } ?: foods.first()
    val value = parseAmount(amount)

    OutlinedTextField(
        value = search,
        onValueChange = { search = it },
        label = { Text("Ingredient") },
        placeholder = { Text("Search, e.g. sugar") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        colors = whiteFieldColors(),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
    )
    val matches = foods.filter { search.isBlank() || it.first.contains(search.trim(), ignoreCase = true) }
    WhiteCard(Modifier.fillMaxWidth()) {
        Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
            if (matches.isEmpty()) {
                Text("Not in the food table.", color = InkMuted, modifier = Modifier.padding(14.dp))
            }
            matches.forEachIndexed { i, (name, grams) ->
                if (i > 0) HorizontalDivider(color = Hairline)
                val selected = name == food.first
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { foodName = name }
                        .heightIn(min = 44.dp)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        name.replaceFirstChar { it.uppercase() },
                        modifier = Modifier.weight(1f),
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) Herb else MaterialTheme.colorScheme.onSurface,
                    )
                    Text("${grams.toInt()} g / cup", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AmountField(amount, { amount = it }, Modifier.width(140.dp))
        Text(food.first, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
    UnitChips(WEIGH_UNITS, unit) { unit = it }

    if (value == null) return
    val gramsPerCup = food.second
    val rows = if (unit == "g" || unit == "oz") {
        val grams = Conversions.toGrams(value, unit) ?: return
        val cups = Conversions.gramsToCups(grams, gramsPerCup)
        listOfNotNull(
            Conversions.amount(cups, "cup"),
            Conversions.amount(cups * 16, "tbsp").takeIf { cups < 0.5 },
            Conversions.amount(cups * 48, "tsp").takeIf { cups < 0.125 },
            if (unit == "g") Conversions.amount(grams / 28.3495, "oz") else Conversions.amount(grams, "g"),
        )
    } else {
        val grams = Conversions.volumeToGrams(value, unit, gramsPerCup) ?: return
        listOf(Conversions.amount(grams, "g"), Conversions.amount(grams / 28.3495, "oz"))
    }
    ResultCard(
        "${amount.trim()} $unit ${food.first} is about",
        rows,
        footnote = "Typical weights from USDA data. How you fill the cup changes it: packed or scooped weighs more.",
    )
}
