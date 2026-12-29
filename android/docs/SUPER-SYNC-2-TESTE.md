# Super Sync 2.0 – probele de la cabană

Tot ce urmează se face cu telefonul care comandă luminile (T1) și cu un al doilea telefon care filmează (T2).
Aplicația a fost verificată numai în simulare; probele acestea arată cum se poartă aparatele adevărate.

## 0. Înainte (2 minute)

1. Instalează versiunea 5.6.0. În *Setări*, apasă **Verifică totul**: panourile și convertorul capetelor trebuie să răspundă.
2. Capetele: *Heads → Reglaje*, alb în mijlocul peretelui din spatele lor. Dacă unul bate spre oameni, oprește-te aici și refă așezarea lor din *Heads → Reglaje*.
3. Stai lângă T1. **STINGE TOT** stinge panourile în circa un sfert de secundă și capetele imediat.

## 1. Merge? (5 minute)

*Lumini → SUPER SYNC 2.0 → Pornește.* Nu e niciun stil de ales. La întrebarea «La maxim când ritmul e puternic?» răspunde «Da» numai dacă toți cei din cameră știu
că vor fi clipiri rapide, nu sunt copii sau adolescenți în cameră și nimeni nu are epilepsie sau nu e sensibil la lumini; altfel, «Fără clipiri rapide». Pune o piesă obișnuită, apoi una lentă, apoi una cu drop.

| Ce urmărești | Bine | Nu e bine |
|---|---|---|
| Fără muzică | lumină aproape stinsă după câteva secunde | rămâne tare |
| Piesă lentă | perete aproape întunecat, câteva lumini difuze care se plimbă încet; capetele abia luminează | bătăi, salturi de lumină, capete care aleargă |
| Piesă blândă, cântată liber (de exemplu cea din film) | de la început la sfârșit mișcare lentă; lumina crește și scade cu vocea, culoarea se schimbă cam odată cu acordul | capete care aleargă, rafale: apasă «🐢 Mai lin» (în *Avansat*) și scrie-mi piesa și minutul |
| Muzică de club, prima dată | capetele și panourile prind viteză în cel mult 5 secunde de când intră toba; rafalele rapide mai așteaptă, cam până la secunda 15 | după 10 secunde de tobă e tot lentă: apasă «🔥 Mai alert» (în *Avansat*) și scrie-mi piesa |
| O piesă cu strofă lină și refren tare | în strofă plimbare ușoară, la refren mișcare multă, apoi iar lin; bara «Ritmul muzicii» crește și scade odată cu ce auzi | luminile rămân la fel toată piesa, sau aleargă încă la 5 secunde după ce s-a oprit toba |
| ☀️ Zi, cu lumină afară (aplicația pornește pe 🌙 Noapte, Ziua o alegi tu) | panourile și capetele se văd clar mai tare decât pe 🌙 Noapte, în aceleași culori | nu se vede nicio diferență, sau culorile sunt altele |
| Ritm puternic, cu «Da, la maxim» | clipiri scurte pe bătaie, în culorile panourilor; din când în când o rafală; capetele se plimbă pe tavan și aproape stau pe bătaie | clipește pe lângă ritm, rămâne aprins între lovituri, alb pe peretele cu televizorul, raza ajunge prea departe pe tavan (mută *Heads → Reglaje → «Se opresc mai devreme pe tavan cu»*) sau acoperă panourile (mută «Cât de tare bate culoarea capetelor») |
| Drop mare | vreo 4 secunde amândouă capetele stau nemișcate, drept în sus, și clipesc alb; panourile se văd în continuare | albul se vede cât capetele încă se mișcă; albul acoperă panourile (mută «Cât de tare bate albul capetelor») |
| Refren / drop | lumină mare, mișcare largă, puțin întuneric chiar înainte de drop | arată ca strofa |
| Cinci minute la rând | nu recunoști aceeași imagine de două ori | se repetă |
| Capetele | doar pe peretele din spate, pe tavan (sau pe podeaua din fața lor) | lumină în ochi: **STINGE TOT** |

