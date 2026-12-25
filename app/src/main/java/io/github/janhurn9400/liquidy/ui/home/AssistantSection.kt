package io.github.janhurn9400.liquidy.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.data.LaunchedWhileStarted
import io.github.janhurn9400.liquidy.data.assistant.AssistantSettings
import io.github.janhurn9400.liquidy.data.assistant.LocalAssistant
import io.github.janhurn9400.liquidy.data.assistant.Model
import io.github.janhurn9400.liquidy.data.assistant.ModelStore
import io.github.janhurn9400.liquidy.data.assistant.SearchSource

/** Settings › Home Screen › Search: the model to download, and what the assistant may look up. */
@Composable
internal fun AssistantSection() {
    val context = LocalContext.current
    remember { AssistantSettings.load(context) }
    if (!ModelStore.supported) {
        Section(stringResource(R.string.assistant_title), footer = stringResource(R.string.assistant_unsupported)) {}
        return
    }
    PollDownloads()
    Section(stringResource(R.string.assistant_title), footer = stringResource(R.string.assistant_footer)) {
        val answering = AssistantSettings.usable(context)
        Model.entries.forEachIndexed { i, m ->
            if (i > 0) Divider()
            val state = ModelStore.state(context, m)
            val size = "%.1f GB".format(m.bytes / 1e9)
            val value = when (state) {
                ModelStore.State.Absent -> stringResource(R.string.assistant_download, size)
                is ModelStore.State.Loading -> if (state.waiting) stringResource(R.string.assistant_waiting)
                    else stringResource(R.string.assistant_downloading, (state.done * 100 / state.total).toInt())
                ModelStore.State.Checking -> stringResource(R.string.assistant_checking)
                is ModelStore.State.Failed -> stringResource(if (state.space) R.string.assistant_no_space else R.string.assistant_failed_download)
                ModelStore.State.Ready -> stringResource(if (answering == m) R.string.assistant_in_use else R.string.assistant_ready)
            }
            LinkRow(m.label, value) {
                when (state) {
                    ModelStore.State.Absent, is ModelStore.State.Failed -> ModelStore.download(context, m)
                    is ModelStore.State.Loading -> ModelStore.delete(context, m)
                    ModelStore.State.Ready -> { AssistantSettings.setModel(context, m); LocalAssistant.drop() }
                    ModelStore.State.Checking -> {}
                }
            }
            if (state == ModelStore.State.Ready) {
                Divider()
                LinkRow(stringResource(R.string.assistant_remove, m.label)) { LocalAssistant.drop(); ModelStore.delete(context, m) }
            }
        }
    }
    Section(stringResource(R.string.assistant_lookups), footer = stringResource(R.string.assistant_lookups_footer)) {
        ToggleRow(stringResource(R.string.assistant_facts), AssistantSettings.facts) { AssistantSettings.setFacts(context, it) }
        val names = mapOf(SearchSource.Off to R.string.assistant_web_off, SearchSource.Brave to R.string.assistant_web_brave,
            SearchSource.SearXng to R.string.assistant_web_searx)
        names.forEach { (source, label) ->
            Divider()
            Row(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp)
                .clickable(remember { MutableInteractionSource() }, null) { AssistantSettings.setSearch(context, source) }
                .padding(start = 20.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(stringResource(label), Modifier.weight(1f), style = LABEL)
                if (AssistantSettings.search == source) BasicText("✓", style = LABEL.copy(color = Color(0xFF007AFF)))
            }
        }
        if (AssistantSettings.search == SearchSource.Brave) {
            Divider()
            TextRow(AssistantSettings.braveKey, stringResource(R.string.assistant_key_hint), secret = true) { AssistantSettings.setBraveKey(context, it) }
        }
        if (AssistantSettings.search == SearchSource.SearXng) {
            Divider()
            TextRow(AssistantSettings.searxUrl, stringResource(R.string.assistant_url_hint), secret = false) { AssistantSettings.setSearxUrl(context, it) }
        }
    }
}

/** Keeps the progress of a running download current while the page is visible. */
@Composable
private fun PollDownloads() {
    val context = LocalContext.current
    LaunchedWhileStarted(Unit) {
        while (true) {
            Model.entries.forEach { ModelStore.refresh(context, it) }
            kotlinx.coroutines.delay(1000)
        }
    }
}

@Composable
private fun TextRow(value: String, hint: String, secret: Boolean, onChange: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = ROW_H.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) BasicText(hint, style = LABEL.copy(color = GREY))
        BasicTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true, textStyle = LABEL,
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None)
    }
}
