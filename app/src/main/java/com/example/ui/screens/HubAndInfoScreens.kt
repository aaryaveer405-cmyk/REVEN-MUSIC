package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.RevenConfig
import com.example.domain.model.ListeningStats
import com.example.domain.model.UpdateReleaseInfo
import com.example.domain.model.UserProfile
import com.example.ui.components.RevenLogoMark
import com.example.ui.components.RevenTopBar
import com.example.ui.components.UpiQrCodeImage
import com.example.ui.components.buildUpiUri

@Composable
fun HubScreen(
    userProfile: UserProfile,
    listeningStats: ListeningStats,
    availableUpdate: UpdateReleaseInfo?,
    onUpdateAvatar: (Uri?) -> Unit,
    onOpenWrappedMonthly: () -> Unit,
    onOpenWrappedYearly: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSettings: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenMeetDev: () -> Unit,
    onOpenHelpUs: () -> Unit,
) {
    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) onUpdateAvatar(uri) },
    )
    val uniqueCount = listeningStats.uniqueSongsCount
    val remainingForWrapped = (RevenConfig.WRAPPED_REQUIRED_UNIQUE_SONGS - uniqueCount).coerceAtLeast(0)
    val totalMinutes = (listeningStats.totalListeningMs / 60_000L).coerceAtLeast(0L)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("hub_screen"),
        contentPadding = PaddingValues(bottom = 160.dp, top = 12.dp, start = 16.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "hub_title") {
            Text(
                text = "REVEN Hub",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }

        // Listener ID Card + Wrapped Entry
        item(key = "listener_id_card") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp)),
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                    MaterialTheme.colorScheme.surface,
                                )
                            )
                        )
                        .padding(18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                .clickable {
                                    avatarPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("hub_avatar_edit"),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!userProfile.avatarUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = userProfile.avatarUri,
                                    contentDescription = "Profile photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(Icons.Rounded.Person, contentDescription = "Set avatar", modifier = Modifier.size(30.dp))
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userProfile.name.ifBlank { "REVEN Listener" },
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = "ID: ${userProfile.listenerId.ifBlank { "RVN-GUEST" }}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        RevenLogoMark(size = 34.dp)
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        StatBadge(value = "$totalMinutes", label = "Minutes")
                        StatBadge(value = "$uniqueCount", label = "Unique Songs")
                        StatBadge(
                            value = listeningStats.topArtists.firstOrNull()?.artist ?: "—",
                            label = "Top Artist",
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(14.dp))

                    // Wrapped inside Listener ID Card (NO lock icon or Locked label!)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "REVEN Wrapped",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    if (remainingForWrapped > 0) {
                        Text(
                            text = "Listen to $remainingForWrapped more unique songs to discover your Wrapped.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("wrapped_eligibility_message"),
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = onOpenWrappedMonthly,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("hub_monthly_wrapped"),
                            ) {
                                Text("Monthly Wrapped")
                            }
                            OutlinedButton(
                                onClick = onOpenWrappedYearly,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("hub_yearly_wrapped"),
                            ) {
                                Text("Year Wrapped")
                            }
                        }
                    }
                }
            }
        }

        // Hub Menu
        item(key = "hub_menu_group") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
            ) {
                Column {
                    HubMenuRow(Icons.Rounded.Download, "Downloads", "Manage offline songs & storage", "hub_downloads", onOpenDownloads)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    HubMenuRow(Icons.Rounded.Equalizer, "Equalizer & Audio", "Bands, bass boost, crossfade", "hub_eq", onOpenEqualizer)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    HubMenuRow(Icons.Rounded.Settings, "Settings", "Audio quality, theme, font, performance", "hub_settings", onOpenSettings)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    HubMenuRow(
                        icon = Icons.Rounded.SystemUpdate,
                        title = "Version & Updates",
                        subtitle = if (availableUpdate != null) "Update ${availableUpdate.versionName} available!" else "Installed v${RevenConfig.VERSION_NAME}",
                        tag = "hub_updates",
                        onClick = onCheckUpdates,
                    )
                }
            }
        }

        item(key = "hub_info_group") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
            ) {
                Column {
                    HubMenuRow(Icons.Rounded.Info, "About REVEN", "Architecture, licences & privacy", "hub_about", onOpenAbout)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    HubMenuRow(Icons.Rounded.Gavel, "Terms of Use", "Review REVEN terms", "hub_terms", onOpenTerms)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    HubMenuRow(Icons.Rounded.Person, "Meet the Dev", "${RevenConfig.DEVELOPER_NAME} · ${RevenConfig.DEVELOPER_INSTAGRAM_HANDLE}", "hub_meet_dev", onOpenMeetDev)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    HubMenuRow(Icons.Rounded.VolunteerActivism, "Help Us", "Support REVEN via UPI QR", "hub_help_us", onOpenHelpUs)
                }
            }
        }
    }
}

