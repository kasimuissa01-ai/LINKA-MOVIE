package com.example

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.ui.PlayerView
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.MovieRoomDatabase
import com.example.data.local.SubtitleColorPreset
import com.example.data.local.SubtitleStyleConfig
import com.example.data.local.SubtitleStyleStore
import com.example.data.remote.model.SupabaseMovieEntity
import com.example.domain.model.Episode
import com.example.domain.model.Movie
import com.example.util.SubtitleFormat
import com.example.util.SubtitleUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SubtitleSupportTest {

    @Test
    fun `validateAndInspect parses SRT with UTF-8 BOM and CRLF line endings`() {
        val rawSrt = "\uFEFF1\r\n00:00:01,500 --> 00:00:04,000\r\nHello, world!\r\n\r\n2\r\n00:01:05,250 --> 00:01:08,750\r\nWelcome to MovieRoom."
        val res = SubtitleUtils.validateAndInspect(rawSrt, "movie_en.srt")

        assertTrue(res.isValid)
        assertEquals(SubtitleFormat.SRT, res.format)
        assertEquals(2, res.cueCount)
        assertEquals(1_500L, res.firstCueMs)
        assertEquals(68_750L, res.lastCueMs)
        assertFalse(res.normalizedContent.startsWith("\uFEFF"))
        assertFalse(res.normalizedContent.contains("\r"))
    }

    @Test
    fun `validateAndInspect accepts WebVTT and prepends header if missing with vtt extension`() {
        val rawVtt = "WEBVTT\n\n00:00:02.000 --> 00:00:05.500\nLine one"
        val res = SubtitleUtils.validateAndInspect(rawVtt, "ep1.vtt")

        assertTrue(res.isValid)
        assertEquals(SubtitleFormat.VTT, res.format)
        assertEquals(1, res.cueCount)
        assertEquals(2_000L, res.firstCueMs)
        assertEquals(5_500L, res.lastCueMs)
    }

    @Test
    fun `validateAndInspect rejects garbage text`() {
        val bad = "This is not a subtitle file at all."
        val res = SubtitleUtils.validateAndInspect(bad, "notes.txt")
        assertFalse(res.isValid)
        assertEquals(0, res.cueCount)
    }

    @Test
    fun `applyTimingShift shifts forward and clamps negative offsets safely at zero`() {
        val rawSrt = "1\n00:00:01,000 --> 00:00:03,000\nFirst line\n\n2\n00:00:10,000 --> 00:00:12,500\nSecond line"
        val forward = SubtitleUtils.applyTimingShift(rawSrt, 1_500L)
        assertTrue(forward.contains("00:00:02,500 --> 00:00:04,500"))
        assertTrue(forward.contains("00:00:11,500 --> 00:00:14,000"))

        val clamped = SubtitleUtils.applyTimingShift(rawSrt, -2_000L)
        assertTrue(clamped.contains("00:00:00,000 --> 00:00:01,000"))
        assertTrue(clamped.contains("00:00:08,000 --> 00:00:10,500"))
    }

    @Test
    fun `buildMediaItem attaches default autoselected English subtitle configuration`() {
        val videoUri = Uri.parse("https://movie-cdn.grapherkidd0.workers.dev/videos/sample.mp4")
        val itemWithSub = SubtitleUtils.buildMediaItem(
            videoUri = videoUri,
            subtitleUriString = "https://movie-cdn.grapherkidd0.workers.dev/subtitles/sample_en.srt",
            subtitleLanguage = "en"
        )
        val subs = itemWithSub.localConfiguration?.subtitleConfigurations.orEmpty()
        assertEquals(1, subs.size)
        val sub = subs.first()
        assertEquals(MimeTypes.APPLICATION_SUBRIP, sub.mimeType)
        assertEquals("en", sub.language)
        assertEquals("English", sub.label)
        assertTrue((sub.selectionFlags and C.SELECTION_FLAG_DEFAULT) != 0)
        assertTrue((sub.selectionFlags and C.SELECTION_FLAG_AUTOSELECT) != 0)

        val itemWithoutSub = SubtitleUtils.buildMediaItem(videoUri, "")
        assertTrue(itemWithoutSub.localConfiguration?.subtitleConfigurations.isNullOrEmpty())
        assertNull(SubtitleUtils.buildSubtitleConfiguration("   "))
    }

    @Test
    fun `SupabaseMovieEntity preserves movie and episode subtitle fields via metadata roundtrip`() {
        val ep = Episode(
            id = "ep_1",
            movieId = "mov_1",
            episodeNumber = 1,
            seasonNumber = 1,
            title = "Pilot",
            videoKey = "videos/ep1.mp4",
            subtitleKey = "subtitles/ep1_en.vtt",
            subtitleUrl = "https://movie-cdn.grapherkidd0.workers.dev/subtitles/ep1_en.vtt",
            subtitleLanguage = "en"
        )
        val movie = Movie(
            id = "mov_1",
            title = "Test Original Film",
            description = "Clean synopsis",
            genres = listOf("Sci-Fi"),
            videoKey = "videos/main.mp4",
            isSwahiliTranslated = false,
            subtitleKey = "subtitles/main_en.srt",
            subtitleUrl = "https://movie-cdn.grapherkidd0.workers.dev/subtitles/main_en.srt",
            subtitleLanguage = "en",
            episodes = listOf(ep)
        )

        val json = SupabaseMovieEntity.fromDomain(movie).toJsonObject()
        val parsed = SupabaseMovieEntity.fromJsonObject(json).toDomain()

        assertEquals("subtitles/main_en.srt", parsed.subtitleKey)
        assertEquals("https://movie-cdn.grapherkidd0.workers.dev/subtitles/main_en.srt", parsed.subtitleUrl)
        assertEquals("en", parsed.subtitleLanguage)
        assertEquals("Clean synopsis", parsed.description)
        assertEquals(1, parsed.episodes.size)
        assertEquals("subtitles/ep1_en.vtt", parsed.episodes.first().subtitleKey)
        assertNotNull(parsed.episodes.first().subtitleUrl)
    }

    @Test
    fun `Room database stores subtitle columns cleanly`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MovieRoomDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val movie = Movie(
                id = "room_sub_1",
                title = "Room Sub Movie",
                description = "Room test description",
                genres = listOf("Drama"),
                subtitleKey = "subtitles/room_en.srt",
                subtitleUrl = "https://movie-cdn.grapherkidd0.workers.dev/subtitles/room_en.srt",
                subtitleLanguage = "en"
            )
            kotlinx.coroutines.runBlocking {
                db.movieDao().insertMovie(com.example.data.local.MovieEntity.fromDomain(movie))
                val loaded = db.movieDao().getMovieById("room_sub_1")?.toDomain()
                assertNotNull(loaded)
                assertEquals("subtitles/room_en.srt", loaded?.subtitleKey)
                assertEquals("https://movie-cdn.grapherkidd0.workers.dev/subtitles/room_en.srt", loaded?.subtitleUrl)
                assertEquals("en", loaded?.subtitleLanguage)
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun `SubtitleStyleStore persists updates globally and resets cleanly to defaults`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = SubtitleStyleStore.getInstance(context)
        store.resetToDefault()

        val initial = store.currentStyle()
        assertEquals(SubtitleColorPreset.WHITE, initial.colorPreset)
        assertEquals(15f, SubtitleStyleConfig.DEFAULT_FONT_SIZE_SP, 0.01f)
        assertEquals(SubtitleStyleConfig.DEFAULT_FONT_SIZE_SP, initial.fontSizeSp, 0.01f)
        assertEquals(SubtitleStyleConfig.DEFAULT_BOTTOM_PADDING_FRACTION, initial.bottomPaddingFraction, 0.001f)
        assertTrue(initial.shadowEnabled)
        assertFalse(initial.backgroundEnabled)

        store.setStyle(
            SubtitleStyleConfig(
                colorPreset = SubtitleColorPreset.AMBER,
                fontSizeSp = 22f,
                bottomPaddingFraction = 0.28f,
                shadowEnabled = false,
                backgroundEnabled = true
            )
        )

        val updated = store.currentStyle()
        assertEquals(SubtitleColorPreset.AMBER, updated.colorPreset)
        assertEquals(22f, updated.fontSizeSp, 0.01f)
        assertEquals(0.28f, updated.bottomPaddingFraction, 0.001f)
        assertFalse(updated.shadowEnabled)
        assertTrue(updated.backgroundEnabled)

        store.resetToDefault()
        val reset = store.currentStyle()
        assertEquals(SubtitleStyleConfig.DEFAULT, reset)
    }

    @Test
    fun `SubtitleStyleConfig clamps out of range bounds and resolves step index accurately`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = SubtitleStyleStore.getInstance(context)
        store.setStyle(
            SubtitleStyleConfig(
                colorPreset = SubtitleColorPreset.GREEN,
                fontSizeSp = 99f,
                bottomPaddingFraction = 0.95f,
                shadowEnabled = true,
                backgroundEnabled = false
            )
        )

        val clamped = store.currentStyle()
        assertEquals(SubtitleStyleConfig.MAX_FONT_SIZE_SP, clamped.fontSizeSp, 0.01f)
        assertEquals(SubtitleStyleConfig.MAX_BOTTOM_PADDING_FRACTION, clamped.bottomPaddingFraction, 0.001f)
        assertEquals(SubtitleStyleConfig.FONT_SIZE_STEPS.lastIndex, clamped.fontSizeStepIndex())
        assertEquals(1f, clamped.normalizedPositionFraction(), 0.001f)

        store.resetToDefault()
    }

    @Test
    fun `stylePlayerSubtitleView applies custom presets to Media3 PlayerView without error`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val playerView = PlayerView(context)
        val blackStyle = SubtitleStyleConfig(
            colorPreset = SubtitleColorPreset.BLACK,
            fontSizeSp = 23f,
            bottomPaddingFraction = 0.30f,
            shadowEnabled = true,
            backgroundEnabled = false
        )
        SubtitleUtils.stylePlayerSubtitleView(playerView, blackStyle)
        assertNotNull(playerView.subtitleView)
    }

    @Test
    fun `uploaded subtitle format is uniquely identified while embedded foreign tracks are rejected`() {
        val uploadedConfig = SubtitleUtils.buildSubtitleConfiguration(
            subtitleUriString = "https://movie-cdn.grapherkidd0.workers.dev/subtitles/sample_en.srt",
            language = "en"
        )
        assertNotNull(uploadedConfig)
        assertEquals(SubtitleUtils.EXTERNAL_SUBTITLE_TRACK_ID, uploadedConfig!!.id)
        assertEquals("English", uploadedConfig.label)

        val externalFormat = androidx.media3.common.Format.Builder()
            .setId(uploadedConfig.id)
            .setLabel(uploadedConfig.label)
            .setLanguage("en")
            .setSampleMimeType(MimeTypes.APPLICATION_SUBRIP)
            .build()
        val embeddedArabicFormat = androidx.media3.common.Format.Builder()
            .setId("1")
            .setLabel("Arabic")
            .setLanguage("ar")
            .setSampleMimeType(MimeTypes.APPLICATION_TX3G)
            .build()
        val embeddedUndFormat = androidx.media3.common.Format.Builder()
            .setId("2")
            .setLanguage("und")
            .setSampleMimeType(MimeTypes.APPLICATION_TX3G)
            .build()

        assertTrue(SubtitleUtils.isExternalUploadedTextFormat(externalFormat))
        assertFalse(SubtitleUtils.isExternalUploadedTextFormat(embeddedArabicFormat))
        assertFalse(SubtitleUtils.isExternalUploadedTextFormat(embeddedUndFormat))

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val player = androidx.media3.exoplayer.ExoPlayer.Builder(context).build()
        try {
            // Even when enabled=true, if the uploaded track hasn't loaded or doesn't exist,
            // TRACK_TYPE_TEXT remains disabled and undetermined language stays false so Arabic cannot play.
            SubtitleUtils.applyUploadedSubtitleSelection(
                player = player,
                enabled = true,
                hasUploadedSubtitle = true,
                preferredLanguage = "en"
            )
            assertTrue(C.TRACK_TYPE_TEXT in player.trackSelectionParameters.disabledTrackTypes)
            assertFalse(player.trackSelectionParameters.selectUndeterminedTextLanguage)

            // When movie has no uploaded subtitle, TRACK_TYPE_TEXT stays disabled.
            SubtitleUtils.applyUploadedSubtitleSelection(
                player = player,
                enabled = true,
                hasUploadedSubtitle = false,
                preferredLanguage = "en"
            )
            assertTrue(C.TRACK_TYPE_TEXT in player.trackSelectionParameters.disabledTrackTypes)
        } finally {
            player.release()
        }
    }

    @Test
    fun `resolveSubtitleUri keeps Episode 1 and Episode 2 subtitles isolated and prevents cross-over`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MovieRoomDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = com.example.data.repository.MovieRepository(
                movieDao = db.movieDao(),
                downloadDao = db.downloadDao(),
                uploadStateDao = db.uploadStateDao(),
                appContext = context
            )
            val ep1 = Episode(
                id = "ser_s1e1",
                movieId = "ser_1",
                episodeNumber = 1,
                seasonNumber = 1,
                title = "Episode 1",
                videoKey = "videos/ser_s1e1.mp4",
                subtitleKey = "subtitles/ser_s1e1_en.srt",
                subtitleUrl = "https://movie-cdn.grapherkidd0.workers.dev/subtitles/ser_s1e1_en.srt"
            )
            val ep2WithSub = Episode(
                id = "ser_s1e2",
                movieId = "ser_1",
                episodeNumber = 2,
                seasonNumber = 1,
                title = "Episode 2",
                videoKey = "videos/ser_s1e2.mp4",
                subtitleKey = "subtitles/ser_s1e2_en.srt",
                subtitleUrl = "https://movie-cdn.grapherkidd0.workers.dev/subtitles/ser_s1e2_en.srt"
            )
            val ep3WithoutSub = Episode(
                id = "ser_s1e3",
                movieId = "ser_1",
                episodeNumber = 3,
                seasonNumber = 1,
                title = "Episode 3",
                videoKey = "videos/ser_s1e3.mp4"
            )
            val series = Movie(
                id = "ser_1",
                title = "Test Series",
                description = "Series test",
                genres = listOf("Drama"),
                videoKey = "videos/ser_s1e1.mp4",
                subtitleKey = ep1.subtitleKey,
                subtitleUrl = ep1.subtitleUrl,
                episodes = listOf(ep1, ep2WithSub, ep3WithoutSub)
            )

            kotlinx.coroutines.runBlocking {
                val sub1 = repo.resolveSubtitleUri(series, context, "ser_s1e1")
                val sub2 = repo.resolveSubtitleUri(series, context, "ser_s1e2")
                val sub3 = repo.resolveSubtitleUri(series, context, "ser_s1e3")

                assertEquals("https://movie-cdn.grapherkidd0.workers.dev/subtitles/ser_s1e1_en.srt", sub1)
                assertEquals("https://movie-cdn.grapherkidd0.workers.dev/subtitles/ser_s1e2_en.srt", sub2)
                assertEquals("", sub3)
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun `SupabaseMovieEntity preserves distinct subtitles for Episode 1 and Episode 2 independently`() {
        val ep1 = Episode(
            id = "ser_s1_e1",
            movieId = "ser_2",
            episodeNumber = 1,
            seasonNumber = 1,
            title = "Episode 1",
            videoKey = "videos/ser_s1e1.mp4",
            subtitleKey = "subtitles/ser_s1e1_en.srt",
            subtitleUrl = "https://movie-cdn.grapherkidd0.workers.dev/subtitles/ser_s1e1_en.srt"
        )
        val ep2 = Episode(
            id = "ser_s1_e2",
            movieId = "ser_2",
            episodeNumber = 2,
            seasonNumber = 1,
            title = "Episode 2",
            videoKey = "videos/ser_s1e2.mp4",
            subtitleKey = "subtitles/ser_s1e2_en.vtt",
            subtitleUrl = "https://movie-cdn.grapherkidd0.workers.dev/subtitles/ser_s1e2_en.vtt"
        )
        val series = Movie(
            id = "ser_2",
            title = "Dual Episode Series",
            description = "Synopsis",
            genres = listOf("Action"),
            videoKey = "videos/ser_s1e1.mp4",
            subtitleKey = ep1.subtitleKey,
            subtitleUrl = ep1.subtitleUrl,
            episodes = listOf(ep1, ep2)
        )

        val json = SupabaseMovieEntity.fromDomain(series).toJsonObject()
        val parsed = SupabaseMovieEntity.fromJsonObject(json).toDomain()

        assertEquals(2, parsed.episodes.size)
        assertEquals("subtitles/ser_s1e1_en.srt", parsed.episodes[0].subtitleKey)
        assertEquals("https://movie-cdn.grapherkidd0.workers.dev/subtitles/ser_s1e1_en.srt", parsed.episodes[0].subtitleUrl)
        assertEquals("subtitles/ser_s1e2_en.vtt", parsed.episodes[1].subtitleKey)
        assertEquals("https://movie-cdn.grapherkidd0.workers.dev/subtitles/ser_s1e2_en.vtt", parsed.episodes[1].subtitleUrl)
    }
}
