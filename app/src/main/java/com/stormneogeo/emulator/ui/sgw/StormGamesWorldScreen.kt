package com.stormneogeo.emulator.ui.sgw

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Translate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.stormneogeo.emulator.R
import com.stormneogeo.emulator.data.RomRepository
import com.stormneogeo.emulator.model.ConsoleSystem
import com.stormneogeo.emulator.model.RomEntry
import com.stormneogeo.emulator.sgw.SgwApiClient
import com.stormneogeo.emulator.sgw.SgwCatalogSnapshot
import com.stormneogeo.emulator.sgw.SgwDownloadProgress
import com.stormneogeo.emulator.sgw.SgwEntryStatus
import com.stormneogeo.emulator.sgw.SgwGameEntry
import com.stormneogeo.emulator.sgw.SgwInstalledMeta
import com.stormneogeo.emulator.sgw.SgwPlatform
import com.stormneogeo.emulator.sgw.SgwReplaceResult
import com.stormneogeo.emulator.sgw.SgwUpdateCandidate
import com.stormneogeo.emulator.sgw.SgwUpdateReason
import com.stormneogeo.emulator.sgw.SgwVersionMatcher
import com.stormneogeo.emulator.ui.common.StormBottomBackBar
import com.stormneogeo.emulator.ui.common.StormBoxArtAspectRatio
import com.stormneogeo.emulator.ui.common.StormColorPill
import com.stormneogeo.emulator.ui.common.StormCoverPlatformPill
import com.stormneogeo.emulator.ui.common.StormDsDialogScaffold
import com.stormneogeo.emulator.ui.common.StormModalDialog
import com.stormneogeo.emulator.ui.common.StormPillPalette
import com.stormneogeo.emulator.ui.common.WatermelonRowSeparator
import com.stormneogeo.emulator.ui.common.bouncingClickable
import com.stormneogeo.emulator.ui.common.rememberStormPillPalette
import com.stormneogeo.emulator.ui.common.stormHorizontalSafePadding
import com.stormneogeo.emulator.ui.common.stormTopSystemBarPadding
import com.stormneogeo.emulator.ui.theme.Manrope
import com.stormneogeo.emulator.ui.theme.SpaceGrotesk
import com.stormneogeo.emulator.ui.theme.WatermelonMono
import com.stormneogeo.emulator.ui.theme.watermelon
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

private sealed interface SgwSourceFilter {
    data object All : SgwSourceFilter
    data object StormTeam : SgwSourceFilter
    data object Translations : SgwSourceFilter
    data object Installed : SgwSourceFilter
    data object OtherTeams : SgwSourceFilter
    data class Team(val teamName: String) : SgwSourceFilter
}

internal fun sgwSourceIconRes(sourceKey: String): Int = when (sourceKey.trim().lowercase(Locale.ROOT)) {
    "all" -> R.drawable.ic_src_all
    "storm_team", "storm team" -> R.drawable.ic_src_storm_team
    "translations" -> R.drawable.ic_cat_translations
    "installed" -> R.drawable.ic_src_installed
    else -> R.drawable.ic_src_other_team
}

private fun SgwSourceFilter.iconRes(): Int = when (this) {
    SgwSourceFilter.All -> R.drawable.ic_src_all
    SgwSourceFilter.StormTeam -> R.drawable.ic_src_storm_team
    SgwSourceFilter.Translations -> R.drawable.ic_cat_translations
    SgwSourceFilter.Installed -> R.drawable.ic_src_installed
    SgwSourceFilter.OtherTeams, is SgwSourceFilter.Team -> R.drawable.ic_src_other_team
}

private enum class SgwRegionFilter(val code: String?, val iconRes: Int) {
    ALL(null, R.drawable.ic_reg_all),
    US("US", R.drawable.ic_reg_usa),
    EU("EU", R.drawable.ic_reg_eur),
    JP("JP", R.drawable.ic_reg_jpn),
    WW("WW", R.drawable.ic_reg_ww),
    BR("BR", R.drawable.ic_reg_bra),
    KR("KR", R.drawable.ic_reg_kor),
}

internal fun sgwRegionIconRes(code: String?): Int = when (code?.trim()?.uppercase(Locale.ROOT)) {
    null, "", "ALL" -> R.drawable.ic_reg_all
    "US", "USA" -> R.drawable.ic_reg_usa
    "EU", "EUR" -> R.drawable.ic_reg_eur
    "JP", "JPN" -> R.drawable.ic_reg_jpn
    "BR", "BRA" -> R.drawable.ic_reg_bra
    "KR", "KOR" -> R.drawable.ic_reg_kor
    "WW", "WORLD" -> R.drawable.ic_reg_ww
    else -> R.drawable.ic_reg_ww
}

private enum class SgwSortMode(val labelRes: Int) {
    NAME_ASC(R.string.sgw_sort_name_asc),
    NAME_DESC(R.string.sgw_sort_name_desc),
    UPDATES_FIRST(R.string.sgw_sort_updates_first),
    INSTALLED_FIRST(R.string.sgw_sort_installed_first),
    TRANSLATIONS_FIRST(R.string.sgw_sort_translations_first),
    SIZE_DESC(R.string.sgw_sort_size_desc),
    SIZE_ASC(R.string.sgw_sort_size_asc),
}

