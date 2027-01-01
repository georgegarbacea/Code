# Super Sync 2.0 – raport de performanță (7.4)

**Cum s-a măsurat.** Șaptesprezece piese de laborator, cu bătăi, tobe și dropuri știute dinainte, au trecut prin analizorul de sunet și prin motorul
de lumini adevărat, cadru cu cadru (60 pe secundă), până la culorile fiecărui pixel și la octeții DMX. Se compară momentul în care lumina *pleacă* cu
momentul adevărat al loviturii. Tabelul e scris de testul `SuperSync2Test` în `docs/RAPORT-SUPER-SYNC-2.tabel.md`; se reface cu `WRITE_DOCS=1 ./gradlew testDebugUnitTest --tests '*SuperSync2Test*'`.

**Ce nu s-a măsurat:** nimic pe panourile, capetele, routerul sau telefonul din cabană. Vezi partea a treia.

## 1. Măsurat în laborator

| Piesa de laborator | Bătăi găsite | Tobe găsite | Dropuri | Lumina panourilor față de lovitură | Lumina capetelor | Fulgerări pe secundă, perete / cap | Efecte | Mișcări | Repetiție | Viteza cea mai mare pan / tilt (°/s) | Mișcare medie (°/s) | Un cadru |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| club 126.0 | 100 % | 99 % | 2 din 2 | 28 ms (-29) | 28 ms | 3 / 3 | 16 | 13 | 16 | 289 / 165 | 20 | 2.4 ms |
| drum and bass 174 | 86 % | 90 % | 2 din 2 | 26 ms (+11) | 24 ms | 3 / 3 | 13 | 11 | 17 | 289 / 159 | 26 | 3.0 ms |
| slow ballad 72 | 100 % | 100 % | 0 din 0 | 49 ms (+50) | 33 ms | 3 / 1 | 7 | 8 | 12 | 30 / 19 | 6 | 2.6 ms |
| fast 150 | 100 % | 98 % | 0 din 0 | 33 ms (-33) | 33 ms | 3 / 3 | 10 | 11 | 19 | 166 / 82 | 30 | 2.8 ms |
| strong bass 100 | 100 % | 100 % | 0 din 0 | 33 ms (-33) | 33 ms | 3 / 2 | 7 | 8 | 18 | 166 / 76 | 20 | 2.9 ms |
| weak bass 110 | 100 % | 100 % | 0 din 0 | 28 ms (-29) | 28 ms | 3 / 2 | 7 | 8 | 13 | 166 / 53 | 18 | 2.9 ms |
| tempo change | 97 % | 99 % | 0 din 0 | 31 ms (-31) | 31 ms | 3 / 3 | 8 | 9 | 17 | 166 / 53 | 22 | 2.6 ms |
| pauses | 98 % | 98 % | 0 din 0 | 29 ms (-28) | 28 ms | 3 / 3 | 9 | 10 | 15 | 52 / 259 | 9 | 2.8 ms |
| rising energy | 97 % | 100 % | 0 din 0 | 33 ms (-33) | 33 ms | 3 / 3 | 9 | 9 | 11 | 289 / 169 | 30 | 2.0 ms |
| false drop | 100 % | 100 % | 0 din 0 | 28 ms (-29) | 28 ms | 3 / 3 | 10 | 11 | 18 | 166 / 49 | 22 | 2.4 ms |
| no percussion | – | – | 0 din 0 | – | – | 2 / 1 | 9 | 6 | 25 | 21 / 19 | 4 | 2.5 ms |
| the drum comes last | 100 % | 100 % | 1 din 1 | 28 ms (-29) | 28 ms | 3 / 3 | 14 | 14 | 16 | 289 / 161 | 20 | 2.6 ms |
| noise | – | – | 0 din 0 | – | – | 1 / 0 | 4 | 4 | 0 | 25 / 20 | 6 | 1.8 ms |
| applause | – | – | 0 din 0 | – | – | 3 / 1 | 6 | 7 | 0 | 25 / 20 | 5 | 2.2 ms |
| talking | – | – | 0 din 0 | – | – | 2 / 2 | 7 | 8 | 0 | 20 / 20 | 5 | 2.0 ms |
| volume change | 100 % | 100 % | 0 din 0 | 27 ms (-28) | 27 ms | 3 / 3 | 8 | 9 | 7 | 24 / 21 | 8 | 2.0 ms |
| long climb 126 | 98 % | 99 % | 1 din 1 | 30 ms (-29) | 30 ms | 3 / 3 | 24 | 18 | 18 | 289 / 164 | 20 | 2.7 ms |

Energia piesei cu urcare lungă, la fiecare 15 secunde: 12 16 20 29 31 24 86 99 84 93 99 98 67 70 59 97 93 67

Cum se citește:

* «Lumina panourilor»: eroarea mediană, apoi în paranteză semnul (minus = lumina pleacă înaintea loviturii, ca să ajungă la timp). Ținta era sub 50 ms. La balada de laborator lumina ajunge acum la 49 ms după bătaie (la 4.9.0, la 33 ms), adică la limita țintei.
* La zgomot, aplauze și vorbit nu există bătăi, deci nu e nimic de comparat. Contează ca lumina să nu creadă că e petrecere.
* «Un cadru» este timpul de calcul pe calculatorul de test, cu mai multe probe deodată. Pe telefon nu a fost măsurat; îl arată aplicația, în «De ce? → Viteza». La rularea pentru 5.0.0 calculatorul făcea în același timp și alte măsurători, de aceea cifrele sunt de două-trei ori mai mari. Măsurat singur, cadrul a trecut de la 1,14 la 1,22 ms (secțiunea 16).

### O seară întreagă (24 de minute, 14 piese la rând)

| | |
|---|---|
| Efecte diferite | 96 |
| Mișcări ale capetelor | 27 din 28 |
| Palete | 19 din 20 |
| Accente | 26 |
| Feluri de drop | 10 în 22 de dropuri, niciodată același de două ori la rând |
| Cel mai des folosit efect | de 4 ori |
| Cel mai repede a revenit un efect | după 76 de secunde |
| Scorul de repetiție (0 = nimic la fel) | 14 din 100 |

### Presetările (câte trei piese fiecare)

| | Mișcarea capetelor | Lumina panourilor |
|---|---|---|
| Chill | 25 °/s | 0,30 |
| Echilibrat | 25 °/s | 0,38 |
| Club | 75 °/s | 0,41 |
| Festival | 108 °/s | 0,41 |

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

## 5. Fără stil ales, după muzică (4.2.0)

Cererea după 4.1: «merge bine, dar prea blând», fără stil de ales, la ritm puternic ca Levels MAX, la ritm scăzut doar câteva lumini difuze, toate culorile.
Același sunet din film, trecut prin motor; valorile sunt medii pe 15 secunde, **numai în simulare**.

| | Partea liniștită (primele 90 s) | Partea puternică, fără clipiri rapide | Partea puternică, «La maxim» |
|---|---|---|---|
| Lumina medie a panourilor | 0,12–0,31 | 0,61–0,87 | 0,20–0,46, cu întuneric între lovituri |
| Clipiri pe secundă ale capetelor, în medie | 0 | 1 | 4–6 (cel mult 9 într-o secundă în piesa de probă) |
| Mișcarea capetelor | 4–24 °/s | 90–180 °/s | 70–195 °/s |

* **Regula simplă, ca test:** pe piese cu 66 și 76 de bătăi pe minut lumina e sub 0,11 și mișcarea sub 17 °/s; la 104 și 128, lumina e de aproape trei ori mai mare și mișcarea peste 120 °/s.
* **Liniște:** șase tablouri (lavă, licurici, maree, nori, jar, coloane). Niciun punct nu își schimbă lumina cu mai mult de 0,02 de la un cadru la altul.
* **Culori:** într-o seară simulată de 24 de minute au apărut toate cele 20 de palete, iar fiecare șesime a cercului de culori a avut între 10 % și 28 % din alegeri.
* **Ce rămâne:** când începutul unei piese lente e numărat la tempo dublu, capetele se pot mișca prea repede circa zece secunde, până se corectează tempoul.

## 6. Clipiri pe loviturile piesei (4.3.0)

Două filme de două minute cu aceeași piesă (circa 130 de bătăi pe minut), unul cu Levels MAX și unul cu Super Sync 2.0 (4.2.0). Din imagine, pe peretele din spatele
capetelor:

| | Levels MAX | Super Sync 2.0 (4.2.0) |
|---|---|---|
| Cât timp peretele e alb și luminat | 52 % | 0,2 % |
| Cele mai multe aprinderi într-o secundă | 10 | 3 |
| Cât ține o aprindere (mediana) | 0,10 s | 0,17 s, apoi se stinge încet |
| Cât se simte bătaia în lumină (0 = deloc, 1 = numai bătaia), partea puternică | 0,04–0,11 | 0,37–0,92 |

Levels MAX e luminos, dar clipește uniform, pe tipare fixe. Super Sync era pe bătaie, dar slab și lung. Același sunet, trecut prin motorul 4.3.0, **numai în simulare**,
în partea puternică (75–119 s), fără rafale:

| | Levels MAX | 4.3.0 «La maxim» | 4.3.0 fără clipiri rapide |
|---|---|---|---|
| Aprinderi pe secundă | 6,0 | 4,7 (până la 17 în rafale) | 2,2 |
| Aprinderi care cad pe o lovitură a piesei (la întâmplare ar fi 55 %) | 61 % | 63–68 % | 98 % |
| Cât se simte bătaia în lumina capetelor | 0,08 | 0,32–0,38 | 0,97 |
| Lumina albă pe bătaie / între bătăi | 1 / 1 | 0,40 / 0,20 | 0,50 / – |

* **Piesa de laborator:** toate cele 94 de lovituri urmărite au primit lumină, la cel mult 90 ms înainte și 45 ms după (lumina e cerută mai devreme cu cât îi ia să ajungă). Nicio aprindere mai lungă de 0,12 s.
* **Mișcarea:** în partea puternică motoarele primesc cam 100 °/s pe bătaie și 200 °/s între bătăi.
* **Albul:** cursorul merge de la o zecime din lumină la toată; pornește de la 40 %. Cât e potrivit în camera voastră se vede numai acolo.
* **Ce rămâne:** proporția de 63–68 % e doar puțin peste întâmplare, fiindcă piesa are multe lovituri mici și sunetul e luat din film, cu voci peste el; diferența mare e la bătaie. Pe capetele adevărate nu a fost încă filmat.

## 7. Piesele ținute minte (4.4.0)

**Totul în simulare**, pe sunetul a patru filme făcute în camera voastră (telefonul care filma, cu voci și zgomot), nu pe panouri și capete.

**Se repetă loviturile de la o ascultare la alta?** Două filme cu aceeași piesă, făcute separat: din loviturile auzite într-unul, 85–86 % sunt și în celălalt (la întâmplare: 34–40 %), iar din cele tari
96–100 %, la 7–9 ms una de alta. De aceea merită ținute minte. În schimb, repetiția din interiorul piesei nu ajută: prima ascultare poate fi îmbunătățită doar prin auz.

**Recunoașterea:** piesa din celălalt film a fost recunoscută după 8–14 secunde, una dintr-o altă zi după 21 de secunde; locul în piesă e știut la ±10 ms; un film cu altă piesă nu a fost confundat.

