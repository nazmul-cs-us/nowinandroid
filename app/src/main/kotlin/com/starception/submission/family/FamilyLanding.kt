package com.starception.submission.family

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.designsystem.R as DesignSystemR

private const val ModeDurationMs = 420

@Composable
internal fun FamilyLanding(
    state: FamilyUiState,
    actions: FamilyActions,
    initialAccount: String,
    initialPassword: String,
) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val portrait = LocalConfiguration.current.orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE
    var creating by remember { mutableStateOf(false) }
    val progress by animateFloatAsState(
        targetValue = if (creating) 1f else 0f,
        animationSpec = tween(ModeDurationMs),
        label = "Family registration",
    )
    var account by remember { mutableStateOf(initialAccount) }
    var password by remember { mutableStateOf(initialPassword) }
    var confirmation by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var attempted by remember { mutableStateOf(false) }
    val missing = when {
        account.isBlank() -> if (creating) "Choose a username." else "Enter your Family account."
        password.isBlank() -> "Enter your password."
        creating && confirmation.isEmpty() -> "Confirm your password."
        else -> null
    }
    val submit: () -> Unit = {
        if (!state.busy) {
            attempted = missing != null
            if (missing == null) {
                focus.clearFocus()
                visible = false
                if (creating) actions.signUp(account, password, confirmation)
                else { actions.signIn(account, password); password = "" }
            }
        }
    }
    val form: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().testTag("familyAccountForm"),
            horizontalAlignment = Alignment.CenterHorizontally) {
            AccountField(account, { account = it }, if (creating) "Choose a username" else "Family account",
                Icons.Outlined.PersonOutline, KeyboardType.Email, ImeAction.Next,
                contentType = if (creating) ContentType.NewUsername else ContentType.Username)
            RegistrationDetails(creating) {
                FieldHint("Use 3–32 letters, numbers, dots, underscores or hyphens. Your account ends in @${FamilyEndpoint().domain}.")
            }
            Spacer(Modifier.height(8.dp))
            val passwordType = if (creating) ContentType.NewPassword else ContentType.Password
            AccountField(password, { password = it }, "Password", Icons.Outlined.Lock,
                KeyboardType.Password, if (creating) ImeAction.Next else ImeAction.Done, passwordType,
                hidden = !visible, submit = submit, trailing = {
                    IconButton(onClick = { visible = !visible }) {
                        Icon(if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            if (visible) "Hide password" else "Show password", Modifier.size(21.dp))
                    }
                })
            RegistrationDetails(creating) {
                FieldHint("Use 8–128 characters.")
                Spacer(Modifier.height(8.dp))
                AccountField(confirmation, { confirmation = it }, "Confirm password", Icons.Outlined.Lock,
                    KeyboardType.Password, ImeAction.Done, ContentType.NewPassword, hidden = !visible, enabled = creating, submit = submit)
            }
            (if (attempted) missing else state.error)?.let { message ->
                Row(Modifier.fillMaxWidth().padding(top = 10.dp).background(colors.errorContainer, RoundedCornerShape(14.dp)),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(message, Modifier.weight(1f).padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        color = colors.onErrorContainer, style = MaterialTheme.typography.bodySmall)
                    IconButton(onClick = { attempted = false; actions.dismissError() }) {
                        Icon(Icons.Outlined.Close, "Dismiss message", tint = colors.onErrorContainer)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Button(onClick = submit, enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                shape = RoundedCornerShape(lerp(18.dp, 27.dp, progress))) {
                if (state.busy) CircularProgressIndicator(Modifier.size(20.dp).semantics { contentDescription =
                    if (creating) "Creating account" else "Signing in" }, color = colors.primary, strokeWidth = 2.dp)
                else {
                    AccountCaption(creating) { signup ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (signup) "Create account" else "Sign in", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(10.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(19.dp))
                        }
                    }
                }
            }
            TextButton(onClick = {
                focus.clearFocus()
                creating = !creating
                account = ""
                password = ""
                confirmation = ""
                visible = false
                attempted = false
                actions.dismissError()
            }, enabled = !state.busy, modifier = Modifier.padding(vertical = 4.dp)) {
                AccountCaption(creating) { signup ->
                    Text(buildAnnotatedString {
                        append(if (signup) "Already have an account? " else "New to Family? ")
                        withStyle(SpanStyle(color = colors.primary, fontWeight = FontWeight.SemiBold)) {
                            append(if (signup) "Sign in" else "Create an account")
                        }
                    }, color = colors.onSurfaceVariant, textAlign = TextAlign.Center, fontSize = 14.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.VerifiedUser, null, Modifier.size(15.dp), tint = colors.onSurfaceVariant)
                Text("Only people you invite and accept", Modifier.padding(start = 6.dp),
                    fontSize = 12.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant)
            }
        }
    }

    val wash = Brush.verticalGradient(listOf(colors.primaryContainer.copy(alpha = .52f), Color.Transparent))
    Column(Modifier.fillMaxSize().background(colors.surface).background(wash).statusBarsPadding().imePadding()) {
        Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            IconButton(onClick = { focus.clearFocus(); actions.exit() }, modifier = Modifier.align(Alignment.CenterStart)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to app", tint = colors.onSurface)
            }
            Text("Family", Modifier.padding(horizontal = 52.dp), fontWeight = FontWeight.SemiBold,
                fontSize = 19.sp, color = colors.onSurface)
        }
        // The floating app navigation sits above the bottom system inset on phones.
        val clearance = if (portrait && !keyboard) Modifier.navigationBarsPadding().padding(bottom = 72.dp) else Modifier
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().then(clearance).testTag("familyContentViewport")) {
            val wide = maxWidth >= 720.dp
            val compact = maxHeight < 610.dp
            val fullHeight = if (wide) minOf(270.dp, maxWidth * .30f)
                else minOf((maxHeight * .29f).coerceIn(100.dp, 224.dp), maxWidth * .56f)
            val signupHeight = if (wide) fullHeight * .9f else minOf(112.dp, fullHeight)
            val illustrationHeight = lerp(fullHeight, signupHeight, progress)
            val scroll = rememberScrollState()
            LaunchedEffect(creating) {
                if (scroll.value > 0) scroll.animateScrollTo(0, tween(ModeDurationMs))
            }
            Column(Modifier.fillMaxWidth().verticalScroll(scroll).heightIn(min = maxHeight)
                .padding(horizontal = if (wide) 36.dp else 24.dp, vertical = if (compact) 8.dp else 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                if (wide) {
                    Row(Modifier.widthIn(max = 1120.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(36.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        FamilyWelcome(creating, Modifier.weight(1f), illustrationHeight)
                        Surface(Modifier.weight(1f).widthIn(max = 520.dp), shape = RoundedCornerShape(32.dp),
                            color = colors.surface, shadowElevation = 4.dp) {
                            Box(Modifier.padding(28.dp)) { form() }
                        }
                    }
                } else {
                    if (!keyboard) {
                        FamilyWelcome(creating, Modifier.widthIn(max = 440.dp).fillMaxWidth(), illustrationHeight)
                        Spacer(Modifier.height(if (compact) 14.dp else lerp(24.dp, 14.dp, progress)))
                    }
                    Box(Modifier.widthIn(max = 440.dp).fillMaxWidth()) { form() }
                }
            }
        }
    }
}

// Keep the editable controls mounted. Only the non-interactive text has two
// versions during the transition, and only the current one is announced.
@Composable
private fun AccountCaption(creating: Boolean, content: @Composable (Boolean) -> Unit) {
    AnimatedContent(
        targetState = creating,
        contentAlignment = Alignment.Center,
        transitionSpec = {
            val direction = if (targetState) 1 else -1
            val enter = fadeIn(tween(180, 95, LinearOutSlowInEasing)) + slideInVertically(tween(250, 95)) { direction * it / 6 }
            val exit = fadeOut(tween(115, easing = LinearEasing)) + slideOutVertically(tween(140)) { -direction * it / 6 }
            (enter togetherWith exit) using SizeTransform(clip = false) { _, _ -> tween(ModeDurationMs) }
        },
        label = "Family account caption",
    ) { signup ->
        Column(
            modifier = if (signup == creating) Modifier else Modifier.clearAndSetSemantics {},
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { content(signup) }
    }
}

@Composable
private fun RegistrationDetails(creating: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = creating,
        modifier = if (creating) Modifier else Modifier.clearAndSetSemantics {},
        enter = expandVertically(tween(ModeDurationMs), expandFrom = Alignment.CenterVertically, clip = false) +
            fadeIn(tween(175, 190)),
        exit = shrinkVertically(tween(ModeDurationMs), shrinkTowards = Alignment.CenterVertically, clip = false) +
            fadeOut(tween(115)),
    ) {
        Column { content() }
    }
}

@Composable
private fun FieldHint(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(start = 12.dp, top = 5.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun AccountField(
    value: String, onChange: (String) -> Unit, label: String, icon: ImageVector,
    type: KeyboardType, ime: ImeAction, contentType: ContentType,
    hidden: Boolean = false, enabled: Boolean = true, submit: () -> Unit = {}, trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth().semantics {
        contentDescription = label
        this.contentType = contentType
    }, enabled = enabled, label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(17.dp),
        leadingIcon = { Icon(icon, null, Modifier.size(21.dp)) }, trailingIcon = trailing,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = type, imeAction = ime),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surface, unfocusedContainerColor = colors.surface,
            unfocusedBorderColor = colors.outlineVariant, focusedBorderColor = colors.primary,
        ))
}

@Composable
private fun FamilyWelcome(creating: Boolean, modifier: Modifier, illustrationHeight: Dp) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.testTag("familyWelcome"), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth().testTag("familyArtwork"), contentAlignment = Alignment.Center) {
            // Reserve separate slots for the badges, house and gaps, plus a small rounding margin.
            val unit = minOf(illustrationHeight / 184f, maxWidth / 320f)
            Row(
                modifier = Modifier.height(illustrationHeight),
                horizontalArrangement = Arrangement.spacedBy(unit * 14f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WelcomeBadge(Icons.Outlined.Call, "familyLandingVoiceIcon", colors.secondaryContainer, colors.onSecondaryContainer,
                    Modifier.offset(y = unit * -12f), unit)
                Image(painterResource(DesignSystemR.drawable.topic_family_marriage), null,
                    Modifier.size(unit * 176f).testTag("familyLandingHouse"))
                WelcomeBadge(Icons.Outlined.Videocam, "familyLandingVideoIcon", colors.tertiaryContainer, colors.onTertiaryContainer,
                    Modifier.offset(y = unit * -36f), unit)
            }
        }
        Spacer(Modifier.height(12.dp))
        AccountCaption(creating) { signup ->
            Text(if (signup) "Join Family" else "Keep family close", color = colors.onSurface,
                fontWeight = FontWeight.Bold, fontSize = 29.sp, lineHeight = 35.sp, textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(6.dp))
            Text(if (signup) "Create an account to message and call your mahram family."
                else "Send messages and make voice or video calls with your mahram family.",
                Modifier.widthIn(max = 305.dp), textAlign = TextAlign.Center, fontSize = 15.sp, lineHeight = 21.sp,
                color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun WelcomeBadge(icon: ImageVector, tag: String, background: Color, ink: Color, modifier: Modifier, unit: Dp) {
    Box(modifier.size(unit * 56f).testTag(tag).background(background, CircleShape)
        .border(unit * 4f, MaterialTheme.colorScheme.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(unit * 25f), tint = ink)
    }
}
