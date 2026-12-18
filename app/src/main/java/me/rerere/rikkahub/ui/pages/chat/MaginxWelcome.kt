package me.rerere.rikkahub.ui.pages.chat

import androidx.compose.runtime.collectAsState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Menu03
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.DisplaySetting
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import me.rerere.rikkahub.ui.theme.LocalDarkMode

@OptIn(ExperimentalTextApi::class)
private val brandFont = FontFamily(
    Font(
        R.font.google_sans_flex,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(720),
            FontVariation.opticalSizing(22.sp),
        ),
    )
)

@Composable
internal fun MaginxHeader(
    settings: Settings,
    bigScreen: Boolean,
    onMenu: () -> Unit,
    onSettings: () -> Unit,
    onSelectPersonality: (String, Int) -> Unit,
) {
    CenterAlignedTopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        navigationIcon = {
            if (!bigScreen) {
                IconButton(onClick = onMenu) {
                    Icon(HugeIcons.Menu03, contentDescription = stringResource(R.string.menu))
                }
            }
        },
        title = { MaginWordmark() },
        actions = {
            MaginPersonalitySelector(
                selectedKey = settings.maginPersonality,
                psychoroastIntensity = settings.psychoroastIntensity,
                onSelect = onSelectPersonality,
            )
            val account = me.rerere.rikkahub.maginid.AccountAppearanceStore.current.collectAsState().value
            UIAvatar(name = account?.name ?: stringResource(R.string.mx_account),
                value = account?.avatar ?: Avatar.Dummy, fallbackImage = R.drawable.maginx_horizon,
                modifier = Modifier.padding(end = 12.dp).size(34.dp), onClick = onSettings)
        },
    )
}

