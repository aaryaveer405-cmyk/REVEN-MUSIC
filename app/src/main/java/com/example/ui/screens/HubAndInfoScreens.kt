package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlin.math.absoluteValue
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import com.example.R
import com.example.RevenConfig
import com.example.domain.model.ListeningStats
import com.example.domain.model.UpdateReleaseInfo
import com.example.domain.model.UserProfile
import com.example.ui.components.RevenLogoMark
import com.example.ui.components.RevenTopBar
import com.example.ui.components.TextInputDialog
import com.example.ui.components.UpiQrCodeImage
import com.example.ui.components.buildUpiUri
import com.example.ui.components.pressScale
import com.example.ui.performance.LocalPerformanceConfig
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianHairline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HubScreen(
    userProfile: UserProfile,
    listeningStats: ListeningStats,
    availableUpdate: UpdateReleaseInfo?,
    onUpdateAvatar: (Uri?) -> Unit,
    onUpdateUserName: (String) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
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
    val context = LocalContext.current
    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) onUpdateAvatar(uri) },
    )
    var showEditNameDialog by remember { mutableStateOf(false) }
    var showAboutModal by remember { mutableStateOf(false) }
    var wrappedExpanded by remember { mutableStateOf(false) }

    val displayName = userProfile.name.ifBlank { "Listener" }
    val listenerId = userProfile.listenerId.ifBlank { "USR#000000" }
    val uniqueCount = listeningStats.uniqueSongsCount
    val remainingForWrapped = (RevenConfig.WRAPPED_REQUIRED_UNIQUE_SONGS - uniqueCount).coerceAtLeast(0)
    val totalMinutes = (listeningStats.totalListeningMs / 60_000L).coerceAtLeast(0L)
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    val joinedLabel = remember(userProfile.joinedAtMs) {
        if (userProfile.joinedAtMs > 0L) {
            SimpleDateFormat("d MMM yyyy", Locale.US).format(Date(userProfile.joinedAtMs))
        } else {
            "Today"
        }
    }

    val perfConfig = LocalPerformanceConfig.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("hub_screen"),
        contentPadding = PaddingValues(bottom = 164.dp, top = 12.dp, start = 16.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Greeting header matching screenshot 6 ("Hello again, ...")
        item(key = "hub_title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RevenLogoMark(size = 30.dp)
                Text(
                    text = "Hello again, $displayName!",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Mochy-style Listener ID Card + "swipe down here!!" Wrapped Drawer (NO lock icon)
        item(key = "listener_id_card") {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = ObsidianSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { _, dragAmount ->
                            if (dragAmount > 8f) {
                                onOpenWrappedMonthly()
                            }
                        }
                    }
                    .border(0.7.dp, ObsidianHairline, RoundedCornerShape(26.dp)),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF1B1B20),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(0.7.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.dp)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xFF232329), Color(0xFF17171B)),
                                    ),
                                ),
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 18.dp, top = 16.dp, bottom = 18.dp, end = 10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("REVEN Profile ID", listenerId))
                                            onShowMessage("Copied Profile ID: $listenerId")
                                        },
                                ) {
                                    Text(
                                        text = "PROFILE $listenerId",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            letterSpacing = 0.7.sp,
                                        ),
                                        color = Color(0xFFC4C4CC),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Copy Profile ID",
                                        tint = Color(0xFF9A9AA2),
                                        modifier = Modifier.size(13.dp),
                                    )
                                }

                                Spacer(Modifier.height(14.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF34343A))
                                            .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                                            .clickable {
                                                avatarPicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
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
                                            Icon(
                                                imageVector = Icons.Rounded.Person,
                                                contentDescription = "Set avatar",
                                                modifier = Modifier.size(32.dp),
                                                tint = Color.White.copy(alpha = 0.8f),
                                            )
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "ID CARD OF",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                letterSpacing = 0.8.sp,
                                            ),
                                            color = Color(0xFF9A9AA2),
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.clickable { showEditNameDialog = true },
                                        ) {
                                            Text(
                                                text = displayName,
                                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = "Edit display name",
                                                tint = Color(0xFF9A9AA2),
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "joined at $joinedLabel",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF9A9AA2),
                                        )
                                    }
                                }
                            }

                            // Right vertical ribbon strip matching screenshot 6
                            Box(
                                modifier = Modifier
                                    .width(32.dp)
                                    .fillMaxHeight()
                                    .background(Color(0xFF121216)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${displayName.lowercase()}'s CARD  •",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.sp,
                                        letterSpacing = 0.9.sp,
                                    ),
                                    color = Color.White.copy(alpha = 0.55f),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.rotate(90f),
                                )
                            }
                        }
                    }

                    // Expandable "swipe down here!!" footer for Wrapped (no lock icon)
                    val wrappedChevronRot by animateFloatAsState(
                        targetValue = if (wrappedExpanded) 180f else 0f,
                        animationSpec = if (perfConfig.reducedTransitions) tween(80) else spring(dampingRatio = 0.82f, stiffness = 420f),
                        label = "wrapped_chevron",
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { wrappedExpanded = !wrappedExpanded }
                            .padding(top = 12.dp, bottom = 4.dp)
                            .testTag("hub_wrapped_toggle"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (wrappedExpanded) "hide wrapped" else "swipe down here!!",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                letterSpacing = 0.6.sp,
                            ),
                            color = Color(0xFF9A9AA2),
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = Color(0xFF9A9AA2),
                            modifier = Modifier
                                .size(16.dp)
                                .rotate(wrappedChevronRot),
                        )
                    }

                    AnimatedVisibility(
                        visible = wrappedExpanded,
                        enter = if (perfConfig.reducedTransitions) fadeIn(tween(80)) else expandVertically(tween(220)) + fadeIn(tween(200)),
                        exit = if (perfConfig.reducedTransitions) fadeOut(tween(60)) else shrinkVertically(tween(180)) + fadeOut(tween(140)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "REVEN Wrapped",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            if (remainingForWrapped > 0) {
                                Text(
                                    text = "Listen to $remainingForWrapped more unique songs to discover your Wrapped.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF9A9AA2),
                                    modifier = Modifier.testTag("wrapped_eligibility_message"),
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Button(
                                        onClick = onOpenWrappedMonthly,
                                        shape = RoundedCornerShape(50),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.White,
                                            contentColor = Color.Black,
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("hub_monthly_wrapped"),
                                    ) {
                                        Text("Monthly", fontWeight = FontWeight.SemiBold)
                                    }
                                    OutlinedButton(
                                        onClick = onOpenWrappedYearly,
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("hub_yearly_wrapped"),
                                    ) {
                                        Text("Yearly")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Listening time card matching screenshot 6 & 7 ("0h | 41m   Total Listening time" + "View Stats >")
        item(key = "listening_time_bento") {
            val statsInteraction = remember { MutableInteractionSource() }
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ObsidianSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScale(statsInteraction, pressedScale = 0.98f, reducedMotion = perfConfig.reducedTransitions)
                    .border(0.7.dp, ObsidianHairline, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(
                        interactionSource = statsInteraction,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onOpenWrappedYearly,
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(fontSize = 36.sp, fontWeight = FontWeight.Bold, color = Color.White)) {
                                        append(hours.toString())
                                    }
                                    withStyle(SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)) {
                                        append("h")
                                    }
                                },
                            )
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                                    .width(1.dp)
                                    .height(28.dp)
                                    .background(Color.White.copy(alpha = 0.16f)),
                            )
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(fontSize = 36.sp, fontWeight = FontWeight.Bold, color = Color.White)) {
                                        append(mins.toString())
                                    }
                                    withStyle(SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)) {
                                        append("m")
                                    }
                                },
                            )
                        }
                        Text(
                            text = "Total Listening\ntime",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                lineHeight = 19.sp,
                            ),
                            color = Color(0xFF9A9AA2),
                            textAlign = TextAlign.End,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "View Stats",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF9A9AA2),
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Color(0xFF9A9AA2),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        // Version & about app card matching screenshot 6 & 7
        item(key = "version_bento_card") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ObsidianSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.7.dp, ObsidianHairline, RoundedCornerShape(22.dp)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = if (availableUpdate != null) {
                                "Update ${availableUpdate.versionName} available"
                            } else {
                                "Version & about app"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF9A9AA2),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = RevenConfig.VERSION_NAME,
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White,
                        )
                    }
                    val aboutInteraction = remember { MutableInteractionSource() }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF28282E),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .pressScale(aboutInteraction, pressedScale = 0.94f, reducedMotion = perfConfig.reducedTransitions)
                            .clip(RoundedCornerShape(50))
                            .clickable(
                                interactionSource = aboutInteraction,
                                indication = androidx.compose.material3.ripple(),
                                onClick = { showAboutModal = true },
                            )
                            .testTag("hub_about"),
                    ) {
                        Text(
                            text = "About app",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }

        // "meet da dev" pill card matching screenshot 2 & 7 with stacked circular avatars
        item(key = "hub_meet_dev_pill") {
            val devInteraction = remember { MutableInteractionSource() }
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ObsidianSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScale(devInteraction, pressedScale = 0.98f, reducedMotion = perfConfig.reducedTransitions)
                    .border(0.7.dp, ObsidianHairline, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(
                        interactionSource = devInteraction,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onOpenMeetDev,
                    )
                    .testTag("hub_meet_dev"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.width(64.dp), contentAlignment = Alignment.CenterStart) {
                        Image(
                            painter = painterResource(id = R.drawable.img_aaryaveer_pfp),
                            contentDescription = RevenConfig.DEVELOPER_NAME,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, Color(0xFF121215), CircleShape),
                        )
                        Image(
                            painter = painterResource(id = R.drawable.img_demon_king_pfp),
                            contentDescription = RevenConfig.CO_DEVELOPER_NAME,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .offset(x = 20.dp)
                                .size(38.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, Color(0xFF121215), CircleShape),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "meet da dev",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = Color(0xFFC4C4CC),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Support pill matching screenshot 2 & 7 secondary community pill
        item(key = "hub_help_us_pill") {
            val helpInteraction = remember { MutableInteractionSource() }
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ObsidianSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .pressScale(helpInteraction, pressedScale = 0.98f, reducedMotion = perfConfig.reducedTransitions)
                    .border(0.7.dp, ObsidianHairline, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(
                        interactionSource = helpInteraction,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onOpenHelpUs,
                    )
                    .testTag("hub_help_us"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF232328)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VolunteerActivism,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = "Support REVEN development",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Settings header + "Open settings" pill card matching screenshot 7
        item(key = "hub_settings_section") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
                val settingsInteraction = remember { MutableInteractionSource() }
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ObsidianSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressScale(settingsInteraction, pressedScale = 0.98f, reducedMotion = perfConfig.reducedTransitions)
                        .border(0.7.dp, ObsidianHairline, RoundedCornerShape(22.dp))
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(
                            interactionSource = settingsInteraction,
                            indication = androidx.compose.material3.ripple(),
                            onClick = onOpenSettings,
                        )
                        .testTag("hub_settings"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE5E5EA)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Open settings",
                                tint = Color(0xFF141418),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = "Open settings",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                    }
                }
            }
        }

        // Compact Utilities (Downloads, Equalizer, Updates, Terms)
        item(key = "hub_menu_group") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ObsidianSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.7.dp, ObsidianHairline, RoundedCornerShape(22.dp)),
            ) {
                Column {
                    HubMenuRow(Icons.Rounded.Download, "Downloads", "Manage offline songs & storage", "hub_downloads", onOpenDownloads)
                    HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
                    HubMenuRow(Icons.Rounded.Equalizer, "Equalizer & Audio", "Bands, bass boost, crossfade", "hub_eq", onOpenEqualizer)
                    HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
                    HubMenuRow(
                        icon = Icons.Rounded.SystemUpdate,
                        title = "Version & Updates",
                        subtitle = if (availableUpdate != null) "Update ${availableUpdate.versionName} available!" else "Check GitHub Releases",
                        tag = "hub_updates",
                        onClick = onCheckUpdates,
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
                    HubMenuRow(Icons.Rounded.Gavel, "Terms of Use", "Review REVEN terms & privacy", "hub_terms", onOpenTerms)
                }
            }
        }
    }

    if (showEditNameDialog) {
        TextInputDialog(
            title = "Edit Profile Name",
            initialValue = userProfile.name,
            placeholder = "Your name",
            confirmLabel = "Save",
            onDismiss = { showEditNameDialog = false },
            onConfirm = onUpdateUserName,
        )
    }

    if (showAboutModal) {
        AboutAppModalSheet(
            onDismiss = { showAboutModal = false },
            onOpenHelpUs = {
                showAboutModal = false
                onOpenHelpUs()
            },
            onOpenMeetDev = {
                showAboutModal = false
                onOpenMeetDev()
            },
            onOpenFullAbout = {
                showAboutModal = false
                onOpenAbout()
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutAppModalSheet(
    onDismiss: () -> Unit,
    onOpenHelpUs: () -> Unit,
    onOpenMeetDev: () -> Unit,
    onOpenFullAbout: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0E0E11),
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "About app",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            Spacer(Modifier.height(18.dp))

            // Centered circular dark logo badge matching Mochy 00:35
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF19191E))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                RevenLogoMark(size = 56.dp)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "${RevenConfig.APP_NAME} Music | ${RevenConfig.VERSION_NAME}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(22.dp))

            // Actions section matching video 00:36
            Text(
                text = "Actions",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            )
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF17171B),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp)),
            ) {
                Column {
                    HubMenuRow(
                        icon = Icons.Rounded.VolunteerActivism,
                        title = "Support me",
                        subtitle = "Voluntary donation via UPI QR",
                        tag = "about_modal_support",
                        onClick = onOpenHelpUs,
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
                    HubMenuRow(
                        icon = Icons.Rounded.Code,
                        title = "REVEN GitHub",
                        subtitle = "Source & official releases",
                        tag = "about_modal_github",
                        onClick = {
                            val url = "https://github.com/${RevenConfig.GITHUB_OWNER}/${RevenConfig.GITHUB_REPO}"
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        },
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
                    HubMenuRow(
                        icon = Icons.Rounded.Gavel,
                        title = "Architecture & Privacy",
                        subtitle = "Full details, licences & capabilities",
                        tag = "about_modal_full",
                        onClick = onOpenFullAbout,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = "Meet the developer",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            )
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF17171B),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenMeetDev),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_aaryaveer_pfp),
                        contentDescription = RevenConfig.DEVELOPER_NAME,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = RevenConfig.DEVELOPER_NAME,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = "${RevenConfig.DEVELOPER_INSTAGRAM_HANDLE} · Creator & Engineer",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF17171B),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp)),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Licences & Attribution",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "REVEN is distributed under the GNU General Public License v3.0 (GPL-3.0) and incorporates Spotify playlist import & track matching components adapted from Mochy-Music (github.com/realidkroo/Mochy-Music). Full corresponding source code is published at github.com/aaryaveer405-cmyk/Reven.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text("Done", fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(24.dp))
        }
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
            tint = Color.White,
            modifier = Modifier.size(21.dp),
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

