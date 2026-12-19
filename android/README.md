# GeoVila Light Studio – Android

Aplicație Android nativă (Kotlin + Jetpack Compose) care controlează direct, prin Wi-Fi și Art-Net, sistemul de iluminat din GeoVila Chalet: cele 12 profile LED WS2811 (controler BanlanX SP801E) și două moving head-uri Fractal Lights SOLORAY 100W (prin convertorul Wi-Fi Eurolite freeDMX AP). Nu are nevoie de calculator, server sau internet.

Versiunea Windows (LumiBeat Studio, în rădăcina repo-ului) rămâne neschimbată. Aplicația Android îi reia algoritmii: analiza audio, efectele, directorul Party, maparea pixelilor și calibrarea.

| Lumini (Party) | Party Studio | DJ – alegerea efectelor | Card QR pentru turiști |
|---|---|---|---|
| ![](docs/img/1-turist-party.jpg) | ![](docs/img/14-party-studio.jpg) | ![](docs/img/9-dj-efecte.jpg) | ![](docs/img/11-card-turisti.jpg) |

## Ce face

- **Un singur motor audio** pentru benzi și proiectoare, cu două surse: **sunetul telefonului** (YouTube, Spotify… preluat direct, ca loopback-ul din aplicația Windows; Android cere acordul o dată la fiecare pornire, iar fiecare aplicație poate refuza preluarea) sau **microfonul** (muzica din cameră, cu zgomotul camerei învățat automat). Analiză: FFT → bass / medii / înalte, BPM, bătăi, kick, build-up, bass drop, liniște. Sunetul e procesat doar în memorie, nu se înregistrează.
- **4 moduri, toate pe muzică:** Chalet (lumină caldă care respiră ușor pe muzică), Lounge (32 de scene care pulsează pe muzică și merg pe ritmul lor în liniște), Party (spectacol automat, Auto DJ sau stil ales), DJ (control manual: efect, paletă, mișcare, culoare, gobo, pad pan/tilt).
- **124 de efecte LED:** cele 39 portate din aplicația Windows (inclusiv cele speciale pentru perete și „Lacrimi”) plus 38 noi – familia **Winamp** (analizorul clasic verde–galben–roșu, Winamp Fire, osciloscop, MilkDrop, VU-metru), artificii, glob disco, caleidoscop, lava lamp, fulgere, ploaie digitală, ninsoare, Crăciun, cer înstelat, lumânări și altele.
- **Nou în 1.8 – 13 efecte:** Build-up & Drop (peretele se umple de jos pe build-up și explodează pe drop), Scara (câte un profil pe bătaie, de la șemineu spre margini), Ping-pong, Lasere, ADN, Culorile notelor, Jar din șemineu, Licurici, Viscol la Moieciu, Tricolor (1 Decembrie), Halloween, Paște și **Revelion**: pe 31 decembrie, cu 10 secunde înainte de miezul nopții (ceasul telefonului), peretele preia singur numărătoarea inversă – câte o cifră mare pe fiecare parte a șemineului – apoi artificii trei minute, indiferent de modul ales (luminile trebuie să fie pornite). Ales de mână în altă zi, rulează o demonstrație. ![](docs/img/15-efecte-noi.jpg)
- **Nou în 1.9 – 27 de efecte și două stiluri Party:** 16 efecte de petrecere (Val de stadion, Coloane de bas, Tablă de șah, Confetti, Cortine de culoare, Șerpi de lumină, Bas jos–înalte sus, Egalizator din mijloc, Ring de dans, Fermoar, Cărămizi, Blocuri de culoare, Gheizere, Radar, Lift, Trasoare), stilul **Relax** 🧘 pentru muzică liniștită (Respirație, Maree, Lampioane, Ecou, Lac liniștit, Apus pe muzică – treceri lente, fără flash la drop, proiectoarele rămân domoale) și stilul **Crăciun** 🎄 pentru colinde (Brad de Crăciun, Ghirlandă de beculețe, Acadea, Clopoței, Ninsoare pe colinde). ![](docs/img/16-efecte-party.jpg)
- **Nou în 1.10 – cinci stiluri Party și 16 efecte cu „glow”:** **La mulți ani** 🎂 (Tort cu lumânări care se sting la drop, Baloane, Artificii de tort, Serpentine), **Glow** 🔮 (Tuburi neon, Sfere de lumină, Bețe luminoase, Lumină UV), **Retro '80** 🕹️ (Apus retro, Linie neon), **Galaxie** 🌌 (Nebuloasă, Planete, Supernovă) și **Ocean adânc** 🐠 (Meduze, Bule de aer, Raze prin apă). Fiecare stil are liste lungi de efecte pe secțiuni, iar efectele noi folosesc un halou moale în jurul luminilor. „La mulți ani” și „Crăciun” nu intră în rotația automată – se aleg de mână. ![](docs/img/17-stiluri-noi.jpg)
- **Nou în 2.0 – Party Studio:** panourile LED și cele două moving head-uri (2 × Fractal Lights SOLORAY 100W, prin Eurolite freeDMX AP, totul pe Wi-Fi) într-un singur sistem, pe același motor și aceeași analiză a muzicii. Șase cartonașe mari: **Relax** (lumină caldă, proiectoare stinse), **Lounge** (mișcări lente, 15–30 %, gobo pe pereți și tavan), **Party** (pe ritm, mișcări în oglindă sau complementare, culori comune, gobo / prismă schimbate la schimbările piesei), **Disco** (mai rapid, prismă și gobo, fără sărituri la întâmplare), **Manual** (fiecare proiector sau amândouă: poziție, viteză, intensitate, culoare, gobo, prismă, focus, inel LED; scene salvate) și **Off**. START / STOP PARTY, BLACKOUT, intensitate generală, viteza efectelor, alegerea paletei, ritmul muzicii, planul camerei cu cele 12 profile și cele două proiectoare, starea conexiunilor. Tehnic, în spatele PIN-ului: test și căutare a convertorului, diagnostic DMX, profile DMX editabile (și pentru Derby / Wash), «Găsește canalele», monitor DMX, poziții salvate, zonă fără lumină, plafon de intensitate, reset protejat. Tabelul de canale al SOLORAY 100W a fost completat în 2.2, din manualul tipărit din cutie. Vezi [docs/ARTNET-DMX.md](docs/ARTNET-DMX.md). ![](docs/img/18-party-studio.jpg)
- **Nou în 2.1 – White X-mas ⛄ și Numere 🔢:** **White X-mas** – bare albe ca la Winamp (bas lângă șemineu, înalte spre margini) în timp ce ninge de sus; fulgii care ating o bară îi fac capacul să sclipească, cei care ajung jos se adună ca zăpadă când muzica e liniștită. Are și un stil Party propriu (alb și gheață, fără rotație automată) și o scenă fără muzică. **Numere în trecere** – cifre mari care apar pe panoul din stânga, trec pe după șemineu și continuă pe cel din dreapta, câte un profil pe optime; la fiecare 16 bătăi (și la drop) peretele trece pe negativ: se aprinde tot, iar cifrele rămân stinse. Numără în sus, iar fiecare al zecelea număr este anul (în decembrie, anul care vine). Intră și în stilurile Club, Festival, Techno, Retro '80 și White X-mas. ![](docs/img/19-white-xmas-numere.jpg)
- **Nou în 2.2 – proiectoarele SOLORAY comandate pe bune:** tabelul celor 13 canale din manualul tipărit (pan / tilt pe 16 biți, viteză, dimmer, stroboscop, 9 culori + alb, 13 modele + deschis, prismă fixă și rotativă, inel LED în 7 culori, macro ținut pe DMX, reset doar din butonul protejat). Instalările făcute cu 2.0 primesc tabelul automat. Manualul nu spune ce culoare este „Color 1…9”, așa că *Setări → Proiectoare → Culorile roții* le arată pe rând pe proiector și le numești dintr-o atingere; până atunci fasciculul rămâne alb, iar culoarea vine din inel. ![](docs/img/20-culorile-rotii.jpg)
- **Nou în 2.3 – stilul „Pe muzică” 🔊 și pornire automată:** un stil Party foarte sensibil la muzică: fiecare lovitură de bas pleacă de la șemineu spre margini (*Puls pe muzică*), toba mare aprinde jumătatea de jos a unui panou, toba mică jumătatea de sus a celuilalt, iar cinelurile sclipesc pe margine (*Tobe pe perete*); celelalte efecte ale stilului sunt tot analizoare și efecte pe bas, iar imaginea se schimbă rar (la 64 de bătăi), ca muzica să se vadă, nu schimbările. Proiectoarele se aprind pe fiecare lovitură și scad între ele, sar în alt loc sau fac „da din cap” pe fiecare bătaie, schimbă culoarea la 4 bătăi și modelul la 8, iar inelul LED pulsează cu basul. Luminile se aprind singure când deschizi aplicația (*Setări → Siguranță → Pornire*), fără să le ia de la alt telefon care le comandă deja. ![](docs/img/21-pe-muzica.jpg)
- **Nou în 2.3.1 – controlerul LED găsit singur și «Verifică totul»:** dacă SP801E primește altă adresă IP de la router (de exemplu după ce a fost trecut pe alt mod în BanlanX și înapoi pe Art-Net), aplicația îl găsește în rețea și trece singură la adresa nouă. În *Setări → Rețea*, butonul **Verifică totul** controlează Wi-Fi-ul, răspunsul controlerului, universurile din BanlanX, benzile, luminozitatea, intensitatea generală, OFF, testele de calibrare uitate și dacă alt telefon comandă luminile; ce se poate repara se repară pe loc, iar restul este explicat.
- **Nou în 2.3.2 – când controlerul răspunde, dar panourile rămân stinse:** aplicația trimite la adresa de la care răspunde controlerul, chiar dacă în răspuns scrie altă adresă (rămasă de dinainte). **Verifică totul** mai testează dacă mesajele trimise direct ajung la controler; dacă nu ajung, pornește singur trimiterea către toată rețeaua. Arată și ce spune controlerul despre el însuși: dacă primește culorile și raportul lui de stare. În *Setări → Rețea* sunt două comutatoare noi, pentru controlere mai pretențioase: **ArtSync după fiecare cadru** și **Trimite către toată rețeaua**.
- **Nou în 2.4.2 – Bare pe muzică** 📊: doar bare simple, fără capace, fără segmente. Fiecare bară e o zonă de sunet: basul lângă șemineu, vocea la mijlocul panoului, cinelele la margini. Înălțimea ei e cât de tare se aude zona în acel moment: urcă în același cadru și coboară în circa 60 ms. Barele au tot curcubeul unul lângă altul, iar curcubeul se rotește după muzică (mai repede când e tare, cu un pas la fiecare lovitură de bas), așa că pe perete trec toate culorile. **Orgă de lumini** dă acum culoarea după ce iese în evidență în muzică: lovitura de bas roșu, vocea verde, cinelele albastru, toate deodată alb.
- **Nou în 2.4.1 – moving head-uri pe podea:** în *Setări → Proiectoare → Unde sunt montate proiectoarele*, butonul **⬆ Așezate pe podea** potrivește toate aparatele dintr-o apăsare. Fasciculul pornește spre tavan și se înclină cel mult 40° în orice parte, așa că rămâne deasupra capetelor. Se rotește larg, ca să acopere tavanul și pereții. **⬇ Agățate sus** pune la loc setările inițiale.
- **Nou în 2.4 – muzica văzută pe frecvențe:** două efecte noi care se mișcă exact cât se mișcă muzica, în același cadru. **Curcubeu pe frecvențe** 🌈 are câte o bară pentru fiecare zonă de sunet: basul roșu lângă șemineu, mediile galben-verzi la mijloc, înaltele albastru-violet la margini, cu un capac alb pe vârful fiecărei bare. **Orgă de lumini** 🎹 (din 2.4.1) lasă cele 12 bare aprinse simplu, nemișcate, și le schimbă doar culoarea: joasele (45–200 Hz) dau roșu, mediile (200 Hz – 2,5 kHz) verde, înaltele (2,5–14 kHz) albastru. Fiecare culoare e cât de tare se aude zona ei în acel moment, citită la fiecare 12 ms; urcă în același cadru și coboară în circa 50 ms. Fiecare zonă se raportează la cel mai tare moment recent al ei, așa că și un fâșâit încet de cinel ajunge la albastru plin. Le găsești în Lounge, în DJ și în stilul Party „Pe muzică”.
- **Nou în 2.3.3 – fără întârzieri:** cadrele pleacă mereu direct la controler. Trimiterea către toată rețeaua din 2.3.2 a fost scoasă: prin Wi-Fi, mesajele către toată rețeaua pleacă încet și panourile rămâneau în urmă. «Verifică totul» oprește și ArtSync, dacă e pornit, pentru că SP801E nu are nevoie de el. Când controlerul primește culorile, dar panourile stau stinse, cauza e de obicei aplicația BanlanX, rămasă conectată la controler: în BanlanX apeși Disconnect, pui modul Art-Net și închizi aplicația.
- **Fără sunet, fără mișcare:** în Party și DJ, cât timp nu e muzică, peretele rămâne pe o lumină slabă, nemișcată, iar proiectoarele se opresc din mișcare; pornesc la loc odată cu muzica. Un indicator de nivel arată pe ecran dacă aplicația aude muzica.
- **Fără muzică:** comutatorul „Fără muzică” (în orice mod) rulează pe ritmul intern al aplicației (60–160 BPM, cu fraze, build-up și drop). Microfonul se deschide doar în modurile care ascultă muzica.
- **Moving head-uri:** 11 programe de mișcare sincronizate pe tempo (simetric, complementar, încrucișat, cercuri, opt, evantai, puls pe bătaie, tur al pozițiilor salvate…), culoare luată din paleta LED-urilor, gobo, prismă, inel LED, intensitate după energie; culoarea și gobo-ul se schimbă pe fraze, nu la fiecare bătaie.
- **Perete animat** cu șemineul și cele 12 profile, desenat din cadrele trimise instalației. Proiectoarele sunt pe alt perete și apar într-un **plan al camerei** (peretele lor se alege din *Setări → Proiectoare*). Funcționează și ca simulator, fără echipamente.
- **Design ca în GeoVila Climate:** sus, pe toată lățimea, peretele animat cu șemineul și numele GeoVila pe o plăcuță mică în colț; dedesubt o bară de stare rotunjită (BPM, efectul, ce se întâmplă); jos o bară de file – 💡 Lumini, 🎯 Studio (Party Studio), 🔥 Șemineu, 🔊 Boxă, ⚙ Setări – cu glisare stânga–dreapta.
- **Fila Studio (Party Studio):** vezi „Nou în 2.0”; pe tabletă ecranul se împarte în două coloane.
- **Ecran simplu:** butoane mari cu pictograme pentru scene, stiluri și lumina caldă, o propoziție care spune ce se întâmplă și un singur buton mare, PORNEȘTE LUMINILE. Imaginea peretelui se micșorează singură când derulezi (o atingere o mărește la loc), iar în DJ pornește mică: efectele stau pe file (Efecte / Culori / Reglaje) și pe categorii (Winamp / Muzică / Speciale / Scene), cu butoane mari pe două coloane. Fonturile mari din setările telefonului sunt plafonate, ca textele să nu se rupă.
- **Șemineul Dimplex Opti-myst Cassette 400/600** (generația cu telecomandă Bluetooth): pornit / oprit, flacără 1–6 și sunet, direct din telefon prin Bluetooth LE. Vezi [docs/SEMINEU.md](docs/SEMINEU.md).
- **Boxă și muzică (🔊):** pe ce boxă iese sunetul (de exemplu soundbar-ul Samsung prin Bluetooth) și alegerea ei, volumul (pe Bluetooth reglează și soundbar-ul, dacă boxa are volum sincronizat), ⏮ ⏯ ⏭ pentru aplicația care cântă și potrivirea luminilor cu întârzierea Bluetooth (automat ~220 ms sau reglată de mână). Setările interne ale soundbar-ului (sursă, mod de sunet) nu sunt accesibile prin Bluetooth.
- **Toate modurile la liber:** oricine are aplicația alege Chalet, Lounge, Party sau DJ, fără autentificare. Doar **⚙ Setări** (rețea, calibrare, proiectoare, siguranță) cere PIN-ul proprietarului. La prima deschidere, un card „Bun venit” explică pașii.
- **Cod QR pentru turiști:** *Setări → Turiști* generează un card de printat sau trimis, cu un QR pentru Wi-Fi-ul cabanei (opțional; parola rămâne doar pe telefon) și un QR care descarcă aplicația de pe GitHub.
- **Un singur telefon la un moment dat:** telefoanele din rețea se văd între ele; cine apasă ultimul PORNEȘTE preia luminile, iar celălalt se oprește fără să stingă camera și vede cine controlează acum.
- **Siguranță:** stroboscop dezactivat implicit, protecție anti-flash, limite de pan/tilt și de intensitate pe fiecare proiector, limită de putere pe LED-uri, butoanele OPREȘTE și STINGE TOT mereu vizibile în timpul spectacolului, blackout trimis la oprire.
- **Fundal:** spectacolul rulează ca foreground service, cu notificare și buton OPREȘTE, după ce apeși PORNEȘTE LUMINILE sau, dacă pornirea automată este activă, imediat ce deschizi aplicația.

