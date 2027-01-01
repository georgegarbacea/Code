# Geovila Climate – serviciul de înregistrare

Un Cloudflare Worker gratuit care citește cele 4 termostate Salus la fiecare 5 minute și păstrează istoricul
(temperatură, temperatură setată, dacă zona cere căldură). Aplicația Geovila Climate ia de aici graficele pe
luni și statisticile pe etaje.

- Nu păstrează parola Salus. Aplicația îi predă sesiunea după logare.
- Datele pot fi citite doar cu logarea contului Salus care a conectat primul serviciul.
- Se instalează singur din GitHub Actions; are nevoie de secretul `CLOUDFLARE_API_TOKEN` în depozit.


## Pensiunea

`src/rental.js` ține camerele, rezervările, treburile și setările; `src/house.js` are regulile (suprapuneri, iCal, când se încălzește), fără nimic din exterior; `src/guest.js` este pagina turiștilor.

- Proprietarul (contul Salus care a înregistrat serviciul): `GET /house`, `POST /house/booking`, `/house/unit`, `/house/settings`, `/house/task`, `/house/sync`, `GET /alerts`.
- Turistul, cu linkul rezervării: `GET /g/<cod>`. Parola Wi-Fi și căldura (16–23,5°) apar doar în timpul sejurului.
- Booking și Airbnb citesc `GET /ical/<cod>.ics?fara=booking`: numai zilele ocupate, fără nume.
- Site-ul vilei: `GET /public/availability` (zilele ocupate) și `POST /public/request` (cerere de rezervare; se pornește cu `siteRequests`).

Teste: `node test/house.test.mjs`, `node --experimental-sqlite test/rental.test.mjs`, `node --experimental-sqlite test/limit.test.mjs`.
