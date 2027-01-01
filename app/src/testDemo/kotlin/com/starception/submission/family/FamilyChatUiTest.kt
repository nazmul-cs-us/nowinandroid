package com.starception.submission.family

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.starception.submission.core.designsystem.theme.NiaTheme
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.rules.TemporaryFolder
import android.graphics.BitmapFactory
import com.starception.submission.core.model.data.ThemeBrand
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = HiltTestApplication::class, qualifiers = "w390dp-h844dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class FamilyChatUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val images = TemporaryFolder()
    private val peer = "amina.khan@xmpp.starception.com"
    private fun state() = FamilyUiState(
        me = "omar@xmpp.starception.com", connected = true, serviceReady = true,
        chatPeer = peer, members = listOf(FamilyMember(peer, "accepted", "online")),
        chatDraft = "Assalamu alaikum",
    )

    @Test fun outgoingMessagesShowSentDeliveredAndSeen() {
        val sent = FamilyChatMessage("receipt", state().me, peer, "Salaam", 1, 1000)
        val ui = mutableStateOf(state().copy(messages = listOf(sent)))
        compose.setContent { NiaTheme { FamilyScreenContent(ui.value) } }
        compose.onNodeWithContentDescription("Sent").assertIsDisplayed()
        compose.runOnIdle { ui.value = ui.value.copy(messages = listOf(sent.copy(deliveredAt = 2000))) }
        compose.onNodeWithContentDescription("Delivered").assertIsDisplayed()
        compose.onNodeWithContentDescription("Sent").assertDoesNotExist()
        compose.runOnIdle { ui.value = ui.value.copy(messages = listOf(sent.copy(deliveredAt = 2000, seenAt = 3000))) }
        compose.onNodeWithContentDescription("Seen").assertIsDisplayed()
        compose.onNodeWithContentDescription("Delivered").assertDoesNotExist()
    }

    @Test fun staleMessageResponsesCannotUndoSeenReceipts() {
        val sent = FamilyChatMessage("receipt", state().me, peer, "Salaam", 1, 1000)
        val seen = sent.copy(deliveredAt = 2000, seenAt = 3000)
        assertEquals(seen, seen.mergeReceipt(sent))
        assertEquals(seen, sent.mergeReceipt(seen))
        assertEquals(seen, seen.mergeReceipt(sent.copy(deliveredAt = 2000)))
    }

    @Test fun readCallbacksContainOnlyMessagesInTheViewport() {
        val rows = (1..25).map { FamilyChatMessage("visible-$it", peer, state().me, "Salaam $it", it.toLong(), 1000) }
        var visible = emptyList<String>()
        compose.setContent { NiaTheme {
            FamilyScreenContent(state().copy(messages = rows), FamilyActions(readChat = { visible = it }))
        } }
        compose.waitUntil(5000) { "visible-25" in visible }
        compose.runOnIdle {
            assertFalse("visible-1" in visible)
            assertTrue(visible.size < rows.size)
        }
    }

    @Test fun offlineContactShowsLastSeenInChatAndProfile() {
        val member = FamilyMember(peer, "accepted", "offline", System.currentTimeMillis() - 150000)
        compose.setContent { NiaTheme { FamilyScreenContent(state().copy(members = listOf(member))) } }
        compose.onNodeWithText("Last seen 2m ago").assertIsDisplayed()
        compose.onNodeWithContentDescription("Contact details").performClick()
        compose.onNodeWithText("Last seen 2 minutes ago").assertIsDisplayed()
    }

    @Test fun offlineDirectoryShowsLastSeenButUnavailableServiceDoesNotExposeStaleTimes() {
        val member = FamilyMember(peer, "accepted", "offline", System.currentTimeMillis() - 150000)
        val ui = mutableStateOf(state().copy(chatPeer = null, members = listOf(member)))
        compose.setContent { NiaTheme { FamilyScreenContent(ui.value) } }
        compose.onNodeWithContentDescription("Family contacts").performClick()
        compose.onNodeWithText("Last seen 2m ago").assertIsDisplayed()
        compose.runOnIdle { ui.value = ui.value.copy(serviceReady = false) }
        compose.onNodeWithText("Last seen 2m ago").assertDoesNotExist()
    }

    @Test fun signedOutLandingHasAVisibleWorkingBackButton() {
        var exits = 0
        compose.setContent { NiaTheme { FamilyScreenContent(FamilyUiState(), FamilyActions(exit = { exits++ })) } }
        compose.onNodeWithContentDescription("Back to app").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, exits) }
    }

    private fun assertFamilyBadgesClearHouse() {
        fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        val artwork = bounds("familyArtwork")
        val house = bounds("familyLandingHouse")
        val (left, right) = listOf(bounds("familyLandingVoiceIcon"), bounds("familyLandingVideoIcon"))
            .sortedBy { it.left }
        assertTrue("Both badges should fit in the artwork", left.left >= artwork.left && right.right <= artwork.right)
        assertTrue("A visible gap should separate each badge from the house",
            left.right < house.left && house.right < right.left)
    }

    @Test fun signedOutLandingShowsVoiceAndVideoAsIllustrationsNotAvailableCallActions() {
        compose.setContent { NiaTheme { FamilyScreenContent(FamilyUiState()) } }
        compose.onNodeWithTag("familyLandingVoiceIcon").assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithTag("familyLandingVideoIcon").assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText("Sign in").assertIsDisplayed()
    }

    @Test fun signedOutModeSwitchCanReverseWhileTheFormExpands() {
        compose.setContent { NiaTheme { FamilyScreenContent(FamilyUiState()) } }
        fun height(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.height
        assertFamilyBadgesClearHouse()
        val artwork = height("familyArtwork")
        val form = height("familyAccountForm")
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("New to Family? Create an account").performClick()
        repeat(12) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        assertFamilyBadgesClearHouse()
        val midwayArtwork = height("familyArtwork")
        val midwayForm = height("familyAccountForm")
        assertTrue(midwayArtwork < artwork)
        assertTrue(midwayForm > form)
        compose.onNodeWithText("Already have an account? Sign in").performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText("Sign in").assertIsDisplayed()
        compose.onNodeWithContentDescription("Confirm password").assertDoesNotExist()
        assertEquals(artwork, height("familyArtwork"), 1f)
        assertEquals(form, height("familyAccountForm"), 1f)

        compose.onNodeWithText("New to Family? Create an account").performClick()
        assertFamilyBadgesClearHouse()
        assertTrue(height("familyArtwork") < midwayArtwork)
        assertTrue(height("familyAccountForm") > midwayForm)
    }

    @Test fun signedOutFormValidatesThenSubmitsFromTheKeyboard() {
        var submitted: Pair<String, String>? = null
        compose.setContent { NiaTheme {
            FamilyScreenContent(FamilyUiState(), FamilyActions(signIn = { name, password -> submitted = name to password }))
        } }
        compose.onNodeWithText("Sign in").performClick()
        compose.onNodeWithText("Enter your Family account.").assertIsDisplayed()
        compose.runOnIdle { assertEquals(null, submitted) }
        compose.onNodeWithContentDescription("Family account").performTextInput("amina")
        compose.onNodeWithContentDescription("Password").performTextInput("demo passphrase")
        compose.onNodeWithContentDescription("Password").performImeAction()
        compose.runOnIdle { assertEquals("amina" to "demo passphrase", submitted) }
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun signedOutWideWindowSeparatesIntroAndForm() {
        compose.setContent { NiaTheme { FamilyScreenContent(FamilyUiState()) } }
        val intro = compose.onNodeWithTag("familyWelcome").fetchSemanticsNode().boundsInRoot
        val form = compose.onNodeWithTag("familyAccountForm").fetchSemanticsNode().boundsInRoot
        assertTrue(intro.right < form.left)
        assertFamilyBadgesClearHouse()
        compose.onNodeWithText("Sign in").assertIsDisplayed()
        compose.onNodeWithText("New to Family? Create an account").assertIsDisplayed()
        compose.onRoot().captureFamilyPreview("family-landing-wide")
    }

    @Test fun signedOutFormViewportEndsAboveTheFloatingNavigation() {
        compose.setContent { NiaTheme {
            Box(Modifier.fillMaxWidth().height(720.dp)) {
                FamilyScreenContent(FamilyUiState())
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(72.dp).testTag("floatingNavigation"))
            }
        } }
        val form = compose.onNodeWithTag("familyContentViewport").fetchSemanticsNode().boundsInRoot
        val navigation = compose.onNodeWithTag("floatingNavigation").fetchSemanticsNode().boundsInRoot
        assertTrue("The form must not extend behind app navigation", form.bottom <= navigation.top)
        compose.onNodeWithText("Only people you invite and accept").performScrollTo().assertIsDisplayed()
        val footer = compose.onNodeWithText("Only people you invite and accept").fetchSemanticsNode().boundsInRoot
        assertTrue("The privacy footer must not be hidden by navigation", footer.bottom <= navigation.top)
    }

    @Test fun signedInFamilyHasAVisibleWorkingBackButton() {
        var exits = 0
        compose.setContent { NiaTheme { FamilyScreenContent(state().copy(chatPeer = null), FamilyActions(exit = { exits++ })) } }
        compose.onNodeWithContentDescription("Back to app").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, exits) }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi")
    fun signedOutLandingKeepsBackAndSignUpReachableWithLargeText() {
        compose.setContent { NiaTheme {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1.6f)) {
                FamilyScreenContent(FamilyUiState())
            }
        } }
        compose.onNodeWithContentDescription("Back to app").assertIsDisplayed()
        assertFamilyBadgesClearHouse()
        compose.onNodeWithText("New to Family? Create an account").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Confirm password").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Back to app").assertIsDisplayed()
    }

    @Test fun returningFromAConversationRestoresTheFilteredFamilyList() {
        val other = FamilyMember("omar.hassan@xmpp.starception.com", "accepted", "online")
        val ui = mutableStateOf(state().copy(chatPeer = null, members = state().members + other))
        compose.setContent {
            NiaTheme {
                FamilyScreenContent(
                    state = ui.value,
                    actions = FamilyActions(
                        openChat = { ui.value = ui.value.copy(chatPeer = it) },
                        closeChat = { ui.value = ui.value.copy(chatPeer = null) },
                    ),
                )
            }
        }
        compose.onNodeWithContentDescription("Search family").performTextInput("Amina")
        compose.onNodeWithText("Amina Khan").performClick()
        compose.onNodeWithContentDescription("Message").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back to family").performClick()
        compose.onNodeWithText("Amina Khan").assertIsDisplayed()
        compose.onNodeWithText("Omar Hassan").assertDoesNotExist()
        compose.onNodeWithContentDescription("Message").assertDoesNotExist()
    }

    @Test fun chatInfoOpensTheFullProfileAndBackPreservesTheDraft() {
        var closed = false
        compose.setContent { NiaTheme(themeBrand = ThemeBrand.COASTAL, disableDynamicTheming = true) {
            FamilyScreenContent(state(), FamilyActions(closeChat = { closed = true }))
        } }
        compose.onNodeWithContentDescription("Contact details").performClick()
        compose.onNodeWithText("FAMILY ACCOUNT").assertIsDisplayed()
        compose.onNodeWithText(peer).assertIsDisplayed()
        compose.onNodeWithContentDescription("Back to conversation").performClick()
        compose.onNodeWithText("Assalamu alaikum").assertIsDisplayed()
        compose.runOnIdle { assertEquals(false, closed) }
    }

    @Test fun profileMessageReturnsToTheExistingConversationAndCallsUseTheSamePeer() {
        var called: String? = null
        var openedAnotherChat = false
        compose.setContent { NiaTheme {
            FamilyScreenContent(state(), FamilyActions(voice = { called = it }, openChat = { openedAnotherChat = true }))
        } }
        compose.onNodeWithContentDescription("Open profile for Amina Khan").performClick()
        compose.onNodeWithText("Message").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Voice call").performClick()
        compose.runOnIdle { assertEquals(peer, called); assertEquals(false, openedAnotherChat) }
    }

    @Test fun sendButtonAndKeyboardRespectSendingAndConnectionState() {
        val uiState = mutableStateOf(state())
        var sends = 0
        compose.setContent { NiaTheme {
            FamilyScreenContent(uiState.value, FamilyActions(sendMessage = { sends++ }))
        } }
        compose.onNodeWithContentDescription("Message").performImeAction()
        compose.runOnIdle { assertEquals(1, sends); uiState.value = state().copy(chatSending = true) }
        compose.onNodeWithContentDescription("Send message").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Message").performImeAction()
        compose.runOnIdle { assertEquals(1, sends); uiState.value = state().copy(connected = false, serviceReady = false) }
        compose.onNodeWithContentDescription("Send message").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Voice call").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Message").performImeAction()
        compose.runOnIdle { assertEquals(1, sends) }
    }

    @Test fun darkChatKeepsTheSyncErrorAndDraftVisibleWithWorkingRetry() {
        var retries = 0
        compose.setContent { NiaTheme(darkTheme = true) {
            FamilyScreenContent(state().copy(chatError = "Could not sync this conversation. Your draft is still here. Please retry."),
                FamilyActions(retryMessages = { retries++ }))
        } }
        compose.onNodeWithText("Could not sync this conversation. Your draft is still here. Please retry.").assertIsDisplayed()
        compose.onNodeWithText("Assalamu alaikum").assertIsDisplayed()
        compose.onNodeWithText("Refresh").performClick()
        compose.runOnIdle { assertEquals(1, retries) }
    }

    @Test fun disconnectedProfileCannotShowStaleOnlinePresenceOrPlaceCalls() {
        compose.setContent { NiaTheme {
            FamilyScreenContent(state().copy(serviceReady = false))
        } }
        compose.onNodeWithContentDescription("Contact details").performClick()
        compose.onNodeWithText("Online").assertDoesNotExist()
        compose.onNodeWithText("Status unavailable").assertIsDisplayed()
        compose.onNodeWithContentDescription("Voice call").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Video call").assertIsNotEnabled()
    }

    @Test fun largerTextProfileCanScrollToActionsAndReturnToTheDraft() {
        compose.setContent { NiaTheme(darkTheme = true) {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.8f)) {
                FamilyScreenContent(state())
            }
        } }
        compose.onNodeWithContentDescription("Contact details").performClick()
        compose.onNodeWithText(peer).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Message").performScrollTo().performClick()
        compose.onNodeWithText("Assalamu alaikum").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi")
    fun narrowVideoControlsDoNotOverlapAndKeepTheirRealActions() {
        val events = mutableListOf<String>()
        compose.setContent { NiaTheme {
            FamilyCallContent(state().copy(call = FamilyCall("layout-test", peer,
                "omar@xmpp.starception.com", "video", "active", 2, Long.MAX_VALUE, true)),
                actions = FamilyCallActions(mute = { events += "mute" }, speaker = { events += "speaker" },
                    camera = { events += "camera" }, flip = { events += "flip" }, hangup = { events += "end" }))
        } }
        val labels = listOf("Camera", "Mute", "Flip", "Speaker", "End call")
        val bounds = labels.map { label ->
            compose.onNodeWithContentDescription(label).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        for (i in bounds.indices) for (j in i + 1 until bounds.size) {
            assertFalse("${labels[i]} overlaps ${labels[j]}", bounds[i].overlaps(bounds[j]))
        }
        labels.forEach { compose.onNodeWithContentDescription(it).performClick() }
        compose.runOnIdle { assertEquals(listOf("camera", "mute", "flip", "speaker", "end"), events) }
    }

    @Test fun keyboardInsetKeepsTheComposerImmediatelyAboveTheKeyboard() {
        compose.setContent { NiaTheme { FamilyDesign {
            Box(Modifier.fillMaxWidth().height(640.dp)) {
                FamilyChatContent(state(), FamilyActions(), contentInsets = WindowInsets(top = 24.dp, bottom = 300.dp))
            }
        } } }
        val send = compose.onNodeWithContentDescription("Send message").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(330f, send.bottom, 1f) // 640 - 300 keyboard - 10 composer margin.
        compose.onNodeWithContentDescription("Message").assertIsDisplayed()
    }

    @Test fun activityRequestsResizeInsteadOfPanningTheWholeConversation() {
        compose.setContent { NiaTheme { FamilyScreenContent(state()) } }
        compose.runOnIdle {
            val info = compose.activity.packageManager.getActivityInfo(
                android.content.ComponentName(compose.activity, com.starception.submission.MainActivity::class.java), 0)
            assertTrue(info.softInputMode and android.view.WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST ==
                android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
    }

    @Test fun lightBottomBarDoesNotCastAShadowOverTheGestureArea() = assertGestureAreaMatchesSurface(false)

    @Test fun darkBottomBarDoesNotCastAShadowOverTheGestureArea() = assertGestureAreaMatchesSurface(true)

    @Test fun familySelectionTravelsBetweenChatsAndContacts() {
        val directory = mutableStateOf(false)
        compose.setContent {
            NiaTheme(darkTheme = false, themeBrand = ThemeBrand.ROYAL) {
                Box(Modifier.fillMaxSize()) {
                    FamilyBottomBar(
                        directory = directory.value,
                        unread = 0,
                        contacts = { directory.value = true },
                        chats = { directory.value = false },
                        invite = {},
                        alerts = {},
                        settings = {},
                        modifier = Modifier.align(Alignment.BottomCenter),
                        navigationInsets = WindowInsets(0, 0, 0, 0),
                    )
                }
            }
        }
        val contacts = compose.onNodeWithContentDescription("Family contacts")
        val chats = compose.onNodeWithContentDescription("Family chats")
        val contactsCenter = contacts.fetchSemanticsNode().boundsInRoot.center
        val chatsCenter = chats.fetchSemanticsNode().boundsInRoot.center
        val indicator = compose.onNodeWithTag("familyNavigationSelection")
        fun indicatorCenter() = indicator.fetchSemanticsNode().boundsInRoot.center.x

        assertEquals(chatsCenter.x, indicatorCenter(), 2f)
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { directory.value = true }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        val widths = mutableListOf<Float>()
        val frames = List(8) {
            compose.mainClock.advanceTimeByFrame()
            widths += indicator.fetchSemanticsNode().boundsInRoot.width
            indicatorCenter()
        }
        assertTrue(
            "Expected the highlight to travel from ${chatsCenter.x} to ${contactsCenter.x}. Frames were $frames",
            frames.any { it in contactsCenter.x + 3f..chatsCenter.x - 3f },
        )
        assertTrue("The circle should stretch into a capsule while travelling", widths.any { it > 37f })
        compose.mainClock.autoAdvance = true
        contacts.assertIsSelected()
        assertEquals(contactsCenter.x, indicatorCenter(), 2f)
        assertEquals(36f, indicator.fetchSemanticsNode().boundsInRoot.width, 1f)
    }

    @Test fun reversingAConversationMorphKeepsOnlyTheCurrentSurfaceInteractive() {
        val ui = mutableStateOf(state().copy(chatPeer = null))
        var calls = 0
        var sends = 0
        compose.setContent { NiaTheme {
            FamilyScreenContent(ui.value, FamilyActions(
                openChat = { ui.value = ui.value.copy(chatPeer = it) },
                closeChat = { ui.value = ui.value.copy(chatPeer = null) },
                voice = { calls++ }, sendMessage = { sends++ },
            ))
        } }
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { ui.value = ui.value.copy(chatPeer = peer) }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(96)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Message").assertExists()
        compose.onNodeWithContentDescription("Family contacts").assertDoesNotExist()
        compose.runOnIdle { ui.value = ui.value.copy(chatPeer = null) }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(64)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Message").assertDoesNotExist()
        compose.onNodeWithContentDescription("Voice call").assertDoesNotExist()
        compose.onNodeWithContentDescription("Family contacts").assertExists()
        compose.runOnIdle { ui.value = ui.value.copy(chatPeer = peer) }
        compose.mainClock.autoAdvance = true
        compose.onNodeWithContentDescription("Message").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back to family").performClick()
        compose.onNodeWithContentDescription("Family contacts").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, calls); assertEquals(0, sends) }
    }

    @Test fun reversingTheProfileMorphReturnsToTheSameDraftWithoutCallingOrSending() {
        var calls = 0
        var sends = 0
        compose.setContent { NiaTheme {
            FamilyScreenContent(state(), FamilyActions(voice = { calls++ }, sendMessage = { sends++ }))
        } }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Contact details").performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(96)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Message").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back to conversation").performClick()
        compose.mainClock.autoAdvance = true
        compose.onNodeWithContentDescription("Message").assertIsDisplayed()
        compose.onNodeWithText("Assalamu alaikum").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back to conversation").assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, calls); assertEquals(0, sends) }
    }

    private fun assertGestureAreaMatchesSurface(dark: Boolean) {
        var expected = 0
        compose.setContent { NiaTheme(darkTheme = dark, themeBrand = com.starception.submission.core.model.data.ThemeBrand.ROYAL) {
            val surface = androidx.compose.material3.MaterialTheme.colorScheme.surface.toArgb()
            androidx.compose.runtime.SideEffect { expected = surface }
            FamilyDesign {
            // An opposite parent colour exposes any unpainted navigation inset.
            Box(Modifier.fillMaxSize().background(Color.Magenta).testTag("familyCanvas")) {
                FamilyBottomBar(false, 0, {}, {}, {}, {}, {}, Modifier.align(Alignment.BottomCenter),
                    navigationInsets = WindowInsets(bottom = 32.dp))
            }
        } } }
        val image = images.newFile("gesture-area.png")
        compose.onNodeWithTag("familyCanvas").captureRoboImage(image.absolutePath,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val pixels = requireNotNull(BitmapFactory.decodeFile(image.absolutePath))
        for (y in pixels.height - 30 until pixels.height) {
            assertEquals("Gesture area should match the bar at y=$y", expected, pixels.getPixel(pixels.width / 4, y))
        }
    }
}
