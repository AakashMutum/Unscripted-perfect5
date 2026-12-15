package com.thirai.app.counter

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirai.app.R
import com.thirai.app.data.Badge
import com.thirai.app.imaging.ImageCompositor
import com.thirai.app.imaging.Totem
import com.thirai.app.thirai
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object Ink {
    val Ivory = Color(0xFFFAF8F5)
    val Paper = Color(0xFFFFFFFF)
    val Leaf = Color(0xFF1B4332)
    val LeafSoft = Color(0xFFE3EDE6)
    val Text = Color(0xFF1D2620)
    val Muted = Color(0xFF5A665E)
    val Line = Color(0xFFE3DED4)
    val Red = Color(0xFFD9381E)
    val RedDeep = Color(0xFFA82410)
    val RedSoft = Color(0xFFFCE9E4)
    val Amber = Color(0xFFD97706)
    val AmberDeep = Color(0xFF8F4700)
    val AmberSoft = Color(0xFFFDF0D9)
    val Green = Color(0xFF15803D)
    val GreenSoft = Color(0xFFE0F2E6)
}

val Mukta = FontFamily(
    Font(R.font.mukta_regular, FontWeight.Normal), Font(R.font.mukta_medium, FontWeight.Medium),
    Font(R.font.mukta_semibold, FontWeight.SemiBold), Font(R.font.mukta_bold, FontWeight.Bold), Font(R.font.mukta_extrabold, FontWeight.ExtraBold)
)

private fun style(size: Int, line: Int, w: FontWeight) = TextStyle(fontFamily = Mukta, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, letterSpacing = 0.sp,
    // Full-height figures: old-style digits are too easy to misread in a dose.
    fontFeatureSettings = "lnum, tnum")

private val Type = Typography(
    displaySmall = style(32, 38, FontWeight.ExtraBold), headlineMedium = style(26, 32, FontWeight.Bold), headlineSmall = style(22, 28, FontWeight.Bold),
    titleLarge = style(20, 26, FontWeight.Bold), titleMedium = style(17, 23, FontWeight.SemiBold), titleSmall = style(15, 20, FontWeight.SemiBold),
    bodyLarge = style(17, 25, FontWeight.Normal), bodyMedium = style(15, 22, FontWeight.Normal), bodySmall = style(13, 18, FontWeight.Normal),
    labelLarge = style(16, 20, FontWeight.SemiBold), labelMedium = style(14, 18, FontWeight.Medium), labelSmall = style(12, 16, FontWeight.Medium)
)

/** The counter's UI language: "en", or the code of a file in assets/lang. */
val LocalLang = compositionLocalOf { "en" }

/** Bilingual text, kept side by side so the two versions cannot drift apart. */
@Composable
fun tr(en: String, ta: String): String = trIn(LocalLang.current, en, ta)

/** English and Tamil are written inline; every other language comes from its file in assets/lang, falling back to English. */
fun trIn(lang: String, en: String, ta: String): String = when (lang) {
    "en" -> en
    "ta" -> ta
    else -> com.thirai.app.lang.Languages.find(lang)?.translate(en) ?: en
}

@Composable
fun ThiraiTheme(lang: String, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Ink.Leaf, onPrimary = Color.White, primaryContainer = Ink.LeafSoft, onPrimaryContainer = Ink.Leaf,
            secondary = Ink.Green, onSecondary = Color.White, secondaryContainer = Ink.LeafSoft, onSecondaryContainer = Ink.Leaf,
            error = Ink.Red, background = Ink.Ivory, onBackground = Ink.Text, surface = Ink.Ivory, onSurface = Ink.Text,
            surfaceVariant = Color(0xFFF1EDE5), onSurfaceVariant = Ink.Muted, outline = Color(0xFFB9B3A6), outlineVariant = Ink.Line,
            surfaceContainerLow = Ink.Ivory, surfaceContainer = Ink.Ivory, surfaceContainerHigh = Ink.Paper, surfaceContainerHighest = Ink.Paper
        ), typography = Type
    ) { androidx.compose.runtime.CompositionLocalProvider(LocalLang provides lang, content = content) }
}

