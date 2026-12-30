# Instalare și testare pe telefon

Țintă: Samsung Galaxy S25 Ultra (Android 15 / 16). Aplicația merge pe orice telefon cu Android 8.0 sau mai nou.

## 1. Instalare

1. Copiază `GeoVila-Light-Studio-Android.apk` pe telefon (cablu USB, Drive, e-mail).
2. Deschide fișierul din **Fișierele mele**. La prima instalare Android cere permisiunea *Instalare aplicații necunoscute* pentru aplicația din care îl deschizi: acord-o.
3. Dacă **Play Protect** întreabă, alege *Instalează oricum* (aplicația nu e publicată în Google Play).
4. Dacă apare *Auto Blocker* (Samsung) și blochează instalarea: *Setări → Securitate și confidențialitate → Auto Blocker → Dezactivat*, instalezi, apoi îl poți reactiva.

Actualizările se instalează peste aplicația existentă doar dacă sunt semnate cu aceeași cheie (`geovila-release.jks`). Păstrează cheia și parola.

## 2. Prima pornire

1. Aplicația pornește în **previzualizare**, cu un card „Bun venit” care explică pașii: peretele animat arată efectele, dar nu se trimite nimic. Toate modurile sunt disponibile oricui, fără autentificare.
2. Apasă **PORNEȘTE LUMINILE**. Android cere permisiunile *Dispozitive din apropiere* și *Notificări*, iar pentru sunetul telefonului (implicit) acordul de preluare a sunetului. *Microfonul* e cerut doar dacă alegi sursa „Din cameră”.
3. Fila **⚙ Setări** din bara de jos cere PIN-ul proprietarului (setat la build, din `keystore.properties`; se poate schimba din *Setări → Siguranță*). Când pleci din Setări (altă filă sau glisare) se închid, iar data viitoare se cere din nou PIN-ul.
4. *Setări → Rețea*: verifică IP-ul controlerului LED și completează convertorul DMX.
5. *Setări → Benzi LED*: importă configurația din Windows sau rulează asistentul de calibrare.
6. *Setări → Proiectoare*: numește culorile roții (*Culorile roții*) și calibrează unghiurile (vezi [ARTNET-DMX.md](ARTNET-DMX.md)). Pe afișajul proiectoarelor: A001 / A014, 13CH, mod DMX.

## 3. Ce a fost testat și ce nu

### Teste software – făcute, fără echipamente

Rulate la build (`./gradlew testDebugUnitTest`), toate trec:

| Test | Ce verifică |
|---|---|
| Mapare implicită | 4 porturi × 84 pixeli, universuri 1–2, 3–4, 5–6, 7–8, ca în Windows |
| Zig-zag | pixelul de sus al unui profil cablat ↓ ajunge primul în lanț; jos = rândul 0 |
| Ordine culori, limită de putere | GRB; scalare la depășirea limitei în wați |
| Pachete Art-Net | antet ArtDmx / ArtPoll; pachet trimis și recepționat prin UDP local (530 octeți) |
| Răspunsuri SP801E | grupurile de câte 4 universuri sunt păstrate și unite |
| Analiză audio | 124 BPM pe piesa demo (±2,5), bătăi, bass drop, liniște |
| Efecte | toate cele 64 dau cadre valide la 28 și la 84 de pixeli; id-uri unice, palete existente, stilurile Party folosesc doar efecte existente |
| Spectacol Party | LED-uri și proiectoare din același semnal: ≥6 efecte, ≥3 programe de mișcare, drop, standby |
| Limite proiectoare | pan/tilt rămân în fereastra calibrată; fără strobe când e dezactivat; dimmer plafonat |
| Scene fără muzică | fiecare dintre cele 24 de scene luminează cu microfonul închis; rotația automată trece prin mai multe scene |
| Party fără muzică | pe ritmul intern: ≥6 efecte, toate secțiunile (calm, peak, drop), ≥3 programe de mișcare; stilul Winamp folosește doar familia Winamp |
| Șemineu | octeții comenzilor (pornit, flacără, sunet), inițializarea sesiunii, citirea stării, codul de împerechere |
| Blackout | toate universurile pe zero; dimmer 0 și shutter închis |
| Calibrare | asistentul produce ordinea și sensul corecte |
| Import Windows | preia maparea din `config.json`; export/import JSON identic |
| Ecrane (8) | consola turist și admin, Chalet, scenele Lounge, Party fără muzică, șemineu, setări, calibrare – randate cu codul real al aplicației |

În plus: APK-ul release a fost construit, semnat (schema v2) și verificat cu `apksigner`.

### Teste hardware – NEFĂCUTE (de făcut pe instalație)

Aplicația **nu a rulat încă pe un telefon** și nu a trimis nimic către echipamentele reale. Emulatorul Android nu a putut fi pornit în mediul de build. Rămân de verificat pe S25 Ultra:

