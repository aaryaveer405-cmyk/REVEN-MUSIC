package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.RevenConfig
import com.example.data.local.UserPreferencesRepository
import com.example.ui.ImportUiState
import com.example.ui.components.RevenLogoMark
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SplashScreen(
    onboardingCompleted: Boolean,
    reducedMotion: Boolean,
    onNavigateToHome: () -> Unit,
    onNavigateToWelcome: () -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(if (reducedMotion) 180 else 560, easing = FastOutSlowInEasing),
        label = "splash_alpha",
    )
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.82f,
        animationSpec = tween(if (reducedMotion) 180 else 620, easing = FastOutSlowInEasing),
        label = "splash_scale",
    )
    val offsetY by animateFloatAsState(
        targetValue = if (visible) 0f else 48f,
        animationSpec = tween(if (reducedMotion) 180 else 650, easing = FastOutSlowInEasing),
        label = "splash_offset",
    )

    LaunchedEffect(onboardingCompleted) {
        visible = true
        delay(if (reducedMotion) 550L else 1150L)
        if (onboardingCompleted) onNavigateToHome() else onNavigateToWelcome()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .offset(y = offsetY.dp)
                .alpha(alpha)
                .scale(scale),
        ) {
            RevenLogoMark(size = 96.dp)
            Spacer(Modifier.height(20.dp))
            Text(
                text = "REVEN",
                style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "PURE SOUND. ZERO NOISE.",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF8E8E93),
            )
        }
    }
}

@Composable
fun WelcomeScreen(
    reducedMotion: Boolean,
    onGetStarted: () -> Unit,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "welcome_wave")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .safeDrawingPadding(),
    ) {
        val glowScale = if (reducedMotion) 1f else pulse
        Box(
            modifier = Modifier
                .size(280.dp)
                .align(Alignment.TopCenter)
                .padding(top = 72.dp)
                .scale(glowScale)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.08f),
                            Color.Transparent,
                        )
                    ),
                    shape = CircleShape,
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .padding(horizontal = 28.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RevenLogoMark(size = 90.dp)
                Spacer(Modifier.height(28.dp))
                Text(
                    text = "Welcome to REVEN",
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "A minimal, high-craft music player built for uninterrupted listening, synced lyrics, and pure dark focus.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xFF9A9AA0),
                    textAlign = TextAlign.Center,
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Version ${RevenConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF7A7A84),
                )
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onGetStarted,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFF2F2F7),
                        contentColor = Color(0xFF0A0A0C),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("onboarding_get_started"),
                ) {
                    Text(
                        text = "Get Started",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }
    }
}

@Composable
fun TermsOnboardingScreen(
    onAgreeAndContinue: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val scrollState = rememberScrollState()
    val hasReachedBottom by remember {
        derivedStateOf {
            scrollState.maxValue == 0 || scrollState.value >= (scrollState.maxValue - 28)
        }
    }
    val ctaContainer by androidx.compose.animation.animateColorAsState(
        targetValue = if (hasReachedBottom) Color(0xFFF2F2F7) else Color(0xFF1F1F24),
        animationSpec = tween(260),
        label = "terms_cta_bg",
    )
    val ctaContent by androidx.compose.animation.animateColorAsState(
        targetValue = if (hasReachedBottom) Color(0xFF0A0A0C) else Color(0xFF7E7E88),
        animationSpec = tween(260),
        label = "terms_cta_fg",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0C0C0E))
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(width = 88.dp, height = 4.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.25f)),
        )
        Spacer(Modifier.height(22.dp))
        RevenLogoMark(size = 84.dp)
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Terms of Use",
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF16161A),
                modifier = Modifier.fillMaxSize(),
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(scrollState)
                        .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 92.dp)
                        .testTag("terms_scroll_container"),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "Updated 08-Dec-2026",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    TermsFullContent()
                }
            }

            // Bottom subtle dark fade + pill CTA overlapping bottom like Mochy reference
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFF0C0C0E).copy(alpha = 0.92f),
                                Color(0xFF0C0C0E),
                            )
                        )
                    )
                    .padding(top = 24.dp, bottom = 6.dp, start = 8.dp, end = 8.dp),
            ) {
                Button(
                    onClick = onAgreeAndContinue,
                    enabled = hasReachedBottom,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ctaContainer,
                        contentColor = ctaContent,
                        disabledContainerColor = ctaContainer,
                        disabledContentColor = ctaContent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("terms_agree_button"),
                ) {
                    Text(
                        text = if (hasReachedBottom) "Agree and Continue" else "Read to the end first",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }
    }
}

