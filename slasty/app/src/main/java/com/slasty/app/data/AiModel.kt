package com.slasty.app.data

enum class AiModel(val id: String, val label: String, val description: String) {
    GPT("openai", "GPT", "Le plus polyvalent"),
    GPT_FAST("openai-fast", "GPT rapide", "Réponses instantanées"),
    QWEN_CODER("qwen-coder", "Qwen Coder", "Spécialisé code"),
    MISTRAL("mistral", "Mistral", "Alternative open source");

    companion object {
        val DEFAULT = GPT
    }
}
