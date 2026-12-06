# Instalare și testare pe telefon

Țintă: Samsung Galaxy S25 Ultra (Android 15 / 16). Aplicația merge pe orice telefon cu Android 8.0 sau mai nou.

## 1. Instalare

1. Copiază `GeoVila-Light-Studio-Android.apk` pe telefon (cablu USB, Drive, e-mail).
2. Deschide fișierul din **Fișierele mele**. La prima instalare Android cere permisiunea *Instalare aplicații necunoscute* pentru aplicația din care îl deschizi: acord-o.
3. Dacă **Play Protect** întreabă, alege *Instalează oricum* (aplicația nu e publicată în Google Play).
4. Dacă apare *Auto Blocker* (Samsung) și blochează instalarea: *Setări → Securitate și confidențialitate → Auto Blocker → Dezactivat*, instalezi, apoi îl poți reactiva.

Actualizările se instalează peste aplicația existentă doar dacă sunt semnate cu aceeași cheie (`geovila-release.jks`). Păstrează cheia și parola.

## 2. Prima pornire

1. Aplicația pornește în **mod turist**, în **simulator**: peretele animat arată efectele, dar nu se trimite nimic.
2. Apasă **START**. Android cere trei permisiuni: *Microfon*, *Dispozitive din apropiere* și *Notificări*. Acordă-le.
3. Lacătul din dreapta sus deschide **modul administrator**. PIN implicit: **1234**. Schimbă-l din *Setări → Siguranță*.
4. *Setări → Rețea*: verifică IP-ul controlerului LED și completează convertorul DMX.
5. *Setări → Benzi LED*: importă configurația din Windows sau rulează asistentul de calibrare.
6. *Setări → Proiectoare*: verifică profilul DMX și calibrează unghiurile (vezi [ARTNET-DMX.md](ARTNET-DMX.md)).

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
| Efecte | toate cele 39 dau cadre valide la 28 și la 84 de pixeli |
| Spectacol Party | LED-uri și proiectoare din același semnal: ≥6 efecte, ≥3 programe de mișcare, drop, standby |
| Limite proiectoare | pan/tilt rămân în fereastra calibrată; fără strobe când e dezactivat; dimmer plafonat |
| Blackout | toate universurile pe zero; dimmer 0 și shutter închis |
| Calibrare | asistentul produce ordinea și sensul corecte |
| Import Windows | preia maparea din `config.json`; export/import JSON identic |
| Ecrane (5) | consola turist și admin, Chalet, setări, calibrare – randate cu codul real al aplicației |

În plus: APK-ul release a fost construit, semnat (schema v2) și verificat cu `apksigner`.

### Teste hardware – NEFĂCUTE (de făcut pe instalație)

Aplicația **nu a rulat încă pe un telefon** și nu a trimis nimic către echipamentele reale. Emulatorul Android nu a putut fi pornit în mediul de build. Rămân de verificat pe S25 Ultra:

| # | Verificare | Rezultat așteptat |
|---|---|---|
| 1 | Instalare și pornire | aplicația se deschide, peretele animat se mișcă |
| 2 | START + permisiuni | apare notificarea „Spectacolul de lumini rulează”; chip-ul devine LIVE |
| 3 | Legătura cu SP801E | chip-ul **LED** devine verde (răspuns ArtPoll) |
| 4 | Chalet | toate profilele alb cald; cursorul de luminozitate funcționează |
| 5 | Test *Porturi* | profilele 1–3 roșu, 4–6 verde, 7–9 albastru, 10–12 alb |
| 6 | Test *Direcție* | roșu jos, albastru sus, punct alb care urcă pe toate profilele |
| 7 | Party cu muzică | apare BPM-ul; efectele urmează ritmul; pe perete arată ca în simulator |
| 8 | Ecran stins 5 minute | spectacolul continuă |
| 9 | STOP și BLACKOUT | LED-urile se sting imediat |
| 10 | Convertor DMX | chip-ul **DMX** verde (dacă răspunde la ArtPoll) |
| 11 | *Test canale DMX* | fiecare canal face ce scrie în manual; corectezi profilul |
| 12 | *Arată centrul / limitele* | capetele rămân în zona setată |
| 13 | Party cu proiectoare | mișcare pe tempo, culori potrivite cu LED-urile, simetrie stânga–dreapta |
| 14 | Wi-Fi oprit 20 s, apoi pornit | apare mesajul de reconectare; spectacolul revine singur |

Riscuri cunoscute, de urmărit la test:
- **Microfonul:** față de aplicația Windows (care ascultă direct sunetul PC-ului), microfonul aude și vocile și zgomotul camerei. BPM-ul poate fi mai puțin stabil. Reglaje: *Sensibilitate microfon* și *Prag de zgomot*.
- **Profilul Panther 40** e un șablon neverificat (pasul 11).
- **Rata prin Wi-Fi:** implicit 30 de cadre pe secundă pentru fiecare echipament. Dacă SP801E se blochează, coboară FPS-ul la 20–25 în *Setări → Rețea*.
- **Economisirea bateriei (Samsung):** dacă spectacolul se oprește cu ecranul stins, scoate aplicația din optimizare: *Setări → Aplicații → GeoVila Light Studio → Baterie → Nerestricționat*.

## 4. Testare fără echipamente (simulator)

- Fără START, aplicația e în simulator: tot ce vezi pe perete e calculat de același motor care ar trimite către instalație.
- *Setări → Siguranță → Simulare audio (piesă demo)* pornește o piesă house internă de 124 BPM (cu build-up, drop-uri și pauză), ca să vezi modul Party fără muzică și fără microfon.
- Testele *Porturi*, *Direcție* și asistentul de calibrare se văd și în simulator.

## 5. Utilizare de zi cu zi

- **Oaspeți (mod turist):** Chalet / Lounge / Party, luminozitate, START / STOP, BLACKOUT.
- **Administrator:** în plus modul DJ, reglajele fine și *Setări*. Lacătul închide la loc modul administrator.
- **Stroboscopul** apare doar dacă îl permiți din *Setări → Siguranță* și se activează separat, cu avertisment. La repornirea aplicației e din nou oprit.
