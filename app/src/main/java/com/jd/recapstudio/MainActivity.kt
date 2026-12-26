package com.jd.recapstudio

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

data class SrtCue(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val timeLabel: String,
    val text: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFFF7043),
                    background = Color(0xFF121212),
                    surface = Color(0xFF1E1E1E)
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    RecapStudioScreen()
                }
            }
        }
    }
}

@Composable
fun RecapStudioScreen() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var srtCues by remember { mutableStateOf<List<SrtCue>>(emptyList()) }
    var statusText by remember { mutableStateOf("Step 1: ဗီဒီယိုတစ်ပုဒ် ရွေးချယ်ပါ") }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build()
    }

    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }

    LaunchedEffect(videoUri) {
        videoUri?.let { uri ->
            exoPlayer.setMediaItem(MediaItem.fromUri(uri))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = false
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            videoUri = uri
            statusText = "Video ရွေးပြီးပါပြီ! အခု .srt ဖိုင်သွင်းနိုင်ပါတယ်။"
        }
    }

    val srtPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val content = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    .orEmpty()
                val parsed = parseSrt(content)
                srtCues = parsed
                statusText = "Subtitle ${parsed.size} ကြောင်း သွင်းပြီးပါပြီ။"
            } catch (e: Exception) {
                statusText = ".srt ဖိုင်ဖတ်ရာတွင် error တက်ပါသည်: ${e.message}"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "JD Movie Recap Studio",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = statusText,
            fontSize = 13.sp,
            color = Color(0xFFFFAB91)
        )

        // Video Preview Player
        if (videoUri != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = true
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            )
        } else {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    Text(
                        text = "ဗီဒီယို မရွေးရသေးပါ",
                        color = Color(0xFFB0B0B0)
                    )
                }
            }
        }

        // Action Buttons Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { videoPicker.launch("video/*") },
                modifier = Modifier.weight(1f)
            ) {
                Text("Pick Video")
            }
            Button(
                onClick = { srtPicker.launch("*/*") },
                modifier = Modifier.weight(1f)
            ) {
                Text("Import .srt")
            }
        }

        // Copy AI Prompt Button
        OutlinedButton(
            onClick = {
                if (srtCues.isEmpty()) {
                    Toast.makeText(context, ".srt ဖိုင်အရင်သွင်းပေးပါ", Toast.LENGTH_SHORT).show()
                } else {
                    val prompt = buildRecapPrompt(srtCues)
                    clipboard.setText(AnnotatedString(prompt))
                    Toast.makeText(
                        context,
                        "AI Prompt copy ကူးပြီးပါပြီ! ChatGPT / Gemini ထဲ paste လုပ်ပါ။",
                        Toast.LENGTH_LONG
                    ).show()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Copy AI Recap Prompt (ChatGPT / Gemini)")
        }

        Divider(color = Color(0xFF333333))

        // Subtitle Cues List
        if (srtCues.isNotEmpty()) {
            Text(
                text = "Subtitles (${srtCues.size} lines) — နှိပ်ပြီး ဗီဒီယိုကျော်ကြည့်နိုင်သည်",
                fontSize = 13.sp,
                color = Color(0xFFB0B0B0)
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(srtCues) { cue ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                exoPlayer.seekTo(cue.startMs)
                                exoPlayer.play()
                            }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "#${cue.index}  •  ${cue.timeLabel}",
                                fontSize = 12.sp,
                                color = Color(0xFFFFAB91),
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = cue.text,
                                fontSize = 14.sp,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun parseSrt(raw: String): List<SrtCue> {
    val normalized = raw.replace("\r\n", "\n").replace("\r", "\n").trim()
    if (normalized.isEmpty()) return emptyList()

    val blocks = normalized.split(Regex("\n\n+"))
    val result = mutableListOf<SrtCue>()

    for (block in blocks) {
        val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size < 2) continue

        val timeLineIdx = lines.indexOfFirst { it.contains("-->") }
        if (timeLineIdx == -1) continue

        val idx = lines.first().toIntOrNull() ?: (result.size + 1)
        val parts = lines[timeLineIdx].split("-->").map { it.trim() }
        if (parts.size != 2) continue

        val startMs = parseTimeToMs(parts[0])
        val endMs = parseTimeToMs(parts[1])
        val text = lines.drop(timeLineIdx + 1).joinToString("\n")

        if (text.isNotEmpty()) {
            result.add(
                SrtCue(
                    index = idx,
                    startMs = startMs,
                    endMs = endMs,
                    timeLabel = "${parts[0]} → ${parts[1]}",
                    text = text
                )
            )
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
    sb.appendLine("အောက်ပါ subtitle များကို ကြည့်ပြီး သဘာဝကျသော မြန်မာ Movie Recap / Narration script အဖြစ် ပြန်ရေးပေးပါ။")
    sb.appendLine("စာကြောင်းတစ်ကြောင်းချင်းစီကို နံပါတ်နှင့် timestamp အတိုင်း မပြောင်းလဲဘဲ ပြန်ပေးပါ။")
    sb.appendLine()
    for (cue in cues) {
        sb.appendLine("${cue.index}")
        sb.appendLine(cue.timeLabel.replace("→", "-->"))
        sb.appendLine(cue.text)
        sb.appendLine()
    }
    return sb.toString()
}