**Cu clipirile rapide pornite**, câte dintre aprinderile capetelor cad pe o lovitură auzită în aceeași redare (la întâmplare ar fi 51–59 %):

| Filmul | 4.3.0 | 4.4.0, prima ascultare | 4.4.0, piesă știută |
|---|---|---|---|
| Sandstorm, filmul cu Super Sync (75–117 s) | 79 % | 83 % | 89 % |
| Sandstorm, filmul cu Levels MAX (75–113 s) | 79 % | 83 % | 89 % |
| Sandstorm, altă zi (20–80 s) | 74 % | 81 % | – |
| Filmul lung (60–250 s) | 61 % | 75 % | 93 %¹ |

¹ Învățată din același film, deci cel mai bun caz. La primele două, piesa a fost învățată dintr-un film și cântată din celălalt.

| Câte lovituri tari au primit lumină pe capete | 4.3.0 | 4.4.0, prima ascultare | 4.4.0, piesă știută |
|---|---|---|---|
| Sandstorm, filmul cu Super Sync | 77 % | 97 % | 92 % |
| Sandstorm, filmul cu Levels MAX | 86 % | 92 % | 97 % |
| Sandstorm, altă zi | 62 % | 84 % | – |
| Filmul lung | 59 % | 71 % | 89 % |

* **Fără clipiri rapide** nu se schimbă nimic la sincron: 97 % dintre aprinderi erau și rămân pe o lovitură, cel mult trei pe secundă.
* **Piesa de laborator** cu lovituri între bătăi: din 55 de astfel de lovituri au lumină 47 la prima ascultare și 55 când piesa e știută.
* **Cât loc ocupă:** circa 6 KB pentru un minut de muzică; cel mult 20 de ore.
* **Ce rămâne:** legătura dintre tăria luminii și tăria loviturii e slabă până la medie (0,3–0,6 din 1). Cum arată pe perete se vede numai pe un film nou.

## 8. Lumina după greutatea basului și dropul (4.4.0)

**Tot în simulare**, pe sunetul acelorași filme. Fiecare clipă a filmului e așezată într-unul din patru grupe, după cât bas are; în tabel e lumina medie a capetelor / a peretelui (0–1), cu clipirile rapide pornite.

| Filmul | 4.3.0: cel mai slab bas → cel mai puternic | 4.4.0, prima ascultare | 4.4.0, piesă știută |
|---|---|---|---|
| Sandstorm, filmul cu Super Sync | 0,22 / 0,33 → 0,13 / 0,31 | 0,18 / 0,28 → 0,28 / 0,45 | 0,17 / 0,32 → 0,25 / 0,41 |
| Sandstorm, filmul cu Levels MAX | 0,24 / 0,37 → 0,17 / 0,36 | 0,19 / 0,32 → 0,32 / 0,46 | 0,16 / 0,30 → 0,24 / 0,41 |
| Sandstorm, altă zi | 0,27 / 0,36 → 0,18 / 0,39 | 0,27 / 0,35 → 0,34 / 0,48 | – |
| Filmul lung | 0,13 / 0,09 → 0,14 / 0,28 | 0,13 / 0,09 → 0,22 / 0,38 | 0,13 / 0,09 → 0,23 / 0,38 |

Până acum capetele dădeau mai puțină lumină tocmai la basul puternic: acolo clipesc, iar între clipiri e întuneric.

* **Clipa în care vine basul** (Sandstorm, două locuri în fiecare film): cu piesa știută, amândouă capetele la 1,00 și tot peretele la limita lui de putere (0,85), după o secundă de întuneric. La prima ascultare lovitura mare vine cu câteva zecimi de secundă mai târziu, fiindcă basul trebuie întâi auzit.
* **Raza albă** are voie până la 0,76 din putere la basul cel mai puternic (era 0,40) și 0,30 la cel slab. Cursorul «Cât de tare bate albul capetelor» o mută ca înainte.
* **Siguranța nu s-a schimbat:** fără acord cel mult trei clipiri pe secundă pe perete și pe capete; cu acord, cel mult 18.
* **O greșeală mai veche, găsită și reparată:** paza clipirilor nu număra un salt de lumină venit după mai mult de o secundă de lumină constantă, așa că fără acord puteau trece rar patru clipiri într-o secundă. Acum e numărat; testul `aJumpOutOfASteadyLightCounts` o verifică.
* **La prima piesă a serii** nimeni nu știe încă cât de puternic va fi basul ei: până vine prima dată cu adevărat, aplicația îl ghicește.

## 9. Capetele până la ușă (4.4.0)

Show-ul oprea raza la 35° față de verticală înspre cameră, adică la vreun metru și jumătate de cap pe tavan. Acum merge până la locurile arătate la «Setarea capetelor», dar nu mai jos de 62°. În simulare, cu harta camerei de la voi și ușa arătată la 68°, raza ajunge spre ușă la 50–60° (înainte: cel mult 35°), iar dincolo de vechea limită are cel mult 0,60 din lumină.

**Prețul:** la 62° raza trece la înălțimea ochilor la circa 2 metri de cap. Cine stă mai aproape, chiar în direcția ei, o prinde în ochi. Comutatorul *Heads → Reglaje → «Tot tavanul, până la locurile arătate»* aduce înapoi limita veche.

## 10. Albul doar la drop, drept în sus (4.5.0)

**Măsurat pe filmul de la cabană cu 4.4.0** (91 de secunde): vreo 60 de clipiri albe, în 4–5 reprize, nu doar la dropuri. În 95 % din cadrele albe cel mai luminos punct era pe peretele cu televizorul, iar camera era de vreo 4 ori mai luminoasă decât peretele cu panouri; fără alb era de 2–3 ori mai întunecată decât el. Deci albul acoperea panourile.

**Ce face 4.5.0, în simulare.** Piesa de laborator cu două dropuri, camera cu harta de la voi, cu și fără acordul «La maxim» (testul `DropWhiteTest`):

| | Prima ascultare | Piesă știută |
|---|---|---|
| Când apare albul, după drop | 0,6 s | odată cu lovitura |
| Până când | 3,8 s | 3,8 s |
| Alb în altă parte a piesei | niciodată | niciodată |
| Cât de departe de verticală e raza albă | sub 0,1° | 0° |
| Clipiri albe pe secundă, cu acord / fără | 8 / 3 | 8 / 3 |
| Cea mai mare putere a albului (cursorul la 60) | 0,52 | 0,52 |
| Raza colorată la ritm puternic: pe tavan / pe perete | 100 % / 0 % | 100 % / 0 % |

În 4.4.0 albul avea voie până la 1,00 în prima clipă a dropului și până la 0,8 după ea.

**Pe sunetul filmelor mai vechi** (tot în simulare):

| Filmul | Albul, prima ascultare | Albul, piesă știută | Partea de lumină care e albă |
|---|---|---|---|
| Sandstorm, filmul cu Super Sync (122 s) | de 3 ori | de 2 ori, la dropuri | 6 % / 4 % |
| Sandstorm, filmul cu Levels MAX (121 s) | o dată | de 2 ori, la dropuri | 2 % / 4 % |
| Sandstorm, altă zi (84 s) | de 2 ori | – | 5 % |
| Filmul lung (253 s) | de 3 ori | de 3 ori | 3 % |

* **Filmul nou, cu 4.4.0:** în bucata aceea de piesă nu e niciun drop (basul e la fel de tare de la început până aproape de sfârșit), deci cu 4.5.0 capetele ar fi rămas numai colorate.
* **La prima ascultare** aplicația ghicește dropul după sunet: poate să-l piardă sau să ia drept drop o revenire puternică a basului. Cel mult o dată la 24 de secunde în cazul acesta.
* **Tavanul e și el alb:** raza dreaptă în sus luminează și ea camera, doar că mai puțin și fără perete orbitor. Dacă tot acoperă panourile, se mută cursorul «Cât de tare bate albul capetelor».
* **Dacă filtrele de pe discul de culori nu au nume** (*Heads → Culori*), raza e mereu albă, ca înainte, dar mai slabă.
* **Capetele adevărate** au nevoie de timp să urce și să se oprească; programul așteaptă 0,08 s în plus după ce ar trebui să fie sus. Dacă în film se vede albul pe perete în prima clipă, timpul acesta trebuie mărit.

## 11. Raza mai scurtă și culoarea mai blândă (4.5.1)

După proba de la cabană cu 4.5.0: raza ajungea prea departe pe tavan, iar capetele acopereau panourile și când erau colorate. **Tot în simulare**, cu harta camerei de la voi și ușa arătată la 68°:

| | 4.5.0 | 4.5.1 |
|---|---|---|
| Cât se apleacă raza spre ușă, Super Sync cu clipiri rapide | până la 60° | până la 51° |
| La câți metri de cap cade pe tavan (lentila la 2,1 m sub el) | circa 3,6 m | circa 2,6 m |
| Lovitură colorată obișnuită, cel mult | 1,00 | 0,56 |
| Prima lovitură a unui drop, colorată | 1,00 | 0,78 |
| Alb la drop | 0,52 | 0,52 |

* **Metrul e socotit** pentru un tavan obișnuit, la circa 2,1 m deasupra lentilei. Dacă tavanul vostru e mai sus, metrul real e puțin mai lung.
* **Mai aproape de 1,5 m** nu se scurtează: atât avea voie raza și înainte, fără nicio hartă (35° față de verticală).
* **Se aplică la toate programele** care merg pe tavan; puterea culorii se schimbă numai în Super Sync 2.0. Levels, Levels MAX și Levels Color luminează ca înainte.
* **O greșeală găsită și reparată:** la sfârșitul unei rafale, un cadru sau două treceau pe lângă limita de lumină a capetelor (0,60–0,65 în loc de 0,56).

## 12. Piesele lente rămân lente (4.6.0)

După proba de la cabană cu 4.5.1: la o piesă lentă (exemplul dat: «Always Remember Us This Way») capetele și panourile se mișcau mult prea alert. **Cauza:** la refren, când toba bate și între bătăi, tempoul era numărat dublu (130 în loc de 65), iar aplicația credea că e muzică de club. **Tot în simulare**, cu o baladă făcută de noi, voce peste pian și apoi toată trupa, cu acordul «La maxim» dat (testul `SlowSongTest`):

| Balada, după primele 20 s | 4.5.1 | 4.6.0 | Piesa de club, 4.6.0 |
|---|---|---|---|
| Tempoul numărat corect, 65 / 74 pe minut | 50 % / 54 % din timp | 100 % / 100 % | 100 % |
| Capetele, în medie | 35 / 56°/s | 6 / 8°/s | 97°/s |
| Capetele, aproape niciodată mai repede de | 230 / 320°/s | 51 / 46°/s | 339°/s |
| Cât se mișcă lumina pe panouri | 5,3 / 5,3 | 1,2 / 1,3 | 8,3 |
| Rafale de clipiri | 16 s / 28 s | deloc | 23 s din 31 |
| Lumina la strofă și la refren | 0,22 și 0,36 / 0,33 și 0,38 | 0,16 și 0,28 / 0,25 și 0,37 | – |

