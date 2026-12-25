package io.github.janhurn9400.liquidy.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.janhurn9400.liquidy.R
import io.github.janhurn9400.liquidy.ui.Inter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Settings › About › License: the GPL and the notices of the work by others that ships in the app (assets/licenses). */
@Composable
internal fun LicensesPage(backLabel: String, onBack: () -> Unit) {
    val context = LocalContext.current
    // a few MB of text: read off the main thread, shown a paragraph at a time
    val paragraphs by produceState(emptyList<String>()) {
        value = withContext(Dispatchers.IO) {
            context.assets.open("licenses/notices.txt").bufferedReader().use { it.readText() }.split("\n\n")
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        BasicText("‹ $backLabel", Modifier.clickable(remember { MutableInteractionSource() }, null, onClick = onBack).padding(top = TOP_PAD.dp, bottom = 14.dp),
            style = TextStyle(fontFamily = Inter, fontSize = 17.sp, color = Color(0xFF007AFF)))
        BasicText(stringResource(R.string.about_license), Modifier.padding(bottom = 18.dp),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Color.Black))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
            items(paragraphs) { BasicText(it, Modifier.padding(bottom = 12.dp), style = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 16.sp, color = Color.Black)) }
        }
    }
}
