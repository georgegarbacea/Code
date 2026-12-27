# Super Sync 2.0 – raport de performanță (4.1.0)

**Cum s-a măsurat.** Șaptesprezece piese de laborator, cu bătăi, tobe și dropuri știute dinainte, au trecut prin analizorul de sunet și prin motorul
de lumini adevărat, cadru cu cadru (60 pe secundă), până la culorile fiecărui pixel și la octeții DMX. Se compară momentul în care lumina *pleacă* cu
momentul adevărat al loviturii. Tabelul e scris de testul `SuperSync2Test` în `docs/RAPORT-SUPER-SYNC-2.tabel.md`; se reface cu `WRITE_DOCS=1 ./gradlew testDebugUnitTest --tests '*SuperSync2Test*'`.

**Ce nu s-a măsurat:** nimic pe panourile, capetele, routerul sau telefonul din cabană. Vezi partea a treia.

## 1. Măsurat în laborator

| Piesa de laborator | Bătăi găsite | Tobe găsite | Dropuri | Lumina panourilor față de lovitură | Lumina capetelor | Fulgerări pe secundă, perete / cap | Efecte | Mișcări | Repetiție | Viteza cea mai mare pan / tilt (°/s) | Mișcare medie (°/s) | Un cadru |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| club 126.0 | 100 % | 99 % | 2 din 2 | 33 ms (-31) | 33 ms | 3 / 3 | 15 | 12 | 16 | 255 / 132 | 25 | 1.4 ms |
| drum and bass 174 | 61 % | 87 % | 2 din 2 | 36 ms (+30) | 28 ms | 3 / 3 | 10 | 11 | 9 | 319 / 113 | 33 | 1.5 ms |
| slow ballad 72 | 100 % | 100 % | 0 din 0 | 33 ms (+33) | 16 ms | 2 / 3 | 8 | 9 | 17 | 257 / 154 | 15 | 1.0 ms |
| fast 150 | 100 % | 98 % | 0 din 0 | 33 ms (-33) | 33 ms | 3 / 3 | 10 | 10 | 16 | 307 / 132 | 42 | 1.5 ms |
| strong bass 100 | 100 % | 100 % | 0 din 0 | 33 ms (-17) | 33 ms | 3 / 3 | 6 | 7 | 17 | 274 / 105 | 28 | 1.3 ms |
| weak bass 110 | 100 % | 100 % | 0 din 0 | 31 ms (-30) | 31 ms | 3 / 3 | 7 | 7 | 11 | 297 / 131 | 51 | 1.5 ms |
| tempo change | 91 % | 98 % | 0 din 0 | 33 ms (-17) | 31 ms | 3 / 3 | 8 | 8 | 18 | 272 / 103 | 30 | 1.7 ms |
| pauses | 98 % | 98 % | 0 din 0 | 26 ms (-25) | 26 ms | 3 / 3 | 8 | 9 | 17 | 258 / 238 | 33 | 2.1 ms |
| rising energy | 95 % | 100 % | 0 din 0 | 16 ms (-17) | 33 ms | 3 / 3 | 11 | 12 | 14 | 307 / 136 | 37 | 1.7 ms |
| false drop | 100 % | 100 % | 0 din 0 | 19 ms (+14) | 33 ms | 3 / 3 | 7 | 9 | 19 | 248 / 131 | 28 | 1.9 ms |
| no percussion | – | – | 0 din 0 | – | – | 1 / 2 | 11 | 8 | 8 | 114 / 46 | 6 | 1.6 ms |
| the drum comes last | 100 % | 100 % | 1 din 1 | 35 ms (-29) | 33 ms | 3 / 3 | 13 | 13 | 18 | 265 / 140 | 27 | 2.0 ms |
| noise | – | – | 0 din 0 | – | – | 1 / 1 | 4 | 4 | 0 | 103 / 27 | 8 | 1.1 ms |
| applause | – | – | 0 din 0 | – | – | 1 / 1 | 6 | 8 | 0 | 187 / 71 | 21 | 0.9 ms |
| talking | – | – | 0 din 0 | – | – | 3 / 2 | 7 | 7 | 0 | 187 / 53 | 23 | 1.3 ms |
| volume change | 100 % | 100 % | 0 din 0 | 26 ms (-20) | 25 ms | 3 / 3 | 7 | 9 | 10 | 294 / 140 | 34 | 1.2 ms |
| long climb 126 | 96 % | 99 % | 1 din 1 | 33 ms (-31) | 33 ms | 3 / 3 | 21 | 16 | 17 | 319 / 148 | 25 | 1.7 ms |

