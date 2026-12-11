package com.quriva.app.data

import android.app.Application
import android.content.ContextWrapper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
@SQLiteMode(SQLiteMode.Mode.LEGACY)
@ConscryptMode(ConscryptMode.Mode.OFF)
class FeatureDataTest {
    @get:Rule val cacheFiles = TemporaryFolder()

    @Test fun everyBundledCollectionEntryHasBothCatalogLabels() {
        val context: Application = RuntimeEnvironment.getApplication()
        val readings = IslamicContentRepository.content(context)
        val names = IslamicContentRepository.asmaulHusna(context)
        assertEquals(97, readings.size)
        assertEquals(99, names.size)
        for (english in listOf(false, true)) {
            assertTrue(readings.all { it.displayTitle(english).isNotBlank() && it.displayCategory(english).isNotBlank() })
            assertTrue(names.all { it.displayMeaning(english).isNotBlank() })
        }
        assertEquals("Doa Sebelum Tidur", readings.first().displayTitle(false))
        assertEquals("Before sleeping", readings.first().displayTitle(true))
    }

    @Test fun quranifyEditionsUseThePublishedRecordingIdsAndCoverage() {
        val context: Application = RuntimeEnvironment.getApplication()
        val catalog = QariCatalogRepository.get(context).bundled()
        val profiles = catalog.all.filter { it.qari.provenance.providerId == "quranify" }
        val editions = profiles.flatMap { it.recitations }
        assertEquals(92, profiles.size)
        assertEquals(92, editions.size)
        assertEquals(9366, editions.sumOf { it.surahCount })
        assertEquals(69, editions.count { it.availability.isComplete })
        assertEquals(setOf("quranify:21202", "quranify:21204", "quranify:21206"),
            catalog.featured.filter { it.qari.provenance.providerId == "quranify" }.map { it.qari.id }.toSet())
        assertEquals(catalog.all.size, catalog.all.distinctBy { it.playbackReciterId }.size)
        assertEquals(12, catalog.all.count { it.qari.provenance.providerName == "Way2Quran" })

        fun checkEdition(id: String, moshaf: String, count: Int, vararg samples: Pair<Int, String>): Recitation {
            val collection = requireNotNull(catalog.findById("quranify:$id"))
            val edition = collection.recitations.single()
            assertEquals("Quranify", collection.qari.provenance.providerName)
            assertTrue(collection.qari.portraitUrl.orEmpty().startsWith("https://media.quranify.pro/images/reciters/$id/"))
            assertNull(collection.quranComReciterId(edition))
            assertEquals(count, edition.surahCount)
            val base = "https://media.quranify.pro/audio/reciter_audios/$id/$moshaf/"
            for ((surah, recording) in samples) assertEquals("$base$recording.mp3", edition.audioAsset(surah)?.url)
            for (surah in edition.availability.surahNumbers) assertEquals("quranify", edition.audioAsset(surah)?.provider)
            return edition
        }
        checkEdition("21206", "100007", 114, 1 to "17507", 78 to "17482", 114 to "17506")
        checkEdition("21204", "100006", 114, 1 to "17278", 114 to "17392")
        val jaber = checkEdition("21202", "100005", 18, 2 to "17313", 96 to "17277")
        assertNull(jaber.audioAsset(1))
        assertNull(jaber.audioAsset(114))
        checkEdition("123", "123", 114, 1 to "9159", 114 to "9274")
        val warsh = checkEdition("51", "52", 114, 1 to "3581")
        assertEquals("warsh-an-nafi", warsh.riwayah.id)
        val duri = checkEdition("138", "138", 114, 1 to "1634")
        assertEquals("ad-duri-an-abu-amr", duri.riwayah.id)
        assertTrue(catalog.findById("quranify:1039")?.qari?.biographies?.get("en").orEmpty().startsWith("Alaa Aqel is"))
        val mishary = requireNotNull(catalog.findById("quranify:123")).qari
        assertEquals(setOf("en", "ar", "ru"), mishary.biographies.keys)
        assertTrue(mishary.biographies.getValue("ar").startsWith("مشاري راشد العفاسي"))
        assertTrue(mishary.biographies.getValue("ru").startsWith("Мишари Рашид"))
        assertEquals("@alafasy", mishary.socialLinks.single { it.platform == "instagram" }.label)
    }

