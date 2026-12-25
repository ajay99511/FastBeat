package com.local.offlinemediaplayer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.local.offlinemediaplayer.R

/**
 * The one way a list says it has nothing to show (UX audit M2 / m5).
 *
 * Three cases, and the caller must pick the right one, because each tells the user something
 * different:
 *  - [isLoading]: the library is still being read. Never show "nothing found" here; it is not true
 *    yet.
 *  - [searchQuery] not blank: the list has items, the search matched none. Says so, with the query,
 *    so a typo is visible.
 *  - otherwise: genuinely empty. [message] says what is missing; [actionLabel] offers the next step
 *    when there is one.
 *
 * The message is a polite live region, so a screen reader hears the change from "Looking…" to the
 * result instead of silence.
 */
@Composable
fun EmptyState(
    message: String,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    searchQuery: String = "",
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val text =
                when {
                    isLoading -> stringResource(R.string.library_loading)
                    searchQuery.isNotBlank() -> stringResource(R.string.search_no_results, searchQuery.trim())
                    else -> message
                }
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            val showAction = !isLoading && searchQuery.isBlank()
            if (showAction && actionLabel != null && onAction != null) {
                OutlinedButton(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}
