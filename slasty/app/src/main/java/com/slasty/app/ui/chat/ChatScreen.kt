package com.slasty.app.ui.chat

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.slasty.app.R
import com.slasty.app.data.AiModel
import com.slasty.app.ui.theme.DarkBackground
import com.slasty.app.ui.theme.DarkBubble
import com.slasty.app.ui.theme.DarkSurface
import com.slasty.app.ui.theme.DarkSurfaceHigh
import com.slasty.app.ui.theme.ErrorTint
import com.slasty.app.ui.theme.TextPrimary
import com.slasty.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch

private val suggestions = listOf(
    "Écris une fonction Kotlin qui",
    "Explique ce code étape par étape :",
    "Corrige ce bug :",
    "Optimise ce script :",
)

@Composable
fun ChatScreen(viewModel: ChatViewModel = viewModel()) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val conversations = viewModel.conversations
    val current = viewModel.currentConversation
    var input by remember { mutableStateOf("") }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = DarkSurface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_logo_white),
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Slasty", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
                HorizontalDivider(color = DarkSurfaceHigh)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                ) {
                    Surface(
                        color = DarkSurfaceHigh,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.newChat()
                                input = ""
                                scope.launch { drawerState.close() }
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Outlined.Add,
                                contentDescription = null,
                                tint = TextPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Nouveau chat", color = TextPrimary, fontSize = 14.sp)
                        }
                    }
                }
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(conversations, key = { it.id }) { conversation ->
                        ConversationItem(
                            conversation = conversation,
                            isSelected = conversation.id == viewModel.currentConversationId,
                            onClick = {
                                viewModel.selectConversation(conversation.id)
                                scope.launch { drawerState.close() }
                            },
                            onDelete = { viewModel.deleteConversation(conversation.id) },
                        )
                    }
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DarkBackground)
                .safeDrawingPadding()
                .imePadding(),
        ) {
            ChatTopBar(
                onMenu = { scope.launch { drawerState.open() } },
                model = viewModel.currentModel,
                onModelSelected = { viewModel.currentModel = it },
                onNewChat = {
                    viewModel.newChat()
                    input = ""
                },
            )
            MessagesList(
                conversation = current,
                onRetry = { viewModel.retry() },
                onSuggestion = { input = it },
                modifier = Modifier.weight(1f),
            )
            InputBar(
                value = input,
                onValueChange = { input = it },
                isGenerating = viewModel.isGenerating,
                onSend = {
                    viewModel.send(input)
                    input = ""
                },
                onStop = { viewModel.stop() },
            )
        }
    }
}

@Composable
private fun ChatTopBar(
    onMenu: () -> Unit,
    model: AiModel,
    onModelSelected: (AiModel) -> Unit,
    onNewChat: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onMenu) {
            Icon(Icons.Default.Menu, contentDescription = "Historique", tint = TextPrimary)
        }
        Icon(
            painterResource(R.drawable.ic_logo_white),
            contentDescription = null,
            tint = TextPrimary,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text("Slasty", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        Box {
            TextButton(onClick = { menuOpen = true }) {
                Text(model.label, color = TextSecondary, fontSize = 13.sp)
                Icon(Icons.Default.ArrowDropDown, contentDescription = "Modèles", tint = TextSecondary)
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                containerColor = DarkSurfaceHigh,
            ) {
                AiModel.entries.forEach { entry ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    entry.label,
                                    color = if (entry == model) TextPrimary else TextSecondary,
                                    fontSize = 14.sp,
                                    fontWeight = if (entry == model) FontWeight.SemiBold else FontWeight.Normal,
                                )
                                Text(entry.description, color = TextSecondary, fontSize = 11.sp)
                            }
                        },
                        onClick = {
                            onModelSelected(entry)
                            menuOpen = false
                        },
                    )
                }
            }
        }
        IconButton(onClick = onNewChat) {
            Icon(Icons.Outlined.Add, contentDescription = "Nouveau chat", tint = TextPrimary)
        }
    }
}

