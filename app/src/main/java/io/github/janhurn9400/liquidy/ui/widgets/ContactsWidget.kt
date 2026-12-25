package io.github.janhurn9400.liquidy.ui.widgets

import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.janhurn9400.liquidy.data.LaunchedWhileStarted
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.data.FavoriteContacts
import io.github.janhurn9400.liquidy.data.FavoriteContacts.Person
import io.github.janhurn9400.liquidy.design.ContactsWidgetLayout as L
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private fun style(size: Float, colour: Color = Color.White, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Inter, fontSize = size.sp, color = colour, fontWeight = weight, textAlign = TextAlign.Center)

/** The starred contacts as round pictures: 4 small, 4 with names wide, 12 large. */
@Composable
internal fun ContactsWidget(cols: Int, rows: Int, modifier: Modifier) {
    val context = LocalContext.current
    val count = if (rows >= 4) L.columns * L.rowsLarge else L.columns
    // empty while loading, null = no permission
    var people by remember(count) { mutableStateOf<List<Person>?>(emptyList()) }
    LaunchedWhileStarted(count) {
        while (true) { people = withContext(Dispatchers.IO) { FavoriteContacts.load(context, count) }; delay(L.refreshMs) }
    }
    ContactsContent(people, cols, rows, modifier)
}

@Composable
internal fun ContactsContent(people: List<Person>?, cols: Int, rows: Int, modifier: Modifier) {
    val context = LocalContext.current
    Box(modifier.background(widgetBackground(L.background)).padding(L.pad.dp), contentAlignment = Alignment.Center) {
        if (people.isNullOrEmpty()) {
            BasicText(stringResource(if (people == null) R.string.widget_contacts_permission else R.string.widget_contacts_empty),
                style = style(L.hint, L.grey))
            return@Box
        }
        val columns = if (cols >= 4) L.columns else 2
        val lines = if (rows >= 4) L.rowsLarge else if (cols >= 4) 1 else 2
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(L.gap.dp)) {
            repeat(lines) { line ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(L.gap.dp)) {
                    repeat(columns) { column ->
                        val person = people.getOrNull(line * columns + column)
                        if (person == null) Spacer(Modifier.weight(1f))
                        else Column(Modifier.weight(1f).fillMaxSize().widgetTap {
                            person.uri?.let { openFromWidget(context, Intent(Intent.ACTION_VIEW, it)) }
                        }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Box(Modifier.weight(1f, fill = false).aspectRatio(1f).clip(CircleShape)
                                .background(Brush.verticalGradient(listOf(L.monogramTop, L.monogramBottom))), contentAlignment = Alignment.Center) {
                                if (person.photo != null) Image(person.photo, person.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                else BasicText(person.initials, style = style(L.initials, weight = FontWeight.SemiBold))
                            }
                            if (cols >= 4) {
                                Spacer(Modifier.height(L.nameGap.dp))
                                BasicText(person.first, style = style(L.name), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
