# Guide Pulsly — du premier lancement au multijoueur

## 1. Lancer un serveur

```bash
cd pulsly/server
npm install
npm start
```

Le serveur sert le jeu, le studio et l'API. Baseplate (monde de démo) est créé automatiquement.

## 2. Créer un compte

Ouvre `http://localhost:3000` (ou l'IP du PC hôte depuis ton téléphone), onglet
**Créer un compte**. Chaque nouveau compte démarre avec **100 Puls**.

## 3. Personnaliser ton avatar

Menu → **Mon avatar** : couleurs (peau, haut, pantalon, chapeau) + équipe les
chapeaux de ton inventaire. Un aperçu 3D tourne en direct.

## 4. Acheter / créer des items UGC

- **Catalogue UGC** : achète des items avec tes Puls.
- **Créer un item** (client) ou **✨ UGC** (Studio, PC) : nom, type (chapeau/haut/pantalon),
  forme (cube, cylindre, cône, sphère), couleur, prix → publié instantanément au catalogue.
- Les chapeaux s'affichent en 3D sur la tête des avatars.

## 5. Jouer en multijoueur

Menu → **Jouer** → choisis un monde. Contrôles :

| Action | PC | Android |
|---|---|---|
| Bouger | ZQSD/WASD/flèches | joystick virtuel |
| Sauter | Espace | bouton ⤒ |
| Sprint | Maj | — |
| Caméra | glisser la souris / molette (zoom) | glisser l'écran |
| Chat | Entrée | champ de chat |

## 6. Créer un monde (Studio — PC uniquement)

`http://serveur:3000/studio` :

- **🧱 Placer** : clic pour poser des blocs (taille 1/2/4/8, palette de couleurs)
- **🗑️ Supprimer** : clic sur un bloc
- **🚩 Spawn** : clic pour déplacer le point d'apparition
- Clic droit : pivoter • Maj+clic droit : déplacer la vue • Molette : zoom
- **💾 Enregistrer** (ou Ctrl+S) : sauvegarde en ligne, visible par tous
- Raccourcis : **B** placer, **X** supprimer, **S** spawn

Le Studio détecte les mobiles et affiche un écran « réservé au PC ».

## 7. Distribuer

- **Windows** : `npm run dist:win` → installeur + ZIP dans `pulsly/dist/`
- **Android** : voir `mobile/README.md`, ou laisse GitHub Actions construire l'APK
  (tag `pulsly-v*` → release automatique avec EXE + APK).
