# Générer l'APK Android de Pulsly

Le client Pulsly est une web-app : sur Android il est embarqué via Capacitor.

## En local (PC avec Android Studio / SDK)

```bash
cd pulsly/mobile
npm install @capacitor/core @capacitor/cli @capacitor/android
mkdir -p www
cp -r ../client/* www/
npx cap add android
npx cap sync
cd android
./gradlew assembleDebug
# APK : android/app/build/outputs/apk/debug/app-debug.apk
```

## Automatique

Le workflow GitHub Actions `.github/workflows/pulsly-release.yml` construit
l'APK à chaque tag `pulsly-v*` et l'attache à la release GitHub.

## Connexion au serveur

L'APK n'embarque pas de serveur : au premier lancement, renseigne
l'adresse de ton serveur Pulsly (ex : `http://192.168.1.20:3000`) dans
l'écran de connexion. Pour jouer entre amis sur le même réseau Wi-Fi,
lance le serveur sur un PC du réseau :

```bash
cd pulsly/server
npm install
npm start
```
