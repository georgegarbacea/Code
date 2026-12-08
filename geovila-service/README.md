# Geovila Climate – serviciul de înregistrare

Un Cloudflare Worker gratuit care citește cele 4 termostate Salus la fiecare 5 minute și păstrează istoricul
(temperatură, temperatură setată, dacă zona cere căldură). Aplicația Geovila Climate ia de aici graficele pe
luni și statisticile pe etaje.

- Nu păstrează parola Salus. Aplicația îi predă sesiunea după logare.
- Datele pot fi citite doar cu logarea contului Salus care a conectat primul serviciul.
- Se instalează singur din GitHub Actions; are nevoie de secretul `CLOUDFLARE_API_TOKEN` în depozit.

