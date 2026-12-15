package com.example.resizelauncher

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.ImeAction
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppEntry(
    val label: String,
    val packageName: String,
    val activityName: String,
    val icon: ImageBitmap,
)

class MainActivity : ComponentActivity() {
    private val refreshKey = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("launcher", MODE_PRIVATE)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                LauncherScreen(prefs, refreshKey.intValue)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshKey.intValue++
    }
}

private const val MIN_ICON_DP = 32f
private const val MAX_ICON_DP = 128f

@Composable
fun LauncherScreen(prefs: SharedPreferences, refreshKey: Int) {
    val context = LocalContext.current

    var iconDp by remember { mutableFloatStateOf(prefs.getFloat("icon_dp", 64f)) }
    var cornerPercent by remember { mutableFloatStateOf(prefs.getFloat("corner", 28f)) }
    var showLabels by remember { mutableStateOf(prefs.getBoolean("labels", true)) }
    var query by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }

    val cache = remember { mutableMapOf<String, AppEntry>() }
    var apps by remember { mutableStateOf(emptyList<AppEntry>()) }

    LaunchedEffect(refreshKey) {
        apps = withContext(Dispatchers.IO) { loadApps(context, cache) }
    }
    LaunchedEffect(iconDp, cornerPercent, showLabels) {
        prefs.edit()
            .putFloat("icon_dp", iconDp)
            .putFloat("corner", cornerPercent)
            .putBoolean("labels", showLabels)
            .apply()
    }

    val filtered = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.label.contains(query, ignoreCase = true) }
    }

    BackHandler(enabled = query.isNotEmpty() || showSettings) {
        if (showSettings) showSettings = false else query = ""
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // Pinch with two fingers anywhere to resize icons.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.size >= 2) {
                            val zoom = event.calculateZoom()
                            if (zoom != 1f) {
                                iconDp = (iconDp * zoom).coerceIn(MIN_ICON_DP, MAX_ICON_DP)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Пошук застосунків") },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Black.copy(alpha = 0.45f),
                        unfocusedContainerColor = Color.Black.copy(alpha = 0.35f),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        filtered.firstOrNull()?.let { launchApp(context, it); query = "" }
                    }),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { showSettings = true }) {
                    Text("⚙", fontSize = 24.sp, color = Color.White)
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = (iconDp + 28f).dp),
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                items(filtered, key = { it.packageName + "/" + it.activityName }) { app ->
                    AppItem(
                        app = app,
                        iconDp = iconDp,
                        cornerPercent = cornerPercent,
                        showLabels = showLabels,
                        onLaunch = { launchApp(context, app); query = "" },
                    )
                }
            }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("Готово") } },
            title = { Text("Налаштування") },
            text = {
                Column {
                    Text("Розмір іконок: ${iconDp.toInt()} dp")
                    Slider(
                        value = iconDp,
                        onValueChange = { iconDp = it },
                        valueRange = MIN_ICON_DP..MAX_ICON_DP,
                    )
                    Text("Заокруглення: ${cornerPercent.toInt()}%")
                    Slider(
                        value = cornerPercent,
                        onValueChange = { cornerPercent = it },
                        valueRange = 0f..50f,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Підписи під іконками")
                        Switch(checked = showLabels, onCheckedChange = { showLabels = it })
                    }
                    Text(
                        "Підказка: розмір також можна міняти щипком двома пальцями на головному екрані.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppItem(
    app: AppEntry,
    iconDp: Float,
    cornerPercent: Float,
    showLabels: Boolean,
    onLaunch: () -> Unit,
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .combinedClickable(onClick = onLaunch, onLongClick = { menu = true })
            .padding(vertical = 8.dp, horizontal = 2.dp),
    ) {
        Image(
            bitmap = app.icon,
            contentDescription = app.label,
            modifier = Modifier
                .size(iconDp.dp)
                .clip(RoundedCornerShape(percent = cornerPercent.toInt())),
        )
        if (showLabels) {
            Text(
                text = app.label,
                color = Color.White,
                fontSize = (iconDp / 5f).coerceIn(10f, 14f).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = TextStyle(shadow = Shadow(Color.Black, blurRadius = 6f)),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("Інформація про застосунок") },
                onClick = {
                    menu = false
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
            )
            DropdownMenuItem(
                text = { Text("Видалити") },
                onClick = {
                    menu = false
                    context.startActivity(
                        Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
            )
        }
    }
}

fun launchApp(context: Context, app: AppEntry) {
    val intent = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setClassName(app.packageName, app.activityName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    runCatching { context.startActivity(intent) }
}

fun loadApps(context: Context, cache: MutableMap<String, AppEntry>): List<AppEntry> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .filter { it.activityInfo.packageName != context.packageName }
        .map { ri ->
            val key = ri.activityInfo.packageName + "/" + ri.activityInfo.name
            cache.getOrPut(key) {
                AppEntry(
                    label = ri.loadLabel(pm).toString(),
                    packageName = ri.activityInfo.packageName,
                    activityName = ri.activityInfo.name,
                    icon = ri.loadIcon(pm).toBitmap(192, 192).asImageBitmap(),
                )
            }
        }
        .sortedBy { it.label.lowercase() }
}
