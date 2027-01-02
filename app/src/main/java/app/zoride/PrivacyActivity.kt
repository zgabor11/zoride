package app.zoride

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class PrivacyActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            setPadding(48, 96, 48, 48)
            textSize = 17f
            autoLinkMask = android.text.util.Linkify.WEB_URLS
            text = "Az app csak olvassa az aktivitásaidat és az engedélyezett egészségadatokat, és a telefonon tárolja. " +
                "Az időjárás-hőmérséklethez rögzítéskor a kerekített helyed az Open-Meteo szolgáltatáshoz kerül. " +
                "Az aktivitásadatokat nem küldi el. A térképhez az OpenStreetMap vagy az OSM France szerveréről tölt le képeket, ebből a szerver látja, " +
                "melyik környéket nézed. Ha az Órára gombot megnyomod, egy heti összesítés kerül a Garmin órádra. " +
                "Ha saját kulccsal az AI edzőt kéred, edzés- és alvásszámok mennek az Anthropichoz.\n\n" +
                "Privacy policy / tájékoztató: https://github.com/zgabor11/zoride/blob/main/PRIVACY.md"
        })
    }
}
