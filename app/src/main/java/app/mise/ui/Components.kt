package app.mise.ui

import app.mise.ui.theme.Card
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import app.mise.ui.theme.Manrope
import app.mise.ui.theme.Star
import app.mise.ui.theme.TomatoDark
import app.mise.ui.theme.TomatoLight
import app.mise.ui.theme.OnInk
import app.mise.ui.theme.isDarkTheme
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.Role
import app.mise.ui.theme.Herb
import app.mise.ui.theme.Line
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import app.mise.MiseApp
import app.mise.data.RecipeEntity
import app.mise.domain.RecipeStatus
import app.mise.ui.theme.Chip
import app.mise.ui.theme.ChipBorder
import app.mise.ui.theme.HerbDark
import app.mise.ui.theme.Ink
import app.mise.ui.theme.InkMuted
import app.mise.ui.theme.SectionLabel
import app.mise.ui.theme.Tomato
import app.mise.ui.theme.TomatoDeep
import coil.compose.AsyncImage
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun miseApp(): MiseApp = LocalContext.current.applicationContext as MiseApp

/** Creates a ViewModel with access to the app's repositories. */
@Composable
inline fun <reified VM : ViewModel> miseViewModel(
    key: String? = null,
    crossinline create: (MiseApp) -> VM,
): VM {
    val app = LocalContext.current.applicationContext as MiseApp
    return viewModel(key = key, factory = viewModelFactory { initializer { create(app) } })
}

/** Placeholder "plate" colors: a field color and a deeper ink for the initial, per theme. */
private data class PlateTone(val light: Color, val lightInk: Color, val dark: Color, val darkInk: Color)

private val PLATE_TONES = listOf(
    PlateTone(Color(0xFFEADBAE), Color(0xFF9A7524), Color(0xFF3A321F), Color(0xFFD7B263)), // saffron
    PlateTone(Color(0xFFD3DDC9), Color(0xFF4F6B47), Color(0xFF273027), Color(0xFF9FBF94)), // sage
    PlateTone(Color(0xFFEBCDBB), Color(0xFF9C4F2E), Color(0xFF3A2820), Color(0xFFE0A07F)), // clay
    PlateTone(Color(0xFFDDD0DA), Color(0xFF6E4D68), Color(0xFF30262E), Color(0xFFC7A2BF)), // plum
    PlateTone(Color(0xFFE7DECB), Color(0xFF7D6A45), Color(0xFF34302A), Color(0xFFCDB88E)), // wheat
    PlateTone(Color(0xFFEDC6B6), Color(0xFFA23F22), Color(0xFF3C2620), Color(0xFFEB9C80)), // tomato
)

/** A web URL or a local file path, in the form Coil loads. */
fun imageModel(urlOrPath: String): Any = if (urlOrPath.startsWith("/")) File(urlOrPath) else urlOrPath

/** Crop focus for recipe photos: horizontally centred, 40% of the way down. */
val PhotoAlignment = BiasAlignment(0f, -0.2f)

/**
 * The recipe photo, cropped to fill, or a "plate" when there is none (or while it loads): a toned
 * field with a ringed disc and the recipe's initial, so a library without photos still looks deliberate.
 * Photos are cropped around [PhotoAlignment] so food in tall video frames stays in view.
 */
