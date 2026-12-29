package com.eric.toolbox.modules.read

import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ReaderImageDialog(book: BookContent, path: String, onClose: () -> Unit) {
    val context = LocalContext.current
    var zoom by remember(path) { mutableFloatStateOf(1f) }
    var offset by remember(path) { mutableStateOf(Offset.Zero) }
    var loaded by remember(path) { mutableStateOf(false) }
    var data by remember(path) { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(book, path) {
        data = withContext(Dispatchers.IO) {
            val asset = runCatching { ReaderImages.open(book, path, detail = true) }.getOrNull()
            asset?.stream?.use { input ->
                runCatching {
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val size = input.read(buffer)
                        if (size < 0) break
                        if (output.size() + size > 16 * 1024 * 1024) return@use null
                        output.write(buffer, 0, size)
                    }
                    output.toByteArray()
                }.getOrNull()
            }
        }
        loaded = true
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("书内插图", Modifier.weight(1f))
                    TextButton(onClick = {
                        zoom = if (zoom > 1f) 1f else 2f
                        offset = Offset.Zero
                    }) { Text(if (zoom > 1f) "还原" else "放大") }
                    TextButton(onClick = onClose) { Text("关闭") }
                }
                val transform = rememberTransformableState { scale, pan, _ ->
                    zoom = (zoom * scale).coerceIn(1f, 5f)
                    offset = if (zoom == 1f) Offset.Zero else offset + pan
                }
                Box(Modifier.fillMaxSize().transformable(transform), contentAlignment = Alignment.Center) {
                    val bytes = data
                    if (bytes != null) {
                        val request = remember(bytes) { ImageRequest.Builder(context).data(bytes).size(3000).build() }
                        SubcomposeAsyncImage(request, "书内插图", modifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = offset.x
                            translationY = offset.y
                        }, error = { Text("无法放大这张插图") })
                    } else Text(if (loaded) "无法放大这张插图" else "正在读取插图…")
                }
            }
        }
    }
}
