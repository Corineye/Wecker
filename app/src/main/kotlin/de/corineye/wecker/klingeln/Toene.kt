package de.corineye.wecker.klingeln

import de.corineye.wecker.R

data class EigenerTon(val kennung: String, val name: String, val datei: Int)

object Toene {
    const val STILL = "still"

    val eigene = listOf(
        EigenerTon("eigen:glocken", "Glocken", R.raw.ton_glocken),
        EigenerTon("eigen:sanft", "Sanft", R.raw.ton_sanft),
        EigenerTon("eigen:holz", "Holzklang", R.raw.ton_holz),
        EigenerTon("eigen:klassisch", "Klassischer Wecker", R.raw.ton_klassisch),
        EigenerTon("eigen:dringend", "Dringend", R.raw.ton_dringend),
    )

    fun datei(kennung: String) = (eigene.firstOrNull { it.kennung == kennung } ?: eigene.first()).datei
}
