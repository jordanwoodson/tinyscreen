package io.github.jordanwoodson.tinyscreen.chat.platform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.ui.platformIcon

/** Settings row: which platforms get a chat tab. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlatformChatChoices(hidden: Set<String>, onChange: (Set<String>) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    ListItem(
        headlineContent = { Text("Chat tabs for") },
        supportingContent = {
            Column {
                Text("Kick is always there; the others appear while Destiny is live on them")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlatformChats.PLATFORMS.forEach { platform ->
                        val shown = platform !in hidden
                        FilterChip(
                            selected = shown,
                            onClick = { onChange(if (shown) hidden + platform else hidden - platform) },
                            shape = RoundedCornerShape(8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = scheme.primaryContainer,
                                selectedLabelColor = scheme.onPrimaryContainer,
                                selectedLeadingIconColor = scheme.onPrimaryContainer,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = shown,
                                borderColor = scheme.outlineVariant,
                                selectedBorderColor = scheme.primary,
                                selectedBorderWidth = 1.dp,
                            ),
                            label = { Text(Embed.platformName(platform)) },
                            // A tick while its tab is on, the platform's mark while it's off: not fill alone
                            leadingIcon = if (shown) {
                                { Icon(Icons.Filled.Check, null, modifier = Modifier.size(16.dp)) }
                            } else {
                                platformIcon(platform)?.let { icon -> { Icon(painterResource(icon), null, modifier = Modifier.size(16.dp)) } }
                            },
                        )
                    }
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
