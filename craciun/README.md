# Urări de Crăciun

Aplicație Android: scrii un mesaj o singură dată, cu `{nume}` unde vrei numele, alegi persoanele din contacte, iar
aplicația deschide pe rând conversațiile din WhatsApp cu textul gata scris. Ultima apăsare, pe *Trimite*, o faci tu:
WhatsApp nu oferă trimitere automată din conturile personale.

- APK: [`download/Urari-de-Craciun.apk`](../download/Urari-de-Craciun.apk) (Android 8.0 sau mai nou)
- Prenumele e ales din contact și când e salvat „Popescu Ion” sau „POPESCU ION”; cele nesigure apar la *De verificat*.
- Semnătura de la final se schimbă din fila *Mesaj*; mesajul se poate lipi gata scris.
- Prin SMS trimite singură la toată lista, cam 24 pe minut, doar la numere de mobil din România. Prenumele nesigure așteaptă verificarea sau primesc mesajul fără nume. Trei eșecuri la rând opresc trimiterea.
- Cei cărora le-ai trimis apar decolorați, iar fila *Statistică* arată câte mesaje au plecat, pe zile.
- Fără permisiune de internet: contactele nu pleacă de pe telefon prin aplicație.

Build: `./gradlew testDebugUnitTest assembleRelease`. Semnarea se ia din `keystore.properties` (necomis).
Testele parcurg tot fluxul cu o agendă inventată și salvează ecranele în `app/build/screens`.