Energia piesei cu urcare lungă, la fiecare 15 secunde: 16 20 25 37 39 30 84 94 79 90 98 97 41 19 59 95 92 66

Cum se citește:

* «Lumina panourilor»: eroarea mediană, apoi în paranteză semnul (minus = lumina pleacă înaintea loviturii, ca să ajungă la timp). Ținta era sub 50 ms.
* La zgomot, aplauze și vorbit nu există bătăi, deci nu e nimic de comparat. Contează ca lumina să nu creadă că e petrecere.
* «Un cadru» este timpul de calcul pe calculatorul de test, cu mai multe probe deodată. Pe telefon nu a fost măsurat; îl arată aplicația, în «De ce? → Viteza».

### O seară întreagă (24 de minute, 14 piese la rând)

| | |
|---|---|
| Efecte diferite | 95 |
| Mișcări ale capetelor | 27 din 28 |
| Palete | 12 din 12 |
| Accente | 27 |
| Feluri de drop | 10 în 22 de dropuri, niciodată același de două ori la rând |
| Cel mai des folosit efect | de 4 ori |
| Cel mai repede a revenit un efect | după 138 de secunde |
| Scorul de repetiție (0 = nimic la fel) | 16 din 100 |

### Presetările (câte trei piese fiecare)

| | Mișcarea capetelor | Lumina panourilor |
|---|---|---|
| Chill | 12 °/s | 0,27 |
| Echilibrat | 31 °/s | 0,39 |
| Club | 68 °/s | 0,43 |
| Festival | 79 °/s | 0,47 |

### Siguranța, cu toate cursoarele la maxim și cu reglaje greșite dinadins

| Proba | Rezultat |
|---|---|
| Fulgerări pe secundă, perete și capete | cel mult 3, în toate probele |
| Lumină în ochii dansatorilor | 0 cadre |
| Viteza cerută motoarelor | cel mult 320 °/s pan, 260 °/s tilt |
| STINGE TOT | capetele imediat, peretele într-un sfert de secundă |
| Fără muzică 5 secunde | perete 1 %, capete 4 % |
| Canalele de efecte automate și reset ale capetelor (12, 13) | mereu 0; niciun alt canal DMX nu e atins |
| Mașina de fum | nicio comandă |

### Wi-Fi pierdut

Cu rețeaua oprită, spectacolul continuă în aplicație și comenzile vechi nu se adună: la revenire pleacă doar cea mai nouă pentru fiecare universe, fără
rafale și fără reset. Ce fac aparatele cât lipsește semnalul decide convertorul (vezi [ARTNET-DMX](ARTNET-DMX.md), secțiunea 4) și se vede doar la cabană.

### Harta unei piese din fișier

Piesa de laborator cu urcare lungă (4:38) e citită în circa 8 secunde pe calculator. Dropul de la 3:37 ajunge pe hartă. Pusă apoi „în cameră” din 24 de
locuri diferite, a fost recunoscută din 23, cu o abatere sub 0,3 secunde, și niciodată într-un loc greșit; o dată a rămas nerecunoscută și s-a mers după ureche.
Timpul până la recunoaștere: 10–35 de secunde.

### Unealta pentru film

