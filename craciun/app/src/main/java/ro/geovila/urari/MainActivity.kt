package ro.geovila.urari

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import android.graphics.Color as AColor

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    private val askContacts = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        model.refresh()
        // refused for good: Android no longer shows the question, only its settings page can change it
        if (!granted && !shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            Toast.makeText(this, "Alege Permisiuni → Contacte → Permite", Toast.LENGTH_LONG).show()
        }
    }

    private val askSms = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        model.refresh()
        if (!granted && !shouldShowRequestPermissionRationale(Manifest.permission.SEND_SMS)) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            Toast.makeText(this, "Meniul ⋮ → Permite setările restricționate, apoi Permisiuni → SMS → Permite", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            UrariTheme {
                AppRoot(
                    model = model,
                    askContacts = { askContacts.launch(Manifest.permission.READ_CONTACTS) },
                    askSms = { askSms.launch(Manifest.permission.SEND_SMS) },
                    openChat = ::openChat,
                )
            }
        }
    }

    // also picks up contacts edited meanwhile in the phone book
    override fun onStart() { super.onStart(); model.refresh() }

    private fun openChat(p: Person) {
        try {
            startActivity(model.chatIntent(p))
            model.markOpened(p)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Nu am găsit WhatsApp pe telefon", Toast.LENGTH_LONG).show()
        }
    }
}