private data class SgwDisplayItem(
    val key: String,
    val entry: SgwGameEntry,
    val installStatus: SgwEntryStatus,
    val updateCandidate: SgwUpdateCandidate?,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StormGamesWorldScreen(
    snapshot: SgwCatalogSnapshot,
    isLoading: Boolean,
    selectedTab: SgwStoreTab,
    searchQuery: String,
    downloadProgress: SgwDownloadProgress?,
    isBusy: Boolean = downloadProgress != null,
    highlightedRomUri: String? = null,
    lastReplaceResult: SgwReplaceResult?,
    installedRoms: List<RomEntry> = emptyList(),
    installedMetaByUri: Map<String, SgwInstalledMeta> = emptyMap(),
    coverFilesByKey: Map<String, File?> = emptyMap(),
    onResolveCover: (SgwGameEntry) -> Unit = {},
    onBack: () -> Unit,
    onSelectTab: (SgwStoreTab) -> Unit,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onDownloadEntry: (SgwGameEntry) -> Unit,
    onUpdateRom: (SgwUpdateCandidate) -> Unit,
    onCancelDownload: () -> Unit,
    onDismissResult: () -> Unit,
    tvBackgroundActive: Boolean = false,
) {
    val colors = watermelon
    val pills = rememberStormPillPalette()
    val context = LocalContext.current
    val sgwImageLoader = remember(context) {
        ImageLoader.Builder(context)
            .okHttpClient(SgwApiClient.imageHttpClient)
            .crossfade(true)
            .build()
    }

    var statusFilter by remember { mutableStateOf<SgwSourceFilter>(SgwSourceFilter.All) }
    var regionFilter by remember { mutableStateOf(SgwRegionFilter.ALL) }
    var sortMode by remember { mutableStateOf(SgwSortMode.NAME_ASC) }
    var showSortDialog by remember { mutableStateOf(false) }
    var selectedItemKey by remember { mutableStateOf<String?>(null) }

    val refreshRotation by if (isLoading) {
        rememberInfiniteTransition(label = "sgw_refresh_spin").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "sgw_refresh_rot",
        )
    } else {
        remember { mutableStateOf(0f) }
    }

    val allCatalogEntries = remember(snapshot) {
        val seen = HashSet<String>(snapshot.allMainGames.size + snapshot.translations.size)
        val combined = ArrayList<SgwGameEntry>(snapshot.allMainGames.size + snapshot.translations.size)
        for (entry in snapshot.allMainGames) {
            val k = "${entry.platform.name}|${entry.id}|${entry.translationReleaseId ?: 0}"
            if (seen.add(k)) combined.add(entry)
        }
        for (entry in snapshot.translations) {
            val k = "${entry.platform.name}|${entry.id}|${entry.translationReleaseId ?: 0}"
            if (seen.add(k)) combined.add(entry)
        }
        combined
    }
    val totalCatalogCount = snapshot.gbGames.size + snapshot.gbcGames.size + snapshot.gbaGames.size + snapshot.pokemonMiniGames.size
    val q = searchQuery.trim().lowercase(Locale.ROOT)

    val rawItemsForTab = remember(snapshot, allCatalogEntries, selectedTab, installedRoms, installedMetaByUri) {
        when (selectedTab) {
            SgwStoreTab.UPDATES -> snapshot.updates
                .distinctBy { upd ->
                    val r = upd.remoteEntry
                    val tr = SgwVersionMatcher.isTranslatedCatalogEntry(r)
                    "${r.platform.name}|${if (r.id > 0) r.id else r.normalizedTitle}|$tr|${if (tr) r.translationReleaseId ?: 0 else 0}"
                }
                .map { upd ->
                    SgwDisplayItem(
                        key = "upd_${upd.remoteEntry.entryKey}",
                        entry = upd.remoteEntry,
                        installStatus = SgwEntryStatus.UPDATE_AVAILABLE,
                        updateCandidate = upd,
                    )
                }
            else -> {
                val list = when (selectedTab) {
                    SgwStoreTab.ALL -> allCatalogEntries
                    SgwStoreTab.GB -> snapshot.gbGames
                    SgwStoreTab.GBC -> snapshot.gbcGames
                    SgwStoreTab.GBA -> snapshot.gbaGames
                    SgwStoreTab.POKEMON_MINI -> snapshot.pokemonMiniGames
                    SgwStoreTab.TRANSLATIONS -> snapshot.translations
                    SgwStoreTab.UPDATES -> emptyList()
                }
                list.map { entry ->
                    val upd = SgwVersionMatcher.findMatchingUpdate(entry, snapshot.updates)
                    val st = SgwVersionMatcher.evaluateEntryStatus(entry, installedRoms, installedMetaByUri, snapshot.updates)
                    SgwDisplayItem(
                        key = entry.entryKey,
                        entry = entry,
                        installStatus = st,
                        updateCandidate = upd,
                    )
                }
            }
        }
    }

    val filteredAndSortedItems = remember(rawItemsForTab, q, statusFilter, regionFilter, sortMode, selectedTab) {
        val filtered = rawItemsForTab.filter { item ->
            val e = item.entry
            val queryOk = q.isBlank() ||
                e.title.lowercase(Locale.ROOT).contains(q) ||
                (e.translatorTeam?.lowercase(Locale.ROOT)?.contains(q) == true) ||
                (e.codeName?.lowercase(Locale.ROOT)?.contains(q) == true) ||
                (e.serialId?.lowercase(Locale.ROOT)?.contains(q) == true) ||
                e.regions.any { it.lowercase(Locale.ROOT).contains(q) }
            if (!queryOk) return@filter false

            val statusOk = when (val flt = statusFilter) {
                SgwSourceFilter.All -> true
                SgwSourceFilter.StormTeam -> e.isStormTeam
                SgwSourceFilter.Translations -> e.hasTranslation
                SgwSourceFilter.Installed -> item.installStatus == SgwEntryStatus.INSTALLED ||
                    item.installStatus == SgwEntryStatus.UPDATE_AVAILABLE
                SgwSourceFilter.OtherTeams -> !e.isStormTeam && !e.translatorTeam.isNullOrBlank()
                is SgwSourceFilter.Team -> !e.isStormTeam &&
                    e.translatorTeam?.trim().equals(flt.teamName, ignoreCase = true)
            }
            if (!statusOk) return@filter false

            val regionOk = when (val targetReg = regionFilter.code) {
                null -> true
                else -> SgwVersionMatcher.normalizeRegions(e.regions).any { it.equals(targetReg, ignoreCase = true) }
            }
            regionOk
        }

        when (sortMode) {
            SgwSortMode.NAME_ASC -> filtered.sortedBy { it.entry.title.lowercase(Locale.ROOT) }
            SgwSortMode.NAME_DESC -> filtered.sortedByDescending { it.entry.title.lowercase(Locale.ROOT) }
            SgwSortMode.UPDATES_FIRST -> filtered.sortedWith(
                compareByDescending<SgwDisplayItem> { it.installStatus == SgwEntryStatus.UPDATE_AVAILABLE }
                    .thenByDescending { it.installStatus == SgwEntryStatus.INSTALLED }
                    .thenBy { it.entry.title.lowercase(Locale.ROOT) }
            )
            SgwSortMode.INSTALLED_FIRST -> filtered.sortedWith(
                compareBy<SgwDisplayItem> {
                    when (it.installStatus) {
                        SgwEntryStatus.UPDATE_AVAILABLE -> 0
                        SgwEntryStatus.INSTALLED -> 1
                        SgwEntryStatus.NOT_INSTALLED -> 2
                    }
                }.thenBy { it.entry.title.lowercase(Locale.ROOT) }
            )
            SgwSortMode.TRANSLATIONS_FIRST -> filtered.sortedWith(
                compareByDescending<SgwDisplayItem> { it.entry.isStormTeam }
                    .thenByDescending { it.entry.hasTranslation }
                    .thenBy { it.entry.title.lowercase(Locale.ROOT) }
            )
            SgwSortMode.SIZE_DESC -> filtered.sortedWith(
                compareByDescending<SgwDisplayItem> { it.entry.fileSizeBytes }
                    .thenBy { it.entry.title.lowercase(Locale.ROOT) }
            )
            SgwSortMode.SIZE_ASC -> filtered.sortedWith(
                compareBy<SgwDisplayItem> {
                    if (it.entry.fileSizeBytes > 0L) it.entry.fileSizeBytes else Long.MAX_VALUE
                }.thenBy { it.entry.title.lowercase(Locale.ROOT) }
            )
        }
    }

    val selectedItem = remember(filteredAndSortedItems, selectedItemKey) {
        filteredAndSortedItems.firstOrNull { it.key == selectedItemKey }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(selectedTab, highlightedRomUri, filteredAndSortedItems) {
        if (selectedTab == SgwStoreTab.UPDATES && !highlightedRomUri.isNullOrBlank()) {
            val idx = filteredAndSortedItems.indexOfFirst { it.updateCandidate?.localRom?.uriString == highlightedRomUri }
            if (idx >= 0) {
                selectedItemKey = filteredAndSortedItems[idx].key
                listState.animateScrollToItem(idx)
            }
        }
    }

    val hasActiveFilter = statusFilter != SgwSourceFilter.All ||
        regionFilter != SgwRegionFilter.ALL ||
        searchQuery.isNotBlank() ||
        sortMode != SgwSortMode.NAME_ASC

    val onResetFilters: () -> Unit = {
        statusFilter = SgwSourceFilter.All
        regionFilter = SgwRegionFilter.ALL
        sortMode = SgwSortMode.NAME_ASC
        onSearchChange("")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (tvBackgroundActive) Color.Transparent else colors.bg),
    ) {
        // 1. Top Header Bar (100% STORM NEOGEO header style + guaranteed system bar / cutout padding)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .stormTopSystemBarPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .stormHorizontalSafePadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.line, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudDownload,
                        contentDescription = null,
                        tint = colors.green,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sgw_store_title),
                        color = colors.text,
                        fontFamily = Manrope,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitleText = when {
                        downloadProgress != null -> {
                            val pct = if (downloadProgress.totalBytes > 0L) {
                                ((downloadProgress.downloadedBytes * 100L) / downloadProgress.totalBytes)
                                    .toInt().coerceIn(0, 100)
                            } else null
                            if (pct != null) {
                                "${downloadProgress.statusText}: $pct% (${downloadProgress.title})"
                            } else {
                                "${downloadProgress.statusText}: ${downloadProgress.title}"
                            }
                        }
                        totalCatalogCount > 0 -> stringResource(
                            R.string.sgw_catalog_count_summary,
                            totalCatalogCount,
                            snapshot.gbGames.size,
                            snapshot.gbcGames.size,
                            snapshot.gbaGames.size,
                        )
                        else -> stringResource(R.string.sgw_store_subtitle)
                    }
                    Text(
                        text = subtitleText,
                        color = if (downloadProgress != null) colors.green else colors.text2,
                        fontFamily = Manrope,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.line, RoundedCornerShape(10.dp))
                        .bouncingClickable(enabled = !isLoading, onClick = onRefresh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.retry),
                        tint = if (isLoading) colors.green else colors.text,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = if (isLoading) refreshRotation else 0f },
                    )
                }
            }
            WatermelonRowSeparator()
        }

        // 2. Main Interactive Area
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .stormHorizontalSafePadding(),
        ) {
            // Search Box (STORM NEOGEO exact style)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 7.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = colors.green,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.sgw_search_hint),
                            color = colors.text3,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        singleLine = true,
                        textStyle = TextStyle(color = colors.text, fontSize = 13.sp),
                        cursorBrush = SolidColor(colors.green),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = null,
                        tint = colors.text3,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onSearchChange("") },
                    )
                }
            }

            // Platform Dropdown (with left icons) + Translations & Updates pills
            val allPlatLabel = stringResource(R.string.filter_all_platforms)
            val gbLabel = stringResource(R.string.sgw_tab_gb)
            val gbcLabel = stringResource(R.string.sgw_tab_gbc)
            val gbaLabel = stringResource(R.string.sgw_tab_gba)
            val pmLabel = stringResource(R.string.sgw_tab_neogeo_family)
            val platformDropdownItems = remember(
                allPlatLabel, gbLabel, gbcLabel, gbaLabel, pmLabel,
                allCatalogEntries.size, snapshot.gbGames.size, snapshot.gbcGames.size,
                snapshot.gbaGames.size, snapshot.pokemonMiniGames.size,
            ) {
                listOf(
                    com.stormneogeo.emulator.ui.common.StormDropdownItem(
                        value = SgwStoreTab.ALL,
                        label = allPlatLabel,
                        iconRes = R.drawable.ic_plat_all,
                        badge = "${allCatalogEntries.size}",
                    ),
                    com.stormneogeo.emulator.ui.common.StormDropdownItem(
                        value = SgwStoreTab.GB,
                        label = gbLabel,
                        iconRes = R.drawable.ic_plat_gb,
                        badge = "${snapshot.gbGames.size}",
                    ),
                    com.stormneogeo.emulator.ui.common.StormDropdownItem(
                        value = SgwStoreTab.GBC,
                        label = gbcLabel,
                        iconRes = R.drawable.ic_plat_gbc,
                        badge = "${snapshot.gbcGames.size}",
                    ),
                    com.stormneogeo.emulator.ui.common.StormDropdownItem(
                        value = SgwStoreTab.GBA,
                        label = gbaLabel,
                        iconRes = R.drawable.ic_plat_gba,
                        badge = "${snapshot.gbaGames.size}",
                    ),
                    com.stormneogeo.emulator.ui.common.StormDropdownItem(
                        value = SgwStoreTab.POKEMON_MINI,
                        label = pmLabel,
                        iconRes = R.drawable.ic_plat_neogeo_family,
                        badge = "${snapshot.pokemonMiniGames.size}",
                    ),
                )
            }
            val dropdownSelectedTab = if (selectedTab in listOf(SgwStoreTab.ALL, SgwStoreTab.GB, SgwStoreTab.GBC, SgwStoreTab.GBA, SgwStoreTab.POKEMON_MINI)) {
                selectedTab
            } else {
                SgwStoreTab.ALL
            }
            val sectionTabs = listOf(
                SgwStoreTab.TRANSLATIONS to "${stringResource(R.string.sgw_tab_translations)} (${snapshot.translations.size})",
                SgwStoreTab.UPDATES to stringResource(R.string.sgw_tab_updates, snapshot.updates.size),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.stormneogeo.emulator.ui.common.StormIconDropdown(
                    items = platformDropdownItems,
                    selectedValue = dropdownSelectedTab,
                    onSelect = { tab ->
                        selectedItemKey = null
                        onSelectTab(tab)
                    },
                    modifier = Modifier.weight(1f),
                    compact = true,
                )
                sectionTabs.forEach { (tab, label) ->
                    val selected = selectedTab == tab
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) colors.red else colors.surface)
                            .border(1.dp, if (selected) colors.green else colors.line, RoundedCornerShape(10.dp))
                            .clickable {
                                selectedItemKey = null
                                onSelectTab(tab)
                            }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color.White else colors.text2,
                            fontFamily = Manrope,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // SGW Source/Team Dropdown + Region Dropdown with Bespoke Nano Banana 3 Icons
            val srcAllLabel = stringResource(R.string.sgw_filter_all)
            val srcTransLabel = stringResource(R.string.sgw_filter_translations)
            val srcInstalledLabel = stringResource(R.string.sgw_filter_installed)
            val srcOtherTeamsLabel = stringResource(R.string.sgw_filter_other_teams)
            val dynamicOtherTeams = remember(rawItemsForTab) {
                rawItemsForTab.asSequence()
                    .map { it.entry }
                    .filter { !it.isStormTeam && !it.translatorTeam.isNullOrBlank() }
                    .map { it.translatorTeam!!.trim() }
                    .filter { !it.equals("STORM TEAM", ignoreCase = true) }
                    .distinctBy { it.lowercase(Locale.ROOT) }
                    .sortedBy { it.lowercase(Locale.ROOT) }
                    .toList()
            }
            val sourceDropdownItems = remember(srcAllLabel, srcTransLabel, srcInstalledLabel, srcOtherTeamsLabel, dynamicOtherTeams) {
                buildList {
                    add(
                        com.stormneogeo.emulator.ui.common.StormDropdownItem<SgwSourceFilter>(
                            value = SgwSourceFilter.All,
                            label = srcAllLabel,
                            iconRes = SgwSourceFilter.All.iconRes(),
                        ),
                    )
                    add(
                        com.stormneogeo.emulator.ui.common.StormDropdownItem<SgwSourceFilter>(
                            value = SgwSourceFilter.StormTeam,
                            label = "STORM TEAM",
                            iconRes = SgwSourceFilter.StormTeam.iconRes(),
                        ),
                    )
                    add(
                        com.stormneogeo.emulator.ui.common.StormDropdownItem<SgwSourceFilter>(
                            value = SgwSourceFilter.Translations,
                            label = srcTransLabel,
                            iconRes = SgwSourceFilter.Translations.iconRes(),
                        ),
                    )
                    add(
                        com.stormneogeo.emulator.ui.common.StormDropdownItem<SgwSourceFilter>(
                            value = SgwSourceFilter.Installed,
                            label = srcInstalledLabel,
                            iconRes = SgwSourceFilter.Installed.iconRes(),
                        ),
                    )
                    add(
                        com.stormneogeo.emulator.ui.common.StormDropdownItem<SgwSourceFilter>(
                            value = SgwSourceFilter.OtherTeams,
                            label = srcOtherTeamsLabel,
                            iconRes = SgwSourceFilter.OtherTeams.iconRes(),
                        ),
                    )
                    dynamicOtherTeams.forEach { team ->
                        val teamFilter = SgwSourceFilter.Team(team)
                        add(
                            com.stormneogeo.emulator.ui.common.StormDropdownItem<SgwSourceFilter>(
                                value = teamFilter,
                                label = team,
                                iconRes = teamFilter.iconRes(),
                            ),
                        )
                    }
                }
            }
            val regAllLabel = stringResource(R.string.sgw_filter_region_all)
            val regUsaLabel = stringResource(R.string.region_usa)
            val regEurLabel = stringResource(R.string.region_europe)
            val regJpnLabel = stringResource(R.string.region_japan)
            val regWwLabel = stringResource(R.string.region_world)
            val regBraLabel = stringResource(R.string.region_brazil)
            val regKorLabel = stringResource(R.string.region_korea)
            val regionDropdownItems = remember(regAllLabel, regUsaLabel, regEurLabel, regJpnLabel, regWwLabel, regBraLabel, regKorLabel) {
                listOf(
                    com.stormneogeo.emulator.ui.common.StormDropdownItem(SgwRegionFilter.ALL, regAllLabel, SgwRegionFilter.ALL.iconRes),
                    com.stormneogeo.emulator.ui.common.StormDropdownItem(SgwRegionFilter.US, regUsaLabel, SgwRegionFilter.US.iconRes),
                    com.stormneogeo.emulator.ui.common.StormDropdownItem(SgwRegionFilter.EU, regEurLabel, SgwRegionFilter.EU.iconRes),
                    com.stormneogeo.emulator.ui.common.StormDropdownItem(SgwRegionFilter.JP, regJpnLabel, SgwRegionFilter.JP.iconRes),
                    com.stormneogeo.emulator.ui.common.StormDropdownItem(SgwRegionFilter.WW, regWwLabel, SgwRegionFilter.WW.iconRes),
                    com.stormneogeo.emulator.ui.common.StormDropdownItem(SgwRegionFilter.BR, regBraLabel, SgwRegionFilter.BR.iconRes),
                    com.stormneogeo.emulator.ui.common.StormDropdownItem(SgwRegionFilter.KR, regKorLabel, SgwRegionFilter.KR.iconRes),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.stormneogeo.emulator.ui.common.StormIconDropdown(
                    items = sourceDropdownItems,
                    selectedValue = statusFilter,
                    onSelect = { statusFilter = it },
                    modifier = Modifier.weight(1f),
                    compact = true,
                )
                com.stormneogeo.emulator.ui.common.StormIconDropdown(
                    items = regionDropdownItems,
                    selectedValue = regionFilter,
                    onSelect = { regionFilter = it },
                    modifier = Modifier.weight(1f),
                    compact = true,
                )
            }

            // Active Download Progress Card (hidden if selectedItem already displays it, matching STORM NEOGEO)
            val dlAlreadyShownInDetails = downloadProgress != null && selectedItem?.entry?.id == downloadProgress.entryId
            AnimatedVisibility(visible = downloadProgress != null && !dlAlreadyShownInDetails) {
                downloadProgress?.let { dl ->
                    SgwGlobalDownloadBar(
                        downloadProgress = dl,
                        onCancelDownload = onCancelDownload,
                    )
                }
            }

            // Result Feedback Banner
            AnimatedVisibility(visible = lastReplaceResult != null) {
                lastReplaceResult?.let { res ->
                    val bgColor = if (res.success) colors.greenDim else colors.surface2
                    val borderColor = if (res.success) colors.green else colors.red
                    val message = if (res.success) {
                        stringResource(
                            R.string.sgw_operation_success,
                            res.newFileName ?: "ROM",
                            res.migratedSavesCount,
                            res.migratedStatesCount,
                        )
                    } else {
                        stringResource(
                            R.string.sgw_operation_failed,
                            res.errorMessage ?: stringResource(R.string.sgw_http_status_fmt, res.httpStatusCode ?: 0),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(bgColor)
                            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = message,
                            color = colors.text,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = null,
                            tint = colors.text2,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable(onClick = onDismissResult),
                        )
                    }
                }
            }

            // 3. Content Area: Responsive Master-Detail (STORM NEOGEO layout WITH region-matched covers)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    isLoading && totalCatalogCount == 0 && snapshot.translations.isEmpty() -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = colors.green)
                        }
                    }
                    !snapshot.errorMessage.isNullOrBlank() && totalCatalogCount == 0 && snapshot.translations.isEmpty() -> {
                        SgwEmptyState(
                            text = snapshot.errorMessage,
                            actionLabel = stringResource(R.string.retry),
                            onAction = onRefresh,
                        )
                    }
                    filteredAndSortedItems.isEmpty() -> {
                        when {
                            hasActiveFilter -> SgwEmptyState(
                                text = stringResource(R.string.no_roms_found),
                                actionLabel = stringResource(R.string.sgw_reset_filters),
                                isDestructiveAction = true,
                                onAction = onResetFilters,
                            )
                            selectedTab == SgwStoreTab.UPDATES -> SgwEmptyState(
                                text = stringResource(R.string.sgw_no_updates_found),
                                actionLabel = null,
                                onAction = onRefresh,
                            )
                            else -> SgwEmptyState(
                                text = stringResource(R.string.sgw_empty_catalog),
                                actionLabel = stringResource(R.string.retry),
                                onAction = onRefresh,
                            )
                        }
                    }
                    else -> {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val isSplitLandscape = maxWidth >= 680.dp
                            if (isSplitLandscape) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier
                                            .weight(0.56f)
                                            .fillMaxHeight(),
                                        contentPadding = PaddingValues(bottom = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(filteredAndSortedItems, key = { it.key }) { item ->
                                            val isHighlighted = !highlightedRomUri.isNullOrBlank() &&
                                                item.updateCandidate?.localRom?.uriString == highlightedRomUri
                                            SgwGameCard(
                                                entry = item.entry,
                                                installStatus = item.installStatus,
                                                updateCandidate = item.updateCandidate,
                                                isSelected = selectedItemKey == item.key,
                                                highlighted = isHighlighted,
                                                downloadingThis = downloadProgress?.entryId == item.entry.id,
                                                busy = isBusy,
                                                pills = pills,
                                                imageLoader = sgwImageLoader,
                                                coverFile = coverFilesByKey[item.entry.entryKey],
                                                onResolveCover = { onResolveCover(item.entry) },
                                                onSelect = { selectedItemKey = item.key },
                                                onActionClick = {
                                                    if (item.installStatus == SgwEntryStatus.UPDATE_AVAILABLE) {
                                                        item.updateCandidate?.let(onUpdateRom)
                                                    } else if (item.installStatus == SgwEntryStatus.NOT_INSTALLED) {
                                                        onDownloadEntry(item.entry)
                                                    }
                                                },
                                            )
                                        }
                                    }

                                    if (selectedItem != null) {
                                        SgwSelectedDetailsCard(
                                            item = selectedItem,
                                            isBusy = isBusy,
                                            downloadProgress = downloadProgress,
                                            pills = pills,
                                            imageLoader = sgwImageLoader,
                                            coverFile = coverFilesByKey[selectedItem.entry.entryKey],
                                            onResolveCover = { onResolveCover(selectedItem.entry) },
                                            showCloseButton = false,
                                            onClose = { selectedItemKey = null },
                                            onDownloadEntry = onDownloadEntry,
                                            onUpdateRom = onUpdateRom,
                                            onCancelDownload = onCancelDownload,
                                            modifier = Modifier
                                                .weight(0.44f)
                                                .fillMaxHeight()
                                                .padding(bottom = 10.dp),
                                        )
                                    } else {
                                        SgwDetailsPlaceholderCard(
                                            modifier = Modifier
                                                .weight(0.44f)
                                                .fillMaxHeight()
                                                .padding(bottom = 10.dp),
                                        )
                                    }
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    AnimatedVisibility(visible = selectedItem != null) {
                                        selectedItem?.let { sel ->
                                            SgwSelectedDetailsCard(
                                                item = sel,
                                                isBusy = isBusy,
                                                downloadProgress = downloadProgress,
                                                pills = pills,
                                                imageLoader = sgwImageLoader,
                                                coverFile = coverFilesByKey[sel.entry.entryKey],
                                                onResolveCover = { onResolveCover(sel.entry) },
                                                showCloseButton = true,
                                                onClose = { selectedItemKey = null },
                                                onDownloadEntry = onDownloadEntry,
                                                onUpdateRom = onUpdateRom,
                                                onCancelDownload = onCancelDownload,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                                    .heightIn(max = 290.dp),
                                            )
                                        }
                                    }

                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth(),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(filteredAndSortedItems, key = { it.key }) { item ->
                                            val isHighlighted = !highlightedRomUri.isNullOrBlank() &&
                                                item.updateCandidate?.localRom?.uriString == highlightedRomUri
                                            SgwGameCard(
                                                entry = item.entry,
                                                installStatus = item.installStatus,
                                                updateCandidate = item.updateCandidate,
                                                isSelected = selectedItemKey == item.key,
                                                highlighted = isHighlighted,
                                                downloadingThis = downloadProgress?.entryId == item.entry.id,
                                                busy = isBusy,
                                                pills = pills,
                                                imageLoader = sgwImageLoader,
                                                coverFile = coverFilesByKey[item.entry.entryKey],
                                                onResolveCover = { onResolveCover(item.entry) },
                                                onSelect = {
                                                    selectedItemKey = if (selectedItemKey == item.key) null else item.key
                                                },
                                                onActionClick = {
                                                    if (item.installStatus == SgwEntryStatus.UPDATE_AVAILABLE) {
                                                        item.updateCandidate?.let(onUpdateRom)
                                                    } else if (item.installStatus == SgwEntryStatus.NOT_INSTALLED) {
                                                        onDownloadEntry(item.entry)
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Bottom Sort & Count Bar + UnifiedBackButton Bar (100% STORM NEOGEO parity)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface),
        ) {
            WatermelonRowSeparator()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .stormHorizontalSafePadding()
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.line, RoundedCornerShape(8.dp))
                        .clickable { showSortDialog = true }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.FilterList,
                        contentDescription = null,
                        tint = colors.green,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(sortMode.labelRes),
                        color = colors.green,
                        fontFamily = Manrope,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }

                if (hasActiveFilter) {
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surface2)
                            .border(1.dp, colors.line, RoundedCornerShape(8.dp))
                            .clickable(onClick = onResetFilters)
                            .padding(horizontal = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.sgw_reset_filters),
                            color = colors.text2,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                Text(
                    text = stringResource(
                        R.string.sgw_shown_count_fmt,
                        filteredAndSortedItems.size,
                        rawItemsForTab.size,
                    ),
                    color = colors.text2,
                    fontFamily = WatermelonMono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            StormBottomBackBar(
                onBack = onBack,
                backgroundColor = colors.bg,
                showDivider = true,
                applyNavigationBarPadding = true,
            )
        }
    }

    if (showSortDialog) {
        StormDsDialogScaffold(
            onDismiss = { showSortDialog = false },
            title = stringResource(R.string.sgw_sort_title),
            icon = Icons.Filled.FilterList,
            iconTint = colors.green,
            maxWidth = 400.dp,
            maxHeightFraction = 0.85f,
            fillHeight = false,
            showBottomBackButton = true,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SgwSortMode.entries.forEach { mode ->
                    val selected = mode == sortMode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) colors.greenDim else colors.surface2)
                            .border(
                                1.dp,
                                if (selected) colors.green else colors.line,
                                RoundedCornerShape(12.dp),
                            )
                            .clickable {
                                sortMode = mode
                                showSortDialog = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(mode.labelRes),
                            color = if (selected) colors.green else colors.text,
                            fontFamily = SpaceGrotesk,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.5.sp,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = colors.green,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SgwGameCard(
    entry: SgwGameEntry,
    installStatus: SgwEntryStatus,
    updateCandidate: SgwUpdateCandidate?,
    isSelected: Boolean,
    highlighted: Boolean,
    downloadingThis: Boolean,
    busy: Boolean,
    pills: StormPillPalette,
    imageLoader: ImageLoader,
    coverFile: File?,
    onResolveCover: () -> Unit,
    onSelect: () -> Unit,
    onActionClick: () -> Unit,
) {
    val colors = watermelon
    val context = LocalContext.current

    val cleanVersion = SgwVersionMatcher.stripVersionPrefix(entry.version).ifBlank { "1.0" }
    val cleanTransVer = entry.translationVersion?.let(SgwVersionMatcher::stripVersionPrefix).orEmpty()
    val localVerClean = updateCandidate?.localVersion?.let(SgwVersionMatcher::stripVersionPrefix)?.ifBlank { null }
    val remoteVerClean = SgwVersionMatcher.effectiveVersion(entry).ifBlank { "1.0" }

    val borderWidth = if (isSelected || highlighted) 1.7.dp else 1.dp
    val borderColor = when {
        isSelected || highlighted -> colors.green
        installStatus == SgwEntryStatus.UPDATE_AVAILABLE -> colors.green.copy(alpha = 0.65f)
        else -> colors.line
    }

    val (platShort, platAccent) = platformShortBadge(entry.platform, pills)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlighted) colors.greenDim else colors.surface)
            .border(borderWidth, borderColor, RoundedCornerShape(10.dp))
            .clickable { onSelect() }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left: Region-matched Box Art + Platform corner pill (STORM NEOGEO exact style)
        Box(
            modifier = Modifier
                .width(64.dp)
                .aspectRatio(StormBoxArtAspectRatio),
        ) {
            SgwEntryCoverBox(
                entry = entry,
                imageLoader = imageLoader,
                coverFile = coverFile,
                onResolveCover = onResolveCover,
                isUpdate = installStatus == SgwEntryStatus.UPDATE_AVAILABLE,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Spacer(Modifier.width(11.dp))

        // Middle: Title + Row 1 Color Pills + Row 2 Color Pills + Update Reason + Monospace ID
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = entry.title,
                color = colors.text,
                fontFamily = Manrope,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                lineHeight = 16.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            // Row 1: Version, Translation Version / CodeName, File Size
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                val versionBadgeText = if (updateCandidate != null && !localVerClean.isNullOrBlank()) {
                    "$localVerClean -> $remoteVerClean"
                } else {
                    cleanVersion
                }
                StormColorPill(
                    text = versionBadgeText,
                    bg = pills.cyanBg,
                    textColor = pills.cyanText,
                    fontSize = 9.5.sp,
                    mono = true,
                )

                if (cleanTransVer.isNotBlank()) {
                    StormColorPill(
                        text = stringResource(R.string.sgw_translation_ver_short, cleanTransVer),
                        bg = pills.purpleBg,
                        textColor = pills.purpleText,
                        fontSize = 9.5.sp,
                    )
                } else if (!entry.codeName.isNullOrBlank()) {
                    StormColorPill(
                        text = entry.codeName,
                        bg = pills.purpleBg,
                        textColor = pills.purpleText,
                        fontSize = 9.5.sp,
                        mono = true,
                    )
                }

                if (entry.fileSizeBytes > 0L) {
                    StormColorPill(
                        text = Formatter.formatShortFileSize(context, entry.fileSizeBytes),
                        bg = pills.amberBg,
                        textColor = pills.amberText,
                        fontSize = 9.5.sp,
                    )
                }
            }

            // Row 2: Region, Translator, Translation Type & Progress
            val hasRow2 = entry.regions.isNotEmpty() ||
                !entry.translatorTeam.isNullOrBlank() ||
                !entry.translationType.isNullOrBlank() ||
                entry.translationProgress != null

            if (hasRow2) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (entry.regions.isNotEmpty()) {
                        StormColorPill(
                            text = entry.regions.map { RomRepository.localizedRegion(it) }.joinToString(", "),
                            bg = pills.blueBg,
                            textColor = pills.blueText,
                            fontSize = 9.5.sp,
                        )
                    }
                    if (!entry.translatorTeam.isNullOrBlank()) {
                        StormColorPill(
                            text = entry.translatorTeam,
                            bg = pills.emeraldBg,
                            textColor = if (entry.isStormTeam) pills.stormTeamText else pills.emeraldText,
                            fontSize = 9.5.sp,
                        )
                    }
                    val typePart = entry.translationType?.takeIf { it.isNotBlank() }?.let { formatTranslationType(it) }
                    val progPart = entry.translationProgress?.let { "$it%" }
                    val typeProgText = listOfNotNull(typePart, progPart).joinToString(" ")
                    if (typeProgText.isNotBlank()) {
                        StormColorPill(
                            text = typeProgText,
                            bg = pills.purpleBg,
                            textColor = pills.purpleText,
                            fontSize = 9.5.sp,
                        )
                    }
                }
            }

            if (updateCandidate != null) {
                val reasonText = when (updateCandidate.updateReason) {
                    SgwUpdateReason.RUSSIAN_TRANSLATION_AVAILABLE -> stringResource(R.string.sgw_reason_rus_available)
                    SgwUpdateReason.TRANSLATION_UPDATE -> stringResource(R.string.sgw_reason_trans_update)
                    SgwUpdateReason.NEWER_VERSION -> stringResource(R.string.sgw_reason_new_version)
                }
                Text(
                    text = reasonText,
                    color = pills.emeraldText,
                    fontFamily = Manrope,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val serialLine = listOfNotNull(
                entry.serialId?.takeIf { it.isNotBlank() },
                entry.codeName?.takeIf { it.isNotBlank() && it != entry.serialId },
            ).distinct().joinToString(" · ")
            if (serialLine.isNotBlank()) {
                Text(
                    text = serialLine,
                    color = colors.text3,
                    fontFamily = WatermelonMono,
                    fontSize = 9.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        // Right: Compact Action Pill (100% STORM NEOGEO style - Installed is non-clickable)
        when {
            downloadingThis -> {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 82.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(pills.amberBg)
                        .border(1.dp, pills.amberText.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.sgw_downloading_short),
                        color = pills.amberText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }
            installStatus == SgwEntryStatus.UPDATE_AVAILABLE -> {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 82.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (busy) colors.surface3 else colors.green)
                        .bouncingClickable(enabled = !busy, onClick = onActionClick)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.sgw_update_replace_action),
                        color = Color(0xFF07131A),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }
            installStatus == SgwEntryStatus.INSTALLED -> {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 82.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(pills.emeraldBg)
                        .border(1.dp, pills.emeraldText.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.sgw_status_installed),
                        color = pills.emeraldText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                    )
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 82.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (busy) colors.surface3 else colors.red)
                        .bouncingClickable(enabled = !busy, onClick = onActionClick)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.sgw_download_action),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SgwSelectedDetailsCard(
    item: SgwDisplayItem,
    isBusy: Boolean,
    downloadProgress: SgwDownloadProgress?,
    pills: StormPillPalette,
    imageLoader: ImageLoader,
    coverFile: File?,
    onResolveCover: () -> Unit,
    showCloseButton: Boolean,
    onClose: () -> Unit,
    onDownloadEntry: (SgwGameEntry) -> Unit,
    onUpdateRom: (SgwUpdateCandidate) -> Unit,
    onCancelDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = watermelon
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val entry = item.entry
    val scrollState = rememberScrollState()

    var copiedId by remember(entry.id, entry.serialId) { mutableStateOf(false) }
    LaunchedEffect(copiedId) {
        if (copiedId) {
            delay(1600L)
            copiedId = false
        }
    }

    val cleanVersion = SgwVersionMatcher.stripVersionPrefix(entry.version).ifBlank { "1.0" }
    val cleanTransVer = entry.translationVersion?.let(SgwVersionMatcher::stripVersionPrefix).orEmpty()
    val copyTarget = entry.serialId?.takeIf { it.isNotBlank() }
        ?: entry.codeName?.takeIf { it.isNotBlank() }
    val (platShort, platAccent) = platformShortBadge(entry.platform, pills)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(1.5.dp, colors.green, RoundedCornerShape(12.dp))
            .verticalScroll(scrollState)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Header Row: Region-Matched Cover + Title + Pills (STORM NEOGEO exact style)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .aspectRatio(StormBoxArtAspectRatio),
            ) {
                SgwEntryCoverBox(
                    entry = entry,
                    imageLoader = imageLoader,
                    coverFile = coverFile,
                    onResolveCover = onResolveCover,
                    isUpdate = item.installStatus == SgwEntryStatus.UPDATE_AVAILABLE,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = entry.title,
                        color = colors.text,
                        fontFamily = Manrope,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        lineHeight = 18.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (showCloseButton) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = null,
                            tint = colors.text3,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { onClose() },
                        )
                    }
                }

                // Badges Row 1
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    StormColorPill(
                        text = "${stringResource(R.string.sgw_meta_version)}: $cleanVersion",
                        bg = pills.cyanBg,
                        textColor = pills.cyanText,
                        fontSize = 10.sp,
                    )
                    if (!entry.codeName.isNullOrBlank()) {
                        StormColorPill(
                            text = entry.codeName,
                            bg = pills.purpleBg,
                            textColor = pills.purpleText,
                            fontSize = 10.sp,
                            mono = true,
                        )
                    }
                    if (entry.fileSizeBytes > 0L) {
                        StormColorPill(
                            text = Formatter.formatShortFileSize(context, entry.fileSizeBytes),
                            bg = pills.amberBg,
                            textColor = pills.amberText,
                            fontSize = 10.sp,
                        )
                    }
                }

                // Badges Row 2
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (entry.regions.isNotEmpty()) {
                        StormColorPill(
                            text = entry.regions.map { RomRepository.localizedRegion(it) }.joinToString(", "),
                            bg = pills.blueBg,
                            textColor = pills.blueText,
                            fontSize = 10.sp,
                        )
                    }
                    if (!entry.translatorTeam.isNullOrBlank()) {
                        val trProgress = entry.translationProgress?.let { " · $it%" }.orEmpty()
                        StormColorPill(
                            text = "${entry.translatorTeam}$trProgress",
                            bg = pills.emeraldBg,
                            textColor = if (entry.isStormTeam) pills.stormTeamText else pills.emeraldText,
                            fontSize = 10.sp,
                        )
                    }
                    if (cleanTransVer.isNotBlank() || !entry.translationType.isNullOrBlank()) {
                        val typeStr = entry.translationType?.takeIf { it.isNotBlank() }?.let { formatTranslationType(it) }
                        val label = listOfNotNull(
                            cleanTransVer.takeIf { it.isNotBlank() }?.let { stringResource(R.string.sgw_translation_ver_short, it) },
                            typeStr,
                        ).joinToString(" · ")
                        if (label.isNotBlank()) {
                            StormColorPill(
                                text = label,
                                bg = pills.purpleBg,
                                textColor = pills.purpleText,
                                fontSize = 10.sp,
                            )
                        }
                    }
                }

                // Platform + Copyable Title ID
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    StormColorPill(
                        text = entry.platform.label,
                        bg = if (entry.platform == SgwPlatform.GBC) pills.purpleBg else pills.cyanBg,
                        textColor = if (entry.platform == SgwPlatform.GBC) pills.purpleText else pills.cyanText,
                        fontSize = 9.5.sp,
                    )
                    if (copyTarget != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(colors.surface2)
                                .border(0.8.dp, colors.line, RoundedCornerShape(5.dp))
                                .clickable {
                                    clipboard.setText(AnnotatedString(copyTarget))
                                    copiedId = true
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "ID: $copyTarget",
                                color = pills.blueText,
                                fontFamily = WatermelonMono,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Icon(
                                imageVector = if (copiedId) Icons.Filled.Check else Icons.Filled.ContentCopy,
                                contentDescription = stringResource(R.string.sgw_copy_id),
                                tint = if (copiedId) pills.emeraldText else colors.text3,
                                modifier = Modifier.size(11.dp),
                            )
                            Text(
                                text = stringResource(if (copiedId) R.string.sgw_copied else R.string.sgw_copy_id),
                                color = if (copiedId) pills.emeraldText else colors.text2,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        // Update Diff / Save Migration Hint
        item.updateCandidate?.let { upd ->
            val localVer = upd.localVersion?.let(SgwVersionMatcher::stripVersionPrefix)?.ifBlank { null } ?: "1.0"
            val remoteVer = SgwVersionMatcher.effectiveVersion(entry).ifBlank { "1.0" }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(pills.emeraldBg)
                    .border(0.8.dp, pills.emeraldText.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "$localVer -> $remoteVer",
                    color = pills.emeraldText,
                    fontFamily = WatermelonMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                )
                Text(
                    text = stringResource(R.string.sgw_save_preserve_hint),
                    color = colors.text2,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                )
            }
        }

        // Description / Translation Notes (STORM NEOGEO exact style)
        val notes = entry.translationNotes?.trim().orEmpty()
        if (notes.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surface2)
                    .border(1.dp, colors.line, RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.sgw_details_description_title),
                    color = colors.text,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                )
                Text(
                    text = notes,
                    color = colors.text2,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
        }

        // Action Button or Live Progress Bar for Selected Entry
        val isDownloadingThis = downloadProgress != null && downloadProgress.entryId == entry.id
        if (isDownloadingThis && downloadProgress != null) {
            SgwInlineDownloadProgress(
                downloadProgress = downloadProgress,
                onCancelDownload = onCancelDownload,
            )
        } else {
            when (item.installStatus) {
                SgwEntryStatus.UPDATE_AVAILABLE -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isBusy) colors.surface3 else colors.green)
                            .bouncingClickable(enabled = !isBusy) {
                                item.updateCandidate?.let(onUpdateRom)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.sgw_update_replace_action),
                            color = Color(0xFF07131A),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    }
                }
                SgwEntryStatus.INSTALLED -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(pills.emeraldBg)
                            .border(1.dp, pills.emeraldText.copy(alpha = 0.65f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.sgw_status_installed),
                            color = pills.emeraldText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    }
                }
                SgwEntryStatus.NOT_INSTALLED -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isBusy) colors.surface3 else colors.red)
                            .bouncingClickable(enabled = !isBusy) {
                                onDownloadEntry(entry)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.sgw_download_action),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SgwDetailsPlaceholderCard(modifier: Modifier = Modifier) {
    val colors = watermelon
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(1.dp, colors.line, RoundedCornerShape(12.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.CloudDownload,
            contentDescription = null,
            tint = colors.green.copy(alpha = 0.7f),
            modifier = Modifier.size(34.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.sgw_select_game_hint),
            color = colors.text2,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SgwGlobalDownloadBar(
    downloadProgress: SgwDownloadProgress,
    onCancelDownload: () -> Unit,
) {
    val colors = watermelon
    val context = LocalContext.current
    val dlStr = Formatter.formatShortFileSize(context, downloadProgress.downloadedBytes)
    val totStr = if (downloadProgress.totalBytes > 0L) {
        " / ${Formatter.formatShortFileSize(context, downloadProgress.totalBytes)}"
    } else ""
    val frac = if (downloadProgress.totalBytes > 0L) {
        (downloadProgress.downloadedBytes.toFloat() / downloadProgress.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface2)
            .border(1.dp, colors.green, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${downloadProgress.statusText}: ${downloadProgress.title}",
                color = colors.text,
                fontFamily = Manrope,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(android.R.string.cancel),
                color = colors.red,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                modifier = Modifier.clickable(onClick = onCancelDownload),
            )
        }
        if (frac != null) {
            LinearProgressIndicator(
                progress = frac,
                color = colors.green,
                backgroundColor = colors.surface3,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp)),
            )
        } else {
            LinearProgressIndicator(
                color = colors.green,
                backgroundColor = colors.surface3,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp)),
            )
        }
        Text(
            text = "$dlStr$totStr",
            color = colors.text2,
            fontFamily = WatermelonMono,
            fontSize = 10.5.sp,
        )
    }
}

