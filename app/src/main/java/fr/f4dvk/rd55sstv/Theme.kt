package fr.f4dvk.rd55sstv

import android.content.Context
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

/**
 * Les couleurs d'un thème de l'appli. Les écrans ne nomment plus de couleur :
 * ils lisent [Pal], qui rend celles du thème choisi (Paramètres → Apparence).
 */
data class Palette(
    val name: String, val about: String, val light: Boolean,
    val bg: Color, val card: Color, val card2: Color, val line: Color,
    val txt: Color, val sub: Color, val dim: Color, val faint: Color,
    val prim: Color, val onPrim: Color,     // boutons
    val acc: Color, val onAcc: Color,       // ce qui est en service
    val acc2: Color,                        // second accent (choix, alertes douces)
    val ok: Color, val okBg: Color, val warn: Color, val bad: Color, val badBg: Color,
    val mag: Color,
    val radius: Int, val mono: Boolean,
)

val Palettes = listOf(
    Palette("Cockpit", "Sombre bleu nuit, cyan et orange", false,
        bg = Color(0xFF0A1220), card = Color(0xFF131F33), card2 = Color(0xFF0D1727), line = Color(0xFF22324D),
        txt = Color(0xFFEAF1FB), sub = Color(0xFFC3CFE2), dim = Color(0xFF8A9BB5), faint = Color(0xFF5C6B84),
        prim = Color(0xFF2F7BFF), onPrim = Color.White,
        acc = Color(0xFF22D3EE), onAcc = Color(0xFF001018), acc2 = Color(0xFFFF8A1F),
        ok = Color(0xFF34D399), okBg = Color(0xFF1F7A43), warn = Color(0xFFFBBF24),
        bad = Color(0xFFF87171), badBg = Color(0xFF7A1F1F), mag = Color(0xFFE879F9),
        radius = 16, mono = false),
    Palette("Clair", "Fond clair, lisible dehors", true,
        bg = Color(0xFFF3F6FA), card = Color(0xFFFFFFFF), card2 = Color(0xFFE9EEF5), line = Color(0xFFD0D9E6),
        txt = Color(0xFF132033), sub = Color(0xFF33435A), dim = Color(0xFF5B6B82), faint = Color(0xFF8C99AC),
        prim = Color(0xFF0F766E), onPrim = Color.White,
        acc = Color(0xFF0F766E), onAcc = Color.White, acc2 = Color(0xFFC2410C),
        ok = Color(0xFF15803D), okBg = Color(0xFF15803D), warn = Color(0xFFB45309),
        bad = Color(0xFFB91C1C), badBg = Color(0xFFB91C1C), mag = Color(0xFFA21CAF),
        radius = 18, mono = false),
    Palette("Instrument", "Noir pur, ambre, chasse fixe", false,
        bg = Color(0xFF000000), card = Color(0xFF0C0C0C), card2 = Color(0xFF000000), line = Color(0xFF3A2A00),
        txt = Color(0xFFFFE9B0), sub = Color(0xFFE0C478), dim = Color(0xFFA07A2A), faint = Color(0xFF6E5520),
        prim = Color(0xFFFFB000), onPrim = Color.Black,
        acc = Color(0xFFFFB000), onAcc = Color.Black, acc2 = Color(0xFF00E5FF),
        ok = Color(0xFF39FF14), okBg = Color(0xFF2BC016), warn = Color(0xFFFFB000),
        bad = Color(0xFFFF3B30), badBg = Color(0xFFFF3B30), mag = Color(0xFFFF2BD6),
        radius = 4, mono = true),
)

/** Le thème en service ; le lire dans un écran le redessine quand il change. */
object Theme {
    var index by mutableStateOf(0)
        private set

    /** Annoncer par une fenêtre les trames reçues par le décodeur d'un VFO. */
    var popups by mutableStateOf(true)
        private set

    fun setPopups(ctx: Context, on: Boolean) {
        popups = on
        ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putBoolean("popups", on).apply()
    }

    fun load(ctx: Context) {
        popups = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).getBoolean("popups", true)
        index = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).getInt("theme", 0)
            .coerceIn(0, Palettes.size - 1)
    }

    fun set(ctx: Context, i: Int) {
        index = i.coerceIn(0, Palettes.size - 1)
        ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putInt("theme", index).apply()
    }
}

val Pal: Palette get() = Palettes[Theme.index]

/** Le thème de Material accordé à la palette : boutons, menus, champs. */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val p = Pal
    val scheme = if (p.light) lightColorScheme(
        primary = p.prim, onPrimary = p.onPrim, secondary = p.acc2, onSecondary = Color.White,
        background = p.bg, onBackground = p.txt, surface = p.card, onSurface = p.txt,
        surfaceVariant = p.card2, onSurfaceVariant = p.dim, outline = p.faint, outlineVariant = p.line,
        surfaceContainer = p.card, surfaceContainerHigh = p.card, surfaceContainerHighest = p.card2,
        surfaceContainerLow = p.card, secondaryContainer = p.acc.copy(alpha = 0.18f),
        onSecondaryContainer = p.acc, error = p.bad)
    else darkColorScheme(
        primary = p.prim, onPrimary = p.onPrim, secondary = p.acc2, onSecondary = Color.Black,
        background = p.bg, onBackground = p.txt, surface = p.card, onSurface = p.txt,
        surfaceVariant = p.card2, onSurfaceVariant = p.dim, outline = p.faint, outlineVariant = p.line,
        surfaceContainer = p.card, surfaceContainerHigh = p.card, surfaceContainerHighest = p.card2,
        surfaceContainerLow = p.card, secondaryContainer = p.acc.copy(alpha = 0.22f),
        onSecondaryContainer = p.acc, error = p.bad)
    val r = p.radius.dp
    val shapes = Shapes(extraSmall = RoundedCornerShape(r / 2), small = RoundedCornerShape(r / 2),
        medium = RoundedCornerShape(r), large = RoundedCornerShape(r), extraLarge = RoundedCornerShape(r))
    val base = Typography()
    val typo = if (!p.mono) base else {
        val f = FontFamily.Monospace
        Typography(
            displayLarge = base.displayLarge.copy(fontFamily = f), displayMedium = base.displayMedium.copy(fontFamily = f),
            displaySmall = base.displaySmall.copy(fontFamily = f), headlineLarge = base.headlineLarge.copy(fontFamily = f),
            headlineMedium = base.headlineMedium.copy(fontFamily = f), headlineSmall = base.headlineSmall.copy(fontFamily = f),
            titleLarge = base.titleLarge.copy(fontFamily = f), titleMedium = base.titleMedium.copy(fontFamily = f),
            titleSmall = base.titleSmall.copy(fontFamily = f), bodyLarge = base.bodyLarge.copy(fontFamily = f),
            bodyMedium = base.bodyMedium.copy(fontFamily = f), bodySmall = base.bodySmall.copy(fontFamily = f),
            labelLarge = base.labelLarge.copy(fontFamily = f), labelMedium = base.labelMedium.copy(fontFamily = f),
            labelSmall = base.labelSmall.copy(fontFamily = f))
    }
    MaterialTheme(colorScheme = scheme, shapes = shapes, typography = typo, content = content)
}
