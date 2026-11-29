package pl.artsoft.rozmowki

/** Przekierowanie zasobów: oryginalny MainActivity.kt (bez zmian) odwołuje się do R.drawable.donate_qr z własnego pakietu. */
object R {
    object drawable {
        val donate_qr: Int get() = pl.artsoft.jimi.R.drawable.donate_qr
    }
}
