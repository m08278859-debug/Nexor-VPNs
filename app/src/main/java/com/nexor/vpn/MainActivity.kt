package com.nexor.vpn

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import com.wireguard.android.backend.Tunnel

class MainActivity : ComponentActivity() {
    private val profiles = mutableStateListOf<WireGuardProfile>()
    private val connectionStatus = mutableStateOf("Отключено")
    private val connectionDetail = mutableStateOf("Импортируй разрешённый WireGuard-профиль, чтобы начать.")
    private val activeProfileId = mutableStateOf<String?>(null)
    private val trustPromptId = mutableStateOf<String?>(null)
    private val busy = mutableStateOf(false)
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var controller: WireGuardController
    private var pendingVpnProfileId: String? = null
    private var pendingImportSource: String = "Локальный файл"
    private var launchProtonPickerOnResume = false

    private val vpnConsent = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val profileId = pendingVpnProfileId
        pendingVpnProfileId = null
        if (result.resultCode == RESULT_OK && profileId != null) {
            startConnection(profileId)
        } else {
            connectionStatus.value = "Отключено"
            connectionDetail.value = "Системное разрешение Android на VPN не предоставлено."
        }
    }

    private val configPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) importLocalConfig(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        runCatching { ConfigVault.load(this) }
            .onSuccess { profiles.addAll(it) }
            .onFailure {
                connectionDetail.value = "Не удалось открыть защищённое хранилище. Старые профили не перезаписывались."
            }

        controller = WireGuardController(applicationContext) { state ->
            if (state == Tunnel.State.UP && connectionStatus.value != "Подключено") {
                connectionStatus.value = "Проверка соединения"
                connectionDetail.value = "Туннель поднят. Ожидаем подтверждённое WireGuard-рукопожатие."
            } else if (state == Tunnel.State.DOWN && connectionStatus.value != "Отключено") {
                if (connectionStatus.value != "Подключение" && connectionStatus.value != "Проверка соединения") {
                    connectionStatus.value = "Отключено"
                }
            }
        }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF9B8CFF),
                    secondary = Color(0xFF54D6B0),
                    background = Color(0xFF0B0D13),
                    surface = Color(0xFF151925)
                )
            ) {
                NexorVpnApp(
                    profiles = profiles.toList(),
                    connectionStatus = connectionStatus.value,
                    connectionDetail = connectionDetail.value,
                    activeProfileId = activeProfileId.value,
                    trustPromptProfile = profiles.find { it.id == trustPromptId.value },
                    busy = busy.value,
                    onImportFile = { launchImportPicker("Локальный файл") },
                    onImportProtonConfig = { launchImportPicker("Proton VPN") },
                    onOpenProtonGenerator = ::openProtonConfigGenerator,
                    onConnectProfile = ::requestConnection,
                    onApproveAndConnect = ::approveAndConnect,
                    onCancelTrust = { trustPromptId.value = null },
                    onAutoConnect = ::autoConnect,
                    onDisconnect = ::disconnect,
                    onDeleteProfile = ::deleteProfile,
                    onSaveSources = ::saveSources,
                    onFetchSources = ::fetchSources
                )
            }
        }
    }

    private fun requestConnection(profileId: String) {
        val profile = profiles.find { it.id == profileId } ?: return
        if (!profile.approvedByUser) {
            trustPromptId.value = profileId
            return
        }
        requestVpnPermission(profileId)
    }

    private fun approveAndConnect(profileId: String) {
        trustPromptId.value = null
        updateProfile(profileId) { it.copy(approvedByUser = true) }
        requestVpnPermission(profileId)
    }

    private fun requestVpnPermission(profileId: String) {
        val intent = VpnService.prepare(this)
        if (intent != null) {
            pendingVpnProfileId = profileId
            vpnConsent.launch(intent)
        } else {
            startConnection(profileId)
        }
    }

    private fun startConnection(profileId: String) {
        val profile = profiles.find { it.id == profileId } ?: return
        if (busy.value) return
        busy.value = true
        activeProfileId.value = profileId
        connectionStatus.value = "Подключение"
        connectionDetail.value = "Запускаем WireGuard и проверяем сетевое рукопожатие…"

        controller.connect(profile) { result ->
            busy.value = false
            result.onSuccess { metrics ->
                updateProfile(profileId) {
                    it.copy(
                        lastVerifiedAt = System.currentTimeMillis(),
                        latencyMs = metrics.latencyMs,
                        jitterMs = metrics.jitterMs,
                        packetLossPercent = metrics.packetLossPercent,
                        throughputMbps = metrics.throughputMbps
                    )
                }
                connectionStatus.value = "Подключено"
                connectionDetail.value = buildString {
                    append("WireGuard-рукопожатие подтверждено.")
                    metrics.latencyMs?.let { append(" Ping: ").append(it).append(" мс.") }
                    metrics.throughputMbps?.let { append(" Скорость теста: ").append(String.format("%.1f", it)).append(" Мбит/с.") }
                }
            }.onFailure { error ->
                activeProfileId.value = null
                connectionStatus.value = "Не подключено"
                connectionDetail.value = error.message ?: "Не удалось подтвердить подключение."
            }
        }
    }

    private fun disconnect() {
        if (busy.value) return
        busy.value = true
        connectionStatus.value = "Отключение"
        connectionDetail.value = "Закрываем VPN-туннель…"
        controller.disconnect { result ->
            busy.value = false
            activeProfileId.value = null
            connectionStatus.value = if (result.isSuccess) "Отключено" else "Ошибка отключения"
            connectionDetail.value = result.exceptionOrNull()?.message ?: "VPN-туннель остановлен."
        }
    }

    private fun autoConnect(profile: ModeProfile) {
        val now = System.currentTimeMillis()
        val eligible = profiles.mapNotNull { saved ->
            saved.toServerNode(now)?.let { node -> node to saved }
        }
        val bestNode = NodeSelector.choose(eligible.map { it.first }, profile)
        val best = bestNode?.let { selected -> eligible.firstOrNull { it.first.id == selected.id }?.second }
        if (best == null) {
            connectionStatus.value = "Нет проверенного профиля"
            connectionDetail.value = "Для автоподбора сначала вручную подключи профили с разрешённых источников и дождись измерения качества."
            return
        }
        connectionDetail.value = "Автоподбор выбрал ранее проверенный профиль: " + best.name
        requestConnection(best.id)
    }

    private fun launchImportPicker(source: String) {
        pendingImportSource = source
        configPicker.launch(arrayOf("text/plain", "application/octet-stream", "application/x-wireguard"))
    }

    private fun openProtonConfigGenerator() {
        val url = Uri.parse("https://account.protonvpn.com/downloads")
        pendingImportSource = "Proton VPN"
        launchProtonPickerOnResume = true
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, url)) }
            .onSuccess {
                connectionDetail.value = "Открыт официальный портал Proton. После скачивания WireGuard .conf вернись сюда — Nexor сам откроет выбор файла."
            }
            .onFailure {
                launchProtonPickerOnResume = false
                pendingImportSource = "Локальный файл"
                connectionDetail.value = "Не удалось открыть официальный сайт Proton. Проверь подключение к интернету."
            }
    }

    private fun importLocalConfig(uri: Uri) {
        if (busy.value) return
        val sourceLabel = pendingImportSource
        pendingImportSource = "Локальный файл"
        busy.value = true
        connectionDetail.value = "Проверяем WireGuard-файл…"
        io.execute {
            val result = runCatching {
                val bytes = contentResolver.openInputStream(uri)?.use { readLimited(it, 64 * 1024) }
                    ?: throw IllegalArgumentException("Не удалось открыть файл.")
                val raw = bytes.toString(Charsets.UTF_8)
                val fileName = uri.lastPathSegment
                    ?.substringAfterLast('/')
                    ?.substringBeforeLast('.')
                    ?.take(48)
                    ?: "Импортированный WireGuard"
                WireGuardConfigInspector.createProfile(fileName, sourceLabel, raw)
            }
            runOnUiThread {
                busy.value = false
                result.onSuccess { profile ->
                    if (profiles.any { it.configText == profile.configText }) {
                        connectionDetail.value = "Такой профиль уже импортирован."
                    } else {
                        profiles.add(profile)
                        persistProfiles()
                        trustPromptId.value = profile.id
                        connectionDetail.value = "Профиль добавлен. Подтверди доверие к источнику, чтобы продолжить подключение."
                    }
                }.onFailure {
                    connectionDetail.value = it.message ?: "Файл не прошёл проверку."
                }
            }
        }
    }

    private fun fetchSources() {
        if (busy.value) return
        val prefs = getSharedPreferences("nexor_settings", Context.MODE_PRIVATE)
        val urls = (0 until 10).mapNotNull { index ->
            prefs.getString("source_" + index, null)?.trim()?.takeIf { it.isNotEmpty() }
        }
        if (urls.isEmpty()) {
            connectionDetail.value = "Сначала добавь HTTPS-ссылки на прямые WireGuard .conf файлы в разделе источников."
            return
        }

        val existingProfiles = profiles.toList()
        busy.value = true
        connectionStatus.value = "Обновление источников"
        connectionDetail.value = "Загружаем только прямые HTTPS-файлы и проверяем их как WireGuard-конфигурации."
        io.execute {
            val imported = mutableListOf<WireGuardProfile>()
            var rejected = 0
            urls.forEachIndexed { index, url ->
                runCatching {
                    val raw = RemoteConfigSource.download(url)
                    WireGuardConfigInspector.createProfile("Источник " + (index + 1), url, raw)
                }.onSuccess { newProfile ->
                    if (existingProfiles.none { it.source == url || it.configText == newProfile.configText } &&
                        imported.none { it.source == url || it.configText == newProfile.configText }
                    ) imported += newProfile
                }.onFailure { rejected++ }
            }

            runOnUiThread {
                profiles.addAll(imported)
                persistProfiles()
                busy.value = false
                connectionStatus.value = "Отключено"
                connectionDetail.value = "Добавлено профилей: " + imported.size + ". Пропущено или отклонено ссылок: " + rejected +
                    ". На первом этапе один прямой файл .conf даёт один WireGuard-профиль."
            }
        }
    }

    private fun deleteProfile(profileId: String) {
        if (activeProfileId.value == profileId) {
            connectionDetail.value = "Сначала отключи активный профиль."
            return
        }
        profiles.removeAll { it.id == profileId }
        persistProfiles()
    }

    private fun updateProfile(profileId: String, transform: (WireGuardProfile) -> WireGuardProfile) {
        val index = profiles.indexOfFirst { it.id == profileId }
        if (index >= 0) {
            profiles[index] = transform(profiles[index])
            persistProfiles()
        }
    }

    private fun persistProfiles() {
        runCatching { ConfigVault.save(this, profiles.toList()) }
            .onFailure {
                connectionStatus.value = "Ошибка хранилища"
                connectionDetail.value = "Не удалось сохранить профиль в Android Keystore-хранилище."
            }
    }

    private fun saveSources(urls: List<String>) {
        val prefs = getSharedPreferences("nexor_settings", Context.MODE_PRIVATE)
        val editor = prefs.edit()
        urls.forEachIndexed { index, url ->
            if (url.isBlank()) editor.remove("source_" + index)
            else editor.putString("source_" + index, url.trim())
        }
        editor.apply()
        connectionDetail.value = "Источники сохранены. Нажми «Загрузить и проверить», чтобы импортировать WireGuard .conf."
    }

    private fun readLimited(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= maxBytes) { "Файл превышает лимит 64 КБ." }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    override fun onResume() {
        super.onResume()
        if (launchProtonPickerOnResume && !isFinishing) {
            launchProtonPickerOnResume = false
            launchImportPicker("Proton VPN")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdown()
        if (isFinishing) controller.shutdown()
    }
}

