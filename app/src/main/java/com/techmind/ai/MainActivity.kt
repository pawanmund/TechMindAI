package com.techmind.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    var draft by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf(listOf(ChatLine("Namaste! Main TechMind AI hoon. Live AI jawab ke liye secure backend connect karna abhi baaki hai.", false))) }
    MaterialTheme(colorScheme = darkColorScheme(primary = Blue, background = Ink, surface = Panel)) {
        Column(Modifier.fillMaxSize().background(Ink).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).background(Brush.linearGradient(listOf(Blue, Color(0xFF9B4DFF))), RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("TechMind AI", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("YOUR AI. YOUR WORLD.", fontSize = 10.sp, color = Color(0xFF9BA8C7), letterSpacing = 2.sp)
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("Aapki AI chat", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text("Hindi aur English mein baat karein", color = Color(0xFF9BA8C7), fontSize = 13.sp)
            Spacer(Modifier.height(14.dp))
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(lines) { line ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (line.fromUser) Arrangement.End else Arrangement.Start) {
                        Surface(color = if (line.fromUser) Color(0xFF233B70) else Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.widthIn(max = 300.dp)) {
                            Text(line.text, Modifier.padding(14.dp), color = Color.White, fontSize = 14.sp)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(24.dp)).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(value = draft, onValueChange = { draft = it }, modifier = Modifier.weight(1f), placeholder = { Text("Kuch bhi poochhiye...") }, colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
                IconButton(onClick = {
                    val value = draft.trim()
                    if (value.isNotEmpty()) {
                        lines = lines + ChatLine(value, true) + ChatLine("Abhi AI server connect nahi hai. Backend setup ke baad main aapko live AI jawab de paunga.", false)
                        draft = ""
                    }
                }) { Icon(Icons.Default.Send, contentDescription = "Send", tint = Blue) }
            }
            Spacer(Modifier.height(8.dp))
            Text("Starter build • Live AI connection pending", color = Color(0xFF74809B), fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}
