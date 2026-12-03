package pl.artsoft.jimi

import android.content.Context
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider

/** Wymagana przez Google Cast SDK konfiguracja: używamy domyślnego odbiornika (umie pokazywać zdjęcia). © Artur Knez */
class CastOptionsProvider : OptionsProvider {
    override fun getCastOptions(c: Context): CastOptions =
        CastOptions.Builder()
            .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
            .build()

    override fun getAdditionalSessionProviders(c: Context): List<SessionProvider>? = null
}
