package com.jd.recapstudio

import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

private val BgDark = Color(0xFF0E0E10)
private val CardDark = Color(0xFF1C1C20)
private val AccentOrange = Color(0xFFE05D2B)
private val AccentSoft = Color(0xFF3A2018)
private val TextMuted = Color(0xFFA0A0A8)
private val DoneGreen = Color(0xFF2ECC71)

data class SrtCue(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val timeLabel: String,
    val text: String,
    val audioReady: Boolean = false
)

data class VideoProject(
    val id: String,
    val title: String,
    val uri: Uri?,
    val durationLabel: String,
    val langCode: String,
    val cues: List<SrtCue> = emptyList()
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AccentOrange,
                    background = BgDark,
                    surface = CardDark,
                    onSurface = Color.White,
                    onBackground = Color.White
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = BgDark) {
                    JDRecapApp()
                }
            }
        }
    }
}

@Composable
fun JDRecapApp() {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var projects by remember { mutableStateOf<List<VideoProject>>(emptyList()) }
    var actionProject by remember { mutableStateOf<VideoProject?>(null) }
    var activeProject by remember { mutableStateOf<VideoProject?>(null) }
    var activeMode by remember { mutableStateOf("recap") } // "recap" or "translate"

    // If user opened a project in Recap/Translate studio
    val current = activeProject
    if (current != null) {
        RecapWorkspaceScreen(
            project = current,
            mode = activeMode,
            onUpdateProject = { updated ->
                activeProject = updated
                projects = projects.map { if (it.id == updated.id) updated else it }
            },
            onClose = { activeProject = null }
        )
        return
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val title = getFileName(context, uri)
            val duration = getVideoDurationLabel(context, uri)
            val newProj = VideoProject(
                id = System.currentTimeMillis().toString(),
                title = title,
                uri = uri,
                durationLabel = duration,
                langCode = "ZH"
            )
            projects = listOf(newProj) + projects
            Toast.makeText(context, "ဗီဒီယို ထည့်ပြီးပါပြီ", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        containerColor = BgDark,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF151518)) {
                val tabs = listOf(
                    "ဗီဒီယို" to "🎬",
                    "အသံ" to "🎙️",
                    "ထုတ်ပြီး" to "📤",
                    "အင်ဂျင်" to "⚙️",
                    "အကူအညီ" to "❓"
                )
                tabs.forEachIndexed { idx, (label, icon) ->
                    NavigationBarItem(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        icon = { Text(icon, fontSize = 18.sp) },
                        label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.Black,
                            selectedTextColor = Color.White,
                            indicatorColor = Color.White,
                            unselectedTextColor = TextMuted
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (selectedTab) {
                0 -> VideosHomeTab(
                    projects = projects,
                    onPickVideo = { videoPicker.launch("video/*") },
                    onAddLink = { link ->
                        Toast.makeText(
                            context,
                            "Link downloader engine ကို v0.4.0 မှာ ချိတ်ပေးပါမယ်: $link",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onClickProject = { proj -> actionProject = proj },
                    onDeleteProject = { proj ->
                        projects = projects.filterNot { it.id == proj.id }
                    }
                )
                1 -> SimpleInfoTab("အသံ (Burmese TTS)", "v0.4.0 မှာ ယောကျ်ားလေး / မိန်းကလေး အသံများ ထည့်ပြီး စာရိုက်အသံထုတ်နိုင်ပါမည်။")
                2 -> SimpleInfoTab("ထုတ်ပြီး (Exports)", "Export ထုတ်ပြီးသော MP4 ဗီဒီယိုများ ဒီနေရာတွင် ပေါ်ပါမည်။")
                3 -> SimpleInfoTab("အင်ဂျင် (AI Engines)", "Whisper (Caption) နှင့် Burmese TTS Model များ ဒေါင်းလုဒ်ဆွဲရန် နေရာ။")
                4 -> SimpleInfoTab("အကူအညီ (Help)", "JD Movie Recap Studio v0.3.0\n\n1. Folder ခလုတ်နှိပ်ပြီး ဗီဒီယိုထည့်ပါ\n2. ဗီဒီယိုကိုနှိပ်ပြီး Recap (သို့) ဘာသာပြန် ရွေးပါ\n3. ဇာတ်ညွှန်းထဲတွင် .srt သွင်းပြီး အသံများ tab တွင် စစ်ဆေးပါ။")
            }
        }
    }

    // Action Dialog (Photo 2 style)
    val selectedForDialog = actionProject
    if (selectedForDialog != null) {
        Dialog(onDismissRequest = { actionProject = null }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF1F1F24),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "ဘာလုပ်ချင်ပါသလဲ?",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            "✕",
                            color = TextMuted,
                            fontSize = 18.sp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { actionProject = null }
                                .padding(6.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = selectedForDialog.title,
                        fontSize = 13.sp,
                        color = TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    ActionOptionCard(
                        icon = "🗣️",
                        title = "Recap",
                        subtitle = "ဇာတ်ညွှန်း၊ အသံနှင့် တည်းဖြတ်ခန်း",
                        onClick = {
                            activeMode = "recap"
                            activeProject = selectedForDialog
                            actionProject = null
                        }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    ActionOptionCard(
                        icon = "文A",
                        title = "ဘာသာပြန်",
                        subtitle = "ဗီဒီယိုရဲ့ မူရင်းအသံပေါ်မှာ ဘာသာပြန်စာတန်း",
                        onClick = {
                            activeMode = "translate"
                            activeProject = selectedForDialog
                            actionProject = null
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun VideosHomeTab(
    projects: List<VideoProject>,
    onPickVideo: () -> Unit,
    onAddLink: (String) -> Unit,
    onClickProject: (VideoProject) -> Unit,
    onDeleteProject: (VideoProject) -> Unit
) {
    var linkText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(AccentOrange),
                    contentAlignment = Alignment.Center
                ) {
                    Text("JD", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text("JD MOVIE", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("RECAP STUDIO", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AccentOrange)
                }
            }
            Text("v0.3.0", fontSize = 12.sp, color = TextMuted)
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Link input + Download + Upload Folder row (Photo 1 style)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = linkText,
                onValueChange = { linkText = it },
                placeholder = { Text("လင့်ခ် ထည့်ပါ", color = TextMuted, fontSize = 14.sp) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentOrange,
                    unfocusedBorderColor = Color(0xFF2E2E35),
                    focusedContainerColor = CardDark,
                    unfocusedContainerColor = CardDark
                ),
                modifier = Modifier.weight(1f).height(52.dp)
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(AccentSoft)
                    .clickable {
                        if (linkText.isNotBlank()) onAddLink(linkText.trim())
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("⬇", color = AccentOrange, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(AccentSoft)
                    .clickable { onPickVideo() },
                contentAlignment = Alignment.Center
            ) {
                Text("📁", fontSize = 18.sp)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (projects.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("ဗီဒီယို မရှိသေးပါ", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("အပေါ်က 📁 Folder ခလုတ်ကို နှိပ်ပြီး ဗီဒီယိုထည့်ပါ", color = TextMuted, fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(projects, key = { it.id }) { proj ->
                    val readyCount = proj.cues.count { it.audioReady }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardDark),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onClickProject(proj) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Thumbnail box
                            Box(
                                modifier = Modifier
                                    .size(width = 76.dp, height = 64.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF2B2B33)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("🎬", fontSize = 24.sp)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = proj.title,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(proj.durationLabel, color = TextMuted, fontSize = 12.sp)
                                    BadgeChip("CC ${proj.langCode}", AccentSoft, AccentOrange)
                                    BadgeChip("$readyCount/${proj.cues.size}", Color(0xFF292932), Color(0xFFD0D0D8))
                                }
                            }
                            Text(
                                text = "🗑",
                                fontSize = 18.sp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onDeleteProject(proj) }
                                    .padding(8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ActionOptionCard(icon: String, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF2A2A31))
            .clickable { onClick() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(AccentSoft),
            contentAlignment = Alignment.Center
        ) {
            Text(icon, color = AccentOrange, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = TextMuted, fontSize = 12.sp)
        }
        Text("›", color = TextMuted, fontSize = 22.sp)
    }
}

@Composable
fun RecapWorkspaceScreen(
    project: VideoProject,
    mode: String,
    onUpdateProject: (VideoProject) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var subTab by remember { mutableIntStateOf(if (project.cues.isNotEmpty()) 1 else 0) }
    var speedLabel by remember { mutableStateOf("1.0x") }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var selectedVoice by remember { mutableStateOf("JD Deep (Male)") }
    var showVoiceMenu by remember { mutableStateOf(false) }
    var pasteScript by remember { mutableStateOf("") }

    val exoPlayer = remember(context) { ExoPlayer.Builder(context).build() }
    DisposableEffect(Unit) { onDispose { exoPlayer.release() } }
    LaunchedEffect(project.uri) {
        project.uri?.let {
            exoPlayer.setMediaItem(MediaItem.fromUri(it))
            exoPlayer.prepare()
        }
    }

    val srtPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = context.contentResolver.openInputStream(uri)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            val parsed = parseSrt(content)
            onUpdateProject(project.copy(cues = parsed))
            Toast.makeText(context, "Subtitle ${parsed.size} ကြောင်း သွင်းပြီးပါပြီ", Toast.LENGTH_SHORT).show()
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(BgDark).padding(14.dp)) {
        // Top header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = project.title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            BadgeChip(if (mode == "recap") "Recap" else "Translate", AccentSoft, AccentOrange)
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(CardDark)
                    .clickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
                Text("✕", color = Color.White, fontSize = 14.sp)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Segmented step bar (Photo 3 style)
        val steps = listOf("ဇာတ်ညွှန်း", "အသံများ", "မျက်နှာဖုံး", "တည်းဖြတ်")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(CardDark)
                .padding(4.dp)
        ) {
            steps.forEachIndexed { idx, label ->
                val selected = subTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) Color(0xFF0A0A0C) else Color.Transparent)
                        .clickable { subTab = idx }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else TextMuted,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (subTab) {
            // ဇာတ်ညွှန်း Tab
            0 -> {
                if (project.uri != null) {
                    AndroidView(
                        factory = { ctx -> PlayerView(ctx).apply { player = exoPlayer; useController = true } },
                        modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { srtPicker.launch("*/*") },
                        modifier = Modifier.weight(1f)
                    ) { Text("Import .srt") }
                    OutlinedButton(
                        onClick = {
                            if (project.cues.isEmpty()) {
                                Toast.makeText(context, ".srt အရင်သွင်းပါ", Toast.LENGTH_SHORT).show()
                            } else {
                                clipboard.setText(AnnotatedString(buildRecapPrompt(project.cues)))
                                Toast.makeText(context, "AI Prompt Copy ကူးပြီးပါပြီ", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Copy AI Prompt") }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = pasteScript,
                    onValueChange = { pasteScript = it },
                    placeholder = { Text("ChatGPT / Gemini က ပြန်ရတဲ့ မြန်မာ .srt / script ကို ဒီမှာ paste ချပါ...", color = TextMuted, fontSize = 13.sp) },
                    modifier = Modifier.fillMaxWidth().height(140.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        val parsed = parseSrt(pasteScript)
                        if (parsed.isNotEmpty()) {
                            onUpdateProject(project.copy(cues = parsed))
                            subTab = 1
                        } else {
                            val lines = pasteScript.lines().map { it.trim() }.filter { it.isNotEmpty() }
                            if (lines.isNotEmpty()) {
                                val simpleCues = lines.mapIndexed { i, txt ->
                                    SrtCue(i + 1, i * 3000L, (i + 1) * 3000L, "00:00", txt)
                                }
                                onUpdateProject(project.copy(cues = simpleCues))
                                subTab = 1
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Script သွင်းပြီး အသံများ Tab သို့သွားမည်") }
            }

            // အသံများ Tab (Photo 3 2-column grid!)
            1 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box {
                        OutlinedButton(onClick = { showSpeedMenu = true }) {
                            Text("အမြန်နှုန်း: $speedLabel ▾", fontSize = 12.sp, color = Color.White)
                        }
                        DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }) {
                            listOf("0.8x", "1.0x", "1.2x", "1.5x").forEach { sp ->
                                DropdownMenuItem(
                                    text = { Text(sp) },
                                    onClick = { speedLabel = sp; showSpeedMenu = false }
                                )
                            }
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { showVoiceMenu = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("$selectedVoice ▾", fontSize = 12.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        DropdownMenu(expanded = showVoiceMenu, onDismissRequest = { showVoiceMenu = false }) {
                            listOf("JD Deep (Male)", "JD Story (Male)", "JD Soft (Female)", "JD Bright (Female)").forEach { v ->
                                DropdownMenuItem(
                                    text = { Text(v) },
                                    onClick = { selectedVoice = v; showVoiceMenu = false }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val readyCount = project.cues.count { it.audioReady }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("$readyCount/${project.cues.size} စာကြောင်း", color = TextMuted, fontSize = 13.sp)
                    Button(
                        onClick = {
                            if (project.cues.isEmpty()) {
                                Toast.makeText(context, "ဇာတ်ညွှန်း tab မှာ .srt (သို့) script အရင်သွင်းပါ", Toast.LENGTH_SHORT).show()
                            } else {
                                val updated = project.cues.map { it.copy(audioReady = true) }
                                onUpdateProject(project.copy(cues = updated))
                                Toast.makeText(context, "Demo: အားလုံးအသံပြည့်သွားပါပြီ (TTS engine v0.4.0)", Toast.LENGTH_SHORT).show()
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(if (readyCount == project.cues.size && project.cues.isNotEmpty()) "✓ အားလုံးအသံရပြီ" else "Make All", fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (project.cues.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("ဇာတ်ညွှန်း tab မှာ .srt သို့မဟုတ် script အရင်ထည့်ပေးပါ", color = TextMuted, fontSize = 13.sp)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(project.cues) { cue ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 110.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(CardDark)
                                    .border(1.dp, Color(0xFF2B2B33), RoundedCornerShape(16.dp))
                                    .padding(12.dp)
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(AccentSoft)
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("${cue.index}", color = AccentOrange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        if (cue.audioReady) {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(DoneGreen),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("✓", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = cue.text,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            2 -> SimpleInfoTab("မျက်နှာဖုံး (Thumbnail / Title)", "နောက်အဆင့်မှာ Title, Logo, Border စတိုင်များ ထည့်သွင်းနိုင်ပါမည်။")
            3 -> SimpleInfoTab("တည်းဖြတ် (Editor & Export)", "နောက်အဆင့်မှာ FFmpeg နဲ့ အသံထပ်၊ မြန်မာစာတန်းထိုးပြီး MP4 Export ထုတ်နိုင်ပါမည်။")
        }
    }
}

@Composable
fun BadgeChip(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SimpleInfoTab(title: String, desc: String) {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(10.dp))
            Text(desc, color = TextMuted, fontSize = 14.sp, lineHeight = 22.sp)
        }
    }
}

private fun getFileName(context: android.content.Context, uri: Uri): String {
    var name = "Selected Video"
    try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) name = cursor.getString(idx) ?: name
            }
        }
    } catch (_: Exception) {}
    return name
}

private fun getVideoDurationLabel(context: android.content.Context, uri: Uri): String {
    return try {
        val mmr = MediaMetadataRetriever()
        mmr.setDataSource(context, uri)
        val durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        mmr.release()
        val totalSec = durMs / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%d:%02d", m, s)
    } catch (_: Exception) {
        "0:00"
    }
}

private fun parseSrt(raw: String): List<SrtCue> {
    val normalized = raw.replace("\r\n", "\n").replace("\r", "\n").trim()
    if (normalized.isEmpty()) return emptyList()
    val blocks = normalized.split(Regex("\n\n+"))
    val result = mutableListOf<SrtCue>()
    for (block in blocks) {
        val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val timeIdx = lines.indexOfFirst { it.contains("-->") }
        if (timeIdx == -1) continue
        val idx = lines.first().toIntOrNull() ?: (result.size + 1)
        val parts = lines[timeIdx].split("-->").map { it.trim() }
        if (parts.size != 2) continue
        val text = lines.drop(timeIdx + 1).joinToString("\n")
        if (text.isNotEmpty()) {
            result.add(SrtCue(idx, parseTimeToMs(parts[0]), parseTimeToMs(parts[1]), "${parts[0]} → ${parts[1]}", text))
        }
    }
    return result
}

private fun parseTimeToMs(timeStr: String): Long {
    val clean = timeStr.replace('.', ',')
    val mainAndMs = clean.split(",")
    val hms = mainAndMs[0].split(":").mapNotNull { it.toLongOrNull() }
    if (hms.size != 3) return 0L
    val ms = mainAndMs.getOrNull(1)?.take(3)?.padEnd(3, '0')?.toLongOrNull() ?: 0L
    return ((hms[0] * 3600) + (hms[1] * 60) + hms[2]) * 1000 + ms
}

private fun buildRecapPrompt(cues: List<SrtCue>): String {
    val sb = StringBuilder()
    sb.appendLine("အောက်ပါ subtitle များကို ကြည့်ပြီး သဘာဝကျသော မြန်မာ Movie Recap script အဖြစ် ပြန်ရေးပေးပါ။ နံပါတ်နှင့် timestamp အတိုင်း ပြန်ပေးပါ။")
    sb.appendLine()
    for (cue in cues) {
        sb.appendLine("${cue.index}")
        sb.appendLine(cue.timeLabel.replace("→", "-->"))
        sb.appendLine(cue.text)
        sb.appendLine()
    }
    return sb.toString()
}
