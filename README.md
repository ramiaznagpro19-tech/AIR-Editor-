# AIR Editor

Éditeur vidéo dans le navigateur (`index.html`), aussi disponible en **application Android (APK)**.

## Télécharger l'APK

À chaque modification poussée sur `main`, GitHub Actions construit l'APK automatiquement :

- **Releases** du dépôt → dernière version → `AIR-Editor.apk`
- ou onglet **Actions** → dernier run « Construire l'APK Android » → artefact `AIR-Editor-apk`

Sur le téléphone : ouvrir l'APK et autoriser « Installer des applications inconnues » pour le navigateur / le gestionnaire de fichiers.
Les nouvelles versions s'installent par-dessus l'ancienne (même signature).

## Autorisations de l'application

| Fonction | Autorisation |
|---|---|
| Enregistrer ma voix | Microphone (`RECORD_AUDIO`, demandée au premier enregistrement) |
| Importer vidéos / photos / musiques | Sélecteur de fichiers Android (`READ_MEDIA_*`) |
| Exporter / capture PNG | Enregistré dans **Films/AIR Editor** et **Images/AIR Editor** (galerie) ; bouton « Partager » disponible |
| Polices Google | Internet |

## Structure

- `index.html` : l'application (aussi utilisable telle quelle sur le web)
- `android/` : projet Android Capacitor (plugin natif `AirSaverPlugin` pour enregistrer/partager les exports)
- `.github/workflows/build-apk.yml` : construction de l'APK

## Signature (facultatif)

Par défaut l'APK est signé avec la clé `android/app/air-editor.keystore` incluse dans le dépôt.
Pour utiliser votre propre clé privée, ajoutez ces secrets dans *Settings → Secrets and variables → Actions* :
`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`
(attention : changer de clé oblige à désinstaller l'ancienne version une fois).

## Construire en local

```bash
npm install
npm run sync          # copie index.html dans le projet Android
cd android && ./gradlew assembleRelease
```
