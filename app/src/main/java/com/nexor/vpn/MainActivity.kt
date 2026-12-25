package com.nexor.vpn

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFF9B8CFF),
                secondary = Color(0xFF54D6B0),
                background = Color(0xFF0B0D13),
                surface = Color(0xFF151925)
            )) {
                NexorVpnApp()
            }
        }
    }
}

private enum class AppScreen { HOME, SOURCES, SECURITY }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NexorVpnApp() {
    val context = LocalContext.current
    val preferences = remember {
        context.getSharedPreferences("nexor_settings", android.content.Context.MODE_PRIVATE)
    }
    var screen by remember { mutableStateOf(AppScreen.HOME) }
    var selectedMode by remember { mutableStateOf(ModeProfile.UNIVERSAL) }
    var showConnectInfo by remember { mutableStateOf(false) }
    val sourceUrls = remember {
        mutableStateListOf<String>().apply {
            repeat(10) { index -> add(preferences.getString("source_" + index, "").orEmpty()) }
        }
    }
    val sourceErrors = remember { mutableStateMapOf<Int, String>() }
    var sourceMessage by remember { mutableStateOf("Источники пока не настроены.") }

    Scaffold(
        topBar = {
            TopAppBar(title = {
                Column {
                    Text("NEXOR VPN", fontWeight = FontWeight.Bold)
                    Text("Smart connection · Security first", style = MaterialTheme.typography.labelSmall)
                }
            })
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(screen == AppScreen.HOME, { screen = AppScreen.HOME }, icon = { Text("⌂") }, label = { Text("Главная") })
                // Source management is maintainer-only and is hidden from release builds.
                if (BuildConfig.DEBUG) {
                    NavigationBarItem(screen == AppScreen.SOURCES, { screen = AppScreen.SOURCES }, icon = { Text("↗") }, label = { Text("Источники") })
                }
                NavigationBarItem(screen == AppScreen.SECURITY, { screen = AppScreen.SECURITY }, icon = { Text("盾") }, label = { Text("Защита") })
            }
        }
    ) { padding ->
        when (screen) {
            AppScreen.HOME -> HomeScreen(Modifier.padding(padding), selectedMode, { selectedMode = it }) { showConnectInfo = true }
            AppScreen.SOURCES -> SourcesScreen(
                modifier = Modifier.padding(padding),
                sourceUrls = sourceUrls,
                sourceErrors = sourceErrors,
                message = sourceMessage,
                onMessage = { sourceMessage = it },
                onSave = {
                    var accepted = 0
                    sourceUrls.forEachIndexed { index, url ->
                        val error = SourceUrlPolicy.validate(url)
                        if (url.isBlank()) {
                            preferences.edit().remove("source_" + index).apply()
                            sourceErrors.remove(index)
                        } else if (error == null) {
                            preferences.edit().putString("source_" + index, url.trim()).apply()
                            sourceErrors.remove(index)
                            accepted++
                        } else {
                            preferences.edit().remove("source_" + index).apply()
                            sourceErrors[index] = error
                        }
                    }
                    sourceMessage = "Сохранено допустимых ссылок: " + accepted + " из 10. Содержимое ссылок ещё не проверено."
                }
            )
            AppScreen.SECURITY -> SecurityScreen(Modifier.padding(padding))
        }
    }

    if (showConnectInfo) {
        AlertDialog(
            onDismissRequest = { showConnectInfo = false },
            title = { Text("VPN-движок ещё не подключён") },
            text = {
                Text("Это первая сборка интерфейса и логики проверки. В ней пока нет работающего туннеля и подтверждённых серверных узлов, поэтому сетевой трафик не перенаправляется. Подключение станет доступно после интеграции и проверки VPN-движка.")
            },
            confirmButton = { TextButton(onClick = { showConnectInfo = false }) { Text("Понятно") } }
        )
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier,
    selectedMode: ModeProfile,
    onModeSelected: (ModeProfile) -> Unit,
    onConnect: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF171D2D))) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Защита подключений", color = Color(0xFF54D6B0), fontWeight = FontWeight.SemiBold)
                Text("Отключено", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Сначала проверяем узлы. Автоподбор не использует конфигурации со статусом «Есть сомнения».")
                Button(onClick = onConnect, modifier = Modifier.fillMaxWidth()) { Text("ВКЛЮЧИТЬ VPN") }
            }
        }
        Text("Режим подключения", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(selectedMode.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ModeProfile.entries) { mode ->
                FilterChip(
                    selected = selectedMode == mode,
                    onClick = { onModeSelected(mode) },
                    label = { Text(mode.title) }
                )
            }
        }
        Text("Страны и серверы", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF151925))) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Проверенных узлов пока нет", fontWeight = FontWeight.SemiBold)
                Text("Страны появятся после импорта и проверки конфигураций. Мы не показываем вымышленные серверы или неподтверждённые локации.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("Universal — основной сбалансированный режим. AI, Social, Video, Gaming, Web, Download, Calls и Smart используют отдельные веса подбора.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SourcesScreen(
    modifier: Modifier,
    sourceUrls: MutableList<String>,
    sourceErrors: MutableMap<Int, String>,
    message: String,
    onMessage: (String) -> Unit,
    onSave: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Источники конфигураций", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Добавь до 10 HTTPS-ссылок на GitHub. Этот экран предназначен для настройки; в главном каталоге ссылки не показываются. Проверка домена ещё не означает, что содержимое или сервер безопасны.")
        for (index in 0 until 10) {
            OutlinedTextField(
                value = sourceUrls[index],
                onValueChange = { sourceUrls[index] = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Источник " + (index + 1)) },
                placeholder = { Text("https://raw.githubusercontent.com/...") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                supportingText = {
                    val error = sourceErrors[index]
                    if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
                    else Text("Только GitHub HTTPS")
                },
                isError = sourceErrors.containsKey(index)
            )
        }
        Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) { Text("Сохранить допустимые ссылки") }
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SecurityScreen(modifier: Modifier) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Nexor Security Engine", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        SecurityCard("Высокое доверие", "Технические проверки и подтверждения пройдены. Это не гарантирует честность владельца сервера.", Color(0xFF54D6B0))
        SecurityCard("Есть сомнения", "Недостаточно данных или не подтверждены целостность источника, оператор либо актуальность конфигурации.", Color(0xFFFFC66D))
        SecurityCard("Заблокировано", "Некорректный endpoint, неподдерживаемая защита или небезопасный источник.", Color(0xFFFF7777))
        Spacer(Modifier.height(4.dp))
        Text("Правила", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("• Автоматический выбор разрешён только для узлов со статусом PASS.")
        Text("• Статус REVIEW требует отдельной проверки и не выбирается автоматически.")
        Text("• Источник GitHub не доказывает безопасность VPN-оператора.")
        Text("• Публичный VPN-оператор может видеть часть метаданных и управлять выходным трафиком.")
        Text("• В этой версии сетевой туннель ещё не реализован.")
    }
}

@Composable
private fun SecurityCard(title: String, body: String, accent: Color) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF151925))) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(modifier = Modifier.width(4.dp).height(56.dp), color = accent, content = {})
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, fontWeight = FontWeight.Bold, color = accent)
                Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
