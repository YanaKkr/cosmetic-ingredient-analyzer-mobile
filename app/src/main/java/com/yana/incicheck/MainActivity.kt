package com.yana.incicheck

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

// --- 1. API Models & Retrofit (Lab 2 + Lab 3 + Lab 6) ---
data class AnalyzeRequest(
    val ingredients: String,
    val skin_type: String
)

data class IngredientItem(
    val name: String,
    val role: String,
    val risk_level: String,
    val confidence: Double,
    val note: String
)

data class AnalyzeResponse(
    val request_id: String,
    val safety_score: Int,
    val summary: String,
    val has_unverified: Boolean,
    val items: List<IngredientItem>
)

interface InciApiService {
    @POST("api/v1/analyze")
    suspend fun analyze(@Body request: AnalyzeRequest): AnalyzeResponse
}

object ApiClient {
    private const val BASE_URL = "http://127.0.0.1:8000/"


    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    val service: InciApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttp)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(InciApiService::class.java)
    }
}

// --- 2. SQLite Local Database (Lab 4) ---
data class ScanRecord(
    val id: Long,
    val createdAt: String,
    val skinType: String,
    val inputSummary: String,
    val resultSummary: String,
    val detailsText: String,
    val status: String = "готово"
)

class ScanDbHelper(context: Context) : SQLiteOpenHelper(context, "incicheck.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE scan_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                created_at TEXT NOT NULL,
                skin_type TEXT NOT NULL,
                input_summary TEXT NOT NULL,
                result_summary TEXT NOT NULL,
                details_text TEXT NOT NULL,
                status TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS scan_history")
        onCreate(db)
    }

    fun insertScan(createdAt: String, skinType: String, inputSummary: String, resultSummary: String, detailsText: String) {
        val values = ContentValues().apply {
            put("created_at", createdAt)
            put("skin_type", skinType)
            put("input_summary", inputSummary)
            put("result_summary", resultSummary)
            put("details_text", detailsText)
            put("status", "готово")
        }
        writableDatabase.insert("scan_history", null, values)
    }

    fun getAllScans(): List<ScanRecord> {
        val list = mutableListOf<ScanRecord>()
        val cursor = readableDatabase.rawQuery("SELECT id, created_at, skin_type, input_summary, result_summary, details_text, status FROM scan_history ORDER BY id DESC", null)
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    ScanRecord(
                        id = it.getLong(0),
                        createdAt = it.getString(1),
                        skinType = it.getString(2),
                        inputSummary = it.getString(3),
                        resultSummary = it.getString(4),
                        detailsText = it.getString(5),
                        status = it.getString(6)
                    )
                )
            }
        }
        return list
    }

    fun deleteScan(id: Long) {
        writableDatabase.delete("scan_history", "id = ?", arrayOf(id.toString()))
    }
}

// --- 3. UI State & Main Screen ---
sealed interface UiState {
    object Idle : UiState
    object Loading : UiState
    data class Success(val data: AnalyzeResponse) : UiState
    data class Error(val message: String) : UiState
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    InciCheckScreen()
                }
            }
        }
    }
}

