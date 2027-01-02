# GeoVila

O singură aplicație Android pentru vila de la Moieciu de Sus: căldura (Salus), luminile (Light Studio) și pensiunea.

| Pagina | Ce face |
|---|---|
| Azi | câte un widget pentru fiecare: Climate, Energie, Solar, Light Studio, Șemineu, Boxă, Rezervări, Turiști, De făcut, Bani; alerte și vreme |
| Rezervări | calendar pe camere și pe toată vila, cereri de pe site, plăți |
| Climate | cele 4 zone cu − și + pe fiecare, toată casa, încălzirea automată, iar mai jos istoricul, pe perioade și pe zone; ce merge acum e portocaliu viu |
| Energie (din Climate) | orele de încălzire pe zi, săptămână, lună și an, comparate cu perioada dinainte și cu vremea; pe zone, cu oaspeți sau goală, pe ore; sfaturi cu economia estimată; costul în lei, dintr-o factură |
| Solar (din Azi) | invertorul Deye: panouri, casă, baterie, rețea acum; azi, pe săptămâni, luni și ani; sfaturi și prognoza de mâine. Se citește prin stickul Wi-Fi (`SolarLink.java`, doar citire) sau prin API-ul oficial Solarman / Deye Cloud; contul rămâne pe telefon |
| Light Studio | ca o telecomandă: peretele viu, pornire, lumină, zi/noapte; apoi Petrecere (Super Sync, efecte pe loc, muzica), Relaxare (atmosferele, cu efectul real în mișcare, `www/effects.png`, șemineul), Setări (legătura cu panourile și headsurile, „Verifică și repară”, unde bat, muzica, oprirea automată) |
| Vila | curățenie, pagina turiștilor, încălzire automată, camere, Booking și Airbnb, bani, setări |

- `src/app.js` căldura și navigarea, `src/vila.js` pensiunea, `src/energy.js` energia, `src/solar.js` panourile solare, `src/solar-art.js` desenele lor, `src/salus.js` contul Salus și serviciul.
- Datele stau în serviciul din `../geovila-service` (Cloudflare), nu în acest depozit public.
- `android-extra/prepare.py` adaugă la proiectul Capacitor: Light Studio, widgetul, alertele, pictograma.
- `light-studio.ref` este versiunea de Light Studio inclusă. Pentru alta mai nouă, pune aici commitul ei.
