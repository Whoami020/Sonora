package com.example

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.TrackEntity
import com.example.player.PlaybackUiState
import com.example.ui.screens.PlayerScreen
import com.example.ui.theme.SonoraTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlayerScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `player screen controls trigger callbacks and progress syncs with playback state`() {
        val sampleTrack = TrackEntity(
            id = 1L,
            title = "Lluvia en Tokio",
            artist = "Kaito Mori",
            album = "Luces de Neón",
            genre = "Lo-Fi",
            durationMs = 120_000L,
            coverKey = "midnight",
            isOfflineReady = true
        )

        val stateFlow = MutableStateFlow(
            PlaybackUiState(
                currentTrack = sampleTrack,
                queue = listOf(sampleTrack),
                currentIndex = 0,
                isPlaying = false,
                positionMs = 15_000L,
                durationMs = 120_000L
            )
        )

        var togglePlayPauseCount = 0
        var nextCount = 0
        var previousCount = 0

        composeTestRule.setContent {
            val state by stateFlow.collectAsStateWithLifecycle()
            SonoraTheme(darkTheme = true) {
                PlayerScreen(
                    playbackState = state,
                    downloadProgress = emptyMap(),
                    onBack = {},
                    onTogglePlayPause = {
                        togglePlayPauseCount++
                        stateFlow.value = stateFlow.value.copy(isPlaying = !stateFlow.value.isPlaying)
                    },
                    onSeekTo = { target ->
                        stateFlow.value = stateFlow.value.copy(positionMs = target)
                    },
                    onSkipNext = { nextCount++ },
                    onSkipPrevious = { previousCount++ },
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFavorite = {},
                    onDownloadOffline = {},
                    onAddToPlaylist = {},
                    onOpenQueue = {}
                )
            }
        }

        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Lluvia en Tokio").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("player_progress_bar").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("player_progress_slider").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("player_current_time").performScrollTo().assertTextEquals("00:15")
        composeTestRule.onNodeWithTag("player_total_time").performScrollTo().assertTextEquals("02:00")
        composeTestRule.onNodeWithContentDescription("Reproducir").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("player_play_pause_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, togglePlayPauseCount)
        composeTestRule.onNodeWithContentDescription("Pausar").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("player_next_button").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("player_previous_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, nextCount)
        assertEquals(1, previousCount)

        stateFlow.value = stateFlow.value.copy(positionMs = 65_000L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("player_current_time").performScrollTo().assertTextEquals("01:05")
    }
}
