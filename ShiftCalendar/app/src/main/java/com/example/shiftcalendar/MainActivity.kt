package com.example.shiftcalendar

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val INK = Color(0xFF1B1B1F)
private val HINT = Color(0xFF444444)
private val DAY_COLOR = Color(0xFFFFB03B)   // закатное солнце
private val DAY_INK = Color(0xFF3B2300)
private val NIGHT_COLOR = Color(0xFF14224F) // тёмно-синий
private val NIGHT_INK = Color(0xFFFFF1C2)

private val MONTHS = listOf(
    "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
    "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
)
private val WEEKDAYS = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
private val PRESETS = listOf(
    0xFFB8C4E0, 0xFFF6C9A8, 0xFFC8E6C9, 0xFFE1BEE7,
    0xFFFFF3C4, 0xFF607D8B, 0xFF263859, 0xFF121212
)

/** Полупрозрачный «стеклянный» блок. */
fun Modifier.glass(radius: Dp = 14.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this.clip(shape)
        .background(Color.White.copy(alpha = 0.45f))
        .border(1.dp, Color.White.copy(alpha = 0.6f), shape)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = SettingsStore(this)
        setContent { MaterialTheme { App(store) } }
    }
}

@Composable
fun App(store: SettingsStore) {
    var s by remember { mutableStateOf(store.load()) }
    var showSettings by remember { mutableStateOf(false) }
    var ym by remember { mutableStateOf(YearMonth.now()) }
    val bg = Color(s.bg)
    val view = LocalView.current
    SideEffect {
        val w = (view.context as Activity).window
        w.statusBarColor = bg.toArgb()
        w.navigationBarColor = bg.toArgb()
        val light = bg.luminance() > 0.5f
        val c = WindowCompat.getInsetsController(w, view)
        c.isAppearanceLightStatusBars = light
        c.isAppearanceLightNavigationBars = light
    }
    CompositionLocalProvider(LocalContentColor provides INK) {
        Box(Modifier.fillMaxSize().background(bg)) {
            if (showSettings) {
                SettingsScreen(s, onChange = { s = it; store.save(it) }, onBack = { showSettings = false })
            } else {
                CalendarScreen(s, ym, { ym = it }) { showSettings = true }
            }
        }
    }
}

@Composable
fun GlassButton(text: String, modifier: Modifier = Modifier, fontSize: TextUnit = 16.sp, onClick: () -> Unit) {
    Box(
        modifier.glass().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, fontSize = fontSize, fontWeight = FontWeight.Medium) }
}

@Composable
fun CalendarScreen(s: Settings, ym: YearMonth, onYm: (YearMonth) -> Unit, onSettings: () -> Unit) {
    val today = LocalDate.now()
    var showPicker by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = 36.dp)) {
        Column(
            Modifier.weight(1f)
                .pointerInput(ym) {
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragCancel = { total = 0f },
                        onDragEnd = {
                            if (total < -120f) onYm(ym.plusMonths(1))
                            else if (total > 120f) onYm(ym.minusMonths(1))
                            total = 0f
                        },
                        onHorizontalDrag = { _, dx -> total += dx }
                    )
                }
                .verticalScroll(rememberScrollState())
        ) {
            Box(Modifier.fillMaxWidth().glass().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                Text("Календарь смен", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().glass().padding(vertical = 6.dp)) {
                WEEKDAYS.forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))
            val gridStart = ym.atDay(1).minusDays((ym.atDay(1).dayOfWeek.value - 1).toLong())
            for (r in 0 until 6) {
                Row(Modifier.fillMaxWidth()) {
                    for (c in 0..6) {
                        val date = gridStart.plusDays((r * 7 + c).toLong())
                        DayCell(date.dayOfMonth, s.cellFor(date), date == today, date.month == ym.month)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton("‹", fontSize = 24.sp) { onYm(ym.minusMonths(1)) }
            Box(
                Modifier.weight(1f).glass().clickable { showPicker = true }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("${MONTHS[ym.monthValue - 1]} ${ym.year}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
            GlassButton("›", fontSize = 24.sp) { onYm(ym.plusMonths(1)) }
        }
        Spacer(Modifier.height(8.dp))
        GlassButton("Настройки", Modifier.fillMaxWidth(), onClick = onSettings)
    }

    if (showPicker) {
        MonthPicker(ym, onPick = { onYm(it); showPicker = false }, onDismiss = { showPicker = false })
    }
}

@Composable
fun MonthPicker(current: YearMonth, onPick: (YearMonth) -> Unit, onDismiss: () -> Unit) {
    var year by remember { mutableStateOf(current.year) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        title = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { year -= 1 }) { Text("‹", fontSize = 26.sp) }
                Text("$year", Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                TextButton(onClick = { year += 1 }) { Text("›", fontSize = 26.sp) }
            }
        },
        text = {
            Column {
                for (r in 0..3) {
                    Row(Modifier.fillMaxWidth()) {
                        for (c in 0..2) {
                            val m = r * 3 + c + 1
                            val sel = current.year == year && current.monthValue == m
                            Box(
                                Modifier.weight(1f).padding(3.dp).clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) DAY_COLOR else Color(0x14000000))
                                    .clickable { onPick(YearMonth.of(year, m)) }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) { Text(MONTHS[m - 1], fontSize = 13.sp, maxLines = 1) }
                        }
                    }
                }
            }
        }
    )
}

