package com.makd.afinity.ui.item.components.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.makd.afinity.R
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinitySources
import org.jellyfin.sdk.model.api.MediaStreamType

private val ISO_639_2_TO_1 =
    mapOf(
        "eng" to "EN",
        "jpn" to "JA",
        "spa" to "ES",
        "fra" to "FR",
        "fre" to "FR",
        "deu" to "DE",
        "ger" to "DE",
        "zho" to "ZH",
        "chi" to "ZH",
        "ita" to "IT",
        "por" to "PT",
        "rus" to "RU",
        "kor" to "KO",
        "ara" to "AR",
        "hin" to "HI",
        "ben" to "BN",
        "nld" to "NL",
        "dut" to "NL",
        "pol" to "PL",
        "tur" to "TR",
        "swe" to "SV",
        "dan" to "DA",
        "nor" to "NO",
        "nob" to "NB",
        "nno" to "NN",
        "fin" to "FI",
        "hun" to "HU",
        "ces" to "CS",
        "cze" to "CS",
        "ell" to "EL",
        "gre" to "EL",
        "ron" to "RO",
        "rum" to "RO",
        "slk" to "SK",
        "slo" to "SK",
        "fas" to "FA",
        "per" to "FA",
        "ind" to "ID",
        "msa" to "MS",
        "may" to "MS",
        "tha" to "TH",
        "vie" to "VI",
        "ukr" to "UK",
        "heb" to "HE",
        "tam" to "TA",
        "tel" to "TE",
        "mal" to "ML",
        "cat" to "CA",
        "bul" to "BG",
        "hrv" to "HR",
        "srp" to "SR",
        "slv" to "SL",
        "lit" to "LT",
        "lav" to "LV",
        "est" to "ET",
        "tgl" to "TL",
        "mya" to "MY",
        "bur" to "MY",
        "cym" to "CY",
        "wel" to "CY",
        "isl" to "IS",
        "ice" to "IS",
        "hye" to "HY",
        "arm" to "HY",
        "kat" to "KA",
        "geo" to "KA",
        "eus" to "EU",
        "baq" to "EU",
        "sqi" to "SQ",
        "alb" to "SQ",
        "mkd" to "MK",
        "mac" to "MK",
        "bod" to "BO",
        "tib" to "BO",
        "mri" to "MI",
        "mao" to "MI",
        "gle" to "GA",
        "pan" to "PA",
        "urd" to "UR",
        "mar" to "MR",
        "guj" to "GU",
        "kan" to "KN",
    )

internal sealed interface LanguageChip {
    data object NoLanguage : LanguageChip

    data object Unidentified : LanguageChip

    data class Code(val text: String) : LanguageChip
}

internal fun normalizeLanguageCode(base: String): String = ISO_639_2_TO_1[base] ?: base.uppercase()

internal fun languageChips(
    item: AfinityItem,
    type: MediaStreamType,
    selectedSourceId: String?,
): List<LanguageChip> {
    val sources = (item as? AfinitySources)?.sources ?: return emptyList()
    val source = sources.find { it.id == selectedSourceId } ?: sources.firstOrNull()
    val seenCodes = LinkedHashSet<String>()
    var hasNoLanguage = false
    var hasUnidentified = false
    val chips = mutableListOf<LanguageChip>()

    source
        ?.mediaStreams
        .orEmpty()
        .filter { it.type == type }
        .forEach { stream ->
            val raw = stream.language.trim()
            if (raw.isBlank()) return@forEach
            val base = raw.lowercase().substringBefore('-')
            if (base.isBlank() || base == "root" || base == "mis") return@forEach
            if (base == "zxx") {
                if (!hasNoLanguage) {
                    hasNoLanguage = true
                    chips.add(LanguageChip.NoLanguage)
                }
                return@forEach
            }
            if (base == "und") {
                if (!hasUnidentified) {
                    hasUnidentified = true
                    chips.add(LanguageChip.Unidentified)
                }
                return@forEach
            }
            val label = normalizeLanguageCode(base)
            if (seenCodes.add(label)) {
                chips.add(LanguageChip.Code(label))
            }
        }
    return chips
}

@Composable
fun MediaLanguageFlagsSection(
    item: AfinityItem,
    modifier: Modifier = Modifier,
    selectedSourceId: String? = null,
) {
    val audio =
        remember(item, selectedSourceId) {
            languageChips(item, MediaStreamType.AUDIO, selectedSourceId)
        }
    val subtitles =
        remember(item, selectedSourceId) {
            languageChips(item, MediaStreamType.SUBTITLE, selectedSourceId)
        }
    if (audio.isEmpty() && subtitles.isEmpty()) return

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (audio.isNotEmpty()) {
            LanguageFlagRow(
                label = stringResource(R.string.media_languages_audio),
                chips = audio,
            )
        }
        if (subtitles.isNotEmpty()) {
            LanguageFlagRow(
                label = stringResource(R.string.media_languages_subtitles),
                chips = subtitles,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaLanguageFlagsCompact(
    item: AfinityItem,
    modifier: Modifier = Modifier,
    selectedSourceId: String? = null,
) {
    val audio =
        remember(item, selectedSourceId) {
            languageChips(item, MediaStreamType.AUDIO, selectedSourceId)
        }
    val subtitles =
        remember(item, selectedSourceId) {
            languageChips(item, MediaStreamType.SUBTITLE, selectedSourceId)
        }
    if (audio.isEmpty() && subtitles.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (audio.isNotEmpty()) {
            LanguageCluster(
                label = stringResource(R.string.media_languages_audio),
                chips = audio,
            )
        }
        if (subtitles.isNotEmpty()) {
            LanguageCluster(
                label = stringResource(R.string.media_languages_subtitles),
                chips = subtitles,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageCluster(label: String, chips: List<LanguageChip>) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
        chips.forEach { chip ->
            LanguageChipItem(chip = chip, modifier = Modifier.align(Alignment.CenterVertically))
        }
    }
}

fun hasLanguageChips(item: AfinityItem, type: MediaStreamType, selectedSourceId: String?): Boolean =
    languageChips(item, type, selectedSourceId).isNotEmpty()

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanguageChipsRow(
    item: AfinityItem,
    type: MediaStreamType,
    selectedSourceId: String?,
    modifier: Modifier = Modifier,
) {
    val chips =
        remember(item, type, selectedSourceId) { languageChips(item, type, selectedSourceId) }
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        chips.forEach { chip ->
            LanguageChipItem(chip = chip, modifier = Modifier.align(Alignment.CenterVertically))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageFlagRow(label: String, chips: List<LanguageChip>) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
        chips.forEach { chip ->
            LanguageChipItem(chip = chip, modifier = Modifier.align(Alignment.CenterVertically))
        }
    }
}

@Composable
private fun LanguageChipItem(chip: LanguageChip, modifier: Modifier = Modifier) {
    val text =
        when (chip) {
            LanguageChip.NoLanguage -> stringResource(R.string.media_language_none)
            LanguageChip.Unidentified -> stringResource(R.string.media_language_unidentified)
            is LanguageChip.Code -> chip.text
        }
    LanguageCodeChip(text = text, modifier = modifier)
}

@Composable
private fun LanguageCodeChip(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            modifier
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}
