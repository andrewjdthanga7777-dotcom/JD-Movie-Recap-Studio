package com.jd.recapstudio

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

// Original JD Studio Color Palette (Midnight Indigo + Electric Cyan + Royal Violet)
private val StudioBg = Color(0xFF0A0F1E)
private val StudioSurface = Color(0xFF131B31)
private val StudioBorder = Color(0xFF233052)
private val ElectricCyan = Color(0xFF00D4FF)
private val RoyalViolet = Color(0xFF7C5CFF)
private val MintSuccess = Color(0xFF2EE59D)
private val SoftText = Color(0xFF9EB0D1)

data class AppLang(val code: String, val label: String, val localeTag: String)

private val SupportedLanguages = listOf(
    AppLang("my", "မြန်မာ (MY)", "my-MM"),
    AppLang("en", "English (EN)", "en-US"),
    AppLang("th", "ไทย (TH)", "th-TH"),
    AppLang("zh", "中文 (ZH)", "zh-CN"),
    AppLang("ja", "日本語 (JA)", "ja-JP"),
    AppLang("ko", "한국어 (KO)", "ko-KR")
)

data class ScriptCue(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val timeLabel: String,
    val text: String,
    val audioPath: String? = null
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = ElectricCyan,
                    secondary = RoyalViolet,
                    background = StudioBg,
                    surface = StudioSurface,
                    onPrimary = Color(0xFF05101F),
                    onSurface = Color.White,
                    onBackground = Color.White
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = StudioBg) {
                    JDStudioScreen()
                }
            }
        }
    }
}

