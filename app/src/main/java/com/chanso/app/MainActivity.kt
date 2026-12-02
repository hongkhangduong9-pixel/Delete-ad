package com.chanso.app

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppTheme { App() } }
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val ctx = LocalContext.current
    val db = remember { Db.get(ctx) }
    var tick by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }

    val tabs = listOf("🚫" to "Chặn", "🕘" to "Lịch sử", "ℹ️" to "Hướng dẫn")

    Scaffold(
        topBar = { CenterAlignedTopAppBar(title = { Text("Chặn Số") }) },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, (icon, label) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i; tick++ },
                        icon = { Text(icon) },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> BlockTab(db, tick) { tick++ }
                1 -> LogTab(db, tick) { tick++ }
                else -> HelpTab()
            }
        }
    }
}

@Composable
fun BlockTab(db: Db, tick: Int, refresh: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val rm = remember { ctx.getSystemService(RoleManager::class.java) }
    val held = remember(tick) { rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) }
    val rules = remember(tick) { db.rules() }
    var master by remember(tick) { mutableStateOf(prefs.getBoolean(KEY_ON, true)) }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }

    fun add() {
        val p = normalize(input)
        when {
            p.count { it.isDigit() } < 2 -> error = "Nhập ít nhất 2 chữ số"
            db.addRule(p) -> { input = ""; refresh() }
            else -> error = "Đầu số này đã có"
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (held) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (held) {
                        Text("✅ Đã cấp quyền. App đang tự chặn cuộc gọi đến.")
                    } else {
                        Text("⚠️ Chưa cấp quyền. App cần được đặt làm ứng dụng chặn cuộc gọi/spam mặc định để hoạt động.")
                        Button(onClick = {
                            launcher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                        }) { Text("Cấp quyền") }
                    }
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Bật chặn", style = MaterialTheme.typography.titleMedium)
                Switch(checked = master, onCheckedChange = {
                    master = it
                    prefs.edit().putBoolean(KEY_ON, it).apply()
                })
            }
        }
        item {
            Row(verticalAlignment = Alignment.Top) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it; error = null },
                    modifier = Modifier.weight(1f),
                    label = { Text("Đầu số, vd 0899 hoặc +8496") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = { error?.let { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = { add() }, modifier = Modifier.padding(top = 8.dp)) { Text("Thêm") }
            }
        }
        item {
            Text(
                "Chặn mọi số bắt đầu bằng đầu số đã nhập. Đầu số càng ngắn càng dễ chặn nhầm người quen (vd 09 chặn mọi số 09x).",
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (rules.isEmpty()) item { Text("Chưa có đầu số nào.") }
        items(rules, key = { it.id }) { r ->
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${r.pattern}…", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Switch(checked = r.enabled, onCheckedChange = { db.setEnabled(r.id, it); refresh() })
                    TextButton(onClick = { db.deleteRule(r.id); refresh() }) { Text("Xóa") }
                }
            }
        }
    }
}

@Composable
fun LogTab(db: Db, tick: Int, refresh: () -> Unit) {
    val logs = remember(tick) { db.logs() }
    val fmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Đã chặn: ${logs.size} cuộc", style = MaterialTheme.typography.titleMedium)
                if (logs.isNotEmpty()) TextButton(onClick = { db.clearLogs(); refresh() }) { Text("Xóa lịch sử") }
            }
        }
        if (logs.isEmpty()) item { Text("Chưa chặn cuộc nào.") }
        items(logs, key = { it.id }) { l ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(l.number, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Khớp đầu số ${l.pattern} • ${fmt.format(Date(l.time))}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
fun HelpTab() {
    val ctx = LocalContext.current
    fun open(i: Intent) { try { ctx.startActivity(i) } catch (_: Exception) {} }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Để không bị sót cuộc gọi", style = MaterialTheme.typography.titleMedium)
        Text("1. Đặt pin của app ở chế độ \"Không giới hạn\" (Cài đặt > Ứng dụng > Chặn Số > Pin).")
        Text("2. Máy Xiaomi/Oppo/Vivo/Huawei: bật \"Tự khởi động\" cho app.")
        Text("3. Đừng bấm \"Buộc dừng\" app, nếu không app sẽ không nhận được cuộc gọi cho đến khi mở lại.")
        Text("Nếu app gặp lỗi, cuộc gọi vẫn đổ chuông bình thường (không chặn nhầm).")
        Button(onClick = {
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
        }) { Text("Mở cài đặt ứng dụng") }
        OutlinedButton(onClick = {
            open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }) { Text("Cài đặt tối ưu pin") }
    }
}
