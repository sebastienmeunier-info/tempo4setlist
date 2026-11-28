# Métronome (batterie) — Android

Métronome sonore et visuel pour batteur, en Kotlin + Jetpack Compose.

## Fonctionnalités
- **Onglets** façon navigateur : un onglet = un morceau (renommer, ajouter, supprimer via ✎ ; réordonner par drag & drop : appui long puis glisser)
- **Mesure** : 2/4, 3/4, 4/4, 5/4, 6/8, 7/8 — autant de rectangles que de temps, qui s'allument en rythme (le 1er temps a une couleur d'accent distincte)
- **Tempo** : 20–300 BPM, réglages grossiers (−/+) et fins (−10/−1/+1/+10)
- **Volume** : contrôleur tactile en haut à droite (glisser pour régler)
- **Paramètres** : choix du son (clic, bloc de bois, bip, rim) et des couleurs (accent / autres temps)
- Persistance des morceaux et réglages (SharedPreferences)
- Écran maintenu allumé pendant l'utilisation (FLAG_KEEP_SCREEN_ON)

## Build
```bash
./gradlew assembleDebug
```
Nécessite le SDK Android (API 34) et JDK 17. Puis installer :
```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Notes techniques
- Timing audio : thread dédié avec horloge `System.nanoTime()` (période en nanosecondes, pas `Thread.sleep(bpm)`), donc stabilité du tempo.
- Sons générés par synthèse PCM (WAV écrits dans le cache), chargés via `SoundPool` ; le 1er temps est plus aigu/fort (accent).

## Apercu

![Apercu de l application](docs/mockup.png)
