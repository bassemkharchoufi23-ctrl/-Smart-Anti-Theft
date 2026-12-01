@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
    ExperimentalLayoutApi::class
)

package tn.securebox.feature.settings

import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.SubcomposeAsyncImage
import kotlinx.coroutines.launch
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import tn.securebox.core.local.CustomApp
import tn.securebox.feature.applock.AppLockService

// =====================================================================
//  CHARTE GRAPHIQUE — Smart Anti-Theft
// =====================================================================

private val NightBlue = Color(0xFF0B1020)       // Fond principal
private val DeepBlue = Color(0xFF142B52)        // Surfaces et arrière-plan
private val ElectricBlue = Color(0xFF168BFF)    // Protection / éléments principaux
private val NeonCyan = Color(0xFF00D9FF)        // Effets lumineux / technologie
private val SecurityGreen = Color(0xFF20C997)   // État sécurisé
private val AlertRed = Color(0xFFFF5A5F)        // Intrusion détectée
private val SoftWhite = Color(0xFFF4F7FF)
private val MutedBlue = Color(0xFF9EAFCC)
private val ElevatedBlue = Color(0xFF1B3764)
private val BackgroundBottom = Color(0xFF071B4F) // Bleu royal sombre (dégradé de fond)
private val RoyalBlue = Color(0xFF0A3FD0)        // Bleu du téléphone sur l'icône
private val Silver = Color(0xFFD5E0F2)           // Métal du bouclier / cadenas

/** Contour néon cyan ↔ bleu électrique, comme le halo de l'icône. */
private val NeonBorder = Brush.linearGradient(listOf(NeonCyan, ElectricBlue, NeonCyan))

/** Dégradés réutilisés partout : tout est en dégradé, rien n'est plat. */
private val PrimaryBrush = Brush.horizontalGradient(listOf(RoyalBlue, ElectricBlue, NeonCyan))
private val CardBrush = Brush.linearGradient(listOf(Color(0xFF1B4BB0), DeepBlue, Color(0xFF0D1F4A)))
private val SuccessBrush = Brush.horizontalGradient(listOf(Color(0xFF0B3B36), Color(0xFF14806D), SecurityGreen.copy(alpha = 0.55f)))
private val DangerBrush = Brush.horizontalGradient(listOf(Color(0xFF4A1620), Color(0xFF8E2B3A), AlertRed.copy(alpha = 0.6f)))
private val DangerButtonBrush = Brush.horizontalGradient(listOf(Color(0xFF9B1F2E), AlertRed, Color(0xFFFF8A8F)))

private val DarkColors = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = DeepBlue,
    onPrimaryContainer = SoftWhite,
    secondary = NeonCyan,
    onSecondary = NightBlue,
    secondaryContainer = Color(0xFF123D5B),
    onSecondaryContainer = Color(0xFFB8F5FF),
    tertiary = SecurityGreen,
    onTertiary = NightBlue,
    tertiaryContainer = Color(0xFF104B43),
    onTertiaryContainer = Color(0xFFB9F5E3),
    background = NightBlue,
    onBackground = SoftWhite,
    surface = DeepBlue,
    onSurface = SoftWhite,
    surfaceVariant = ElevatedBlue,
    onSurfaceVariant = MutedBlue,
    outline = Color(0xFF45618B),
    outlineVariant = Color(0xFF2B4268),
    error = AlertRed,
    onError = Color.White,
    errorContainer = Color(0xFF55252F),
    onErrorContainer = Color(0xFFFFDADD)
)

@Composable
private fun SecureBoxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        typography = Typography(),
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(22.dp),
            extraLarge = RoundedCornerShape(28.dp)
        ),
        content = content
    )
}

/** Fond commun : dégradé bleu nuit → bleu profond très subtil. */
@Composable
private fun AppBackground(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NightBlue, BackgroundBottom, NightBlue)))
            // Lueur électrique en haut de l'écran
            .background(
                Brush.radialGradient(
                    colors = listOf(ElectricBlue.copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(540f, 0f),
                    radius = 1200f
                )
            )
    ) { content() }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.secondary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedLabelColor = MaterialTheme.colorScheme.secondary,
    cursorColor = MaterialTheme.colorScheme.secondary,
    errorBorderColor = MaterialTheme.colorScheme.error
)

// =====================================================================
//  POINT D'ENTRÉE
// =====================================================================

@Composable
@Suppress("UNUSED_PARAMETER")
fun SettingsScreen(vm: SettingsViewModel, activity: FragmentActivity) = SettingsRoute(vm)

@Composable
fun SettingsRoute(vm: SettingsViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val activity = LocalContext.current as FragmentActivity

    val owner: LifecycleOwner = activity
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_STOP -> vm.onAppBackground()
                Lifecycle.Event.ON_START -> vm.onAppForeground()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    SecureBoxTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            AppBackground {
                when {
                    state.loading -> LoadingScreen(state.status)
                    state.initError != null -> ErrorScreen(state.initError!!, vm::retry)
                    state.enrolledMethod == null -> OnboardingScreen(state, vm, activity)
                    state.locked -> LockScreen(state, vm, activity)
                    else -> MainScreen(state, vm)
                }
            }
        }
    }
}

// =====================================================================
//  COMPOSANTS COMMUNS
// =====================================================================

