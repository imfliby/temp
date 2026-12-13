# Nova Browser

Navigateur web Android complet base sur WebView, interface Material 3 (clair / sombre).

## Fonctionnalites

- **Onglets multiples** avec switcher en bottom sheet (ouvrir, fermer, basculer)
- **Onglets prives** (incognito) : pas de cache ni d'historique
- **Page d'accueil integree** : recherche, horloge, raccourcis web
- **Bloqueur de publicites** (liste de domaines de trackers/ads, requis `shouldInterceptRequest`)
- **Favoris** et **Historique** (recherche incluse) dans une bibliotheque a onglets
- **Telechargements** via DownloadManager + liste dans la bibliotheque
- **Moteurs de recherche** : DuckDuckGo, Google, Bing, Brave, Startpage
- **Recherche dans la page** (find in page) avec navigation suivant/precedent
- **Video plein ecran** (HTML5 fullscreen) avec barres systeme masquees
- **Pull-to-refresh**, barre de progression, boutons retour/avant/accueil
- **Mode version ordinateur** (user agent desktop) par onglet
- **Menu contextuel** sur appui long sur un lien : nouvel onglet, copier, partager
- **Upload de fichiers** dans les formulaires web
- **Reglages** : JavaScript, cookies, taille du texte, effacement des donnees
- Ouverture des liens `http(s)` entrants (intent filter VIEW)
- gestion des liens externes (mailto, tel, apps)

## Structure

- `app/src/main/java/com/nova/browser/MainActivity.kt` - navigation, onglets, WebView
- `.../LibraryActivity.kt` - favoris / historique / telechargements
- `.../SettingsActivity.kt` - reglages
- `.../BrowserDb.kt` - SQLite (favoris + historique)
- `.../AdBlocker.kt` - filtrage des requetes
- `app/src/main/assets/home.html` - page d'accueil

## Build

Ouvrir le dossier dans Android Studio (ou `gradle assembleDebug` avec Gradle 8.5+) :
minSdk 24, targetSdk 34, Kotlin 1.9, AGP 8.2.
