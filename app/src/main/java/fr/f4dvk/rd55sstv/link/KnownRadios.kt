package fr.f4dvk.rd55sstv.link

import fr.f4dvk.rd55sstv.L

import android.content.Context

/**
 * Les postes déjà connectés, retenus par l'adresse de leur module Bluetooth.
 *
 * Le module du RT-950 et celui du RM-08 annoncent tous deux le même nom,
 * « walkie-talkie » : rien ne les distingue tant qu'on n'est pas connecté
 * (essayé sur le poste le 19/12/2026 : le nom est en lecture seule dans le
 * module et aucune commande ne le change). Leur adresse, elle, ne change
 * jamais. Dès qu'un poste a répondu à une interrogation, son modèle est donc
 * rangé sous son adresse : la fois suivante, l'appli sait de quel poste il
 * s'agit avant même de se connecter, et peut viser celui que l'utilisateur a
 * choisi. L'étiquette est modifiable (« le mobile », « le portatif »…).
 */
class KnownRadios(context: Context) {

    data class Known(
        val address: String,
        val model: Int,        // 1 RD-55, 2 RT-950, 3 UV-5R Mini, 4 RM-08, 0 inconnu
        val label: String,     // étiquette donnée par l'utilisateur ("" = aucune)
        val name: String,      // nom annoncé par le module
        val seen: Long,        // dernière connexion (ms)
        val forced: Int = 0,   // modèle imposé par l'utilisateur (0 = celui que le poste annonce)
    ) {
        /** Le modèle retenu : celui qu'on a imposé, sinon celui annoncé. */
        val shown: Int get() = if (forced > 0) forced else model

        /** Le nom du modèle, comme le titre de l'appli l'écrit. */
        val modelName: String get() = when (shown) {
            1 -> "RD-55 Pro"; 2 -> "RT-950"; 3 -> "UV-5R Mini"; 4 -> "RM-08"; 5 -> "Retevis HA2"; else -> name.ifEmpty { L("poste") }
        }

        /** Ce que le menu affiche : l'étiquette si elle existe, sinon le modèle. */
        val title: String get() = label.ifEmpty { modelName }

        /** Les quatre derniers chiffres de l'adresse, pour départager deux postes de même modèle. */
        val tail: String get() = address.takeLast(5)
    }

    private val prefs = context.getSharedPreferences("radios", Context.MODE_PRIVATE)

    /** Les postes connus, le dernier vu en tête. */
    fun all(): List<Known> = prefs.all.mapNotNull { (addr, v) ->
        val s = v as? String ?: return@mapNotNull null
        val f = s.split('\u0001')
        if (f.size < 4) return@mapNotNull null
        Known(addr, f[0].toIntOrNull() ?: 0, f[3], f[2], f[1].toLongOrNull() ?: 0L,
              if (f.size > 4) (f[4].toIntOrNull() ?: 0) else 0)
    }.sortedByDescending { it.seen }

    private fun put(k: Known) {
        prefs.edit().putString(k.address,
            "${k.model}\u0001${k.seen}\u0001${k.name}\u0001${k.label}\u0001${k.forced}").apply()
    }

    /** Un poste a répondu : son modèle est retenu, son étiquette gardée. */
    fun remember(address: String, name: String?, model: Int) {
        if (address.isEmpty()) return
        val old = all().firstOrNull { it.address == address }
        put(Known(address, if (model > 0) model else (old?.model ?: 0),
            old?.label ?: "", name?.takeIf { it.isNotEmpty() } ?: old?.name ?: "",
            System.currentTimeMillis(), old?.forced ?: 0))
    }

    fun rename(address: String, label: String) {
        val old = all().firstOrNull { it.address == address } ?: return
        put(old.copy(label = label.trim().take(24)))
    }

    /**
     * Le modèle de ce poste, imposé à la main : la reconnaissance se trompe
     * quand deux postes différents répondent la même chose (un RM-08 pris
     * pour un RT-950). 0 remet la détection automatique.
     */
    fun force(address: String, model: Int) {
        val old = all().firstOrNull { it.address == address } ?: return
        put(old.copy(forced = if (model in 1..4) model else 0))
    }

    /** Le modèle imposé pour cette adresse, 0 si aucun. */
    fun forcedOf(address: String): Int =
        all().firstOrNull { it.address == address }?.forced ?: 0

    fun forget(address: String) {
        prefs.edit().remove(address).apply()
    }
}