@Composable
private fun SgwInlineDownloadProgress(
    downloadProgress: SgwDownloadProgress,
    onCancelDownload: () -> Unit,
) {
    val colors = watermelon
    val context = LocalContext.current
    val dlStr = Formatter.formatShortFileSize(context, downloadProgress.downloadedBytes)
    val totStr = if (downloadProgress.totalBytes > 0L) {
        " / ${Formatter.formatShortFileSize(context, downloadProgress.totalBytes)}"
    } else ""
    val frac = if (downloadProgress.totalBytes > 0L) {
        (downloadProgress.downloadedBytes.toFloat() / downloadProgress.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surface2)
            .border(1.dp, colors.green, RoundedCornerShape(8.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${downloadProgress.statusText} ($dlStr$totStr)",
                color = colors.green,
                fontFamily = WatermelonMono,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(android.R.string.cancel),
                color = colors.red,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                modifier = Modifier.clickable(onClick = onCancelDownload),
            )
        }
        if (frac != null) {
            LinearProgressIndicator(
                progress = frac,
                color = colors.green,
                backgroundColor = colors.surface3,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
            )
        } else {
            LinearProgressIndicator(
                color = colors.green,
                backgroundColor = colors.surface3,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
            )
        }
    }
}

@Composable
private fun SgwEntryCoverBox(
    entry: SgwGameEntry,
    imageLoader: ImageLoader,
    coverFile: File?,
    onResolveCover: () -> Unit,
    isUpdate: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = watermelon
    val context = LocalContext.current
    val remoteUrl = entry.coverUrl?.takeIf { it.isNotBlank() }

    LaunchedEffect(entry.entryKey, remoteUrl) {
        if (remoteUrl == null) {
            onResolveCover()
        }
    }

    val modelData: Any? = when {
        coverFile != null && coverFile.exists() && coverFile.length() > 128L -> coverFile
        remoteUrl != null -> remoteUrl
        else -> null
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surface2)
            .border(1.dp, colors.line, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (modelData != null) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(modelData)
                    .crossfade(true)
                    .build(),
                imageLoader = imageLoader,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                onError = {
                    if (coverFile == null) {
                        onResolveCover()
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val fallbackIcon = when {
                isUpdate -> Icons.Filled.SystemUpdateAlt
                entry.hasTranslation -> Icons.Filled.Translate
                else -> Icons.Filled.CloudDownload
            }
            Icon(
                imageVector = fallbackIcon,
                contentDescription = null,
                tint = if (isUpdate || entry.isStormTeam) colors.green else colors.text3,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun SgwEmptyState(
    text: String,
    actionLabel: String?,
    isDestructiveAction: Boolean = false,
    onAction: () -> Unit,
) {
    val colors = watermelon
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.CloudDownload,
            contentDescription = null,
            tint = colors.text3,
            modifier = Modifier.size(40.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = text,
            color = colors.text2,
            fontSize = 13.5.sp,
            textAlign = TextAlign.Center,
        )
        if (!actionLabel.isNullOrBlank()) {
            Spacer(Modifier.height(14.dp))
            val btnBg = if (isDestructiveAction) colors.red else colors.greenDim
            val btnBorder = if (isDestructiveAction) colors.red else colors.green
            val btnFg = if (isDestructiveAction) Color.White else colors.green
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(btnBg)
                    .border(1.dp, btnBorder, RoundedCornerShape(10.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            ) {
                Text(
                    text = actionLabel,
                    color = btnFg,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

private fun platformShortBadge(platform: SgwPlatform, @Suppress("UNUSED_PARAMETER") pills: StormPillPalette): Pair<String, Color> =
    platform.label to when (platform) {
        SgwPlatform.GB, SgwPlatform.SGB, SgwPlatform.ANALOGUE_POCKET -> Color(0xD9059669)
        SgwPlatform.GBC -> Color(0xD97C3AED)
        SgwPlatform.GBA -> Color(0xD90284C7)
        SgwPlatform.POKEMON_MINI -> Color(0xD90EA5E9)
    }

private fun consoleSystemShortBadge(system: ConsoleSystem): Pair<String, Color> =
    system.label to when (system) {
        ConsoleSystem.GB, ConsoleSystem.SGB, ConsoleSystem.ANALOGUE_POCKET -> Color(0xD9059669)
        ConsoleSystem.GBC -> Color(0xD97C3AED)
        ConsoleSystem.GBA -> Color(0xD90284C7)
        ConsoleSystem.POKEMON_MINI -> Color(0xD90EA5E9)
    }

@Composable
private fun formatTranslationType(raw: String): String {
    val normalized = raw.trim().uppercase(Locale.ROOT).replace('-', '_').replace(' ', '_')
    return when (normalized) {
        "TEXT_AND_TEXTURES" -> stringResource(R.string.sgw_trans_type_text_and_textures)
        "TEXT_ONLY", "TEXT" -> stringResource(R.string.sgw_trans_type_text_only)
        "TEXT_AND_VOICE" -> stringResource(R.string.sgw_trans_type_text_and_voice)
        "FULL", "TEXT_TEXTURES_VOICE" -> stringResource(R.string.sgw_trans_type_full)
        "VOICE", "VOICE_ONLY" -> stringResource(R.string.sgw_trans_type_voice)
        "SUBTITLES" -> stringResource(R.string.sgw_trans_type_subtitles)
        else -> {
            val locale = Locale.getDefault()
            raw.trim()
                .replace('_', ' ')
                .lowercase(locale)
                .split(Regex("""\s+"""))
                .filter { it.isNotBlank() }
                .joinToString(" ") { word ->
                    word.replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(locale) else ch.toString()
                    }
                }
        }
    }
}