@Composable
fun TermsFullContent() {
    val sections = listOf(
        null to "REVEN (${RevenConfig.VERSION_NAME}) is an independent Android music player created by ${RevenConfig.DEVELOPER_NAME}. It's a standalone third-party client, which means it isn't made by, affiliated with, or endorsed by any music service, record label, or artist whose content you may explore in it.",
        "Catalogs & Content" to "REVEN connects to publicly accessible music catalogs and user-selected audio files or playlist exports (including YouTube Music public streams, Audius, Internet Archive Creative Commons audio, and user-provided CSV/M3U files). Everything you stream comes from public external sources, and owners retain full rights to their work.",
        "Offline Downloads" to "Offline downloads are enabled only for tracks whose license or user ownership permits local saving. Downloaded audio is kept privately inside REVEN's app storage for personal listening only.",
        "Local-First Privacy" to "Your listener name, Listener ID, playlists, listening history, and preferences are stored locally on your device with Room and DataStore. REVEN does not sell, upload, or monetize your personal listening activity.",
        "Lyrics & Updates" to "Lyrics and track metadata are retrieved on-demand from public providers including LRCLIB and Lyrics.ovh. App update checks query public GitHub Releases and require explicit system confirmation before installing.",
        "Disclaimer" to "REVEN is provided on an 'as is' basis without warranties of any kind. Third-party catalog availability may change over time. Thank you for reading through to the end.",
    )
    sections.forEach { (heading, body) ->
        Column {
            if (!heading.isNullOrBlank()) {
                Text(
                    text = heading,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
                Spacer(Modifier.height(4.dp))
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFB4B4BC),
            )
        }
    }
}

@Composable
fun ProfileSetupScreen(
    onContinue: (name: String, listenerId: String, avatarUri: String?) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var name by remember { mutableStateOf("") }
    val listenerId = remember { UserPreferencesRepository.generateListenerId() }
    var avatarUri by remember { mutableStateOf<Uri?>(null) }
    val todayLabel = remember {
        SimpleDateFormat("d MMM yyyy", Locale.US).format(Date())
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) avatarUri = uri },
    )

    val previewName = name.trim().ifBlank { "Listener" }
    val canContinue = name.trim().isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .safeDrawingPadding()
            .padding(horizontal = 22.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 500.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 84.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.22f)),
            )
            Spacer(Modifier.height(22.dp))
            Text(
                text = "Create Your Profile",
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Personalize your REVEN Listener ID card.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF8E8E93),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))

            // Live Mochy-inspired Listener ID Card Preview
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF1A1A1F),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.8.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF232329), Color(0xFF151519)),
                            ),
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 18.dp, top = 16.dp, bottom = 18.dp, end = 10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "PROFILE $listenerId",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    letterSpacing = 0.7.sp,
                                ),
                                color = Color(0xFFB4B4BC),
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = Color(0xFF8E8E93),
                                modifier = Modifier.size(12.dp),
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
                                    .background(Color(0xFF34343B))
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                    .clickable {
                                        photoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                        )
                                    }
                                    .testTag("profile_avatar_picker"),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (avatarUri != null) {
                                    AsyncImage(
                                        model = avatarUri,
                                        contentDescription = "Selected profile picture",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.AddAPhoto,
                                        contentDescription = "Add optional profile photo",
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(24.dp),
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
                                Text(
                                    text = previewName,
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "joined at $todayLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF9A9AA2),
                                )
                            }
                        }
                    }

                    // Right vertical side strip
                    Box(
                        modifier = Modifier
                            .width(30.dp)
                            .height(146.dp)
                            .background(Color(0xFF101014)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${previewName.lowercase()}'s CARD",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                letterSpacing = 1.sp,
                            ),
                            color = Color.White.copy(alpha = 0.45f),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.rotate(90f),
                        )
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 32) name = it },
                label = { Text("Display Name") },
                placeholder = { Text("What should we call you?") },
                leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_name_input"),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Tap the circle on your card to add an optional photo.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF7A7A84),
                textAlign = TextAlign.Center,
            )
        }

        Button(
            onClick = { onContinue(name.trim(), listenerId, avatarUri?.toString()) },
            enabled = canContinue,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFF2F2F7),
                contentColor = Color(0xFF0A0A0C),
                disabledContainerColor = Color(0xFF1F1F24),
                disabledContentColor = Color(0xFF7E7E88),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("profile_continue_button"),
        ) {
            Text("Continue", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
        }
    }
}

