# Șemineul Dimplex Opti-myst Cassette 400 / 600 – comandă din aplicație

Aplicația pornește și oprește șemineul, schimbă nivelul flăcării (1–6) și volumul sunetului de lemne (fără sunet, 1–6). Telefonul vorbește direct cu șemineul prin **Bluetooth LE**; nu e nevoie de alt aparat, de internet sau de aplicația Dimplex.

![](img/8-semineu.jpg)

## Cu ce modele merge

| Model | Telecomandă | Merge? |
|---|---|---|
| Cassette 400/600 **LED** – CAS400LNH / CAS600LNH | Bluetooth, cu afișaj, flacără F1–F6 și volum | **Da** (protocolul de mai jos) |
| Cassette 400/600 vechi (halogen) | simplă, cu 3 butoane | Nu – nu are Bluetooth |
| Opti-myst Pro, modele cu aplicația *Flame Connect* | altă generație | Nu – alt protocol |

Cum recunoști modelul bun: telecomanda are afișaj și se „împerechează” cu șemineul, iar șemineul are sunet reglabil.

## Folosire

1. Pornește șemineul de la **întrerupătorul lui principal** (se aude un bip).
2. În aplicație apasă fila **🔥 Șemineu** din bara de jos. La prima folosire Android cere permisiunea *Dispozitive din apropiere* (Bluetooth).
3. Aplicația caută șemineul (apare ca `FI####<Dimplex>`), se împerechează singură și îi citește starea. Prima dată durează 10–20 de secunde; stai la câțiva metri de el.
4. **APRINDE / STINGE**, **Flacără 1–6**, **Sunet**.

Flăcările din desenul peretelui urmează starea reală a șemineului.

De știut:
- Șemineul acceptă **o singură legătură Bluetooth**. Cât timp aplicația e conectată, telecomanda lui nu răspunde (arată `NO PROD`). Aplicația eliberează legătura singură la 20 de secunde după ultima comandă.
- Dacă telefonul afișează o fereastră de împerechere, scrie codul din *Setări → Șemineu*.
- La apă puțină șemineul dă două bipuri; aplicația arată un avertisment. Semnalul dispare doar după ce umpli rezervorul și oprești/pornești șemineul de la întrerupătorul principal.

## Setări (administrator)

*Setări → Șemineu*:
- **Comandă șemineul din aplicație** – ascunde sau arată butonul 🔥.
- **Oaspeții pot folosi șemineul** – butonul apare și în modul turist.
- **Caută din nou / Deconectează** – pentru alt șemineu sau când legătura s-a blocat.
- **Cod de împerechere** – implicit `0000` (provizoriu: codul real al șemineului GeoVila nu e încă aflat).

## Detalii tehnice

Dimplex nu publică protocolul acestei generații. Implementarea urmează documentația de inginerie inversă publicată sub licență MIT de Ruben Lammerink: <https://github.com/Lammerink/dimplex-optimyst-ble>.

- Serviciu BLE: `00060000-f8ce-11e4-abf4-0002a5d5c51c`; nume publicat `FI####<Dimplex>`.
- Securitate: *LE legacy pairing* cu cod fix (passkey, MITM). Șemineul nu păstrează cheia, deci împerecherea se reface la fiecare conectare; aplicația răspunde singură la cererea de cod.
- Registre (un octet, adresate după *handle*):

| Handle | Funcție | Valori |
|---|---|---|
| `0x0040` | pornit / oprit; octetul 2 = apă puțină | `00` oprit, `06` pornit |
| `0x0042` | nivelul flăcării | `01`–`06` |
| `0x0076` | volumul sunetului | `00` fără sunet, `01`–`06` |
| `0x0012`, `0x0087` | inițializarea sesiunii, trimisă după împerechere | secvența telecomenzii |

## Ce a fost testat

- **Software:** octeții comenzilor, secvența de inițializare, citirea stării, validarea codului și a adresei, salvarea configurației (test automat); ecranul randat cu codul real.
- **Hardware: NETESTAT.** Legătura Bluetooth nu a putut fi încercată pe un șemineu real. De verificat pe instalație:

| # | Verificare | Rezultat așteptat |
|---|---|---|
| 1 | 🔥 Șemineu, prima dată | „Caut…”, „Împerechere…”, apoi „Conectat” fără fereastră de cod |
| 2 | APRINDE / STINGE | bip, efectul de flacără pornește în circa 30 s / se oprește |
| 3 | Flacără 1 → 6 | intensitatea se schimbă |
| 4 | Sunet 0 → 6 | trosnetul se oprește / crește |
| 5 | 30 s fără comenzi | telecomanda originală merge din nou |
| 6 | A doua conectare | merge fără să ștergi dispozitivul din setările Bluetooth ale telefonului |

Riscuri cunoscute:
- **Codul de împerechere** diferă de la un șemineu la altul: autorul protocolului a găsit `584936` pe unitatea lui. Șemineul GeoVila (FI0190, CAS400LNH) respinge și `584936`, și `0000` (încercate și în fereastra de cod a telefonului), deci are alt cod. Codul se poate afla doar ascultând cum se împerechează telecomanda lui, cu un sniffer Bluetooth (nRF52840 Dongle + Wireshark + crackle; pașii sunt în proiectul de mai sus). Apoi se scrie în *Setări → Șemineu → Cod de împerechere*.
- **Împerecherea pe Android:** dacă pasul 6 eșuează, șterge `FI####<Dimplex>` din *Setări → Conexiuni → Bluetooth* și încearcă din nou; spune-mi ce mesaj apare.
- **Cassette 600:** protocolul a fost descifrat pe modelul 400; modelul 600 din aceeași generație ar trebui să fie identic, dar nu e confirmat.
