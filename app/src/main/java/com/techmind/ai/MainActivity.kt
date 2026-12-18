package com.techmind.ai

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.util.Base64
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image as ComposeImage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

private val Ink = Color(0xFF090B12)
private val Panel = Color(0xFF151A2A)
private val Blue = Color(0xFF397BFF)
private data class ChatLine(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TechMindApp() }
    }
}

@Composable
private fun TechMindApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("techmind", 0) }
    var endpoint by remember { mutableStateOf(prefs.getString("endpoint", "") ?: "") }
    var showDashboard by remember { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(endpoint.isBlank()) }
    var endpointDraft by remember { mutableStateOf(endpoint) }
    var serverStatus by remember { mutableStateOf("Connection not tested") }
    var checkingServer by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var webSearch by remember { mutableStateOf(false) }
    var selectedModel by remember { mutableStateOf("") }
    val availableModels = remember { mutableStateListOf<String>() }
    var showModelDialog by remember { mutableStateOf(false) }
    var previousResponseId by remember { mutableStateOf<String?>(null) }
    val lines = remember {
        mutableStateListOf<ChatLine>().apply {
            val saved = try { org.json.JSONArray(prefs.getString("chat_history", "[]")) } catch (_: Exception) { org.json.JSONArray() }
            for (i in 0 until saved.length()) {
                val item = saved.optJSONObject(i) ?: continue
                add(ChatLine(item.optString("text"), item.optBoolean("user")))
            }
        }
    }
    var pendingImage by remember { mutableStateOf<String?>(null) }
    var showImageDialog by remember { mutableStateOf(false) }
    var imagePrompt by remember { mutableStateOf("") }
    var imageBusy by remember { mutableStateOf(false) }
    var generatedImage by remember { mutableStateOf<Bitmap?>(null) }
    val client = remember { OkHttpClient() }
    val tts = remember { TextToSpeech(context) {} }
    fun saveHistory() {
        val array = org.json.JSONArray()
        lines.takeLast(150).forEach { array.put(org.json.JSONObject().put("text", it.text).put("user", it.fromUser)) }
        prefs.edit().putString("chat_history", array.toString()).apply()
    }

    fun loadModels() {
        if (endpoint.isBlank()) return
        val modelsRequest = Request.Builder().url(endpoint.trimEnd('/') + "/api/models").get().build()
        client.newCall(modelsRequest).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) {
                val json = try { JSONObject(response.body?.string().orEmpty()) } catch (_: Exception) { JSONObject() }
                val array = json.optJSONArray("models") ?: org.json.JSONArray()
                val found = mutableListOf<String>()
                for (i in 0 until array.length()) {
                    val id = array.optJSONObject(i)?.optString("id").orEmpty()
                    if (id.isNotBlank()) found.add(id)
                }
                (context as? ComponentActivity)?.runOnUiThread {
                    availableModels.clear()
                    availableModels.addAll(found)
                    if (selectedModel.isBlank()) selectedModel = json.optString("defaultModel", found.firstOrNull().orEmpty())
                }
            }
        })
    }

    fun testConnection(baseUrl: String = endpoint) {
        val base = baseUrl.trim().trimEnd('/')
        if (!base.startsWith("https://")) {
            serverStatus = "HTTPS backend URL required"
            return
        }
        checkingServer = true
        serverStatus = "Checking server…"
        val request = Request.Builder().url("$base/health").get().build()
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                (context as? ComponentActivity)?.runOnUiThread {
                    serverStatus = "Could not reach server"
                    checkingServer = false
                }
            }
            override fun onResponse(call: Call, response: Response) {
                val json = try { JSONObject(response.body?.string().orEmpty()) } catch (_: Exception) { JSONObject() }
                (context as? ComponentActivity)?.runOnUiThread {
                    serverStatus = if (response.isSuccessful && json.optBoolean("ok")) {
                        if (json.optBoolean("configured")) "Server connected • AI ready"
                        else "Server connected • API key needed to activate AI"
                    } else "Server responded with an error"
                    checkingServer = false
                }
            }
        })
    }

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) draft = spoken
    }

    val imageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null && bytes.size <= 7_000_000) {
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                pendingImage = "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            } else lines.add(ChatLine("Photo 7 MB se chhoti honi chahiye.", false))
        } catch (_: Exception) { lines.add(ChatLine("Photo read nahi ho paayi.", false)) }
    }

    fun sendMessage() {
        val message = draft.trim().ifBlank { if (pendingImage != null) "Is photo ko samjhaiye." else "" }
        if (message.isEmpty() || busy) return
        if (endpoint.isBlank()) { showSettings = true; endpointDraft = endpoint; return }
        lines.add(ChatLine(if (pendingImage != null) "$message (Photo attached)" else message, true))
        saveHistory()
        draft = ""
        busy = true
        val payload = JSONObject().put("message", message).put("webSearch", webSearch).put("model", selectedModel)
        pendingImage?.let { payload.put("imageDataUrl", it) }
        pendingImage = null
        previousResponseId?.let { payload.put("previousResponseId", it) }
        val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val url = endpoint.trim().trimEnd('/') + "/api/chat"
        val request = Request.Builder().url(url).post(body).build()
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                (context as? ComponentActivity)?.runOnUiThread {
                    lines.add(ChatLine("Connection nahi ho paya. Backend URL aur internet check karein.", false))
                    saveHistory()
                    busy = false
                }
            }
            override fun onResponse(call: Call, response: Response) {
                val raw = response.body?.string().orEmpty()
                val json = try { JSONObject(raw) } catch (_: Exception) { JSONObject() }
                val answer = if (response.isSuccessful) json.optString("answer", "Koi jawab nahi mila.") else json.optString("error", "Server error: ${response.code}")
                val responseId = json.optString("responseId", "")
                (context as? ComponentActivity)?.runOnUiThread {
                    if (responseId.isNotBlank()) previousResponseId = responseId
                    lines.add(ChatLine(answer, false))
                    saveHistory()
                    busy = false
                }
            }
        })
    }

    fun generateImage() {
        val prompt = imagePrompt.trim()
        if (prompt.isEmpty() || imageBusy) return
        if (endpoint.isBlank()) { showSettings = true; endpointDraft = endpoint; return }
        imageBusy = true
        showImageDialog = false
        val body = JSONObject().put("prompt", prompt).toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder().url(endpoint.trim().trimEnd('/') + "/api/images").post(body).build()
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                (context as? ComponentActivity)?.runOnUiThread {
                    lines.add(ChatLine("Image server se connection nahi ho paya.", false))
                    imageBusy = false
                    saveHistory()
                }
            }
            override fun onResponse(call: Call, response: Response) {
                val raw = response.body?.string().orEmpty()
                val json = try { JSONObject(raw) } catch (_: Exception) { JSONObject() }
                val dataUrl = json.optString("imageDataUrl", "")
                val bitmap = try {
                    if (response.isSuccessful && dataUrl.contains(",")) {
                        val bytes = Base64.decode(dataUrl.substringAfter(","), Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    } else null
                } catch (_: Exception) { null }
                (context as? ComponentActivity)?.runOnUiThread {
                    if (bitmap != null) {
                        generatedImage = bitmap
                        lines.add(ChatLine("Aapki AI image taiyar hai: $prompt", false))
                    } else {
                        lines.add(ChatLine(json.optString("error", "Image generate nahi hui. Server/model access check karein."), false))
                    }
                    imageBusy = false
                    saveHistory()
                }
            }
        })
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Blue, background = Ink, surface = Panel)) {
        if (showDashboard) {
            DashboardScreen(
                onChat = { showDashboard = false },
                onImage = { imagePrompt = ""; showImageDialog = true },
                onSettings = { endpointDraft = endpoint; showSettings = true }
            )
        } else {
        Column(Modifier.fillMaxSize().background(Ink).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).background(Brush.linearGradient(listOf(Blue, Color(0xFFB044FF))), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("TechMind AI", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("YOUR AI. YOUR WORLD.", fontSize = 10.sp, color = Color(0xFF9BA8C7), letterSpacing = 2.sp)
                }
                IconButton(onClick = { lines.clear(); previousResponseId = null; saveHistory() }) {
                    Icon(Icons.Default.Delete, contentDescription = "Clear chat", tint = Color(0xFFB9C5E2))
                }
                IconButton(onClick = { imagePrompt = ""; showImageDialog = true }) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = "Generate image", tint = Color(0xFFCE8CFF))
                }
                IconButton(onClick = { endpointDraft = endpoint; showSettings = true }) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Color.White)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Aapki AI chat", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text("Hindi aur English mein poochhiye", color = Color(0xFF9BA8C7), fontSize = 12.sp)
                }
                TextButton(onClick = { loadModels(); showModelDialog = true }) { Text(if (selectedModel.isBlank()) "AI Model" else selectedModel, color = Color(0xFFCE8CFF), fontSize = 11.sp) }
                Text("Web", color = Color(0xFFB9C5E2), fontSize = 12.sp)
                Switch(checked = webSearch, onCheckedChange = { webSearch = it })
            }
            Spacer(Modifier.height(10.dp))
            if (generatedImage != null) {
                ComposeImage(bitmap = generatedImage!!.asImageBitmap(), contentDescription = "AI generated image", modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp))
                Spacer(Modifier.height(8.dp))
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (lines.isEmpty()) item {
                    Surface(color = Panel, shape = RoundedCornerShape(18.dp)) {
                        Text("Namaste! Main TechMind AI hoon. Shuru karne ke liye apna sawal likhiye.", Modifier.padding(16.dp), color = Color.White)
                    }
                }
                items(lines) { line ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (line.fromUser) Arrangement.End else Arrangement.Start) {
                        Surface(color = if (line.fromUser) Color(0xFF233B70) else Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.widthIn(max = 310.dp)) {
                            Text(line.text, Modifier.padding(13.dp), color = Color.White, fontSize = 14.sp)
                        }
                        if (!line.fromUser) IconButton(onClick = {
                            tts.language = Locale.forLanguageTag("hi-IN")
                            tts.speak(line.text, TextToSpeech.QUEUE_FLUSH, null, "techmind-answer")
                        }) { Icon(Icons.Default.VolumeUp, contentDescription = "Listen", tint = Color(0xFF9BA8C7)) }
                    }
                }
                if (busy) item { Text("TechMind AI jawab de raha hai…", color = Color(0xFF9BA8C7), fontSize = 12.sp) }
            }
            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(24.dp)).padding(horizontal = 5.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { imageLauncher.launch("image/*") }) {
                    Icon(Icons.Default.Image, contentDescription = "Attach photo", tint = Color(0xFFB9C5E2))
                }
                IconButton(onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Boliye")
                    }
                    try { voiceLauncher.launch(intent) } catch (_: Exception) { lines.add(ChatLine("Is phone par voice typing service available nahi hai.", false)) }
                }) { Icon(Icons.Default.Mic, contentDescription = "Voice input", tint = Color(0xFFB9C5E2)) }
                TextField(value = draft, onValueChange = { draft = it }, modifier = Modifier.weight(1f), placeholder = { Text("Kuch bhi poochhiye…") }, colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
                IconButton(onClick = { sendMessage() }, enabled = !busy) { Icon(Icons.Default.Send, contentDescription = "Send", tint = Blue) }
            }
            Spacer(Modifier.height(6.dp))
            Text(if (endpoint.isBlank()) "Backend setup pending" else serverStatus, color = Color(0xFF74809B), fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }

        }

    if (showModelDialog) {
        AlertDialog(
            onDismissRequest = { showModelDialog = false },
            title = { Text("AI Model") },
            text = {
                Column {
                    if (availableModels.isEmpty()) {
                        Text("Pehle backend connect karein. Server par OPENAI_MODELS configure karne par models yahan dikhenge.")
                    } else {
                        availableModels.forEach { modelId ->
                            TextButton(onClick = { selectedModel = modelId; showModelDialog = false }) {
                                Text(if (selectedModel == modelId) "✓ $modelId" else modelId)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showModelDialog = false }) { Text("Close") } }
        )
    }

    if (showImageDialog) {
        AlertDialog(
            onDismissRequest = { showImageDialog = false },
            title = { Text("AI Image Generator") },
            text = {
                OutlinedTextField(
                    value = imagePrompt,
                    onValueChange = { imagePrompt = it },
                    label = { Text("Image ka description likhiye") },
                    placeholder = { Text("A beautiful mountain landscape at sunrise…") },
                    minLines = 3
                )
            },
            confirmButton = {
                TextButton(onClick = { generateImage() }, enabled = !imageBusy && imagePrompt.isNotBlank()) { Text("Generate") }
            },
            dismissButton = { TextButton(onClick = { showImageDialog = false }) { Text("Cancel") } }
        )
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { if (endpoint.isNotBlank()) showSettings = false },
            title = { Text("AI server connection") },
            text = {
                Column {
                    Text("Apne deployed backend ka HTTPS URL yahan daalein. OpenAI API key yahan kabhi na daalein.", fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(value = endpointDraft, onValueChange = { endpointDraft = it }, label = { Text("Backend URL") }, placeholder = { Text("https://your-service.example.com") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    Text(serverStatus, color = Color(0xFF9BA8C7), fontSize = 12.sp)
                    TextButton(onClick = { testConnection(endpointDraft) }, enabled = !checkingServer && endpointDraft.isNotBlank()) {
                        Text(if (checkingServer) "Checking…" else "Test connection")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    endpoint = endpointDraft.trim().trimEnd('/')
                    prefs.edit().putString("endpoint", endpoint).apply()
                    showSettings = false
                    testConnection(endpoint)
                    loadModels()
                }) { Text("Save") }
            },
            dismissButton = {
                if (endpoint.isNotBlank()) TextButton(onClick = { showSettings = false }) { Text("Cancel") }
            }
        )
    }
}


@Composable
private fun DashboardScreen(onChat: () -> Unit, onImage: () -> Unit, onSettings: () -> Unit) {
    val colors = listOf(
        Color(0xFF075BDB), Color(0xFF8A12D8), Color(0xFF159B36),
        Color(0xFFE58A00), Color(0xFF008DAA), Color(0xFFD41475),
        Color(0xFF159B36), Color(0xFF5636C9), Color(0xFFE34222),
        Color(0xFF49318A), Color(0xFF087F9D), Color(0xFF075BDB)
    )
    val labels = listOf(
        "AI Chat", "AI Image\nGeneration", "Photo\nEnhancement",
        "Video\nEnhancement", "Video Tools", "Voice Tools",
        "Auto Captions", "AI Filters", "Video Collage",
        "My Creations", "History", "More Tools"
    )
    val subtitles = listOf(
        "Ask Anything", "Create Images", "HD to 8K",
        "Clean & Improve", "Edit • Convert • Compress", "Text to Speech",
        "Add Subtitles", "Beautify Photos", "Combine Videos",
        "Your Files Here", "View Past Work", "Explore More"
    )
    val symbols = listOf("✦", "▧", "✧", "▶", "◉", "♬", "CC", "✧", "▦", "↓", "◷", "★")
    Column(Modifier.fillMaxSize().background(Color(0xFF05060B)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.size(48.dp).background(Brush.linearGradient(listOf(Color(0xFF00D9FF), Color(0xFFB52CFF))), RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                Text("T▶", color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text("TechMind AI", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text("Create • Edit • Enhance • Explore", color = Color(0xFFADB9D4), fontSize = 10.sp)
            }
            TextButton(onClick = onSettings) { Text("⚙", color = Color.White, fontSize = 22.sp) }
        }
        Spacer(Modifier.height(12.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF101B3A),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF5D39FF))
        ) {
            Column(Modifier.background(Brush.horizontalGradient(listOf(Color(0xFF102B68), Color(0xFF270D48)))).padding(17.dp)) {
                Text("YOUR COMPLETE", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("AI CREATIVE STUDIO", color = Color(0xFFFFD62E), fontSize = 23.sp, fontWeight = FontWeight.Black)
                Text("Create More • Do More", color = Color(0xFFDBDFFF), fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Text("⚡ Powered by next-generation AI", color = Color(0xFFE4D4FF), fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            for (row in 0 until 4) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    for (col in 0 until 3) {
                        val i = row * 3 + col
                        Surface(
                            onClick = { if (i == 0) onChat() else if (i == 1) onImage() },
                            modifier = Modifier.weight(1f).height(105.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = colors[i],
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                        ) {
                            Column(Modifier.fillMaxSize().padding(9.dp), verticalArrangement = Arrangement.Center) {
                                Text(symbols[i], color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                                Text(labels[i], color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, lineHeight = 14.sp)
                                Text(subtitles[i], color = Color.White.copy(alpha = 0.9f), fontSize = 9.sp, lineHeight = 11.sp)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF29104C),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFB52CFF))
        ) {
            Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("♛  ", color = Color(0xFFFFD32A), fontSize = 25.sp)
                Column(Modifier.weight(1f)) {
                    Text("Upgrade to Pro", color = Color(0xFFFFD32A), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("Unlock premium tools", color = Color.White, fontSize = 10.sp)
                }
                Text("COMING SOON", color = Color(0xFFDCC8FF), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            Text("⌂  Home", color = Color(0xFFE34BFF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text("▦  Tools", color = Color(0xFFCAD2E8), fontSize = 12.sp)
            Text("✦  AI", color = Color(0xFFCAD2E8), fontSize = 12.sp)
            Text("▣  My Files", color = Color(0xFFCAD2E8), fontSize = 12.sp)
        }
    }
}
