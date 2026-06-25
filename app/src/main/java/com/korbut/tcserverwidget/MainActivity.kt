package com.korbut.tcserverwidget

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// ─── DataStore ───────────────────────────────────────────────────────────────
val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

val SHOW_CLASSIC   = booleanPreferencesKey("show_classic")
val SHOW_CLASSIC2  = booleanPreferencesKey("show_classic2")
val SHOW_SANDBOX   = booleanPreferencesKey("show_sandbox")

// ─── Colors (те же что в виджете) ────────────────────────────────────────────
val AppBgDark    = Color(0xFF1C1A14)
val AppBgHeader  = Color(0xFF2C2416)
val AppBgRow     = Color(0xFF3A3420)
val AppYellow    = Color(0xFFE8D87A)
val AppRed       = Color(0xFFC0392B)
val AppGreen     = Color(0xFF4CAF50)
val AppGray      = Color(0xFF888888)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MainScreen()
        }
    }
}

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Состояние серверов
    var servers by remember { mutableStateOf<List<ServerEntry>>(emptyList()) }
    var clock by remember { mutableStateOf("--:--") }
    var isLoading by remember { mutableStateOf(true) }

    // Состояние настроек виджета из DataStore
    val showClassic by context.dataStore.data
        .map { it[SHOW_CLASSIC] ?: true }
        .collectAsState(initial = true)
    val showClassic2 by context.dataStore.data
        .map { it[SHOW_CLASSIC2] ?: true }
        .collectAsState(initial = true)
    val showSandbox by context.dataStore.data
        .map { it[SHOW_SANDBOX] ?: true }
        .collectAsState(initial = true)

    // Выбранный сервер для показа игроков
    var selectedServer by remember { mutableStateOf<ServerEntry?>(null) }

    // Загрузка данных
    LaunchedEffect(Unit) {
        isLoading = true
        val data = fetchData()
        servers = data.servers
        clock = data.clock
        isLoading = false
    }

    fun refresh() {
        scope.launch {
            isLoading = true
            val data = fetchData()
            servers = data.servers
            clock = data.clock
            isLoading = false
            // Обновляем виджет тоже
            TauCetiWidget().updateAll(context)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBgDark)
    ) {
        // ── HEADER ───────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppBgHeader)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("SPACE STATION 13",
                    color = AppRed, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("TAU CETI STATION",
                    color = AppYellow, fontSize = 12.sp)
            }
            Text(clock, color = AppYellow, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(12.dp))
            // Кнопка обновить
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(AppRed)
                    .clickable { refresh() },
                contentAlignment = Alignment.Center
            ) {
                Text("↻", color = Color.White, fontSize = 20.sp)
            }
        }

        Divider(color = AppRed, thickness = 2.dp)

        if (isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppYellow)
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {

                // ── СЕРВЕРЫ ──────────────────────────────
                item {
                    Text("СЕРВЕРЫ",
                        color = AppGray, fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }

                items(servers) { server ->
                    ServerCard(
                        server = server,
                        isExpanded = selectedServer?.name == server.name,
                        onClick = {
                            selectedServer = if (selectedServer?.name == server.name) null else server
                        }
                    )
                    Spacer(Modifier.height(2.dp))
                }

                // ── НАСТРОЙКИ ВИДЖЕТА ─────────────────────
                item {
                    Spacer(Modifier.height(16.dp))
                    Text("НАСТРОЙКИ ВИДЖЕТА",
                        color = AppGray, fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }

                item {
                    WidgetSettingsCard(
                        context = context,
                        showClassic = showClassic,
                        showClassic2 = showClassic2,
                        showSandbox = showSandbox,
                        onUpdate = { refresh() }
                    )
                }

                item { Spacer(Modifier.height(32.dp)) }
            }
        }
    }
}

@Composable
fun ServerCard(server: ServerEntry, isExpanded: Boolean, onClick: () -> Unit) {
    val isError = server.state.equals("Error", ignoreCase = true)
    val stateColor = when {
        isError -> AppRed
        server.state.equals("Secret", ignoreCase = true) -> Color(0xFFFFB74D)
        server.state.equals("extended", ignoreCase = true) -> Color(0xFFFFB74D)
        else -> AppYellow
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(AppBgRow)
            .clickable { onClick() }
    ) {
        // Основная строка сервера
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Цветной индикатор
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(stateColor)
            )
            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(server.name.uppercase(),
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("Crew: ${server.crew}  •  Duration: ${server.duration}",
                    color = AppGray, fontSize = 11.sp)
            }

            Text(server.state.uppercase(),
                color = stateColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)

            Spacer(Modifier.width(8.dp))
            Text(if (isExpanded) "▲" else "▼", color = AppGray, fontSize = 10.sp)
        }

        // Выпадающий список игроков
        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF252218))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Divider(color = AppYellow.copy(alpha = 0.3f), thickness = 1.dp)
                Spacer(Modifier.height(6.dp))

                if (server.players.isEmpty()) {
                    Text("Нет игроков онлайн",
                        color = AppGray, fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 4.dp))
                } else {
                    Text("ИГРОКИ ОНЛАЙН (${server.players.size})",
                        color = AppGray, fontSize = 10.sp,
                        modifier = Modifier.padding(bottom = 6.dp))

                    // Показываем игроков в две колонки
                    server.players.chunked(2).forEach { pair ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            pair.forEach { player ->
                                Text(
                                    "• $player",
                                    color = AppYellow.copy(alpha = 0.85f),
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(vertical = 2.dp)
                                )
                            }
                            // Если нечётное количество — заполняем пустышкой
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
fun WidgetSettingsCard(
    context: Context,
    showClassic: Boolean,
    showClassic2: Boolean,
    showSandbox: Boolean,
    onUpdate: () -> Unit
) {
    val scope = rememberCoroutineScope()

    fun toggle(key: androidx.datastore.preferences.core.Preferences.Key<Boolean>, current: Boolean) {
        scope.launch {
            context.dataStore.edit { it[key] = !current }
            TauCetiWidget().updateAll(context)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(AppBgRow)
            .padding(14.dp)
    ) {
        Text("Какие серверы показывать в виджете",
            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))

        SettingsToggleRow("Tau Ceti Classic", showClassic) {
            toggle(SHOW_CLASSIC, showClassic)
        }
        SettingsToggleRow("Tau Ceti Classic II", showClassic2) {
            toggle(SHOW_CLASSIC2, showClassic2)
        }
        SettingsToggleRow("Tau Ceti Sandbox", showSandbox) {
            toggle(SHOW_SANDBOX, showSandbox)
        }
    }
}

@Composable
fun SettingsToggleRow(name: String, enabled: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, color = AppYellow, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = enabled,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AppRed,
                uncheckedThumbColor = AppGray,
                uncheckedTrackColor = Color(0xFF333333)
            )
        )
    }
}