## Fișiere

- **APK semnat:** [`download/GeoVila-Light-Studio-Android.apk`](../download/GeoVila-Light-Studio-Android.apk), link direct pentru QR: `https://github.com/georgegarbacea/Code/raw/HEAD/download/GeoVila-Light-Studio-Android.apk`. SHA-256: `a9a2329d7d098adc25f486a729f84503b7b94adaf718ca34cdb9ead883a6b8d4`
- **Documentație:** [docs/ARTNET-DMX.md](docs/ARTNET-DMX.md) (configurare rețea, Art-Net, DMX, proiectoare), [docs/SEMINEU.md](docs/SEMINEU.md) (șemineul prin Bluetooth) și [docs/INSTALARE-SI-TESTARE.md](docs/INSTALARE-SI-TESTARE.md) (instalare pe telefon, teste software și hardware).

## Build

Deschide folderul `android/` în Android Studio, sau din linia de comandă (JDK 17+, Android SDK cu platforma 36):

```bash
./gradlew testDebugUnitTest      # 37 de teste de nucleu + 19 randări de ecrane (build/screens/*.png)
./gradlew assembleDebug          # APK de test
./gradlew assembleRelease        # APK semnat, dacă există keystore.properties
```

Semnarea release citește `android/keystore.properties` (nu se pune în repo):