| # | Verificare | Rezultat așteptat |
|---|---|---|
| 1 | Instalare și pornire | aplicația se deschide, peretele animat se mișcă |
| 2 | PORNEȘTE LUMINILE + permisiuni | apare notificarea „Spectacolul de lumini rulează”; textul de stare devine „Luminile merg…” |
| 3 | Legătura cu SP801E | textul de stare nu mai arată „controlerul LED nu răspunde” (răspuns ArtPoll) |
| 4 | Chalet | toate profilele alb cald; cursorul de luminozitate funcționează |
| 5 | Test *Porturi* | profilele 1–3 roșu, 4–6 verde, 7–9 albastru, 10–12 alb |
| 6 | Test *Direcție* | roșu jos, albastru sus, punct alb care urcă pe toate profilele |
| 7 | Party cu muzică | Android cere microfonul; apare BPM-ul; efectele urmează ritmul; pe perete arată ca pe ecran |
| 7a | Lounge și Party „Fără muzică” | scenele și spectacolul merg în liniște, fără cererea de microfon |
| 8 | Ecran stins 5 minute | spectacolul continuă |
| 9 | OPREȘTE și STINGE TOT | LED-urile se sting imediat |
| 10 | Convertor freeDMX AP | *Setări → Rețea → Testează conexiunea* îl găsește; în Party Studio punctul «Convertor DMX» e verde |
| 11 | *Găsește canalele* și *Culorile roții* | fiecare canal face ce scrie în manualul tipărit; cele 9 culori ale roții au primit un nume |
| 12 | *Arată centrul / limitele* | capetele rămân în zona setată |
| 13 | Party cu proiectoare | mișcare pe tempo, culori potrivite cu LED-urile, simetrie stânga–dreapta |
| 14 | Wi-Fi oprit 20 s, apoi pornit | apare mesajul de reconectare; spectacolul revine singur |
| 15 | Șemineul prin Bluetooth | cele 6 verificări din [SEMINEU.md](SEMINEU.md) |

Riscuri cunoscute, de urmărit la test:
- **Microfonul:** față de aplicația Windows (care ascultă direct sunetul PC-ului), microfonul aude și vocile și zgomotul camerei. BPM-ul poate fi mai puțin stabil. Reglaje: *Sensibilitate microfon* și *Prag de zgomot*.
- **Profilul SOLORAY 100W** este luat din manualul tipărit (13 canale) și verificat prin teste automate, dar nu a fost încă încercat pe proiectoarele reale; culorile 1–9 ale roții trebuie numite la montaj (pasul 11).
- **Rata prin Wi-Fi:** implicit 30 de cadre pe secundă pentru fiecare echipament. Dacă SP801E se blochează, coboară FPS-ul la 20–25 în *Setări → Rețea*.
- **Economisirea bateriei (Samsung):** dacă spectacolul se oprește cu ecranul stins, scoate aplicația din optimizare: *Setări → Aplicații → GeoVila Light Studio → Baterie → Nerestricționat*.

## 4. Testare fără echipamente (simulator)

- Până apeși PORNEȘTE LUMINILE, aplicația e în previzualizare: tot ce vezi pe perete e calculat de același motor care ar trimite către instalație. Modurile pe muzică sunt arătate pe ritmul intern.
- *Setări → Siguranță → Simulare audio (piesă demo)* pornește o piesă house internă de 124 BPM (cu build-up, drop-uri și pauză), ca să vezi modul Party fără muzică și fără microfon.
- Testele *Porturi*, *Direcție* și asistentul de calibrare se văd și în simulator.

## 5. Utilizare de zi cu zi

- **Șemineul:** fila 🔥 Șemineu din bara de jos – aprinde / stinge, flacără, sunet (vezi [SEMINEU.md](SEMINEU.md)).
- **Oricine are aplicația:** Chalet, Lounge, Party și DJ, reglajele, boxa (🔊), șemineul (🔥, dacă e activat), PORNEȘTE / OPREȘTE, STINGE.
- **Proprietarul:** *Setări* (cu PIN) – rețea, benzi LED, proiectoare, siguranță și **Turiști**, unde se generează cardul cu coduri QR (Wi-Fi + descărcarea aplicației) de printat sau trimis.
- **Turiștii** scanează QR-ul, descarcă APK-ul de pe GitHub și îl instalează (Android cere o dată „Permite instalarea din această sursă”). Pe iPhone aplicația nu se instalează: turiștii folosesc telecomanda din browser.
- **Telecomanda pentru iPhone:** un telefon sau o tabletă cu Android rămâne în cabană, lângă boxă, cu luminile pornite. În *Setări → Turiști* pornești *Telecomandă în browser* și arăți codul QR. Adresa aparatului se poate schimba după o repornire a routerului; pentru un card tipărit, rezervă-i adresa în router.
- **Un singur telefon controlează luminile:** ultimul care apasă PORNEȘTE preia controlul; celălalt se oprește fără să stingă camera și vede cine controlează.
- **Stroboscopul** apare doar dacă îl permiți din *Setări → Siguranță* și se activează separat, cu avertisment. La repornirea aplicației e din nou oprit.