* **Cum își dă seama:** se uită la cele patru locuri ale măsurii. La muzica de club și la rock toba mică vine pe doi și patru, iar basul e la fel pe amândouă; la o baladă numărată dublu, din perechea aceea doar unul are tobă mare. Cât nu bate nicio tobă, nu schimbă nimic.
* **Muzica rapidă a rămas cum era:** cele 17 piese de laborator își păstrează tempoul, dropurile și mișcarea. Pe cele patru filme de la cabană cu muzică de club capetele merg cu 108–129°/s (înainte 105–129). Pe cele două filme cu Sandstorm au dispărut cele 10–15 secunde în care tempoul cădea greșit de la 130 la 65, iar un rock la 138, numărat înainte la 69, e numărat corect.
* **Fără repetiții:** în vreo 18 minute de piese lente, una după alta, au fost 68 de tablouri, din care 53 diferite; un tablou stă de regulă 15–25 de secunde. Pasajele liniștite au douăsprezece tablouri difuze în loc de șase.
* **Ce nu e sigur:** piesa adevărată nu a fost ascultată aici. Tempoul are nevoie de 10–15 secunde de tobă ca să fie sigur; într-o piesă unde pianul sau chitara ciupește tare fiecare jumătate de bătaie poate dura până la un minut, iar până atunci mișcarea e doar mai blândă, nu lentă de tot. La 80–96 de bătăi pe minut trecerea spre «lent» e treptată.
* **Programele cu stil ales de mână** (Chill, Club, Festival) nu au regula de piesă lentă, dar au tempoul corect.

## 13. Lumina se îmbină cu melodia, ziua și noaptea (4.7.0)

După filmul de la cabană cu 4.6.0 (3 minute și 14 secunde, ziua, cu «Always Remember Us This Way» cântată întreagă). Sunetul filmului a trecut prin aplicație, cadru cu cadru; nimic din el nu e în depozit. **Tot în simulare**, cu acordul «La maxim» dat:

| Piesa din film, de la început la sfârșit | 4.6.0 | 4.7.0 |
|---|---|---|
| Capetele, în medie pe 10 secunde | 1–81°/s, de regulă 40–80 | 2–18°/s |
| Rafale de clipiri | circa 95 de secunde din 190 | deloc |
| Dropuri crezute din greșeală | 1 | 0 |
| Lumina panourilor urmează vocea (1 = întocmai, 0 = deloc) | 0,09–0,13 | 0,49 |
| Lumina capetelor urmează vocea | 0,10–0,14 | 0,54–0,58 |
| Salturi bruște de lumină pe panouri, în toată piesa | 929–965 | 35–64 |

**Ce s-a aflat din piesă.** Trupa cântă după voce, nu după metronom: la muzica de club toba mare revine la fel la fiecare bătaie (asemănare 0,10–0,35 la începutul filmelor de la cabană), aici aproape deloc (sub 0,10 după primele secunde). Tempoul numărat sare de aceea între 65, 130 și 190. Acordurile se schimbă cam la 3,7 secunde (La minor, Fa, Do, Sol).

* **Viteza se câștigă.** Orice piesă începe lin. Trece la jocul de club numai dacă toba revine exact, are greutate în bas și ține câteva secunde; o tobă care vine cam o dată pe secundă trebuie să fie și mai grea. La prima ascultare durează 15–25 de secunde pe filmele cu muzică de club, după care capetele și rafalele sunt ca în 4.6.0. O piesă ținută minte știe de la început ce este.
* **La piesele blânde** lumina panourilor și a capetelor crește și scade cu vocea; culoarea se așază după acord; capetele și schimbările de tablou merg pe măsura lentă. Pe un cântec de probă cu acorduri știute, acordul e auzit corect în 83 % din timp. În pasajele cu «câteva lumini difuze» panourile urmează vocea mai puțin decât capetele.
* **«Mai lin / Automat / Mai alert»** pentru piesa care cântă; se ține minte odată cu ea.
* **Ziua / noaptea.** Aplicația pornește mereu pe «Noapte»; «Zi» se alege cu mâna și ține până la oprirea luminilor. Măsurat în simulare, cu cursoarele la locul lor obișnuit:

| De la noapte la zi | Super Sync 2.0 | Party | Lounge | Chalet |
|---|---|---|---|---|
| Lumina care pleacă din panouri | × 1,6 | × 4,0 | × 4,8 | × 1,8 |
| Locuri aproape stinse pe panouri | 20 % → 1 % | 49 % → 14 % | 31 % → 0 % | 0 % |
| Lumina capetelor, în medie | 0,17 → 0,33 | 0,23 → 0,40 | 0,17 → 0,38 | stinse |
| Capetele la loviturile cele mai tari | 0,56 → 1,00 | 0,75 → 1,00 | 0,20 → 0,41 | – |

  Rămân ca noaptea: limita de putere (240 W; cel mult 91 W în aceste probe), cel mult trei clipiri pe secundă fără acordul «La maxim», capetele stinse când trec prin dreptul ochilor și mai slabe peste cameră. La Super Sync câștigul panourilor e mai mic fiindcă ele sunt deja aproape de maxim.
* **Ce nu e sigur.** Nimic nu a fost văzut pe panourile adevărate; cât ajută «Zi» la voi în cameră se vede numai acolo. «San Francisco» nu a putut fi încercată, pentru că nu există înregistrare. O piesă rapidă cu tobă cântată liber poate fi crezută blândă: de asta există «Mai alert».

## 14. Totul după puterea ritmului (4.8.0)

4.7.0 hotăra întâi ce fel de piesă aude și abia apoi cum joacă. Acum nu mai există felurile: o singură măsură, luată fără oprire, spune cât de puternic bate ritmul în ultimele două-trei secunde, de la 0 la 100. Se socotesc loviturile tobei joase: cât de dese sunt, cât de tăios sare nivelul la fiecare și dacă revin întocmai; palmele și cinelele contează numai peste o tobă joasă care vine des.

Sunetul celor cinci filme de la cabană a trecut prin aplicație, fiecare de două ori, cu alte alegeri întâmplătoare. **Tot în simulare**, cu acordul «La maxim» dat, medii pe 10 secunde:

| Puterea ritmului | De unde | Capetele, în medie (cel mai puțin – cel mai mult) | Cât se schimbă panourile | Rafale, din timp |
|---|---|---|---|---|
| 0–26 | piesa cântată liber, de la început la sfârșit | 6°/s (1–15) | 2,1 | 0 % |
| sub 35 | pauze în muzica de club | 8°/s (5–12) | 3,3 | 4 % |
| 35–70 | muzică de club, părțile mai slabe | 33°/s (13–59) | 5,7 | 23 % |
| 70–90 | muzică de club | 63°/s (26–106) | 8,8 | 48 % |
| peste 90 | muzică de club, părțile cele mai puternice | 64°/s (22–98) | 8,9 | 62 % |

«Cât se schimbă panourile» este schimbarea de lumină pe secundă, împărțită la lumina medie. În 4.7.0 capetele aveau 71°/s în părțile cele mai puternice, dar și 35–103°/s acolo unde ritmul era sub 70.

* **Pornire.** Muzica de club trece de 60 din 100 la 1,4, 1,7, 3,0 și 4,8 secunde (în 4.7.0: 15–25). Rafalele rapide mai cer câteva secunde de tobă sigură: vin la 6–15 secunde.
* **În mijlocul piesei.** Pe un cântec de probă cu strofă și refren la 120 de bătăi pe minut: puternic în prima secundă a refrenului, liniștit în a treia secundă după ce s-a oprit toba. Capetele: 1°/s la strofă, circa 150°/s la refren.
* **Ca un buton de volum.** Aceeași piesă fără tobă, cu o lovitură pe măsură, cu două și cu patru: 0, 44, 99 și 100.
* **Lumina urmează vocea** în piesa cântată liber aproape la fel ca înainte: 0,44–0,50 la panouri, 0,53–0,54 la capete.
* **Efectele.** Fiecare efect are cifre măsurate (viteză, detaliu, energie, răspuns la bătaie); se alege unul dintre cele mai apropiate de puterea ritmului din clipa aceea, cu puncte minus pentru ce s-a văzut de curând. Pe filme: 13–19 tablouri diferite în 80–190 de secunde, adică unul nou la 6–11 secunde.
* **Aplauze, vorbit, zgomot:** 0, 3 și 0 din 100.

**Ce a mai fost încercat.** O propunere cu formule fixe (atât la sută din energie, atât din bas, atât din tempo) a fost calculată pe aceleași filme. Viteza capetelor ieșea 0,42 la piesa cântată liber și 0,60–0,71 la muzica de club: diferența e prea mică, fiindcă un refren cântat tare are și el energie multă. Din ea s-au luat treptele mai fine înăuntrul muzicii de club, basul care lărgește drumul capetelor și desenul mai plin când ritmul crește.

**Ce nu e sigur.**

* Nimic nu a fost văzut pe panourile și capetele adevărate.
* Cât de tare e toba față de voce nu se poate folosi: prin microfonul telefonului basul unui club cântărește cât o tobă slabă (între -6 și -1 decibeli față de medii). Contează deci cât de des și cât de tăios lovește, nu cât de tare e.
* O piesă rapidă fără tobă joasă (numai chitară, numai palme) va fi jucată lin. Pentru ea există «Mai alert», în *Avansat*.
* «San Francisco» tot nu a putut fi încercată: nu există înregistrare.

## 15. Fiecare lovitură de bas, un singur ceas, crescendo (4.9.0)

Pornește de la două filme de la cabană și de la analiza lor, câte un rând la fiecare 20 de milisecunde: șase benzi de sunet, energia, loviturile de bas și lumina văzută pe panourile din dreapta. Filmul 1 e muzică de club (Sandstorm, 166 de secunde, 187 de lovituri de bas), filmul 2 o piesă lentă cu voce (185 de secunde, 167 de lovituri).

**Cum s-a măsurat.** Sunetul din filme a trecut prin 4.8.0 și prin 4.9.0, cadru cu cadru, de două ori la rând: întâi ca piesă nouă, apoi ca piesă ținută minte. **Totul e simulare**, până la culoarea fiecărui pixel și la octeții DMX. O lovitură e «văzută» dacă lumina medie a panourilor crește cu cel puțin 12 % (și cu 0,025 din maxim) între 60 ms înainte și 120 ms după ea. «La întâmplare» este aceeași socoteală în locuri fără lovitură: arată cât s-ar potrivi oricum, fiindcă lumina se mișcă tot timpul. Aplicația nu are în ea niciun timp al acestor piese.

| | Film | 4.8.0, prima dată | 4.8.0, piesă știută | 4.9.0, prima dată | 4.9.0, piesă știută |
|---|---|---|---|---|---|
| **Sandstorm**: panourile răspund la | 71 % | 80–82 % | 75–81 % | 100 % | 99 % |
| la întâmplare | 55 % | 49 % | 47–51 % | 58–59 % | 56 % |
| panourile sau capetele | – | 87–88 % | 87–89 % | 100 % | 99 % |
| cu acordul «La maxim», panourile | – | 82–86 % | 86 % | 95 % | 96 % |
| la întâmplare, «La maxim» | – | 58–61 % | 52–53 % | 67 % | 66–67 % |
| **Piesa lentă cu voce**: panourile răspund la | 10 % | 29–31 % | 32–34 % | 98 % | 99 % |
| la întâmplare | 12 % | 26–28 % | 22–23 % | 54–55 % | 54–56 % |
| panourile sau capetele | – | 46–51 % | 50–51 % | 98–99 % | 99–100 % |
| Clipiri pe secundă, cel mult, pe fiecare jumătate de perete și pe cap (fără «La maxim») | – | 3 | 3 | 3 | 3 |

