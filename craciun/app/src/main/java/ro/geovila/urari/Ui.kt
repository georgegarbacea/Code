package ro.geovila.urari

import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin

private val Fir = Color(0xFF12402F)
private val Paper = Color(0xFFF7F4EC)
private val Ink = Color(0xFF1C2822)
private val Muted = Color(0xFF5B675F)
private val Faded = Color(0xFF8D968F)
private val Berry = Color(0xFFB0222B)
private val Line = Color(0xFFDDD8CA)
private val Bubble = Color(0xFFD9F2CF)
private val Bulbs = listOf(Color(0xFFE5484D), Color(0xFFF2B63C), Color(0xFF6CC28A), Color(0xFF6FA8DC))

@Composable
fun UrariTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = lightColorScheme(
        primary = Fir, onPrimary = Color.White, secondary = Berry, onSecondary = Color.White,
        background = Paper, onBackground = Ink, surface = Paper, onSurface = Ink, onSurfaceVariant = Muted,
        surfaceContainerHigh = Color.White, outline = Color(0xFF8A948D), outlineVariant = Line,
        secondaryContainer = Color(0xFFDCE8DF), onSecondaryContainer = Fir, error = Berry,
    ),
    content = content,
)

private val Tabs = listOf("Mesaj", "Persoane", "Trimite", "Statistică")

@Composable
fun AppRoot(model: AppModel, askContacts: () -> Unit, openChat: (Person) -> Unit) {
    // coming back after Android closed the app in the background: straight to the person in progress
    var tab by rememberSaveable { mutableIntStateOf(if (model.pending != null) 2 else 0) }
    BackHandler(enabled = tab > 0) { tab-- }

    Column(Modifier.fillMaxSize().background(Paper).imePadding()) {
        Header(tab) { tab = it }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> MessageScreen(model) { tab = 1 }
                1 -> PeopleScreen(model, askContacts) { tab = 2 }
                2 -> SendScreen(model, askContacts, openChat) { tab = it }
                else -> StatsScreen(model)
            }
        }
    }
}

@Composable
private fun Header(tab: Int, onTab: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Fir).statusBarsPadding()) {
        Text(
            "Urări de Crăciun", Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp),
            color = Paper, fontFamily = FontFamily.Serif, fontSize = 24.sp,
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Tabs.forEachIndexed { i, title ->
                val on = i == tab
                Column(
                    Modifier.weight(1f).clickable(role = Role.Tab) { onTab(i) }.padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        title, color = if (on) Color.White else Color(0xFFB9CCC1), maxLines = 1,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, fontSize = 14.sp, letterSpacing = 0.sp,
                    )
                    Spacer(Modifier.height(5.dp))
                    Box(Modifier.width(28.dp).height(3.dp).background(if (on) Bulbs[1] else Color.Transparent, RoundedCornerShape(2.dp)))
                }
            }
        }
    }
    StringLights()
}

/** The string of lights hanging under the header. */
@Composable
private fun StringLights() = Canvas(Modifier.fillMaxWidth().height(22.dp)) {
    val swags = 4
    val w = size.width / swags
    fun y(x: Float) = 9.dp.toPx() * sin(Math.PI * ((x % w) / w)).toFloat()
    val wire = Path().apply {
        moveTo(0f, 0f)
        var x = 0f
        while (x < size.width) { lineTo(x, y(x)); x += 4f }
    }
    drawPath(wire, Fir, style = Stroke(1.5.dp.toPx()))
    val count = 16
    repeat(count) { i ->
        val x = size.width * (i + 0.5f) / count
        val c = Bulbs[i % Bulbs.size]
        val center = Offset(x, y(x) + 5.dp.toPx())
        drawCircle(c.copy(alpha = 0.22f), 6.5.dp.toPx(), center)
        drawCircle(c, 3.2.dp.toPx(), center)
    }
}

// ---------------------------------------------------------------- 1. the message

