package com.makd.afinity.ui.person.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.makd.afinity.R
import com.makd.afinity.data.models.extensions.primaryBlurHash
import com.makd.afinity.data.models.extensions.primaryImageUrl
import com.makd.afinity.data.models.media.AfinityAudiobook
import com.makd.afinity.data.models.media.AfinityBook
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityMovie
import com.makd.afinity.data.models.media.AfinityMusicVideo
import com.makd.afinity.data.models.media.AfinityPersonDetail
import com.makd.afinity.data.models.media.AfinityShow
import com.makd.afinity.ui.components.AsyncImage
import com.makd.afinity.ui.components.BackdropStyle
import com.makd.afinity.ui.components.CardRow
import com.makd.afinity.ui.components.DetailContentLoading
import com.makd.afinity.ui.components.DetailMenuAction
import com.makd.afinity.ui.components.DetailMoreMenu
import com.makd.afinity.ui.components.FavoriteToggleButton
import com.makd.afinity.ui.components.ImageHeroKind
import com.makd.afinity.ui.components.LandscapeDetailArrangement
import com.makd.afinity.ui.components.LandscapeDetailLayout
import com.makd.afinity.ui.components.LocalDetailReveal
import com.makd.afinity.ui.components.LocalPinnedDrawerStartInset
import com.makd.afinity.ui.components.MediaItemCard
import com.makd.afinity.ui.components.PortraitDetailLayout
import com.makd.afinity.ui.components.PortraitHero
import com.makd.afinity.ui.components.afinitySectionTitleStyle
import com.makd.afinity.ui.components.backdropChainOf
import com.makd.afinity.ui.components.detailReveal
import com.makd.afinity.ui.components.isLandscapeWindow
import com.makd.afinity.ui.components.mediaItemRowHeight
import com.makd.afinity.ui.components.rememberDetailReveal
import com.makd.afinity.ui.components.windowWidthDp
import com.makd.afinity.ui.item.components.shared.OverviewSection
import com.makd.afinity.ui.theme.CardDimensions
import com.makd.afinity.ui.theme.CardDimensions.portraitWidth
import com.makd.afinity.ui.theme.isDarkSurface
import com.makd.afinity.ui.utils.IntentUtils

@Composable
fun PersonDetailContent(
    person: AfinityPersonDetail,
    isLoaded: Boolean,
    movies: List<AfinityMovie>,
    shows: List<AfinityShow>,
    books: List<AfinityBook>,
    audiobooks: List<AfinityAudiobook>,
    musicVideos: List<AfinityMusicVideo>,
    onItemClick: (AfinityItem) -> Unit,
    onToggleFavorite: () -> Unit,
    widthSizeClass: WindowWidthSizeClass,
    modifier: Modifier = Modifier,
    lazyListState: LazyListState = rememberLazyListState(),
    adminActions: List<DetailMenuAction> = emptyList(),
    onShowSnackbar: (String) -> Unit = {},
) {
    val isLandscape = isLandscapeWindow()
    val reveal = rememberDetailReveal(isLoaded = isLoaded)

    CompositionLocalProvider(LocalDetailReveal provides reveal) {
        if (isLandscape) {
            LandscapePersonDetailContent(
                person = person,
                isLoaded = isLoaded,
                movies = movies,
                shows = shows,
                books = books,
                audiobooks = audiobooks,
                musicVideos = musicVideos,
                onItemClick = onItemClick,
                onToggleFavorite = onToggleFavorite,
                modifier = modifier,
                lazyListState = lazyListState,
                adminActions = adminActions,
                onShowSnackbar = onShowSnackbar,
            )
        } else {
            PortraitPersonDetailContent(
                person = person,
                isLoaded = isLoaded,
                movies = movies,
                shows = shows,
                books = books,
                audiobooks = audiobooks,
                musicVideos = musicVideos,
                onItemClick = onItemClick,
                onToggleFavorite = onToggleFavorite,
                widthSizeClass = widthSizeClass,
                modifier = modifier,
                lazyListState = lazyListState,
                adminActions = adminActions,
                onShowSnackbar = onShowSnackbar,
            )
        }
    }
}

