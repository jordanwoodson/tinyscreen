package io.github.jordanwoodson.tinyscreen.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private data class Link(val label: String, val url: String)

private val navigationLinks = listOf(
    Link("Home", "https://www.destiny.gg/"),
    Link("Merch", "https://www.destiny.gg/merch"),
    Link("TTS Queue", "https://www.destiny.gg/tts"),
    Link("Vestaboard", "https://www.destiny.gg/vestaboard"),
    Link("The Vault", "https://www.destiny.gg/vault"),
    Link("VODs", "https://www.destiny.gg/vods"),
    Link("Events", "https://www.destiny.gg/events"),
)

private val externalLinks = listOf(
    Link("Pragmatic Papers", "https://pragmaticpapers.com/"),
    Link("Schedule", "https://calendar.google.com/calendar/u/0/embed?src=i54j4cu9pl4270asok3mqgdrhk@group.calendar.google.com"),
    Link("Wiki", "https://wiki.destiny.gg/view/Main_Page"),
    Link("Destiny's Notes", "https://publish.obsidian.md/destiny/About"),
    Link("DGGWare", "https://store.steampowered.com/app/2891600/DGGWare/"),
    Link("YouTube", "https://www.destiny.gg/youtube"),
    Link("Kick", "https://kick.com/destiny"),
    Link("Twitter", "https://www.destiny.gg/twitter"),
    Link("Bluesky", "https://bsky.app/profile/destiny.gg"),
    Link("Instagram", "https://www.destiny.gg/instagram"),
    Link("TikTok", "https://www.tiktok.com/@officialdestiny.gg"),
    Link("Reddit", "https://www.destiny.gg/reddit"),
    Link("Discord", "https://www.destiny.gg/discord"),
    Link("Podcast (Spotify)", "https://open.spotify.com/show/6VoCbsDYJYolh3HISMMvni"),
    Link("Podcast (Apple)", "https://podcasts.apple.com/us/podcast/destiny-debates-and-discussions/id1800671132"),
)

@Composable
fun AppDrawer(
    nick: String?,
    unreadWhispers: Int,
    /** Bigscreen is showing Destiny's own stream (or his host), not an embed someone opened. */
    onDestinyStream: Boolean,
    onOpenUrl: (String) -> Unit,
    onBigscreen: () -> Unit,
    onLogin: () -> Unit,
    onSwitchAccount: () -> Unit,
    onLogout: () -> Unit,
    onWhispers: () -> Unit,
    onSettings: () -> Unit,
    onHistory: () -> Unit,
    onBrowse: () -> Unit = {},
) {
    var linksExpanded by rememberSaveable { mutableStateOf(false) }
    val itemColors = NavigationDrawerItemDefaults.colors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    ModalDrawerSheet(Modifier.width(300.dp)) {
        LazyColumn(Modifier.weight(1f)) {
            item {
                Row(Modifier.padding(start = 24.dp, top = 24.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.LiveTv, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Tinyscreen", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                }
            }
            item {
                if (nick != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Column(Modifier.padding(top = 10.dp, bottom = 4.dp, start = 12.dp, end = 8.dp)) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button, onClickLabel = "Open destiny.gg profile") {
                                        onOpenUrl("https://www.destiny.gg/profile")
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.Person, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(nick, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("destiny.gg account", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(
                                    Icons.AutoMirrored.Filled.OpenInNew,
                                    "Profile",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                TextButton(
                                    onClick = onSwitchAccount,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Filled.SwitchAccount, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Switch", maxLines = 1)
                                }
                                TextButton(
                                    onClick = onLogout,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Logout, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Log out", maxLines = 1)
                                }
                            }
                        }
                    }
                    NavigationDrawerItem(
                        icon = { Icon(Icons.Filled.Mail, null) },
                        label = { Text("Whispers") },
                        badge = { if (unreadWhispers > 0) Text("$unreadWhispers") },
                        selected = false,
                        onClick = onWhispers,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                } else {
                    NavigationDrawerItem(
                        icon = { Icon(Icons.AutoMirrored.Filled.Login, null) },
                        label = { Text("Log in to destiny.gg") },
                        selected = false,
                        onClick = onLogin,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
            item {
                NavigationDrawerItem(
                    icon = { Icon(Icons.Filled.LiveTv, null) },
                    label = { Text("Big Screen Live") },
                    // Selected while it's what you're watching; from an embed, it's the way back
                    selected = onDestinyStream,
                    colors = itemColors,
                    onClick = onBigscreen,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
            item {
                NavigationDrawerItem(
                    icon = { Icon(Icons.Filled.Explore, null) },
                    label = { Text("Browse & VODs") },
                    selected = false,
                    onClick = onBrowse,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
            item {
                NavigationDrawerItem(
                    icon = { Icon(Icons.Filled.History, null) },
                    label = { Text("Continue watching") },
                    selected = false,
                    onClick = onHistory,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
            item {
                NavigationDrawerItem(
                    icon = { Icon(Icons.Filled.Star, null) },
                    label = { Text("Subscribe") },
                    selected = false,
                    onClick = { onOpenUrl("https://www.destiny.gg/subscribe") },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
            item {
                NavigationDrawerItem(
                    icon = { Icon(Icons.Filled.AttachMoney, null) },
                    label = { Text("Donate") },
                    selected = false,
                    onClick = { onOpenUrl("https://www.destiny.gg/donate") },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
            item { Section("Navigation") }
            items(navigationLinks) { link ->
                NavigationDrawerItem(
                    icon = { Icon(if (link.label == "Home") Icons.Filled.Home else Icons.AutoMirrored.Filled.OpenInNew, null) },
                    label = { Text(link.label) },
                    selected = false,
                    onClick = { onOpenUrl(link.url) },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .clickable(role = Role.Button, onClickLabel = if (linksExpanded) "Collapse links" else "Expand links") {
                            linksExpanded = !linksExpanded
                        }
                        .padding(start = 28.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Links",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    Icon(
                        if (linksExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (linksExpanded) {
                items(externalLinks) { link ->
                    NavigationDrawerItem(
                        icon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(18.dp)) },
                        label = { Text(link.label) },
                        selected = false,
                        onClick = { onOpenUrl(link.url) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        }
        // Always in reach, whatever the length of the lists above
        HorizontalDivider()
        NavigationDrawerItem(
            icon = { Icon(Icons.Filled.Settings, null) },
            label = { Text("Settings") },
            selected = false,
            onClick = onSettings,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 28.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
    )
}
