# GeoVila

O singură aplicație Android pentru vila de la Moieciu de Sus: căldura (Salus), luminile (Light Studio) și pensiunea.

| Pagina | Ce face |
|---|---|
| Azi | câte un widget pentru fiecare: Climate, Light Studio, Șemineu, Boxă, Rezervări, Turiști, De făcut, Bani; alerte și vreme |
| Rezervări | calendar pe camere și pe toată vila, cereri de pe site, plăți |
| Climate | cele 4 zone cu − și + pe fiecare, toată casa, încălzirea automată, iar mai jos istoricul, pe perioade și pe zone; ce merge acum e portocaliu viu |
| Lumini | pornire, atmosferă, lumină; Șemineu, Boxă, Heads și Jocuri se deschid separat, din Light Studio inclus în aplicație; peretele se vede viu, cum luminează acum, iar fiecare atmosferă are efectul ei în mișcare (`www/effects.png`, filmat din efectele reale) |
| Vila | curățenie, pagina turiștilor, încălzire automată, camere, Booking și Airbnb, bani, setări |

- `src/app.js` căldura și navigarea, `src/vila.js` pensiunea, `src/salus.js` contul Salus și serviciul.
- Datele stau în serviciul din `../geovila-service` (Cloudflare), nu în acest depozit public.
- `android-extra/prepare.py` adaugă la proiectul Capacitor: Light Studio, widgetul, alertele, pictograma.
- `light-studio.ref` este versiunea de Light Studio inclusă. Pentru alta mai nouă, pune aici commitul ei.
