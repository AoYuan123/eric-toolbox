package com.eric.toolbox.modules.family

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.eric.toolbox.core.Store
import java.time.LocalDate
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class PregnancyPage { OVERVIEW, ALBUM, WEIGHT, DIARY, TIMELINE, PLAN }
private val pregnancyColors = lightColorScheme(
    primary = Color(0xFF446658),
    secondaryContainer = Color(0xFFDCEBE0),
    onSecondaryContainer = Color(0xFF233E32),
    tertiaryContainer = Color(0xFFF4E2DB),
    onTertiaryContainer = Color(0xFF55382E),
    background = Color(0xFFF7F9F5),
    surface = Color(0xFFFCFDFB),
    onSurface = Color(0xFF22312B),
)

@Composable
internal fun PregnancyScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Store.module(ctx, "family") }
    val scope = rememberCoroutineScope()
    val today = FamilyDate.today()
    var page by remember { mutableStateOf(PregnancyPage.OVERVIEW) }
    var day by remember { mutableStateOf(today) }
    var edd by remember { mutableStateOf(FamilyStore.edd(ctx)) }
    var birth by remember { mutableStateOf(FamilyStore.birth(ctx)) }
    var photos by remember { mutableStateOf(FamilyStore.load(ctx).filter { it.kind == Kind.PHOTO }) }
    var done by remember { mutableStateOf(FamilyStore.doneKeys(ctx)) }
    var editDue by remember { mutableStateOf(false) }
    var pickDay by remember { mutableStateOf(false) }
    var image by remember { mutableStateOf<Entry?>(null) }
    var recordRevision by remember { mutableIntStateOf(0) }
    var albumMessage by remember { mutableStateOf("") }
    var importing by remember { mutableStateOf(false) }
    val addPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val date = day
            importing = true
            albumMessage = "正在添加照片…"
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    val mime = ctx.contentResolver.getType(uri)
                    val ext = mime?.let { android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(it) } ?: "jpg"
                    val name = FamilyStore.newName(ctx, Kind.PHOTO, ext)
                    val file = FamilyStore.fileOf(ctx, name)
                    runCatching {
                        val input = ctx.contentResolver.openInputStream(uri) ?: error("无法读取照片")
                        input.use { from -> file.outputStream().use { to ->
                            val buffer = ByteArray(32 * 1024)
                            var total = 0L
                            while (true) {
                                val n = from.read(buffer)
                                if (n < 0) break
                                total += n
                                require(total <= 32L * 1024 * 1024) { "照片超过 32 MB" }
                                to.write(buffer, 0, n)
                            }
                        } }
                        val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        android.graphics.BitmapFactory.decodeFile(file.absolutePath, options)
                        require(options.outWidth > 0 && options.outHeight > 0) { "无法识别这种图片格式" }
                        val id = UUID.randomUUID().toString()
                        FamilyStore.add(ctx, Entry(id, Kind.PHOTO, name, atMs = FamilyDate.atDay(date),
                            madeAtMs = System.currentTimeMillis()))
                        FamilyStore.load(ctx).filter { it.kind == Kind.PHOTO }.also {
                            check(it.any { photo -> photo.id == id }) { "照片未能保存" }
                        }
                    }.onFailure { file.delete() }
                }
                imported.onSuccess { photos = it; albumMessage = "已添加到相册和记忆绳" }
                    .onFailure { albumMessage = it.message ?: "未能添加照片" }
                importing = false
            }
        }
    }
    fun recordKey(type: String, date: LocalDate) = "pregnancy_${type}_$date"
    fun returnHome() {
        edd = FamilyStore.edd(ctx)
        birth = FamilyStore.birth(ctx)
        photos = FamilyStore.load(ctx).filter { it.kind == Kind.PHOTO }
        done = FamilyStore.doneKeys(ctx)
        page = PregnancyPage.OVERVIEW
    }
    BackHandler(page != PregnancyPage.OVERVIEW && page != PregnancyPage.TIMELINE) { returnHome() }

    if (page == PregnancyPage.TIMELINE) {
        FamilyScreen(::returnHome)
        return
    }
    if (page == PregnancyPage.PLAN) {
        FamilyPlanScreen(edd, birth, done, { key, checked ->
            FamilyStore.setDone(ctx, key, checked)
            done = FamilyStore.doneKeys(ctx)
            FamilyReminder.schedule(ctx)
        }, { editDue = true }, ::returnHome)
    } else MaterialTheme(colorScheme = pregnancyColors) {
        Surface(Modifier.fillMaxSize(), color = pregnancyColors.background) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = if (page == PregnancyPage.OVERVIEW) onBack else ::returnHome) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                    Text(when (page) {
                        PregnancyPage.ALBUM -> "孕期相册"
                        PregnancyPage.WEIGHT -> "孕期体重"
                        PregnancyPage.DIARY -> "孕期日记"
                        else -> "孕期 · 记忆绳"
                    }, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
                when (page) {
                    PregnancyPage.OVERVIEW -> Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(FamilyDate.long(day), Modifier.weight(1f), fontWeight = FontWeight.Medium, fontSize = 15.sp)
                            if (day != today) TextButton(onClick = { day = today }) { Text("今天") }
                            IconButton(onClick = { pickDay = true }) { Icon(Icons.Filled.CalendarMonth, "选择日期") }
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (offset in -3L..3L) {
                                val date = day.plusDays(offset)
                                FilterChip(date == day, { day = date }, { Text(if (date == today) "今天" else FamilyDate.short(date)) })
                            }
                        }
                        val label = FamilyDate.stageLabel(edd, birth, day)
                        val remaining = edd?.let { FamilyDate.daysBetween(day, it) }
                        val age = FamilyDate.ageLabel(birth, day)
                        Surface(shape = RoundedCornerShape(24.dp), color = pregnancyColors.secondaryContainer) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                    Icon(Icons.Filled.ChildCare, null, tint = pregnancyColors.primary)
                                    Text(if (age.isNotEmpty()) "宝宝成长" else "宝宝孕周", fontSize = 13.sp)
                                }
                                Text(label.ifBlank { if (edd == null) "设置预产期" else "尚未到孕期起点" },
                                    fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
                                if (edd != null && age.isEmpty() && remaining != null) {
                                    Text(when {
                                        remaining > 0 -> "距离预产期 $remaining 天"
                                        remaining == 0L -> "今天是预产期"
                                        else -> "已过预产期 ${-remaining} 天"
                                    }, fontSize = 15.sp)
                                    LinearProgressIndicator(
                                        progress = { ((FamilyDate.GESTATION_DAYS - remaining) / 280f).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                TextButton(onClick = { editDue = true }, contentPadding = PaddingValues(0.dp)) {
                                    Text(edd?.let { "预产期 $it  ·  修改" } ?: "填写预产期")
                                }
                            }
                        }
                        Text("去记录", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        val weight = remember(day, recordRevision) { prefs.getString(recordKey("weight", day), null) }
                        val diary = remember(day, recordRevision) { prefs.getString(recordKey("diary", day), null) }
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            PregnancyTile("记体重", weight?.let { "$it kg" } ?: "记录当天体重", Icons.Filled.MonitorWeight, Modifier.weight(1f)) { page = PregnancyPage.WEIGHT }
                            PregnancyTile("写日记", if (diary.isNullOrBlank()) "记下当天的变化" else "查看当天日记", Icons.Filled.EditNote, Modifier.weight(1f)) { page = PregnancyPage.DIARY }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            PregnancyTile("孕期相册", "本机 · ${photos.size} 张", Icons.Filled.PhotoLibrary, Modifier.weight(1f)) { page = PregnancyPage.ALBUM }
                            PregnancyTile("产检安排", "查看与记录", Icons.Filled.CalendarMonth, Modifier.weight(1f)) { page = PregnancyPage.PLAN }
                        }
                        OutlinedButton(onClick = { page = PregnancyPage.TIMELINE }, modifier = Modifier.fillMaxWidth()) { Text("打开记忆绳") }
                    }
                    PregnancyPage.ALBUM -> {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("本机相册 · ${photos.size} 张", Modifier.weight(1f), fontSize = 13.sp)
                            TextButton(onClick = { addPhoto.launch("image/*") }, enabled = !importing) { Text("添加照片") }
                        }
                        if (albumMessage.isNotBlank()) Text(albumMessage, fontSize = 12.sp)
                        if (photos.isEmpty()) Text("还没有照片，可添加一张记录 ${FamilyDate.short(day)}。", modifier = Modifier.padding(top = 16.dp))
                        LazyVerticalGrid(GridCells.Adaptive(105.dp), modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(photos.sortedByDescending { it.atMs }, key = { it.id }) { photo ->
                                Column {
                                    AsyncImage(FamilyStore.fileOf(ctx, photo.file), "查看照片", Modifier.fillMaxWidth().aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp)).clickable { image = photo }, contentScale = ContentScale.Crop)
                                    Text(FamilyDate.short(photo.atMs), fontSize = 11.sp)
                                }
                            }
                        }
                    }
                    PregnancyPage.WEIGHT, PregnancyPage.DIARY -> {
                        val isWeight = page == PregnancyPage.WEIGHT
                        val type = if (isWeight) "weight" else "diary"
                        val key = recordKey(type, day)
                        var text by remember(key) { mutableStateOf(prefs.getString(key, "").orEmpty()) }
                        val kg = text.trim().replace(',', '.').toDoubleOrNull()
                        val history = remember(type, recordRevision) {
                            prefs.all.entries.filter { it.key.startsWith("pregnancy_${type}_") }
                                .sortedByDescending { it.key }.map { it.key.substringAfterLast('_') to it.value.toString() }
                        }
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextButton(onClick = { pickDay = true }) { Text(FamilyDate.long(day)) }
                            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(),
                                label = { Text(if (isWeight) "体重（kg）" else "记下今天") },
                                minLines = if (isWeight) 1 else 5, singleLine = isWeight,
                                keyboardOptions = KeyboardOptions(keyboardType = if (isWeight) KeyboardType.Decimal else KeyboardType.Text))
                            Button(onClick = {
                                val value = if (isWeight) String.format(Locale.ROOT, "%.2f", kg) else text.trim()
                                prefs.edit().putString(key, value).apply()
                                recordRevision++
                                returnHome()
                            }, enabled = if (isWeight) kg != null && kg in 15.0..500.0 else text.isNotBlank()) { Text("保存记录") }
                            if (isWeight) {
                                val recent = history.asReversed().mapNotNull { (date, value) ->
                                    val weight = value.toFloatOrNull() ?: return@mapNotNull null
                                    runCatching { LocalDate.parse(date) }.getOrNull()?.let { it.toEpochDay() to weight }
                                }.takeLast(14)
                                if (recent.size >= 2) WeightTrend(recent)
                            }
                            if (history.isNotEmpty()) Text("历史记录", fontWeight = FontWeight.SemiBold)
                            history.forEach { (date, value) ->
                                Surface(shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().clickable {
                                    runCatching { LocalDate.parse(date) }.getOrNull()?.let { day = it }
                                }) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text(date, fontSize = 12.sp, color = pregnancyColors.primary)
                                        Text(if (isWeight) "$value kg" else value, maxLines = 3)
                                    }
                                }
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }
    if (editDue) PickDateDialog(edd ?: today.plusDays(280), { editDue = false }) {
        FamilyStore.setEdd(ctx, it)
        FamilyReminder.schedule(ctx)
        edd = it
        editDue = false
    }
    if (pickDay) PickDateDialog(day, { pickDay = false }) {
        day = it
        pickDay = false
    }
    image?.let { photo ->
        Dialog(onDismissRequest = { image = null }) {
            Surface(shape = RoundedCornerShape(20.dp)) {
                Column {
                    AsyncImage(FamilyStore.fileOf(ctx, photo.file), "照片", Modifier.fillMaxWidth().heightIn(max = 520.dp),
                        contentScale = ContentScale.Fit)
                    TextButton(onClick = { image = null }) { Text("关闭") }
                }
            }
        }
    }
}