@Composable
fun RecipeImage(imageUrl: String?, seed: String, modifier: Modifier = Modifier) {
    val tone = PLATE_TONES[Math.floorMod(seed.hashCode(), PLATE_TONES.size)]
    val dark = isDarkTheme
    BoxWithConstraints(modifier.background(if (dark) tone.dark else tone.light), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        val disc = side * 0.66f
        val letterSize = disc.value * 0.42f
        Box(
            Modifier
                .size(disc)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (dark) 0.07f else 0.42f))
                .border(maxOf(2.dp, side * 0.045f), Color.White.copy(alpha = if (dark) 0.09f else 0.55f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            val initial = seed.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString().orEmpty()
            Text(
                initial,
                color = if (dark) tone.darkInk else tone.lightInk,
                fontFamily = Manrope,
                fontWeight = FontWeight.ExtraBold,
                fontSize = letterSize.sp,
                lineHeight = letterSize.sp,
                letterSpacing = (-0.04f * letterSize).sp,
            )
        }
        if (imageUrl != null) {
            AsyncImage(
                model = imageModel(imageUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = PhotoAlignment,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/** A label over a value, with no box around it; rows of these are divided by hairlines. */
@Composable
fun StatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = InkMuted)
        Text(value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 2.dp))
    }
}

/** − value + control used for servings. */
@Composable
fun Stepper(
    label: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    canDecrease: Boolean,
    canIncrease: Boolean,
    decreaseDescription: String,
    increaseDescription: String,
    modifier: Modifier = Modifier,
    /** Stretch the label so the pill fills [modifier]'s width (e.g. two steppers side by side). */
    expand: Boolean = false,
) {
    // One soft pill with the two buttons inside it, so it reads as one control.
    Row(
        modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(Chip)
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        IconButton(onClick = onDecrease, enabled = canDecrease, modifier = Modifier.size(38.dp)) {
            Icon(Icons.Filled.Remove, contentDescription = decreaseDescription, modifier = Modifier.size(18.dp))
        }
        Text(
            label,
            modifier = if (expand) Modifier.weight(1f) else Modifier.widthIn(min = 76.dp),
            textAlign = TextAlign.Center,
            maxLines = 1,
            style = MaterialTheme.typography.titleSmall,
        )
        IconButton(onClick = onIncrease, enabled = canIncrease, modifier = Modifier.size(38.dp)) {
            Icon(Icons.Filled.Add, contentDescription = increaseDescription, modifier = Modifier.size(18.dp))
        }
    }
}

/** Pill-shaped "add something" field with a round green + button inside it. */
@Composable
fun AddField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    addDescription: String,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    capitalizeSentences: Boolean = false,
) {
    androidx.compose.material3.OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = Card,
            focusedContainerColor = Card,
            unfocusedBorderColor = Color.Transparent,
            focusedBorderColor = Herb.copy(alpha = 0.5f),
        ),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            capitalization = if (capitalizeSentences) androidx.compose.ui.text.input.KeyboardCapitalization.Sentences
            else androidx.compose.ui.text.input.KeyboardCapitalization.None,
            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
        ),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onAdd() }),
        trailingIcon = {
            val enabled = value.isNotBlank()
            Surface(
                onClick = onAdd,
                enabled = enabled,
                shape = CircleShape,
                color = if (enabled) Herb else Chip,
                contentColor = if (enabled) Color.White else InkMuted,
                modifier = Modifier.padding(end = 6.dp).size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Add, contentDescription = addDescription, modifier = Modifier.size(22.dp))
                }
            }
        },
    )
}

/**
 * Section tabs drawn as a segmented control: equal options on a soft track, the selected one a
 * raised tile. (Kept under its old name; [indicator] is no longer drawn.)
 */
@Composable
fun UnderlineTabs(
    tabs: List<Segment>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") indicator: Color = Herb,
) {
    SegmentedControl(tabs, selectedIndex, onSelect, modifier)
}

/** Five tappable stars; tapping the current rating clears it. */
@Composable
fun RatingStars(rating: Int?, onRate: (Int?) -> Unit) {
    Row {
        for (star in 1..5) {
            val filled = rating != null && star <= rating
            IconButton(onClick = { onRate(if (rating == star) null else star) }) {
                Icon(
                    if (filled) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = "Rate $star of 5",
                    tint = if (filled) Star else InkMuted,
                )
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = MaterialTheme.typography.titleLarge,
    )
}

/** Big page title with a small line above it, and optional round buttons on the right. */
@Composable
fun ScreenHeader(
    title: String,
    eyebrow: String?,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            if (eyebrow != null) {
                Text(eyebrow, style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(bottom = 4.dp))
            }
            Text(title, style = MaterialTheme.typography.headlineLarge)
        }
        actions()
    }
}

/** Round icon button on a soft fill, or a frosted white disc when [bordered] is false (over photos). */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bordered: Boolean = true,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(40.dp),
        shape = CircleShape,
        color = if (bordered) Chip else Card.copy(alpha = 0.86f),
        contentColor = Ink,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(19.dp))
        }
    }
}