Coloana «Film» arată lumina văzută de telefon pe panourile adevărate, cu versiunea instalată atunci. Nu se poate pune cifră lângă cifră cu simularea: telefonul își schimbă singur expunerea și vede numai o parte din perete.

### Ce era greșit

* **Lumina urma bătaia numărată, nu basul.** După o întoarcere a basului (secundele 70–76 din Sandstorm) bătaia numărată de 4.8.0 cădea pe jumătatea celei adevărate: numai 2 din 8 lovituri erau pe bătaie, acum 7–8 din 8. Pe toată piesa erau 89 %, acum 94 %. La piesa lentă numai vreo jumătate din lovituri cad pe bătaie, așa că restul rămâneau fără răspuns.
* **La piesa ținută minte, toba mică lua locul basului** când cădeau foarte aproape una de alta.
* **Dropurile din harta piesei erau alături cu 0,2–0,5 secunde**, fiindcă harta e desenată din tărie, la zecime de secundă.
* **Piesa lentă nu era ținută minte:** regula care aruncă vorbăria o arunca și pe ea.
* **Cele trei clipiri permise pe secundă se consumau pe sclipiri mărunte**, iar loviturii de bas nu-i mai rămânea niciuna.
* **Lumina abia urma tăria piesei**, iar viteza capetelor aproape deloc.
* **Efectele aveau timpul lor.** Un val de 2,9 secunde, de exemplu, nu se potrivește cu bătaia.

### Ce s-a schimbat

* **O ureche numai pentru bas** (38–150 Hz, măsurat direct în sunet): știe de o lovitură la 15–30 ms după ce a început, la orice volum, pe bătaie sau lângă ea. Un acord ținut, care doar unduiește, nu e bas.
* **Impactul:** la fiecare lovitură cresc deodată tot peretele și amândouă capetele, pe măsura ei; între lovituri lumina coboară, ca următoarea să se vadă. Efectul nu o ia de la capăt.
* **Clipirile sunt date celor mai bune lovituri.** Limita rămâne cea veche: cel mult 3 pe secundă pe fiecare jumătate de perete și pe capete. Multe piese au mai multe lovituri de bas decât atât, așa că aplicația alege. La o piesă știută, alegerea e făcută dinainte pentru toată piesa: cele care ies în evidență, iar dacă toate sunt la fel, cele de pe bătaie. La prima ascultare locul bătăilor care urmează e păstrat.
* **O lovitură fără clipire se vede și ea:** lumina coboară puțin înaintea ei, ca treapta mică pe care o mai are voie să fie văzută. Nu se adaugă nicio clipire.
* **Când se termină piesa, aplicația se uită înapoi la tot basul ei.** Cât cântă, nu se știe care lovitură va ieși în evidență; după aceea se vede ușor. Așa află și de loviturile scăpate de ureche, de exemplu notele care cresc încet. Se țin minte numai momentele, nu și sunetul.
* **Dropul** cade pe prima lovitură întreagă de după gol, nu pe cea slabă care duce spre ea, și are mereu o clipire păstrată numai pentru el. Cu opt porniri diferite, toate cele 32 de dropuri din Sandstorm au ieșit la lumină aproape plină chiar pe lovitură.
* **În piesele blânde lumina crește și scade mai lin:** nicio săritură.
* **Un singur ceas**, pentru efecte și pentru capete. Merge singur, e tras puțin câte puțin spre locul unde cad loviturile tari și nu merge niciodată înapoi. La o piesă știută îl conduce harta ei.
* **Efectele au ciclul de 1, 2, 4 … 64 de bătăi** și patru viteze (un sfert, jumătate, normal, dublu); viteza se schimbă numai la început de măsură și efectul continuă de unde era.
* **Zece figuri comune.** Fiecare din cele 28 de mișcări ale capetelor ține de una din ele: panourile luminează unde e figura, iar capetele fac din aceleași numere pan și tilt, fiecare cu reglajul lui.
* **Lumina, drumul capetelor și viteza efectelor** cresc lin cu energia (puterile 1,2, 1,5 și 1,7), fără genuri și fără trepte.
* **Crescendo**, după auz sau din harta piesei: peretele se umple în patru feluri, capetele urcă pe tavan, totul se întețește; la o piesă știută, ultima bătaie dinaintea dropului e întunecată.
* **Întoarcerea:** *Avansat → Bătaia → «Motorul nou de sincronizare»* oprit = motorul din 4.8; pentru mișcarea de atunci a capetelor se mută și cursorul lor la capăt. Verificat pe aceleași două sunete: panourile răspund la 76–81 % din loviturile din Sandstorm și la 28–34 % din cele ale piesei lente, adică la fel ca 4.8.0.

### Celelalte cifre, pe Sandstorm

| | Film | 4.8.0, prima dată | 4.8.0, piesă știută | 4.9.0, prima dată | 4.9.0, piesă știută |
|---|---|---|---|---|---|
| Cât de strâns ține lumina de bătaie, în părțile puternice (1 = mereu în același loc al bătăii) | 0,26 | 0,64 | 0,55 | 0,88 | 0,91 |
| Lumina urmează energia (corelație) | 0,23 | 0,34–0,51 | 0,24–0,26 | 0,47–0,49 | 0,53–0,61 |
| Viteza razelor urmează energia (corelație) | – | −0,14 | −0,11 | 0,35 | 0,28 |
| Viteza razelor când energia e mică / mare | – | 60 / 50°/s | 58 / 49°/s | 10 / 18°/s | 10 / 18°/s |
| Întoarcerea basului la 72,8, 102,3 și 131,9 s: lumina ajunge la jumătate după (ms; minus = înainte) | 70, −100, 260 | 110, 449, 540 | −70, −10, 560 | 60, 40, 540 | −20, −20, −20 |
| Crescendo: lumina din ultimele secunde dinaintea dropurilor de la 72 și 132 s, față de cele dinaintea lor | ×0,87, ×1,10 | ×0,57, ×0,47 | ×0,32, ×0,55 | ×1,59, ×0,76 | ×2,02, ×2,70 |
| Pauza de după secunda 100, față de partea puternică | ×0,81 | ×0,72 | ×0,65 | ×0,51 | ×1,14 |

* La prima ascultare aplicația nu are de unde ști că basul se întoarce. La 72,8 s lumina sare de la jumătate la 79–83 % chiar pe lovitură, la 102,3 s de la vreo 18 la vreo 50 %. La 131,9 s prima lovitură primește numai o treaptă, iar lumina plină vine cu o bătaie mai târziu. La piesa știută toate trei cad pe lovitură, la 81–84 %, după o clipă de întuneric.
* În al doilea crescendo (până la secunda 132) lumina nu urcă la prima ascultare, ci scade puțin. Când piesa e știută, urcă.
* În pauza de după secunda 100 lumina scade la jumătate la prima ascultare. La piesa știută rămâne sus, fiindcă pauza duce spre drop, și se stinge numai în ultima jumătate de secundă dinaintea lui.
* În Sandstorm, razele din 4.8.0 mergeau chiar mai repede când energia era mică. Acum e invers. La piesa lentă viteza nu urmează energia: rămâne mică tot timpul (în medie 3–5°/s).

### Mișcarea capetelor, mai fină

Mișcarea mare obosește la o petrecere lungă. Acum mișcarea e pe trei trepte, care trec lin una în alta:

* **Ritm slab și mediu:** capul plutește încet pe tavan, cu 4–9 grade pe secundă, fără opriri și fără smucituri. În rază se învârte un model, ca o floare, prin prisma rotitoare a capului. Între lovituri rămâne o lumină mică, ca floarea să se vadă tot timpul (aprinsă 86–95 % din timp); loviturile florii sunt mai blânde decât la ritm puternic. Un model rămâne cel puțin un sfert de minut; când se schimbă, lumina scade, discurile se mută în întuneric și lumina revine.
* **Ritm puternic:** se mișcă și capul, în medie cu 15–22 de grade pe secundă.
* **După albul de la drop:** razele se deschid larg câteva secunde.

Măsurat pe drumul adevărat al luminii (nu al motorului), într-o cameră cu harta făcută ca la cabană:

| | 4.8.0 | 4.9.0 |
|---|---|---|
| **Sandstorm**: drumul razei pe minut | 3160–3260° | 860–1030° |
| jumătate din timp sub / 95 % din timp sub | 33 / 170–174°/s | 7–8 / 53–65°/s |
| cea mai mare viteză | 292–313°/s | 197–236°/s |
| întoarceri bruște pe minut | 67–71 | 3–6 |
| **Piesa lentă**: drumul razei pe minut | 419–437° | 281–282° |
| 95 % din timp sub | 35–36°/s | 11–12°/s |
| **Filmul cu Super Sync (4.4)**: drumul razei pe minut | 3620–3825° | 784–1075° |
| întoarceri bruște pe minut | 78–86 | 3 |

Cursorul *Show → «Mișcarea capetelor»* pornește de la 35. La 0 capetele abia se mișcă, la 100 merg prin toată camera, ca în 4.8.

Prisma nu a fost văzută rotindu-se pe capul adevărat; viteza ei vine din tabelul tipărit al capului (canalul 10, valorile 128–255).

### Pe alte înregistrări

Urechea pentru bas a fost reglată numai pe cele două filme. Cinci înregistrări mai vechi de la cabană, cu loviturile găsite după aceeași regulă ca în fișierele de analiză, au fost trecute prin aplicație la sfârșit (la alegerea loviturilor și la privitul înapoi s-au folosit și listele lor de lovituri, ca regula să fie bună în general, nu numai pe două piese):

| | Lovituri | 4.8.0, prima dată / știută | la întâmplare | 4.9.0, prima dată / știută | la întâmplare |
|---|---|---|---|---|---|
| Filmul cu «Levels MAX» (4.4), 122 s | 219 | 75 / 68 % | 46 / 41 % | 89 / 89 % | 60 / 61 % |
| Filmul cu Super Sync (4.4), 121 s | 208 | 75 / 70 % | 50 / 48 % | 98 / 96 % | 67 / 71 % |
| Piesa cu drop, 84 s | 154 | 69 / 67 % | 45 / 51 % | 98 / 97 % | 61 / 63 % |
| Filmul 4.5, 91 s | 151 | 58 / 56 % | 47 / 43 % | 95 / 99 % | 87 / 90 % |
| Piesa cântată liber, 194 s | 154 | 34 / 21 % | 20 / 17 % | 96 / 98 % | 46 / 46 % |

La filmul 4.5 cifra «la întâmplare» e mare, fiindcă piesa are aproape patru lovituri de bas pe secundă: între două lovituri numărate mai e aproape mereu una.

### Unde nu e 100 % și de ce

* **În Sandstorm lipsesc cel mult 2 lovituri din 187.** La secunda 10 peretele e deja luminat de lovitura de dinainte, venită cu 130 de milisecunde mai devreme. La secunda 128, în plin crescendo, lumina e deja sus.
* **În piesa lentă lipsesc cel mult 4 din 167.** La secundele 33, 73, 83 și 88 basul e o notă ținută, care nu crește: nu e nicio lovitură de auzit. Lista ia tot ce e mai tare în fiecare 300 de milisecunde și spune ea însăși că poate cuprinde și zgomot. La 48, 104 și 111 lumina e încă sus de la lovitura de dinainte.
* **«La maxim»** clipește și între lovituri, deci uneori lumina e deja sus sau tocmai în întuneric: panourile răspund la 95–96 %, panourile sau capetele la 99 %.
* **100 % în simulare nu înseamnă 100 % în cameră.** Pragul e mic, iar în locuri alese la întâmplare lumina crește și ea în 54–59 % din cazuri, fiindcă se mișcă mult. În piesa lentă urechea aude 467 de lovituri în 185 de secunde, așa că între două lovituri din listă mai e adesea una adevărată.
* **Limita de 3 clipiri pe secundă** e pentru oameni și nu a fost schimbată.

