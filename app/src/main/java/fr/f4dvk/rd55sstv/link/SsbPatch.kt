package fr.f4dvk.rd55sstv.link

import java.security.MessageDigest

/**
 * Le patch SSB du SI4732, pris dans le firmware Radtel d'origine du poste de
 * l'utilisateur. Il appartient à Silicon Labs : ni l'appli ni les firmwares
 * publiés ne le contiennent, l'appli le cherche dans le fichier choisi et
 * l'envoie au poste.
 *
 * Le fichier peut être l'image déchiffrée ou le fichier de mise à jour
 * d'origine, dont les deux chiffrements sont connus (.binX par blocs de 168
 * octets, .BTF par clé étendue) : ils sont essayés l'un après l'autre. Le
 * patch se reconnaît à sa forme (15 832 octets en lignes de 8, chacune
 * commençant par 0x15 ou 0x16, la première par 0x15) et se vérifie par son
 * empreinte SHA-256, la même pour les postes et les versions connus.
 */
object SsbPatch {
    const val LEN = 15_832
    const val SHA256 = "343076b9e4726056e8db469834f2610e5683095bf19b41674eb5d5bf0fa3dc9f"

    // la partie chiffrée commence au même endroit dans les deux formats
    private const val ENC_OFF = 0x800

    // .binX : à partir de 0x800, par blocs de 168 octets, 56 en clair, 56 XOR
    // "KDHT", 56 XOR "RBGI" (clé indexée par la position modulo 4), sauf 00 et
    // FF et les octets que le XOR rendrait 00 ou FF ; les 10 derniers paquets
    // de 56 octets restent en clair
    private const val TAIL = 10 * 56
    private val K1 = "KDHT".toByteArray()
    private val K2 = "RBGI".toByteArray()

    // .BTF : 1 Ko en clair, le bloc de la clé, puis le reste de l'image, chaque
    // octet XOR la clé étendue (mêmes exceptions 00 et FF)
    private const val KEY_OFF = 0x400
    private const val BLOCK = 0x400

    /** Le patch trouvé dans le fichier, ou null. */
    fun extract(file: ByteArray, len: Int = LEN, sha256: String = SHA256): ByteArray? {
        find(file, len, sha256)?.let { return it }
        if (file.size <= ENC_OFF + len) return null
        find(binxImage(file), len, sha256)?.let { return it }
        return find(btfImage(file), len, sha256)
    }

    /** L'image contenue dans un .binX (le XOR est sa propre réciproque :
     *  la même fonction chiffre une image). */
    fun binxImage(binx: ByteArray): ByteArray {
        val out = binx.copyOf()
        for (i in ENC_OFF until out.size - TAIL) {
            val r = i % 168
            if (r < 56) continue
            val b = out[i].toInt() and 0xFF
            if (b == 0x00 || b == 0xFF) continue
            val x = b xor ((if (r < 112) K1 else K2)[i % 4].toInt() and 0xFF)
            if (x == 0x00 || x == 0xFF) continue
            out[i] = x.toByte()
        }
        return out
    }

    /** L'image contenue dans un .BTF. */
    fun btfImage(btf: ByteArray): ByteArray {
        if (btf.size < KEY_OFF + 16) return btf
        val ek = expand(btf.copyOfRange(KEY_OFF, KEY_OFF + 16))
        val out = btf.copyOf()
        for (i in ENC_OFF until out.size) {
            val b = out[i].toInt() and 0xFF
            if (b == 0x00 || b == 0xFF) continue
            val x = b xor (ek[i % ek.size].toInt() and 0xFF)
            if (x == 0x00 || x == 0xFF) continue
            out[i] = x.toByte()
        }
        return out.copyOfRange(0, BLOCK) + out.copyOfRange(ENC_OFF, out.size)
    }

    /** La clé étendue du .BTF : 8 blocs de 16, chacun tiré du précédent
     *  (octets 0-7 tournés d'un bit à gauche, 8-15 à droite). */
    private fun expand(key: ByteArray): ByteArray {
        val out = ByteArray(128)
        System.arraycopy(key, 0, out, 0, 16)
        for (blk in 1 until 8) for (i in 0 until 16) {
            val p = out[(blk - 1) * 16 + i].toInt() and 0xFF
            out[blk * 16 + i] = (if (i < 8) (p shl 1) or (p ushr 7) else (p ushr 1) or (p shl 7)).toByte()
        }
        return out
    }

    private fun find(img: ByteArray, len: Int, sha256: String): ByteArray? {
        val md = MessageDigest.getInstance("SHA-256")
        var i = 0
        while (i + len <= img.size) {
            if (img[i].toInt() == 0x15 && records(img, i, len)) {
                val p = img.copyOfRange(i, i + len)
                if (hex(md.digest(p)) == sha256) return p
            }
            i++
        }
        return null
    }

    private fun records(b: ByteArray, at: Int, len: Int): Boolean {
        var k = 0
        while (k < len) {
            val c = b[at + k].toInt() and 0xFF
            if (c != 0x15 && c != 0x16) return false
            k += 8
        }
        return true
    }

    private fun hex(d: ByteArray): String = d.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
}