/** Icône ronde avec halo lumineux (effet « néon » de la charte). */
@Composable
private fun HeroIcon(
    icon: ImageVector,
    tint: Color,
    bg: Color,
    size: Dp = 72.dp,
    glow: Color = NeonCyan
) {
    Box(contentAlignment = Alignment.Center) {
        if (glow != Color.Transparent) {
            Box(
                Modifier
                    .size(size * 1.7f)
                    .background(
                        Brush.radialGradient(listOf(glow.copy(alpha = 0.55f), Color.Transparent)),
                        CircleShape
                    )
            )
        }
        Box(
            Modifier.size(size).clip(CircleShape)
                .background(Brush.linearGradient(listOf(bg, glow.copy(alpha = 0.6f))))
                .border(2.dp, Brush.linearGradient(listOf(Silver, ElectricBlue, Silver)), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size / 2))
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth().shadow(
            10.dp, RoundedCornerShape(22.dp),
            ambientColor = NeonCyan.copy(alpha = 0.5f), spotColor = NeonCyan
        ),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, NeonBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Column(
            Modifier.fillMaxWidth().background(CardBrush).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            content()
        }
    }
}

private fun isWarning(text: String) =
    text.startsWith("⚠") || text.startsWith("❌") || text.startsWith("Erreur")

@Composable
private fun StatusBanner(text: String, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    val warn = isWarning(text)
    val bg = if (warn) DangerBrush else SuccessBrush
    val fg = if (warn) MaterialTheme.colorScheme.onErrorContainer
    else MaterialTheme.colorScheme.onTertiaryContainer
    val accent = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
    Row(
        modifier.fillMaxWidth()
            .shadow(
                8.dp, RoundedCornerShape(14.dp),
                ambientColor = if (warn) AlertRed else SecurityGreen,
                spotColor = if (warn) AlertRed else SecurityGreen
            )
            .clip(RoundedCornerShape(14.dp)).background(bg)
            .padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Liseré coloré à gauche : lecture instantanée de l'état (vert / rouge).
        Box(Modifier.width(4.dp).height(44.dp).background(accent))
        Icon(if (warn) Icons.Filled.Warning else Icons.Filled.Info, null, tint = accent, modifier = Modifier.size(18.dp))
        Text(
            text, color = fg, style = MaterialTheme.typography.bodySmall,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(vertical = 8.dp)
        )
    }
}

@Composable
private fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val shape = RoundedCornerShape(16.dp)
    val brush = if (enabled) Brush.horizontalGradient(listOf(RoyalBlue, ElectricBlue, NeonCyan))
    else SolidColor(MaterialTheme.colorScheme.surfaceVariant)
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(54.dp)
            .then(
                if (enabled) Modifier.shadow(12.dp, shape, ambientColor = NeonCyan, spotColor = NeonCyan)
                else Modifier
            )
            .clip(shape).background(brush),
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp)
    ) {
        Text(text, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp)
    }
}

@Composable
private fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(50.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, NeonBorder),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.secondary)
    ) {
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
    }
}

/** Bouton d'action dangereuse (rouge alerte). */
@Composable
private fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(50.dp)
            .shadow(12.dp, RoundedCornerShape(16.dp), ambientColor = AlertRed, spotColor = AlertRed)
            .clip(RoundedCornerShape(16.dp)).background(DangerButtonBrush),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = Color.White
        ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp)
    ) { Text(text, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun LetterIcon(name: String, size: Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(RoyalBlue, ElectricBlue))),
        contentAlignment = Alignment.Center
    ) {
        Text(
            name.take(1).uppercase(),
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
    }
}

/** Puce en dégradé néon (sélectionnée) ou en dégradé sombre avec contour (non sélectionnée). */
@Composable
private fun GlowChip(selected: Boolean, onClick: () -> Unit, text: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .height(36.dp)
            .then(
                if (selected) Modifier.shadow(8.dp, shape, ambientColor = NeonCyan, spotColor = NeonCyan)
                else Modifier
            )
            .clip(shape)
            .background(if (selected) PrimaryBrush else CardBrush)
            .border(
                1.dp,
                if (selected) NeonBorder else SolidColor(MaterialTheme.colorScheme.outlineVariant),
                shape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, maxLines = 1,
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 14.dp)
        )
    }
}

/** Points indicateurs de page. */
@Composable
private fun PagerDots(current: Int, count: Int, modifier: Modifier = Modifier) {
    if (count <= 1) return
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { i ->
            val on = i == current
            Box(
                Modifier
                    .padding(3.dp)
                    .size(width = if (on) 18.dp else 7.dp, height = 7.dp)
                    .clip(CircleShape)
                    .background(
                        if (on) NeonBorder else SolidColor(MaterialTheme.colorScheme.outlineVariant)
                    )
            )
        }
    }
}

// =====================================================================
//  ÉCRANS D'ÉTAT
// =====================================================================