### Întârzierile

Fișierul propunea −160, −160 și +80 ms pentru trei părți ale piesei. Nu au fost puse în aplicație: se schimbă semnul de la o parte la alta, deci nu poate fi vorba de o întârziere a aparatelor, ci de efecte care mergeau pe lângă ritm. Întârzierea adevărată se află numai cu clicul și lumina (proba 2 din [probele de la cabană](SUPER-SYNC-2-TESTE.md)).

### Cele 12 puncte cerute

| Punctul | Starea |
|---|---|
| 1. Ceas unic | nou: efecte și capete citesc același ceas, care nu merge înapoi |
| 2. Animații legate de fază | nou: ciclurile măsurate la toate efectele; cele care nu au ciclu (răspund la lovituri sau sunt întâmplătoare) merg pe timpul bătăii |
| 3. Motor spațial comun | nou: centru, rază, unghi, deschidere, val, sens, lumină, amplitudine; pan și tilt se calculează separat la fiecare cap (existent) |
| 4. Control continuu | existent din 4.8, acum cu ureche de bas; analiza la 11,6 ms, imaginea la 16,7 ms |
| 5. Energie continuă | nou: puterile 1,2 / 1,5 / 1,7; lumina medie are ținta de cel mult 0,56 din maxim, ca să rămână loc pentru bas, care trece peste ea; detaliul se alege prin efect |
| 6. Impactul basului | nou |
| 7. Mișcare pregătită | existent din 3.19 și 4.0: capul pleacă mai devreme, cu timpul estimat al motorului; nu își schimbă sensul la fiecare lovitură |
| 8. Coregrafii comune | nou: zece |
| 9. Test cu datele reale | făcut, în simulare, plus cinci înregistrări mai vechi |
| 10. Simulator | făcut, ca pagină separată: 4.8 lângă 4.9, 3D și din față, 0,25×, 0,5×, 1× |
| 11. Siguranță | limitele și zonele interzise neschimbate; cel mult 3 clipiri pe secundă, numărate acum în două feluri (după culoarea cea mai tare și după luminozitatea văzută de ochi); stroboscopul numai cu acord la fiecare pornire |
| 12. Implementare | făcută; motorul vechi a rămas la un comutator distanță |

**Ce nu e sigur.** Nimic din 4.9.0 nu a fost văzut pe panourile și capetele adevărate. Cât de tare se simte impactul în cameră, cât întârzie capetele și dacă figurile comune se citesc ca atare se află numai acolo.

## 16. Panourile merg pe sunet (5.0.0)

Pornește de la două filme noi făcute la cabană cu 4.9.0 (piesa cu Lady Gaga, 233 de secunde, și Sandstorm, 162 de secunde) și de la două cereri: «ideea era ca panourile să meargă pe muzică, nu pe efecte» și «intensitatea capetelor pare cam slabă la ritm lent».

**Cum s-a măsurat.** Sunetul din filme a trecut prin 4.9.0 și prin 5.0.0, cadru cu cadru, până la culoarea fiecărui pixel și la octeții DMX. **Totul e simulare.** Aplicația nu are în ea niciun timp al acestor piese.

### Ce era greșit

* **Efectul hotăra unde e lumina, iar muzica o făcea numai mai tare sau mai slabă.** Basul, vocea și cinelele luminau aceleași locuri. Locul luminii pe perete depindea de sunet în proporție de 1–4 %.
* **Energia cădea când numărătoarea sărea la jumătate.** În piesa cu Lady Gaga tempoul găsit trece, din când în când, de la 130 la 65 de bătăi pe minut, deși cântecul e același. Aplicația o lua drept piesă lentă și scădea lumina exact în refren.
* **La ritm lent, lumina din capete era sub o cincime din maxim**, iar floarea din rază se învârtea prea încet ca să se vadă.
* **După ultima notă lumina mai bătea după ceas**, iar cu acordul «La maxim» capetele mai clipeau alb aproape două secunde.
* **În muzica de dans basul cântă adesea între loviturile tobei, și mai tare decât ea.** Lumina cădea uneori pe el.
* **Unele efecte sunt linii subțiri** și lăsau trei sferturi din perete stins în plin refren.

### Ce s-a schimbat

* **Câmpul de sunet.** Sunetul e tăiat în douăsprezece părți, de la 30 Hz până deasupra cinelelor. Fiecare e urmărită față de propriile ei momente tari și slabe, așa că și o voce moale mută lumina. Fiecare are un loc pe perete și luminează acolo cât de tare se aude chiar atunci; din mai multe care sună deodată, cea care iese în evidență e cea mai luminată. Efectul care rulează dă numai desenul și o parte din culori: basul poartă culoarea principală a paletei, vocea pe a doua, cinelele accentul.
* **Paisprezece feluri de așezare:** de jos în sus, de la șemineu spre margini, floare în jurul șemineului, basul jos cu vocea la mijloc și cinelele sus, vârf de munte, stânga cântă și dreapta răspunde, basul în stânga și vocea în dreapta, undă de sunet, oglindă, coloane, coloane de sus, val de la șemineu, ploaie, împletit. Se schimbă la fiecare opt măsuri și la fiecare parte nouă a piesei, după puterea ritmului; niciuna nu revine cât e între ultimele șapte. Toate dau cam aceeași lumină.
* **Fără clipiri în plus.** Fiecare jumătate de perete își păstrează cea mai mare parte din lumină, care doar se mută: ochiul vede sunetul mișcându-se, dar peretele nu clipește. În crescendo, la drop și în pauza de dinaintea lui așezarea pe sunet face loc momentului. Limita rămâne cel mult 3 clipiri pe secundă fără acordul «La maxim».
* **La lovitura de bas răspunde tot peretele**, ca în 4.9, dar cel mai tare locul unde stă basul.
* **Lumina capetelor la ritm lent** a crescut, cu un cursor al ei (*Show*). La ritm puternic a rămas aceeași.
* **Sfârșitul și opririle.** Când sunetul cade brusc, lumina cade cu el, iar clipitul se oprește. Când trupa se oprește două bătăi, lumina se oprește și ea și revine cu prima lovitură.
* **Culorile refrenului.** Refrenul (sau dropul) are paleta lui, care revine odată cu el, de cel mult trei ori; strofa poartă alta. După o oprire scurtă (sub zece secunde) refrenul merge mai departe în alte culori. Merge numai unde aplicația deosebește refrenul de strofă: în piesa cu Lady Gaga aude un singur refren lung, de la secunda 33 la 200, iar acolo culorile se schimbă ca în restul piesei.
* **Aceleași culori nu mai țin minute în șir**, nici când tempoul e numărat la jumătate: cel mult 40–50 de secunde.
* **Toba deosebită de nota de bas.** La piesele la care toba se aude limpede, bătaia luminii e pusă pe ea.
* **Panourile își măsoară singure lumina.** Când un efect lasă prea mult perete stins într-o parte puternică, golurile se umplu cu lumină slabă, în culorile momentului.
* **Culori mai curate.** Unde se întâlnesc două culori opuse ieșea gri; griul e scos, albul cerut rămâne.
* **Floarea** se învârte acum cu 4–20 de grade pe secundă în simulare; viteza vine din tabelul tipărit al capului.
* **«Pregătește petrecerea»** (*Show*, jos): mai multe piese din telefon, învățate dinainte. Nu merge cu YouTube.
* **«Sunetul pe panouri»** (*Show*): douăsprezece bare arată pe viu ce aude aplicația și cum e așezat pe perete.

### Cifre

| Pe sunetul filmelor de la cabană | 4.9.0 | 5.0.0 |
|---|---|---|
| **Cât din locul luminii pe perete vine din sunet**: piesa cu Lady Gaga | 2 % | 13 % |
| piesa cântată liber | 2 % | 20 % |
| Sandstorm | 4 % | 8 % |
| Levels | 1 % | 5 % |
| Cât din lumina fiecărei zone vine din sunet (aceeași ordine) | 12 / 16 / 24 / 19 % | 16 / 22 / 24 / 17 % |
| **Lumina capetelor la ritm lent**, din maxim (aceeași ordine) | 18 / 17 / 19 / 18 % | 31 / 31 / 30 / 28 % |
| la ritm puternic: Sandstorm / Levels | 15 / 18 % | 16 / 18 % |
| **Energia citită** în refrenul piesei cu Lady Gaga (108–150 s / 150–172 s) | 56 / 59 | 80 / 89 |
| Cât din perete e luminat acolo (108–150 s) | 21–28 % | 42–44 % |
| Cât din perete e luminat în Sandstorm (20–60 / 72–100 / 136–157 s) | 54–57 / 70–71 / 67–70 % | 55–56 / 65–71 / 68–72 % |
| **Panourile răspund la bas**: Sandstorm / piesa lentă din secțiunea 15 / cinci înregistrări mai vechi | 99–100 / 98–99 / 89–99 % | 99 / 97–99 / 88–99 % |
| Cea mai lungă paletă: piesa cu Lady Gaga / cântată liber / Sandstorm | 43 / 32 / 39 s | 29 / 35 / 39 s |
| Schimbări de culori în piesa cu Lady Gaga | 12 | 12 |
| Clipiri pe secundă, cel mult (fără «La maxim») | 3 | 3 |
| Baladă de laborator, 65 de bătăi: lumina în strofă > în refren | 0,17 > 0,26 | 0,16 > 0,31 |
| După ultima notă (piesă de laborator, cu «La maxim») | – | nicio lovitură, nicio clipire |
| Calculul unui cadru, pe calculatorul de probă | 1,14 ms | 1,22 ms |

«Cât vine din sunet» = cât din mișcarea luminii se poate ghici numai din sunet: cele douăsprezece părți ale lui, măsurate direct din înregistrare (nu cu urechea aplicației), din ultima jumătate de secundă. Socoteala se verifică pe bucăți de câte două secunde care nu au intrat în ea. «Locul luminii» = numai cum e împărțită pe perete, fără cât de tare e în total. Restul e desenul efectului, bătaia și alegerile regizorului.

La început, culorile refrenului aveau o greșeală: în piesa cu Lady Gaga aceeași paletă ținea 107 secunde, iar în cea cântată liber 140. S-a văzut la măsurătoarea de dinaintea publicării și e reparată; un test nou o păzește.

### Ce nu e sigur

* **Nimic din 5.0.0 nu a fost văzut pe panourile și capetele adevărate.** Dacă ochiul leagă ușor bucata de perete aprinsă de basul sau de vocea care se aud se vede numai în cameră.
* **La piesele de club locul luminii urmează sunetul mai puțin** decât la cele lente: acolo tot peretele bate odată cu toba, iar asta șterge diferențele dintre zone. Așa s-a cerut («la bas mai puternic aș vrea mai multă lumină»).
* **Proporția de mai sus e o socoteală simplă**, care vede numai legăturile directe. La așezările în care lumina pornește de la șemineu și ajunge la margine mai târziu, partea venită din sunet e mai mare decât arată cifra.
* **Al doilea crescendo din Sandstorm**, la prima ascultare, tot nu urcă: basul dispare și lumina scade cu el până la revenire. La piesa știută urcă.