Apasă butoanele de la «Cum ți se pare acum?» chiar în clipa în care ceva îți place sau te deranjează: contează ce rula atunci.

## 1b. Boxa Bluetooth (1 minut) – întâi asta, dacă muzica iese pe boxă

Când muzica e luată „Din telefon”, aplicația o aude înaintea camerei și trebuie să aștepte boxa. *Boxă și muzică → Luminile pe ritmul boxei → Măsoară
întârzierea boxei*, cu muzica pornită, tare, și **fără să filmezi cu același telefon** (camera ia microfonul). Scrie cu câte milisecunde întârzie boxa; de
atunci luminile așteaptă atât. La «Automat» aplicația măsoară și singură, la începutul showului și apoi la câteva minute.

## 2. Cât întârzie lumina (3 minute) – proba cea mai importantă

1. Oprește boxa Bluetooth și muzica. Dă volumul lui T1 la maxim.
2. T2: cameră, **slow motion (240 de cadre)**, să se vadă și panourile, și peretele luminat de capete. T1 stă lângă T2.
3. T1: *Super Sync 2.0 → Probe → Pornește clicul și lumina*. Filmează 15 secunde. Oprește.
4. Trimite-mi filmul, sau pe un calculator:

```
python3 android/tools/film_sync.py film.mp4 --perete 0.1,0.2,0.5,0.7 --capete 0.6,0.1,0.9,0.5
```

Cele patru numere sunt colțurile zonei din imagine, în părți din lățime și înălțime. Unealta spune cu câte milisecunde după clic se aprind
panourile și cu câte capetele, și ce cursor se schimbă în *Avansat → Timpii*. Unele telefoane păstrează filmul în slow motion încetinit și în
fișier; atunci clicurile nu se mai aud la 1,2 secunde și unealta spune că nu le găsește: filmează normal, la 60 de cadre.

## 3. Proba de sincron cu muzică (5 minute)

1. T2 începe să filmeze (60 de cadre pe secundă, sunetul pornit).
2. T1: *Probe → Începe proba*. Se aud patru clicuri și se văd patru clipiri albe: ele leagă filmul de jurnal.
3. Pune piesa. La sfârșit apasă **Gata**, apoi **Trimite fișierul**: e un `.jsonl` cu ritmul, deciziile și comenzile. Nu are sunet, nume, adrese sau parole.
4. `python3 android/tools/film_sync.py film.mp4 sesiune.jsonl --perete … --capete …`

Ținta: eroarea mediană față de tobă sub **50 ms**.

## 3b. Ține minte piesa? (un sfert de oră)

1. Pornește **Super Sync 2.0** și pune o piesă întreagă, cel puțin 40 de secunde. Pe pagina *Show* scrie întâi «Ascult dacă știu piesa…», apoi «Piesă nouă: o țin minte pentru data viitoare».
2. Lasă o pauză de două secunde (sau pune altă piesă) și pune din nou prima piesă.
3. După circa 10 secunde trebuie să scrie «Știu piesa: lumina urmează fiecare lovitură a ei». Notează după cât timp a apărut.
4. Filmează un minut cu piesa a doua oară, cu peretele și capetele în cadru, și încă unul cu o piesă pe care nu a mai auzit-o.
5. *Avansat → Piesele ținute minte* arată cât a adunat. «Uită toate piesele» le șterge.

Înainte de o petrecere se poate pune o dată lista de piese, cu Super Sync pornit: seara le știe pe toate.

## 3c. Basul, dropul și capetele până la ușă (5 minute)

1. *Heads → Setarea capetelor*: la fiecare cap trebuie arătat locul «Spre ușă». Fără el, capul nu știe până unde să meargă.
2. Pune o piesă cu drop. Unde basul e slab lumina trebuie să fie mai mică; când intră basul, tot peretele și amândouă capetele se aprind deodată.
3. Pune piesa a doua oară: înainte de drop trebuie să fie o bătaie de întuneric (circa o jumătate de secundă), apoi lumina plină chiar pe lovitură.
4. Stai pe locul unde se dansează și uită-te spre capete. Dacă raza te prinde în ochi, oprește *Heads → Reglaje → «Tot tavanul, până la locurile arătate»*.

