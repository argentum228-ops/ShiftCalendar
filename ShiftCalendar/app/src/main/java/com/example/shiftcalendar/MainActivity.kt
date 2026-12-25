package com.example.shiftcalendar

import android.app.Activity
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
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
private val DAY_COLOR = Color(0xFFFFB03B)
private val DAY_INK = Color(0xFF3B2300)
private val NIGHT_COLOR = Color(0xFF14224F)
private val NIGHT_INK = Color(0xFFFFF1C2)
// Полированное металлическое золото
private val GOLD = Brush.linearGradient(
    0.00f to Color(0xFF8C6A12),
    0.22f to Color(0xFFFFF1A8),
    0.42f to Color(0xFFC9980F),
    0.58f to Color(0xFFFFFBE0),
    0.76f to Color(0xFFB8860B),
    0.90f to Color(0xFFF2D55C),
    1.00f to Color(0xFF7A5A0C)
)

/** Нерабочие праздничные дни Беларуси: фиксированные даты + Радуница. */
fun isHoliday(d: LocalDate): Boolean {
    val md = d.monthValue * 100 + d.dayOfMonth
    if (md in intArrayOf(101, 102, 107, 308, 501, 509, 703, 1107, 1225)) return true
    return d == radunitsa(d.year)
}

/** Радуница: 9 дней после православной Пасхи (алгоритм Мееуса, юлианский календарь + 13 дней). */
fun radunitsa(y: Int): LocalDate {
    val a = y % 4
    val b = y % 7
    val c = y % 19
    val d = (19 * c + 15) % 30
    val e = (2 * a + 4 * b - d + 34) % 7
    val t = d + e + 114
    return LocalDate.of(y, t / 31, t % 31 + 1).plusDays(22)
}

private val MONTHS = listOf(
    "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
    "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
)
private val WEEKDAYS = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
private val PRESETS = listOf(
    0xFFB8C4E0, 0xFFF6C9A8, 0xFFC8E6C9, 0xFFE1BEE7,
    0xFFFFF3C4, 0xFF607D8B, 0xFF263859, 0xFF121212
)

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
    val ctx = LocalContext.current
    val ui = remember { ctx.getSharedPreferences("shift_ui", Context.MODE_PRIVATE) }
    var onboarded by remember { mutableStateOf(ui.getBoolean("onboarded", false)) }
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
    val change: (Settings) -> Unit = { s = it; store.save(it) }
    CompositionLocalProvider(LocalContentColor provides INK) {
        Box(Modifier.fillMaxSize().background(bg)) {
            if (!onboarded) {
                OnboardingScreen(s, change, ym, { ym = it }) { start ->
                    change(s.copy(startEpochDay = start.toEpochDay(), firstShift = 1))
                    ui.edit().putBoolean("onboarded", true).apply()
                    ym = YearMonth.from(start)
                    onboarded = true
                }
            } else if (showSettings) {
                SettingsScreen(s, change, onBack = { showSettings = false }, onRedo = {
                    ui.edit().putBoolean("onboarded", false).apply()
                    showSettings = false
                    onboarded = false
                })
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
    ) { Text(text, fontSize = fontSize, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center) }
}

@Composable
fun CalendarScreen(s: Settings, ym: YearMonth, onYm: (YearMonth) -> Unit, onSettings: () -> Unit) {
    CalendarFrame("Календарь смен", ym, onYm, { s.cellFor(it) }, null) {
        Spacer(Modifier.height(8.dp))
        GlassButton("Настройки", Modifier.fillMaxWidth(), onClick = onSettings)
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun CalendarFrame(
    title: String,
    ym: YearMonth,
    onYm: (YearMonth) -> Unit,
    cellOf: (LocalDate) -> Cell,
    onDayClick: ((LocalDate) -> Unit)?,
    bottom: @Composable ColumnScope.() -> Unit
) {
    var showPicker by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = 36.dp)) {
        Column(
            Modifier.weight(1f)
                .pointerInput(ym) {
                    var total = 0f
                    var fired = false
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f; fired = false },
                        onDragCancel = { total = 0f },
                        onDragEnd = { total = 0f },
                        onHorizontalDrag = { change, dx ->
                            total += dx
                            if (!fired && (total > 40f || total < -40f)) {
                                fired = true
                                change.consume()
                                if (total < 0f) onYm(ym.plusMonths(1)) else onYm(ym.minusMonths(1))
                            }
                        }
                    )
                }
                .verticalScroll(rememberScrollState())
        ) {
            Box(Modifier.fillMaxWidth().glass().padding(vertical = 12.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().glass().padding(vertical = 6.dp)) {
                WEEKDAYS.forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))
            AnimatedContent(
                targetState = ym,
                modifier = Modifier.clipToBounds(),
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(tween(220)) { w -> dir * w } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220)) { w -> -dir * w } + fadeOut(tween(150)))
                },
                label = "month"
            ) { m -> MonthGrid(m, cellOf, onDayClick) }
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
        bottom()
    }

    if (showPicker) {
        MonthPicker(ym, onPick = { onYm(it); showPicker = false }, onDismiss = { showPicker = false })
    }
}