@Composable
private fun WeightTrend(points: List<Pair<Long, Float>>) {
    val start = points.first().first
    val days = (points.last().first - start).coerceAtLeast(1L)
    val low = points.minOf { it.second }
    val high = points.maxOf { it.second }
    val span = (high - low).coerceAtLeast(.5f)
    val color = pregnancyColors.primary
    Surface(shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("近期变化", fontWeight = FontWeight.SemiBold)
            Canvas(Modifier.fillMaxWidth().height(85.dp)) {
                val margin = 5.dp.toPx()
                val coordinates = points.map { (date, weight) ->
                    Offset(margin + (date - start).toFloat() / days * (size.width - margin * 2),
                        size.height - margin - (weight - low) / span * (size.height - margin * 2))
                }
                coordinates.zipWithNext { a, b -> drawLine(color, a, b, strokeWidth = 2.dp.toPx()) }
                coordinates.forEach { drawCircle(color, 3.dp.toPx(), it) }
            }
            Text("${points.first().second} kg → ${points.last().second} kg", color = color, fontSize = 12.sp)
        }
    }
}

@Composable
private fun PregnancyTile(title: String, detail: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(16.dp), color = pregnancyColors.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFDDE7DE))) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(icon, null, tint = pregnancyColors.primary)
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(detail, color = pregnancyColors.primary, fontSize = 11.sp)
        }
    }
}