    @Test fun existingWay2QuranCachesCoexistWithQuranifyProfiles() = runBlocking {
        val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getFilesDir() = cacheFiles.root
        }
        val repository = QariCatalogRepository(context)
        val way2 = "way2quran:khalifa-al-taniji"
        val photo = "https://media.way2quran.com/imgs/khalifa-al-taniji.jpg"
        context.filesDir.resolve("qari_directory_way2quran_v1.json").writeText("""
            {"version":1,"items":[{"id":"$way2","slug":"khalifa-al-taniji","name":"Khalifa Al Taniji","portraitUrl":"$photo"}]}
        """.trimIndent())
        val provenance = """{"providerId":"way2quran","providerName":"Way2Quran","sourceUrl":"https://way2quran.com"}"""
        context.filesDir.resolve("qari_catalog_way2quran_v3.json").writeText("""
            {"version":2,"qaris":[{
              "qari":{"id":"$way2","providerId":1234,"name":"Khalifa Al Taniji","provenance":$provenance},
              "recitations":[{"id":"$way2:hafs-an-asim","qariId":"$way2","riwayah":{"id":"hafs-an-asim","name":"Hafs"},
                "availability":[2],"audioUrlTemplate":"https://media.way2quran.com/khalifa-al-taniji/hafs-an-asim/{surah}.mp3","provenance":$provenance}]
            }]}
        """.trimIndent())
        val previous = QariCatalogStore.current() ?: repository.bundled()
        try {
            val catalog = repository.load()
            assertFalse(catalog.stale)
            val matches = repository.searchDirectory("Khalifa Al Taniji", 1)
            assertFalse(matches.fromFallback)
            assertEquals(setOf(way2, "quranify:21204"), matches.items.map { it.id }.toSet())
            assertEquals("https://media.way2quran.com/khalifa-al-taniji/hafs-an-asim/002.mp3",
                repository.loadDetail(way2)?.preferredRecitation?.audioAsset(2)?.url)
            assertEquals("quranify", repository.loadDetail("quranify:21204")?.preferredRecitation?.audioAsset(2)?.provider)
            val providerIds = catalog.all.filter { it.qari.provenance.providerId == "quranify" }.map { it.qari.id }.toSet()
            assertEquals(providerIds, repository.searchDirectory("Quranify", 1).items.map { it.id }.toSet())
            assertEquals("quranify:21202", repository.searchDirectory("Джабир Аль-Кайтан", 1).items.single().id)
        } finally {
            QariCatalogStore.publish(previous)
        }
    }

    @Test fun eachQuranifyQueueContainsOnlyThatEditionsPublishedRecordingsInQuranOrder() {
        val context: Application = RuntimeEnvironment.getApplication()
        val profiles = QariCatalogRepository.get(context).bundled().all.filter { it.qari.provenance.providerId == "quranify" }
        val surahs = QuranRepository.getSurahs(context)
        for (profile in profiles) {
            for (edition in profile.recitations) {
                assertNull(edition.id, profile.quranComReciterId(edition))
                val queue = profile.recordingQueue(edition, surahs)
                val recordings = requireNotNull(edition.recordingIds).toSortedMap()
                assertEquals(edition.id, recordings.size, queue.size)
                for ((item, recording) in queue.zip(recordings.entries)) {
                    val extras = requireNotNull(item.mediaMetadata.extras)
                    assertEquals(edition.id, extras.getString(SurahAudioPlayer.EXTRA_EDITION))
                    assertEquals(profile.playbackReciterId, extras.getInt(SurahAudioPlayer.EXTRA_RECITER))
                    assertEquals(recording.key, extras.getInt(SurahAudioPlayer.EXTRA_SURAH))
                    assertEquals("quranify", extras.getString(SurahAudioPlayer.EXTRA_SOURCE))
                    assertEquals("${edition.baseUrl.trimEnd('/')}/${recording.value}.mp3", item.localConfiguration?.uri.toString())
                }
            }
        }
    }

    @Test fun remindersCountLocalDatesAndUseTheCalendarEventLabels() {
        val late = Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, 31, 23, 50) }
        val midnight = (late.clone() as Calendar).apply { add(Calendar.MINUTE, 10) }
        assertEquals(1L, IslamicCalendar.calendarDaysUntil(late.timeInMillis, midnight.timeInMillis))
        assertEquals(0L, IslamicCalendar.calendarDaysUntil(midnight.timeInMillis, late.timeInMillis))
        val eid = IslamicCalendar.events.single { it.id == "eid-fitr" }
        assertEquals("Idulfitri", eid.displayName(false))
        assertEquals("Eid al-Fitr", eid.displayName(true))
    }

    @Test fun keyboardReferencesRespectChapterBoundaries() {
        val context: Application = RuntimeEnvironment.getApplication()
        assertEquals(2 to 255, QuranRepository.validVerseReference(context, " 002:255 "))
        assertEquals(114 to 6, QuranRepository.validVerseReference(context, "114:6"))
        for (invalid in listOf("1:0", "0:1", "1:8", "2:287", "115:1", "1:", "Allah")) {
            assertNull(invalid, QuranRepository.validVerseReference(context, invalid))
        }
    }
}
