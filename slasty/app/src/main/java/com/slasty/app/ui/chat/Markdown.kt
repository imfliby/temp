package com.slasty.app.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slasty.app.ui.theme.CodeBackground
import com.slasty.app.ui.theme.CodeHeader
import com.slasty.app.ui.theme.TextPrimary
import com.slasty.app.ui.theme.TextSecondary

private sealed class Block {
    data class Code(val language: String, val code: String) : Block()
    data class Text(val text: String) : Block()
}

private val codeFenceRegex = Regex("```([\\w+#.-]*)\\n?([\\s\\S]*?)(?:```|$)")
private val inlineRegex = Regex("`([^`\\n]+)`|\\*\\*([^*\\n]+)\\*\\*")

private fun parseBlocks(input: String): List<Block> {
    val blocks = mutableListOf<Block>()
    var index = 0
    for (match in codeFenceRegex.findAll(input)) {
        if (match.range.first > index) {
            blocks.add(Block.Text(input.substring(index, match.range.first)))
        }
        blocks.add(Block.Code(match.groupValues[1], match.groupValues[2].removeSuffix("\n")))
        index = match.range.last + 1
    }
    if (index < input.length) blocks.add(Block.Text(input.substring(index)))
    return blocks
}

@Composable
fun MarkdownText(text: String) {
    val blocks = remember(text) { parseBlocks(text) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block) {
                is Block.Code -> CodeBlock(block.language, block.code)
                is Block.Text -> RichText(block.text)
            }
        }
    }
}

@Composable
private fun RichText(text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        text.trim().lines().forEach { line ->
            when {
                line.startsWith("### ") -> Text(
                    line.removePrefix("### "),
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                line.startsWith("## ") -> Text(
                    line.removePrefix("## "),
                    color = TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                line.startsWith("# ") -> Text(
                    line.removePrefix("# "),
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                line.startsWith("- ") || line.startsWith("* ") -> Row {
                    Text("•  ", color = TextPrimary, fontSize = 15.sp, lineHeight = 22.sp)
                    InlineText(line.drop(2))
                }
                line.startsWith("> ") -> Text(
                    line.drop(2),
                    color = TextSecondary,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontStyle = FontStyle.Italic,
                )
                line.isBlank() -> Spacer(Modifier.height(6.dp))
                else -> InlineText(line)
            }
        }
    }
}

@Composable
private fun InlineText(text: String) {
    val annotated = remember(text) {
        buildAnnotatedString {
            var last = 0
            for (match in inlineRegex.findAll(text)) {
                append(text.substring(last, match.range.first))
                val code = match.groupValues[1]
                val bold = match.groupValues[2]
                if (code.isNotEmpty()) {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            background = Color(0xFF2A2A2A),
                            color = Color(0xFFE8E8E8),
                        )
                    ) { append(code) }
                } else if (bold.isNotEmpty()) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bold) }
                }
                last = match.range.last + 1
            }
            append(text.substring(last))
        }
    }
    Text(annotated, color = TextPrimary, fontSize = 15.sp, lineHeight = 22.sp)
}

@Composable
private fun CodeBlock(language: String, code: String) {
    val clipboard = LocalClipboardManager.current
    val copied = remember { mutableStateOf(false) }
    Surface(
        color = CodeBackground,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CodeHeader)
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    language.ifBlank { "code" },
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = {
                    clipboard.setText(AnnotatedString(code))
                    copied.value = true
                }) {
                    Icon(
                        if (copied.value) Icons.Default.Check else Icons.Default.ContentCopy,
                        contentDescription = "Copier",
                        tint = TextSecondary,
                        modifier = Modifier.height(16.dp),
                    )
                }
            }
            SelectionContainer {
                Text(
                    code,
                    color = Color(0xFFDCDCDC),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp),
                )
            }
        }
    }
}
