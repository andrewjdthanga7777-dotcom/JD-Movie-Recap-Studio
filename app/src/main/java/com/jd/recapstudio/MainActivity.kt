package com.jd.recapstudio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
                    RecapHomeScreen()
                }
            }
        }
    }
}

@Composable
fun RecapHomeScreen() {
    var statusText by remember { mutableStateOf("Ready to start your first project.") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "JD Movie Recap Studio",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = "Android MVP v0.1.0",
            fontSize = 14.sp,
            color = Color(0xFFB0B0B0)
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("1. Pick Video", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Text("Gallery / Files မှ ဗီဒီယိုရွေးရန်", color = Color(0xFFB0B0B0))
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("2. Script & Subtitles", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Text(".srt သွင်းရန် (သို့) AI Prompt ကူးယူရန်", color = Color(0xFFB0B0B0))
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("3. Burmese Voice & Export", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Text("TTS အသံထုတ်ပြီး MP4 Export လုပ်ရန်", color = Color(0xFFB0B0B0))
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = { statusText = "Step 1 APK working on Mi 10i! Next: add Video Picker." },
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text("Test Starter App", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }

        Text(text = statusText, fontSize = 14.sp, color = Color(0xFFFFAB91))
    }
}
