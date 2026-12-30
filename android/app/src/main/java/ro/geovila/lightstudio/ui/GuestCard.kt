package ro.geovila.lightstudio.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import ro.geovila.lightstudio.Remote
import ro.geovila.lightstudio.ShowController

/** Where guests download the app (a public file in the project's GitHub repository; it never changes). */
const val DOWNLOAD_URL = "https://github.com/georgegarbacea/Code/raw/HEAD/download/GeoVila-Light-Studio-Android.apk"

private const val REMOTE_CARD = "GeoVila-telecomanda.png"

object GuestCard {
    /** A QR code as a black-on-white bitmap, [px] pixels wide. */
    fun qr(text: String, px: Int): Bitmap {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, px, px,
            mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.CHARACTER_SET to "UTF-8"))
        val pixels = IntArray(m.width * m.height) { i -> if (m.get(i % m.width, i / m.width)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        return Bitmap.createBitmap(pixels, m.width, m.height, Bitmap.Config.ARGB_8888)
    }

    /** The text a phone camera understands as "join this Wi-Fi". */
    fun wifiText(ssid: String, password: String): String {
        fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace(":", "\\:").replace("\"", "\\\"")
        return if (password.isEmpty()) "WIFI:T:nopass;S:${esc(ssid)};;" else "WIFI:T:WPA;S:${esc(ssid)};P:${esc(password)};;"
    }

    /** A printable card (A6-ish, 1240 × 1748 px): Wi-Fi code, app code, three steps. */
    fun card(link: String, ssid: String, password: String, remote: Boolean = false): Bitmap {
        val w = 1240; val h = 1748
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFFFFFFF.toInt())
        val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF10131C.toInt() }
        val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7C5CFF.toInt() }
        val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        fun text(s: String, x: Float, y: Float, size: Float, p: Paint = dark, b: Boolean = false, center: Boolean = false) {
            val t = Paint(p).apply { textSize = size; typeface = if (b) bold else Typeface.DEFAULT; textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT }
            c.drawText(s, x, y, t)
        }
        c.drawRect(RectF(0f, 0f, w.toFloat(), 230f), dark)
        text("GeoVila", 80f, 120f, 92f, Paint(dark).apply { color = 0xFFFFFFFF.toInt() }, b = true)
        text("LIGHT STUDIO  ·  luminile cabanei de pe telefonul tău", 84f, 185f, 36f, Paint(dark).apply { color = 0xFF22D3EE.toInt() }, b = true)

        val hasWifi = ssid.isNotBlank()
        val size = if (hasWifi) 480 else 640
        val top = 300f
        fun block(n: String, title: String, sub: String, payload: String, cx: Float) {
            c.drawBitmap(qr(payload, size), cx - size / 2f, top + 70f, null)
            text("$n  $title", cx, top + 40f, 46f, accent, b = true, center = true)
            text(sub, cx, top + 70f + size + 60f, 32f, center = true)
        }
        if (hasWifi) {
            block("1", "Wi-Fi", ssid.take(28), wifiText(ssid, password), w * 0.27f)
            if (remote) block("2", "Telecomanda", "iPhone și Android", link, w * 0.73f) else block("2", "Aplicația", "Android", link, w * 0.73f)
        } else if (remote) block("", "Telecomanda luminilor", "iPhone și Android, fără instalare", link, w / 2f)
        else block("", "Descarcă aplicația", "pentru telefoane Android", link, w / 2f)

        var y = top + 70f + size + 170f
        text("Cum pornești luminile", 80f, y, 50f, b = true); y += 80f
        val steps = if (remote) listOf(
            if (hasWifi) "Scanează codul Wi-Fi cu camera și conectează-te." else "Conectează telefonul la Wi-Fi-ul cabanei.",
            "Scanează codul telecomenzii. Nu instalezi nimic.",
            "Alege atmosfera. Luminile se schimbă imediat.",
            "Pune muzica pe boxă: luminile dansează pe ea.",
        ) else listOfNotNull(
            if (hasWifi) "Scanează codul Wi-Fi cu camera și conectează-te." else "Conectează telefonul la Wi-Fi-ul cabanei.",
            "Scanează codul aplicației, descarcă fișierul și instalează-l.",
            "Deschide GeoVila, alege un mod și apasă PORNEȘTE LUMINILE.",
            "Pune muzică pe telefon: luminile dansează pe ea.",
        )
        steps.forEachIndexed { i, s ->
            c.drawCircle(108f, y - 14f, 30f, accent)
            text("${i + 1}", 108f, y, 36f, Paint(dark).apply { color = 0xFFFFFFFF.toInt() }, b = true, center = true)
            text(s, 162f, y, 34f); y += 74f
        }
        text(if (remote) "Codul merge numai cât ești conectat la Wi-Fi-ul cabanei." else "Android poate întreba dacă permiți instalarea din browser: alege Permite.", 80f, h - 90f, 28f, Paint(dark).apply { color = 0xFF6B7085.toInt() })
        return bmp
    }

    /** Saves the card to the gallery (Pictures/GeoVila) and returns its address, or null. */
    fun save(ctx: Context, bmp: Bitmap, name: String = "GeoVila-cod-QR-turisti.png"): Uri? = try {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/GeoVila")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        uri?.also { u -> ctx.contentResolver.openOutputStream(u)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    } catch (_: Exception) { null }

    fun share(ctx: Context, uri: Uri) {
        val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, "Trimite cardul pentru turiști").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Settings → Guests: the QR card to print or send to the guests. */
@Composable
fun GuestTab() {
    val ctx = LocalContext.current
    val cfg by ShowController.config.collectAsState()
    val prefs = remember { ctx.getSharedPreferences("guest", Context.MODE_PRIVATE) }
    var ssid by remember { mutableStateOf(prefs.getString("ssid", "") ?: "") }
    var pass by remember { mutableStateOf(prefs.getString("pass", "") ?: "") }
    var msg by remember { mutableStateOf("") }
    val link = cfg.guestLink.ifBlank { DOWNLOAD_URL }
    val card = remember(link, ssid, pass) { GuestCard.card(link, ssid, pass) }
    fun keep() { prefs.edit().putString("ssid", ssid).putString("pass", pass).apply() }

    Panel("Card pentru turiști") {
        Hint("Turiștii scanează codul cu camera, descarcă aplicația și o instalează pe telefonul lor. Toate modurile sunt libere; doar Setările cer PIN-ul. Un singur telefon comandă luminile odată: cine apasă ultimul PORNEȘTE le preia.")
        Image(card.asImageBitmap(), "Card cu cod QR", Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("📤  Trimite", Modifier.weight(1f), brush = C.accentCool, height = 46.dp) {
                val u = GuestCard.save(ctx, card); if (u != null) GuestCard.share(ctx, u) else msg = "Nu am putut pregăti imaginea."
            }
            BigButton("💾  În galerie", Modifier.weight(1f), height = 46.dp) {
                msg = if (GuestCard.save(ctx, card) != null) "Salvat în Galerie → Pictures/GeoVila. De acolo îl poți tipări." else "Nu am putut salva imaginea."
            }
        }
        if (msg.isNotEmpty()) Text(msg, color = C.muted, fontSize = 12.sp)
    }
    Panel("iPhone: telecomandă fără instalare") {
        val url by Remote.url.collectAsState(); val status by ShowController.status.collectAsState(); val starter = rememberStarter(); var said by remember { mutableStateOf("") }
        ToggleRow("Telecomandă în browser", "Turiștii scanează un cod și aleg luminile din Safari sau Chrome", cfg.remote) { on -> ShowController.setRemote(on); if (on) starter.begin() }
        if (cfg.remote) {
            val at = url
            when {
                at != null -> {
                    val pic = remember(at, ssid, pass) { GuestCard.card(at, ssid, pass, remote = true) }
                    Image(pic.asImageBitmap(), "Card cu codul telecomenzii", Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)))
                    Text(at, color = C.cyan, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BigButton("📤  Trimite", Modifier.weight(1f), brush = C.accentCool, height = 46.dp) { val u = GuestCard.save(ctx, pic, REMOTE_CARD); if (u != null) GuestCard.share(ctx, u) else said = "Nu am putut pregăti imaginea." }
                        BigButton("💾  În galerie", Modifier.weight(1f), height = 46.dp) { said = if (GuestCard.save(ctx, pic, REMOTE_CARD) != null) "Salvat în Galerie → Pictures/GeoVila." else "Nu am putut salva imaginea." }
                    }
                    if (said.isNotEmpty()) Text(said, color = C.muted, fontSize = 12.sp)
                }
                !status.live -> { Hint("Pornește luminile de pe acest telefon și apare codul.", warn = true); BigButton("Pornește luminile", Modifier.fillMaxWidth(), brush = C.accentCool, height = 46.dp) { starter.begin() } }
                else -> Hint("Conectează acest telefon la Wi-Fi-ul cabanei și apare codul.", warn = true)
            }
            Hint("Acest telefon rămâne în cabană, cu luminile pornite, aproape de boxă: ascultă muzica prin microfon. Poți stinge ecranul. Dacă primește altă adresă în rețea, codul se schimbă: arată-l din nou de aici.")
        }
    }
    Panel("Wi-Fi-ul cabanei (opțional)") {
        Hint("Pune pe card și un cod care conectează telefonul la Wi-Fi, fără să scrie parola. Numele și parola rămân doar pe acest telefon și nu sunt incluse în aplicația descărcată.")
        TextInput("Nume Wi-Fi", ssid, Modifier.fillMaxWidth()) { ssid = it.take(32); keep() }
        TextInput("Parolă Wi-Fi", pass, Modifier.fillMaxWidth()) { pass = it.take(63); keep() }
    }
    Panel("Linkul de descărcare") {
        TextInput("Adresă", link, Modifier.fillMaxWidth()) { v -> ShowController.editConfig { it.copy(guestLink = v.trim()) } }
        Hint("Implicit: fișierul APK public din proiectul GitHub, actualizat la fiecare versiune nouă. Schimbă-l doar dacă pui aplicația în altă parte.")
    }
}