## 3d. Basul și crescendo-ul din 4.9 (10 minute)

1. Pune o piesă cu bas clar (de exemplu Sandstorm). Filmează un minut cu panourile și capetele în cadru, cu sunetul pornit. Lasă piesa să se termine.
2. Pune **aceeași piesă a doua oară**. Când scrie «Știu piesa», filmează din nou același minut. Trimite-mi amândouă filmele.
3. Ce trebuie să vezi: la fiecare lovitură de bas cresc deodată tot peretele și amândouă capetele, iar desenul merge mai departe. Înainte de drop peretele se umple, capetele urcă și bara de pe pagina *Show* scrie «Crescendo».
4. Pune o piesă lentă cu voce: lumina trebuie să respire moale cu basul, capetele să plutească încet, iar în rază să se învârtă un model. Uită-te dacă modelul chiar se învârte și dacă viteza e plăcută: pe capul adevărat nu a fost văzut încă.
   Mută cursorul *Show → «Mișcarea capetelor»* și notează unde îți place mai mult.
5. Dacă ți se pare mai rău decât înainte: *Avansat → Bătaia → «Motorul nou de sincronizare»* oprit și cursorul «Mișcarea capetelor» la capăt = ca în 4.8. Pune aceeași piesă și compară.

## 3e. Panourile pe sunet, din 5.0 (10 minute)

1. Pune piesa cu Lady Gaga, de la început, pe *Noapte*. Uită-te la perete, nu la telefon: când intră basul trebuie să se lumineze altă parte a peretelui decât atunci când se aude numai vocea, iar cinelele altă parte. Unde anume se schimbă la fiecare frază (sunt paisprezece feluri).
2. Pe pagina *Show*, sub «Ritmul muzicii», cele douăsprezece bare arată ce aude aplicația chiar atunci: basul în stânga, vocea la mijloc, cinelele în dreapta. Barele și peretele trebuie să meargă la fel. Dacă barele merg și peretele rămâne în urmă, fă proba 2 (întârzierea luminii).
3. **Lumina capetelor la ritm lent.** La o strofă, mută cursorul cu același nume (*Show*) până îți place și notează cifra. La ritm puternic nu schimbă nimic.
4. **Sfârșitul.** Lasă piesa să se termine, apoi oprește alta brusc, la mijloc. Lumina trebuie să se stingă în mai puțin de o secundă, fără alb. Dacă vine un clip publicitar imediat după piesă, e normal să pornească iar.
5. **Refrenul.** La o piesă cu strofă și refren clare, uită-te dacă la al doilea refren revin culorile primului. În restul piesei culorile trebuie să se schimbe la cel mult 40–50 de secunde.
6. **Petrecerea pregătită.** *Show*, jos → «Pregătește petrecerea»: alege două-trei piese din telefon și așteaptă «Gata». Pune-le: trebuie să scrie «Știu piesa» după vreo 10 secunde. Merge numai cu fișiere din telefon, nu cu YouTube.
7. Filmează un minut de Sandstorm și un minut de Gaga, cu telefonul nemișcat și cu tot peretele în cadru, cu sunetul pornit. Trimite-mi-le: numai așa se vede dacă pe perete arată ca în simulare.

## 3f. Petrecerea elegantă, din 5.4 (10 minute)

1. *Party → «🥂 Petrecere elegantă»*, pe *Noapte*. Pune trei piese de petrecere la rând.
2. Stai unde se dansează. Capetele nu trebuie să te orbească și nu trebuie să se aprindă brusc. Dacă acoperă panourile, coboară «Cât de tare bate culoarea capetelor» (*Show*) și notează cifra.
3. Uită-te la perete la strofă și la refren: refrenul trebuie să fie mai luminos și valurile mai dese.
4. La un drop mare capetele stau drept în sus și clipesc pe rând, stânga-dreapta, colorat; nicio lumină albă.
5. Filmează un minut, cu telefonul nemișcat.