@Composable
fun JDStudioScreen() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("jd_studio_prefs", Context.MODE_PRIVATE) }

    // App State
    var openAiKey by remember { mutableStateOf(prefs.getString("openai_key", "").orEmpty()) }
    var showSettings by remember { mutableStateOf(false) }

    var linkInput by remember { mutableStateOf("") }
    var videoUri by remember { mutableStateOf<Uri?>(null) }

    var selectedLang by remember { mutableStateOf(SupportedLanguages[0]) }
    var showLangMenu by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf("recap") } // "recap" or "translate"

    var rawSourceText by remember { mutableStateOf("") }
    var cues by remember { mutableStateOf<List<ScriptCue>>(emptyList()) }
    var isGeneratingAi by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("Ready • ဗီဒီယိုထည့်ပြီး စတင်လိုက်ပါ") }

    // TTS Engine
    var ttsReady by remember { mutableStateOf(false) }
    var ttsSpeed by remember { mutableFloatStateOf(1.0f) }
    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
        }
        instance
    }
    DisposableEffect(Unit) {
        onDispose { tts.shutdown() }
    }

    // ExoPlayer
    val exoPlayer = remember(context) { ExoPlayer.Builder(context).build() }
    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }
    LaunchedEffect(videoUri) {
        videoUri?.let {
            exoPlayer.setMediaItem(MediaItem.fromUri(it))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = false
        }
    }

    // Pickers
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            videoUri = uri
            statusMessage = "✓ Video Loaded — အခု .srt သွင်းပြီး AI Script ထုတ်နိုင်ပါပြီ"
        }
    }

    val srtPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                rawSourceText = text
                val parsed = parseSrt(text)
                if (parsed.isNotEmpty()) {
                    cues = parsed
                    statusMessage = "✓ Subtitle ${parsed.size} ကြောင်း သွင်းပြီးပါပြီ"
                } else {
                    statusMessage = "Subtitle ဖိုင်ထဲတွင် စာသားမတွေ့ပါ"
                }
            } catch (e: Exception) {
                statusMessage = "ဖိုင်ဖတ်မရပါ: ${e.message}"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Original Studio Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(ElectricCyan, RoyalViolet))),
                    contentAlignment = Alignment.Center
                ) {
                    Text("JD", color = Color(0xFF05101F), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text("JD Movie Recap Studio", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("v0.4.0 • AI Script • Multi-Lang • TTS", fontSize = 11.sp, color = ElectricCyan)
                }
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(StudioSurface)
                    .border(1.dp, StudioBorder, CircleShape)
                    .clickable { showSettings = true },
                contentAlignment = Alignment.Center
            ) {
                Text("⚙", fontSize = 18.sp, color = Color.White)
            }
        }

        // Status pill
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF101930))
                .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Text(statusMessage, color = Color(0xFFCDE6FF), fontSize = 12.sp)
        }

        // STEP 1: Media Source (Link Download + Local Upload + Player)
        StudioCard(step = "01", title = "Media Source") {
            if (videoUri != null) {
                AndroidView(
                    factory = { ctx -> PlayerView(ctx).apply { player = exoPlayer; useController = true } },
                    modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(12.dp))
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            OutlinedTextField(
                value = linkInput,
                onValueChange = { linkInput = it },
                placeholder = { Text("Direct Video Link (.mp4) ထည့်ပါ...", color = SoftText, fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val url = linkInput.trim()
                        if (url.startsWith("http://") || url.startsWith("https://")) {
                            startVideoDownload(context, url)
                            statusMessage = "⬇ Download စတင်နေပါပြီ (Notification bar မှာ ကြည့်ပါ)"
                        } else {
                            Toast.makeText(context, "http/https link အမှန်ထည့်ပေးပါ", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Download Link", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = { videoPicker.launch("video/*") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Upload Video", color = Color.White, fontSize = 13.sp)
                }
            }
        }

        // STEP 2: Auto ChatGPT AI Script & Multi-Language
        StudioCard(step = "02", title = "AI Script & Language") {
            // Mode & Language Selectors
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ModeChip("Recap", mode == "recap", Modifier.weight(1f)) { mode = "recap" }
                ModeChip("Translate", mode == "translate", Modifier.weight(1f)) { mode = "translate" }
                Box(modifier = Modifier.weight(1.2f)) {
                    OutlinedButton(
                        onClick = { showLangMenu = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(selectedLang.label, fontSize = 12.sp, color = ElectricCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = showLangMenu, onDismissRequest = { showLangMenu = false }) {
                        SupportedLanguages.forEach { lang ->
                            DropdownMenuItem(
                                text = { Text(lang.label) },
                                onClick = { selectedLang = lang; showLangMenu = false }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { srtPicker.launch("*/*") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Import .srt", color = Color.White, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = {
                        val prompt = buildAiPrompt(rawSourceText.ifBlank { cues.joinToString("\n") { it.text } }, selectedLang.label, mode)
                        clipboard.setText(AnnotatedString(prompt))
                        Toast.makeText(context, "Prompt Copy ကူးပြီးပါပြီ!", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Copy Prompt", color = Color.White, fontSize = 13.sp)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = rawSourceText,
                onValueChange = { rawSourceText = it },
                placeholder = { Text("Subtitle (သို့) ဇာတ်လမ်းအကျဉ်း ရေးထည့်ပါ...", color = SoftText, fontSize = 13.sp) },
                modifier = Modifier.fillMaxWidth().height(110.dp),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Auto ChatGPT AI Button
            Button(
                onClick = {
                    if (openAiKey.isBlank()) {
                        showSettings = true
                        Toast.makeText(context, "အရင်ဆုံး OpenAI API Key ထည့်ပေးပါ", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (rawSourceText.isBlank()) {
                        Toast.makeText(context, ".srt သွင်းပါ (သို့) စာသားအရင်ထည့်ပါ", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    isGeneratingAi = true
                    statusMessage = "⏳ ChatGPT AI က ${selectedLang.label} Script ရေးနေပါသည်..."
                    scope.launch {
                        val result = callChatGptApi(
                            apiKey = openAiKey.trim(),
                            sourceText = rawSourceText,
                            targetLang = selectedLang.label,
                            mode = mode
                        )
                        isGeneratingAi = false
                        result.onSuccess { output ->
                            val parsed = parseSrt(output)
                            cues = if (parsed.isNotEmpty()) parsed else output.lines()
                                .map { it.trim() }.filter { it.isNotEmpty() }
                                .mapIndexed { idx, line -> ScriptCue(idx + 1, idx * 3000L, (idx + 1) * 3000L, "00:${String.format("%02d", (idx * 3) % 60)}", line) }
                            statusMessage = "✓ ChatGPT AI မှ Script ${cues.size} ကြောင်း ရေးပေးပြီးပါပြီ"
                        }.onFailure { err ->
                            statusMessage = "✕ AI Error: ${err.message}"
                        }
                    }
                },
                enabled = !isGeneratingAi,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RoyalViolet, contentColor = Color.White)
            ) {
                Text(
                    if (isGeneratingAi) "Generating Script..." else "✨ Auto Generate with ChatGPT AI",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }

        // STEP 3: Voice (TTS) & Export
        StudioCard(step = "03", title = "Voice (TTS) & Export (${cues.size} lines)") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Speed: ${String.format("%.1fx", ttsSpeed)}", color = SoftText, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.8f, 1.0f, 1.2f, 1.5f).forEach { sp ->
                        ModeChip("${sp}x", ttsSpeed == sp, Modifier.width(54.dp)) { ttsSpeed = sp }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (cues.isEmpty()) {
                            Toast.makeText(context, "Script မရှိသေးပါ", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        if (!ttsReady) {
                            Toast.makeText(context, "TTS engine ပြင်ဆင်နေဆဲပါ", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        tts.language = Locale.forLanguageTag(selectedLang.localeTag)
                        tts.setSpeechRate(ttsSpeed)
                        val outDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "JDRecapAudio")
                        outDir.mkdirs()
                        val updated = cues.map { cue ->
                            val outFile = File(outDir, "line_${cue.index}.wav")
                            tts.synthesizeToFile(cue.text, null, outFile, "jd_line_${cue.index}")
                            cue.copy(audioPath = outFile.absolutePath)
                        }
                        cues = updated
                        statusMessage = "✓ အသံဖိုင် (.wav) ${updated.size} ခု ထုတ်နေပါပြီ (App Audio Folder)"
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Generate All Voice", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = {
                        if (cues.isEmpty()) {
                            Toast.makeText(context, "Export လုပ်ရန် Script မရှိသေးပါ", Toast.LENGTH_SHORT).show()
                            return@OutlinedButton
                        }
                        val srtOut = exportSrtFile(context, cues)
                        statusMessage = if (srtOut != null) {
                            "✓ Export ပြီး: $srtOut"
                        } else {
                            "✕ .srt သိမ်းရာတွင် error တက်ပါသည်"
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Export .srt", color = MintSuccess, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            if (cues.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                cues.forEach { cue ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0E1526))
                            .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "#${cue.index} • ${cue.timeLabel}",
                                color = ElectricCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(cue.text, color = Color.White, fontSize = 13.sp, lineHeight = 19.sp)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (cue.audioPath != null) MintSuccess.copy(alpha = 0.2f) else StudioBorder)
                                .clickable {
                                    if (ttsReady) {
                                        tts.language = Locale.forLanguageTag(selectedLang.localeTag)
                                        tts.setSpeechRate(ttsSpeed)
                                        tts.speak(cue.text, TextToSpeech.QUEUE_FLUSH, null, "play_${cue.index}")
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("▶", color = if (cue.audioPath != null) MintSuccess else Color.White, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    // Settings Dialog for OpenAI API Key
    if (showSettings) {
        var tempKey by remember { mutableStateOf(openAiKey) }
        Dialog(onDismissRequest = { showSettings = false }) {
            Surface(shape = RoundedCornerShape(20.dp), color = StudioSurface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Settings — ChatGPT AI Key", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(
                        "OpenAI API key ကို ဖုန်းထဲမှာပဲ လုံခြုံစွာ သိမ်းပေးထားပါမည်။ Key မရှိရင် Copy Prompt နဲ့ အခမဲ့ သုံးနိုင်ပါသည်။",
                        fontSize = 12.sp,
                        color = SoftText
                    )
                    OutlinedTextField(
                        value = tempKey,
                        onValueChange = { tempKey = it },
                        placeholder = { Text("sk-...", color = SoftText) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showSettings = false }, modifier = Modifier.weight(1f)) {
                            Text("Cancel", color = Color.White)
                        }
                        Button(
                            onClick = {
                                openAiKey = tempKey.trim()
                                prefs.edit().putString("openai_key", openAiKey).apply()
                                showSettings = false
                                Toast.makeText(context, "API Key သိမ်းပြီးပါပြီ", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StudioCard(step: String, title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(StudioSurface)
            .border(1.dp, StudioBorder, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(ElectricCyan.copy(alpha = 0.16f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(step, color = ElectricCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(10.dp))
        content()
    }
}

@Composable
fun ModeChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) ElectricCyan.copy(alpha = 0.22f) else Color(0xFF0E1526))
            .border(1.dp, if (selected) ElectricCyan else StudioBorder, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) ElectricCyan else SoftText,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

private fun startVideoDownload(context: Context, url: String) {
    val fileName = "jd_video_${System.currentTimeMillis()}.mp4"
    val request = DownloadManager.Request(Uri.parse(url))
        .setTitle(fileName)
        .setDescription("Downloading video for JD Movie Recap Studio")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
    val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    dm.enqueue(request)
}

private fun buildAiPrompt(sourceText: String, targetLang: String, mode: String): String {
    val task = if (mode == "recap") {
        "Rewrite this as a compelling, natural Movie Recap narration script"
    } else {
        "Translate these subtitles accurately and naturally"
    }
    return """
        $task in $targetLang.
        Keep numbering and SRT timestamps intact if provided. Output only the final script lines.

        $sourceText
    """.trimIndent()
}

private suspend fun callChatGptApi(
    apiKey: String,
    sourceText: String,
    targetLang: String,
    mode: String
): Result<String> = withContext(Dispatchers.IO) {
    try {
        val url = URL("https://api.openai.com/v1/chat/completions")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
            doOutput = true
            connectTimeout = 20000
            readTimeout = 45000
        }

        val body = JSONObject().apply {
            put("model", "gpt-4o-mini")
            put("temperature", 0.7)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", "You are a professional movie recap writer and subtitle translator."))
                put(JSONObject().put("role", "user").put("content", buildAiPrompt(sourceText, targetLang, mode)))
            })
        }

        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val respText = stream.bufferedReader().use { it.readText() }

        if (code !in 200..299) {
            return@withContext Result.failure(Exception("HTTP $code: ${respText.take(140)}"))
        }

        val content = JSONObject(respText)
            .getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
            .trim()
        Result.success(content)
    } catch (e: Exception) {
        Result.failure(e)
    }
}

private fun exportSrtFile(context: Context, cues: List<ScriptCue>): String? {
    return try {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "JDRecapExports")
        dir.mkdirs()
        val file = File(dir, "recap_${System.currentTimeMillis()}.srt")
        val sb = StringBuilder()
        cues.forEach { cue ->
            sb.appendLine(cue.index)
            sb.appendLine(cue.timeLabel.replace("→", "-->"))
            sb.appendLine(cue.text)
            sb.appendLine()
        }
        file.writeText(sb.toString())
        file.name
    } catch (_: Exception) {
        null
    }
}

private fun parseSrt(raw: String): List<ScriptCue> {
    val normalized = raw.replace("\r\n", "\n").replace("\r", "\n").trim()
    if (normalized.isEmpty()) return emptyList()
    val blocks = normalized.split(Regex("\n\n+"))
    val result = mutableListOf<ScriptCue>()
    for (block in blocks) {
        val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val timeIdx = lines.indexOfFirst { it.contains("-->") }
        if (timeIdx == -1) continue
        val idx = lines.first().toIntOrNull() ?: (result.size + 1)
        val parts = lines[timeIdx].split("-->").map { it.trim() }
        if (parts.size != 2) continue
        val text = lines.drop(timeIdx + 1).joinToString("\n")
        if (text.isNotEmpty()) {
            result.add(ScriptCue(idx, parseTimeToMs(parts[0]), parseTimeToMs(parts[1]), "${parts[0]} → ${parts[1]}", text))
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
