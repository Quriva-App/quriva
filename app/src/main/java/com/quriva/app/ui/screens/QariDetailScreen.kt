package com.quriva.app.ui.screens

import android.app.Application
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.quriva.app.R
import com.quriva.app.data.Qari
import com.quriva.app.data.QariCollection
import com.quriva.app.data.QuranApi
import com.quriva.app.data.Recitation
import com.quriva.app.data.SurahAudioPlayer
import com.quriva.app.data.isUsableQariPhoto
import com.quriva.app.data.quranComReciterId
import com.quriva.app.model.SurahMeta
import com.quriva.app.ui.QariDetailViewModel
import com.quriva.app.ui.QariDetailViewModelFactory
import com.quriva.app.ui.LocalAppText
import com.quriva.app.ui.animateSectionSize
import com.quriva.app.ui.interactiveClickable
import com.quriva.app.ui.pressScale
import com.quriva.app.ui.localizeErrorMessage
import com.quriva.app.ui.components.LocalDockPadding
import com.quriva.app.ui.components.ActionIcon
import com.quriva.app.ui.components.EditorialCard
import com.quriva.app.ui.components.PlaybackBars
import com.quriva.app.ui.components.QariPortrait
import com.quriva.app.ui.components.countryFlag
import com.quriva.app.ui.components.countryLabel
import com.quriva.app.ui.theme.ArabicFontFamily
import com.quriva.app.ui.theme.DisplaySerifStyle
import com.quriva.app.ui.theme.fade
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * One qari, every published edition, and the full 114-surah index. Surah rows
 * resolve the provider audio URL lazily; availability is shown honestly per
 * edition instead of pretending every qari recorded every surah.
 */