/** Pill-shaped filter chip: ink when selected, a soft fill otherwise. No outline. */
@Composable
fun MiseChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leadingIcon: ImageVector? = null,
) = TightTouch {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) Ink else Chip,
        contentColor = if (selected) OnInk else Ink,
        modifier = Modifier.semantics { this.selected = selected },
    ) {
        Row(
            Modifier.height(36.dp).padding(start = if (leadingIcon != null) 12.dp else 14.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingIcon != null) Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
        }
    }
}

/** One option in a [SegmentedControl]. */
data class Segment(val label: String, val count: Int? = null, val icon: ImageVector? = null, val iconTint: Color? = null)

/** Two to four equal options on a soft track; the selected one is a raised tile. */
@Composable
fun SegmentedControl(
    segments: List<Segment>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) = TightTouch {
    // The track is 44dp tall, so the segments can skip Material's 48dp touch padding, which
    // otherwise floats a short tile in a tall track.
    BoxWithConstraints(modifier.fillMaxWidth()) {
    // Measure every label at full size (bold, as if selected). If they don't all fit, shrink the
    // text of every segment by the same factor so none is cut off, and size each segment to its label.
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val base = MaterialTheme.typography.labelLarge
    val textWidths = segments.map { s ->
        val text = s.label + (s.count?.let { " $it" } ?: "")
        measurer.measure(text, base.copy(fontWeight = FontWeight.Bold), maxLines = 1).size.width.toFloat()
    }
    val fixedPx = with(density) {
        (6.dp + 2.dp * (segments.size - 1)).toPx() +
            segments.sumOf { s -> (12.dp + if (s.icon != null) 20.dp else 0.dp).toPx().toDouble() }.toFloat()
    }
    val availablePx = with(density) { maxWidth.toPx() }
    val scale = ((availablePx - fixedPx) / textWidths.sum().coerceAtLeast(1f)).coerceIn(0.7f, 1f)
    val labelStyle = base.copy(fontSize = base.fontSize * scale)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Chip)
            .padding(3.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        segments.forEachIndexed { index, segment ->
            val selected = index == selectedIndex
            Surface(
                selected = selected,
                onClick = { onSelect(index) },
                modifier = Modifier.weight(textWidths[index] * scale + with(density) { (12.dp + if (segment.icon != null) 20.dp else 0.dp).toPx() }).height(38.dp),
                shape = RoundedCornerShape(9.dp),
                color = if (selected) (if (isDarkTheme) Color(0xFF3A3A37) else Card) else Color.Transparent,
                contentColor = Ink,
                shadowElevation = if (selected) 2.dp else 0.dp,
            ) {
                Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    segment.icon?.let {
                        Icon(it, contentDescription = null, tint = segment.iconTint ?: Ink, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        segment.label,
                        style = labelStyle,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    segment.count?.let {
                        Text(" $it", style = labelStyle, color = InkMuted, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }
    }
}

/**
 * "To try" or "★ 5" pill for a recipe tile or row: a frosted white pill with a gold star for
 * Keepers, a soft clay pill for To try. Nothing for recipes made but not Keepers.
 */
@Composable
fun StatusBadge(status: RecipeStatus, rating: Int?, modifier: Modifier = Modifier) {
    val keeper = when (status) {
        RecipeStatus.TO_TRY -> false
        RecipeStatus.KEEPER -> true
        RecipeStatus.MADE, RecipeStatus.NOT_FOR_US -> return
    }
    Row(
        modifier
            .clip(CircleShape)
            .background(if (keeper) Card.copy(alpha = 0.9f) else TomatoLight)
            .padding(horizontal = 9.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = if (keeper) "Keeper, ${rating ?: ""} stars" else "To try"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (keeper) {
            Icon(Icons.Filled.Star, contentDescription = null, tint = Star, modifier = Modifier.size(12.dp))
            Text("${rating ?: ""}", color = Ink, style = MaterialTheme.typography.labelSmall)
        } else {
            Text("To try", color = TomatoDark, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** A short line about a recipe's history, e.g. "Made 6 times · last Sun". */
fun cookHistory(recipe: RecipeEntity, today: LocalDate = LocalDate.now()): String? {
    if (recipe.timesCooked <= 0) return null
    val times = if (recipe.timesCooked == 1) "Made once" else "Made ${recipe.timesCooked} times"
    val last = recipe.lastCookedAt ?: return times
    val day = Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).toLocalDate()
    val ago = ChronoUnit.DAYS.between(day, today)
    val whenText = when {
        ago <= 0L -> "today"
        ago == 1L -> "yesterday"
        ago < 7L -> "last " + day.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault())
        ago < 60L -> "${ago / 7} wk ago"
        else -> day.format(DateTimeFormatter.ofPattern("MMM yyyy"))
    }
    return "$times · $whenText"
}

/** e.g. "Saved from a link 2 days ago". */
fun savedAgo(recipe: RecipeEntity, today: LocalDate = LocalDate.now()): String {
    val how = when (runCatching { app.mise.data.RecipeSource.valueOf(recipe.source) }.getOrNull()) {
        app.mise.data.RecipeSource.LINK -> "Saved from a link"
        app.mise.data.RecipeSource.VIDEO -> "Saved from a video"
        app.mise.data.RecipeSource.SCAN -> "Scanned"
        app.mise.data.RecipeSource.HANDWRITTEN -> "Copied from a card"
        app.mise.data.RecipeSource.PDF -> "Saved from a PDF"
        app.mise.data.RecipeSource.FILE -> "Shared with you"
        app.mise.data.RecipeSource.PASTED -> "Pasted in"
        else -> "Added"
    }
    val day = Instant.ofEpochMilli(recipe.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
    val ago = ChronoUnit.DAYS.between(day, today)
    val whenText = when {
        ago <= 0L -> "today"
        ago == 1L -> "yesterday"
        ago < 14L -> "$ago days ago"
        ago < 60L -> "${ago / 7} weeks ago"
        else -> "in " + day.format(DateTimeFormatter.ofPattern("MMM yyyy"))
    }
    return "$how $whenText"
}

/** Section label in small capitals, e.g. "USE SOON". */
@Composable
fun SmallCapsLabel(text: String, color: Color = InkMuted, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = SectionLabel, color = color, modifier = modifier)
}

@Composable
fun WhiteCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = Card,
        contentColor = Ink,
        content = content,
    )
}

/** Something just removed, with a way to put it back. */
class UndoOffer(val message: String, val undo: () -> Unit)

/**
 * Shows [offer] in a snackbar with an Undo button. [onDone] is called with the offer once the
 * snackbar has gone, so the screen can forget it (unless a newer offer has replaced it).
 */
@Composable
fun UndoSnackbar(host: SnackbarHostState, offer: UndoOffer?, onDone: (UndoOffer) -> Unit) {
    LaunchedEffect(offer) {
        offer ?: return@LaunchedEffect
        try {
            val result = host.showSnackbar(offer.message, actionLabel = "Undo", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) offer.undo()
        } finally {
            onDone(offer)
        }
    }
}

/**
 * Lays out [content] without Material's invisible 48dp touch padding, for pills and segments
 * that are drawn smaller. Without this, a 36dp chip takes 48dp of room, so rows of chips get
 * uneven gaps and list rows holding one grow taller than their neighbours.
 */
@Composable
fun TightTouch(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified, content = content)
}

/**
 * Widens a sideways-scrolling row past the page's side padding, so it scrolls edge to edge
 * instead of being clipped [horizontal] in from the screen. Pad the row's content by the same amount.
 */
fun Modifier.bleed(horizontal: Dp): Modifier = layout { measurable, constraints ->
    val extra = horizontal.roundToPx() * 2
    val wide = if (constraints.hasBoundedWidth) {
        constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra)
    } else {
        constraints
    }
    val placeable = measurable.measure(wide)
    val width = if (constraints.hasBoundedWidth) placeable.width - extra else placeable.width
    layout(width, placeable.height) { placeable.place(if (constraints.hasBoundedWidth) -extra / 2 else 0, 0) }
}

/** A small pill button (Cook, Made it again, + List): 36dp tall, icon optional. */
@Composable
fun PillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    container: Color = Chip,
    content: Color = Ink,
) = TightTouch {
    Surface(onClick = onClick, shape = CircleShape, color = container, contentColor = content, modifier = modifier) {
        Row(
            Modifier.height(36.dp).padding(start = if (icon != null) 12.dp else 14.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
