# Configurare Art-Net și DMX

Telefonul trimite Art-Net (UDP, port 6454) direct către două echipamente din rețeaua Wi-Fi a casei:

| Echipament | Rol | Adresă implicită în aplicație |
|---|---|---|
| BanlanX **SP801E** | benzile LED (12 profile, 4 porturi) | `192.168.68.103` |
| Convertor **Art-Net → DMX** | cele două BeamZ Panther 40 | de completat (Setări → Rețea) |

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

## 2. Moving head-uri – convertor Art-Net → DMX

### Convertorul
1. Conectează-l la router (cablu sau Wi-Fi) și dă-i un IP fix.
2. Setează-i **universul Art-Net** pe o valoare care nu e folosită de benzi (benzile folosesc 1–8). Recomandat: **universul 0** sau **10**.
3. Dacă are opțiunea, setează comportamentul la pierderea semnalului pe **blackout** (nu „hold last”). Vezi secțiunea 4.
4. În aplicație: *Setări → Rețea → Nod Art-Net → DMX*: activează, scrie IP-ul și universul.

### Proiectoarele (lanț DMX)
Proiectoarele nu sunt pe peretele cu LED-uri (cel de la intrarea în living), ci pe alt perete. În *Setări → Proiectoare → Unde sunt montate proiectoarele* alegi peretele (din față, din stânga sau din dreapta, privind spre peretele cu LED-uri). Alegerea schimbă doar planul camerei desenat în aplicație; direcția reală a fasciculelor se stabilește la calibrarea unghiurilor. „Stânga” și „Dreapta” de la fiecare proiector spun care e la care capăt al peretelui lor, pentru mișcările în oglindă.

Convertor → Panther 40 stânga → Panther 40 dreapta → terminator DMX (120 Ω).

| Proiector | Mod DMX | Adresă de start | Canale ocupate |
|---|---|---|---|
| Moving Head stânga | 11 canale | **1** | 1–11 |
| Moving Head dreapta | 11 canale | **12** | 12–22 |

Adresele și modul se setează din meniul fiecărui proiector și trebuie să fie aceleași în *Setări → Proiectoare*.

### Profilul DMX al Panther 40 – NEVERIFICAT

Manualul BeamZ Panther 40 (150.461) nu a putut fi citit când a fost scrisă aplicația. Surse publice confirmă doar că are moduri de 5, 9 sau 11 canale, 7 culori + alb și 7 gobo-uri + deschis. **Ordinea canalelor și valorile roților din profilul implicit sunt un șablon de pornire, nu date din manual:**

| Canal | Funcție (șablon) | | Canal | Funcție (șablon) |
|---|---|---|---|---|
| 1 | Pan | | 6 | Roată culori |
| 2 | Pan fin | | 7 | Roată gobo |
| 3 | Tilt | | 8 | Dimmer |
| 4 | Tilt fin | | 9 | Shutter / strobe |
| 5 | Viteză pan/tilt | | 10–11 | nefolosite |

Înainte de primul spectacol:
1. Deschide tabelul DMX din manualul tipărit (modul cu 11 canale).
2. *Setări → Proiectoare → Test canale DMX*: mișcă pe rând fiecare cursor și confirmă ce face proiectorul.
3. *Editează profilul DMX*: corectează numărul canalului pentru fiecare funcție, valorile DMX ale fiecărei culori și ale fiecărui gobo, valoarea de „shutter deschis” și unghiurile totale de pan/tilt.
4. Bifează **Profil verificat cu manualul**.

Până atunci aplicația afișează un avertisment la acel profil.

### Calibrarea unghiurilor de proiecție
*Setări → Proiectoare → Calibrarea unghiurilor*, pentru fiecare proiector:
1. **Arată centrul**, apoi reglează *Pan centru* și *Tilt centru* până când fasciculul bate unde vrei (de exemplu spre mijlocul camerei).
2. Setează **limitele ±** de pan și tilt, ca fasciculul să nu ajungă în ochii oaspeților sau în ferestre.
3. **Arată limitele** plimbă capul pe marginea zonei permise.
4. Dacă cele două capete se mișcă în oglindă greșit, comută **Inversează pan** la unul dintre ele.

În spectacol, capetele nu ies niciodată din această zonă, iar intensitatea nu depășește *Intensitate maximă*.

### Alte echipamente DMX
*Setări → Proiectoare → + Adaugă*: alegi un profil (există și „Dimmer generic”, 1 canal) și adresa de start. Profilele sunt date editabile: număr de canale și canalul fiecărei funcții. Configurația se exportă și se importă ca fișier JSON.

## 3. Permisiuni Android

| Permisiune | De ce |
|---|---|
| Microfon | analiza ritmului; cerut și deschis doar în Party / DJ pe muzică, cât timp spectacolul e pornit; nimic nu se înregistrează. Chalet, Lounge și „Fără muzică” nu îl folosesc |
| Dispozitive din apropiere / rețea locală | trimiterea pachetelor către echipamentele din Wi-Fi |
| Notificări | notificarea permanentă cu butonul OPREȘTE |

Aplicația nu folosește internetul. Socketul e legat de rețeaua Wi-Fi, deci pachetele nu pleacă prin date mobile nici dacă Wi-Fi-ul nu are internet.

## 4. Comportament la pierderea conexiunii

- **OPREȘTE, închiderea spectacolului din notificare sau oprirea serviciului:** aplicația trimite întâi blackout (LED-uri stinse, dimmer 0 și shutter închis la proiectoare), apoi eliberează microfonul și rețeaua.
- **STINGE TOT:** stinge tot, fără să oprească spectacolul. Capetele rămân pe loc.
- **Wi-Fi pierdut în timpul spectacolului:** aplicația nu mai poate trimite nimic, deci echipamentele rămân pe ultimul cadru primit. Aplicația se reconectează singură când revine rețeaua. Ca proiectoarele să se stingă singure în acest caz, setează convertorul DMX pe **blackout la pierderea semnalului** (dacă are opțiunea). SP801E nu are o asemenea setare cunoscută.
- **Telefon descărcat sau aplicație oprită forțat:** același caz ca mai sus; nu se mai poate trimite blackout.