@Composable
private fun MessageScreen(model: AppModel, next: () -> Unit) {
    var field by remember { mutableStateOf(TextFieldValue(model.message, TextRange(model.message.length))) }
    var before by remember { mutableStateOf<String?>(null) }          // what the pasted message replaced
    val context = LocalContext.current
    fun set(v: TextFieldValue) { field = v; if (v.text != model.message) model.editMessage(v.text) }

    WithBottomButton("Alege persoanele", enabled = field.text.isNotBlank(), onClick = next) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Lipește sau scrie mesajul. Unde apare $NAME_TAG, fiecare își vede numele lui.", color = Muted, fontSize = 15.sp)
            Spacer(Modifier.height(12.dp))
            BigButton("Lipește mesajul copiat", Fir) {
                val text = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                    ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                if (text.isNullOrEmpty()) {
                    Toast.makeText(context, "Copiază întâi mesajul, apoi revino aici", Toast.LENGTH_LONG).show()
                } else {
                    before = field.text
                    set(TextFieldValue(text, TextRange(text.length)))
                }
            }
            before?.let { old -> TextButton({ set(TextFieldValue(old, TextRange(old.length))); before = null }) { Text("Înapoi la mesajul dinainte") } }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                field, ::set, Modifier.fillMaxWidth().heightIn(min = 170.dp),
                label = { Text("Mesajul tău") },
                textStyle = TextStyle(fontSize = 17.sp, lineHeight = 24.sp),
                visualTransformation = HighlightName,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = {
                val at = field.selection
                set(TextFieldValue(field.text.replaceRange(at.min, at.max, NAME_TAG), TextRange(at.min + NAME_TAG.length)))
            }) { Text("Inserează numele") }
            if (field.text.isNotBlank() && !hasNameTag(field.text)) {
                Spacer(Modifier.height(8.dp))
                Text("Mesajul nu conține $NAME_TAG, așa că va fi identic pentru toți.", color = Berry, fontSize = 15.sp)
                OutlinedButton({ ("Dragă $NAME_TAG,\n\n" + field.text.trimStart()).let { set(TextFieldValue(it, TextRange(it.length))) } }) {
                    Text("Pune „Dragă $NAME_TAG,” la început")
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                model.signature, model::editSignature, Modifier.fillMaxWidth(), label = { Text("Semnătura de la final") },
                singleLine = true, shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White),
            )
            Spacer(Modifier.height(20.dp))
            val sample = model.current ?: model.chosen.firstOrNull()
            Text("Așa ajunge la ${sample?.displayName ?: "Andrei Popescu"}", color = Muted, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            MessageBubble(model.textFor(sample?.let(model::nameOf) ?: "Andrei"))
            Spacer(Modifier.height(16.dp))
        }
    }
}

private object HighlightName : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val b = AnnotatedString.Builder(text)
        Regex.fromLiteral(NAME_TAG).findAll(text.text).forEach {
            b.addStyle(SpanStyle(color = Berry, fontWeight = FontWeight.Bold), it.range.first, it.range.last + 1)
        }
        return TransformedText(b.toAnnotatedString(), OffsetMapping.Identity)
    }
}