@Composable
fun InciCheckScreen() {
    val context = LocalContext.current
    val dbHelper = remember { ScanDbHelper(context.applicationContext) }
    var historyList by remember { mutableStateOf(dbHelper.getAllScans()) }
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(0) } // 0 = Аналіз, 1 = Історія
    var ingredientsInput by remember { mutableStateOf("") }
    var selectedSkinType by remember { mutableStateOf("normal") }
    var uiState by remember { mutableStateOf<UiState>(UiState.Idle) }
    var selectedHistoryItem by remember { mutableStateOf<ScanRecord?>(null) }

    val skinTypes = listOf("normal", "oily", "dry", "sensitive")

    fun refreshHistory() {
        historyList = dbHelper.getAllScans()
    }

    fun runAnalysis() {
        val trimmed = ingredientsInput.trim()
        if (trimmed.length < 3) {
            uiState = UiState.Error("Введіть принаймні один інгредієнт (мінімум 3 символи).")
            return
        }
        if (uiState is UiState.Loading) return

        scope.launch {
            uiState = UiState.Loading
            try {
                val res = ApiClient.service.analyze(AnalyzeRequest(trimmed, selectedSkinType))
                uiState = UiState.Success(res)

                val timeStr = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
                val details = res.items.joinToString("\n") {
                    "• ${it.name} [${it.risk_level}, ${(it.confidence * 100).toInt()}%]: ${it.note}"
                }
                withContext(Dispatchers.IO) {
                    dbHelper.insertScan(
                        createdAt = timeStr,
                        skinType = selectedSkinType,
                        inputSummary = trimmed.take(60),
                        resultSummary = "Оцінка: ${res.safety_score}/100 — ${res.summary}",
                        detailsText = details
                    )
                }
                refreshHistory()
            } catch (e: Exception) {
                uiState = UiState.Error("Помилка з'єднання або сервера: ${e.localizedMessage ?: "Невідома помилка"}")
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Spacer(modifier = Modifier.height(16.dp))
        Text("INCI Check — AI-аналізатор косметики", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                label = { Text("Аналіз складу") }
            )
            FilterChip(
                selected = selectedTab == 1,
                onClick = {
                    refreshHistory()
                    selectedTab = 1
                },
                label = { Text("Історія (${historyList.size})") }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (selectedTab == 0) {
            OutlinedTextField(
                value = ingredientsInput,
                onValueChange = { ingredientsInput = it },
                label = { Text("Склад (INCI через кому)") },
                placeholder = { Text("Напр.: Aqua, Glycerin, Niacinamide, Parfum") },
                modifier = Modifier.fillMaxWidth().height(110.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))
            Text("Тип шкіри:", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                skinTypes.forEach { type ->
                    FilterChip(
                        selected = selectedSkinType == type,
                        onClick = { selectedSkinType = type },
                        label = { Text(type) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { runAnalysis() },
                    enabled = uiState !is UiState.Loading,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (uiState is UiState.Loading) "Аналіз..." else "Аналізувати")
                }
                OutlinedButton(onClick = {
                    ingredientsInput = ""
                    uiState = UiState.Idle
                }) {
                    Text("Очистити")
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            when (val state = uiState) {
                is UiState.Idle -> {
                    Text("Введіть інгредієнти та натисніть «Аналізувати».", color = Color.Gray)
                }
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE))) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(state.message, color = Color(0xFFB71C1C))
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(onClick = { runAnalysis() }) {
                                Text("Повторити (Retry)")
                            }
                        }
                    }
                }
                is UiState.Success -> {
                    val data = state.data
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9))) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("Безпека складу: ${data.safety_score}/100 (ID: ${data.request_id})", fontWeight = FontWeight.Bold)
                                    Text(data.summary)
                                    if (data.has_unverified) {
                                        Text(
                                            "Увага: є нерозпізнані компоненти з низькою впевненістю AI.",
                                            color = Color(0xFFE65100),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text("Примітка: інформаційний аналіз, не є медичною порадою.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                }
                            }
                        }
                        items(data.items) { item ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("${item.name} — ${item.role}", fontWeight = FontWeight.Bold)
                                    Text("Ризик: ${item.risk_level} | Впевненість: ${(item.confidence * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                                    Text(item.note, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (historyList.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Історія перевірок порожня. Виконайте перший аналіз!", color = Color.Gray)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(historyList) { scan ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedHistoryItem = scan }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${scan.createdAt} • ${scan.skinType} • [${scan.status}]", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                                    Text(scan.inputSummary, fontWeight = FontWeight.Bold)
                                    Text(scan.resultSummary, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                }
                                TextButton(onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { dbHelper.deleteScan(scan.id) }
                                        refreshHistory()
                                    }
                                }) {
                                    Text("Видалити", color = Color.Red)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedHistoryItem?.let { item ->
        AlertDialog(
            onDismissRequest = { selectedHistoryItem = null },
            title = { Text("Деталі перевірки (${item.createdAt})") },
            text = {
                Column {
                    Text("Тип шкіри: ${item.skinType}", fontWeight = FontWeight.Bold)
                    Text("Склад: ${item.inputSummary}")
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(item.resultSummary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(item.detailsText, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedHistoryItem = null }) {
                    Text("Закрити")
                }
            }
        )
    }
}
