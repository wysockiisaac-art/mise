package app.mise

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import app.mise.ui.theme.isDark
import app.mise.ui.theme.Card
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mise.ui.theme.Chip
import app.mise.ui.theme.Glass
import app.mise.ui.theme.HerbInk
import app.mise.ui.theme.Ink
import app.mise.ui.theme.OnInk
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import app.mise.ui.theme.InkMuted
import app.mise.ui.theme.Line
import app.mise.ui.theme.Tomato
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.mise.ui.add.AddRecipeScreen
import app.mise.ui.cook.CookModeScreen
import app.mise.ui.edit.EditRecipeScreen
import app.mise.ui.library.LibraryScreen
import app.mise.ui.miseApp
import app.mise.ui.pantry.PantryScreen
import app.mise.ui.plan.PlanScreen
import app.mise.ui.recipe.RecipeScreen
import app.mise.ui.settings.SettingsScreen
import app.mise.ui.tools.KitchenToolsScreen
import app.mise.ui.shopping.ShoppingScreen
import app.mise.ui.theme.MiseTheme
import app.mise.ui.update.UpdateDialog

class MainActivity : ComponentActivity() {

    /** Bumped whenever something is shared in, so the UI opens the Add screen. */
    private val shareCount = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only on a fresh start, so rotating the phone doesn't import the same thing twice.
        if (savedInstanceState == null) {
            handleIncoming(intent)
            (application as MiseApp).updates.checkOnLaunch()
        }
        setContent {
            val dark = (application as MiseApp).settings.themeMode.isDark()
            // Status and navigation bar icons follow the app's theme, which may differ from the phone's.
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                // The window shows behind screens while they change; match the theme so it doesn't flash.
                window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(if (dark) 0xFF0E0E0D.toInt() else 0xFFF6F5F2.toInt()))
                onDispose {}
            }
            MiseTheme(dark = dark) {
                MiseNavHost(shareCount = shareCount.intValue)
                UpdateDialog((application as MiseApp).updates)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (application as MiseApp).updates.onResume()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncoming(intent)
    }

    private fun handleIncoming(intent: Intent?) {
        val content = sharedContent(intent ?: return) ?: return
        (application as MiseApp).pendingShare = content
        shareCount.intValue += 1
    }

    private fun sharedContent(intent: Intent): SharedContent? {
        val type = intent.type.orEmpty()
        return when (intent.action) {
            Intent.ACTION_SEND -> when {
                type == "text/plain" -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let { SharedContent.Text(it) }
                type.startsWith("image/") -> stream(intent)?.let { SharedContent.Images(listOf(it)) }
                type == "application/pdf" -> stream(intent)?.let { SharedContent.Pdf(it) }
                type.contains("json") -> stream(intent)?.let { SharedContent.RecipeFile(it) }
                else -> null
            }
            Intent.ACTION_SEND_MULTIPLE -> streams(intent).takeIf { it.isNotEmpty() }?.let { SharedContent.Images(it) }
            Intent.ACTION_VIEW -> intent.data?.let { uri ->
                if (type == "application/pdf") SharedContent.Pdf(uri) else SharedContent.RecipeFile(uri)
            }
            else -> null
        }
    }

    @Suppress("DEPRECATION")
    private fun stream(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }

    @Suppress("DEPRECATION")
    private fun streams(intent: Intent): List<Uri> =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        }
}

private object Routes {
    const val LIBRARY = "library"
    const val PLAN = "plan"
    const val SHOPPING = "shopping"
    const val PANTRY = "pantry"
    const val SETTINGS = "settings"
    const val TOOLS = "tools"
    const val ADD = "add"
    const val RECIPE = "recipe/{id}"
    const val EDIT = "edit/{id}"
    const val COOK = "cook/{id}?scale={scale}&metric={metric}"

    fun recipe(id: Long) = "recipe/$id"
    fun edit(id: Long) = "edit/$id"
    fun cook(id: Long, scale: Double = 1.0, metric: Boolean = false) = "cook/$id?scale=$scale&metric=$metric"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab(Routes.LIBRARY, "Recipes", Icons.Outlined.MenuBook),
    Tab(Routes.PLAN, "Plan", Icons.Outlined.CalendarMonth),
    Tab(Routes.SHOPPING, "List", Icons.AutoMirrored.Outlined.List),
    Tab(Routes.PANTRY, "Pantry", Icons.Outlined.Kitchen),
)

