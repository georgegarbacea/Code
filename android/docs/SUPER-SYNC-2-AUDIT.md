# Auditul Super Sync (versiunea 3.19) – de ce era monoton

Făcut înainte de Super Sync 2.0, pe codul aplicației și în laborator: melodii sintetice cu bătăi, dropuri și pauze știute dinainte, trecute prin
analizorul de sunet și prin motorul de lumini adevărat (`ReplayLab`). **Nimic de aici nu a fost măsurat pe aparatele din cabană.**

## 1. Drumul unei bătăi, de la sunet la lumină

| Pasul | Unde în cod | Cât durează | De unde știm |
|---|---|---|---|
| Microfonul adună 512 eșantioane | `ShowController.startMic` | 11,6 ms | din calcul (512 / 44100) |
| Tamponul Android al microfonului | sistem | circa 20–40 ms | **estimare**, diferă de la telefon la telefon |
| Analiza (FFT 2048, 32 benzi, kick/snare/hi-hat, BPM) | `AudioAnalyzer`, `BeatTracker` | 0,1–0,3 ms pe calculator | măsurat aici, nu pe telefon |
| Fereastra FFT „vede” lovitura | `AudioAnalyzer` | circa 10–25 ms | din calcul |
| Un cadru al motorului | `ShowEngine.step`, 60 pe secundă | până la 16,7 ms de așteptare, 0,6–1,9 ms de calcul | așteptarea din calcul, calculul măsurat pe calculator |
| Trimiterea la panouri | Art-Net, 30–60 pe secundă | până la 16–33 ms de așteptare | din calcul |
| Wi-Fi | router, controler LED | 2–20 ms, uneori mai mult | **estimare** |
| Trimiterea la capete | Art-Net → Eurolite → DMX, 30 pe secundă | până la 33 ms de așteptare + 23 ms un cadru DMX | din calcul |
| Motoarele capetelor | SOLORAY | circa 80 ms până pornesc | **estimare** (în cod: 0,08 s) |

Așteptările acestea se compensează doar dacă bătaia este *prevăzută*. În 3.19 lumina pornea pe bătaie (nu după ce o auzea) abia după patru bătăi
cu tobă la rând, și fără avans: restul drumului se adăuga ca întârziere. Capetele aveau avans pentru motoare.
Întârzierile de pe aparate se află numai cu filmul de calibrare (vezi `SUPER-SYNC-2-TESTE.md`).

## 2. De ce părea monoton

1. **Folosea 30 din 172 de efecte.** Lista de „texturi” era scrisă de mână, iar textura apărea doar la fiecare al doilea tablou. 142 de efecte nu
   erau alese niciodată de Super Sync.
2. **Alegerea asculta prea puțin muzica.** Tablourile ieșeau dintr-un „sac” amestecat pentru fiecare din trei trepte (liniștit, strofă, refren): fără
   repetiții imediate, dar fără legătură cu felul basului, cu tobele, cu partea piesei sau cu ce s-a văzut înainte.
3. **Nu exista o scară a energiei.** Trei trepte în loc de 0–100: un refren blând și vârful piesei arătau la fel.
4. **Orice lovitură de bas primea cam același răspuns.** Nu se deosebeau lovitura obișnuită, cea puternică, dubla, intrarea basului sau întoarcerea lui după pauză.
5. **Capetele se mișcau tot timpul.** Aproape la fel în strofă și în drop (în medie 63° pe secundă), pe perechi fixe „lovitură → figură”. Când totul se mișcă mereu, nimic nu mai surprinde.
6. **Nu ținea minte ce s-a văzut.** Două efecte diferite ca nume, dar la fel ca formă (două valuri, două ploi), puteau veni unul după altul.
7. **Culorile veneau din efect.** Fără paletă a serii: în mod obișnuit curcubeu, adică toate culorile odată, tot timpul. Circa 45 de efecte nu ascultau deloc de paletă.
8. **Nu păstra lumină pentru drop.** Nici reducere înainte, nici plafon pe pasajele medii.
9. **Dropul era ratat pe piesele fără o pauză clară:** în laborator 0 din 2 pe piesa de club, 0 din 1 pe piesa cu urcare lungă.

## 3. De ce se pierdea uneori sincronizarea

* Lumina panourilor nu avea avans față de bătaie, capetele aveau (0,08 s, o estimare). Pe drumuri diferite, unele se puteau vedea înaintea celorlalte; se corecta doar de mână, cu „Potrivire panouri + capete”.
* În primele bătăi, după pauze și când toba lipsea o măsură, panourile reacționau după sunet, nu pe bătaie.
* Peste 162 BPM două bătăi sunt mai apropiate decât pauza de siguranță de 0,37 s dintre lovituri, deci nu fiecare bătaie poate primi o lovitură întreagă. Limita aceasta rămâne și în 4.0: e pentru ochi.

## 4. Ce lipsea din analiză

Existau: 32 de benzi, nivel, BPM cu încredere, faza bătăii, măsura, kick / snare / hi-hat, urcare, pauză, drop, 7 părți ale piesei.
Lipseau: 8 benzi numite, energie 0–100, vârf / factor de creastă / centru de greutate / rolloff / noutate / repetiție, tipurile de bas, probabilități pe părți,
ferestre de 50 ms … 60 s, explicația deciziilor.

## 5. Efectele

* Tabelul întreg, cu ce face și cum a fost măsurat fiecare, este în [`CATALOG-EFECTE.md`](CATALOG-EFECTE.md).
* **Un efect era negru:** „bounce” nu desena nimic pe peretele cu 12 profile. Reparat.
* Restul se desenează; câteva sunt prea întunecate sau prea rare ca fond și sunt folosite doar ca accente ori alese de mână.

## 6. Ce era bine și a rămas

* Aplicația desenează fiecare pixel și îl trimite prin Art-Net, deci efectele chiar pot fi suprapuse (nu e nevoie de „programe” ale controlerului).
* Limitele capetelor, zonele interzise, ochii dansatorilor, plafonul de putere, limita de 3 fulgerări pe secundă, stingerea imediată.
* **Super Sync-ul vechi rămâne în aplicație**, neschimbat: „🎼 Super Sync”.

## 7. Ce s-a schimbat, pe scurt

| | 3.19 | 4.0 (laborator) |
|---|---|---|
| Efecte diferite într-o seară de 47 de minute | cel mult 30 | 121–125 |
| Figuri ale capetelor | 13 | 27–28 |
| Palete | cele ale efectelor | 12, alese după energie și partea piesei |
| Dropuri găsite: club / urcare lungă | 0 din 2 / 0 din 1 | 2 din 2 / 1 din 1 |
| Călătoria capetelor | 63° pe secundă, mereu | circa 30° pe secundă în medie, mult mai mult la drop |