/** One pass of light, masked by the ribbon alpha. No infinite animation on standby. */
@Composable
internal fun MaginWordmark(modifier: Modifier = Modifier, large: Boolean = false) {
    val glint = remember { Animatable(0f) }
    LaunchedEffect(Unit) { glint.animateTo(1f, tween(920)) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(painterResource(R.drawable.maginx_mark), null, Modifier.size(if (large) 34.dp else 30.dp)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val progress = glint.value
                if (progress > 0f && progress < 1f) {
                    val x = size.width * (progress * 2.2f - 0.7f)
                    drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.78f), Color.Transparent),
                        start = Offset(x, 0f), end = Offset(x + size.width * 0.55f, size.height * 0.18f)),
                        blendMode = BlendMode.SrcAtop)
                }
            })
        val accent = MaterialTheme.colorScheme.primary
        Text(buildAnnotatedString {
            append("Magin ")
            withStyle(SpanStyle(color = accent, fontStyle = FontStyle.Italic)) { append("X") }
        }, fontFamily = brandFont, letterSpacing = (-0.85).sp, fontSize = if (large) 25.sp else 20.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private data class Starter(val icon: Int, val name: Int, val prompt: Int)

private val starters = listOf(
    Starter(R.drawable.maginx_write, R.string.maginx_write, R.string.maginx_prompt_write),
    Starter(R.drawable.maginx_ideas, R.string.maginx_ideas, R.string.maginx_prompt_ideas),
    Starter(R.drawable.maginx_code, R.string.maginx_code, R.string.maginx_prompt_code),
    Starter(R.drawable.maginx_summary, R.string.maginx_summary, R.string.maginx_prompt_summary),
    Starter(R.drawable.maginx_plan, R.string.maginx_plan, R.string.maginx_prompt_plan),
)

/** Only mounted for an empty chat. Scroll rather than clipping the actions with the IME open. */
@Composable
internal fun MaginxWelcome(
    onPrompt: (String) -> Unit,
    onSetup: (() -> Unit)?,
    recentConversations: List<Conversation> = emptyList(),
    onRecentConversation: (Conversation) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val dark = LocalDarkMode.current
    BoxWithConstraints(
        modifier = modifier.fillMaxSize().background(
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.42f to colors.primary.copy(alpha = if (dark) 0.08f else 0.045f),
                1f to Color.Transparent,
            )
        ),
    ) {
        val compact = maxHeight < 470.dp || maxWidth < 350.dp
        val wide = maxWidth > 650.dp
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CompanionArt(if (compact) 68.dp else if (wide) 116.dp else 94.dp)
            Greeting(compact, wide)
            FlowRow(
                modifier = Modifier.widthIn(max = 730.dp).padding(
                    top = if (compact) 16.dp else 28.dp,
                    start = 12.dp,
                    end = 12.dp,
                ),
                maxItemsInEachRow = if (wide) 5 else 3,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                starters.forEach { starter ->
                    val prompt = stringResource(starter.prompt)
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPrompt(prompt)
                        },
                        shape = CircleShape,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (compact) 10.dp else 13.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Image(painterResource(starter.icon), null, Modifier.size(if (compact) 20.dp else 23.dp))
                            Text(stringResource(starter.name), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            if (recentConversations.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 730.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = if (compact) 18.dp else 26.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.maginx_recent_chats),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurfaceVariant,
                    )
                    FlowRow(
                        maxItemsInEachRow = if (wide) 3 else 2,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        recentConversations.forEach { conversation ->
                            Surface(
                                onClick = { onRecentConversation(conversation) },
                                shape = RoundedCornerShape(16.dp),
                                color = colors.surface.copy(alpha = if (dark) 0.78f else 0.88f),
                                border = BorderStroke(1.dp, colors.outlineVariant),
                            ) {
                                Text(
                                    text = conversation.title.ifBlank {
                                        stringResource(R.string.favorite_page_untitled_conversation)
                                    },
                                    modifier = Modifier
                                        .widthIn(max = if (wide) 220.dp else 260.dp)
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            if (onSetup != null) {
                Button(onClick = onSetup, modifier = Modifier.padding(top = 16.dp)) {
                    Text(stringResource(R.string.maginx_setup))
                }
            }
        }
    }
}

@OptIn(ExperimentalTextApi::class)
@Composable
private fun Greeting(compact: Boolean, wide: Boolean) {
    val accent = if (LocalDarkMode.current) {
        listOf(Color(0xFF6DAAFF), Color(0xFFAB97FF))
    } else {
        listOf(Color(0xFF2C65FF), Color(0xFF7051F4))
    }
    val title = stringResource(R.string.maginx_welcome)
    val today = stringResource(R.string.maginx_today)
    val size = if (compact) 24 else if (wide) 36 else 29
    Text(
        text = buildAnnotatedString {
            append(if (wide) title.replace('\n', ' ') else title)
            append(' ')
            withStyle(SpanStyle(brush = Brush.horizontalGradient(accent))) { append(today) }
        },
        textAlign = TextAlign.Center,
        fontFamily = brandFont,
        fontSize = size.sp,
        lineHeight = (size + 5).sp,
        letterSpacing = (-1.25).sp,
        modifier = Modifier.padding(horizontal = 20.dp),
    )
}

/** The expensive glass and particle effects are pre-rendered, not per-frame shaders. */
@Composable
internal fun CompanionArt(diameter: Dp, phase: VoicePhase = VoicePhase.Off) {
    // A finite welcome rise; only a live session sustains motion. These are phase
    // cues, not an amplitude meter. Compose animations follow the system duration scale.
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(260)) }
    val breath = if (phase == VoicePhase.Off || phase == VoicePhase.Error) null else {
        val period = when (phase) {
            VoicePhase.Speaking -> 620
            VoicePhase.Transcribing -> 920
            VoicePhase.Listening -> 1800
            else -> 1300
        }
        rememberInfiniteTransition(label = "Voice stage").animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(period), RepeatMode.Reverse),
            label = "Companion breath",
        )
    }
    val dark = LocalDarkMode.current
    Box(
        modifier = Modifier.fillMaxWidth().height(diameter * 1.55f),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(R.drawable.maginx_wave),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                alpha = if (breath == null) 1f else 0.68f + breath.value * 0.32f
            },
            contentScale = ContentScale.Crop,
            alpha = if (dark) 0.28f else 0.58f,
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = diameter.toPx() / 2
            drawCircle(
                Brush.radialGradient(listOf(Color(0x554F85FF), Color.Transparent), radius = radius * 1.65f),
                radius = radius * 1.65f,
            )
            fun sparkle(dx: Float, dy: Float, scale: Float, color: Color) {
                val x = center.x + dx * radius
                val y = center.y + dy * radius
                val d = radius * scale
                drawPath(Path().apply {
                    moveTo(x, y - d)
                    quadraticBezierTo(x, y, x + d, y)
                    quadraticBezierTo(x, y, x, y + d)
                    quadraticBezierTo(x, y, x - d, y)
                    quadraticBezierTo(x, y, x, y - d)
                    close()
                }, color)
            }
            sparkle(-1.43f, 0.29f, 0.16f, Color(0xFF797BFF))
            sparkle(1.37f, -0.69f, 0.22f, Color(0xFF427BFF))
            sparkle(1.68f, -0.9f, 0.09f, Color(0xFF94A4FF))
            drawCircle(Color(0xFF89AFFF), 2.dp.toPx(), center + Offset(-1.2f, -0.8f) * radius)
        }
        Image(
            painterResource(R.drawable.maginx_orb), contentDescription = null,
            modifier = Modifier.size(diameter).graphicsLayer {
                val pulse = breath?.value ?: 0f
                translationY = (1f - rise.value) * 8.dp.toPx() - pulse * 4.dp.toPx()
                scaleX = 0.94f + rise.value * 0.06f + pulse * 0.035f
                scaleY = scaleX
            },
        )
    }
}
