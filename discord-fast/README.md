# Discord Fast

Extension Chrome (Manifest V3) qui rend Discord Web plus fluide en réduisant le travail de rendu du navigateur.

## Ce que ça fait

- ** Coupe les animations / transitions de l'interface** (CSS `animation`/`transition` à 0s) — moins de work de compositing.
- ** Figé les avatars, bannières et émojis animés** (GIF) sur leur première frame.
- ** Met en pause les vidéos hors écran** (clips, GIF vidéo, sons épinglés) via `IntersectionObserver`, et passe leur `preload` à `metadata` — le décodeur vidéo n'est plus sollicité pour du contenu invisible.
- ** Désactive les `backdrop-filter`** (flous GPU coûteux sur les layers/popups).

## Installation (mode développeur)

1. Télécharge `discord-fast.zip` depuis la [page des releases](../../releases) et décompresse-le (ou clone ce dossier).
2. Ouvre `chrome://extensions`.
3. Active le **Mode développeur** (coin haut droit).
4. Clique **Charger l'extension non empaquetée** et sélectionne le dossier décompressé.
5. Recharge l'onglet Discord.

## Notes

- Aucune donnée n'est collectée ; l'extension n'utilise que l'API `storage` pour ses réglages.
- Compatible `discord.com`, `ptb.discord.com` et `canary.discord.com`.
