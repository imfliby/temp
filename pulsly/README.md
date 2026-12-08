# PULSLY

**Joue. Crée. Partage.** — Pulsly est une plateforme de jeu communautaire inspirée de Roblox :

- 🎮 **Jeu multijoueur** en 3D (personnages blocs, chat, mondes partagés) — jouable **partout**
- 👤 **Système de comptes** (pseudo + mot de passe, monnaie "Puls")
- 🧑 **Système d'avatar** (couleurs peau/haut/pantalon, chapeaux équipables)
- 🛍️ **UGC** : chacun peut **créer** des items (chapeaux, hauts, pantalons), les publier au catalogue et les vendre
- 🏗️ **Pulsly Studio** : éditeur de mondes **exclusivement sur PC** (blocs, couleurs, spawn, sauvegarde en ligne)
- 📱 **Android** + 🖥️ **Windows** (versions packagées via Capacitor / Electron)

## Structure

```
pulsly/
├── server/     Serveur Node.js : comptes, avatars, UGC, mondes, relay WebSocket multijoueur
├── client/     Le jeu (HTML5 + three.js) — Windows, Android, tout navigateur
├── studio/     Pulsly Studio (PC uniquement) : éditeur de mondes + créateur UGC
├── desktop/    Lanceur Windows (Electron) : serveur intégré + jeu + studio
└── mobile/     Configuration Android (Capacitor) + guide d'APK
```

## Démarrage rapide (serveur)

```bash
cd pulsly/server
npm install
npm start
# Jeu    : http://localhost:3000
# Studio : http://localhost:3000/studio  (PC uniquement)
```

## Multijoueur

- Le serveur relaie positions/animations/chat via WebSocket (`/ws`) par monde.
- Sur le même réseau : lance le serveur sur un PC, les autres se connectent avec `http://IP-du-PC:3000`.
- Le port est configurable : `PULSLY_PORT=8080 npm start`.

## Windows (EXE)

```bash
cd pulsly
npm install
npm run dist:win      # génère installeur NSIS + ZIP dans dist/
npm run desktop       # lancer en mode dev
```

L'app Windows embarque son propre serveur : tu peux héberger une partie
depuis ton PC (menu **Pulsly → Mon adresse IP locale**).

## Android (APK)

Voir [mobile/README.md](mobile/README.md). Généré automatiquement par
GitHub Actions à chaque tag `pulsly-v*`.

## Comptes & sécurité

- Mots de passe hachés avec scrypt + sel aléatoire (module crypto natif Node).
- Sessions par token signé HMAC-SHA256 (7 jours).
- Données stockées dans `server/data/db.json` (créé au premier lancement).

## Crédits

Projet de démonstration indépendant — non affilié à Roblox Corporation.
