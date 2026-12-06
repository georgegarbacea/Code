# GeoVila Light Studio – Android

Aplicație Android nativă (Kotlin + Jetpack Compose) care controlează direct, prin Wi-Fi și Art-Net, sistemul de iluminat din GeoVila Chalet: cele 12 profile LED WS2811 (controler BanlanX SP801E) și două moving head-uri BeamZ Panther 40 (printr-un convertor Art-Net–DMX). Nu are nevoie de calculator, server sau internet.

Versiunea Windows (LumiBeat Studio, în rădăcina repo-ului) rămâne neschimbată. Aplicația Android îi reia algoritmii: analiza audio, efectele, directorul Party, maparea pixelilor și calibrarea.

| Party (mod turist) | DJ (administrator) | Calibrare |
|---|---|---|
| ![](docs/img/1-turist-party.jpg) | ![](docs/img/2-admin-dj.jpg) | ![](docs/img/5-calibrare.jpg) |

## Ce face

- **Un singur motor audio** pentru benzi și proiectoare: microfonul telefonului → FFT → bass / medii / înalte, BPM, bătăi, kick, build-up, bass drop, liniște. Sunetul e procesat doar în memorie, nu se înregistrează.
- **4 moduri:** Chalet (alb cald), Lounge (scene ambientale), Party (spectacol automat, Auto DJ sau stil ales), DJ (control manual: efect, paletă, mișcare, culoare, gobo, pad pan/tilt).
- **39 de efecte LED** portate din aplicația Windows (inclusiv cele speciale pentru perete și „Lacrimi”).
- **Moving head-uri:** 10 programe de mișcare sincronizate pe tempo (simetric, complementar, încrucișat, cercuri, opt, evantai, puls pe bătaie…), culoare luată din paleta LED-urilor, gobo, intensitate după energie.
- **Perete animat** cu șemineul, cele 12 profile și cele două proiectoare, desenat din cadrele trimise instalației. Funcționează și ca simulator, fără echipamente.
- **Mod turist** (simplificat) și **mod administrator** protejat cu PIN.
- **Siguranță:** stroboscop dezactivat implicit, protecție anti-flash, limite de pan/tilt și de intensitate pe fiecare proiector, limită de putere pe LED-uri, buton STOP și BLACKOUT mereu vizibile, blackout trimis la oprire.
- **Fundal:** spectacolul rulează ca foreground service, cu notificare și buton STOP, doar după ce apeși START.

## Fișiere

- **APK semnat:** `GeoVila-Light-Studio-Android.apk` (livrat separat, nu e în repo). SHA-256: `496ffeeefe80ff2f14945a99c6b84c8d328bbd003aa6b80eea4c85407f630951`
- **Documentație:** [docs/ARTNET-DMX.md](docs/ARTNET-DMX.md) (configurare rețea, Art-Net, DMX, proiectoare) și [docs/INSTALARE-SI-TESTARE.md](docs/INSTALARE-SI-TESTARE.md) (instalare pe telefon, teste software și hardware).

## Build

Deschide folderul `android/` în Android Studio, sau din linia de comandă (JDK 17+, Android SDK cu platforma 36):

```bash
./gradlew testDebugUnitTest      # 12 teste de nucleu + 5 randări de ecrane (build/screens/*.png)
./gradlew assembleDebug          # APK de test
./gradlew assembleRelease        # APK semnat, dacă există keystore.properties
```

Semnarea release citește `android/keystore.properties` (nu se pune în repo):

```properties
storeFile=/cale/geovila-release.jks
storePassword=...
keyAlias=geovila
keyPassword=...
```

## Structura codului

```
app/src/main/java/ro/geovila/lightstudio/
  core/                 Kotlin pur, fără clase Android – rulează identic în teste și în simulator
    Config.kt           configurația (profile, porturi, noduri, profile DMX, siguranță) + import din Windows
    ArtNet.kt           ArtDmx / ArtPoll / ArtPollReply
    Mapper.kt           matrice virtuală → pixeli reali → universuri; zig-zag, ordine RGB, limită de putere, teste
    Audio.kt            FFT, benzi, AGC, onset, BPM, fază bătăi, drop, liniște; piesă demo
    EffectBase.kt, Effects.kt   palete și cele 39 de efecte
    MovingHeads.kt      codare DMX pe profil, limite, programe de mișcare
    ShowEngine.kt       motorul comun LED + proiectoare, directorul Party, calibrarea
  ArtNetLink.kt         socket UDP legat de rețeaua Wi-Fi, descoperire, reconectare
  ShowController.kt     starea spectacolului, firul motorului, microfonul
  ShowService.kt        foreground service
  ui/                   Compose: consola, peretele animat, setări administrator, asistent de calibrare
app/src/test/           CoreTest (nucleu) și ScreensTest (ecrane randate pe JVM)
```