private enum class AppScreen { HOME, SOURCES, SECURITY }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NexorVpnApp(
    profiles: List<WireGuardProfile>,
    connectionStatus: String,
    connectionDetail: String,
    activeProfileId: String?,
    trustPromptProfile: WireGuardProfile?,
    busy: Boolean,
    onImportFile: () -> Unit,
    onImportProtonConfig: () -> Unit,
    onOpenProtonGenerator: () -> Unit,
    onConnectProfile: (String) -> Unit,
    onApproveAndConnect: (String) -> Unit,
    onCancelTrust: () -> Unit,
    onAutoConnect: (ModeProfile) -> Unit,
    onDisconnect: () -> Unit,
    onDeleteProfile: (String) -> Unit,
    onSaveSources: (List<String>) -> Unit,
    onFetchSources: () -> Unit
) {
    val context = LocalContext.current
    val preferences = remember {
        context.getSharedPreferences("nexor_settings", Context.MODE_PRIVATE)
    }
    var screen by remember { mutableStateOf(AppScreen.HOME) }
    var selectedMode by remember { mutableStateOf(ModeProfile.UNIVERSAL) }
    val sourceUrls = remember {
        mutableStateListOf<String>().apply {
            repeat(10) { index -> add(preferences.getString("source_" + index, "").orEmpty()) }
        }
    }
    val sourceErrors = remember { mutableStateMapOf<Int, String>() }

    Scaffold(
        topBar = {
            TopAppBar(title = {
                Column {
                    Text("NEXOR VPN", fontWeight = FontWeight.Bold)
                    Text("WireGuard · Smart selection", style = MaterialTheme.typography.labelSmall)
                }
            })
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = screen == AppScreen.HOME,
                    onClick = { screen = AppScreen.HOME },
                    icon = { Text("⌂") },
                    label = { Text("Главная") }
                )
                if (BuildConfig.DEBUG) {
                    NavigationBarItem(
                        selected = screen == AppScreen.SOURCES,
                        onClick = { screen = AppScreen.SOURCES },
                        icon = { Text("↗") },
                        label = { Text("Источники") }
                    )
                }
                NavigationBarItem(
                    selected = screen == AppScreen.SECURITY,
                    onClick = { screen = AppScreen.SECURITY },
                    icon = { Text("盾") },
                    label = { Text("Защита") }
                )
            }
        }
    ) { padding ->
        when (screen) {
            AppScreen.HOME -> HomeScreen(
                modifier = Modifier.padding(padding),
                profiles = profiles,
                connectionStatus = connectionStatus,
                connectionDetail = connectionDetail,
                activeProfileId = activeProfileId,
                busy = busy,
                selectedMode = selectedMode,
                onModeSelected = { selectedMode = it },
                onImportFile = onImportFile,
                onImportProtonConfig = onImportProtonConfig,
                onOpenProtonGenerator = onOpenProtonGenerator,
                onConnectProfile = onConnectProfile,
                onAutoConnect = { onAutoConnect(selectedMode) },
                onDisconnect = onDisconnect,
                onDeleteProfile = onDeleteProfile
            )
            AppScreen.SOURCES -> SourcesScreen(
                modifier = Modifier.padding(padding),
                sourceUrls = sourceUrls,
                sourceErrors = sourceErrors,
                onSave = { onSaveSources(sourceUrls.toList()) },
                onFetch = onFetchSources
            )
            AppScreen.SECURITY -> SecurityScreen(Modifier.padding(padding))
        }
    }

    if (trustPromptProfile != null) {
        AlertDialog(
            onDismissRequest = onCancelTrust,
            title = { Text("Проверить владельца сервера") },
            text = {
                Text(
                    "Профиль «" + trustPromptProfile.name + "» содержит внешний WireGuard-ключ. Перед подключением убедись, что источник и владелец сервера разрешают его использование. Оператор чужого VPN-сервера может видеть метаданные соединений и трафик после выхода из туннеля. Nexor проверяет формат и шифрование, но не может доказать честность оператора."
                )
            },
            confirmButton = {
                TextButton(onClick = { onApproveAndConnect(trustPromptProfile.id) }) { Text("Я проверил источник") }
            },
            dismissButton = {
                TextButton(onClick = onCancelTrust) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier,
    profiles: List<WireGuardProfile>,
    connectionStatus: String,
    connectionDetail: String,
    activeProfileId: String?,
    busy: Boolean,
    selectedMode: ModeProfile,
    onModeSelected: (ModeProfile) -> Unit,
    onImportFile: () -> Unit,
    onImportProtonConfig: () -> Unit,
    onOpenProtonGenerator: () -> Unit,
    onConnectProfile: (String) -> Unit,
    onAutoConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onDeleteProfile: (String) -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF171D2D))
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Состояние VPN", color = Color(0xFF54D6B0), fontWeight = FontWeight.SemiBold)
                Text(connectionStatus, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(connectionDetail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (connectionStatus == "Подключено" || connectionStatus == "Проверка соединения" || connectionStatus == "Подключение") {
                    Button(onClick = onDisconnect, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Text("ОТКЛЮЧИТЬ")
                    }
                } else {
                    Button(onClick = onAutoConnect, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Text("АВТОПОДБОР И ПОДКЛЮЧЕНИЕ")
                    }
                }
                Button(onClick = onImportFile, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text("ИМПОРТИРОВАТЬ WIREGUARD .CONF")
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF151925))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Провайдер: Proton VPN", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Nexor использует официальный способ Proton: конфигурация WireGuard создаётся в твоём аккаунте Proton. Nexor не запрашивает и не хранит пароль. После возврата из браузера выбор скачанного файла откроется автоматически.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onOpenProtonGenerator, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text("НАСТРОИТЬ PROTON И ИМПОРТИРОВАТЬ")
                }
                Button(onClick = onImportProtonConfig, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text("ВЫБРАТЬ PROTON .CONF ВРУЧНУЮ")
                }
                Text(
                    "После выбора файла подтверди источник в Nexor и разрешение Android на VPN. Только затем приложение начнёт подключение. Бесплатный тариф и список доступных серверов определяются самим Proton.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "По условиям Proton сервис доступен с 13 лет; несовершеннолетним требуется согласие родителя или опекуна.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Text("Профиль под задачу", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(selectedMode.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ModeProfile.entries) { mode ->
                FilterChip(
                    selected = selectedMode == mode,
                    onClick = { onModeSelected(mode) },
                    label = { Text(mode.title) }
                )
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Сохранённые узлы", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(profiles.size.toString(), color = MaterialTheme.colorScheme.secondary)
        }
        if (profiles.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF151925))) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Пока нет конфигураций", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Добавь свой разрешённый WireGuard .conf файл или настрой прямые ссылки на такие файлы в разделе источников.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            profiles.forEach { profile ->
                ProfileCard(
                    profile = profile,
                    isActive = profile.id == activeProfileId,
                    enabled = !busy,
                    onConnect = { onConnectProfile(profile.id) },
                    onDelete = { onDeleteProfile(profile.id) }
                )
            }
        }

        Text(
            "На первом этапе поддерживается WireGuard .conf: один файл — один профиль. Публичные списки VLESS/VMess и другие форматы пока не импортируются.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ProfileCard(
    profile: WireGuardProfile,
    isActive: Boolean,
    enabled: Boolean,
    onConnect: () -> Unit,
    onDelete: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF151925))) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(profile.name, fontWeight = FontWeight.SemiBold)
                Text(if (isActive) "Активен" else "WireGuard", color = if (isActive) Color(0xFF54D6B0) else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("Страна: не подтверждена", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                if (profile.approvedByUser) "Источник подтверждён пользователем" else "Ожидает проверки владельца",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (profile.lastVerifiedAt != null) {
                val metricText = buildString {
                    profile.latencyMs?.let { append("Ping ").append(it).append(" мс · ") }
                    profile.jitterMs?.let { append("Jitter ").append(it).append(" мс · ") }
                    profile.packetLossPercent?.let { append("Потери ").append(String.format("%.0f", it)).append("% · ") }
                    profile.throughputMbps?.let { append(String.format("%.1f", it)).append(" Мбит/с") }
                }.trim().trimEnd('·', ' ')
                Text("Проверено: " + metricText, style = MaterialTheme.typography.bodySmall)
            } else {
                Text("Качество соединения ещё не измерено.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onConnect, enabled = enabled) {
                    Text(if (isActive) "Подключён" else "Подключить")
                }
                TextButton(onClick = onDelete, enabled = enabled && !isActive) { Text("Удалить") }
            }
        }
    }
}

