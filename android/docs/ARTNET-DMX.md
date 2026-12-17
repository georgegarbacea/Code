# Configurare Art-Net și DMX

Telefonul trimite Art-Net (UDP, port 6454) direct către două echipamente din rețeaua Wi-Fi a casei:

| Echipament | Rol | Adresă implicită în aplicație |
|---|---|---|
| BanlanX **SP801E** | benzile LED (12 profile, 4 porturi) | `192.168.68.103` |
| **Eurolite freeDMX AP** (Wi-Fi → DMX) | cele două moving head-uri Fractal Lights SOLORAY 100W | de completat (Setări → Rețea) |

Telefonul, SP801E și convertorul trebuie să fie în aceeași rețea (aceeași subrețea, nu rețeaua de oaspeți). Rezervă în router adrese IP fixe pentru ambele echipamente.

## 1. Benzile LED – SP801E

Controlerul a fost verificat în sesiunile cu aplicația Windows: răspunde la ArtPoll ca `SP801E_109D94`, are 4 porturi și primește Art-Net doar în modul **Art-Net** din aplicația BanlanX.

### Setări în BanlanX (cele folosite acum)

| Setare | Valoare |
|---|---|
| Mod | **Art-Net** (nu Regular) |
| Channels per Universe | **510** |
| Start Universe | **0 : 0 : 1** |
| Port 1 / 2 / 3 / 4 – Uni Count | **2** → universuri 1–2, 3–4, 5–6, 7–8 |

După orice modificare, închide aplicația BanlanX și verifică să fi rămas pe Art-Net.

### Maparea din aplicație (ca în Windows, cu panoul din stânga inversat)

| Port | Profile (implicit) | Sens DATA | Pixeli | Universuri |
|---|---|---|---|---|
| 1 | 3, 2, 1 | ↑ ↓ ↑ | 3 × 28 = 84 | 1, 2 |
| 2 | 6, 5, 4 | ↑ ↓ ↑ | 84 | 3, 4 |
| 3 | 7, 8, 9 | ↑ ↓ ↑ | 84 | 5, 6 |
| 4 | 10, 11, 12 | ↑ ↓ ↑ | 84 | 7, 8 |

- **28 de pixeli pe profil** este valoarea măsurată pe instalație.
- **Panoul din stânga e cablat invers** (din 1.8.4 implicit): în fiecare grup de trei, DATA intră prin profilul din dreapta (3, respectiv 6). O instalare mai veche cu ordinea implicită neschimbată e corectată automat la actualizare; o ordine modificată de mână rămâne neatinsă.
- SP801E aprinde un port doar după ce primește **toate** universurile lui. De aceea aplicația trimite mereu 2 universuri complete (512 canale) pe port, chiar dacă 84 de pixeli încap într-unul.
- **Potrivire automată** (activă implicit): aplicația citește din răspunsurile ArtPoll universurile configurate în BanlanX și își potrivește singură porturile.
- **Ordinea reală în lanț și sensul fiecărui profil** depind de cablare. Le preiei în unul din două feluri:
  1. **Import din Windows:** în LumiBeat Studio, *Setări → Exportă configurația…*, copiezi fișierul pe telefon, apoi *Setări → Benzi LED → Importă configurația*. Se preiau porturile, ordinea, sensul, pixelii, universurile și IP-ul.
  2. **Asistentul de calibrare** din aplicație (*Setări → Benzi LED*), stând în fața peretelui.

## 2. Moving head-uri – Eurolite freeDMX AP + 2 × Fractal Lights SOLORAY 100W

Totul merge prin Wi-Fi-ul cabanei: fără cablu de rețea, fără router în plus, fără consolă DMX.

```
telefon ──Wi-Fi (Art-Net, UDP 6454, unicast)──▶ freeDMX AP ──DMX OUT──▶ SOLORAY stânga ──▶ SOLORAY dreapta ──▶ terminator
```

### Convertorul freeDMX AP (verificat cu manualul Eurolite nr. 51860130, v1.4)

Ce spune manualul: are Art-Net, un univers (512 canale), ieșire DMX XLR cu 3 pini, merge ca punct de acces propriu sau ca și client într-o rețea existentă, doar pe **2,4 GHz**. Din fabrică: rețea proprie `freeDMX_AP_xxxxxx` fără parolă, pagină de configurare la `192.168.4.1`, Art-Net **Net 0 / Subnet 0 / Univers 0**, ieșire DMX la 44 Hz.