@Composable
fun RowScope.DayCell(day: Int, cell: Cell, isToday: Boolean, inMonth: Boolean) {
    val shape = RoundedCornerShape(10.dp)
    val bg = when (cell) {
        Cell.DAY -> DAY_COLOR
        Cell.NIGHT -> NIGHT_COLOR
        Cell.OFF -> Color.White.copy(alpha = 0.35f)
    }
    val ink = when (cell) {
        Cell.DAY -> DAY_INK
        Cell.NIGHT -> NIGHT_INK
        Cell.OFF -> INK.copy(alpha = 0.7f)
    }
    Column(
        Modifier.weight(1f).aspectRatio(1f).padding(2.dp)
            .alpha(if (inMonth) 1f else 0.4f)
            .clip(shape).background(bg)
            .then(if (isToday && inMonth) Modifier.border(2.dp, Color.Black, shape) else Modifier),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(day.toString(), color = ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        when (cell) {
            Cell.DAY -> SunIcon(14.dp, ink, Modifier.padding(top = 3.dp))
            Cell.NIGHT -> MoonIcon(14.dp, ink, Modifier.padding(top = 3.dp))
            Cell.OFF -> Spacer(Modifier.height(17.dp))
        }
    }
}

@Composable
fun MoonIcon(iconSize: Dp, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(iconSize)) {
        val r = this.size.minDimension / 2f
        val c = center
        val full = Path().apply { addOval(Rect(c, r)) }
        val cut = Path().apply { addOval(Rect(Offset(c.x + r * 0.5f, c.y - r * 0.15f), r * 0.85f)) }
        drawPath(Path.combine(PathOperation.Difference, full, cut), color)
    }
}

@Composable
fun SunIcon(iconSize: Dp, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(iconSize)) {
        val r = this.size.minDimension / 2f
        val c = center
        drawCircle(color, r * 0.45f, c)
        for (i in 0 until 8) {
            val a = i * PI / 4
            val dx = cos(a).toFloat()
            val dy = sin(a).toFloat()
            drawLine(
                color,
                c + Offset(dx * r * 0.68f, dy * r * 0.68f),
                c + Offset(dx * r * 0.97f, dy * r * 0.97f),
                strokeWidth = r * 0.16f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun GlassSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).glass().padding(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(s: Settings, onChange: (Settings) -> Unit, onBack: () -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    val maxFirst = s.blocks()[0]
    val dateText = LocalDate.ofEpochDay(s.startEpochDay)
        .format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru")))
    val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(s.bg, it) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        Row(Modifier.fillMaxWidth().glass().padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Настройки", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            GlassButton("Готово", onClick = onBack)
        }

        GlassSection("График") {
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
                Text("2 рабочих — 2 выходных — 3 рабочих — 3 выходных", fontSize = 13.sp, color = HINT)
            }
        }

        GlassSection("Дата старта цикла") {
            GlassButton(dateText) { showPicker = true }
        }

        GlassSection("Какая по счёту смена в эту дату") {
            Stepper("Номер смены", s.firstShift.coerceIn(1, maxFirst), 1..maxFirst) { onChange(s.copy(firstShift = it)) }
        }

        GlassSection("Тип смен") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShiftType.values().forEach { t ->
                    FilterChip(selected = s.type == t, onClick = { onChange(s.copy(type = t)) }, label = { Text(t.title) })
                }
            }
            Text("«День-Ночь» — рабочие дни блока чередуются: день, ночь, день…", fontSize = 13.sp, color = HINT, modifier = Modifier.padding(top = 4.dp))
        }

        GlassSection("Цвет фона") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PRESETS.forEach { p ->
                    val c = Color(p)
                    val selected = s.bg == c.toArgb()
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(c)
                            .border(if (selected) 3.dp else 1.dp, if (selected) Color.Black else Color.White, CircleShape)
                            .clickable { onChange(s.copy(bg = c.toArgb())) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Оттенок", fontSize = 13.sp)
            Slider(
                value = hsv[0], valueRange = 0f..360f,
                onValueChange = { onChange(s.copy(bg = android.graphics.Color.HSVToColor(floatArrayOf(it, hsv[1], hsv[2])))) }
            )
            Text("Насыщенность", fontSize = 13.sp)
            Slider(
                value = hsv[1], valueRange = 0f..1f,
                onValueChange = { onChange(s.copy(bg = android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], it, hsv[2])))) }
            )
            Text("Яркость", fontSize = 13.sp)
            Slider(
                value = hsv[2], valueRange = 0f..1f,
                onValueChange = { onChange(s.copy(bg = android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], hsv[1], it)))) }
            )
        }
        Spacer(Modifier.height(12.dp))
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
fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        GlassButton("−", fontSize = 18.sp) { if (value > range.first) onChange(value - 1) }
        Text("$value", Modifier.padding(horizontal = 16.dp), fontWeight = FontWeight.Bold)
        GlassButton("+", fontSize = 18.sp) { if (value < range.last) onChange(value + 1) }
    }
}