@Composable
private fun StatBadge(value: String, label: String) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HubMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun MeetDevScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        RevenTopBar(title = "Meet the Dev", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_dev_placeholder_1796719732274),
                contentDescription = "Developer profile placeholder for ${RevenConfig.DEVELOPER_NAME}",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(132.dp)
                    .clip(CircleShape)
                    .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Replaceable Developer Placeholder",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = RevenConfig.DEVELOPER_NAME,
                style = MaterialTheme.typography.headlineLarge,
            )
            Text(
                text = "Creator & Lead Engineer of REVEN",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(22.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(RevenConfig.DEVELOPER_INSTAGRAM_URL))
                            )
                        }
                    }
                    .testTag("meet_dev_instagram"),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Instagram", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = RevenConfig.DEVELOPER_INSTAGRAM_HANDLE,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = "Open Instagram profile",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "Built from scratch with Kotlin, Jetpack Compose, Android Media3, Room, and a dark obsidian design philosophy focused on uninterrupted sound.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HelpUsScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    var selectedAmount by remember { mutableStateOf<Int?>(null) }
    val amounts = listOf<Int?>(null, 49, 99, 199, 499)
    val upiUri = remember(selectedAmount) {
        buildUpiUri(
            upiId = RevenConfig.SUPPORT_UPI_ID,
            payeeName = RevenConfig.SUPPORT_UPI_NAME,
            amountInr = selectedAmount,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        RevenTopBar(title = "Help Us", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Support Independent Development",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "REVEN is completely free of ads and trackers. Voluntary donations help keep development active.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                amounts.forEach { amt ->
                    val active = selectedAmount == amt
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { selectedAmount = amt },
                    ) {
                        Text(
                            text = if (amt == null) "Any Amount" else "₹$amt",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            UpiQrCodeImage(
                upiUri = upiUri,
                sizeDp = 210.dp,
                modifier = Modifier.testTag("upi_qr_image"),
            )
            Spacer(Modifier.height(14.dp))

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("UPI ID", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = RevenConfig.SUPPORT_UPI_ID,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("UPI ID", RevenConfig.SUPPORT_UPI_ID))
                            onShowMessage("Copied UPI ID: ${RevenConfig.SUPPORT_UPI_ID}")
                        },
                        modifier = Modifier.testTag("copy_upi_button"),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(upiUri))
                    runCatching { context.startActivity(intent) }
                        .onFailure { onShowMessage("No UPI payment app detected. Scan QR or copy UPI ID.") }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("open_upi_app_button"),
            ) {
                Icon(Icons.Rounded.FavoriteBorder, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Donate via UPI App")
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenMeetDev: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        RevenTopBar(title = "About REVEN", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RevenLogoMark(size = 76.dp)
                Spacer(Modifier.height(12.dp))
                Text("REVEN", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "Version ${RevenConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "A sleek, independent Android music player crafted for dark minimal focus, smooth audio transitions, synced lyrics, and local-first privacy.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            InfoBlock(
                title = "Core Capabilities",
                body = "• Android Media3 / ExoPlayer with gapless queueing, fade-in/out, and configurable crossfade\n• Foreground playback service with lock-screen & Bluetooth controls\n• Dual lawful lyrics providers (LRCLIB & Lyrics.ovh) with synced tap-to-seek\n• Real offline downloads for eligible tracks & playlists\n• Hardware Equalizer & Bass Boost\n• GitHub Releases automatic update checker",
            )
            InfoBlock(
                title = "Developer",
                body = "Created by ${RevenConfig.DEVELOPER_NAME} (${RevenConfig.DEVELOPER_INSTAGRAM_HANDLE}).",
            )
            InfoBlock(
                title = "Privacy Information",
                body = "REVEN stores your profile, playlists, listening history, and analytics strictly on-device using Room and DataStore. Zero telemetry, zero ad trackers, and zero fabricated activity.",
            )
            InfoBlock(
                title = "Open-Source & Third-Party Licences",
                body = "Built with Jetpack Compose, AndroidX Media3 (Apache 2.0), Room (Apache 2.0), OkHttp & Retrofit (Apache 2.0), Coil (Apache 2.0), ZXing Core (Apache 2.0), Inter & Space Grotesk (SIL Open Font License). Public music & lyrics data provided respectfully via Audius, Internet Archive, iTunes Search, LRCLIB, and Lyrics.ovh.",
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onOpenTerms, modifier = Modifier.weight(1f)) {
                    Text("Terms of Use")
                }
                OutlinedButton(onClick = onOpenMeetDev, modifier = Modifier.weight(1f)) {
                    Text("Meet the Dev")
                }
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
fun TermsFullScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        RevenTopBar(title = "Terms of Use", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TermsFullContent()
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun InfoBlock(title: String, body: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            Spacer(Modifier.height(6.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