@Composable
private fun LoadingScreen(status: String) {
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HeroIcon(
            Icons.Filled.Lock, MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.primaryContainer, glow = NeonCyan
        )
        Spacer(Modifier.height(36.dp))
        CircularProgressIndicator(strokeWidth = 3.dp, color = MaterialTheme.colorScheme.secondary)
        Spacer(Modifier.height(16.dp))
        Text(status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ErrorScreen(error: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HeroIcon(
            Icons.Filled.Warning, MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.errorContainer, glow = AlertRed
        )
        Spacer(Modifier.height(32.dp))
        Text("Connexion impossible", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            error, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        PrimaryButton("Réessayer", onRetry)
    }
}

// =====================================================================
//  ÉCRAN DE VERROUILLAGE
// =====================================================================

@Composable
private fun LockScreen(
    state: UiState, vm: SettingsViewModel, activity: FragmentActivity,
    title: String = "Coffre verrouillé",
    subtitle: String = "Authentifiez-vous pour continuer"
) {
    val method = state.enrolledMethod!!
    val blocked = state.lockRemainingSec > 0

    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Cyan = verrouillé normalement, rouge = intrusion / blocage.
        HeroIcon(
            Icons.Filled.Lock,
            if (blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
            if (blocked) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
            size = 80.dp,
            glow = if (blocked) AlertRed else NeonCyan
        )
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            subtitle, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (blocked) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(DangerBrush).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Trop de tentatives. Réessayez dans ${state.lockRemainingSec} s.",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    fontWeight = FontWeight.SemiBold
                )
                LinearProgressIndicator(
                    progress = { (state.lockRemainingSec / (LOCK_MS / 1000f)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.error,
                    trackColor = MaterialTheme.colorScheme.errorContainer
                )
            }
        } else if (state.attemptsLeft < MAX_FAILS) {
            Text(
                "Tentatives restantes : ${state.attemptsLeft}",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelLarge
            )
        }

        if (method != AuthMethod.BIOMETRIC) {
            MethodInput(method, state, vm, withConfirm = false, enabled = !blocked)
        }

        PrimaryButton(
            text = if (method == AuthMethod.BIOMETRIC) "Utiliser la biométrie" else "Déverrouiller",
            onClick = { vm.unlock(activity) },
            enabled = !blocked
        )
    }
}

// =====================================================================
//  ÉCRAN PRINCIPAL (3 onglets : Paramètres / Coffre / Raccourcis)
// =====================================================================

private data class NavEntry(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit
)

@Composable
private fun MainScreen(state: UiState, vm: SettingsViewModel) {
    var onShortcuts by rememberSaveable { mutableStateOf(false) }

    val entries = listOf(
        NavEntry("Paramètres", Icons.Filled.Settings, !onShortcuts && state.tab == Tab.SETTINGS) {
            onShortcuts = false; vm.selectTab(Tab.SETTINGS)
        },
        NavEntry("Coffre", Icons.Filled.Lock, !onShortcuts && state.tab == Tab.VAULT) {
            onShortcuts = false; vm.selectTab(Tab.VAULT)
        },
        NavEntry("Raccourcis", Icons.Filled.Star, onShortcuts) { onShortcuts = true }
    )

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            NavigationBar(
                modifier = Modifier.background(Brush.verticalGradient(listOf(DeepBlue, NightBlue))),
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 0.dp
            ) {
                entries.forEach { e ->
                    NavigationBarItem(
                        selected = e.selected,
                        onClick = e.onClick,
                        icon = { Icon(e.icon, contentDescription = e.label) },
                        label = { Text(e.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.secondary,
                            selectedTextColor = MaterialTheme.colorScheme.secondary,
                            indicatorColor = RoyalBlue.copy(alpha = 0.55f),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                onShortcuts -> ShortcutsPage(state, vm)
                state.tab == Tab.SETTINGS -> SettingsTab(state, vm)
                else -> VaultTab(state, vm, onOpenShortcuts = { onShortcuts = true })
            }
        }
    }
}

// =====================================================================
//  ONGLET PARAMÈTRES (sous-sections : Emails / Options / Suivi / Journal)
// =====================================================================

@Composable
private fun SettingsTab(state: UiState, vm: SettingsViewModel) {
    val labels = listOf("Emails", "Options", "Suivi", "Journal")
    val pager = rememberPagerState(pageCount = { labels.size })
    val scope = rememberCoroutineScope()
    val warn = isWarning(state.status)

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // En-tête : dégradé bleu profond + pastille d'état vert/rouge
        Box(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.horizontalGradient(listOf(RoyalBlue, DeepBlue)))
                .border(1.dp, NeonBorder, RoundedCornerShape(20.dp))
        ) {
            Row(
                Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                HeroIcon(
                    Icons.Filled.Lock,
                    MaterialTheme.colorScheme.onPrimary,
                    MaterialTheme.colorScheme.primary,
                    size = 44.dp,
                    glow = NeonCyan
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        "Protection : ${state.enrolledMethod?.title() ?: "-"}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            Modifier.size(8.dp).clip(CircleShape)
                                .background(if (warn) AlertRed else SecurityGreen)
                        )
                        Text(
                            if (state.status.isBlank()) (if (warn) "Attention" else "Appareil sécurisé")
                            else state.status,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (warn) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            labels.forEachIndexed { i, l ->
                GlowChip(
                    selected = pager.currentPage == i,
                    onClick = { scope.launch { pager.animateScrollToPage(i) } },
                    text = l,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        HorizontalPager(
            state = pager,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            pageSpacing = 16.dp
        ) { section ->
            // Chaque page défile verticalement : rien n'est coupé sur petit écran.
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (section) {
                    0 -> {
                        SectionCard("Emails d'alerte", "Prévenus en cas d'intrusion") {
                            EmailSection(state, vm)
                        }
                        PrimaryButton("Enregistrer (chiffré)", vm::saveSettings)
                    }

                    1 -> {
                        SectionCard("Alertes") {
                            OptionRows(state, vm)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text("Verrouillage automatique", fontWeight = FontWeight.Medium)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AUTO_LOCK_OPTIONS.forEach { sec ->
                                    val label = when {
                                        sec < 0 -> "Jamais"
                                        sec == 0 -> "Direct"
                                        sec < 60 -> "${sec}s"
                                        else -> "${sec / 60} min"
                                    }
                                    GlowChip(
                                        selected = state.autoLockSec == sec,
                                        onClick = { vm.onAutoLock(sec) },
                                        text = label,
                                        modifier = Modifier.padding(horizontal = 0.dp)
                                    )
                                }
                            }
                        }
                        PrimaryButton("Enregistrer (chiffré)", vm::saveSettings)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SecondaryButton("Verrouiller", vm::relock, Modifier.weight(1f))
                            SecondaryButton("Changer le verrou", vm::changeLock, Modifier.weight(1f))
                        }
                    }

                    2 -> SectionCard("Suivi en direct", "Localisez votre téléphone") {
                        TrackingSection(state, vm)
                    }

                    else -> SectionCard("Journal des incidents") {
                        IncidentLog(state)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun IncidentLog(state: UiState) {
    if (state.incidents.isEmpty()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.tertiary)
            Text("Aucun incident. Tout est calme.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val fmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    state.incidents.take(6).forEachIndexed { i, inc ->
        val (time, ok, msg) = inc
        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val tone = if (ok == true) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
            Box(
                Modifier.size(36.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(tone.copy(alpha = 0.15f), tone.copy(alpha = 0.5f)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (ok == true) Icons.Filled.Check else Icons.Filled.Warning,
                    contentDescription = if (ok == true) "Succès" else "Échec",
                    tint = tone,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column {
                Text(
                    if (ok == true) "Alerte envoyée" else "Échec : ${msg ?: "inconnu"}",
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    fmt.format(Date(time)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// =====================================================================
//  ICÔNE D'UNE APPLICATION
// =====================================================================

@Composable
private fun AppIcon(app: CustomApp, size: Dp = 32.dp) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(12.dp)

    val faviconUrl = remember(app.iconUrl, app.url) {
        app.iconUrl?.takeIf { it.isNotBlank() }
            ?: app.url.takeIf { it.isNotBlank() }?.let { url ->
                runCatching { android.net.Uri.parse(url).host }.getOrNull()
                    ?.let { host -> "https://www.google.com/s2/favicons?domain=$host&sz=256" }
            }
    }

    when {
        app.packageName != null -> {
            val bitmap = remember(app.packageName) {
                runCatching {
                    ctx.packageManager.getApplicationIcon(app.packageName).toBitmap(width = 160, height = 160)
                }.getOrNull()
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = app.name,
                    modifier = Modifier.size(size).clip(shape)
                )
            } else LetterIcon(app.name, size)
        }
        !faviconUrl.isNullOrBlank() -> {
            SubcomposeAsyncImage(
                model = faviconUrl,
                contentDescription = app.name,
                modifier = Modifier.size(size).clip(shape),
                loading = { LetterIcon(app.name, size) },
                error = { LetterIcon(app.name, size) }
            )
        }
        else -> LetterIcon(app.name, size)
    }
}

/** Barre de recherche compacte (44 dp). */
@Composable
private fun SearchBar(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp))
            .background(CardBrush)
            .border(1.dp, NeonBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.secondary),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Filled.Close, "Effacer", tint = muted,
                modifier = Modifier.size(24.dp).clip(CircleShape).clickable { onChange("") }.padding(2.dp)
            )
        }
    }
}

// =====================================================================
//  PAGE RACCOURCIS (groupée par lettre A-Z + rail alphabétique)
// =====================================================================

private const val SHORTCUT_COLUMNS = 4

private val INDEX_LETTERS: List<Char> = listOf('★') + ('A'..'Z') + '#'

private fun indexLetter(name: String): Char {
    val c = Normalizer.normalize(name.trim(), Normalizer.Form.NFD)
        .firstOrNull { it.isLetterOrDigit() }
        ?.uppercaseChar()
        ?: return '#'
    return if (c in 'A'..'Z') c else '#'
}

private const val USAGE_PREFS = "securebox_usage"
private const val FAVORITE_MAX = 8
private const val FAVORITE_MIN_LAUNCHES = 2

private fun usageKey(app: CustomApp): String = app.packageName ?: app.url

private fun loadUsage(ctx: android.content.Context): Map<String, Int> =
    ctx.getSharedPreferences(USAGE_PREFS, android.content.Context.MODE_PRIVATE).all
        .mapNotNull { (k, v) -> (v as? Int)?.let { k to it } }
        .toMap()

private fun bumpUsage(ctx: android.content.Context, app: CustomApp) {
    val prefs = ctx.getSharedPreferences(USAGE_PREFS, android.content.Context.MODE_PRIVATE)
    val key = usageKey(app)
    prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
}

private sealed class ShortcutRow(val letter: Char) {
    class Header(letter: Char) : ShortcutRow(letter)
    class Cells(letter: Char, val apps: List<CustomApp>) : ShortcutRow(letter)
}

@Composable
private fun ShortcutCell(
    app: CustomApp,
    onOpen: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onOpen, onLongClick = onLongClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppIcon(app, size = 48.dp)
        Spacer(Modifier.height(4.dp))
        Text(
            app.name,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ShortcutsPage(state: UiState, vm: SettingsViewModel) {
    val apps = state.customApps
    var query by rememberSaveable { mutableStateOf("") }
    var toRemove by remember { mutableStateOf<CustomApp?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var usage by remember { mutableStateOf(loadUsage(ctx)) }
    val q = query.trim()

    val rows = remember(apps, q, usage) {
        val filtered = apps
            .filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) || it.url.contains(q, ignoreCase = true) }
            .sortedBy { it.name.lowercase() }
        val groups = filtered
            .groupBy { indexLetter(it.name) }
            .toSortedMap(compareBy<Char>({ it == '#' }, { it }))
        val favs = if (q.isEmpty()) {
            apps.filter { (usage[usageKey(it)] ?: 0) >= FAVORITE_MIN_LAUNCHES }
                .sortedByDescending { usage[usageKey(it)] ?: 0 }
                .take(FAVORITE_MAX)
        } else emptyList()
        buildList<ShortcutRow> {
            if (favs.isNotEmpty()) {
                add(ShortcutRow.Header('★'))
                favs.chunked(SHORTCUT_COLUMNS).forEach { add(ShortcutRow.Cells('★', it)) }
            }
            groups.forEach { (l, list) ->
                add(ShortcutRow.Header(l))
                list.chunked(SHORTCUT_COLUMNS).forEach { add(ShortcutRow.Cells(l, it)) }
            }
        }
    }
    val headerIndex = remember(rows) {
        buildMap<Char, Int> {
            rows.forEachIndexed { i, r -> if (r is ShortcutRow.Header) put(r.letter, i) }
        }
    }
    val currentLetter by remember(rows) {
        derivedStateOf { rows.getOrNull(listState.firstVisibleItemIndex)?.letter }
    }

    LaunchedEffect(q) { listState.scrollToItem(0) }

    Column(
        Modifier.fillMaxSize().systemBarsPadding()
            .padding(start = 16.dp, top = 16.dp, end = 6.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Vos raccourcis",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Appui long pour supprimer",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                "${apps.size} élément(s)",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelLarge
            )
        }

        SearchBar(query, { query = it }, "Rechercher dans vos raccourcis", Modifier.padding(end = 10.dp))

        if (apps.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().weight(1f).padding(end = 10.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HeroIcon(
                    Icons.Filled.Star, MaterialTheme.colorScheme.secondary,
                    MaterialTheme.colorScheme.primaryContainer, size = 56.dp
                )
                Spacer(Modifier.height(12.dp))
                Text("Votre coffre est vide", fontWeight = FontWeight.SemiBold)
                Text(
                    "Ajoutez un site ou une application depuis l'onglet Coffre.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                if (rows.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        Text("Aucun résultat.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        rows.forEach { r ->
                            when (r) {
                                is ShortcutRow.Header -> stickyHeader(key = "h_${r.letter}") {
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.background)
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            Modifier.size(28.dp).clip(CircleShape)
                                                .background(Brush.linearGradient(listOf(RoyalBlue, NeonCyan))),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                r.letter.toString(),
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        if (r.letter == '★') {
                                            Text(
                                                "Les plus utilisés",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                        HorizontalDivider(
                                            Modifier.weight(1f),
                                            color = MaterialTheme.colorScheme.outlineVariant
                                        )
                                    }
                                }

                                is ShortcutRow.Cells -> item {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        r.apps.forEach { app ->
                                            ShortcutCell(
                                                app = app,
                                                onOpen = {
                                                    bumpUsage(ctx, app)
                                                    usage = loadUsage(ctx)
                                                    vm.launchApp(app)
                                                },
                                                onLongClick = { toRemove = app },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        repeat(SHORTCUT_COLUMNS - r.apps.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                    }
                }

                val pick: (Float, Int) -> Unit = { y, h ->
                    if (h > 0) {
                        val i = ((y / h) * INDEX_LETTERS.size).toInt().coerceIn(0, INDEX_LETTERS.lastIndex)
                        headerIndex[INDEX_LETTERS[i]]?.let { idx ->
                            scope.launch { listState.scrollToItem(idx) }
                        }
                    }
                }
                Column(
                    Modifier
                        .width(28.dp)
                        .fillMaxHeight()
                        .pointerInput(headerIndex) {
                            detectTapGestures { pick(it.y, size.height) }
                        }
                        .pointerInput(headerIndex) {
                            detectVerticalDragGestures(
                                onDragStart = { pick(it.y, size.height) },
                                onVerticalDrag = { change, _ ->
                                    pick(change.position.y, size.height)
                                    change.consume()
                                }
                            )
                        },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    INDEX_LETTERS.forEach { l ->
                        val present = l in headerIndex
                        val current = l == currentLetter
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                l.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (current) FontWeight.ExtraBold else FontWeight.Medium,
                                color = when {
                                    current -> MaterialTheme.colorScheme.secondary
                                    present -> MaterialTheme.colorScheme.onSurface
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    toRemove?.let { app ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Supprimer « ${app.name} » ?") },
            text = { Text("Il sera retiré du coffre. Vous pourrez l'ajouter à nouveau plus tard.") },
            confirmButton = {
                TextButton(onClick = { vm.removeCustomApp(app); toRemove = null }) {
                    Text("Supprimer", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { toRemove = null }) { Text("Annuler") } }
        )
    }
}

// =====================================================================
//  ONGLET COFFRE
// =====================================================================

private const val PICKER_PER_PAGE = 5

@Composable
private fun VaultTab(state: UiState, vm: SettingsViewModel, onOpenShortcuts: () -> Unit) {
    var showAddSite by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Mon coffre",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                "${state.customApps.size} élément(s)",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelLarge
            )
        }

        StatusBanner(state.status)

        AppLockSection(state)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("+ Site web", { showAddSite = true }, Modifier.weight(1f))
            SecondaryButton("+ App", vm::openAppPicker, Modifier.weight(1f))
        }

        SectionCard("Vos raccourcis", "Classés de A à Z sur une page dédiée") {
            PrimaryButton("Ouvrir mes raccourcis (${state.customApps.size})", onOpenShortcuts)
        }
    }

    if (showAddSite) {
        val typed = state.customAppUrl.trim()
        val normalized = when {
            typed.isEmpty() -> ""
            typed.startsWith("http://", ignoreCase = true) ||
                    typed.startsWith("https://", ignoreCase = true) -> typed
            else -> "https://$typed"
        }
        val duplicate = normalized.isNotEmpty() &&
                state.customApps.any { it.url.trimEnd('/').equals(normalized.trimEnd('/'), ignoreCase = true) }

        AlertDialog(
            onDismissRequest = { showAddSite = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Ajouter un site web") },
            text = {
                OutlinedTextField(
                    value = state.customAppUrl, onValueChange = vm::onCustomAppUrl,
                    label = { Text("https://…") },
                    singleLine = true,
                    isError = duplicate,
                    supportingText = {
                        if (duplicate) Text("Ce site est déjà dans le coffre.")
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { vm.addCustomApp(); showAddSite = false },
                    enabled = typed.isNotEmpty() && !duplicate
                ) { Text("Ajouter", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showAddSite = false }) { Text("Annuler") } }
        )
    }

    if (state.showAppPicker) {
        ModalBottomSheet(
            onDismissRequest = vm::closeAppPicker,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            val addedPackages = state.customApps.mapNotNull { it.packageName }.toSet()
            val filtered = state.installedApps.filter {
                it.packageName !in addedPackages &&
                        it.name.contains(state.appQuery.trim(), ignoreCase = true)
            }
            val pages = (filtered.size + PICKER_PER_PAGE - 1) / PICKER_PER_PAGE
            val pagerState = rememberPagerState(pageCount = { pages })
            val selected = remember { mutableStateListOf<String>() }

            Column(Modifier.navigationBarsPadding().padding(bottom = 8.dp)) {
                Text(
                    "Applications installées",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                OutlinedTextField(
                    value = state.appQuery, onValueChange = vm::onAppQuery,
                    label = { Text("Rechercher") }, singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )
                val allSelected = filtered.isNotEmpty() && filtered.all { it.packageName in selected }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${selected.size} sélectionnée(s)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        enabled = filtered.isNotEmpty(),
                        onClick = {
                            if (allSelected) {
                                filtered.forEach { selected.remove(it.packageName) }
                            } else {
                                filtered.forEach { if (it.packageName !in selected) selected.add(it.packageName) }
                            }
                        }
                    ) { Text(if (allSelected) "Tout désélectionner" else "Tout sélectionner") }
                }
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth().height(280.dp),
                    verticalAlignment = Alignment.Top
                ) { p ->
                    Column {
                        filtered.drop(p * PICKER_PER_PAGE).take(PICKER_PER_PAGE).forEach { a ->
                            val added = state.customApps.any { it.packageName == a.packageName }
                            Row(
                                Modifier.fillMaxWidth().clickable(enabled = !added) {
                                    if (a.packageName in selected) selected.remove(a.packageName)
                                    else selected.add(a.packageName)
                                }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppIcon(CustomApp(name = a.name, packageName = a.packageName), size = 40.dp)
                                Spacer(Modifier.width(14.dp))
                                Text(a.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (added) {
                                    Text("Déjà ajouté ✓", color = MaterialTheme.colorScheme.tertiary)
                                } else {
                                    Checkbox(
                                        checked = a.packageName in selected,
                                        onCheckedChange = null,
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = MaterialTheme.colorScheme.secondary,
                                            checkmarkColor = MaterialTheme.colorScheme.onSecondary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                if (filtered.isEmpty()) {
                    Text(
                        "Aucune application à ajouter.",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PagerDots(pagerState.currentPage, pages)
                PrimaryButton(
                    text = if (selected.isEmpty()) "Sélectionnez des applications"
                    else "Ajouter ${selected.size} application(s)",
                    onClick = {
                        state.installedApps
                            .filter { it.packageName in selected }
                            .forEach { vm.addInstalledApp(it) }
                        selected.clear()
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    enabled = selected.isNotEmpty()
                )
            }
        }
    }
}

// =====================================================================
//  SECTIONS RÉUTILISABLES
// =====================================================================

@Composable
private fun EmailSection(state: UiState, vm: SettingsViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(state.email1, state.email2, state.email3).forEachIndexed { i, v ->
            OutlinedTextField(
                value = v, onValueChange = { vm.onEmailChange(i, it) },
                label = { Text("Email ${i + 1}${if (i == 0) " (obligatoire)" else ""}") },
                leadingIcon = { Icon(Icons.Filled.Email, null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors(),
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
            )
        }
        SecondaryButton("Envoyer un email de test", vm::sendVerificationEmail)

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("J'ai bien reçu l'email", fontWeight = FontWeight.Medium)
                Text(
                    if (state.verified) "Vérifié ✓" else "Non vérifié",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.verified) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = state.verified, onCheckedChange = vm::setVerified,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = MaterialTheme.colorScheme.tertiary,
                    checkedThumbColor = Color.White
                )
            )
        }
    }
}

@Composable
private fun OptionRows(state: UiState, vm: SettingsViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OptionRow("Localisation GPS", "Joindre la position à l'alerte", state.optLoc, vm::onOptLoc)
        OptionRow("Vidéo de l'intrus", "Enregistrer 6 s à la caméra", state.optVideo, vm::onOptVideo)
    }
}

@Composable
private fun OptionRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(
                sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedThumbColor = Color.White
            )
        )
    }
}

@Composable
private fun TrackingSection(state: UiState, vm: SettingsViewModel) {
    val ctx = LocalContext.current
    if (state.trackingActive) {
        DangerButton("Arrêter le suivi", vm::stopManualTracking)
    } else {
        PrimaryButton("Localiser mon téléphone", vm::startManualTracking)
    }

    if (state.trackingPoints.isEmpty()) {
        Text("Aucune position enregistrée.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        val fmt = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }
        state.trackingPoints.take(5).forEach { p ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                    val uri = android.net.Uri.parse("https://maps.google.com/?q=${p.lat},${p.lng}")
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, uri))
                }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Filled.LocationOn, null, tint = MaterialTheme.colorScheme.secondary)
                Text(fmt.format(Date(p.timeMs)), Modifier.weight(1f))
                Text("Ouvrir", color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun AppLockSection(state: UiState) {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(AppLockService.isEnabled(ctx)) }
    val owner = ctx as FragmentActivity
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) enabled = AppLockService.isEnabled(ctx)
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    val protectedCount = state.customApps.count { it.packageName != null }
    val tone = if (enabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
    Card(
        Modifier.fillMaxWidth().shadow(10.dp, RoundedCornerShape(20.dp), ambientColor = tone, spotColor = tone),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, tone.copy(alpha = 0.8f)),
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        )
    ) {
        Row(
            Modifier.fillMaxWidth().background(if (enabled) SuccessBrush else DangerBrush)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(if (enabled) Icons.Filled.Check else Icons.Filled.Warning, null, tint = tone)
            Column(Modifier.weight(1f)) {
                Text("Verrouillage des applications", fontWeight = FontWeight.SemiBold)
                Text(
                    if (enabled) "Actif — $protectedCount app(s) protégée(s)"
                    else "Désactivé : activez « SecureBox » dans Accessibilité",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (!enabled) {
                TextButton(onClick = {
                    ctx.startActivity(
                        Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }) { Text("Activer", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

// =====================================================================
//  ONBOARDING (assistant en 3 étapes, boutons Retour / Suivant)
// =====================================================================

@Composable
private fun MethodCard(method: AuthMethod, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.secondary)
    else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    Surface(
        onClick = onClick,
        modifier = modifier.height(76.dp),
        shape = RoundedCornerShape(18.dp),
        border = border,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier.fillMaxSize()
                .background(
                    if (selected) Brush.linearGradient(listOf(RoyalBlue, NeonCyan.copy(alpha = 0.45f)))
                    else CardBrush
                )
                .padding(6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(method.label.substringBefore(" "), style = MaterialTheme.typography.titleLarge)
            Text(
                method.title(),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}

@Composable
private fun OnboardingScreen(state: UiState, vm: SettingsViewModel, activity: FragmentActivity) {
    val pager = rememberPagerState(pageCount = { 3 })
    val step = pager.currentPage
    val scope = rememberCoroutineScope()
    val titles = listOf("Alertes par email", "Options & méthode", "Définir le verrou")

    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HeroIcon(
                Icons.Filled.Lock,
                MaterialTheme.colorScheme.secondary,
                MaterialTheme.colorScheme.primaryContainer,
                size = 44.dp,
                glow = NeonCyan
            )
            Column {
                Text("Smart Anti-Theft", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Étape ${step + 1} sur 3 · ${titles[step]}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        LinearProgressIndicator(
            progress = { (step + 1) / 3f },
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
            color = MaterialTheme.colorScheme.secondary,
            trackColor = MaterialTheme.colorScheme.outlineVariant
        )

        HorizontalPager(
            state = pager,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            pageSpacing = 16.dp,
            // Le tracé du schéma ne doit pas faire glisser la page.
            userScrollEnabled = !(step == 2 && state.chosen == AuthMethod.PATTERN)
        ) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                when (page) {
                    0 -> SectionCard("Qui prévenir ?", "Au moins un email vérifié") {
                        EmailSection(state, vm)
                    }
                    1 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionCard("Options d'alerte") { OptionRows(state, vm) }
                        SectionCard("Méthode de verrouillage") {
                            AuthMethod.values().toList().chunked(2).forEach { pair ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    pair.forEach { m ->
                                        MethodCard(m, state.chosen == m, { vm.chooseMethod(m) }, Modifier.weight(1f))
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    else -> state.chosen?.let { m ->
                        SectionCard("Définir : ${m.title()}") {
                            MethodInput(m, state, vm, withConfirm = m != AuthMethod.BIOMETRIC, compact = true)
                        }
                    } ?: SectionCard("Choisissez une méthode") {
                        Text(
                            "Revenez à l'étape précédente pour choisir une méthode.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        StatusBanner(state.status)

        // Boutons explicites : plus besoin de deviner qu'il faut glisser.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (step > 0) {
                SecondaryButton(
                    "Retour",
                    { scope.launch { pager.animateScrollToPage(step - 1) } },
                    Modifier.weight(1f)
                )
            }
            if (step < 2) {
                PrimaryButton(
                    "Suivant",
                    { scope.launch { pager.animateScrollToPage(step + 1) } },
                    Modifier.weight(if (step > 0) 1.6f else 1f)
                )
            } else {
                PrimaryButton(
                    "Activer la protection",
                    { vm.setup(activity) },
                    Modifier.weight(1.6f),
                    enabled = state.chosen != null
                )
            }
        }
        PagerDots(step, 3)
    }
}

// =====================================================================
//  SAISIE DU SECRET
// =====================================================================

@Composable
private fun MethodInput(
    method: AuthMethod, state: UiState, vm: SettingsViewModel,
    withConfirm: Boolean, enabled: Boolean = true, compact: Boolean = false
) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (method) {
            AuthMethod.PATTERN -> {
                if (withConfirm) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Schéma", style = MaterialTheme.typography.labelLarge)
                            PatternPad(state.secret, enabled, small = true, vm::onSecretChange)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Confirmation", style = MaterialTheme.typography.labelLarge)
                            PatternPad(state.confirm, enabled, small = true, vm::onConfirmChange)
                        }
                    }
                } else {
                    Text("Dessinez votre schéma avec le doigt", style = MaterialTheme.typography.labelLarge)
                    PatternPad(state.secret, enabled, small = compact, vm::onSecretChange)
                }
            }
            AuthMethod.PIN, AuthMethod.PASSWORD -> {
                SecretField(
                    state.secret,
                    if (method == AuthMethod.PIN) "Code PIN (4-8 chiffres)" else "Mot de passe",
                    method, enabled, vm::onSecretChange
                )
                if (withConfirm) SecretField(state.confirm, "Confirmation", method, enabled, vm::onConfirmChange)
            }
            AuthMethod.BIOMETRIC -> Text(
                "Utilisez votre empreinte ou votre visage.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SecretField(
    value: String, label: String, method: AuthMethod?, enabled: Boolean, onChange: (String) -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (method == AuthMethod.PIN) KeyboardType.NumberPassword else KeyboardType.Password
        ),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            TextButton(onClick = { visible = !visible }) {
                Text(if (visible) "Cacher" else "Voir", color = MaterialTheme.colorScheme.secondary)
            }
        }
    )
}

@Composable
private fun PatternPad(value: String, enabled: Boolean, small: Boolean, onChange: (String) -> Unit) {
    val side = if (small) 140.dp else 250.dp
    val path = remember { mutableStateListOf<Int>() }
    var finger by remember { mutableStateOf<Offset?>(null) }
    var dragging by remember { mutableStateOf(false) }
    val latestOnChange by rememberUpdatedState(onChange)
    val haptic = LocalHapticFeedback.current
    val line = MaterialTheme.colorScheme.secondary   // cyan néon
    val node = MaterialTheme.colorScheme.primary     // bleu électrique
    val idle = MaterialTheme.colorScheme.outline

    LaunchedEffect(value, dragging) {
        if (!dragging) {
            val parsed = if (value.isEmpty()) emptyList() else value.split("-").mapNotNull { it.toIntOrNull() }
            if (parsed != path.toList()) {
                path.clear()
                path.addAll(parsed)
            }
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .size(side)
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.verticalGradient(listOf(DeepBlue, NightBlue)))
                .border(1.5.dp, NeonBorder, RoundedCornerShape(24.dp))
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    val cell = size.width / 3f
                    fun center(i: Int) = Offset((i % 3 + 0.5f) * cell, (i / 3 + 0.5f) * cell)

                    fun add(i: Int) {
                        val last = path.lastOrNull()
                        if (last != null) {
                            val dr = i / 3 - last / 3
                            val dc = i % 3 - last % 3
                            if (dr % 2 == 0 && dc % 2 == 0 && (dr != 0 || dc != 0)) {
                                val mid = ((i / 3 + last / 3) / 2) * 3 + (i % 3 + last % 3) / 2
                                if (mid !in path) path.add(mid)
                            }
                        }
                        path.add(i)
                    }

                    fun hit(p: Offset) {
                        val r = cell * 0.42f
                        for (i in 0..8) {
                            if (i in path) continue
                            val c = center(i)
                            val dx = p.x - c.x
                            val dy = p.y - c.y
                            if (dx * dx + dy * dy <= r * r) {
                                add(i)
                                // Petite vibration à chaque point touché.
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestOnChange(path.joinToString("-"))
                                break
                            }
                        }
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown()
                        dragging = true
                        path.clear()
                        finger = down.position
                        hit(down.position)
                        down.consume()
                        do {
                            val event = awaitPointerEvent()
                            val c = event.changes.firstOrNull() ?: break
                            if (c.pressed) {
                                finger = c.position
                                hit(c.position)
                                c.consume()
                            }
                        } while (event.changes.any { it.pressed })
                        finger = null
                        dragging = false
                    }
                }
        ) {
            val cell = size.width / 3f
            fun c(i: Int) = Offset((i % 3 + 0.5f) * cell, (i / 3 + 0.5f) * cell)
            val stroke = 6.dp.toPx()
            val pts = path.toList()
            for (k in 1 until pts.size) {
                drawLine(line.copy(alpha = 0.85f), c(pts[k - 1]), c(pts[k]), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            val f = finger
            if (f != null && pts.isNotEmpty()) {
                drawLine(line.copy(alpha = 0.5f), c(pts.last()), f, strokeWidth = stroke, cap = StrokeCap.Round)
            }
            for (i in 0..8) {
                if (i in pts) {
                    drawCircle(line.copy(alpha = 0.18f), radius = cell * 0.30f, center = c(i))
                    drawCircle(node.copy(alpha = 0.45f), radius = cell * 0.18f, center = c(i))
                    drawCircle(line, radius = cell * 0.09f, center = c(i))
                } else {
                    drawCircle(idle, radius = cell * 0.07f, center = c(i))
                }
            }
        }
        TextButton(onClick = { onChange("") }, enabled = enabled && value.isNotEmpty()) { Text("Effacer") }
    }
}

private fun AuthMethod.title() = when (this) {
    AuthMethod.PIN -> "Code PIN"
    AuthMethod.PATTERN -> "Schéma"
    AuthMethod.PASSWORD -> "Mot de passe"
    AuthMethod.BIOMETRIC -> "Empreinte / Visage"
}

// =====================================================================
//  APP LOCK GATE (écran de verrouillage pour une app externe)
// =====================================================================

@Composable
fun AppLockGate(
    vm: SettingsViewModel,
    activity: FragmentActivity,
    appLabel: String?,
    onUnlocked: () -> Unit
) {
    val state by vm.state.collectAsState()
    SecureBoxTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            AppBackground {
                when {
                    state.loading -> LoadingScreen(state.status)
                    state.initError != null -> ErrorScreen(state.initError!!, vm::retry)
                    else -> {
                        LaunchedEffect(state.locked) { if (!state.locked) onUnlocked() }
                        if (state.locked && state.enrolledMethod != null) {
                            LockScreen(
                                state, vm, activity,
                                title = "Application protégée",
                                subtitle = if (appLabel != null) "Authentifiez-vous pour ouvrir $appLabel"
                                else "Authentifiez-vous pour continuer"
                            )
                        } else LoadingScreen("…")
                    }
                }
            }
        }
    }
}