@Composable
fun MonthGrid(ym: YearMonth, cellOf: (LocalDate) -> Cell, onDayClick: ((LocalDate) -> Unit)?) {
    val today = LocalDate.now()
    val gridStart = ym.atDay(1).minusDays((ym.atDay(1).dayOfWeek.value - 1).toLong())
    Column(Modifier.fillMaxWidth()) {
        for (r in 0 until 6) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0..6) {
                    val date = gridStart.plusDays((r * 7 + c).toLong())
                    val click: (() -> Unit)? = if (onDayClick == null) null else ({ onDayClick(date) })
                    DayCell(date.dayOfMonth, cellOf(date), date == today, date.month == ym.month, click, isHoliday(date))
                }
            }
        }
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
fun RowScope.DayCell(
    day: Int,
    cell: Cell,
    isToday: Boolean,
    inMonth: Boolean,
    onClick: (() -> Unit)? = null,
    holiday: Boolean = false
) {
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
    val base = Modifier.weight(1f).aspectRatio(1f).padding(2.dp)
        .alpha(if (inMonth) 1f else 0.4f)
        .clip(shape).background(bg)
        .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
        .then(if (holiday) Modifier.border(3.5.dp, GOLD, shape) else Modifier)
        .then(
            if (isToday && inMonth) {
                if (holiday) Modifier.padding(4.5.dp).border(1.5.dp, Color.Black, shape)
                else Modifier.border(2.dp, Color.Black, shape)
            } else Modifier
        )
    if (holiday) {
        Box(base) {
            Text(
                day.toString(), Modifier.align(Alignment.TopCenter).padding(top = 2.dp),
                color = ink, fontWeight = FontWeight.Bold, fontSize = 13.sp
            )
            Text("\uD83C\uDF89", Modifier.align(Alignment.Center), fontSize = 16.sp)
            when (cell) {
                Cell.DAY -> SunIcon(11.dp, ink, Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp))
                Cell.NIGHT -> MoonIcon(11.dp, ink, Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp))
                Cell.OFF -> {}
            }
        }
    } else {
        Column(
            base,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchemePicker(s: Settings, onChange: (Settings) -> Unit) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TypePicker(s: Settings, onChange: (Settings) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ShiftType.values().forEach { t ->
            FilterChip(selected = s.type == t, onClick = { onChange(s.copy(type = t)) }, label = { Text(t.title) })
        }
    }
    val hint = when (s.type) {
        ShiftType.DAY -> "Все рабочие смены дневные"
        ShiftType.NIGHT -> "Все рабочие смены ночные"
        ShiftType.DAY_NIGHT -> "Рабочие дни чередуются: день, ночь, день…"
        ShiftType.NIGHT_NIGHT -> "Все рабочие смены ночные"
        ShiftType.DAY_DAY -> "Все рабочие смены дневные"
    }
    Text(hint, fontSize = 13.sp, color = HINT, modifier = Modifier.padding(top = 6.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPicker(bg: Int, onBg: (Int) -> Unit) {
    val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(bg, it) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PRESETS.forEach { p ->
            val c = Color(p)
            val selected = bg == c.toArgb()
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(c)
                    .border(if (selected) 3.dp else 1.dp, if (selected) Color.Black else Color.White, CircleShape)
                    .clickable { onBg(c.toArgb()) }
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Text("Оттенок", fontSize = 13.sp)
    Slider(value = hsv[0], valueRange = 0f..360f,
        onValueChange = { onBg(android.graphics.Color.HSVToColor(floatArrayOf(it, hsv[1], hsv[2]))) })
    Text("Насыщенность", fontSize = 13.sp)
    Slider(value = hsv[1], valueRange = 0f..1f,
        onValueChange = { onBg(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], it, hsv[2]))) })
    Text("Яркость", fontSize = 13.sp)
    Slider(value = hsv[2], valueRange = 0f..1f,
        onValueChange = { onBg(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], hsv[1], it))) })
}