1. Alimentează convertorul (adaptorul lui de 12 V).
2. Conectează telefonul la rețeaua `freeDMX_AP_…` și deschide în browser `192.168.4.1`.
3. Fila **Network**: alege Wi-Fi-ul cabanei, scrie parola, lasă adresa pe DHCP, **Save configuration**. Ledul *NET ACTIVE* clipește, apoi rămâne aprins.
4. Întoarce telefonul pe Wi-Fi-ul cabanei. În aplicație: *Setări → Rețea → Convertor Wi-Fi → DMX* → **Testează conexiunea**. Convertorul apare în listă cu adresa lui; apasă **Folosește** (sau scrie adresa de mână).
5. În router, rezervă adresa convertorului, ca să nu se schimbe.
6. Fila **Artnet** a convertorului: Net, Subnet și Univers trebuie să fie aceleași ca în aplicație (implicit 0, 0, 0 în ambele).
7. Fila **DMX → Connection loss**: alege ce se întâmplă când se pierde legătura (vezi secțiunea 4).

Dacă ai greșit rețeaua: butonul îngropat *CONNECTIVITY*, apăsat scurt, repornește rețeaua proprie a convertorului; ținut ~10 secunde revine la setările din fabrică.

Ce face aplicația:
- trimite **unicast** (doar către adresa convertorului), 30 de cadre pe secundă cât timp ceva se mișcă și 4 pe secundă când cadrul nu se schimbă – mișcări line fără să încarce Wi-Fi-ul;
- **Testează conexiunea** caută convertorul cu ArtPoll (și, dacă nu răspunde la ArtPoll, verifică pagina lui web); merge și înainte de START;
- **Diagnostic DMX**: cadre trimise pe secundă, erori de trimitere, de când a răspuns ultima dată convertorul;
- la întreruperea Wi-Fi-ului reia singură transmisia când revine rețeaua.

### Proiectoarele (lanț DMX)

| Proiector | Mod DMX | Adresă de start | Canale ocupate |
|---|---|---|---|
| Moving Head stânga | 13 canale | **001** | 1–13 |
| Moving Head dreapta | 13 canale | **014** | 14–26 |

Adresa se pune din meniul fiecărui proiector și trebuie să fie aceeași în *Setări → Proiectoare* (acolo se pot schimba). Cabluri DMX cu 3 pini: DMX OUT al convertorului → DMX IN primul proiector → DMX OUT → DMX IN al doilea → terminatorul (120 Ω) în DMX OUT-ul ultimului.

Proiectoarele nu sunt pe peretele cu LED-uri, ci deasupra canapelelor. În *Setări → Proiectoare → Unde sunt montate proiectoarele* alegi peretele; alegerea schimbă doar planul camerei desenat în aplicație.

### Profilul DMX al SOLORAY 100W – tabelul de canale LIPSEȘTE

Ce publică producătorul (fractallights.com, produsul L1910214) și este în aplicație: DMX512 cu **13 canale**, pan **540°**, tilt **270°**, modul LED alb de 100 W, 9 culori + alb, 13 gobo-uri + deschis, o prismă 6+12, inel LED RGB, dimmer 0–100 %, stroboscop. **Nu are focus motorizat menționat.**

Ce nu a putut fi obținut: **tabelul celor 13 canale** (ce canal face ce și valorile DMX ale fiecărei culori, gobo și prisme). Linkul „Download manual” de pe pagina producătorului duce la un fișier șters de proprietar, iar altă sursă oficială nu există. De aceea profilul din aplicație **nu are niciun canal atribuit și nicio valoare de roată**: nimic nu a fost ghicit. Cât timp profilul este incomplet, aplicația nu comandă proiectoarele (trimite doar zero pe canalele lor), iar în Party Studio ele apar doar în simulare.

Cum se completează, din manualul tipărit din cutie (pagina cu tabelul DMX, modul 13 canale):
1. *Setări → Proiectoare → Editează profilul DMX*: scrii numărul canalului pentru fiecare funcție (Pan, Pan fin, Tilt, Tilt fin, Viteză, Dimmer, Shutter, Culoare, Gobo, Prismă, Inel, Reset) și valorile DMX ale fiecărei poziții de pe roți.
2. Sau, fără manual: *Găsește canalele* – miști câte un canal, te uiți ce face aparatul, atingi ✎ și îi alegi funcția; la roți oprești cursorul pe fiecare poziție și apeși *Memorează*.
3. Verifici în *Monitor DMX* și cu *Arată centrul / limitele*, apoi bifezi **Profil verificat cu manualul**.