@Composable
private fun MiseNavHost(shareCount: Int) {
    val nav = rememberNavController()
    val settings = miseApp().settings
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showTabs = TABS.any { it.route == currentRoute }

    LaunchedEffect(shareCount) {
        if (shareCount > 0) nav.navigate(Routes.ADD)
    }

    val shopping by miseApp().kitchen.observeShopping().collectAsStateWithLifecycle(initialValue = emptyList())
    val toBuy = shopping.count { !it.checked }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            if (showTabs) {
                MiseBottomBar(
                    currentRoute = currentRoute,
                    listCount = toBuy,
                    onTab = { nav.switchTab(it) },
                    onAdd = { nav.navigate(Routes.ADD) },
                )
            }
        },
    ) { outer ->
        // Tabs pad themselves for the bottom bar; full-screen pages ignore it.
        val tabPadding = PaddingValues(bottom = outer.calculateBottomPadding())
        NavHost(navController = nav, startDestination = Routes.LIBRARY) {
            composable(Routes.LIBRARY) {
                LibraryScreen(
                    onOpen = { nav.navigate(Routes.recipe(it)) },
                    onCook = { nav.navigate(Routes.cook(it, metric = settings.metric)) },
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                    onTools = { nav.navigate(Routes.TOOLS) },
                    onPantry = { nav.switchTab(Routes.PANTRY) },
                    contentPadding = tabPadding,
                )
            }
            composable(Routes.PLAN) {
                PlanScreen(
                    contentPadding = tabPadding,
                    onOpenRecipe = { nav.navigate(Routes.recipe(it)) },
                    onWhatCanIMake = { nav.switchTab(Routes.PANTRY) },
                )
            }
            composable(Routes.SHOPPING) { ShoppingScreen(contentPadding = tabPadding) }
            composable(Routes.PANTRY) {
                PantryScreen(contentPadding = tabPadding, onOpenRecipe = { nav.navigate(Routes.recipe(it)) })
            }
            composable(Routes.SETTINGS) {
                val app = miseApp()
                SettingsScreen(
                    onBack = { nav.popBackStack() },
                    onImportFile = { uri ->
                        // The Add screen picks this up when it opens, as it does a shared file.
                        app.pendingShare = SharedContent.RecipeFile(uri)
                        nav.navigate(Routes.ADD)
                    },
                )
            }
            composable(Routes.TOOLS) { KitchenToolsScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.ADD) {
                AddRecipeScreen(
                    onBack = { nav.popBackStack() },
                    onSaved = { id ->
                        nav.navigate(Routes.recipe(id)) { popUpTo(Routes.LIBRARY) }
                    },
                )
            }
            composable(Routes.RECIPE, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                RecipeScreen(
                    recipeId = id,
                    onBack = { nav.popBackStack() },
                    onEdit = { nav.navigate(Routes.edit(id)) },
                    onCook = { scale, metric -> nav.navigate(Routes.cook(id, scale, metric)) },
                    onOpenRecipe = { nav.navigate(Routes.recipe(it)) },
                )
            }
            composable(Routes.EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                EditRecipeScreen(recipeId = entry.arguments?.getLong("id") ?: 0L, onDone = { nav.popBackStack() })
            }
            composable(
                Routes.COOK,
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("scale") {
                        type = NavType.FloatType
                        defaultValue = 1f
                    },
                    navArgument("metric") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                ),
            ) { entry ->
                val args = entry.arguments
                CookModeScreen(
                    recipeId = args?.getLong("id") ?: 0L,
                    scale = (args?.getFloat("scale") ?: 1f).toDouble(),
                    metric = args?.getBoolean("metric") ?: false,
                    onClose = { nav.popBackStack() },
                )
            }
        }
    }
}

/**
 * A floating frosted bar with five equal slots: the four tabs and Add. The selected tab is marked
 * by a short herb-green bar on the bar's top edge. Screens scroll underneath it.
 */
@Composable
private fun MiseBottomBar(currentRoute: String?, listCount: Int, onTab: (String) -> Unit, onAdd: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Glass,
        shadowElevation = 10.dp,
        border = BorderStroke(0.5.dp, Line),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp, top = 6.dp),
    ) {
        Row(
            Modifier
                .height(64.dp)
                .padding(horizontal = 4.dp)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TABS.forEach { tab ->
                TabItem(
                    icon = tab.icon,
                    label = tab.label,
                    selected = currentRoute == tab.route,
                    badge = if (tab.route == Routes.SHOPPING && listCount > 0) listCount else null,
                    onClick = { onTab(tab.route) },
                )
            }
            TabItem(
                icon = Icons.Outlined.AddCircleOutline,
                label = "Add",
                selected = false,
                badge = null,
                onClick = onAdd,
                tint = Ink,
                role = Role.Button,
            )
        }
    }
}

@Composable
private fun RowScope.TabItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badge: Int?,
    onClick: () -> Unit,
    tint: Color? = null,
    role: Role = Role.Tab,
) {
    val color = tint ?: if (selected) HerbInk else InkMuted
    val markerAlpha by animateFloatAsState(if (selected) 1f else 0f, label = "tabMarker")
    Box(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .selectable(selected = selected, onClick = onClick, role = role),
    ) {
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .size(width = 28.dp, height = 3.dp)
                .alpha(markerAlpha)
                .clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp))
                .background(HerbInk),
        )
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                if (badge != null) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 9.dp, y = (-5).dp)
                            .heightIn(min = 16.dp)
                            .widthIn(min = 16.dp)
                            .clip(CircleShape)
                            .background(Tomato)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        // A fixed line height: the default (24sp) made the badge taller than the icon,
                        // which pushed this tab's label below the others.
                        Text(if (badge > 99) "99+" else "$badge", color = Color.White, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text(
                label,
                color = color,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

private fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