private data class MeetDevProfileSpec(
    val id: String,
    val name: String,
    val avatarRes: Int,
)

@Composable
fun MeetDevScreen(
    onBack: () -> Unit,
    onOpenHelpUs: () -> Unit = {},
) {
    val context = LocalContext.current
    val perfConfig = LocalPerformanceConfig.current
    val coroutineScope = rememberCoroutineScope()
    val developers = remember {
        listOf(
            MeetDevProfileSpec(
                id = "lead",
                name = RevenConfig.DEVELOPER_NAME,
                avatarRes = R.drawable.img_aaryaveer_pfp,
            ),
            MeetDevProfileSpec(
                id = "co_dev",
                name = RevenConfig.CO_DEVELOPER_NAME,
                avatarRes = R.drawable.img_demon_king_pfp,
            ),
        )
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { developers.size })

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .testTag("meet_dev_screen"),
    ) {
        // Synced blurred top header backdrop that crossfades smoothly between active developers
        Crossfade(
            targetState = developers[pagerState.currentPage].avatarRes,
            animationSpec = tween(durationMillis = if (perfConfig.reducedTransitions) 110 else 280),
            label = "meet_dev_backdrop_crossfade",
            modifier = Modifier
                .fillMaxWidth()
                .height(212.dp),
        ) { avatarRes ->
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(id = avatarRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .then(if (perfConfig.enableBlur) Modifier.blur(26.dp) else Modifier)
                        .alpha(if (perfConfig.enableBlur) 0.68f else 0.36f),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(194.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.22f),
                                    Color.Black.copy(alpha = 0.90f),
                                    Color(0xFF000000),
                                ),
                            ),
                        ),
                )
            }
        }

        // Horizontal swipeable carousel supporting touch swipes and desktop pointer drag
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxSize()
                .testTag("meet_dev_pager"),
        ) { page ->
            val rawOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
            val pageFraction = rawOffset.absoluteValue.coerceIn(0f, 1f)
            val contentScale = if (perfConfig.reducedTransitions) 1f else lerp(1f, 0.965f, pageFraction)
            val contentAlpha = if (perfConfig.reducedTransitions) 1f else lerp(1f, 0.45f, pageFraction)
            val portraitParallaxX = if (perfConfig.reducedTransitions) 0f else rawOffset * 32f

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .graphicsLayer {
                        scaleX = contentScale
                        scaleY = contentScale
                        alpha = contentAlpha
                    },
            ) {
                // Clearance for the floating top navigation & developer switcher bar
                Spacer(
                    modifier = Modifier
                        .statusBarsPadding()
                        .height(74.dp),
                )

                // Large overlapping circular portrait
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp),
                ) {
                    Image(
                        painter = painterResource(id = developers[page].avatarRes),
                        contentDescription = "Developer portrait for ${developers[page].name}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .graphicsLayer {
                                translationX = portraitParallaxX
                            }
                            .size(106.dp)
                            .clip(CircleShape)
                            .border(2.dp, Color.Black, CircleShape),
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp),
                ) {
                    Spacer(Modifier.height(14.dp))
                    if (page == 0) {
                        // Existing Lead Developer profile preserved intact
                        Text(
                            text = RevenConfig.DEVELOPER_NAME,
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White,
                        )
                        Spacer(Modifier.height(16.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "creator & lead dev of REVEN. please star the repo",
                            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 22.sp),
                            color = Color(0xFFD0D0D6),
                        )
                        Spacer(Modifier.height(16.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                        Spacer(Modifier.height(22.dp))

                        Text(
                            text = "Donate",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                        Spacer(Modifier.height(10.dp))
                        DevLinkPillRow(
                            label = "Donate me!",
                            tag = "meet_dev_donate",
                            onClick = onOpenHelpUs,
                        )

                        Spacer(Modifier.height(22.dp))
                        Text(
                            text = "Socials",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            DevLinkPillRow(
                                label = "Instagram",
                                tag = "meet_dev_instagram",
                                showInstagramIcon = true,
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(RevenConfig.DEVELOPER_INSTAGRAM_URL)),
                                        )
                                    }
                                },
                            )
                            DevLinkPillRow(
                                label = "GitHub",
                                tag = "meet_dev_github",
                                onClick = {
                                    val url = "https://github.com/${RevenConfig.GITHUB_OWNER}/${RevenConfig.GITHUB_REPO}"
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                },
                            )
                            DevLinkPillRow(
                                label = "UPI Support",
                                tag = "meet_dev_upi",
                                onClick = onOpenHelpUs,
                            )
                        }
                    } else {
                        // Second Developer profile: sami (intentionally blank bio/role)
                        Text(
                            text = RevenConfig.CO_DEVELOPER_NAME,
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White,
                        )
                        Spacer(Modifier.height(16.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                        Spacer(Modifier.height(22.dp))

                        Text(
                            text = "Socials",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                        Spacer(Modifier.height(10.dp))
                        DevLinkPillRow(
                            label = "Instagram",
                            tag = "meet_dev_co_instagram",
                            showInstagramIcon = true,
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(RevenConfig.CO_DEVELOPER_INSTAGRAM_URL)),
                                    )
                                }
                            },
                        )
                    }
                    Spacer(Modifier.height(72.dp))
                }
            }
        }

        // Floating top-left controls: circular "<" back pill + Mochy-inspired interactive developer switcher capsule
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .clickable(onClick = onBack)
                    .testTag("top_bar_back"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Navigate back",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.16f),
                modifier = Modifier
                    .border(0.6.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                    .testTag("meet_dev_switcher"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    developers.forEachIndexed { index, dev ->
                        val selected = pagerState.currentPage == index
                        val pillBg by animateColorAsState(
                            targetValue = if (selected) Color.White.copy(alpha = 0.22f) else Color.Transparent,
                            animationSpec = tween(durationMillis = if (perfConfig.reducedTransitions) 90 else 220),
                            label = "dev_chip_bg_$index",
                        )
                        val avatarScale by animateFloatAsState(
                            targetValue = if (selected) 1.04f else 0.94f,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                            label = "dev_chip_scale_$index",
                        )

                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .background(pillBg)
                                .clickable {
                                    coroutineScope.launch {
                                        if (perfConfig.reducedTransitions) {
                                            pagerState.scrollToPage(index)
                                        } else {
                                            pagerState.animateScrollToPage(
                                                page = index,
                                                animationSpec = spring(dampingRatio = 0.86f, stiffness = 340f),
                                            )
                                        }
                                    }
                                }
                                .padding(horizontal = 5.dp, vertical = 3.dp)
                                .testTag("meet_dev_switch_$index"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(
                                painter = painterResource(id = dev.avatarRes),
                                contentDescription = dev.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .graphicsLayer {
                                        scaleX = avatarScale
                                        scaleY = avatarScale
                                    }
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = if (selected) 1.3.dp else 0.6.dp,
                                        color = if (selected) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.3f),
                                        shape = CircleShape,
                                    ),
                            )
                        }

                        if (index < developers.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(16.dp)
                                    .background(Color.White.copy(alpha = 0.24f)),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            MeetDevPageDots(
                pageCount = developers.size,
                currentPage = pagerState.currentPage,
                reducedMotion = perfConfig.reducedTransitions,
                onSelectPage = { targetIndex ->
                    coroutineScope.launch {
                        if (perfConfig.reducedTransitions) {
                            pagerState.scrollToPage(targetIndex)
                        } else {
                            pagerState.animateScrollToPage(
                                page = targetIndex,
                                animationSpec = spring(dampingRatio = 0.86f, stiffness = 340f),
                            )
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun MeetDevPageDots(
    pageCount: Int,
    currentPage: Int,
    reducedMotion: Boolean,
    onSelectPage: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.testTag("meet_dev_dots"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(pageCount) { index ->
            val selected = index == currentPage
            val dotWidth by animateDpAsState(
                targetValue = if (selected) 22.dp else 7.dp,
                animationSpec = tween(durationMillis = if (reducedMotion) 80 else 220),
                label = "meet_dev_dot_width_$index",
            )
            val dotColor by animateColorAsState(
                targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.34f),
                animationSpec = tween(durationMillis = if (reducedMotion) 80 else 200),
                label = "meet_dev_dot_color_$index",
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable { onSelectPage(index) }
                    .padding(horizontal = 4.dp, vertical = 10.dp)
                    .testTag("meet_dev_dot_$index"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(dotWidth)
                        .height(7.dp)
                        .clip(RoundedCornerShape(50))
                        .background(dotColor),
                )
            }
        }
    }
}

@Composable
private fun InstagramGlyphIcon(
    tint: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(18.dp)) {
        val strokePx = 1.6.dp.toPx()
        val inset = strokePx / 2f
        val rectSize = size.minDimension - strokePx
        drawRoundRect(
            color = tint,
            topLeft = Offset(inset, inset),
            size = Size(rectSize, rectSize),
            cornerRadius = CornerRadius(4.8.dp.toPx(), 4.8.dp.toPx()),
            style = Stroke(width = strokePx),
        )
        drawCircle(
            color = tint,
            radius = size.minDimension * 0.21f,
            center = center,
            style = Stroke(width = strokePx),
        )
        drawCircle(
            color = tint,
            radius = 1.15.dp.toPx(),
            center = Offset(size.width * 0.73f, size.height * 0.27f),
        )
    }
}

@Composable
private fun DevLinkPillRow(
    label: String,
    tag: String,
    showInstagramIcon: Boolean = false,
    trailingHint: String? = null,
    onClick: () -> Unit,
) {
    val perfConfig = LocalPerformanceConfig.current
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ObsidianSurfaceElevated,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .pressScale(interactionSource, pressedScale = 0.98f, reducedMotion = perfConfig.reducedTransitions)
            .border(0.6.dp, ObsidianHairline, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            )
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (showInstagramIcon) {
                    InstagramGlyphIcon(tint = Color(0xFFE4E4EC))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = Color(0xFFC8C8D0),
                )
            }
            if (!trailingHint.isNullOrBlank() || showInstagramIcon) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!trailingHint.isNullOrBlank()) {
                        Text(
                            text = trailingHint,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                            ),
                            color = Color(0xFF8C8C96),
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open externally",
                        tint = Color(0xFF8C8C96),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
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
                body = "• YouTube Music + multi-source audio catalog with adaptive bitrate streaming\n• Android Media3 / ExoPlayer with gapless queueing, fade-in/out, and configurable crossfade\n• Foreground playback service with lock-screen & Bluetooth controls\n• Dual lawful lyrics providers (LRCLIB & Lyrics.ovh) with synced tap-to-seek\n• Real offline downloads for eligible tracks & playlists\n• Hardware Equalizer & Bass Boost\n• GitHub Releases automatic update checker",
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
                body = "REVEN is distributed as a combined work under GNU GPL v3.0 (source: https://github.com/aaryaveer405-cmyk/Reven). Built with Jetpack Compose, AndroidX Media3 (Apache 2.0), Room (Apache 2.0), OkHttp & Retrofit (Apache 2.0), Coil (Apache 2.0), ZXing Core (Apache 2.0), Inter & Space Grotesk (SIL Open Font License). Spotify session capture, playlist import, and strict track matching incorporate work adapted from Mochy-Music (https://github.com/realidkroo/Mochy-Music) under GNU GPL v3.0. Public music & lyrics data provided respectfully via YouTube Music mirrors (Piped / Invidious), Audius, Internet Archive, iTunes Search, LRCLIB, and Lyrics.ovh.",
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
