package io.github.bakil309275.alaisai.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.bakil309275.alaisai.AppViewModel
import io.github.bakil309275.alaisai.data.Post

@Composable
fun HomeScreen(vm: AppViewModel) {
    val feed = vm.feed
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Composer(vm) }
        if (feed.error != null) item { ErrorBox(feed.error) { vm.loadFeed(reset = true) } }
        items(feed.posts, key = { it.id }) { PostCard(it) }
        item {
            when {
                feed.loading -> Loading()
                feed.posts.isEmpty() && feed.error == null -> Text("لا منشورات بعد. كن أول من ينشر!", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                !feed.end -> TextButton(onClick = { vm.loadFeed() }, modifier = Modifier.fillMaxWidth()) { Text("تحميل المزيد") }
            }
        }
    }
}

@Composable
private fun Composer(vm: AppViewModel) {
    var text by rememberSaveable { mutableStateOf("") }
    Panel(Modifier.padding(top = 10.dp)) {
        OutlinedTextField(text, { text = it.take(3000) }, label = { Text("بمَ تفكّر؟") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        Button(onClick = { vm.publish(text) { text = "" } }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("نشر") }
    }
}

@Composable
private fun PostCard(p: Post) {
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text((if (p.official) "✅ " else "") + p.author.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text(formatTime(p.ts), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (p.pin) Text("📌 مثبّت", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
        if (p.text.isNotBlank()) Text(p.text)
        if (p.media.isNotEmpty()) Text("📎 ${p.media.size} مرفق (يُعرض في الإصدار القادم)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (p.link.isNotBlank()) Text(p.link, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
        Text("💬 ${p.comments}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
