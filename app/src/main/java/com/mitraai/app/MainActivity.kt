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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private const val AI_ENDPOINT = "PASTE_CLOUDFLARE_WORKER_URL_HERE"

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
        setContent {
            MitraScreen(
                onSpeak = { speak(it) },
                onAskAI = { history, callback ->
                    lifecycleScope.launch {
                        val answer = withContext(Dispatchers.IO) {
                            MitraApi.ask(AI_ENDPOINT, history)
                        }
                        callback(answer)
                    }
                },
                onListen = { callback ->
                    onRecognized = callback
                    if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                        == PackageManager.PERMISSION_GRANTED) startListening()
                    else askAudioPermission.launch(Manifest.permission.RECORD_AUDIO)
                }
            )
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) tts?.language = Locale("hi", "IN")
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mitra_reply")
    }

    private fun startListening() {
        val recognizer = speechRecognizer ?: return
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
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

private object MitraApi {
    fun ask(endpoint: String, history: List<ChatMessage>): String {
        if (!endpoint.startsWith("https://") || endpoint.contains("PASTE_")) {
            return "Real AI connect karne ke liye secure backend ka URL set karna baaki hai. Abhi app demo mode mein hai."
        }
        var connection: HttpURLConnection? = null
        return try {
            val messages = JSONArray()
            history.takeLast(12).forEach { message ->
                messages.put(JSONObject().apply {
                    put("role", if (message.fromUser) "user" else "model")
                    put("text", message.text)
                })
            }
            val payload = JSONObject().put("messages", messages).toString()
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 45000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream.bufferedReader().use { it.readText() }
            val json = JSONObject(responseText)
            if (connection.responseCode in 200..299) {
                json.optString("reply").ifBlank { "Mujhe jawab nahi mila. Dobara try kijiye." }
            } else {
                "AI service error: " + json.optString("error", "Please try again.")
            }
        } catch (error: Exception) {
            "AI se connect nahi ho paaya. Internet aur backend URL check kijiye."
        } finally {
            connection?.disconnect()
        }
    }
}

@Composable
fun MitraScreen(
    onSpeak: (String) -> Unit,
    onAskAI: (List<ChatMessage>, (String) -> Unit) -> Unit,
    onListen: ((String) -> Unit) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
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
        if (clean.isEmpty() || loading) return
        messages.add(ChatMessage(clean, true))
        input = ""
        loading = true
        onAskAI(messages.toList(), { reply ->
            messages.add(ChatMessage(reply, false))
            loading = false
            onSpeak(reply)
        })
    }

    Column(modifier = Modifier.fillMaxSize().background(bg).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = accent.copy(alpha = 0.18f), modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text("M", color = accent, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Mitra AI", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("Voice + AI chat", color = Color(0xFFADB8D2), fontSize = 12.sp)
            }
            Spacer(Modifier.weight(1f))
            Text(if (loading) "● Thinking" else "● Ready", color = if (loading) Color(0xFFFFCC80) else Color(0xFF72D6A0), fontSize = 12.sp)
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
                if (loading) item {
                    Text("Mitra soch rahi hai…", color = Color(0xFFADB8D2), fontSize = 12.sp)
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
                    if (heard.isNotBlank()) sendMessage(heard)
                }
            }, enabled = !loading) {
                Icon(Icons.Default.Mic, contentDescription = "Voice input", tint = if (listening) Color(0xFF72D6A0) else accent)
            }
            IconButton(onClick = { sendMessage(input) }, enabled = !loading) {
                Icon(Icons.Default.Send, contentDescription = "Send", tint = accent)
            }
        }
        Text("AI connection requires your private backend setup • Voice recognition uses phone speech service", color = Color(0xFF7F8AA5), fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
    }
}
