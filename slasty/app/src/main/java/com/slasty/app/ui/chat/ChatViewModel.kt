package com.slasty.app.ui.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.slasty.app.data.AiModel
import com.slasty.app.data.PollinationsClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class Role { USER, ASSISTANT }

data class Message(
    val id: Long,
    val role: Role,
    val content: String = "",
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
)

class Conversation(val id: Long, title: String, val messages: MutableList<Message>) {
    var title by mutableStateOf(title)
}

class ChatViewModel : ViewModel() {

    private val client = PollinationsClient()

    val conversations = mutableStateListOf<Conversation>()

    var currentConversationId by mutableStateOf<Long?>(null)
        private set

    var currentModel by mutableStateOf(AiModel.DEFAULT)

    var isGenerating by mutableStateOf(false)
        private set

    private var nextId = 1L
    private var job: Job? = null

    val currentConversation: Conversation?
        get() = conversations.firstOrNull { it.id == currentConversationId }

    fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || isGenerating) return

        val conv = ensureConversation()
        conv.messages.add(Message(nextId++, Role.USER, trimmed))
        if (conv.messages.count { it.role == Role.USER } == 1) {
            conv.title = trimmed.take(40)
        }

        val assistantId = nextId++
        conv.messages.add(Message(assistantId, Role.ASSISTANT, "", isStreaming = true))
        isGenerating = true

        val history = conv.messages
            .filter { !it.isError && it.content.isNotBlank() && it.id != assistantId }
            .map { it.role.name.lowercase() to it.content }

        val model = currentModel.id

        job = viewModelScope.launch {
            val sb = StringBuilder()
            try {
                client.stream(model, history) { delta ->
                    sb.append(delta)
                    replaceMessage(conv, assistantId, sb.toString())
                }
            } catch (e: CancellationException) {
                // Generation stopped by the user: keep partial content.
            } catch (e: Exception) {
                val err = "⚠️ ${e.message ?: "Erreur réseau"}"
                if (sb.isBlank()) {
                    replaceMessage(conv, assistantId, err, streaming = false, error = true)
                } else {
                    replaceMessage(conv, assistantId, sb.toString() + "\n\n" + err, streaming = false, error = true)
                }
                isGenerating = false
                return@launch
            }
            if (sb.isBlank()) {
                conv.messages.removeAll { it.id == assistantId }
            } else {
                replaceMessage(conv, assistantId, sb.toString(), streaming = false)
            }
            isGenerating = false
        }
    }

    fun stop() {
        client.cancel()
        job?.cancel()
        job = null
    }

    fun newChat() {
        stop()
        currentConversation?.let { conv ->
            if (conv.messages.isEmpty()) conversations.remove(conv)
        }
        currentConversationId = null
    }

    fun selectConversation(id: Long) {
        if (id == currentConversationId) return
        stop()
        currentConversationId = id
    }

    fun deleteConversation(id: Long) {
        if (id == currentConversationId) stop()
        conversations.removeAll { it.id == id }
        if (currentConversationId == id) currentConversationId = null
    }

    fun retry() {
        val conv = currentConversation ?: return
        val lastUser = conv.messages.lastOrNull { it.role == Role.USER } ?: return
        while (conv.messages.lastOrNull()?.role == Role.ASSISTANT) {
            conv.messages.removeAt(conv.messages.size - 1)
        }
        conv.messages.removeLastOrNull()
        send(lastUser.content)
    }

    private fun ensureConversation(): Conversation {
        currentConversation?.let { return it }
        val conv = Conversation(nextId++, "Nouveau chat", mutableStateListOf())
        conversations.add(0, conv)
        currentConversationId = conv.id
        return conv
    }

    private fun replaceMessage(
        conv: Conversation,
        id: Long,
        content: String,
        streaming: Boolean = true,
        error: Boolean = false,
    ) {
        val index = conv.messages.indexOfFirst { it.id == id }
        if (index >= 0) {
            conv.messages[index] = conv.messages[index].copy(
                content = content,
                isStreaming = streaming,
                isError = error,
            )
        }
    }
}