@Composable
private fun MessageBubble(text: String) = Box(Modifier.fillMaxWidth().padding(start = 28.dp), contentAlignment = Alignment.CenterEnd) {
    Text(
        text, Modifier.background(Bubble, RoundedCornerShape(14.dp, 14.dp, 3.dp, 14.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        color = Ink, fontSize = 16.sp, lineHeight = 22.sp,
    )
}

// ---------------------------------------------------------------- 2. the people

private enum class Show(val label: String) { All("Toți"), Chosen("Aleși"), Check("De verificat"), Sent("Trimise") }

@Composable
private fun PeopleScreen(model: AppModel, askContacts: () -> Unit, next: () -> Unit) {
    if (!ContactsReady(model, askContacts)) return

    var search by rememberSaveable { mutableStateOf("") }
    var show by rememberSaveable { mutableStateOf(Show.All) }
    var everyone by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Person?>(null) }

    val onlyWhatsApp = model.anyOnWhatsApp && !everyone
    val base = model.people.filter { !onlyWhatsApp || it.onWhatsApp || it.phone in model.selected || it.phone in model.sent }
    val q = key(search.trim())
    val digits = search.filter { it.isDigit() }.trimStart('0')
    val list = base.filter { p ->
        (when (show) {
            Show.All -> true
            Show.Chosen -> p.phone in model.selected && p.phone !in model.sent
            Show.Check -> p.phone in model.selected && p.phone !in model.sent && model.needsCheck(p)
            Show.Sent -> p.phone in model.sent
        }) && (q.isEmpty() || key(p.displayName).contains(q) || (digits.length >= 3 && p.phone.contains(digits)))
    }
    val toCheck = model.chosen.count(model::needsCheck)
    val count = model.chosen.size

    WithBottomButton(
        if (count == 0) "Alege cel puțin o persoană" else "Continuă cu ${people(count)}",
        enabled = count > 0, onClick = next,
    ) {
        Column {
            OutlinedTextField(
                search, { search = it }, Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                placeholder = { Text("Caută în contacte") }, singleLine = true, shape = RoundedCornerShape(12.dp),
                trailingIcon = if (search.isEmpty()) null else ({ TextButton({ search = "" }) { Text("Șterge") } }),
                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White),
            )
            FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Show.entries.forEach { s ->
                    val n = when (s) { Show.All -> base.size; Show.Chosen -> count; Show.Check -> toCheck; Show.Sent -> base.count { it.phone in model.sent } }
                    FilterChip(show == s, { show = s }, label = { Text("${s.label} $n") })
                }
            }
            LazyColumn(Modifier.weight(1f)) {
                item {
                    val open = list.filter { it.phone !in model.sent }          // the ones already sent stay as they are
                    val allOn = open.isNotEmpty() && open.all { it.phone in model.selected }
                    FlowRow(Modifier.padding(horizontal = 8.dp)) {
                        if (open.isNotEmpty()) TextButton({ model.select(open.map { it.phone }, !allOn) }) {
                            Text(if (allOn) "Debifează toate din listă" else "Bifează toate din listă")
                        }
                        if (model.anyOnWhatsApp) TextButton({ everyone = !everyone }) {
                            Text(if (everyone) "Doar cei cu WhatsApp" else "Arată și fără WhatsApp")
                        }
                    }
                }
                if (list.isEmpty()) item {
                    Text(
                        when {
                            q.isNotEmpty() -> "Niciun contact nu se potrivește."
                            show == Show.Chosen -> "Nu ai ales încă pe nimeni."
                            show == Show.Check -> "Toate numele alese sunt în regulă."
                            show == Show.Sent -> "Nu ai trimis încă niciun mesaj în runda asta."
                            else -> "Nu am găsit contacte cu nume și număr de telefon."
                        },
                        Modifier.fillMaxWidth().padding(32.dp), color = Muted, textAlign = TextAlign.Center,
                    )
                }
                items(list, key = { it.phone }) { p ->
                    if (p.phone in model.sent) SentRow(model, p) else PersonRow(model, p, onToggle = { model.select(listOf(p.phone), p.phone !in model.selected) }, onEdit = { editing = p })
                }
            }
        }
    }
    editing?.let { p -> NamePanel(model, p) { editing = null } }
}

/** Somebody who already got the message: faded and ticked, no longer part of the choice. */
@Composable
private fun SentRow(model: AppModel, p: Person) {
    Row(Modifier.fillMaxWidth().background(Color(0xFFEFECE2)).padding(start = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp), Alignment.Center) { Text("✓", color = Faded, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(p.displayName, color = Faded, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Trimis" + (model.sentAt(p)?.let { " " + timeLabel(it) } ?: ""), color = Faded, fontSize = 13.sp, maxLines = 1)
        }
        TextButton({ model.undoSent(p) }) { Text("Anulează", color = Faded) }
    }
    HorizontalDivider(Modifier.padding(start = 56.dp), color = Line)
}

@Composable
private fun PersonRow(model: AppModel, p: Person, onToggle: () -> Unit, onEdit: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Checkbox, onClick = onToggle).padding(start = 8.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(p.phone in model.selected, { onToggle() })
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(p.displayName, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "+" + p.phone,
                color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        val check = model.needsCheck(p)
        TextButton(onEdit, Modifier.widthIn(max = 150.dp)) {
            Text(
                model.nameOf(p) + if (check) " ?" else "", color = if (check) Berry else Fir,
                fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
    HorizontalDivider(Modifier.padding(start = 56.dp), color = Line)
}

/** Slides over the current screen; part of the page, so it always stays above the keyboard. */
@Composable
private fun NamePanel(model: AppModel, p: Person, close: () -> Unit) {
    var name by remember(p.phone) { mutableStateOf(model.nameOf(p)) }
    BackHandler(onBack = close)
    Box(
        Modifier.fillMaxSize().background(Color(0x8C0B1F17)).clickable(remember { MutableInteractionSource() }, null, onClick = close),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.fillMaxWidth().background(Paper, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .pointerInput(Unit) { detectTapGestures { } }          // taps on the panel do not close it
                .verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp),
        ) {
            Text("Numele din mesaj", fontFamily = FontFamily.Serif, fontSize = 22.sp)
            Text("Contact: ${p.displayName}", color = Muted, fontSize = 15.sp)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                nameWords(p.displayName).map(::tidyCase).distinct().forEach { w -> SuggestionChip({ name = w }, label = { Text(w) }) }
            }
            Spacer(Modifier.height(12.dp))
            BigButton("Salvează", Fir, enabled = name.isNotBlank()) { model.rename(p, name); close() }
            TextButton(close, Modifier.align(Alignment.CenterHorizontally)) { Text("Renunță") }
        }
    }
}

/** Shows what is missing (permission, loading) and returns false until the contacts are there. */
@Composable
private fun ContactsReady(model: AppModel, askContacts: () -> Unit): Boolean {
    when {
        !model.permitted -> Notice(
            "Aplicația are nevoie de contacte",
            "Citește numele și numerele ca să pregătească mesajele. Nu are acces la internet, deci contactele rămân pe telefon.",
            "Permite accesul", askContacts,
        )
        model.people.isEmpty() && model.loadFailed -> Notice("Nu am putut citi contactele", "Încearcă din nou.", "Reîncearcă") { model.refresh() }
        model.people.isEmpty() && model.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        else -> return true
    }
    return false
}

// ---------------------------------------------------------------- 3. sending

@Composable
private fun SendScreen(model: AppModel, askContacts: () -> Unit, openChat: (Person) -> Unit, goTo: (Int) -> Unit) {
    if (!ContactsReady(model, askContacts)) return
    val chosen = model.chosen
    val person = model.current
    val done = model.sent.size
    val skipped = model.skippedCount
    val total = done + chosen.size

    when {
        total == 0 -> return Notice("Nu ai ales pe nimeni", "Bifează întâi persoanele cărora vrei să le scrii.", "Alege persoanele") { goTo(1) }
        model.message.isBlank() -> return Notice("Mesajul e gol", "Scrie întâi mesajul.", "Scrie mesajul") { goTo(0) }
        model.whatsApp == null -> return Notice("WhatsApp nu e instalat", "Instalează WhatsApp pe acest telefon, apoi revino aici.", null) {}
        person == null -> return AllDone(model, done, skipped)
    }

    var editing by remember { mutableStateOf(false) }
    val opened = model.pending == person.phone
    val following = model.queue.firstOrNull { it.phone != person.phone }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(
                "Trimise $done din $total" + if (skipped > 0) " · sărite $skipped" else "",
                color = Muted, fontSize = 15.sp,
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                { (done + skipped).toFloat() / total }, Modifier.fillMaxWidth().height(6.dp),
                color = Berry, trackColor = Line, drawStopIndicator = {},
            )
            Spacer(Modifier.height(20.dp))
            Text(person.displayName, fontFamily = FontFamily.Serif, fontSize = 26.sp, lineHeight = 32.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("+" + person.phone, color = Muted, fontSize = 15.sp)
                TextButton({ editing = true }) { Text("Schimbă numele") }
            }
            if (model.needsCheck(person)) {
                Text("Verifică numele din mesaj: nu sunt sigur că „${model.nameOf(person)}” e prenumele.", color = Berry, fontSize = 15.sp)
                Spacer(Modifier.height(8.dp))
            }
            MessageBubble(model.textFor(person))
            Spacer(Modifier.height(14.dp))
            Text(
                if (opened) "Dacă ai apăsat Trimite în WhatsApp, mergi mai departe."
                else "Se deschide conversația cu textul gata scris. Apeși Trimite în WhatsApp, apoi revii aici cu Înapoi.",
                color = Muted, fontSize = 15.sp,
            )
            if (model.whatsApps.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                model.whatsApps.forEach { pkg ->
                    FilterChip(model.whatsApp == pkg, { model.chooseWhatsApp(pkg) }, label = { Text(if (pkg == WHATSAPP) "WhatsApp" else "WhatsApp Business") })
                }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 10.dp)) {
            if (opened) {
                BigButton(if (following != null) "Trimis. Urmează ${model.nameOf(following)}" else "Trimis. Am terminat", Berry) {
                    model.markSent(person)
                    if (following != null) openChat(following)
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    TextButton({ openChat(person) }) { Text("Deschide din nou") }
                    TextButton({ model.skip(person) }) { Text("Sari peste") }
                }
            } else {
                BigButton("Deschide în WhatsApp", Fir) { openChat(person) }
                TextButton({ model.skip(person) }, Modifier.align(Alignment.CenterHorizontally)) { Text("Sari peste") }
            }
        }
    }
    if (editing) NamePanel(model, person) { editing = false }
}