## 4. Benchmark: Eric Prydz – Opus

Aplicația nu descarcă piesa și nu are nimic scris special pentru ea. Două feluri:

* **La prima ascultare:** pornește Super Sync 2.0 și «Începe proba», apoi piesa în boxă, de la început.
* **Cu harta piesei:** dacă ai fișierul în telefon, *Probe → Alege piesa*. Apar energia la fiecare 15 secunde și dropurile. Apoi pune piesa în boxă; o recunoaște în 10–45 de secunde.

| Momentul | Energia așteptată | Ce a arătat (din «De ce?» sau din jurnal) |
|---|---|---|
| 0:00–0:45 | 10–20 % | |
| 0:45–1:30 | 20–30 % | |
| 1:30–2:15 | 30–45 % | |
| 2:15–3:00 | 45–60 % | |
| 3:00–3:35 | 60–80 % | |
| ~3:44 | drop | |

Pe piesa de laborator construită după aceeași idee (urcare lungă, fără pauză înaintea dropului) dropul e găsit, dar energia urcă în trepte, când
intră instrumentele, nu lin. Pe piesa adevărată nu am măsurat nimic.

## 5. Dacă pică Wi-Fi-ul (2 minute)

1. Cu luminile pornite, oprește Wi-Fi-ul de pe T1 pentru 20 de secunde.
2. Notează ce fac capetele. Le decide convertorul: în pagina freeDMX AP, *DMX → Connection loss*. Cu «send last valid DMX data» rămân cum erau, aprinse; fără semnal DMX fac ce au setat ele.
3. Pornește Wi-Fi-ul: spectacolul trebuie să continue singur în câteva secunde, fără resetul capetelor.

Pentru siguranță aș alege varianta în care capetele se sting; se poate face numai din pagina convertorului, nu din aplicație.

## 6. Ce nu poate face versiunea aceasta

* Întârzierile din «De ce? → Viteza» sunt **calculate, nu măsurate**. Cele adevărate vin din proba 2.
* Viteza motoarelor (80 ms până pornesc, 320 și 260 de grade pe secundă) este o estimare.
* Culorile de pe discul capetelor sunt folosite numai după ce le dai nume în *Heads → Culori*; până atunci raza e albă și culoarea vine din inel.
* Nu recunoaște genul muzicii. Pe «Automat» se ia după tempo, tobe și tărie.
* La drum and bass, tempoul e găsit corect doar în circa 60 % din timp (uneori la jumătate).
* Un remix sau o piesă cântată live nu e aceeași piesă: merge după auz până o învață și pe ea.
* Ține minte cam 20 de ore de muzică; după aceea uită întâi piesele auzite o singură dată, cele mai vechi.
* O piesă care repetă aceeași buclă e recunoscută mai târziu (până la 45 de secunde), ca să nu confunde locul.
* Peste 162 de bătăi pe minut nu fiecare bătaie primește o lovitură întreagă: cel mult 3 clipiri pe secundă, pentru ochi. Efectele **Levels MAX** și **Levels Color** nu respectă limita aceasta; ele se pornesc numai de mână.
* Vorbitul foarte tare lângă telefon poate trece circa 20 de secunde drept muzică.
* Mașina de fum nu e comandată de Super Sync.

## Piesa de reglaj

`python3 tools/test_song.py DOSAR` scrie `piesa.wav` și `piesa.json` (ce sună și când, în secunde). Piesa e compusă și sintetizată de script; nu conține înregistrări ale altora.

1. Pornește Super Sync 2.0, apoi piesa, de la început, din telefonul cu aplicația.
2. Filmează tot peretele și capetele, din același loc, fără să miști telefonul. Cele trei bipuri de la început și de la sfârșit potrivesc filmul cu partitura.
3. O dată pe *Noapte*, cu camera întunecată; o dată pe *Zi*. «La maxim» oprit la amândouă.
4. Ține minte că aplicația învață piesa: la a doua ascultare o știe. Pentru prima ascultare șterge piesa din lista celor ținute minte.
