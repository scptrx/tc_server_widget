package com.korbut.tcserverwidget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.*
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

class TauCetiWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = fetchData(context)
        provideContent { WidgetContent(data) }
    }
}

data class ByondServer(val name: String, val shortname: String)

val SERVERS = listOf(
    ByondServer("Tau Ceti Classic",    "tauceti"),
    ByondServer("Tau Ceti Classic II", "tauceti2"),
    ByondServer("Tau Ceti Sandbox",    "sandbox"),
)

fun fetchServer(server: ByondServer): ServerEntry {
    return try {
        val url = "https://taucetistation.org/server/${server.shortname}/json"
        val text = URL(url).openConnection().apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "Mozilla/5.0")
        }.getInputStream().bufferedReader().readText()

        val json = JSONObject(text)

        if (json.optInt("error", 0) == 1) {
            return ServerEntry(server.name, "--", "--:--", "Error")
        }

        // Парсим список игроков: player0, player1, player2...
        val players = mutableListOf<String>()
        var i = 0
        while (json.has("player$i")) {
            players.add(json.getString("player$i"))
            i++
        }

        ServerEntry(
            name     = server.name,
            crew     = json.optInt("players", 0).toString(),
            duration = json.optString("roundduration", "--:--"),
            state    = json.optString("mode", "?"),
            players  = players
        )
    } catch (e: Exception) {
        ServerEntry(server.name, "--", "--:--", "Error")
    }
}

// Обновлённый fetchData — учитывает настройки виджета
suspend fun fetchData(context: Context? = null): ServerData = withContext(Dispatchers.IO) {
    try {
        // Читаем настройки если есть контекст
        val enabledServers = if (context != null) {
            val prefs = context.dataStore.data.first()
            SERVERS.filter { server ->
                when (server.shortname) {
                    "tauceti"  -> prefs[SHOW_CLASSIC]  ?: true
                    "tauceti2" -> prefs[SHOW_CLASSIC2] ?: true
                    "sandbox"  -> prefs[SHOW_SANDBOX]  ?: true
                    else -> true
                }
            }
        } else SERVERS

        val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val servers = enabledServers.map { async { fetchServer(it) } }.map { it.await() }
        ServerData(clock = clock, servers = servers)
    } catch (e: Exception) {
        errorData()
    }
}

fun errorData() = ServerData(
    clock = "--:--",
    servers = SERVERS.map { ServerEntry(it.name, "--", "--:--", "Error") }
)

// ─── Colors ───────────────────────────────────────────────────────────────────
val BG_DARK   = Color(0xFF1C1A14)
val BG_HEADER = Color(0xFF2C2416)
val BG_ROW    = Color(0xFFE8D87A)
val BG_ERROR  = Color(0xFFC0392B)
val TXT_DARK  = Color(0xFF1C1A14)
val TXT_YELLOW = Color(0xFFE8D87A)

// ─── UI ───────────────────────────────────────────────────────────────────────
@Composable
fun WidgetContent(data: ServerData) {
    Column(
        modifier = GlanceModifier
//            .fillMaxSize()
            .fillMaxWidth()
//            .background(ColorProvider(BG_DARK))
            .background(ImageProvider(R.drawable.widget_background))
            .clickable(onClick = actionStartActivity<MainActivity>())
    ) {
        // Header
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(ColorProvider(BG_HEADER))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SPACE STATION 13",
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    color = ColorProvider(BG_ERROR))
            )
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = data.clock,
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    color = ColorProvider(TXT_YELLOW))
            )
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = "TAU CETI STATION",
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    color = ColorProvider(TXT_YELLOW))
            )
        }

        // Красная полоса под хедером
        Box(modifier = GlanceModifier.fillMaxWidth().height(2.dp)
            .background(ColorProvider(BG_ERROR))) {}

        // Серверы
        data.servers.forEach { server ->
            ServerRow(server)
            Box(modifier = GlanceModifier.fillMaxWidth().height(1.dp)
                .background(ColorProvider(BG_DARK))) {}
        }

//        Spacer(GlanceModifier.defaultWeight())

        // Кнопка обновить
        // Кнопка обновить
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(36.dp)
                .background(ColorProvider(BG_ERROR))
                .clickable(onClick = actionRunCallback<RefreshActionCallback>()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_refresh),
                contentDescription = "Refresh",
                modifier = GlanceModifier.size(16.dp)
            )
            Spacer(GlanceModifier.width(6.dp))
            Text(
                text = "REFRESH",
                style = TextStyle(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = ColorProvider(Color.White)
                )
            )
        }
    }
}

@Composable
fun ServerRow(server: ServerEntry) {
    val isError = server.state.equals("Error", ignoreCase = true)
    val rowBg = if (isError) BG_ERROR else BG_ROW

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(ColorProvider(rowBg))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = server.name.uppercase(),
                style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    color = ColorProvider(TXT_DARK))
            )
            Text(
                text = "CREW: ${server.crew}",
                style = TextStyle(fontSize = 11.sp, color = ColorProvider(TXT_DARK))
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "DURATION: ${server.duration}",
                style = TextStyle(fontSize = 11.sp, color = ColorProvider(TXT_DARK))
            )
            Text(
                text = server.state.uppercase(),
                style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    color = ColorProvider(TXT_DARK))
            )
        }
    }
}

// ─── Data ─────────────────────────────────────────────────────────────────────

data class ServerData(
    val clock: String = "--:--",
    val servers: List<ServerEntry> = emptyList(),
)

data class ServerEntry(
    val name: String,
    val crew: String,
    val duration: String,
    val state: String,
    val players: List<String> = emptyList()
)

// ─── Refresh ──────────────────────────────────────────────────────────────────

class RefreshActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context, glanceId: GlanceId, parameters: ActionParameters
    ) {
        TauCetiWidget().updateAll(context)
    }
}