@Composable
fun QariDetailScreen(
    qariId: String,
    audioPlayer: SurahAudioPlayer,
    onBack: () -> Unit,
    onOpenPlayer: (surah: Int, ayah: Int, editionId: String?) -> Unit,
    portraitKey: String? = null
) {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val viewModel: QariDetailViewModel = viewModel(
        key = "qari-detail-" + qariId,
        factory = QariDetailViewModelFactory(application, qariId, LocalAppText.current.english)
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val text = LocalAppText.current
    val uriHandler = LocalUriHandler.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val collection = state.qari
    val providerName = collection?.qari?.provenance?.providerName.orEmpty()
    fun openLink(url: String) {
        try {
            uriHandler.openUri(url)
        } catch (_: IllegalArgumentException) {
            Toast.makeText(context, text.s("Buka $url di browser.", "Open $url in a browser."), Toast.LENGTH_LONG).show()
        }
    }
    val openProfile: () -> Unit = {
        collection?.qari?.let { openLink(it.providerProfileUrl ?: it.provenance.sourceUrl) }
    }

    var selectedEditionId by rememberSaveable(qariId) { mutableStateOf<String?>(null) }
    var startingSurah by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val recitation = remember(collection, selectedEditionId) {
        collection?.recitations?.firstOrNull { it.id == selectedEditionId }
            ?: collection?.preferredRecitation
    }
    val firstPlayableSurah = remember(state.surahs, recitation) {
        state.surahs.firstOrNull { recitation?.availability?.contains(it.number) == true }
    }

    fun playSurah(surah: SurahMeta) {
        if (startingSurah != null) return
        val edition = recitation ?: return
        val qari = collection ?: return
        if (!edition.availability.contains(surah.number)) return
        startingSurah = surah.number
        scope.launch {
            try {
                // Prefer the Quran.com file when it publishes timings for this
                // exact edition, so the player can highlight ayat in sync.
                val quranComId = qari.quranComReciterId(edition)
                val chapter = if (quranComId != null) {
                    try {
                        QuranApi.chapterAudio(quranComId, surah.number)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        null
                    }
                } else {
                    null
                }
                // A slow timing request must not reopen the player after Back or a change of edition.
                if (lifecycle.currentState != Lifecycle.State.RESUMED ||
                    (selectedEditionId ?: qari.preferredRecitation?.id) != edition.id
                ) return@launch
                if (chapter != null) {
                    audioPlayer.playChapterUrl(surah.number, surah.latinName, qari.playbackReciterId,
                        qari.qari.name, chapter.url, editionId = edition.id, timings = chapter.timings)
                } else if (!audioPlayer.playEdition(qari, edition, state.surahs, surah.number)) {
                    return@launch
                }
                onOpenPlayer(surah.number, 0, edition.id)
            } finally {
                startingSurah = null
            }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = colors.background.fade(0f)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
        ) {
            FeatureTopBar(
                FeatureArea.LISTEN,
                title = text.s("Profil qari", "Reciter profile"),
                subtitle = text.s("Pustaka tilawah", "Recitation library"),
                onBack = onBack
            ) {
                if (collection != null) {
                    TextButton(onClick = openProfile) { Text("$providerName ↗") }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 8.dp,
                    bottom = LocalDockPadding.current
                )
            ) {
                item(key = "hero") {
                    Box(Modifier.fillMaxWidth().animateSectionSize()) {
                        if (collection == null) {
                            QariHeroSkeleton(loading = state.loading)
                        } else {
                            QariHero(
                                collection = collection,
                                portraitKey = portraitKey,
                                onPlay = { firstPlayableSurah?.let(::playSurah) },
                                playEnabled = firstPlayableSurah != null && startingSurah == null,
                                loadingAudio = startingSurah != null
                            )
                        }
                    }
                }

                val error = state.error
                if (error != null && collection == null) {
                    item(key = "error") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 16.dp),
                            shape = RoundedCornerShape(22.dp),
                            color = colors.surfaceVariant,
                            border = BorderStroke(1.dp, colors.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Text(
                                    text = localizeErrorMessage(error, text.english) ?: error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                                Spacer(Modifier.height(12.dp))
                                Surface(
                                    onClick = { viewModel.loadDetail(force = true) },
                                    shape = CircleShape,
                                    color = colors.onBackground
                                ) {
                                    Text(
                                        text = text.s("Coba lagi", "Try again"),
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.background
                                    )
                                }
                            }
                        }
                    }
                }

                if (collection != null && (collection.qari.biographies.isNotEmpty() || collection.qari.socialLinks.isNotEmpty())) {
                    item(key = "about") { ReciterBiography(collection.qari, ::openLink) }
                }

                if (collection != null && collection.recitations.isNotEmpty()) {
                    item(key = "editions") {
                        EditionSection(
                            collection = collection,
                            selected = recitation,
                            onSelect = { selectedEditionId = it.id }
                        )
                    }
                }

                item(key = "surah-header") {
                    SurahHeader(
                        recitation = recitation,
                        loading = state.loading
                    )
                }

                if (state.surahs.isEmpty()) {
                    item(key = "surah-empty") {
                        Text(
                            text = if (state.loadingSurahs) {
                                text.s("Memuat indeks surah…", "Loading surah index…")
                            } else {
                                text.s("Indeks surah belum termuat.", "The surah index is not loaded.")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 20.dp)
                        )
                        if (!state.loadingSurahs) {
                            Surface(
                                onClick = { viewModel.loadSurahs() },
                                shape = CircleShape,
                                color = colors.surfaceVariant,
                                border = BorderStroke(1.dp, colors.outlineVariant)
                            ) {
                                Text(
                                    text = text.s("Muat ulang surah", "Reload surahs"),
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.onBackground
                                )
                            }
                        }
                    }
                } else {
                    items(items = state.surahs, key = { it.number }) { surah ->
                        val available = recitation?.availability?.contains(surah.number) == true
                        val isCurrent = collection != null &&
                            audioPlayer.activeReciterId == collection.playbackReciterId &&
                            audioPlayer.activeSurahNumber == surah.number &&
                            (audioPlayer.activeEditionId ?: collection.preferredRecitation?.id) == recitation?.id
                        SurahPlayRow(
                            surah = surah,
                            available = available,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && audioPlayer.isPlaying,
                            loading = startingSurah == surah.number,
                            onPlay = {
                                if (isCurrent) {
                                    if (!audioPlayer.isPlaying) audioPlayer.toggle()
                                    onOpenPlayer(surah.number, 0, recitation?.id)
                                } else {
                                    playSurah(surah)
                                }
                            },
                            onToggle = {
                                if (isCurrent) audioPlayer.toggle() else playSurah(surah)
                            },
                            onOpenText = { onOpenPlayer(surah.number, 1, recitation?.id) }
                        )
                    }
                }

                if (collection != null) item(key = "credit") {
                    val audioProviderName = recitation?.provenance?.providerName ?: providerName
                    val photoCredit = if (isUsableQariPhoto(collection.qari.portraitUrl)) {
                        text.s(
                            "Foto & metadata qari: $providerName.",
                            "Reciter photo & metadata: $providerName."
                        )
                    } else {
                        text.s("Metadata qari: $providerName.", "Reciter metadata: $providerName.")
                    }
                    Text(
                        text = "$photoCredit Audio: $audioProviderName.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
                    )
                    Text(
                        text = text.s("Ketuk untuk membuka $providerName", "Tap to open $providerName"),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onBackground,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .interactiveClickable(onClick = openProfile)
                            .padding(vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReciterBiography(qari: Qari, openLink: (String) -> Unit) {
    val text = LocalAppText.current
    var expanded by rememberSaveable(qari.id) { mutableStateOf(false) }
    Column {
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) text.s("Tutup info qari", "Hide reciter details") else text.s("Tentang qari", "About this reciter"))
        }
        if (expanded) {
            val biographies = qari.biographies
            if (biographies.isNotEmpty()) {
                val uiLanguage = text.s("id", "en")
                var preferredLanguage by rememberSaveable(qari.id, uiLanguage) { mutableStateOf(uiLanguage) }
                val language = preferredLanguage.takeIf { it in biographies } ?: biographies.keys.first()
                val languages = remember(biographies, uiLanguage) {
                    val displayLocale = Locale.forLanguageTag(uiLanguage)
                    biographies.keys.map { it to Locale.forLanguageTag(it).getDisplayLanguage(displayLocale) }
                }
                Text(text.s("Biografi", "Biography"), style = MaterialTheme.typography.labelLarge)
                if (languages.size > 1) {
                    SectionTabs(languages, language) { preferredLanguage = it }
                } else {
                    Text(languages.single().second, style = MaterialTheme.typography.labelSmall)
                }
                Text(biographies.getValue(language), modifier = Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
            }
            qari.socialLinks.forEach { link ->
                TextButton(onClick = { openLink(link.url) }) { Text("${link.platform} · ${link.label} ↗") }
            }
        }
    }
}

@Composable
private fun QariHero(
    collection: QariCollection,
    portraitKey: String?,
    onPlay: () -> Unit,
    playEnabled: Boolean,
    loadingAudio: Boolean
) {
    val colors = MaterialTheme.colorScheme
    val text = LocalAppText.current
    val flag = countryFlag(collection.qari.countryCode)
    val country = countryLabel(collection.qari.countryCode, text.english)
    val editions = collection.recitations.size
    val meta = listOfNotNull(
        listOfNotNull(flag, country).joinToString(" ").ifBlank { null },
        text.s("$editions edisi", if (editions == 1) "1 edition" else "$editions editions")
    ).joinToString("  ·  ")

    EditorialCard(radius = 28.dp, tint = 0.18f) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            QariPortrait(
                name = collection.qari.name, portraitUrl = collection.qari.portraitUrl,
                transitionKey = portraitKey,
                size = 132.dp, shape = RoundedCornerShape(18.dp)
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = collection.qari.name,
                modifier = Modifier.semantics { heading() },
                style = DisplaySerifStyle.copy(fontSize = 30.sp, lineHeight = 36.sp),
                color = colors.onSurface, textAlign = TextAlign.Center
            )
            collection.qari.arabicName?.takeIf { it.isNotBlank() }?.let { arabic ->
                Text(
                    text = arabic, fontFamily = ArabicFontFamily, fontSize = 20.sp, lineHeight = 30.sp,
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(meta, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            val playPress = remember { MutableInteractionSource() }
            Surface(
                onClick = onPlay, enabled = playEnabled, interactionSource = playPress,
                modifier = Modifier.pressScale(playPress, 0.95f), shape = CircleShape,
                color = if (playEnabled) colors.onSurface else colors.surfaceVariant,
                contentColor = if (playEnabled) colors.surface else colors.onSurfaceVariant
            ) {
                Row(Modifier.padding(horizontal = 22.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_play), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(9.dp))
                    Text(
                        if (loadingAudio) text.s("Memuat audio…", "Loading audio…") else text.s("Putar tilawah", "Play recitation"),
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun QariHeroSkeleton(loading: Boolean) {
    val colors = MaterialTheme.colorScheme
    val text = LocalAppText.current
    EditorialCard(radius = 28.dp, tint = 0.18f) {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.size(132.dp).background(colors.surfaceVariant, RoundedCornerShape(18.dp)))
            Spacer(Modifier.height(14.dp))
            Text(
                text = if (loading) text.s("Memuat profil qari…", "Loading reciter profile…") else text.s("Profil qari tidak ditemukan.", "Reciter profile not found."),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EditionSection(
    collection: QariCollection,
    selected: Recitation?,
    onSelect: (Recitation) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val text = LocalAppText.current
    Column(modifier = Modifier.fillMaxWidth().padding(top = 22.dp)) {
        Text(
            text = text.s("EDISI TILAWAH", "RECITATION EDITIONS"),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.3.sp,
            color = colors.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            collection.recitations.forEach { recitation ->
                val isSelected = recitation.id == selected?.id
                val press = remember { MutableInteractionSource() }
                Surface(
                    selected = isSelected,
                    onClick = { onSelect(recitation) },
                    interactionSource = press,
                    modifier = Modifier.pressScale(press, 0.95f),
                    shape = CircleShape,
                    color = if (isSelected) colors.onBackground else colors.surfaceVariant,
                    contentColor = if (isSelected) colors.background else colors.onSurfaceVariant,
                    border = if (isSelected) null else BorderStroke(1.dp, colors.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp)) {
                        Text(
                            text = recitation.riwayah.name,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                        Text(
                            text = recitation.style.displayLabel(text.english) + " · " + recitation.surahCount + "/114",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) colors.background.copy(alpha = 0.72f) else colors.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SurahHeader(recitation: Recitation?, loading: Boolean) {
    val colors = MaterialTheme.colorScheme
    val text = LocalAppText.current
    Column(modifier = Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = text.s("114 Surah", "114 Surahs"),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onBackground
                )
                Text(
                    text = if (loading) text.s("Memuat edisi audio…", "Loading audio editions…") else text.s("Pilih surah untuk mendengar atau membaca.", "Choose a surah to listen or read."),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            val coverage = recitation?.surahCount ?: 0
            Surface(
                shape = CircleShape,
                color = colors.surfaceVariant,
                border = BorderStroke(1.dp, colors.outlineVariant)
            ) {
                Text(
                    text = coverage.toString() + " / 114",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
        if (recitation != null && recitation.surahCount in 1 until 114) {
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { (recitation.surahCount / 114f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = colors.onBackground,
                trackColor = colors.onBackground.fade(0.12f)
            )
        }
    }
}

@Composable
private fun SurahPlayRow(
    surah: SurahMeta,
    available: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    loading: Boolean,
    onPlay: () -> Unit,
    onToggle: () -> Unit,
    onOpenText: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val text = LocalAppText.current
    val press = remember { MutableInteractionSource() }
    Surface(
        onClick = if (available) onPlay else onOpenText,
        interactionSource = press,
        modifier = Modifier.fillMaxWidth().pressScale(press),
        shape = RoundedCornerShape(16.dp),
        color = if (isCurrent) colors.surfaceVariant else Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isCurrent) colors.onBackground else colors.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (isPlaying) PlaybackBars(colors.background, Modifier.size(18.dp)) else Text(
                    text = surah.number.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        isCurrent -> colors.background
                        available -> colors.onBackground
                        else -> colors.onSurfaceVariant
                    }
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = surah.latinName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (loading) {
                        text.s("Memuat audio…", "Loading audio…")
                    } else if (isCurrent) {
                        if (isPlaying) text.s("Sedang diputar", "Now playing") else text.s("Dijeda", "Paused")
                    } else {
                        val subtitle = if (available) surah.translatedName(text.english) else text.s("Tanpa audio", "No audio")
                        subtitle + " · " + text.s("${surah.ayahCount} ayat", "${surah.ayahCount} verses")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isCurrent) colors.onBackground else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            if (available) {
                Surface(
                    onClick = onToggle,
                    shape = CircleShape,
                    color = colors.onBackground
                ) {
                    Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        ActionIcon(
                            icon = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                            description = if (isPlaying) {
                                text.s("Jeda ${surah.latinName}", "Pause ${surah.latinName}")
                            } else {
                                text.s("Putar ${surah.latinName}", "Play ${surah.latinName}")
                            },
                            tint = colors.background,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.width(2.dp))
            }
            Surface(
                onClick = onOpenText,
                shape = CircleShape,
                color = Color.Transparent
            ) {
                Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_book_open),
                        contentDescription = text.s("Buka bacaan ${surah.latinName}", "Open reading for ${surah.latinName}"),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
