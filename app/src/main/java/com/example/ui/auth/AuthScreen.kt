package com.example.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.credentials.CredentialManager
import com.example.R
import com.example.services.AuthActionResult
import com.example.services.AuthService
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.theme.AppThemeOption
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.paletteFor
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    authService: AuthService,
    selectedTheme: AppThemeOption,
    onSelectTheme: (AppThemeOption) -> Unit,
) {
    GoogleLoginScreen(
        authService = authService,
        selectedTheme = selectedTheme,
        onSelectTheme = onSelectTheme,
    )
}

@Composable
fun GoogleLoginScreen(
    authService: AuthService,
    selectedTheme: AppThemeOption,
    onSelectTheme: (AppThemeOption) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val palette = LocalGlassPalette.current

    var isSigningInGoogle by remember { mutableStateOf(false) }
    var isEnteringGuest by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isErrorStatus by remember { mutableStateOf(false) }

    val busy = isSigningInGoogle || isEnteringGuest

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
            Column(
                modifier = Modifier.widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Hero Glass Showcase
                GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val deskRequest = remember(context) {
                            ImageRequest.Builder(context)
                                .data(R.drawable.img_study_desk_zen_1797162634094)
                                .size(800, 450)
                                .crossfade(200)
                                .build()
                        }
                        AsyncImage(
                            model = deskRequest,
                            contentDescription = "RainyFocus tranquil study space",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(162.dp)
                                .clip(RoundedCornerShape(18.dp)),
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displayMedium,
                            color = palette.textPrimary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        ) {
                            GlassPill(text = "Pomodoro", leadingIcon = Icons.Rounded.Timer, selected = true)
                            GlassPill(text = "Soundscape", leadingIcon = Icons.Rounded.Headphones)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        ) {
                            GlassPill(text = "AI Tutor", leadingIcon = Icons.Rounded.AutoAwesome)
                            GlassPill(text = "Study Rooms", leadingIcon = Icons.Rounded.Groups)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Theme Mood Preview Selector
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Text(
                            text = "Choose Glass Atmosphere",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Spacer(Modifier.height(10.dp))
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(AppThemeOption.entries) { option ->
                                val optPalette = paletteFor(option)
                                val isSelected = option == selectedTheme
                                Column(
                                    modifier = Modifier
                                        .width(68.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectTheme(option)
                                        }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(
                                                androidx.compose.ui.graphics.Brush.linearGradient(
                                                    colors = listOf(optPalette.accentPrimary, optPalette.accentSecondary)
                                                )
                                            )
                                            .border(
                                                width = if (isSelected) 2.5.dp else 1.dp,
                                                color = if (isSelected) palette.textPrimary else palette.glassBorderBottom,
                                                shape = CircleShape,
                                            )
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = option.shortLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) palette.textPrimary else palette.textSecondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                AnimatedVisibility(visible = statusMessage != null) {
                    Column {
                        val noticeColor = if (isErrorStatus) palette.errorColor else palette.warningColor
                        GlassCard(
                            glowColor = noticeColor,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = statusMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { statusMessage = null }) {
                                    Text("Dismiss", color = noticeColor)
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }

                // Primary: Continue with Google
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        statusMessage = null
                        isSigningInGoogle = true
                        scope.launch {
                            val credentialManager = CredentialManager.create(context)
                            when (val result = authService.signInWithGoogle(context, credentialManager)) {
                                is AuthActionResult.Success -> {
                                    isSigningInGoogle = false
                                }
                                is AuthActionResult.Cancelled -> {
                                    isSigningInGoogle = false
                                    isErrorStatus = false
                                    statusMessage = result.message
                                }
                                is AuthActionResult.Error -> {
                                    isSigningInGoogle = false
                                    isErrorStatus = true
                                    statusMessage = result.message
                                }
                            }
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("google_sign_in_button"),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accentPrimary,
                        contentColor = palette.bgTop,
                        disabledContainerColor = palette.accentPrimary.copy(alpha = 0.55f),
                        disabledContentColor = palette.bgTop.copy(alpha = 0.8f),
                    ),
                ) {
                    if (isSigningInGoogle) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = palette.bgTop,
                            strokeWidth = 2.5.dp,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.signing_in),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    } else {
                        Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.sign_in_google),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Secondary: Continue as Guest
                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        statusMessage = null
                        isEnteringGuest = true
                        scope.launch {
                            try {
                                authService.continueAsGuest()
                            } finally {
                                isEnteringGuest = false
                            }
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("continue_as_guest_button"),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, palette.glassBorderTop),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = palette.glassSurface,
                        contentColor = palette.textPrimary,
                    ),
                ) {
                    if (isEnteringGuest) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = palette.textPrimary,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(10.dp))
                    } else {
                        Icon(Icons.Rounded.PersonOutline, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = stringResource(R.string.continue_as_guest),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    text = "Guest mode keeps your focus timer, flashcards, schedule, files & Gemini key saved on this device. You can link Google anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }

