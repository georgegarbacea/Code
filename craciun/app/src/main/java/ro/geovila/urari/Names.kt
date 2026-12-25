package ro.geovila.urari

import java.text.Normalizer

/** The place in the message where each person's name goes. */
const val NAME_TAG = "{nume}"
private val NAME_TAG_RE = Regex("""\{\s*nume\s*\}""", RegexOption.IGNORE_CASE)

fun renderMessage(template: String, name: String): String =
    NAME_TAG_RE.replace(template) { name }.trim()

private val PS_LINE = Regex("""(?m)^\s*P\.?\s?S\.?\s?[:.\-–]?\s""", RegexOption.IGNORE_CASE)

/** Puts the sender's name under the message (above a PS, if there is one), unless the message already ends with it ("George" is enough). */
fun sign(text: String, signature: String, gap: String = "\n\n"): String {
    val name = signature.trim()
    if (name.isEmpty() || text.isBlank()) return text
    val ps = PS_LINE.findAll(text).lastOrNull()?.range?.first ?: 0
    if (ps > 0 && text.take(ps).isNotBlank()) return sign(text.take(ps).trimEnd(), name, gap) + gap + text.drop(ps).trim()
    val lastLine = nameWords(text.trim().lines().last()).map(::key)
    val signed = lastLine.isNotEmpty() && nameWords(name).map(::key).containsAll(lastLine)
    return if (signed || key(text.trim()).endsWith(key(name))) text else text.trimEnd() + gap + name
}

/** Takes out a {nume} left alone on the last line, where the sender's own name was meant to be. */
fun dropTrailingTag(template: String): String {
    val lines = template.trimEnd().lines()
    val rest = lines.dropLast(1).joinToString("\n").trimEnd()
    return if (NAME_TAG_RE.matches(lines.last().trim()) && hasNameTag(rest)) rest else template
}

/** For contacts without a real first name: "{nume}, Sarbatori fericite" becomes "Sarbatori fericite". */
fun renderWithoutName(template: String): String =
    Regex("""(\bDrag[ăa]\s+)?\{\s*nume\s*\}[ \t]*[,!]?\s*""", RegexOption.IGNORE_CASE).replace(template, "")
        .trim().replaceFirstChar { it.uppercase() }

fun hasNameTag(template: String) = NAME_TAG_RE.containsMatchIn(template)

/** [sure] is false when the name should be checked by the user before sending. */
data class NameGuess(val name: String, val sure: Boolean)

/**
 * The first name out of a contact. Many contacts are saved "Popescu Ion", in capitals or with a title or a
 * job next to the name, so a word that is a common first name wins over the plain first word.
 */
fun guessFirstName(displayName: String, givenName: String?): NameGuess {
    val given = nameWords(givenName.orEmpty())
    val all = nameWords(displayName)
    val known = all.filter { isFirstName(it) }.distinctBy { key(it) }

    val pick = given.firstOrNull { isFirstName(it) } ?: known.firstOrNull()
    if (pick != null) {
        // "Radu Maria", "Marin Ion": the first word may just as well be the family name
        val ambiguous = known.size > 1 && key(pick) in ALSO_FAMILY_NAMES
        return NameGuess(tidyCase(pick), !ambiguous)
    }
    val fallback = given.firstOrNull() ?: all.firstOrNull() ?: displayName.trim()
    return NameGuess(tidyCase(fallback), false)
}

/** The words the user can choose from when the guess is wrong. */
fun nameWords(s: String): List<String> =
    s.split(Regex("""[^\p{L}\p{M}'’-]+"""))
        .map { it.trim('-', '\'', '’') }
        .filter { w -> w.count { it.isLetter() } > 1 && key(w) !in TITLES }

fun tidyCase(w: String): String {
    val letters = w.filter { it.isLetter() }
    val oneCase = letters.length > 1 && (letters.all { it.isUpperCase() } || letters.all { it.isLowerCase() })
    if (!oneCase) return w
    return w.lowercase().split("-").joinToString("-") { p -> p.replaceFirstChar { it.uppercase() } }
}

/** Lower case, without diacritics: for searching and comparing. */
fun key(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("""\p{M}+"""), "").lowercase()

private fun isFirstName(w: String): Boolean = key(w).let { k -> k in FIRST_NAMES || k.substringBefore('-') in FIRST_NAMES }

private fun words(s: String) = s.split(Regex("""\s+""")).filter { it.isNotEmpty() }.toSet()

private val TITLES = words(
    "dl dna dra d-l d-na d-ra dnul domnul doamna domnisoara dr doctor ing inginer av avocat prof profesor profesoara not notar arh ec pr parintele"
)

private val ALSO_FAMILY_NAMES = words(
    """ion marin radu stan dumitru toma matei sava dima oprea manole grigore ene vasile gheorghe george constantin stefan
    nicolae tudor florea ilie ioan pavel petre lazar simion stoica dan david barbu avram anton andrei iordache neagu
    roman sandu serban costin mircea bogdan mihai luca marcu iancu filip damian costea zamfir gavrila moise bucur dobre
    alexandru albert daniel iacob ignat paul victor traian ursu manea voicu mihail"""
)

private val FIRST_NAMES = words(
    """ada adela adelina adina adnana adrian adriana agata aida alberta alberto albert alec alecsandra alecu alex alexa alexandra
    alexandrina alexandru alexia alin alina alis alice amalia amelia ana anabela anamaria anastasia anca anda andra andrada
    andreas andreea andreia andrei angela angelica angelo anghel anisia anita anne anna antoaneta anton antonela antonia antonio
    antoniu ariana arina aurel aurelia aurelian aurica aurora avram axinte barbara barbu beatrice bebe beniamin bianca bogdan
    bogdana brandusa bucur camelia camil carina carla carmen carmina carol carolina casandra catalin catalina caterina catrinel
    cecilia cezar cezara christian cipi ciprian claudia claudiu codrin codrina codrut codruta constanta constantin constantina
    corina cornel cornelia corneliu corvin cosmin cosmina costel costica costin costinel crenguta crin crina cristi cristian
    cristiana cristina dacian damian dan dana daniel daniela danut danuta daria darius david debora delia denis denisa diana
    didi dima dinu doina doinita dominic dominica dora dorel doriana dorin dorina doru dragos draga dumitra dumitrita dumitru
    ecaterina edi edith eduard eduarda elena eleonora elisa elisabeta eliza elvira emanuel emanuela emil emilia emilian ema emma
    ene erica eric erik ernest estera eugen eugenia eusebiu eva eveline evelina fabian felicia felix filip filofteia flavia
    flavius floare florea florentin florentina florian florica florin florina francesca francisc gabi gabriel gabriela gavril
    gavrila gelu geo geanina george georgeta georgiana geta gheorghe gheorghita ghita gianina gica gicu gigi gina giorgiana
    giulia gratiela grigore haralambie henrieta horatiu horia iacob ianis iasmina ica ieronim ignat ilarie ildiko ileana ilie
    ilinca ina ingrid ioan ioana ion ionel ionela ionica ionut iosif irina iris isabela isabella iulia iulian iuliana iuliu iustin
    iustina ivan ivona izabela jana janina jean jeni jenica john julia karina katia larisa laura laurentiu lavinia lazar leon
    leonard leonid leontina lia lidia ligia lili liliana lilian lina liviu livia loredana lorena lorin luca lucia lucian luciana
    lucica lucretia ludmila ludovic luiza luminita madalin madalina magda magdalena maia malina manole manuela mara marcel marcela
    marcu margareta maria marian mariana maricel maricica marilena marin marina marinela marinica mario marioara marius mariuca
    marta martin matei matteo maxim maya medeea melania melisa mia michael michaela mihaela mihai mihail mihaita mihnea miha
    mina miorita mira mirabela mirana mircea mirel mirela miron miruna mitica mitica mitrut moise monica mugur mugurel nadia narcis
    narcisa nata natalia natasa nela nelu neculai nichita nicoara nicolae nicoleta nicu nicusor nina noemi nora norbert norica
    norman oana octavian octavia ofelia olga olimpia olivia olivian oltea ovidiu oxana pamfil panait parascheva patricia patrick
    paul paula paulina pavel petra petre petrica petronela petru petruta philip pompiliu rada radu raluca ramona rares raul rebeca
    remus renata rica robert roberta roberto robi rodica romeo romica romina romulus roxana roza rozalia ruben ruxandra sabin
    sabina sabrina samuel sanda sandel sandra sandu sara sava sebastian selena septimiu serafim serban sergiu sever severin
    sidonia silvana silvia silviu simina simion simon simona smaranda sofia sonia sorana sorin sorina stan stana stanca stefan
    stefana stefania stela stelian steliana steluta stoica suzana svetlana tamara tania tatiana teo teodor teodora teofil
    theodor theodora tiberiu timea tina titus toader toma tomas traian tudor tudora tudorel tudorita valentin valentina valer
    valeria valeriu vali vanessa vasile vasilica veronica veta victor victoria victorita viola violeta violet viorel viorela
    viorica virgil virginia virgiliu vlad vladimir vladut voicu voichita xenia yasmina zamfir zamfira zaharia zina zoe
    anne-marie bob brian carlos charles chris christina christine dave elizabeth emily eva frank hans heinz helga henry
    ivo jack jacob james jan jennifer jessica joe johan jose joseph karl kate kevin klaus lisa louis luis marc marco margaret
    mark mary matthias mike nick nicolas nicole oliver oscar peter pierre rachel richard sam sarah stephen steve susan thomas
    tim tom tony wolfgang attila csaba erzsebet ferenc gabor gyorgy imre istvan janos jozsef laszlo levente sandor tibor zoltan zsolt"""
)