@Composable
fun ThemePreview() {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp).clip(shape)
            .background(Color.Black.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.5f), shape).padding(10.dp)
    ) {
        Box(Modifier.fillMaxWidth().glass().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text("Календарь смен", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf(Cell.DAY, Cell.DAY, Cell.OFF, Cell.OFF, Cell.NIGHT, Cell.NIGHT, Cell.OFF)
                .forEachIndexed { i, c -> DayCell(i + 1, c, false, true) }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassButton("‹", fontSize = 18.sp) {}
            Box(Modifier.weight(1f).glass().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text("Декабрь 2026", fontWeight = FontWeight.Bold)
            }
            GlassButton("›", fontSize = 18.sp) {}
        }
    }
}

@Composable
fun StepScaffold(
    step: Int,
    total: Int,
    title: String,
    onBack: (() -> Unit)?,
    onNext: () -> Unit,
    pinned: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = 36.dp)) {
        Column(Modifier.fillMaxWidth().glass().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0 until total) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (i == step) INK else INK.copy(alpha = 0.25f)))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
        if (pinned != null) pinned()
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { content() }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onBack != null) GlassButton("Назад", Modifier.weight(1f), onClick = onBack)
            GlassButton("Далее", Modifier.weight(1f), onClick = onNext)
        }
    }
}

@Composable
fun OnboardingScreen(
    s: Settings,
    onChange: (Settings) -> Unit,
    ym: YearMonth,
    onYm: (YearMonth) -> Unit,
    onFinish: (LocalDate) -> Unit
) {
    var step by remember { mutableStateOf(0) }
    val picked = remember { mutableStateListOf<LocalDate>() }
    val need = s.blocks()[0]

    when (step) {
        0 -> StepScaffold(0, 4, "Выбери цвет темы", null, { step = 1 }, pinned = { ThemePreview() }) {
            GlassSection("Цвет фона") { ColorPicker(s.bg) { onChange(s.copy(bg = it)) } }
        }
        1 -> StepScaffold(1, 4, "Твой график", { step = 0 }, { step = 2 }) {
            GlassSection("Схема работы") { SchemePicker(s, onChange) }
            Text(
                "Дальше нужно будет отметить $need ${if (need == 1) "рабочий день" else "рабочих дня"} подряд",
                fontSize = 13.sp, color = HINT, modifier = Modifier.padding(top = 10.dp, start = 4.dp)
            )
        }
        2 -> StepScaffold(2, 4, "Тип смен", { step = 1 }, { picked.clear(); step = 3 }) {
            GlassSection("Как ты работаешь") { TypePicker(s, onChange) }
        }
        else -> {
            val cellOf: (LocalDate) -> Cell = { d ->
                val idx = picked.sorted().indexOf(d)
                if (idx < 0) Cell.OFF
                else if (s.type.pattern[idx % s.type.pattern.size]) Cell.DAY else Cell.NIGHT
            }
            CalendarFrame(
                "Отметь первые рабочие смены: ${picked.size} из $need", ym, onYm, cellOf,
                onDayClick = { d ->
                    if (d in picked) picked.remove(d) else if (picked.size < need) picked.add(d)
                }
            ) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton("Назад", Modifier.weight(1f)) { picked.clear(); step = 2 }
                    GlassButton(if (picked.size == need) "Готово" else "Отметь смены", Modifier.weight(1f)) {
                        if (picked.size == need) picked.minOrNull()?.let { onFinish(it) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(s: Settings, onChange: (Settings) -> Unit, onBack: () -> Unit, onRedo: () -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    val maxFirst = s.blocks()[0]
    val dateText = LocalDate.ofEpochDay(s.startEpochDay)
        .format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru")))

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = 36.dp)) {
        Row(Modifier.fillMaxWidth().glass().padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Настройки", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            GlassButton("Готово", onClick = onBack)
        }

        GlassSection("График") { SchemePicker(s, onChange) }
        GlassSection("Дата старта цикла") { GlassButton(dateText) { showPicker = true } }
        GlassSection("Какая по счёту смена в эту дату") {
            Stepper("Номер смены", s.firstShift.coerceIn(1, maxFirst), 1..maxFirst) { onChange(s.copy(firstShift = it)) }
        }
        GlassSection("Тип смен") { TypePicker(s, onChange) }
        GlassSection("Цвет фона") { ColorPicker(s.bg) { onChange(s.copy(bg = it)) } }
        GlassSection("Первичная настройка") {
            GlassButton("Пройти настройку заново", Modifier.fillMaxWidth(), onClick = onRedo)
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
