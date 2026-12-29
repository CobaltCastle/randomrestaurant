package com.randomrestaurant.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always dark, so the system bars always get light icons.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val folder = DocumentsFolder(applicationContext)
        val prefs = getSharedPreferences("restaurants", MODE_PRIVATE)
        // Older versions kept their categories in shared preferences.
        val store = AppStore(filesDir, noBackupFilesDir, folder) { prefs.getString("categories", null) }
        val cache = HoursCache(folder, File(filesDir, HOURS_FILE))
        val places = PlacesClient(BuildConfig.PLACES_API_KEY, cache)
        setContent {
            RandomRestaurantTheme {
                RandomRestaurantApp(store, folder, cache, places)
            }
        }
    }
}

/** Questions about the saved file that the app asks when it opens. */
private enum class Question { ALLOW_ACCESS, LOAD_FILE, WHICH_DATA }

/** Opens the system file picker in the app's Documents folder. */
private class OpenJsonFile : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input)
            .putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsFolder.pickerStart)
}

private val JSON_TYPES = arrayOf("application/json", "application/octet-stream", "text/plain")

@Composable
fun RandomRestaurantApp(store: AppStore, folder: DocumentsFolder, cache: HoursCache, places: PlacesClient) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saveLock = remember { Mutex() }
    var data by remember { mutableStateOf(store.load()) }
    var connected by remember { mutableStateOf(store.isConnected) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var question by remember { mutableStateOf<Question?>(null) }
    // The restaurants in the shared folder, when they differ from the app's.
    var savedData by remember { mutableStateOf<AppData?>(null) }
    // True when a file was just loaded, so it should replace the one in the shared folder.
    var replaceSaved by rememberSaveable { mutableStateOf(false) }
    var warned by remember { mutableStateOf(false) }

    /**
     * Finds the file in the shared folder and saves there from now on, asking the person
     * when needed. With [ask] false, things they already put off aren't asked again.
     */
    suspend fun connect(ask: Boolean) {
        val (result, declined) = withContext(Dispatchers.IO) {
            saveLock.withLock { store.connect(data, replaceSaved) to store.declined }
        }
        connected = result is Connection.Connected
        when (result) {
            is Connection.Connected -> {
                replaceSaved = false
                question = null
                result.loaded?.let {
                    data = it
                    toast(context, "Loaded your restaurants from Documents/${DocumentsFolder.FOLDER}")
                }
            }
            Connection.NeedsAccess -> if (ask || !declined) question = Question.ALLOW_ACCESS
            Connection.NothingSaved -> question = Question.LOAD_FILE
            is Connection.Conflict -> if (ask || !declined) {
                savedData = result.saved
                question = Question.WHICH_DATA
            }
        }
    }

    LaunchedEffect(Unit) { connect(ask = false) }

    fun change(updated: AppData) {
        data = updated
        scope.launch {
            val ok = withContext(Dispatchers.IO) { saveLock.withLock { store.save(updated) } }
            connected = ok && store.isConnected
            if (!ok) {
                if (!warned) toast(context, "Couldn't save to your Documents folder. Check Saved file in settings.")
                warned = true
            }
        }
    }

    /** Stops asking about the shared folder; settings still offers it. */
    fun decline() {
        store.declined = true
        question = null
    }

    val pickFolder = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            if (folder.useFolder(uri)) {
                cache.reload()
                scope.launch { connect(ask = true) }
            } else {
                toast(context, "Please pick the ${DocumentsFolder.FOLDER} folder inside Documents")
            }
        }
    }
    val askPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cache.reload()
            scope.launch { connect(ask = true) }
        } else {
            toast(context, "Storage access is off. You can allow it in the phone's settings for this app.")
        }
    }
    fun allowAccess() {
        if (DocumentsFolder.needsPermission) askPermission.launch(DocumentsFolder.PERMISSION)
        else pickFolder.launch(DocumentsFolder.pickerStart)
    }

    val importFile = rememberLauncherForActivityResult(OpenJsonFile()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val imported = withContext(Dispatchers.IO) {
                runCatching {
                    val json = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                    decodeAppData(json).also { saveLock.withLock { store.save(it) } }
                }
            }
            imported
                .onSuccess {
                    data = it
                    question = null
                    toast(context, "Loaded your restaurants from the file")
                    replaceSaved = true
                    connect(ask = true)
                }
                .onFailure { toast(context, "That file couldn't be read as a Random Restaurant file") }
        }
    }

    when (question) {
        Question.ALLOW_ACCESS -> {
            // Someone new to this install may still want to load a file from elsewhere.
            val dismiss = {
                decline()
                if (data == defaultAppData) question = Question.LOAD_FILE
            }
            AlertDialog(
                onDismissRequest = dismiss,
                title = { Text("Use your Documents folder?") },
                text = {
                    Text(
                        "Your restaurants are kept in Documents/${DocumentsFolder.FOLDER}, so they're still there " +
                            "after a reinstall. " +
                            if (DocumentsFolder.needsPermission) {
                                "Android will ask you to allow access to files."
                            } else {
                                "Android needs your OK to open that folder: on the next screen, tap " +
                                    "\"Use this folder\", then \"Allow\"."
                            }
                    )
                },
                confirmButton = { TextButton(onClick = ::allowAccess) { Text("Continue") } },
                dismissButton = { TextButton(onClick = dismiss) { Text("Not now") } },
            )
        }
        Question.LOAD_FILE -> {
            val startFresh = {
                question = null
                scope.launch {
                    // Saves the starting data so this isn't asked again.
                    withContext(Dispatchers.IO) { saveLock.withLock { store.save(data) } }
                    connect(ask = false)
                }
                Unit
            }
            AlertDialog(
                onDismissRequest = startFresh,
                title = { Text("Load your restaurants?") },
                text = {
                    Text(
                        "There's no saved file in Documents/${DocumentsFolder.FOLDER} that the app can use. If you " +
                            "have one somewhere else, pick it to bring back your categories, restaurants and settings."
                    )
                },
                confirmButton = { TextButton(onClick = { importFile.launch(JSON_TYPES) }) { Text("Load from a file") } },
                dismissButton = { TextButton(onClick = startFresh) { Text("Start fresh") } },
            )
        }
        Question.WHICH_DATA -> AlertDialog(
            onDismissRequest = ::decline,
            title = { Text("Which restaurants do you want?") },
            text = {
                Text(
                    "The file in Documents/${DocumentsFolder.FOLDER} is different from what's in the app. " +
                        "The one you don't pick will be replaced.\n\n" +
                        "In the file: ${summary(savedData ?: defaultAppData)}\n" +
                        "In the app: ${summary(data)}"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    question = null
                    savedData?.let { saved ->
                        data = saved
                        scope.launch {
                            withContext(Dispatchers.IO) { saveLock.withLock { store.use(saved) } }
                            connected = true
                        }
                    }
                }) { Text("Use the file") }
            },
            dismissButton = {
                TextButton(onClick = {
                    question = null
                    replaceSaved = true
                    scope.launch { connect(ask = true) }
                }) { Text("Keep the app's") }
            },
        )
        null -> {}
    }

    if (showSettings) {
        BackHandler { showSettings = false }
        SettingsScreen(
            data = data,
            places = places,
            savesToDocuments = connected,
            onChange = ::change,
            onAllowDocuments = { scope.launch { connect(ask = true) } },
            onImport = { importFile.launch(JSON_TYPES) },
            onBack = { showSettings = false },
        )
    } else {
        PickerScreen(
            data = data,
            places = places,
            onOpenSettings = { showSettings = true },
        )
    }
}

/** e.g. "3 categories, 24 restaurants". */
private fun summary(data: AppData): String {
    fun count(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"
    return count(data.categories.size, "category", "categories") + ", " +
        count(data.categories.sumOf { it.restaurants.size }, "restaurant", "restaurants")
}

fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        toast(context, "No app can open this link")
    }
}
