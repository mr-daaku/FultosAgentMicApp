package com.example.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.link.PlanItem
import com.example.link.TranscriptEntry
import com.example.ui.theme.FultosTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranscriptPlanSheet(
    history: List<TranscriptEntry>,
    plan: List<PlanItem>,
    onSendTextCommand: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draftCommand by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = FultosTokens.Surface,
        contentColor = FultosTokens.TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text("Plan Checklist", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(8.dp))
            if (plan.isEmpty()) {
                Text("Abhi koi active plan steps nahi hain.", style = MaterialTheme.typography.bodyMedium)
            } else {
                plan.forEach { step ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 5.dp),
                    ) {
                        val (icon, tint) = when (step.status) {
                            "done" -> Icons.Filled.CheckCircle to FultosTokens.StatusOk
                            "doing" -> Icons.Filled.Schedule to FultosTokens.StatusWarn
                            "failed" -> Icons.Filled.ErrorOutline to FultosTokens.StatusError
                            else -> Icons.Filled.RadioButtonUnchecked to FultosTokens.TextMuted
                        }
                        Icon(icon, contentDescription = step.status, tint = tint, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(step.goal, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = FultosTokens.Border)
            Spacer(modifier = Modifier.height(14.dp))

            Text("Transcript & Replies", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 100.dp, max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(history, key = { it.id }) { item ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (item.isReply) FultosTokens.PrimaryDeep.copy(alpha = 0.55f)
                                else FultosTokens.BgDeep.copy(alpha = 0.65f)
                            )
                            .border(1.dp, FultosTokens.Border, RoundedCornerShape(16.dp))
                            .padding(12.dp),
                    ) {
                        Column {
                            Text(
                                text = if (item.isReply) "FultosAgent" else "You",
                                style = MaterialTheme.typography.labelSmall,
                                color = FultosTokens.AccentLight,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(item.text, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = draftCommand,
                    onValueChange = { draftCommand = it },
                    placeholder = { Text("Type command (optional)…", color = FultosTokens.TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FultosTokens.AccentLight,
                        unfocusedBorderColor = FultosTokens.Border,
                        focusedTextColor = FultosTokens.TextPrimary,
                        unfocusedTextColor = FultosTokens.TextPrimary,
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sheet_command_input"),
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        val trimmed = draftCommand.trim()
                        if (trimmed.isNotEmpty()) {
                            onSendTextCommand(trimmed)
                            draftCommand = ""
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(FultosTokens.Primary)
                        .testTag("sheet_send_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send command",
                        tint = FultosTokens.TextPrimary,
                    )
                }
            }
        }
    }
}