@Composable
private fun AllDone(model: AppModel, done: Int, skipped: Int) {
    var asking by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Text("Gata!", fontFamily = FontFamily.Serif, fontSize = 34.sp)
        Spacer(Modifier.height(8.dp))
        Text(
            "Ai trimis urarea la ${people(done)}." + if (skipped > 0) " Ai sărit peste ${people(skipped)}." else "",
            color = Muted, fontSize = 17.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        if (skipped > 0) BigButton("Reia-i pe cei săriți", Fir) { model.unskipAll() }
        TextButton({ asking = true }) { Text("Începe o rundă nouă") }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Începi o rundă nouă?", fontSize = 20.sp) },
        text = { Text("Persoanele alese și mesajul rămân, dar nimeni nu mai apare ca trimis. Util, de exemplu, pentru Anul Nou.") },
        confirmButton = { Button({ asking = false; model.startOver() }) { Text("Rundă nouă") } },
        dismissButton = { TextButton({ asking = false }) { Text("Renunță") } },
    )
}

// ---------------------------------------------------------------- 4. how many were sent

@Composable
private fun StatsScreen(model: AppModel) {
    val days = perDay(model.log)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding()) {
        Text("${model.sent.size}", color = Fir, fontFamily = FontFamily.Serif, fontSize = 64.sp, lineHeight = 70.sp)
        Text(if (model.sent.size == 1) "mesaj trimis în runda asta" else "mesaje trimise în runda asta", fontSize = 18.sp)
        Spacer(Modifier.height(20.dp))
        StatLine("Mai ai de trimis", model.queue.size)
        StatLine("Sărite", model.skippedCount)
        StatLine("Total, în toate rundele", model.log.size)
        if (days.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Text("Pe zile", fontFamily = FontFamily.Serif, fontSize = 22.sp)
            Spacer(Modifier.height(4.dp))
            days.forEach { (day, n) -> StatLine(dayLabel(day), n) }
        }
        Spacer(Modifier.height(20.dp))
        Text("Se numără mesajele confirmate de tine cu „Trimis”. Aplicația nu poate vedea în WhatsApp dacă au plecat.", color = Muted, fontSize = 14.sp)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun StatLine(label: String, n: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(1f), fontSize = 17.sp)
        Text("$n", fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
    HorizontalDivider(color = Line)
}

// ---------------------------------------------------------------- shared parts

@Composable
private fun WithBottomButton(label: String, enabled: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) = Column(Modifier.fillMaxSize()) {
    Box(Modifier.weight(1f)) { content() }
    Box(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(top = 8.dp, bottom = 12.dp)) { BigButton(label, Fir, enabled, onClick) }
}

@Composable
private fun BigButton(label: String, color: Color, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = enabled, shape = RoundedCornerShape(14.dp),
    colors = ButtonDefaults.buttonColors(containerColor = color),
) { Text(label, fontSize = 17.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis) }

@Composable
private fun Notice(title: String, body: String, action: String?, onAction: () -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp), Arrangement.Center, Alignment.CenterHorizontally,
) {
    Text(title, fontFamily = FontFamily.Serif, fontSize = 24.sp, lineHeight = 30.sp, textAlign = TextAlign.Center)
    Spacer(Modifier.height(10.dp))
    Text(body, color = Muted, fontSize = 16.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
    if (action != null) {
        Spacer(Modifier.height(22.dp))
        BigButton(action, Fir, onClick = onAction)
    }
}

/** "o persoană", "5 persoane", "20 de persoane" */
internal fun people(n: Int): String = when {
    n == 1 -> "o persoană"
    n == 0 || n % 100 in 1..19 -> "$n persoane"
    else -> "$n de persoane"
}
