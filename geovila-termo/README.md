# Geovila Climate

Aplicație Android pentru cele 4 termostate Salus iT700TX de la Moieciu (Parter, Etaj 1, Mansardă, Casa mică)
și centrala Ariston 65 kW.

- Logare cu contul Salus (aceeași parolă ca în aplicația Salus; parola nu se salvează, se păstrează doar sesiunea).
- Temperaturile actuale și setate, citite din cloud-ul Salus.
- Schimbarea temperaturii pe fiecare zonă și scenarii rapide pentru toate zonele (Vin la Moieciu, Plecăm, Antiîngheț).

## Cum se obține APK-ul

La fiecare modificare pe `main`, GitHub Actions construiește aplicația și publică `GeovilaClimate.apk`
în secțiunea **Releases** a acestui depozit. Pe telefon: descarci fișierul și îl instalezi
(Android cere o singură dată permisiunea de a instala aplicații din această sursă).

## Tehnic

- Capacitor 7 + JavaScript simplu (`src/`), împachetat cu esbuild în `www/app.js`.
- Logare: Amazon Cognito (SRP). Citire: `service-api.eu.premium.salusconnect.io`.
  Comenzi: mesaj AWS IoT pe `$aws/things/<termostat>/shadow/update`, la fel ca aplicația Salus.
- Conexiunea la Salus este neoficială și se poate strica dacă Salus își schimbă serviciul.
- `signing/debug.keystore` e cheia fixă de semnare, ca actualizările să se instaleze peste versiunea veche.