## 17. Două filme cu 5.0.0, ziua (5.1.0)

**Ce s-a măsurat.** Două filme din cameră, ziua, pe modul *Zi*: piesa cu Lady Gaga (211 s) și Sandstorm (163 s, cu fulgere albe până la 8 pe secundă, deci probabil cu «La maxim» pornit). Lumina de pe unsprezece benzi a fost citită cadru cu cadru și pusă lângă sunetul filmului, apoi lângă simularea aceluiași sunet.

### Ce arată peretele adevărat la 5.0.0

* **Lumina vine la timp**: la piesa cu Lady Gaga, la vreo 10 ms de lovitura de bas; capetele, la Sandstorm, cu cel mult o zecime de secundă mai devreme.
* **Panourile bat slab pe tobă.** La Sandstorm lumina lor crește și scade de 3–5 ori mai puțin decât în simulare. Camera ascunde o parte (măsurat pe lemnul din jurul benzilor, cam jumătate), nu tot. **De unde vine restul nu se știe.** LED-urile nu sunt de vină: se sting în 1–2 cadre.
* **Locul luminii vine din sunet** în proporție de 4 % la piesa cu Lady Gaga (în simulare, privită ca prin aceeași cameră, 9–15 %), iar la Sandstorm nu se deosebește de întâmplare.
* **Introducerea era la fel de luminoasă ca dropul.**
* **Culorile au ținut 60–62 de secunde**, nu cel mult 29, cât scrie în secțiunea 16: acolo erau numărate numele paletelor, în simulare.
* **Capetele aveau altă culoare decât panourile** în vreun sfert din secundele în care erau aprinse, la Sandstorm.

### Ce s-a schimbat

* **Modul *Zi*, în Super Sync 2.0.** Înainte fiecare punct era ridicat pe o curbă, iar golurile erau umplute; curba turtea exact ce făcuse muzica. Acum se ridică media ultimelor secunde, iar lovitura și diferențele dintre zone rămân. Celelalte moduri și fulgerele din «La maxim» au rămas cum erau.
* **Sunetul are un cuvânt mai mare pe perete**, ziua și noaptea: desenul grupelor și al figurii îl acoperă mai puțin.
* **Culorile au termen în secunde** (cam 30 la poziția obișnuită a cursorului), verificat la fiecare măsură, nu numai la început de frază. Următoarea paletă trebuie să arate altfel: roșu, carmin și portocaliul de apus nu mai trec drept culori diferite.
* **Refrenul își păstrează culorile lui**: strofa nu le mai poartă înainte.
* **Un efect care a mai fost pus de câteva ori în seara aceea așteaptă mai mult** până revine.
* **Capetele poartă filtrul cel mai apropiat de ce se vede pe perete**, măsurat pe lumina panourilor, nu dedus din paletă.

### Cifre, numai din simulare

| Sunetul celor două piese, modul *Zi*, fără «La maxim», prima ascultare | 5.0.0 | 5.1.0 |
|---|---|---|
| **Bătaia pe tobă** (cât urcă și coboară lumina, din medie): Sandstorm / Lady Gaga | 0,29 / 0,19 | 0,41 / 0,29 |
| **Diferența dintre zone**: Sandstorm / Lady Gaga | 0,16 / 0,22 | 0,25 / 0,40 |
| **Lumina în introducere > în partea tare**, Sandstorm | 0,42 > 0,59 | 0,36 > 0,58 |
| **Locul luminii care vine din sunet**: Sandstorm (la întâmplare) | 6,0 % (2,4 %) | 7,3 % (3,2 %) |
| Lady Gaga (la întâmplare) | 16,7 % (1,0 %) | 17,4 % (1,0 %) |
| Aceeași culoare pe perete, cel mult: Sandstorm / Lady Gaga | 37 / 44 s | 21 / 24 s |
| **Capetele au o culoare care aproape nu e pe perete** (sub 20 % din lumina lui): Sandstorm / Lady Gaga | 24 / 5 % | 8 / 8 % |
| la fel, piesa știută | 15 / 27 % | 8 / 12 % |

La piesa știută de aplicație aceeași culoare ține cel mult 34 s la Lady Gaga; cu «La maxim», la Sandstorm, 39 s de galben, portocaliu și roșu la rând.

### Ce nu e sigur

* **Nimic din 5.1.0 nu a fost văzut pe peretele adevărat.** Fiindcă peretele bătea mai slab decât simularea și nu se știe de ce, câștigul poate fi mai mic decât în tabel.
* **La Sandstorm locul sunetului se deosebește puțin de întâmplare**, iar în timpul fulgerelor din «La maxim» deloc: acolo tot peretele bate odată.
* **La schimbarea culorii capetele rămân în urmă 2–4 secunde**: filtrele se mișcă pe întuneric, nu mai des decât le face bine motorului. De aici vin cele mai multe nepotriviri rămase.
* **Partea liniștită e ziua mai puțin luminoasă decât înainte**, ca dropul să se vadă.

## 18. Piesa de reglaj (5.2.0)

**De ce.** Într-un film sau într-o piesă de pe YouTube nu se știe sigur ce sună în fiecare clipă. Piesa de reglaj e scrisă de noi (`tools/test_song.py`, 8 minute și jumătate): 22 de părți de la 60 la 174 de bătăi pe minut, printre ele disco, latino, rock, trap, techno, vals, horă, manele, balcanic, reggae, hip-hop și jazz, apoi zece instrumente singure și douăsprezece trepte de la bas la cinele. Partitura spune la miimea de secundă ce sună, iar lumina din simulare e pusă lângă ea.

**Ce a ieșit la 5.1.0.** Amândouă dropurile găsite, lumina pe tobă la cel mult 33 ms în părțile de club. Dar numărătoarea avea nevoie de vreo 8 secunde ca să prindă ritmul unei părți noi; după o parte lentă, una de club era numărată pe jumătate 13–14 secunde, iar techno și aproape toată hora rămâneau așa, cu forța ritmului crezută 0,25 și 0,5 în loc de aproape 1.

**Ce s-a schimbat.** (1) Ultimele 3,6 secunde sunt ascultate și singure; când se repetă limpede în alt ritm decât cel crezut, de două ori la rând, ce a fost înainte e uitat. (2) Când toba mare e pe cel puțin șapte din ultimele opt bătăi, la fel de tare, numărul nu se mai înjumătățește.

| Numai numărătoarea, în simulare, fără părțile fără tobe | 5.1.0 | 5.2.0 |
|---|---|---|
| Piesa de reglaj: timpul petrecut exact pe bătaie | 49 % | 74 % |
| Aceleași părți amestecate, alt tempo (nu s-a reglat pe ele): prima / a doua | 41 / 38 % | 66 / 69 % |
| Ritmul unei părți noi e prins după (mediană), în cele trei | 8,2 / 9,7 / 11,5 s | 3,4 / 4,2 / 3,2 s |
| Forța ritmului la techno / la horă | 0,25 / 0,50 | 0,85 / 0,95 |

Pe sunetul celor șase filme mai vechi tempoul numărat a rămas practic același. Testul `straightIntoAnotherSong` cade pe codul din 5.1.0 (14,5 s de la baladă la house) și trece acum (2,2 s).

Ascultarea cere cu vreo 5 % mai mult calcul decât în 5.1.0. Timpii pe cadru din tabelul de la începutul raportului sunt mai mari decât data trecută fiindcă mașina de probă a mers mai încet.

**Ce nu merge încă.**

* **O voce singură, corul sau sintetizatorul singur abia mișcă lumina** (4–40 % din medie, față de 180–250 % la bas și la toba mare). Un răspuns mai repede în părțile liniștite a fost încercat și nu a schimbat nimic, deci a fost scos. (Cauza a fost găsită în 5.3.0, vezi secțiunea 19.)
* **Reggae și trap** sunt numărate de două ori prea repede primele 9–13 secunde; bătaia cade totuși pe tobă.
* **Fără tobe** (acorduri lungi, pauza dinaintea dropului) tempoul e o presupunere.
* Piesa e sintetizată: o voce adevărată și o înregistrare adevărată sunt mai bogate. **Nimic din acestea nu a fost văzut pe peretele adevărat.**

## 19. Filmul cu piesa de reglaj (5.3.0)

Versiunea 5.2.0, filmată la cabană cu piesa de reglaj, camera întunecată; cele 508 secunde potrivite cu partitura după sunet, fără decalaj de la un capet la altul. Filmul e mic (844×380) și puternic comprimat, benzile sunt supraexpuse, deci lumina s-a citit și de pe lemnul dintre benzi, de pe tavan și de pe peretele cu televizorul.

**Ce e bine.** Mediat peste toate loviturile de tobă mare din părțile cu ritm, lumina panourilor urcă cel mai repede chiar în clipa tobei (0 ms), a capetelor la vreo 30 ms după ea. Benzile albe din film la dropuri sunt supraexpunere: pe lemn lumina e roșie, portocalie, verde.

**Ce nu era bine.**

| Din film, lovituri în părțile cu ritm | Lumina din cameră, cum o vede ochiul |
|---|---|
| capete în roșu / albastru / violet | 0,04 / 0,05 / 0,05 |
| verde / portocaliu și galben | 0,13 / 0,16 |
| turcoaz | 0,35 |

Aplicația socotea filtrul turcoaz la fel de închis ca pe cel albastru. `filterLight` folosește acum valorile din film. Sunt valori dintr-un singur film, cu expunerea camerei îndreptată numai pentru benzi, deci aproximative.

**Vocea singură.** Cauza: în partea liniștită lumina asculta de voce numai când piesa era socotită lentă, iar mărimea «voce» era atât de domoală încât între două silabe, unde sunetul cade cu 30 dB, scădea de la 1,0 la 0,9. Pe deasupra, tabloul de liniște își schimba singur lumina de patru ori, fără legătură cu muzica. Acum există o mărime rapidă (`MusicSense.word`), iar lumina medie a tabloului e ținută egală.

| În simulare, Noapte, instrument singur: cât merge lumina cu sunetul (1 = perfect) | 5.2.0 | 5.3.0 |
|---|---|---|
| Voce | 0,57 | 0,87 |
| Vioară | 0,33 | 0,82 |
| Sintetizator | 0,10 | 0,83 |
| Cor | 0,15 | 0,58 |
| Pian (note care se sting încet, tăria se schimbă puțin) | 0,23 | 0,19 |

La pian contează atingerea clapei, nu tăria: se văd pe perete 71 % din note (înainte 57 %), iar în «Pian și voce» 65 % (înainte 56 %).

**Reggae, trap, hip-hop.** Erau numărate întâi de două ori prea repede. Dovada (o singură tobă mică la patru timpi repezi) se strângea într-o secundă, dar era crezută abia după patru. Acum ajunge o secundă și jumătate.

| Numai numărătoarea, în simulare | 5.2.0 | 5.3.0 |
|---|---|---|
| Exact pe bătaie: piesa de reglaj / cele două amestecuri | 73 / 64 / 68 % | 75 / 67 / 72 % |
| Trap, prins după (piesa / amestecuri) | 8,6 / 5,7 / 6,4 s | 7,8 / 4,4 / 4,0 s |
| Reggae | 12,4 / 7,8 / 6,9 s | 10,8 / 7,8 / 4,6 s |
| Hip-hop | 7,0 / 7,2 / 6,8 s | 7,0 / 6,5 / 4,4 s |

