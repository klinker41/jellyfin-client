package com.makd.afinity.ui.settings.servers

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.makd.afinity.R
import com.makd.afinity.ui.components.AfinityActionMenu
import com.makd.afinity.ui.components.AfinityIconButton as IconButton
import com.makd.afinity.ui.components.DetailMenuAction
import com.makd.afinity.ui.components.connectionIndicatorColor
import com.makd.afinity.ui.components.connectionLabel
import com.makd.afinity.ui.components.connectionTypeIcon
import com.makd.afinity.ui.utils.LocalIsTelevision
import com.makd.afinity.ui.utils.rowClickWithTvMenu

@Composable
fun ServerCard(
    serverWithCount: ServerWithUserCount,
    onClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    ElevatedCard(
        modifier =
            modifier.rowClickWithTvMenu(
                onClick = onClick,
                onOpenMenu = { menuExpanded = true },
                phoneIndication = LocalIndication.current,
            ),
        shape = RoundedCornerShape(20.dp),
        colors =
            CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val connectionType = serverWithCount.currentConnectionType
                val isActive = serverWithCount.isActiveServer
                val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                val cardColor = MaterialTheme.colorScheme.surfaceContainerLow

                Box(modifier = Modifier.size(44.dp)) {
                    Box(
                        modifier =
                            Modifier.matchParentSize()
                                .background(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    RoundedCornerShape(12.dp),
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_server),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Box(
                        modifier =
                            Modifier.align(Alignment.BottomEnd)
                                .offset(x = 3.dp, y = 3.dp)
                                .size(12.dp)
                                .background(cardColor, CircleShape)
                                .padding(2.dp)
                                .background(
                                    if (isActive) connectionIndicatorColor(connectionType)
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    CircleShape,
                                ),
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = serverWithCount.server.name,
                        style =
                            MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        val labelColor =
                            if (isActive) MaterialTheme.colorScheme.onSurfaceVariant else mutedColor
                        Icon(
                            painter = painterResource(id = connectionTypeIcon(connectionType)),
                            contentDescription = null,
                            tint =
                                if (isActive) connectionIndicatorColor(connectionType)
                                else mutedColor,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = connectionLabel(connectionType),
                            style = MaterialTheme.typography.labelSmall,
                            color = labelColor,
                            maxLines = 1,
                        )
                        val address = serverWithCount.currentConnectionUrl.substringAfter("://")
                        if (address.isNotBlank()) {
                            Text(
                                text = " · $address",
                                style = MaterialTheme.typography.labelSmall,
                                color =
                                    if (isActive)
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = 0.7f,
                                        )
                                    else mutedColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_user),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = serverWithCount.userCount.toString(),
                            style =
                                MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Box {
                    if (!LocalIsTelevision.current) {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_dots_vertical),
                                contentDescription = stringResource(R.string.cd_server_options),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    AfinityActionMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        actions =
                            listOf(
                                DetailMenuAction(
                                    label = stringResource(R.string.title_edit_server),
                                    iconRes = R.drawable.ic_edit,
                                    onClick = onEditClick,
                                ),
                                DetailMenuAction(
                                    label = stringResource(R.string.cd_delete_server),
                                    iconRes = R.drawable.ic_delete,
                                    onClick = onDeleteClick,
                                    destructive = true,
                                ),
                            ),
                    )
                }
            }
        }
    }
}