**Simulare:** profilul «Simulare – cap mobil generic» este un aparat inventat, cu 13 canale, pentru a încerca aplicația fără echipamente (*Setări → Proiectoare → Încearcă aplicația în simulare*). Valorile lui se văd în Party Studio și în monitorul DMX, dar **nu se transmit niciodată** către convertor. Nu este tabelul SOLORAY.

### Calibrare (Setări → Proiectoare, pentru fiecare proiector)
1. **Arată centrul**, apoi reglează *Pan centru* și *Tilt centru* până când fasciculul bate unde vrei să fie mijlocul.
2. Setează **limitele ±** de pan și tilt. În orice mod, capul nu iese din această zonă.
3. **Arată limitele** plimbă capul pe marginea zonei permise.
4. **Inversează pan / tilt** pentru aparatul montat în oglindă (cel din dreapta are pan inversat implicit).
5. **Poziții preferate**: duci fasciculul cu degetul pe tavan, pe un perete, pe podea și salvezi fiecare loc cu un nume. Apar în Party Studio → Manual și sunt folosite de mișcarea «Tur». *Copiază în oglindă* le pune și la celălalt proiector.
6. **Zonă fără lumină**: un dreptunghi (de exemplu canapelele) în care fasciculul se stinge singur când trece, ca lumina să nu ajungă în ochii oamenilor.
7. **Intensitate maximă** pe fiecare proiector și un plafon general în *Setări → Siguranță*.

Fără mașină de fum, fasciculul nu se vede în aer: modurile sunt gândite pentru proiecții pe pereți, tavan și podea (gobo-uri, prismă, tur al pozițiilor salvate).

### Alte echipamente DMX (Derby, Wash, PAR…)
Un profil DMX este doar date: numărul de canale și canalul fiecărei funcții – pan/tilt, dimmer, shutter, roți, prismă, focus, inel, amestec de culori roșu / verde / albastru / alb, reset. *Setări → Proiectoare → + Adaugă*, alegi profilul și adresa. Configurația se exportă și se importă ca fișier JSON.

## 3. Permisiuni Android

| Permisiune | De ce |
|---|---|
| Microfon | analiza ritmului; cerut și deschis doar în Party / DJ pe muzică, cât timp spectacolul e pornit; nimic nu se înregistrează. Chalet, Lounge și „Fără muzică” nu îl folosesc |
| Dispozitive din apropiere / rețea locală | trimiterea pachetelor către echipamentele din Wi-Fi |
| Notificări | notificarea permanentă cu butonul OPREȘTE |

Aplicația nu folosește internetul. Socketul e legat de rețeaua Wi-Fi, deci pachetele nu pleacă prin date mobile nici dacă Wi-Fi-ul nu are internet.

## 4. Siguranță și comportament la pierderea conexiunii

- **STOP PARTY / OPREȘTE, închiderea din notificare:** aplicația trimite întâi blackout (LED-uri stinse; dimmer 0, shutter închis și inel stins la proiectoare), apoi eliberează microfonul și rețeaua.
- **BLACKOUT și modul OFF:** sting tot prin DMX, fără să oprească spectacolul și fără să taie alimentarea. Capetele rămân pe loc și se reaprind imediat la alt mod.
- **Intensitate maximă:** plafonul din *Setări → Siguranță* este respectat de orice mod, inclusiv de cel manual.
- **Stroboscop:** dezactivat implicit; se poate permite doar din *Setări → Siguranță*, cu avertisment.
- **Reset aparat:** canalul de reset nu este atins de niciun show. Resetul se dă doar din *Setări → Proiectoare*, cu confirmare.
- **Setările tehnice** (rețea, adrese, profil, limite) sunt în spatele PIN-ului de proprietar; turiștii văd doar Party Studio.
- **Wi-Fi pierdut în timpul spectacolului:** aplicația nu mai poate trimite nimic. Ce fac proiectoarele hotărăște convertorul: în pagina freeDMX AP, *DMX → Connection loss* – «send last valid DMX data» (rămân cum erau) sau fără semnal DMX (aparatele fac ce au setat pentru lipsa semnalului). Aplicația reia singură transmisia când revine rețeaua. SP801E nu are o asemenea setare cunoscută: benzile rămân pe ultimul cadru.
- **Telefon descărcat sau aplicație oprită forțat:** același caz ca mai sus; nu se mai poate trimite blackout.