Pe sunetul celor șase filme mai vechi tempoul a rămas practic același.

În celelalte părți cu ritm simularea dă aproape aceleași valori ca înainte. Teste noi: `LoneVoiceTest`, `theSnareOnThreeIsASlowSong`.

**Ce rămâne.** La o piesă auzită prima dată primele secunde sunt o ghicire; cel mai mult durează când piesa dinainte avea exact dublul tempoului. Un sfert din notele de pian și corul care leagă notele se văd slab. **Corecturile din 5.3.0 nu au fost văzute pe peretele adevărat.**

Probele: 272, din care 271 au trecut la rularea întreagă; una de ecran (`swipeToTheSpeaker`) s-a oprit dintr-o eroare a uneltei de testare Compose și a trecut la reluare. La aplauze lumina poate acum clipi de până la trei ori pe secundă (înainte o dată), cât e îngăduit.

## 20. Petrecerea elegantă (5.4.0)

**Ce arăta filmul cu 5.3.0** (o piesă de petrecere, 188 s): capetele stăteau aproape stinse, apoi se aprindeau brusc, de peste 50 de ori mai tare decât de obicei în clipele cu drop. Obositor la o petrecere lungă.

**Ce s-a schimbat.** Modul Party are o regie separată (`PartyShow`), pe același auz și același ceas ca Super Sync 2.0:

* panourile: unsprezece valuri și gradiente, în perechi de culori opuse; un val trece peretele în 16, 8 sau 5,3 bătăi, după cât de vie e muzica, iar în crescendo tot mai repede (8, 4, 3);
* capetele: zece figuri mici, pe tavan; accelerația e limitată, deci pornesc și se opresc treptat; lumina trece încet de la un cap la celălalt;
* dialogul: la o lovitură răspund ori panourile, ori un cap; rareori amândouă;
* culorile și modelele capetelor se schimbă unul după altul, așa că tavanul nu rămâne gol;
* după circa 55 s de lumină puternică, cel mult 8,5 s de respiro.

**Cifre, numai din simulare** (piesa de probă a testului `PartyShowTest`, patru variante):

| | strofă | refren | club |
|---|---|---|---|
| Lumina de fundal a capetelor | 0,19 | 0,14 | 0,10 |
| Vârful capetelor | 0,47 | 0,51 | 0,59 |
| Lumina medie a panourilor | 0,15 | 0,22 | 0,29 |

Cea mai rapidă creștere a unui cap: 0,07 din putere pe cadru (1/60 s). La loviturile numărate, panourile și capetele au crescut odată în 2 % din cazuri. Înclinarea capetelor: cel mult 13°/s în piesa de probă. Pe patru înregistrări adevărate (17 minute în total) nu a apărut nicio aprindere bruscă; raza a mers în medie cu 3–4 grade pe secundă.

**Albul la drop.** În Super Sync 2.0 dropul e acum în culorile panourilor: zero cadre cu alb pe capete la dropurile din piesa de probă (`DropWhiteTest`), iar prima lovitură are aceeași lumină ca înainte. Comutatorul «Alb la dropurile mari» îl aduce înapoi.

**Ce nu e sigur.** Nimic din 5.4.0 nu a fost văzut pe peretele adevărat. O strofă care sună aproape la fel de tare ca refrenul poate fi luată drept refren și invers; atunci diferența de lumină dintre ele e mai mică.

## 21. Capete mai puternice, drop colorat (5.5.0)

**Făcută la cerere fără rularea testelor.** Cifrele din secțiunea 20 sunt pentru 5.4.0 și nu mai sunt valabile pentru lumina capetelor. Câteva teste au încă limitele vechi (lumina capetelor, dropul) și trebuie aduse la zi.

Ce arătase rularea întreagă a versiunii 5.4.0: 275 din 278 au trecut. Cele trei:

* trecerea pe «Petrecere elegantă» din alt mod sărea într-un singur cadru, fiindcă limita de clipiri pornea de la întuneric: reparat, verificat pe toate stilurile;
* fără alb, la drop capetele se mișcau repede câteva secunde: reparat, verificat;
* potrivirea panourilor cu capetele, o probă de ecran: a trecut la reluare.

Ce s-a schimbat după aceea și nu e verificat: fundalul capetelor în Party e țintit la 17–32 % (era 10–20 %) și vârful la cel mult 95 %; în Super Sync 2.0 culoarea capetelor e cu un sfert mai puternică; la drop capetele clipesc pe rând, câte unul pe bătaie. Limita de trei clipiri pe secundă a rămas în cod.

## 22. Capetele în armonie cu panourile (5.6.0)

**Făcută la cerere fără rularea testelor**, deci fără cifre măsurate. Schimbări: fiecare lovitură de bas e un singur puls, pe panouri și pe capete (în 5.4–5.5 răspundeau mai ales pe rând); lumina capetelor e mai mare; viteza de plimbare și învârtirea modelului sunt cam cu 40 % și 55 % mai mici. Testul `theyTakeTurns` descrie regula veche și trebuie rescris.

## 23. Un singur puls, deschis și închis (5.7.0)

**Făcută la cerere fără rularea testelor**, deci fără cifre măsurate. Filmul cu 5.6.0 arată capete abia vizibile la muzică lentă; proprietarul a văzut panouri care par mereu aprinse la ritm înalt. La ritm puternic toată camera are acum un puls: țintit la 30 ms până sus, 60 ms ținut, apoi scade spre 5 % (panouri) și 3 % (capete). Două pulsuri sunt la cel puțin 0,35 s unul de altul, deci sub trei pe secundă, și nu mai des decât bătaia. La muzică lentă lumina capetelor între lovituri e cam cu jumătate mai mare. La crescendo pulsul rămâne cel vechi.

## 24. Crescendo, culori opuse, roșu (5.8.0)

**Suita completă nu a fost rulată**; doar o probă scurtă în simulare, pe piesa de club din laborator și pe sunetul unui film din cameră (Party și Super Sync).

- **Crescendo** (`core/Ascent.kt`): patru tablouri, niciodată același de două ori la rând. Viteza, lumina și suprafața cresc; dacă urcarea e auzită până la capăt, la final lumina se strânge la mijloc. În piesa de laborator a pornit la toate cele trei urcări; în piesa din film nu s-a auzit niciun crescendo, deci acolo nu apare.
- **Culori opuse**: 11–33 % din timp, câte 8 măsuri cel puțin, niciodată în părțile calme pornite de la zero.
- **Roșu la ritm lent**: lumina de la mijlocul măsurătorii în Party, pe piesa din film, a crescut de la 0,56 la 0,90, iar 91 % din timp raza trece fără gobo.
- **Corectură**: în 5.7, în Party, un cap putea ajunge la 4 aprinderi într-o secundă, pentru că celălalt, mai luminos, le ascundea de limitator. Acum fiecare cap e numărat separat; maximul măsurat e 3.

## 25. Patru propuneri puse în practică (5.9.0)

**Făcută la cerere fără rularea testelor și fără probă în simulare**: codul se compilează și aplicația e semnată, restul se vede pe instalație.

- **Pauza dinainte de drop**: la un crescendo auzit (peste 0,45), ultima bătaie a frazei de patru măsuri coboară lumina spre 95 % întuneric în modul automat; cu cursoarele puse de mână, după cursorul Drop. Dacă dropul nu vine, crescendo-ul continuă. La piesele învățate rămâne pauza știută din partitură.
- **Lumina care trece prin cameră** (`core/Relay.kt`): patru drumuri, cel mult o dată la 8 măsuri, la început de frază; restul luminii se retrage cât timp trece. Nu pornește la drop, la crescendo sau când capetele poartă culoarea opusă.
- **Seara** (`Evening`): după ora telefonului; ziua nu schimbă nimic. De Anul Nou totul e mutat cu două ore mai târziu după miezul nopții. Comutator: „Seara crește treptat”.
- **Refrenul**: culorile, efectul de pe panouri și felul în care se împarte ritmul revin de cel mult 5 ori, dacă refrenul vine din nou în 200 de secunde.
- În teste ora e fixată la 12 (`ReplayLab`), ca rezultatele să nu depindă de ceasul calculatorului.

## 26. Reglaje după filmul pe modul Zi (5.9.1)

**Pusă pe codul QR la cererea proprietarului, fără rularea testelor.** Mai jos, cifrele sunt din filmul cu 5.9.0 (192 s, modul Zi, becurile aprinse); schimbările din 5.9.1 nu sunt măsurate.

- **Ce arată filmul cu 5.9.0**: cel mult 3 clipiri pe secundă, la panouri și pe tavan. În pasajul cel mai clar panourile au prins 94 % din loviturile de bas la cel mult 0,1 s, în celelalte pasaje ritmate 46–79 %. În părțile puternice panourile și tavanul cresc odată (corelație 0,81–0,88).
- **Panourile pe Zi**: între două pulsuri rămâne 34 % în loc de 5 %, înainte de ridicarea făcută de modul Zi. Pe Noapte nu s-a schimbat nimic.
- **Draperiile**: capul din stânga nu mai luminează lateral la peste 0,75 m (`besideTheCurtain`), în afara locurilor arătate de proprietar. Partea încăperii se află din locul „Mijloc tavan”; dacă nu e arătat, nu se schimbă nimic. Distanța de 0,75 m e o presupunere, nu o măsurătoare. Comutator: „Ferește draperiile din stânga”.
- **Portocaliul și galbenul pe Zi**: cam un sfert din timp în loc de oricând; în rest capetele iau cealaltă culoare a panourilor sau violet.

## 27. Capetele pe telefonul turiștilor (5.9.2)

Harta încăperii și culorile roții stăteau doar pe telefonul proprietarului. Pe un telefon nou capetele nu aveau hartă (raza rămânea aproape de verticală) și nici culori cunoscute (rămâneau albe).

- **Ce s-a schimbat**: `chaletHeads` pune la prima deschidere reglajele exportate de proprietar: locurile fiecărui cap, centrul, cursa măsurată de 180° și culorile roții. Din fișier s-au luat numai reglajele capetelor.
- **Telefoanele care au deja aplicația**: primesc reglajele la actualizare numai dacă nimeni nu a umblat la capete (`headsAsShipped`).
- **Verificat pe calculator**: un telefon nou primește exact capetele proprietarului; configurația proprietarului trece prin încărcare neschimbată; un cap mutat de mână sau agățat de tavan rămâne cum e.
- **Neverificat**: un telefon nou, la cabană. Suita completă de teste nu a fost rulată.

## 28. Dropul umple camera (5.9.4)

Sunetul filmelor de la cabană a trecut prin motorul de lumini. **În 5.9.3** peretele se aprindea la drop, dar pulsul îl închidea după vreo 0,15 s; înainte de drop lumina era aproape la fel de mare; la multe reveniri ale basului nu se întâmpla nimic sau lumina venea prea devreme.

