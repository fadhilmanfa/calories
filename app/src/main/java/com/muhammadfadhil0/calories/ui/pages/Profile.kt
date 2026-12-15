package com.muhammadfadhil0.calories.ui.pages

import com.muhammadfadhil0.calories.ui.components.displayName
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.akun.AkunRepository
import com.muhammadfadhil0.calories.ui.components.AuthActions
import com.muhammadfadhil0.calories.ui.components.LocalAuth
import com.muhammadfadhil0.calories.ui.components.SettingsEntry
import com.muhammadfadhil0.calories.ui.components.SettingsGroup
import com.muhammadfadhil0.calories.ui.components.SettingsTone
import com.muhammadfadhil0.calories.ui.pages.ai.Ai
import com.muhammadfadhil0.calories.ui.pages.ai.AiLog
import com.muhammadfadhil0.calories.ui.pages.akun.Akun
import com.muhammadfadhil0.calories.ui.pages.notifikasi.Notifikasi
import com.muhammadfadhil0.calories.ui.pages.tampilan.Tampilan
import com.muhammadfadhil0.calories.ui.pages.tampilan.KebijakanPrivasi
import com.muhammadfadhil0.calories.ui.pages.tampilan.Tentang
import com.muhammadfadhil0.calories.ui.pages.tubuh.Tubuh
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

private enum class ProfileSection { AKUN, TUBUH, NOTIFIKASI, AI, AI_LOG, TAMPILAN, TENTANG, PRIVASI }

/** Hub like Pixel's Settings: each entry opens its own sub-page (see ui/pages/<sub>/). */
@Composable
fun Profile(modifier: Modifier = Modifier, topPadding: Dp = 0.dp, bottomPadding: Dp = 0.dp) {
    var section by rememberSaveable { mutableStateOf<ProfileSection?>(null) }
    // The AI log is opened from AI & scan, so back returns there instead of the hub.
    val back = { section = if (section == ProfileSection.AI_LOG) ProfileSection.AI else null }
    BackHandler(enabled = section != null, onBack = back)

    // Shared axis (X): opening slides in from the right, going back slides in from the left; both fade through.
    AnimatedContent(
        targetState = section,
        modifier = modifier,
        transitionSpec = {
            val forward = targetState != null && (initialState == null || targetState == ProfileSection.AI_LOG)
            val dir = if (forward) 1 else -1
            (fadeIn(tween(210, delayMillis = 90)) + slideInHorizontally(tween(300)) { dir * it / 8 })
                .togetherWith(fadeOut(tween(90)) + slideOutHorizontally(tween(300)) { -dir * it / 8 })
        },
        label = "profileSection"
    ) { target ->
        when (target) {
            ProfileSection.AKUN -> Akun(back, Modifier, topPadding, bottomPadding)
            ProfileSection.TUBUH -> Tubuh(back, Modifier, topPadding, bottomPadding)
            ProfileSection.AI -> Ai(back, Modifier, topPadding, bottomPadding, onOpenLog = { section = ProfileSection.AI_LOG })
            ProfileSection.AI_LOG -> AiLog(back, Modifier, topPadding, bottomPadding)
            ProfileSection.NOTIFIKASI -> Notifikasi(back, Modifier, topPadding, bottomPadding)
            ProfileSection.TAMPILAN -> Tampilan(back, Modifier, topPadding, bottomPadding)
            ProfileSection.TENTANG -> Tentang(back, Modifier, topPadding, bottomPadding)
            ProfileSection.PRIVASI -> KebijakanPrivasi(back, Modifier, topPadding, bottomPadding)
            null -> ProfileHub(Modifier, topPadding, bottomPadding) { section = it }
        }
    }
}

@Composable
private fun ProfileHub(modifier: Modifier, topPadding: Dp, bottomPadding: Dp, onOpen: (ProfileSection) -> Unit) {
    val name = AkunRepository(LocalContext.current).name
    val auth = LocalAuth.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(top = topPadding)
            .verticalScroll(rememberScrollState())
            // Bottom padding inside the scroll so the last entry can scroll clear of the nav bar.
            .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = bottomPadding + 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(modifier = Modifier.size(72.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_person_filled),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        Text(text = displayName(name), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
        if (!auth.signedIn) GuestSignIn(onSignIn = auth.openLogin)

        SettingsGroup(
            listOf(
                SettingsEntry(R.drawable.ic_person_filled, stringResource(R.string.akun_title), stringResource(R.string.profile_account_sub), SettingsTone.PRIMARY) { onOpen(ProfileSection.AKUN) },
                SettingsEntry(R.drawable.ic_schedule, stringResource(R.string.body_title), stringResource(R.string.profile_body_sub), SettingsTone.SECONDARY) { onOpen(ProfileSection.TUBUH) },
                SettingsEntry(R.drawable.ic_notifications_filled, stringResource(R.string.notif_title), stringResource(R.string.profile_notif_sub), SettingsTone.TERTIARY) { onOpen(ProfileSection.NOTIFIKASI) }
            )
        )
        SettingsGroup(
            listOf(SettingsEntry(R.drawable.ic_spark, stringResource(R.string.ai_title), stringResource(R.string.profile_ai_sub), SettingsTone.TERTIARY) { auth.requestAi { onOpen(ProfileSection.AI) } })
        )
        SettingsGroup(
            listOf(
                SettingsEntry(R.drawable.ic_palette, stringResource(R.string.display_title), stringResource(R.string.profile_display_sub), SettingsTone.SECONDARY) { onOpen(ProfileSection.TAMPILAN) },
                SettingsEntry(R.drawable.ic_info, stringResource(R.string.about_title), stringResource(R.string.profile_about_sub), SettingsTone.NEUTRAL) { onOpen(ProfileSection.TENTANG) },
                SettingsEntry(R.drawable.ic_lock, stringResource(R.string.about_privacy), stringResource(R.string.profile_privacy_sub), SettingsTone.NEUTRAL) { onOpen(ProfileSection.PRIVASI) }
            )
        )
    }
}

/** Guests keep everything on this phone; signing in backs it up and unlocks AI. */
@Composable
private fun GuestSignIn(onSignIn: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.profile_guest_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Button(onClick = onSignIn, shape = CircleShape) { Text(stringResource(R.string.login_sign_in)) }
    }
}

@Preview(showBackground = true)
@Composable
private fun ProfileGuestPreview() {
    CaloriesTheme(dynamicColor = false) {
        CompositionLocalProvider(LocalAuth provides AuthActions(signedIn = false, aiReady = false, openLogin = {}, requestAi = {})) {
            Profile()
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ProfilePreview() {
    CaloriesTheme(dynamicColor = false) {
        Profile()
    }
}