@Composable
private fun MessagesList(
    conversation: Conversation?,
    onRetry: () -> Unit,
    onSuggestion: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (conversation == null || conversation.messages.isEmpty()) {
        WelcomeScreen(onSuggestion = onSuggestion, modifier = modifier)
        return
    }
    val listState = rememberLazyListState()
    val messages = conversation.messages
    val lastLength = messages.lastOrNull()?.content?.length ?: 0

    LaunchedEffect(messages.size, lastLength) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.size - 1)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(messages, key = { it.id }) { message ->
            MessageItem(message = message, onRetry = onRetry)
        }
    }
}

@Composable
private fun MessageItem(message: Message, onRetry: () -> Unit) {
    when (message.role) {
        Role.USER -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Surface(
                color = DarkBubble,
                shape = RoundedCornerShape(20.dp),
            ) {
                Text(
                    message.content,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
        Role.ASSISTANT -> Column(modifier = Modifier.fillMaxWidth()) {
            if (message.content.isNotEmpty() || !message.isStreaming) {
                if (message.isError) {
                    Surface(color = ErrorTint, shape = RoundedCornerShape(12.dp)) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(message.content, color = TextPrimary, fontSize = 14.sp, lineHeight = 20.sp)
                            TextButton(onClick = onRetry) {
                                Text("Réessayer", color = TextPrimary, fontSize = 13.sp)
                            }
                        }
                    }
                } else {
                    MarkdownText(message.content)
                }
            }
            if (message.isStreaming && message.content.isEmpty()) {
                TypingIndicator()
            }
        }
    }
}

@Composable
private fun TypingIndicator() {
    val transition = rememberInfiniteTransition(label = "typing")
    val alpha by transition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "typingAlpha",
    )
    Row(modifier = Modifier.padding(vertical = 6.dp)) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(TextSecondary.copy(alpha = alpha)),
            )
        }
    }
}

@Composable
private fun WelcomeScreen(onSuggestion: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1.2f))
        Icon(
            painterResource(R.drawable.ic_logo_white),
            contentDescription = null,
            tint = TextPrimary,
            modifier = Modifier.size(72.dp),
        )
        Spacer(Modifier.height(20.dp))
        Text("Slasty", color = TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Votre assistant de code IA.\nGratuit, sans compte et sans limite.",
            color = TextSecondary,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.weight(1f))
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            suggestions.forEach { suggestion ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(DarkSurface)
                        .clickable { onSuggestion(suggestion) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(suggestion, color = TextSecondary, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.weight(1.2f))
    }
}

@Composable
private fun ConversationItem(
    conversation: Conversation,
    isSelected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) DarkSurfaceHigh else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            conversation.title,
            color = TextPrimary,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Outlined.Delete,
                contentDescription = "Supprimer",
                tint = TextSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun InputBar(
    value: String,
    onValueChange: (String) -> Unit,
    isGenerating: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    Surface(
        color = DarkSurface,
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 10.dp),
                textStyle = TextStyle(color = TextPrimary, fontSize = 15.sp),
                cursorBrush = SolidColor(TextPrimary),
                maxLines = 5,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (value.isNotBlank() && !isGenerating) {
                            keyboard?.hide()
                            onSend()
                        }
                    },
                ),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) {
                            Text(
                                "Envoyer un message…",
                                color = TextSecondary,
                                fontSize = 15.sp,
                            )
                        }
                        inner()
                    }
                },
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (!isGenerating && value.isBlank()) DarkSurfaceHigh else TextPrimary)
                    .clickable {
                        when {
                            isGenerating -> onStop()
                            value.isNotBlank() -> {
                                keyboard?.hide()
                                onSend()
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (isGenerating) Icons.Default.Stop else Icons.Default.ArrowUpward,
                    contentDescription = if (isGenerating) "Arrêter" else "Envoyer",
                    tint = if (!isGenerating && value.isBlank()) TextSecondary else DarkBackground,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