@Composable
fun Card(modifier: Modifier = Modifier, colour: Color = Ink.Paper, edge: Color = Ink.Line, content: @Composable ColumnScope.() -> Unit) =
    Surface(modifier.fillMaxWidth(), RoundedCornerShape(18.dp), colour, border = BorderStroke(1.dp, edge)) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp), content = content)
    }

@Composable
fun Primary(text: String, modifier: Modifier = Modifier, icon: Painter? = null, enabled: Boolean = true, colour: Color = Ink.Leaf, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 52.dp), enabled, RoundedCornerShape(14.dp), ButtonDefaults.buttonColors(containerColor = colour, contentColor = Color.White)) {
        if (icon != null) Icon(icon, null, Modifier.padding(end = 8.dp).size(20.dp))
        Text(text, style = MaterialTheme.typography.labelLarge)
    }

@Composable
fun Secondary(text: String, modifier: Modifier = Modifier, icon: Painter? = null, enabled: Boolean = true, onClick: () -> Unit) =
    OutlinedButton(onClick, modifier.heightIn(min = 48.dp), enabled, RoundedCornerShape(14.dp), border = BorderStroke(1.dp, if (enabled) Ink.Leaf.copy(alpha = 0.45f) else Ink.Line),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
        if (icon != null) Icon(icon, null, Modifier.padding(end = 8.dp).size(20.dp))
        Text(text, style = MaterialTheme.typography.labelMedium)
    }

enum class Tone(val bg: Color, val fg: Color) { OK(Ink.GreenSoft, Ink.Green), AMBER(Ink.AmberSoft, Ink.AmberDeep), RED(Ink.RedSoft, Ink.RedDeep), PLAIN(Color(0xFFF1EDE5), Ink.Muted) }

@Composable
fun Tag(text: String, tone: Tone, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) =
    Row(modifier.clip(RoundedCornerShape(9.dp)).background(tone.bg).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 10.dp, vertical = 6.dp),
        Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
        if (tone == Tone.AMBER || tone == Tone.RED) Icon(Icons.Default.Warning, null, Modifier.size(14.dp), tone.fg)
        if (tone == Tone.OK) Icon(Icons.Default.Check, null, Modifier.size(14.dp), tone.fg)
        Text(text, color = tone.fg, style = MaterialTheme.typography.labelMedium)
    }

@Composable
fun Notice(text: String, tone: Tone, modifier: Modifier = Modifier, extra: @Composable (ColumnScope.() -> Unit)? = null) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(tone.bg).padding(14.dp), Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(if (tone == Tone.OK) Icons.Default.Check else Icons.Default.Warning, null, Modifier.size(20.dp), tone.fg)
            Text(text, color = tone.fg, style = MaterialTheme.typography.bodyMedium)
        }
        extra?.invoke(this)
    }

@Composable
fun BadgeIcon(b: Badge, size: Dp, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) {
    drawIntoCanvas { ImageCompositor.badge(it.nativeCanvas, b, this.size.width / 2, this.size.height / 2, this.size.width * 0.44f) }
}

@Composable
fun TotemIcon(t: Totem, size: Dp, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) {
    drawIntoCanvas { t.drawKolam(it.nativeCanvas, this.size.width / 2, this.size.height / 2, this.size.width / 2) }
}

@Composable
fun rememberFile(path: String): ImageBitmap? {
    val app = LocalContext.current.thirai
    val img by produceState<ImageBitmap?>(null, path) { value = withContext(Dispatchers.IO) { app.repo.loadBitmap(path)?.asImageBitmap() } }
    return img
}

@Composable
fun FileImage(path: String, modifier: Modifier, scale: ContentScale = ContentScale.Fit, align: Alignment = Alignment.Center) {
    val img = rememberFile(path)
    if (img != null) Image(img, null, modifier, align, scale) else Box(modifier)
}

@Composable
fun Section(title: String, trailing: @Composable (RowScope.() -> Unit)? = null) =
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        trailing?.invoke(this)
    }
