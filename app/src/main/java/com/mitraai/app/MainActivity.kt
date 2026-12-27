package com.mitraai.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale

data class ChatMessage(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var onRecognized: ((String) -> Unit)? = null
    private val askAudioPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) startListening() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        }
        setContent { MitraScreen(
            onSpeak = { speak(it) },
            onListen = { callback ->
                onRecognized = callback
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED) startListening()
                else askAudioPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
        ) }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("hi", "IN")
        }
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mitra_reply")
    }

    private fun startListening() {
        val recognizer = speechRecognizer ?: return
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (!words.isNullOrBlank()) onRecognized?.invoke(words)
            }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) { onRecognized?.invoke("") }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Mitra AI ko bolkar bataiye")
        }
        recognizer.startListening(intent)
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

@Composable
fun MitraScreen(onSpeak: (String) -> Unit, onListen: ((String) -> Unit) -> Unit) {
    var input by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    val messages = remember {
        mutableStateListOf(
            ChatMessage("Namaste! Main Mitra AI hoon. Aap mujhse Hindi, English ya Odia mein baat kar sakte hain. 😊", false)
        )
    }
    val bg = Color(0xFF0B1020)
    val panel = Color(0xFF171F33)
    val accent = Color(0xFF8B9CFF)

    fun sendMessage(raw: String) {
        val clean = raw.trim()
        if (clean.isEmpty()) return
        messages.add(ChatMessage(clean, true))
        input = ""
        val reply = when {
            clean.contains("hello", true) || clean.contains("hi", true) ||
                clean.contains("namaste", true) || clean.contains("ନମସ୍କାର") ->
                "Hello! 😊 Bataiye, aaj main aapki kya help kar sakti hoon?"
            clean.contains("name", true) || clean.contains("naam", true) ->
                "Mera naam Mitra AI hai. Main aapki voice aur text assistant hoon."
            clean.contains("odia", true) || clean.contains("ଓଡ଼ିଆ") ->
                "Mu apananku sahajya karibaku ethare achhi! Apana kana janibaku chahanti?"
            else ->
                "Main aapki baat samajhne ki koshish kar rahi hoon. Filhaal main demo mode mein hoon; real AI jawab ke liye secure AI service connect karni hogi."
        }
        messages.add(ChatMessage(reply, false))
    }

    Column(
        modifier = Modifier.fillMaxSize().background(bg).padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = accent.copy(alpha = 0.18f), modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text("M", color = accent, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Mitra AI", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("Your voice + chat companion", color = Color(0xFFADB8D2), fontSize = 12.sp)
            }
            Spacer(Modifier.weight(1f))
            Text("● Online", color = Color(0xFF72D6A0), fontSize = 12.sp)
        }
        Spacer(Modifier.height(18.dp))
        Surface(color = panel, shape = RoundedCornerShape(22.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(messages) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            color = if (msg.fromUser) Color(0xFF394B83) else Color(0xFF252F48),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.widthIn(max = 290.dp)
                        ) {
                            Text(msg.text, color = Color.White, modifier = Modifier.padding(13.dp), fontSize = 15.sp)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Mitra se kuchh kahiye…", color = Color(0xFF9AA6C0)) },
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = accent,
                    unfocusedBorderColor = Color(0xFF39445D),
                    cursorColor = accent
                ),
                maxLines = 4
            )
            Spacer(Modifier.width(8.dp))
            IconButton(onClick = {
                listening = true
                onListen { heard ->
                    listening = false
                    if (heard.isNotBlank()) {
                        input = heard
                        sendMessage(heard)
                    }
                }
            }) {
                Icon(Icons.Default.Mic, contentDescription = "Voice input", tint = if (listening) Color(0xFF72D6A0) else accent)
            }
            IconButton(onClick = { sendMessage(input) }) {
                Icon(Icons.Default.Send, contentDescription = "Send", tint = accent)
            }
        }
        Text("Demo build • Voice recognition may use your phone's speech service", color = Color(0xFF7F8AA5), fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
    }
}
