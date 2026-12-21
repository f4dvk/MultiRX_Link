package fr.f4dvk.rd55sstv

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * La langue de l'appli (Paramètres → Langue). Le français est le texte source,
 * écrit dans le code ; l'anglais est le dictionnaire [EN] (En.kt), rangé par
 * texte français. Tout texte montré passe par [L]. Sans choix enregistré :
 * français sur un téléphone en français, anglais sinon.
 */
object Lang {
    /** Vrai : l'appli est en anglais. Le lire dans un écran le redessine au changement. */
    var en by mutableStateOf(false)
        private set

    /** Pour les nombres et les dates écrits à la manière de la langue. */
    val locale: Locale get() = if (en) Locale.UK else Locale.FRANCE

    fun load(ctx: Context) {
        val p = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("lang", null)
        en = if (p != null) p == "en" else Locale.getDefault().language != "fr"
    }

    fun set(ctx: Context, english: Boolean) {
        en = english
        ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).edit()
            .putString("lang", if (english) "en" else "fr").apply()
    }
}

/**
 * Le texte [fr] dans la langue de l'appli. Les parties variables sont notées
 * `{}` dans le texte et données à la suite : `L("Canal {} sur {}", n, max)`.
 * La traduction peut les replacer dans un autre ordre avec `{0}`, `{1}`.
 * Un texte sans traduction reste en français.
 */
fun L(fr: String, vararg args: Any?): String {
    val t = if (Lang.en) EN[fr] ?: fr else fr
    if (args.isEmpty()) return t
    val sb = StringBuilder(t.length + 16)
    var i = 0; var next = 0
    while (i < t.length) {
        val c = t[i]
        if (c == '{' && i + 1 < t.length && t[i + 1] == '}') {
            sb.append(args.getOrNull(next++) ?: ""); i += 2
        } else if (c == '{' && i + 2 < t.length && t[i + 1].isDigit() && t[i + 2] == '}') {
            sb.append(args.getOrNull(t[i + 1] - '0') ?: ""); i += 3
        } else { sb.append(c); i++ }
    }
    return sb.toString()
}

/**
 * Les textes que le poste écrit lui-même sur son écran satellites, et que
 * l'appli recopie : son firmware les donne en français. En anglais, l'appli
 * traduit ceux qu'elle connaît (formats de ui_sat.c) et laisse le reste.
 */
private val RADIO_EN: List<Pair<Regex, String>> = listOf(
    "EN VUE   fin dans " to "IN VIEW   ends in ",
    "en vue  " to "in view  ",
    """AOS (\S+) dans """ to "AOS $1 in ",
    "Pas de passage dans les 36 h" to "No pass within 36 h",
    "Calcul du passage..." to "Computing the pass...",
    "Orbite haute : non calculee (SGP4 seul)" to "High orbit: not computed (SGP4 only)",
    "Aucun satellite : appli, Satellites" to "No satellite: app, Satellites",
    "Memoire insuffisante" to "Not enough memory",
    "Pas d'heure : GPS, ou l'appli connectee" to "No time: GPS, or the app connected",
    "Pas de position : GPS, ou APRS Lat/Lon" to "No position: GPS, or APRS Lat/Lon",
    """donnees (\d+) j""" to "data $1 d",
    "Pas de frequence" to "No frequency",
    "recue par le poste" to "the radio can receive",
    "(ecoute)" to "(receive)",
    "position inconnue" to "position unknown",
    """^haute$""" to "high", """^erreur$""" to "error", """^aucun$""" to "none",
    """\brelais\b""" to "repeater", """\bvoix\b""" to "voice", """\bbalise\b""" to "beacon",
    """\bequipage\b""" to "crew",
).map { (a, b) -> (if (a.contains('\\') || a.startsWith("^")) Regex(a) else Regex(Regex.escape(a))) to b }

fun radioText(s: String): String {
    if (!Lang.en || s.isEmpty()) return s
    var t = s
    for ((re, en) in RADIO_EN) t = re.replace(t, en)
    return t
}