@Composable
private fun LandscapePersonDetailContent(
    person: AfinityPersonDetail,
    isLoaded: Boolean,
    movies: List<AfinityMovie>,
    shows: List<AfinityShow>,
    books: List<AfinityBook>,
    audiobooks: List<AfinityAudiobook>,
    musicVideos: List<AfinityMusicVideo>,
    onItemClick: (AfinityItem) -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    lazyListState: LazyListState = rememberLazyListState(),
    adminActions: List<DetailMenuAction> = emptyList(),
    onShowSnackbar: (String) -> Unit = {},
) {
    val screenWidthDp = windowWidthDp()
    val sidebarWidth =
        minOf(
            280.dp,
            (screenWidthDp - LocalPinnedDrawerStartInset.current - 72.dp).coerceAtLeast(160.dp) *
                0.38f,
        )

    LandscapeDetailLayout(
        backdropStyle = BackdropStyle.BlurredPhoto,
        backdrop = backdropChainOf(person.images.primaryImageUrl, person.images.primaryBlurHash),
        listState = lazyListState,
        arrangement = LandscapeDetailArrangement.Sidebar(sidebarWidth),
        modifier = modifier,
        listVerticalArrangement = Arrangement.spacedBy(CardDimensions.RowSectionGap),
        pane = {
            Card(
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(0.dp),
                modifier = Modifier.aspectRatio(2f / 3f),
            ) {
                AsyncImage(
                    imageUrl = person.images.primaryImageUrl,
                    contentDescription = person.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    targetWidth = sidebarWidth,
                    targetHeight = sidebarWidth * 3f / 2f,
                )
            }
        },
        items = {
            item {
                Text(
                    text = person.name,
                    style =
                        MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
            }

            if (!isLoaded) {
                item { DetailContentLoading() }
                return@LandscapeDetailLayout
            }

            item {
                PersonMetadataSection(
                    person = person,
                    onToggleFavorite = onToggleFavorite,
                    adminActions = adminActions,
                    onShowSnackbar = onShowSnackbar,
                    modifier = Modifier.fillMaxWidth().detailReveal(),
                )
            }

            item {
                Column(
                    modifier = Modifier.detailReveal(),
                    verticalArrangement = Arrangement.spacedBy(CardDimensions.RowSectionGap),
                ) {
                    PersonSharedContentBlocks(
                        person = person,
                        movies = movies,
                        shows = shows,
                        books = books,
                        audiobooks = audiobooks,
                        musicVideos = musicVideos,
                        onItemClick = onItemClick,
                        cardWidth = WindowWidthSizeClass.Compact.portraitWidth,
                    )
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortraitPersonDetailContent(
    person: AfinityPersonDetail,
    isLoaded: Boolean,
    movies: List<AfinityMovie>,
    shows: List<AfinityShow>,
    books: List<AfinityBook>,
    audiobooks: List<AfinityAudiobook>,
    musicVideos: List<AfinityMusicVideo>,
    onItemClick: (AfinityItem) -> Unit,
    onToggleFavorite: () -> Unit,
    widthSizeClass: WindowWidthSizeClass,
    modifier: Modifier = Modifier,
    lazyListState: LazyListState = rememberLazyListState(),
    adminActions: List<DetailMenuAction> = emptyList(),
    onShowSnackbar: (String) -> Unit = {},
) {
    val cardWidth = widthSizeClass.portraitWidth

    PortraitDetailLayout(
        hero =
            PortraitHero.Image(
                kind = ImageHeroKind.Photo,
                backdrop =
                    backdropChainOf(person.images.primaryImageUrl, person.images.primaryBlurHash),
                contentDescription = stringResource(R.string.cd_person_image_fmt, person.name),
            ),
        listState = lazyListState,
        modifier = modifier,
        isLoaded = isLoaded,
        title = {
            Text(
                text = person.name,
                style =
                    MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 32.sp,
                    ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        header = {
            PersonMetadataSection(
                person = person,
                onToggleFavorite = onToggleFavorite,
                adminActions = adminActions,
                onShowSnackbar = onShowSnackbar,
                modifier = Modifier.fillMaxWidth(),
            )

            PersonSharedContentBlocks(
                person = person,
                movies = movies,
                shows = shows,
                books = books,
                audiobooks = audiobooks,
                musicVideos = musicVideos,
                onItemClick = onItemClick,
                cardWidth = cardWidth,
            )
        },
        items = {},
    )
}

@Composable
private fun PersonSharedContentBlocks(
    person: AfinityPersonDetail,
    movies: List<AfinityMovie>,
    shows: List<AfinityShow>,
    books: List<AfinityBook>,
    audiobooks: List<AfinityAudiobook>,
    musicVideos: List<AfinityMusicVideo>,
    onItemClick: (AfinityItem) -> Unit,
    cardWidth: Dp,
) {
    if (person.overview.isNotBlank()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.person_biography),
                style = afinitySectionTitleStyle(),
                color = MaterialTheme.colorScheme.onBackground,
            )
            OverviewSection(overview = person.overview)
        }
    }

    if (movies.isNotEmpty()) {
        PersonFilmographySection(
            title = stringResource(R.string.section_movies),
            items = movies,
            onItemClick = onItemClick,
            cardWidth = cardWidth,
        )
    }

    if (shows.isNotEmpty()) {
        PersonFilmographySection(
            title = stringResource(R.string.section_tv_shows),
            items = shows,
            onItemClick = onItemClick,
            cardWidth = cardWidth,
        )
    }

    if (books.isNotEmpty()) {
        PersonFilmographySection(
            title = stringResource(R.string.section_books),
            items = books,
            onItemClick = onItemClick,
            cardWidth = cardWidth,
        )
    }

    if (audiobooks.isNotEmpty()) {
        PersonFilmographySection(
            title = stringResource(R.string.section_audiobooks),
            items = audiobooks,
            onItemClick = onItemClick,
            cardWidth = cardWidth,
            aspectRatio = CardDimensions.ASPECT_RATIO_SQUARE,
        )
    }

    if (musicVideos.isNotEmpty()) {
        PersonFilmographySection(
            title = stringResource(R.string.music_section_music_videos),
            items = musicVideos,
            onItemClick = onItemClick,
            cardWidth = CardDimensions.landscapeCardWidth,
            aspectRatio = CardDimensions.ASPECT_RATIO_LANDSCAPE,
        )
    }
}

@Composable
private fun PersonFilmographySection(
    title: String,
    items: List<AfinityItem>,
    onItemClick: (AfinityItem) -> Unit,
    cardWidth: Dp,
    modifier: Modifier = Modifier,
    aspectRatio: Float = CardDimensions.ASPECT_RATIO_PORTRAIT,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(CardDimensions.RowTitleGap),
    ) {
        Text(
            text = title,
            style = afinitySectionTitleStyle(),
            color = MaterialTheme.colorScheme.onBackground,
        )

        CardRow(modifier = Modifier.height(mediaItemRowHeight(items, cardWidth, aspectRatio))) {
            items(items = items, key = { item -> item.id }) { item ->
                FilmographyItemCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    cardWidth = cardWidth,
                    aspectRatio = aspectRatio,
                )
            }
        }
    }
}

@Composable
private fun FilmographyItemCard(
    item: AfinityItem,
    onClick: () -> Unit,
    cardWidth: Dp,
    modifier: Modifier = Modifier,
    aspectRatio: Float = CardDimensions.ASPECT_RATIO_PORTRAIT,
) {
    MediaItemCard(
        item = item,
        onClick = onClick,
        modifier = modifier,
        cardWidth = cardWidth,
        aspectRatio = aspectRatio,
    )
}

@Composable
private fun PersonMetadataSection(
    person: AfinityPersonDetail,
    onToggleFavorite: () -> Unit,
    adminActions: List<DetailMenuAction>,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val datePattern = stringResource(R.string.person_date_fmt)
        val formatter =
            remember(datePattern) { java.time.format.DateTimeFormatter.ofPattern(datePattern) }

        person.premiereDate?.let { birthday ->
            val isDeceased = person.endDate != null
            Text(
                text =
                    if (isDeceased) {
                        stringResource(
                            R.string.person_born_deceased_fmt,
                            birthday.format(formatter),
                        )
                    } else {
                        val age =
                            java.time.Period.between(
                                    birthday.toLocalDate(),
                                    java.time.LocalDate.now(),
                                )
                                .years
                        pluralStringResource(
                            R.plurals.person_born_fmt,
                            age,
                            birthday.format(formatter),
                            age,
                        )
                    },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        person.endDate?.let { deathDate ->
            val age =
                person.premiereDate?.let { birthday ->
                    java.time.Period.between(birthday.toLocalDate(), deathDate.toLocalDate()).years
                }
            Text(
                text =
                    if (age != null) {
                        pluralStringResource(
                            R.plurals.person_died_fmt,
                            age,
                            deathDate.format(formatter),
                            age,
                        )
                    } else {
                        stringResource(R.string.person_died_no_age_fmt, deathDate.format(formatter))
                    },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        person.productionLocations.firstOrNull()?.let { birthplace ->
            val context = LocalContext.current
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier =
                    Modifier.clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        role = Role.Button,
                    ) {
                        IntentUtils.openMapLocation(context, birthplace) {
                            onShowSnackbar(context.getString(it))
                        }
                    },
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_map_pin),
                    contentDescription = stringResource(R.string.cd_birthplace),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.person_birthplace_fmt, birthplace),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        PersonActionsRow(
            person = person,
            onToggleFavorite = onToggleFavorite,
            adminActions = adminActions,
        )
    }
}

@Composable
private fun PersonActionsRow(
    person: AfinityPersonDetail,
    onToggleFavorite: () -> Unit,
    adminActions: List<DetailMenuAction>,
) {
    val context = LocalContext.current
    val onDark = isDarkSurface()
    val externalUrls = person.externalUrls.orEmpty().filter { it.url != null }

    Row(
        modifier = Modifier.fillMaxWidth().offset(x = (-8).dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FavoriteToggleButton(isFavorite = person.favorite, onClick = onToggleFavorite)
        if (externalUrls.isNotEmpty()) {
            VerticalDivider(
                modifier = Modifier.height(24.dp).padding(horizontal = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }
        externalUrls.forEach { externalUrl ->
            val url = externalUrl.url ?: return@forEach
            val lowerUrl = url.lowercase()

            val iconRes =
                when {
                    "anidb" in lowerUrl ->
                        if (onDark) R.drawable.ic_anidb_light else R.drawable.ic_anidb_dark
                    "comicvine" in lowerUrl -> R.drawable.ic_comicvine
                    "imdb" in lowerUrl -> R.drawable.ic_imdb_logo
                    "themoviedb.org" in lowerUrl -> R.drawable.ic_tmdb
                    "tvdb" in lowerUrl -> R.drawable.ic_tvdb
                    "trakt" in lowerUrl -> R.drawable.ic_trakt
                    "tvmaze" in lowerUrl -> R.drawable.ic_tvmaze
                    else -> R.drawable.ic_link
                }

            Box(
                modifier =
                    Modifier.clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = { IntentUtils.openWebLink(context, url) },
                        )
                        .padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = iconRes),
                    contentDescription =
                        externalUrl.name ?: stringResource(R.string.cd_external_link),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height(16.dp),
                )
            }
        }
        if (adminActions.isNotEmpty()) {
            Spacer(modifier = Modifier.weight(1f))
            DetailMoreMenu(actions = adminActions)
        }
    }
}
