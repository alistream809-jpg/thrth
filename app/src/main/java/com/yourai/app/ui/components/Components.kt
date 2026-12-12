package com.yourai.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yourai.app.ui.theme.YC
import com.yourai.app.vm.OrbState
import kotlin.math.cos
import kotlin.math.sin

fun Modifier.glass(radius: Dp = 24.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .shadow(10.dp, shape, ambientColor = YC.Violet.copy(alpha = 0.25f), spotColor = YC.Violet.copy(alpha = 0.25f))
        .clip(shape)
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.04f))))
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.25f), Color.White.copy(alpha = 0.05f))), shape)
}

@Composable
fun AppBackground(content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(YC.Bg, YC.Deep, YC.Bg)))
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                Brush.radialGradient(listOf(YC.Violet.copy(alpha = 0.28f), Color.Transparent), Offset(size.width * 0.1f, size.height * 0.12f), size.width * 0.8f),
                radius = size.width * 0.8f, center = Offset(size.width * 0.1f, size.height * 0.12f)
            )
            drawCircle(
                Brush.radialGradient(listOf(YC.Blue.copy(alpha = 0.20f), Color.Transparent), Offset(size.width * 0.95f, size.height * 0.9f), size.width * 0.8f),
                radius = size.width * 0.8f, center = Offset(size.width * 0.95f, size.height * 0.9f)
            )
        }
        content()
    }
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().glass().padding(padding), content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {},
    scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit,
) {
    AppBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(title, fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        if (onBack != null) IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Geri")
                        }
                    },
                    actions = actions,
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = YC.Text, navigationIconContentColor = YC.Text, actionIconContentColor = YC.Text),
                )
            }
        ) { pad ->
            Column(
                Modifier.padding(pad).fillMaxSize().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp), content = content,
            )
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = YC.VioletLight, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = YC.Muted, modifier = modifier, textAlign = align)
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier.fillMaxWidth().height(54.dp).clip(shape)
            .background(
                if (enabled) Brush.horizontalGradient(listOf(YC.Violet, YC.Blue))
                else Brush.horizontalGradient(listOf(Color(0xFF3A3450), Color(0xFF2C2A3E)))
            )
            .clickable(enabled = enabled && !loading, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
        else Text(text, color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = YC.Text) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)), colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
    ) { Text(text) }
}

@Composable
fun yourTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = YC.Violet, unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
    focusedContainerColor = Color.White.copy(alpha = 0.04f), unfocusedContainerColor = Color.White.copy(alpha = 0.04f),
    cursorColor = YC.VioletLight, focusedLabelColor = YC.VioletLight,
)

@Composable
fun SwitchRow(title: String, subtitle: String? = null, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) Muted(subtitle)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
fun NavRow(title: String, subtitle: String? = null, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().glass(20.dp).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, null, tint = YC.VioletLight)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) Muted(subtitle)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = YC.Muted)
    }
}

@Composable
fun StatusDot(color: Color, pulse: Boolean = false) {
    val t = rememberInfiniteTransition(label = "dot")
    val a by t.animateFloat(1f, if (pulse) 0.3f else 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(9.dp).clip(CircleShape).background(color.copy(alpha = a)))
}

/** Yapay zekâ küresi: IDLE süzülür, LISTENING dalga halkaları, THINKING dönen parçacıklar, RESPONDING nabız, ERROR kırmızı uyarı. */
@Composable
fun AiOrb(state: OrbState, level: Float, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "orb")
    val slow by t.animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "slow")
    val fast by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "fast")
    val core by animateColorAsState(if (state == OrbState.ERROR) YC.Danger else YC.Violet, tween(500), label = "core")
    val rim by animateColorAsState(if (state == OrbState.ERROR) Color(0xFFFF9A8A) else YC.Blue, tween(500), label = "rim")
    val desc = when (state) {
        OrbState.IDLE -> "Yapay zeka küresi, hazır"; OrbState.LISTENING -> "Dinliyor"
        OrbState.THINKING -> "Düşünüyor"; OrbState.RESPONDING -> "Yanıtlıyor"; OrbState.ERROR -> "Hata"
    }
    Canvas(modifier.aspectRatio(1f).semantics { contentDescription = desc }) {
        val r = size.minDimension / 2f
        val twoPi = (2 * Math.PI).toFloat()
        val floatY = if (state == OrbState.IDLE) sin(slow * twoPi) * r * 0.05f else 0f
        val pulse = when (state) {
            OrbState.RESPONDING -> 1f + 0.07f * sin(fast * twoPi)
            OrbState.LISTENING -> 1f + 0.14f * level
            OrbState.THINKING -> 1f + 0.02f * sin(fast * twoPi)
            else -> 1f
        }
        val c = Offset(center.x, center.y + floatY)
        val br = r * 0.5f * pulse
        drawCircle(Brush.radialGradient(listOf(core.copy(alpha = 0.50f), rim.copy(alpha = 0.12f), Color.Transparent), c, r), radius = r, center = c)
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.95f), rim, core, Color(0xFF1B0B3A)), Offset(c.x - br * 0.35f, c.y - br * 0.4f), br * 1.5f),
            radius = br, center = c
        )
        drawCircle(Color.White.copy(alpha = 0.35f), radius = br * 1.04f, center = c, style = Stroke(1.2.dp.toPx()))
        if (state == OrbState.LISTENING) for (i in 0..2) {
            val p = (fast + i / 3f) % 1f
            drawCircle(rim.copy(alpha = (1f - p) * 0.55f), radius = br * (1.05f + p * (0.55f + level * 0.5f)), center = c, style = Stroke(2.dp.toPx()))
        }
        if (state == OrbState.THINKING) for (i in 0 until 12) {
            val a = slow * twoPi * 2f + i * twoPi / 12f
            val pr = br * (1.28f + 0.08f * sin(a * 3f))
            drawCircle(Color.White.copy(alpha = 0.45f + 0.5f * ((i % 4) / 3f)), radius = (2f + (i % 3)).dp.toPx(), center = Offset(c.x + cos(a) * pr, c.y + sin(a) * pr))
        }
    }
}
