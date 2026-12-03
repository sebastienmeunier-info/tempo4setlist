# TempoSetlist — Métronome (batterie), Android

TempoSetlist est un métronome sonore et visuel pour batteur, en Kotlin + Jetpack Compose : un onglet par morceau de votre setlist, avec tempo, mesure, sons et couleurs réglables.

## Fonctionnalités
- **Onglets** façon navigateur : un onglet = un morceau (renommer, ajouter, supprimer via ✎ ; réordonner par drag & drop : appui long puis glisser)
- **Mesure** : 2/4, 3/4, 4/4, 5/4, 6/8, 7/8 — autant de rectangles que de temps, qui s'allument en rythme (le 1er temps a une couleur d'accent distincte)
- **Tempo** : 20–300 BPM, réglages grossiers (−/+) et fins (−10/−1/+1/+10), tap-tempo
- **Volume** : contrôleur tactile en haut à droite (glisser pour régler)
- **Paramètres** : choix du son (clic, bloc de bois, bip, rim) et des couleurs (accent / autres temps)
- Persistance des morceaux et réglages (SharedPreferences)
- Écran maintenu allumé pendant l'utilisation (FLAG_KEEP_SCREEN_ON)
- **Silence automatique en mode scène** : entrer en mode scène (paysage) met à zéro les volumes sonnerie, notifications, alarme et système ; ils sont restaurés en sortant du paysage. Le volume du métronome (piloté dans l'app) n'est pas affecté.
- **Mode paysage « scène »** : seuls les temps visuels et le bouton DÉMARRER/STOP sont affichés (réglages et astuce masqués), temps agrandis
- **Import/export de la setlist** : boutons dans le dialogue des onglets (Android, Storage Access Framework) et les paramètres (web) ; format JSON commun aux deux plateformes (`[{id, name, beats, bpm}]`), exportable depuis l'une et importable dans l'autre
- **Langues** : français (défaut), anglais, espagnol — selon la langue de l'appareil (ressources `values/`, `values-en/`, `values-es/`)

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

## Version web (auto-hébergeable, hors ligne)

Le dossier `web/` contient une version web autonome de l'application :
- **Un seul fichier `index.html`**, sans dépendance externe (pas de CDN, pas de framework) : sons synthétisés en Web Audio, interface 100 % hors ligne
- **Fonctionne hors connexion** une fois la page affichée : service worker (`sw.js`) qui met la page en cache, aucune ressource distante
- Mêmes fonctionnalités : onglets (drag & drop, renommage par double-clic), mesures 2/4 → 7/8, tempo 20–300 BPM, tap-tempo, volume tactile, sons et couleurs réglables, sauvegarde locale (localStorage)
- PWA installable sur l'écran d'accueil (`manifest.webmanifest`), écran maintenu allumé via l'API Wake Lock

### Hébergement
N'importe quel serveur de fichiers statiques suffit :
```bash
cd web
python3 -m http.server 8080
```
Puis ouvrir `http://localhost:8080`. Ouvrir `web/index.html` directement dans un navigateur fonctionne aussi (mode fichier), au service worker près.

## Licence

Ce projet est sous licence **GPL-3.0** (voir `LICENSE`).

## F-Droid

Les métadonnées de build pour F-Droid sont dans `metadata/com.drummer.metronome.yml` et `fastlane/metadata/android/` (titres, descriptions et captures EN/FR/ES). Pour soumettre l'app :
1. Fork/clone de [fdroid/fdroiddata](https://gitlab.com/fdroid/fdroiddata)
2. Copier `metadata/com.drummer.metronome.yml` à la racine de `metadata/`
3. Ouvrir une merge request sur GitLab F-Droid

## Version iOS (PWA)

Pas d'app native requise : la version web est une **PWA installable sur iPhone/iPad** :
1. Ouvrir l'URL du site dans **Safari** (obligatoire, pas Chrome)
2. Bouton **Partager** → **Sur l'écran d'accueil**
3. L'app s'ouvre en plein écran, avec son icône, et **fonctionne hors ligne** (service worker)
Spécificités iOS intégrées : `apple-touch-icon`, zones de sécurité (encoche/barre d'accueil) via `env(safe-area-inset-*)`, barre d'état translucide.