`tools/film_sync.py --proba` fabrică filme cu întârzieri știute și le măsoară: abaterea cea mai mare a fost de 7 ms la 30 de cadre pe secundă.

## 2. Ce au găsit probele și s-a reparat înainte de publicare

* Aplauzele ridicau energia la 60 din 100. Acum trec puțin de 45 în primele secunde, apoi scad sub 40.
* La reglaje maxime, a patra fulgerare într-o secundă la începutul piesei; o scăpare asemănătoare, rară, și la reglajele obișnuite.
* Când spectacolul revenea după o pauză, capetelor li se cerea 429 °/s. Acum cel mult cât pot, iar raza e stinsă până ajung.
* STINGE TOT lăsa peretele să se stingă într-o secundă.
* Cursorul «Mișcarea capetelor» și presetarea «Festival» schimbau prea puțin.
* O piesă învățată, cu bucle identice, putea fi recunoscută cu 15 secunde mai devreme decât era.
* Harta unei piese cu urcare lungă nu avea dropul.
* 4.1.0: vorbitul urca energia peste 70 din 100, fiindcă avea „lovituri” grave și un tempo care stă. Vorba are goluri de liniște între cuvinte, muzica nu; acum rămâne sub 46.
* 4.1.0: primul bas al unei piese abia începute era luat drept drop.

## 3. Se poate afla numai la cabană

| Ce | Cum |
|---|---|
| Întârzierea adevărată a panourilor și a capetelor | «Clic și lumină», filmat; [probele](SUPER-SYNC-2-TESTE.md), partea 2 |
| Eroarea față de tobă, cu muzică în cameră | «Proba de sincron», partea 3 |
| Cât țin pasul motoarele | același film |
| Cum aude microfonul în camera voastră, cu oameni care vorbesc | jurnalul probei |
| Timpul de calcul și căldura telefonului | «De ce? → Viteza», după o jumătate de oră |
| Ce fac capetele fără semnal | partea 5 |
| Energia pe Opus | partea 4 |
| Dacă arată bine | voi |

## 4. Primul film cu piesa de referință (4.0.0, presetarea «Echilibrat»)

Un film de 4:13, 30 de cadre pe secundă. S-au măsurat lumina din imagine și sunetul din film; același sunet a trecut apoi prin motorul din aplicație, înainte și
după reparații.

| Ce s-a văzut | 4.0.0 | 4.1.0, pe sunetul filmului, în simulare |
|---|---|---|
| Lovitura cea mai puternică a capetelor pe o bătaie, în pasajele tari | cam jumătate din putere, des pe un singur cap | putere maximă; peste 70 % din putere pe 75–97 % din bătăi |
| Lumina medie a capetelor la energie 70–80 | 0,22–0,35 | 0,37–0,42 |
| Flash alb | deloc | în reprize, 22–59 % din timp, după pasaj |
| Energia la fiecare 15 secunde | 34 47 46 40 30 39 56 68 79 81 77 76 65 66 79 66 | 22 32 37 33 24 35 55 68 79 81 77 76 73 83 81 66 |
| Dropul (toba cu sub-bas intră la 3:18 din film) | nu a fost găsit | găsit la 3:19–3:20, fără dropuri false în rest |
| Lumina față de sunetul din cameră | cu 80–90 ms prea devreme în primul minut, circa 200 ms în partea tare | în simulare ±10 ms; pe boxă urmează să se vadă |

Ultimul rând: motorul singur nu e înaintea sunetului, deci diferența vine din drumul sunetului până la boxă. Când muzica e luată din telefon, aplicația aștepta
o valoare presupusă (220 ms). Acum o măsoară: câteva secunde de sunet din telefon și din cameră sunt suprapuse până se potrivesc. În laborator, cu zgomot și ecou,
abaterea a fost de cel mult 3 ms, iar altă muzică nu dă nicio cifră. Pe boxa voastră nu a fost încă încercat. Că întârzierea se schimbă în timpul piesei e doar o
bănuială, dintr-un singur film.