```properties
storeFile=/cale/geovila-release.jks
storePassword=...
keyAlias=geovila
keyPassword=...
```

## Structura codului

```
app/src/main/java/ro/geovila/lightstudio/
  core/                 Kotlin pur, fără clase Android – rulează identic în teste și în simulator
    Config.kt           configurația (profile, porturi, noduri, profile DMX, siguranță) + import din Windows
    ArtNet.kt           ArtDmx / ArtPoll / ArtPollReply
    Mapper.kt           matrice virtuală → pixeli reali → universuri; zig-zag, ordine RGB, limită de putere, teste
    Audio.kt            FFT, benzi, AGC, onset, BPM, fază bătăi, drop, liniște; piesă demo
    EffectBase.kt, Effects.kt   palete și cele 39 de efecte portate
    EffectsMore.kt      efectele noi (Winamp etc.), scenele fără muzică, ritmul intern
    EffectsSeason.kt    efectele din 1.8 (Build-up & Drop, Lasere, Revelion, Tricolor, Paște…)
    EffectsParty.kt     efectele din 1.9 (party, stilul Relax, stilul Crăciun)
    EffectsStyles.kt    efectele din 1.10 (La mulți ani, Glow, Retro '80, Galaxie, Ocean adânc)
    EffectsWinter.kt    efectele din 2.1 (White X-mas, Numere în trecere)
    EffectsReactive.kt  efectele din 2.3 pentru stilul „Pe muzică” (Puls pe muzică, Tobe pe perete)
    MovingHeads.kt      codare DMX pe profil (pan/tilt, roți, prismă, focus, inel, RGBW), limite, programe de mișcare
    Fireplace.kt        registrele șemineului Opti-myst (protocol)
    ShowEngine.kt       motorul comun LED + proiectoare, directorul Party, calibrarea
  ArtNetLink.kt         socket UDP legat de rețeaua Wi-Fi, descoperire, reconectare
  FireplaceLink.kt      legătura Bluetooth LE cu șemineul (căutare, împerechere, comenzi)
  ShowController.kt     starea spectacolului, firul motorului, microfonul
  ShowService.kt        foreground service
  ui/                   Compose: consola, Party Studio (PartyStudio.kt), setări (Setup.kt, SetupFixtures.kt), asistent de calibrare
app/src/test/           CoreTest (nucleu) și ScreensTest (ecrane randate pe JVM)
```
