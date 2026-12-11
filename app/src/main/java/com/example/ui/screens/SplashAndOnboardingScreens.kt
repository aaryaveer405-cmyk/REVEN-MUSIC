package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.RevenConfig
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.SpotifyPlaylistPreviewState
import com.example.data.remote.SpotifyPlaylistSummary
import com.example.data.remote.SpotifySessionState
import com.example.ui.ImportUiState
import com.example.ui.components.RevenLogoMark
import com.example.ui.components.SpotifyImportContent
import com.example.ui.performance.LocalPerformanceConfig
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SplashScreen(
    onboardingCompleted: Boolean,
    reducedMotion: Boolean,
    onNavigateToHome: () -> Unit,
    onNavigateToWelcome: () -> Unit,
) {
    val currentOnboardingCompleted by androidx.compose.runtime.rememberUpdatedState(onboardingCompleted)
    var stage by remember { mutableStateOf(0) } // 0 = centered, 1 = exit up-left
    val density = LocalDensity.current

    val alpha by animateFloatAsState(
        targetValue = if (stage == 0) 1f else 0f,
        animationSpec = tween(if (reducedMotion) 200 else 440, easing = FastOutSlowInEasing),
        label = "splash_alpha",
    )
    val scale by animateFloatAsState(
        targetValue = if (stage == 0) 1f else 0.36f,
        animationSpec = tween(if (reducedMotion) 220 else 500, easing = FastOutSlowInEasing),
        label = "splash_scale",
    )
    val offsetY by animateFloatAsState(
        targetValue = if (stage == 0) 0f else with(density) { -320.dp.toPx() },
        animationSpec = tween(if (reducedMotion) 220 else 500, easing = FastOutSlowInEasing),
        label = "splash_offset_y",
    )
    val offsetX by animateFloatAsState(
        targetValue = if (stage == 0) 0f else with(density) { -135.dp.toPx() },
        animationSpec = tween(if (reducedMotion) 220 else 500, easing = FastOutSlowInEasing),
        label = "splash_offset_x",
    )

    LaunchedEffect(Unit) {
        delay(if (reducedMotion) 320L else 700L)
        stage = 1
        delay(if (reducedMotion) 220L else 500L)
        if (currentOnboardingCompleted) onNavigateToHome() else onNavigateToWelcome()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                translationX = offsetX
                translationY = offsetY
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
            },
            contentAlignment = Alignment.Center,
        ) {
            RevenLogoMark(size = 110.dp)
        }
    }
}

@Composable
private fun OnboardingTopBar(
    stepNumber: Int,
    totalSteps: Int,
    onBack: (() -> Unit)? = null,
    backTag: String = "onboarding_back",
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(44.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(Color(0xFF16161B))
                    .border(0.6.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                    .testTag(backTag),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        } else {
            Spacer(Modifier.size(44.dp))
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xFF16161B),
            modifier = Modifier.border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(50)),
        ) {
            Text(
                text = "Step $stepNumber of $totalSteps",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Medium,
                ),
                color = Color(0xFFA0A0AA),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        if (trailing != null) {
            trailing()
        } else {
            Spacer(Modifier.size(44.dp))
        }
    }
}

@Composable
fun WelcomeScreen(
    reducedMotion: Boolean,
    onGetStarted: () -> Unit,
) {
    var appeared by remember { mutableStateOf(reducedMotion) }
    LaunchedEffect(Unit) {
        appeared = true
    }

    val glowScale = if (reducedMotion) {
        1f
    } else {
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
        pulse
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .safeDrawingPadding(),
    ) {
        Box(
            modifier = Modifier
                .size(290.dp)
                .align(Alignment.TopCenter)
                .padding(top = 64.dp)
                .graphicsLayer {
                    scaleX = glowScale
                    scaleY = glowScale
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.085f),
                            Color.Transparent,
                        ),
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
            Spacer(Modifier.height(20.dp))

            AnimatedVisibility(
                visible = appeared,
                enter = fadeIn(tween(420)) + slideInVertically(tween(420, easing = FastOutSlowInEasing)) { 28 },
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    RevenLogoMark(size = 92.dp)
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OnboardingTopBar(
                stepNumber = 1,
                totalSteps = 3,
                onBack = onBack,
                backTag = "terms_back_button",
            )
            Spacer(Modifier.height(6.dp))
            RevenLogoMark(size = 76.dp)
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Terms of Use",
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))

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
                                ),
                            ),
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
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                OnboardingTopBar(
                    stepNumber = 2,
                    totalSteps = 3,
                    onBack = onBack,
                    backTag = "profile_back_button",
                )
                Spacer(Modifier.height(8.dp))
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
                Spacer(Modifier.height(22.dp))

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
                    .padding(top = 12.dp, bottom = 6.dp)
                    .height(54.dp)
                    .testTag("profile_continue_button"),
            ) {
                Text("Continue", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            }
        }
    }
}

@Composable
fun ImportOnboardingScreen(
    spotifySession: SpotifySessionState,
    importState: ImportUiState,
    onOpenSpotifySignIn: () -> Unit,
    onRefreshPlaylists: () -> Unit,
    onDisconnectSpotify: () -> Unit,
    onImportSelectedPlaylists: (Set<String>) -> Unit,
    onImportLink: (String) -> Unit,
    onImportFile: (Uri) -> Unit,
    onCancelImport: () -> Unit,
    onRetryImport: () -> Unit,
    onClearImportState: () -> Unit,
    onShowMessage: (String) -> Unit,
    onContinue: () -> Unit,
    onBack: () -> Unit,
    playlistPreviewState: SpotifyPlaylistPreviewState = SpotifyPlaylistPreviewState(),
    onInspectPlaylist: (SpotifyPlaylistSummary) -> Unit = {},
    onClosePlaylistPreview: () -> Unit = {},
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 540.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                OnboardingTopBar(
                    stepNumber = 3,
                    totalSteps = 3,
                    onBack = onBack,
                    backTag = "import_onboarding_back",
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Bring Your Music",
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Connect Spotify to import your playlists & Liked Songs, or skip and start listening right away.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF8E8E93),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))

                SpotifyImportContent(
                    spotifySession = spotifySession,
                    importState = importState,
                    onOpenSpotifySignIn = onOpenSpotifySignIn,
                    onRefreshPlaylists = onRefreshPlaylists,
                    onDisconnectSpotify = onDisconnectSpotify,
                    onImportSelectedPlaylists = onImportSelectedPlaylists,
                    onImportLink = onImportLink,
                    onImportFile = onImportFile,
                    onCancelImport = onCancelImport,
                    onRetryImport = onRetryImport,
                    onClearImportState = onClearImportState,
                    onDoneAfterImport = {
                        onClearImportState()
                        onContinue()
                    },
                    playlistPreviewState = playlistPreviewState,
                    onInspectPlaylist = onInspectPlaylist,
                    onClosePlaylistPreview = onClosePlaylistPreview,
                    onShowMessage = onShowMessage,
                )
                Spacer(Modifier.height(16.dp))
            }

            Button(
                onClick = onContinue,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (importState.importedCount > 0) Color(0xFFF2F2F7) else Color(0xFF1D1D24),
                    contentColor = if (importState.importedCount > 0) Color(0xFF0A0A0C) else Color.White,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 6.dp)
                    .height(52.dp)
                    .testTag("import_onboarding_continue"),
            ) {
                Text(
                    text = if (importState.importedCount > 0 || spotifySession.isSignedIn) "Continue to REVEN" else "Skip for now",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}