@Composable
fun ImportOnboardingScreen(
    importState: ImportUiState,
    reducedMotion: Boolean,
    onImportLink: (String) -> Unit,
    onImportFile: (Uri) -> Unit,
    onSkipOrFinish: () -> Unit,
) {
    var playlistLink by remember { mutableStateOf("") }
    var selectedSource by remember { mutableStateOf("Spotify") }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> if (uri != null) onImportFile(uri) },
    )

    val marqueeTransition = rememberInfiniteTransition(label = "onboarding_marquee")
    val marqueeFraction by marqueeTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "marquee_shift",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Bring your music",
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
                TextButton(
                    onClick = onSkipOrFinish,
                    modifier = Modifier.testTag("onboarding_skip_import"),
                ) {
                    Text(
                        text = if (importState.importedPlaylistId != null) "Done" else "Skip",
                        color = Color.White,
                    )
                }
            }
            Text(
                text = "Import public Spotify or YouTube Music playlists, or exported CSV / M3U files.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF9A9AA2),
            )
            Spacer(Modifier.height(18.dp))

            // Smooth horizontal marquee strip of crisp monochrome platform tiles
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF141418),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp)),
            ) {
                val shiftPx = if (reducedMotion) 0 else -(marqueeFraction * 260f).roundToInt()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(86.dp)
                        .clip(RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(
                        modifier = Modifier
                            .offset { IntOffset(shiftPx, 0) }
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(2) {
                            OnboardingPlatformTile(bg = Color(0xFF0E0E12)) { TidalDiamondMinimalIcon(Modifier.size(30.dp)) }
                            OnboardingPlatformTile(bg = Color(0xFF26262E)) { YouTubeMusicMinimalIcon(Modifier.size(30.dp)) }
                            OnboardingPlatformTile(bg = Color(0xFF1DB954).copy(alpha = 0.16f)) { SpotifyMinimalIcon(Modifier.size(30.dp)) }
                            OnboardingPlatformTile(bg = Color(0xFF24242B)) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PlatformImportCard(
                    title = "Spotify",
                    subtitle = "Public link / CSV",
                    isSelected = selectedSource == "Spotify",
                    onClick = { selectedSource = "Spotify" },
                    iconContent = { SpotifyMinimalIcon(Modifier.size(28.dp)) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_source_spotify"),
                )
                PlatformImportCard(
                    title = "YouTube Music",
                    subtitle = "Public link / M3U",
                    isSelected = selectedSource == "YouTube Music",
                    onClick = { selectedSource = "YouTube Music" },
                    iconContent = { YouTubeMusicMinimalIcon(Modifier.size(28.dp)) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_source_ytm"),
                )
            }

            Spacer(Modifier.height(18.dp))
            OutlinedTextField(
                value = playlistLink,
                onValueChange = { playlistLink = it },
                label = { Text("Paste $selectedSource public playlist link") },
                placeholder = { Text("https://...") },
                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("import_link_input"),
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { onImportLink(playlistLink) },
                enabled = playlistLink.isNotBlank() && !importState.isImporting,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFF2F2F7),
                    contentColor = Color(0xFF0A0A0C),
                    disabledContainerColor = Color(0xFF1F1F24),
                    disabledContentColor = Color(0xFF7E7E88),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("import_link_button"),
            ) {
                if (importState.isImporting) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Resolving Playlist...")
                } else {
                    Text("Import From Link", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    fileLauncher.launch(arrayOf("text/*", "audio/x-mpegurl", "application/vnd.apple.mpegurl", "*/*"))
                },
                enabled = !importState.isImporting,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("import_file_button"),
            ) {
                Icon(Icons.Rounded.FileUpload, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Import CSV or M3U File")
            }

            if (importState.statusMessage != null) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!importState.isError) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Color.White,
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(
                            text = importState.statusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "Public playlist links and exported CSV/M3U files are supported without external account sign-in.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF7A7A84),
            )
        }

        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onSkipOrFinish,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFF2F2F7),
                contentColor = Color(0xFF0A0A0C),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("import_enter_reven_button"),
        ) {
            Text(
                text = if (importState.importedPlaylistId != null) "Enter REVEN" else "Continue to REVEN",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

@Composable
private fun OnboardingPlatformTile(
    bg: Color,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        modifier = Modifier
            .size(56.dp)
            .border(0.7.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun PlatformImportCard(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    iconContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF141418),
        modifier = modifier
            .border(
                width = if (isSelected) 1.4.dp else 0.7.dp,
                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.10f),
                shape = RoundedCornerShape(18.dp),
            )
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            iconContent()
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF8E8E93),
            )
        }
    }
}

