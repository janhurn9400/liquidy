package io.github.janhurn9400.liquidy.ui.widgets

import io.github.janhurn9400.liquidy.data.LaunchedWhileStarted
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.data.NewsRepository
import io.github.janhurn9400.liquidy.design.NewsWidgetLayout as L
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.delay

private fun style(size: Float, colour: Color = Color.White, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Inter, fontSize = size.sp, lineHeight = (size * 1.22f).sp, color = colour, fontWeight = weight)

/** Top stories: one headline small, two wide, five large. */
@Composable
internal fun NewsWidget(cols: Int, rows: Int, modifier: Modifier, config: String? = null) {
    val context = LocalContext.current
    LaunchedWhileStarted(config) { while (true) { NewsRepository.refresh(context, config); delay(L.checkMs) } }
    NewsContent(NewsRepository.stories(config), cols, rows, modifier)
}

@Composable
internal fun NewsContent(stories: List<NewsRepository.Story>, cols: Int, rows: Int, modifier: Modifier) {
    val context = LocalContext.current
    Column(modifier.background(widgetBackground(L.background)).padding(horizontal = L.pad.dp, vertical = L.padV.dp)) {
        BasicText(stringResource(R.string.widget_news_top), style = style(L.head, L.accent, FontWeight.Bold), maxLines = 1)
        Spacer(Modifier.height(L.gap.dp))
        if (stories.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                BasicText(stringResource(R.string.widget_news_waiting), style = style(L.title, L.grey).copy(textAlign = TextAlign.Center))
            }
            return@Column
        }
        val count = if (rows >= 4) L.listLarge else if (cols >= 4) L.listWide else 1
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(L.gap.dp)) {
            repeat(count) { i ->
                val story = stories.getOrNull(i)
                if (story == null) Spacer(Modifier.weight(1f))
                else Column(Modifier.weight(1f).fillMaxWidth().widgetTap { openLink(context, story.link) }) {
                    BasicText(story.source, style = style(L.source, L.grey, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(story.title, style = style(L.title, weight = FontWeight.SemiBold),
                        maxLines = if (count == 1) L.linesSmall else 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