@Composable
private fun SourcesScreen(
    modifier: Modifier,
    sourceUrls: MutableList<String>,
    sourceErrors: MutableMap<Int, String>,
    onSave: () -> Unit,
    onFetch: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Источники WireGuard", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Добавь до 10 прямых HTTPS-ссылок на отдельные файлы WireGuard .conf с разрешённых источников. Одна ссылка импортирует один профиль. Списки чужих ключей без разрешения владельца использовать не следует."
        )
        for (index in 0 until 10) {
            OutlinedTextField(
                value = sourceUrls[index],
                onValueChange = { sourceUrls[index] = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Источник " + (index + 1)) },
                placeholder = { Text("https://raw.githubusercontent.com/owner/repo/main/server.conf") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                supportingText = {
                    val error = SourceUrlPolicy.validate(sourceUrls[index])
                    if (sourceUrls[index].isNotBlank() && error != null) {
                        Text(error, color = MaterialTheme.colorScheme.error)
                    } else {
                        Text("HTTPS · GitHub / raw / Gist")
                    }
                },
                isError = sourceUrls[index].isNotBlank() && SourceUrlPolicy.validate(sourceUrls[index]) != null
            )
        }
        Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) { Text("СОХРАНИТЬ ССЫЛКИ") }
        Button(onClick = onFetch, modifier = Modifier.fillMaxWidth()) { Text("ЗАГРУЗИТЬ И ПРОВЕРИТЬ .CONF") }
        Text(
            "Проверка формата не доказывает, что оператор сервера честный. Импортированные конфигурации сначала требуют явного подтверждения пользователем.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SecurityScreen(modifier: Modifier) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Nexor Security Engine", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        SecurityCard("WireGuard tunnel", "Используется официальная Android-библиотека WireGuard и системный Android VPN permission.", Color(0xFF54D6B0))
        SecurityCard("Зашифрованное хранилище", "Конфигурации с приватными ключами сохраняются как AES-GCM ciphertext; ключ шифрования создаётся в Android Keystore.", Color(0xFF54D6B0))
        SecurityCard("Проверка рукопожатия", "Статус «Подключено» показывается только после свежего WireGuard handshake.", Color(0xFF54D6B0))
        SecurityCard("Сторонние серверы", "Даже корректное шифрование туннеля не делает неизвестного оператора доверенным. Он может видеть метаданные и трафик после выхода из VPN.", Color(0xFFFFC66D))
        Spacer(Modifier.height(4.dp))
        Text("Измерение качества", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("После ручного подключения приложение отправляет три небольших HTTPS-запроса и загружает до 1 МиБ тестовых данных для оценки задержки, потерь и скорости. Результаты приблизительные.")
        Text("Автоподбор использует только профили, которые пользователь подтвердил, и для которых ранее были успешное рукопожатие и все измерения.")
        Text("Текущая версия подключает только WireGuard .conf. DNS и маршруты IPv4/IPv6 проверяются до подключения; профили без полного маршрута отклоняются.")
    }
}

@Composable
private fun SecurityCard(title: String, body: String, accent: Color) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF151925))) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(modifier = Modifier.width(4.dp).height(58.dp), color = accent, content = {})
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, fontWeight = FontWeight.Bold, color = accent)
                Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
