# Slasty 🖤

Application Android de chat IA pour coder, avec une interface moderne et minimaliste
inspirée de ChatGPT. 100 % gratuit : les modèles d'IA utilisés sont gratuits, sans clé API,
sans compte et sans limite d'utilisation.

📱 **Android uniquement** (Android 8.0+, API 26+)

## ✨ Fonctionnalités

- Chat en **streaming** (les réponses s'affichent en direct, mot par mot)
- Rendu **Markdown** avec **blocs de code**, défilement horizontal et bouton **Copier**
- **4 modèles gratuits** : GPT, GPT rapide, Qwen Coder (spécialisé code), Mistral
- **Historique des conversations** (menu latéral) avec suppression
- Bouton **Arrêter** pour interrompre une génération, bouton **Réessayer** en cas d'erreur
- Suggestions de prompts sur l'écran d'accueil
- Splash screen et icône adaptative avec le logo Slasty
- Thème sombre minimaliste, edge-to-edge

## 🧠 IA gratuite et sans limite

Slasty utilise l'API publique de [Pollinations.ai](https://pollinations.ai) :
aucune clé API, aucun compte, aucun coût. Les requêtes sont envoyées en streaming
(format compatible OpenAI) vers `https://text.pollinations.ai/openai`.

## 🛠 Compilation

1. Ouvrir le projet dans **Android Studio** (Ladybug ou plus récent)
2. Laisser Gradle se synchroniser
3. `Run ▶` sur un appareil ou émulateur Android 8.0+

En ligne de commande :

```bash
./gradlew assembleDebug
```

L'APK est généré dans `app/build/outputs/apk/debug/`.

## 📁 Structure

```
app/src/main/java/com/slasty/app/
├── MainActivity.kt              # Point d'entrée + splash
├── data/
│   ├── AiModel.kt               # Modèles gratuits disponibles
│   └── PollinationsClient.kt    # Client streaming (SSE)
└── ui/
    ├── theme/Theme.kt           # Thème sombre monochrome
    └── chat/
        ├── ChatScreen.kt        # UI complète (chat, drawer, input)
        ├── ChatViewModel.kt     # État et logique de conversation
        └── Markdown.kt          # Rendu Markdown + blocs de code
```

---

Slasty — [@slastyapp](https://x.com/slastyapp) sur X