@Composable
private fun SpotifyMinimalIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val r = size.minDimension / 2f
        drawCircle(color = Color(0xFF1DB954), radius = r)
        val stroke = Stroke(width = size.minDimension * 0.09f, cap = StrokeCap.Round)
        val arcs = listOf(0.38f to 0.16f, 0.52f to 0.13f, 0.66f to 0.10f)
        arcs.forEach { (yFrac, curve) ->
            val p = Path().apply {
                moveTo(size.width * 0.25f, size.height * yFrac)
                quadraticTo(
                    size.width * 0.52f,
                    size.height * (yFrac - curve),
                    size.width * 0.77f,
                    size.height * (yFrac + 0.04f),
                )
            }
            drawPath(p, color = Color(0xFF0A0A0E), style = stroke)
        }
    }
}

@Composable
private fun YouTubeMusicMinimalIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val r = size.minDimension / 2f
        val c = Offset(r, r)
        drawCircle(color = Color(0xFF2B2B32), radius = r)
        drawCircle(
            color = Color.White,
            radius = r * 0.68f,
            center = c,
            style = Stroke(width = size.minDimension * 0.07f),
        )
        val tri = Path().apply {
            moveTo(size.width * 0.42f, size.height * 0.34f)
            lineTo(size.width * 0.68f, size.height * 0.50f)
            lineTo(size.width * 0.42f, size.height * 0.66f)
            close()
        }
        drawPath(tri, color = Color.White)
    }
}

@Composable
private fun TidalDiamondMinimalIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val d = size.minDimension * 0.16f
        val cx = size.width / 2f
        val cy = size.height * 0.38f
        val pts = listOf(
            Offset(cx - d * 1.4f, cy),
            Offset(cx, cy),
            Offset(cx + d * 1.4f, cy),
            Offset(cx, cy + d * 1.4f),
        )
        pts.forEach { center ->
            val diamond = Path().apply {
                moveTo(center.x, center.y - d * 0.65f)
                lineTo(center.x + d * 0.65f, center.y)
                lineTo(center.x, center.y + d * 0.65f)
                lineTo(center.x - d * 0.65f, center.y)
                close()
            }
            drawPath(diamond, color = Color.White)
        }
    }
}
