package com.makd.afinity.ui.item.components.shared

import com.makd.afinity.testutil.TestMediaFixtures.testMovie
import com.makd.afinity.testutil.TestMediaFixtures.testSource
import com.makd.afinity.testutil.TestMediaFixtures.testStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaLanguageFlagsTest {

    @Test
    fun `normalizeLanguageCode maps ISO-639-2 bibliographic and terminologic codes to uppercase ISO-639-1`() {
        assertEquals("EN", normalizeLanguageCode("eng"))
        assertEquals("JA", normalizeLanguageCode("jpn"))
        assertEquals("FR", normalizeLanguageCode("fre"))
        assertEquals("FR", normalizeLanguageCode("fra"))
        assertEquals("DE", normalizeLanguageCode("ger"))
        assertEquals("ZH", normalizeLanguageCode("chi"))
        assertEquals("NL", normalizeLanguageCode("dut"))
        assertEquals("CS", normalizeLanguageCode("cze"))
        assertEquals("EL", normalizeLanguageCode("gre"))
        assertEquals("FA", normalizeLanguageCode("per"))
        assertEquals("IS", normalizeLanguageCode("ice"))
        assertEquals("EU", normalizeLanguageCode("baq"))
        assertEquals("UNKNOWN_TAG", normalizeLanguageCode("unknown_tag"))
    }

    @Test
    fun `languageChips deduplicates equivalent codes, skips blank root mis, and preserves NoLanguage and Unidentified`() {
        val source =
            testSource(
                id = "src-1",
                mediaStreams =
                    listOf(
                        testStream(index = 0, type = MediaStreamType.AUDIO, language = "eng"),
                        testStream(index = 1, type = MediaStreamType.AUDIO, language = "en-US"),
                        testStream(index = 2, type = MediaStreamType.AUDIO, language = "fre"),
                        testStream(index = 3, type = MediaStreamType.AUDIO, language = "fra"),
                        testStream(index = 4, type = MediaStreamType.AUDIO, language = "  "),
                        testStream(index = 5, type = MediaStreamType.AUDIO, language = "root"),
                        testStream(index = 6, type = MediaStreamType.AUDIO, language = "mis"),
                        testStream(index = 7, type = MediaStreamType.AUDIO, language = "zxx"),
                        testStream(index = 8, type = MediaStreamType.AUDIO, language = "zxx"),
                        testStream(index = 9, type = MediaStreamType.AUDIO, language = "und"),
                        testStream(index = 10, type = MediaStreamType.AUDIO, language = "und"),
                        testStream(index = 11, type = MediaStreamType.SUBTITLE, language = "jpn"),
                    ),
            )
        val movie = testMovie(sources = listOf(source))

        assertEquals(
            listOf(
                LanguageChip.Code("EN"),
                LanguageChip.Code("FR"),
                LanguageChip.NoLanguage,
                LanguageChip.Unidentified,
            ),
            languageChips(movie, MediaStreamType.AUDIO, selectedSourceId = "src-1"),
        )
        assertEquals(
            listOf(LanguageChip.Code("JA")),
            languageChips(movie, MediaStreamType.SUBTITLE, selectedSourceId = "src-1"),
        )
    }
}
