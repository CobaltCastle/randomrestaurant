package com.randomrestaurant.app

import android.content.Context
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/** What we know about the picked restaurant's hours. */
sealed interface HoursState {
    data object NotConfigured : HoursState
    data object Loading : HoursState
    data class Loaded(val details: PlaceDetails) : HoursState
    data object NotFound : HoursState
    data object Failed : HoursState
}

private const val LUCKY = "lucky"

@Composable
fun PickerScreen(
    data: AppData,
    places: PlacesClient,
    onOpenSettings: () -> Unit,
) {
    val categories = data.categories
    val filterOpen = places.isConfigured && data.onlyPickOpen
    val scope = rememberCoroutineScope()

    var tab by rememberSaveable { mutableStateOf(0) }
    var pickedCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedName by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedPlaceId by rememberSaveable { mutableStateOf<String?>(null) }
    // Shown instead of a pick, e.g. when nothing is open, or under it as a warning.
    var notice by rememberSaveable { mutableStateOf<String?>(null) }
    // True from the tap until the pick lands; more taps are ignored meanwhile.
    var busy by remember { mutableStateOf(false) }
    // The name flicking past during the shuffle, before the pick lands.
    var shuffleName by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val view = LocalView.current
    val scrollState = rememberScrollState()
    // The last pick for each button, so the same place never comes up twice in a row.
    val lastPicks = remember { mutableStateMapOf<String, String>() }
    var picks by remember { mutableStateOf(0) }
    val lookups = remember { mutableStateMapOf<String, HoursState>() }

    val location = categories.firstOrNull { it.id == pickedCategoryId }
    val restaurant = location?.restaurants?.firstOrNull { it.name == pickedName && it.placeId == pickedPlaceId }
        ?: pickedName?.takeIf { location != null }?.let { Restaurant(it, placeId = pickedPlaceId) }
    val lookupKey = if (restaurant != null && location != null) {
        restaurant.placeId ?: searchQuery(restaurant.name, location.searchArea)
    } else null

    LaunchedEffect(lookupKey, picks) {
        if (restaurant == null || location == null || lookupKey == null) return@LaunchedEffect
        if (!places.isConfigured) {
            lookups[lookupKey] = HoursState.NotConfigured
            return@LaunchedEffect
        }
        // Hours already on screen stay there while checking that they're still current.
        if (lookups[lookupKey] !is HoursState.Loaded) lookups[lookupKey] = HoursState.Loading
        lookups[lookupKey] = try {
            places.lookUp(restaurant, location.searchArea)
                ?.let { HoursState.Loaded(it) } ?: HoursState.NotFound
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            HoursState.Failed
        }
    }
    val hours = lookupKey?.let { lookups[it] }
    val address = (hours as? HoursState.Loaded)?.details?.address ?: restaurant?.address

    fun select(poolKey: String, entry: Entry) {
        lastPicks[poolKey] = entry.key
        picks++
        pickedCategoryId = entry.category.id
        pickedName = entry.restaurant.name
        pickedPlaceId = entry.restaurant.placeId
    }

    /** The first of [entries], in random order, that's open or opens soon; null if none is. */
    suspend fun findOpen(entries: List<Entry>, last: Int?): Int? =
        // Places Google has no hours for count as open, since we can't tell.
        pickOrder(entries.size, last).firstOrNull { i ->
            val entry = entries[i]
            val details = places.lookUp(entry.restaurant, entry.category.searchArea)
            val periods = details?.periods
            periods == null ||
                isOpenWithin(periods, nowMinuteOfWeek(details.utcOffsetMinutes), data.openWithinMinutes)
        }

    /** Picks a random restaurant from [entries] for the button identified by [poolKey]. */
    fun pick(poolKey: String, label: String, entries: List<Entry>) {
        if (entries.isEmpty() || busy) return
        busy = true
        notice = null
        val last = entries.indexOfFirst { it.key == lastPicks[poolKey] }.takeIf { it >= 0 }
        val names = entries.map { it.restaurant.name }.distinct()
        val shuffles = names.size > 1 && animationsEnabled(context)
        var nameIndex: Int? = null
        fun showNextName() {
            nameIndex = pickIndex(names.size, nameIndex).also { shuffleName = names[it] }
        }
        scope.launch {
            // The result is at the top, which may be scrolled away.
            launch { scrollState.animateScrollTo(0) }
            try {
                val spinner = if (shuffles) launch {
                    while (true) {
                        showNextName()
                        delay(SHUFFLE_MILLIS)
                    }
                } else null
                var warning: String? = null
                val chosen = if (!filterOpen) {
                    pickIndex(entries.size, last)
                } else {
                    try {
                        findOpen(entries, last)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        warning = "Couldn't check opening hours, so this place might be closed."
                        pickIndex(entries.size, last)
                    }
                }
                spinner?.cancelAndJoin()
                if (chosen == null) {
                    pickedCategoryId = null
                    pickedName = null
                    pickedPlaceId = null
                    notice = "Nothing in $label is open now or opening in the next " +
                        "${data.openWithinMinutes} minutes."
                } else {
                    if (shuffles) SLOWING_MILLIS.forEach {
                        showNextName()
                        delay(it)
                    }
                    select(poolKey, entries[chosen])
                    notice = warning
                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                }
            } finally {
                shuffleName = null
                busy = false
            }
        }
    }

    val visibleCategories = categories.filter { !it.hidden }
    val allVisible = visibleEntries(categories)
    val cuisines = cuisineGroups(categories)

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillSwitch(
                    options = listOf("Location", "Cuisine"),
                    selected = tab,
                    onSelect = { tab = it },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "Settings")
                }
            }
        },
        bottomBar = {
            // "I'm Feeling Lucky": any restaurant from any category that isn't hidden.
            if (allVisible.isNotEmpty()) {
                Button(
                    onClick = { pick(LUCKY, "your categories", allVisible) },
                    colors = luckyButtonColors(data),
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .heightIn(min = 60.dp),
                ) {
                    Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("I'm Feeling Lucky", style = MaterialTheme.typography.titleMedium)
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ResultCard(
                title = when {
                    busy -> shuffleName ?: "Picking…"
                    restaurant != null -> restaurant.name
                    notice != null -> "Nothing open"
                    else -> "Random Restaurants"
                },
                shuffling = busy,
                message = when {
                    busy -> if (filterOpen) "Checking who's open…" else "Shuffling…"
                    restaurant != null -> null
                    else -> notice
                        ?: if (tab == 0) "Can't decide? Pick a location below." else "Can't decide? Pick a cuisine below."
                },
            ) {
                if (!busy && restaurant != null && location != null) {
                    PickedDetails(restaurant, location, address, hours, notice, data.openWithinMinutes)
                }
            }

            Spacer(Modifier.height(16.dp))

            if (tab == 0) {
                if (visibleCategories.isEmpty()) {
                    Note(
                        if (categories.isEmpty()) "No categories yet. Tap settings to add one."
                        else "All categories are hidden. Tap settings to show one."
                    )
                }
                TileGrid(visibleCategories) { category, modifier ->
                    val entries = category.restaurants.map { Entry(category, it) }
                    PickTile(
                        label = category.name,
                        count = entries.size,
                        colors = buttonColors(category.buttonColor, category.textColor),
                        onClick = { pick("category:${category.id}", category.name, entries) },
                        modifier = modifier,
                    ) {
                        Icon(Icons.Filled.Place, contentDescription = null, modifier = Modifier.size(24.dp))
                    }
                }
            } else {
                if (cuisines.isEmpty()) {
                    Note(
                        if (allVisible.isEmpty()) "No restaurants yet. Tap settings to add some."
                        else "No cuisines yet. In settings, tap a restaurant to set its cuisine."
                    )
                }
                TileGrid(cuisines) { group, modifier ->
                    val style = data.cuisineColors[cuisineKey(group.name)]
                    PickTile(
                        label = group.name,
                        count = group.entries.size,
                        colors = buttonColors(style?.buttonColor, style?.textColor),
                        onClick = { pick("cuisine:${cuisineKey(group.name)}", group.name, group.entries) },
                        modifier = modifier,
                    ) {
                        CuisineIcon(group.name)
                    }
                }
                val withoutCuisine = allVisible.count { it.restaurant.cuisine.isNullOrBlank() }
                if (cuisines.isNotEmpty() && withoutCuisine > 0) {
                    Spacer(Modifier.height(12.dp))
                    Note(
                        "$withoutCuisine ${if (withoutCuisine == 1) "restaurant has" else "restaurants have"} " +
                            "no cuisine yet, so ${if (withoutCuisine == 1) "it's" else "they're"} only under Location."
                    )
                }
            }
            if (filterOpen && allVisible.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Note("Only picking places open now or within ${data.openWithinMinutes} minutes")
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** How long each name shows while shuffling, then while slowing down before the pick lands. */
private const val SHUFFLE_MILLIS = 70L
private val SLOWING_MILLIS = listOf(70L, 70L, 80L, 95L, 115L, 140L, 175L)

/** False when the person turned animations off in the phone's accessibility settings. */
private fun animationsEnabled(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

/** A pill with one option highlighted, for switching what the screen shows. */
@Composable
private fun PillSwitch(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(4.dp)
            .selectableGroup(),
    ) {
        options.forEachIndexed { i, option ->
            val isSelected = i == selected
            val background by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0f),
                label = "pill",
            )
            val textColor by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                label = "pill text",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(background)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(i) }),
            ) {
                Text(option, style = MaterialTheme.typography.titleSmall, color = textColor)
            }
        }
    }
}