- **Dropul** (`core/Release.kt`): tot peretele și ambele capete, cam 0,8 bătăi; a doua culoare trece prin perete; apoi culorile sar stânga-dreapta pe bătaie, 16–32 de bătăi.
- **Înainte de drop**: cât timp unei piese puternice îi lipsește basul, lumina scade; dacă sunetul se oprește în crescendo, se face aproape întuneric.
- **Revenirile basului**: primesc un val pe măsura pauzei, la cel puțin 2,2 s unul de altul, tot mai mic dacă se repetă. Numai la un drop mare capetele se ridică drept în sus.
- **Măsurat pe calculator** (lumina medie a peretelui înainte și în primele 0,6 s, pe o variantă de lucru): Sandstorm 31 → 60 %, piesa de petrecere 11 → 50 %, ultimul film 16 → 51 %, Levels 14 → 64 %. Cele două filme cu balade au ieșit la fel ca înainte.
- **Clipiri** (varianta publicată, pe 6 din cele 11 înregistrări; măsurarea a fost oprită la cererea proprietarului): panourile și fiecare cap cel mult 3 pe secundă. Capetele luate împreună ajung o dată la 4, în Party, ca în 5.9.3.
- **Neverificat**: instalația reală, modul Zi și suita completă. `ReleaseTest` e scris, dar nu a fost rulat până la capăt. Testele cu limite vechi (`CrescendoTest`, `DaylightTest`, `DropWhiteTest`, `FineHeadsTest`) pică și pe 5.9.3.

## 29. Aplicația simplificată și atmosferele lente (6.0)

- **Super Sync e implicit.** La deschidere, dacă luminile nu merg deja, aplicația alege singură Super Sync 2.0, fără clipiri rapide. Întrebarea despre epilepsie apare numai când se pornește comutatorul „La maxim la drop”. Limita de o oră rămâne.
- **Șase atmosfere lente.** Merg în modul Lounge, cresc ușor cu vocea și cu basul, iar capetele stau la aproximativ jumătate din putere (0,53–0,57 în simulare, față de aproximativ 0,2 la scenele Lounge). Se sting o clipă numai când își schimbă culoarea sau modelul.
- **Lava lamp** este un efect nou: trei picături pe fiecare panou, urcă, se unesc și coboară în 24–52 s. Culorile fac un cerc complet în 5–7 minute.
- **Heads** are cinci reglaje. Valorile puse fin de mână rămân până la prima atingere a unui buton.
- **Poziționarea headsurilor.** Înainte, desenul mișca unghiurile motoarelor: aceeași atingere muta lumina cu centimetri sau cu metri. Acum desenul e tavanul, în metri, văzut cu fața la televizor (`core/RoomPlan.kt`), iar punctul nu mai sare la deget. În simulare, cu locurile salvate la cabană, o tragere de 1 m la dreapta și 1 m spre perete a mutat locul salvat cu 1,00 m și 1,00 m. Sensul stânga–dreapta se află dintr-o întrebare. Pentru al doilea head, locurile neînvățate încă pornesc de unde le-a arătat primul.
- **Ce s-a verificat:** compilarea, o plimbare prin paginile noi și poze cu cele șase atmosfere, în simulare. **Ce nu:** suita completă, instalația reală. Drop-ul din 5.9.4 nu a fost modificat.
- **Teste depășite de noua navigare:** cele care caută butonul „▶  PORNEȘTE LUMINILE” sau întrebarea la fiecare pornire (de exemplu `SyncScreensTest.everyStartAsks` și `oneTapFromTheFirstPage`). Trebuie rescrise.

## 30. „La maxim la drop” implicit (6.1)

- La cererea proprietarului, clipirile rapide din părțile puternice pornesc direct, fără întrebare, dar numai pe telefonul pe care s-a introdus PIN-ul din Setări. Aplicația se instalează liber prin codul QR, deci pe celelalte telefoane rămân oprite.
- Se opresc pe moment de pe prima pagină și definitiv din Setări → Siguranță. Alegerea se ține minte pe telefon și nu se exportă.
- Neschimbat: limita de cel mult o oră pe pornire; în Guest Mode și din telecomandă nu pornesc niciodată.
- Verificat doar prin compilare, la cererea proprietarului.

## 31. Voice Wave (6.3)

- `core/VoiceLight.kt`: `VoiceEar` măsoară cât de tare e zona vocii (250–4000 Hz) față de nivelul ei obișnuit în piesă și cât stă în fața tobei și a basului; `VoiceLight` o desenează din mijloc în sus și în jos; `VoiceWave` e același lucru ca efect separat.
- Măsurat în simulare, pe trei înregistrări (câte 100 s): vocea conduce 40 %, 31 % și 68 % din timp. Partea aprinsă în acele momente: jumătate din timp peste 73–78 %, 10 % din timp sub 50–70 %. Socotit pe toată piesa, mijlocul e 58–75 %.
- Lumina se ridică de cel mult trei ori pe secundă; pe fiecare jumătate de perete s-au numărat cel mult 3 clipiri pe secundă.
- **Limită:** nu deosebește vocea de un instrument din aceeași zonă. **Neverificat:** instalația reală și suita completă de teste.

## 32. Super Sync AI (7.0)

- **Modelul.** YAMNet (521 de feluri de sunet, 4,1 MB), rulat cu LiteRT 1.4.1, motorul de sub MediaPipe. Biblioteca MediaPipe Tasks ar fi adăugat circa 21 MB de cod nativ pentru fiecare tip de procesor, față de 2,6–4,3 MB. APK-ul are 16,6 MB (6.3: 9,4 MB).
- **Clase.** Modelul nu are „Male singing” și „Female singing”; se folosesc Singing, Choir, Chant, Mantra, Child singing, Synthetic singing, Rapping, Humming, Vocal music și A capella. Scorurile pentru cântat sunt mici când sună și orchestra (cel mult 0,15 pe filmele de la cabană), de aceea se citesc pe scară logaritmică (`core/AiEar.kt`).
- **Ascultarea** (`AiListener.kt`) folosește captura existentă, pe un fir separat: de 5 ori pe secundă, de 2 ori sau o dată când telefonul e încet ori se încălzește. Lumina nu așteaptă niciodată după ea. Dacă modelul nu pornește, vocea se ghicește după sunet, ca în 6.3; după două porniri întrerupte, AI-ul rămâne oprit până e pornit de mână.
- **Straturile** (`core/AiStage.kt`): fundal (efectul curent, mai stins), bas, toba mică, melodie, cinele, accent, voce. La drop, crescendo și clipiri rapide peretele rămâne al imaginilor din Super Sync 2.0.

| Înregistrare (90 s) | Strat vocal activ | Partea aprinsă atunci (p10 / p50 / p90) | Lumina medie, AI / clasic | Clipiri pe secundă, cel mult |
|---|---|---|---|---|
| Gaga | 84 % | 0,35 / 0,59 / 0,79 | 0,229 / 0,244 | 0 |
| Sandstorm | 8 % | 0,29 / 0,69 / 0,79 | 0,185 / 0,216 | 3 |
| Piesa de reglaj (fără voce) | 3 % | 0,74 / 0,79 / 0,83 | 0,204 / 0,223 | 3 |
| Piesa de petrecere | 50 % | 0,49 / 0,63 / 0,79 | 0,242 / 0,257 | 3 |

- **Conversație fără muzică** (voce sintetică, română și engleză): strat vocal 0,00. Vorbit peste muzică la fel de tare: cel mult 0,01; vorbit încet peste muzică tare: 0,11–0,17.
- Rezultatele modelului au fost calculate pe calculator, la jumătate de secundă, și date motorului cu întârzierea unei ferestre. **Neverificat:** modelul pe telefon (timp, căldură, baterie), instalația reală, serile lungi, suita completă de teste.
- **Nefăcut din cerere:** metadate noi pentru efecte (rămâne catalogul măsurat din 4.0), întârziere separată pentru benzi WLED (nu sunt instalate), vocea nu schimbă mișcarea headsurilor.

## 33. Patru desene pentru voce (7.1)

Pe perete, vocea din 7.0 arăta ca două blocuri de culoare care se umflau. `core/VoiceShow.kt` o înlocuiește: silabele pornesc ceva, înălțimea notei mută mijlocul desenului, nota ținută tremură (cu altă fază în fiecare loc, ca peretele întreg să rămână egal), iar fundalul se stinge mai mult cât se cântă.

| Desen, pe înregistrarea Gaga (70 s) | Lumina medie | Clipiri pe secundă, cel mult |
|---|---|---|
| Undă | 0,206 | 0 |
| Valuri | 0,160 | 0 |
| Corzi | 0,222 | 0 |
| Artezian | 0,160 | 0 |

Măsurat doar în simulare și doar pe această piesă. Pe peretele adevărat nu a fost văzut încă.

## 34. Headsurile urmează vocea (7.2)

Prima încercare doar adăuga lumină. La refrenul din Gaga razele erau deja la maxim 38 % din timp, deci creșterea nu se vedea. Acum factorul merge în ambele sensuri: peste 1 la voce plină, sub 1 la șoaptă și între cuvinte, cu un head care conduce fraza și unul care stă puțin în urmă. Factorul doar înmulțește: o rază stinsă rămâne stinsă. La puls puternic, drop, crescendo și fără muzică nu are efect.

| Simulare, 80 s | Lumina la voce slabă, fără → cu | La voce tare | Diferența dintre heads |
|---|---|---|---|
| Gaga | 0,62 → 0,54 | 0,86 → 0,90 | 0,06 → 0,10 |
| Piesa de petrecere | – | 0,61 → 0,73 | 0,04 → 0,11 |
| Sandstorm (voce 7 % din timp) | 0,28 → 0,28 | 0,65 → 0,69 | 0,05 → 0,07 |

Drumul headsurilor este același cu și fără voce, iar clipirile rămân la cel mult 3 pe secundă. Efectul e discret la reglajul din mijloc. Nu a fost văzut pe instalația reală.

## 35. Desene în pauze (7.3)

`core/PauseShow.kt`: patru gesturi pentru ultima bătaie dinainte de drop și opt desene liniștite pentru pauzele mai lungi, doar cu AI-ul pornit („Clasic” rămâne cu întuneric). La drop, la clipiri rapide și în liniște nu au efect. Headsurile rămân slab aprinse în pauzele lungi. Aceleași desene sunt și atmosfere lente („Relax AI”, „Cer înstelat”, „Ninsoare”).

Comutatorul clipirilor rapide arăta „oprite” după fiecare oprire a luminilor, deși reporneau la următoarea pornire. Acum arată alegerea proprietarului. Limitele au rămas: cel mult o oră, niciodată în Guest Mode, din telecomandă sau pe un telefon fără PIN.

**Netestat:** versiunea a fost doar compilată și recitită, la cererea proprietarului, care o verifică direct pe instalație. Lumina desenelor și numărul de clipiri nu au fost măsurate.

## 36. Parte din aplicația GeoVila (7.4)

`Embed.kt` este tot ce vede aplicația GeoVila: `status` (ce atmosferă merge, BPM, lumina, șemineul, boxa), `run` (o comandă) și `intent` (o singură pagină, cu drum înapoi). `run` întoarce „nu” când Android trebuie să întrebe ceva (microfon, sunetul telefonului), iar GeoVila deschide pagina luminilor, care întreabă și pornește. Lumina caldă și atmosferele lente pornesc fără întrebare; fără sunet nu urmează muzica până nu se dă acordul.

În GeoVila, deschiderea paginii luminilor nu le aprinde singură. Regulile de siguranță sunt aceleași: clipirile rapide cer întâi PIN-ul pe telefonul respectiv. Motorul de lumini nu a fost schimbat.

**Netestat pe telefon:** versiunea a fost compilată și recitită, la cererea proprietarului.
