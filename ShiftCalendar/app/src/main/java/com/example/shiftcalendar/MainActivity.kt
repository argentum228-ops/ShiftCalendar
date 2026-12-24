package com.example.shiftcalendar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val GREEN = Color(0xFF4CAF50)
private val BLUE = Color(0xFF2196F3)
private val GRAY = Color(0xFFBDBDBD)

private val MONTHS = listOf(
    "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
    "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
)
private val WEEKDAYS = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = SettingsStore(this)
        setContent {
            MaterialTheme { Surface(Modifier.fillMaxSize()) { App(store) } }
        }
    }
}

@Composable
fun App(store: SettingsStore) {
    var s by remember { mutableStateOf(store.load()) }
    var showSettings by remember { mutableStateOf(false) }
    if (showSettings) {
        SettingsScreen(s, onChange = { s = it; store.save(it) }, onBack = { showSettings = false })
    } else {
        CalendarScreen(s) { showSettings = true }
    }
}

@Composable
fun CalendarScreen(s: Settings, onSettings: () -> Unit) {
    var ym by remember { mutableStateOf(YearMonth.now()) }
    val today = LocalDate.now()
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Календарь смен", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onSettings) { Text("Настройки") }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { ym = ym.minusMonths(1) }) { Text("‹", fontSize = 28.sp) }
            Text(
                "${MONTHS[ym.monthValue - 1]} ${ym.year}",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = { ym = ym.plusMonths(1) }) { Text("›", fontSize = 28.sp) }
        }
        Row(Modifier.fillMaxWidth()) {
            WEEKDAYS.forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(4.dp))
        val offset = ym.atDay(1).dayOfWeek.value - 1
        val len = ym.lengthOfMonth()
        val rows = (offset + len + 6) / 7
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0..6) {
                    val day = r * 7 + c - offset + 1
                    if (day in 1..len) {
                        val date = ym.atDay(day)
                        DayCell(day, s.cellFor(date), date == today)
                    } else {
                        Spacer(Modifier.weight(1f).aspectRatio(0.8f))
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Legend(GREEN, "Д — день")
            Legend(BLUE, "Н — ночь")
            Legend(GRAY, "выходной")
        }
    }
}

@Composable
fun RowScope.DayCell(day: Int, cell: Cell, isToday: Boolean) {
    val bg = when (cell) { Cell.DAY -> GREEN; Cell.NIGHT -> BLUE; Cell.OFF -> GRAY }
    val fg = if (cell == Cell.OFF) Color.DarkGray else Color.White
    val label = when (cell) { Cell.DAY -> "Д"; Cell.NIGHT -> "Н"; Cell.OFF -> "" }
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.weight(1f).aspectRatio(0.8f).padding(2.dp).clip(shape).background(bg)
            .then(if (isToday) Modifier.border(2.dp, Color.Black, shape) else Modifier)
    ) {
        Text(
            day.toString(), Modifier.align(Alignment.TopCenter).padding(top = 4.dp),
            color = fg, fontWeight = FontWeight.Bold
        )
        if (label.isNotEmpty()) {
            Text(
                label, Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
                color = fg, fontSize = 15.sp, fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun Legend(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 13.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(s: Settings, onChange: (Settings) -> Unit, onBack: () -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    val maxFirst = s.blocks()[0]
    val dateText = LocalDate.ofEpochDay(s.startEpochDay)
        .format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru")))

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Настройки", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Button(onClick = onBack) { Text("Готово") }
        }

        Section("График")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("2/2" to "2/2", "2/3" to "2/3", "2/2/3" to "2/2/3", "custom" to "Своя").forEach { (key, title) ->
                FilterChip(
                    selected = s.scheme == key,
                    onClick = { onChange(s.copy(scheme = key, firstShift = 1)) },
                    label = { Text(title) }
                )
            }
        }
        if (s.scheme == "custom") {
            Spacer(Modifier.height(8.dp))
            Stepper("Рабочих дней подряд", s.customWork, 1..14) { onChange(s.copy(customWork = it, firstShift = 1)) }
            Stepper("Выходных дней подряд", s.customOff, 1..14) { onChange(s.copy(customOff = it)) }
        }
        if (s.scheme == "2/2/3") {
            Text("2 рабочих — 2 выходных — 3 рабочих — 3 выходных", fontSize = 13.sp, color = Color.Gray)
        }

        Section("Дата старта цикла")
        OutlinedButton(onClick = { showPicker = true }) { Text(dateText) }

        Section("Какая по счёту смена в эту дату")
        Stepper("Номер смены", s.firstShift.coerceIn(1, maxFirst), 1..maxFirst) { onChange(s.copy(firstShift = it)) }

        Section("Тип смен")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShiftType.values().forEach { t ->
                FilterChip(selected = s.type == t, onClick = { onChange(s.copy(type = t)) }, label = { Text(t.title) })
            }
        }
        Text(
            "«День-Ночь» — рабочие дни блока чередуются: день, ночь, день…",
            fontSize = 13.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp)
        )
    }

    if (showPicker) {
        val st = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.ofEpochDay(s.startEpochDay)
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let {
                        val d = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        onChange(s.copy(startEpochDay = d.toEpochDay()))
                    }
                    showPicker = false
                }) { Text("ОК") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Отмена") } }
        ) { DatePicker(state = st) }
    }
}

@Composable
fun Section(title: String) {
    Text(
        title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
    )
}

@Composable
fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        OutlinedButton(onClick = { if (value > range.first) onChange(value - 1) }) { Text("−") }
        Text("$value", Modifier.padding(horizontal = 16.dp), fontWeight = FontWeight.Bold)
        OutlinedButton(onClick = { if (value < range.last) onChange(value + 1) }) { Text("+") }
    }
}