/** The big card with the pick. [message] is the line under the title, if any. */
@Composable
private fun ResultCard(
    title: String,
    shuffling: Boolean,
    message: String?,
    details: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .animateContentSize()
                .heightIn(min = 184.dp)
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AnimatedContent(
                targetState = title to shuffling,
                transitionSpec = {
                    val transform = if (targetState.second) {
                        (slideInVertically(tween(60)) { it / 2 } + fadeIn(tween(60))) togetherWith
                            (slideOutVertically(tween(60)) { -it / 2 } + fadeOut(tween(60)))
                    } else {
                        (fadeIn() + scaleIn(spring(dampingRatio = 0.5f), initialScale = 0.8f)) togetherWith
                            fadeOut(tween(60))
                    }
                    transform using SizeTransform(clip = false)
                },
                contentAlignment = Alignment.Center,
                // Screen readers hear the result, not every name flicking past.
                modifier = if (shuffling) Modifier.clearAndSetSemantics { }
                else Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                label = "result",
            ) { (text, moving) ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.displaySmall,
                    color = if (moving) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = if (moving) 1 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (message != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            details()
        }
    }
}

/** Lays [items] out two to a row, each row as tall as its tallest tile. */
@Composable
private fun <T> TileGrid(items: List<T>, tile: @Composable (item: T, modifier: Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                row.forEach { tile(it, Modifier.weight(1f).fillMaxHeight()) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PickTile(
    label: String,
    count: Int,
    colors: ButtonColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    val enabled = count > 0
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.large,
        color = if (enabled) colors.containerColor else colors.disabledContainerColor,
        contentColor = if (enabled) colors.contentColor else colors.disabledContentColor,
        modifier = modifier.semantics { role = Role.Button },
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 72.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    label,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when (count) {
                        0 -> "No restaurants"
                        1 -> "1 restaurant"
                        else -> "$count restaurants"
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/** An emoji that fits the cuisine, or a fork and knife. */
@Composable
private fun CuisineIcon(cuisine: String) {
    val emoji = cuisineEmoji(cuisine)
    if (emoji != null) {
        Text(emoji, fontSize = 24.sp, modifier = Modifier.clearAndSetSemantics { })
    } else {
        Icon(painterResource(R.drawable.ic_restaurant), contentDescription = null, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun Chip(text: String, container: Color, content: Color) {
    Surface(shape = CircleShape, color = container, contentColor = content) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PickedDetails(
    restaurant: Restaurant,
    location: Category,
    address: String?,
    hours: HoursState?,
    notice: String?,
    openWithinMinutes: Int,
) {
    val context = LocalContext.current
    val details = (hours as? HoursState.Loaded)?.details
    val placeId = restaurant.placeId ?: details?.placeId
    val where = restaurant.address ?: location.searchArea
    val cuisine = restaurant.cuisine?.trim()?.takeIf { it.isNotEmpty() }
    val periods = details?.periods

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (cuisine != null || periods != null) {
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val scheme = MaterialTheme.colorScheme
                if (cuisine != null) {
                    Chip(
                        listOfNotNull(cuisineEmoji(cuisine), cuisine).joinToString(" "),
                        scheme.surfaceContainerHighest,
                        scheme.onSurface,
                    )
                }
                if (periods != null) {
                    val now = nowMinuteOfWeek(details.utcOffsetMinutes)
                    when {
                        isOpenWithin(periods, now, 0) ->
                            Chip("Open now", scheme.secondaryContainer, scheme.onSecondaryContainer)
                        isOpenWithin(periods, now, openWithinMinutes) ->
                            Chip("Opens within $openWithinMinutes minutes", scheme.tertiaryContainer, scheme.onTertiaryContainer)
                        else -> Chip("Closed now", scheme.errorContainer, scheme.onErrorContainer)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            listOfNotNull(location.name, address).joinToString("\n"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (notice != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                notice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(20.dp))
        // With large text the buttons go on separate lines.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = { openUrl(context, directionsUrl(restaurant.name, where, placeId)) },
                colors = buttonColors(null, null),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
                Icon(Icons.Filled.Place, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Directions", maxLines = 1, softWrap = false)
            }
            FilledTonalButton(
                onClick = { openUrl(context, menuUrl(restaurant.name, location.searchArea)) },
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
                Icon(
                    painterResource(R.drawable.ic_restaurant),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Menu", maxLines = 1, softWrap = false)
            }
        }
        Spacer(Modifier.height(12.dp))
        when (hours) {
            null, HoursState.Loading -> CircularProgressIndicator(modifier = Modifier.size(28.dp))
            HoursState.NotConfigured -> Note("Add a Google Places API key to see hours here.")
            HoursState.NotFound -> Note("Google didn't find this restaurant.")
            HoursState.Failed -> Note("Couldn't load hours. Check your connection.")
            is HoursState.Loaded -> {
                val days = hours.details.weeklyHours
                if (days.isEmpty()) Note("Google doesn't list hours for this restaurant.")
                else Hours(days, stateKey = "${location.id}|${restaurant.placeId ?: restaurant.name}")
            }
        }
    }
}

/** Today's hours; tapping shows the whole week. [days] starts on Monday. */
@Composable
private fun Hours(days: List<String>, stateKey: String) {
    var expanded by rememberSaveable(stateKey) { mutableStateOf(false) }
    // Google lists Monday first; DayOfWeek.value is 1 for Monday.
    val today = LocalDate.now().dayOfWeek.value - 1
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClickLabel = if (expanded) "Show only today" else "Show the whole week") { expanded = !expanded }
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Today", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.width(12.dp))
            Text(
                days.getOrNull(today)?.let { splitDayHours(it).second }.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded) {
            Spacer(Modifier.height(4.dp))
            days.forEachIndexed { i, line ->
                val (day, open) = splitDayHours(line)
                val weight = if (i == today) FontWeight.Bold else FontWeight.Normal
                Row(modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(day, style = MaterialTheme.typography.bodyMedium, fontWeight = weight)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        open,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = weight,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
fun Note(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}
