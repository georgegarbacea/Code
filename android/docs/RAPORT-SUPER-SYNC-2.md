# Super Sync 2.0 – raport de performanță (4.7.0)

**Cum s-a măsurat.** Șaptesprezece piese de laborator, cu bătăi, tobe și dropuri știute dinainte, au trecut prin analizorul de sunet și prin motorul
de lumini adevărat, cadru cu cadru (60 pe secundă), până la culorile fiecărui pixel și la octeții DMX. Se compară momentul în care lumina *pleacă* cu
momentul adevărat al loviturii. Tabelul e scris de testul `SuperSync2Test` în `docs/RAPORT-SUPER-SYNC-2.tabel.md`; se reface cu `WRITE_DOCS=1 ./gradlew testDebugUnitTest --tests '*SuperSync2Test*'`.

**Ce nu s-a măsurat:** nimic pe panourile, capetele, routerul sau telefonul din cabană. Vezi partea a treia.

## 1. Măsurat în laborator

| Piesa de laborator | Bătăi găsite | Tobe găsite | Dropuri | Lumina panourilor față de lovitură | Lumina capetelor | Fulgerări pe secundă, perete / cap | Efecte | Mișcări | Repetiție | Viteza cea mai mare pan / tilt (°/s) | Mișcare medie (°/s) | Un cadru |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| club 126.0 | 100 % | 99 % | 2 din 2 | 33 ms (-31) | 33 ms | 3 / 3 | 13 | 14 | 15 | 320 / 173 | 76 | 1.1 ms |
| drum and bass 174 | 61 % | 87 % | 2 din 2 | 28 ms (+22) | 27 ms | 3 / 3 | 9 | 12 | 12 | 319 / 168 | 58 | 1.4 ms |
| slow ballad 72 | 100 % | 100 % | 0 din 0 | 16 ms (+17) | – | 2 / 1 | 7 | 6 | 14 | 44 / 162 | 3 | 1.3 ms |
| fast 150 | 100 % | 98 % | 0 din 0 | 33 ms (-33) | 33 ms | 3 / 3 | 10 | 11 | 22 | 320 / 172 | 139 | 1.4 ms |
| strong bass 100 | 100 % | 100 % | 0 din 0 | 33 ms (-33) | 33 ms | 3 / 2 | 6 | 6 | 13 | 319 / 170 | 88 | 1.2 ms |
| weak bass 110 | 100 % | 100 % | 0 din 0 | 31 ms (-32) | 31 ms | 3 / 3 | 6 | 6 | 15 | 319 / 163 | 67 | 1.3 ms |
| tempo change | 91 % | 98 % | 0 din 0 | 31 ms (-29) | 29 ms | 3 / 3 | 7 | 7 | 17 | 319 / 172 | 111 | 1.2 ms |
| pauses | 98 % | 98 % | 0 din 0 | 25 ms (-25) | 25 ms | 3 / 3 | 8 | 9 | 15 | 319 / 260 | 95 | 1.4 ms |
| rising energy | 95 % | 100 % | 0 din 0 | 33 ms (-33) | 33 ms | 3 / 3 | 8 | 9 | 12 | 319 / 172 | 99 | 1.2 ms |
| false drop | 100 % | 100 % | 0 din 0 | 33 ms (-33) | 33 ms | 3 / 3 | 6 | 8 | 20 | 319 / 171 | 66 | 1.1 ms |
| no percussion | – | – | 0 din 0 | – | – | 0 / 0 | 9 | 7 | 18 | 30 / 162 | 2 | 1.2 ms |
| the drum comes last | 100 % | 100 % | 1 din 1 | 33 ms (-31) | 33 ms | 3 / 3 | 14 | 14 | 15 | 319 / 172 | 87 | 1.3 ms |
| noise | – | – | 0 din 0 | – | – | 0 / 0 | 4 | 4 | 0 | 29 / 22 | 1 | 0.9 ms |
| applause | – | – | 0 din 0 | – | – | 1 / 1 | 6 | 6 | 0 | 51 / 22 | 2 | 1.2 ms |
| talking | – | – | 0 din 0 | – | – | 3 / 1 | 7 | 7 | 0 | 179 / 57 | 17 | 1.2 ms |
| volume change | 100 % | 100 % | 0 din 0 | 25 ms (-24) | 25 ms | 3 / 3 | 7 | 8 | 10 | 319 / 171 | 116 | 1.2 ms |
| long climb 126 | 96 % | 99 % | 1 din 1 | 33 ms (-33) | 33 ms | 3 / 3 | 21 | 19 | 14 | 319 / 173 | 62 | 1.4 ms |

Energia piesei cu urcare lungă, la fiecare 15 secunde: 12 16 20 30 33 24 81 99 85 92 99 99 44 18 60 99 99 73

Cum se citește:

* «Lumina panourilor»: eroarea mediană, apoi în paranteză semnul (minus = lumina pleacă înaintea loviturii, ca să ajungă la timp). Ținta era sub 50 ms.
* La zgomot, aplauze și vorbit nu există bătăi, deci nu e nimic de comparat. Contează ca lumina să nu creadă că e petrecere.
* «Un cadru» este timpul de calcul pe calculatorul de test, cu mai multe probe deodată. Pe telefon nu a fost măsurat; îl arată aplicația, în «De ce? → Viteza».

### O seară întreagă (24 de minute, 14 piese la rând)

| | |
|---|---|
| Efecte diferite | 95 |
| Mișcări ale capetelor | 28 din 28 |
| Palete | 19 din 20 |
| Accente | 27 |
| Feluri de drop | 10 în 17 dropuri, niciodată același de două ori la rând |
| Cel mai des folosit efect | de 3 ori |
| Cel mai repede a revenit un efect | după 87 de secunde |
| Scorul de repetiție (0 = nimic la fel) | 15 din 100 |

### Presetările (câte trei piese fiecare)

| | Mișcarea capetelor | Lumina panourilor |
|---|---|---|
| Chill | 19 °/s | 0,29 |
| Echilibrat | 36 °/s | 0,40 |
| Club | 94 °/s | 0,45 |
| Festival | 106 °/s | 0,50 |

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
