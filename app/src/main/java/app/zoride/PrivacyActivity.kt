package app.zoride

import android.app.Activity
import android.os.Bundle
import android.widget.TextView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

class PrivacyActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            setPadding(48, 96, 48, 48)
            textSize = 17f
            text = "Az app csak olvassa az aktivitásaidat és az engedélyezett egészségadatokat, és a telefonon tárolja. " +
                "Az időjárás-hőmérséklethez rögzítéskor a kerekített helyed az Open-Meteo szolgáltatáshoz kerül. " +
                "Az aktivitásadatokat nem küldi el. A térképhez az OpenStreetMap vagy az OSM France szerveréről tölt le képeket, ebből a szerver látja, " +
                "melyik környéket nézed. Ha az Órára gombot megnyomod, egy heti összesítés kerül a Garmin órádra."
        })
    }
}
