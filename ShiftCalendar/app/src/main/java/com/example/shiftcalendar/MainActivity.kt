package com.example.shiftcalendar

import android.app.Activity
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.toMutableStateList
import kotlinx.coroutines.delay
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
import androidx.compose.ui.draw.blur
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
private val LocalToday = compositionLocalOf { LocalDate.now() }
private val LocalDaysOff = compositionLocalOf { emptySet<Long>() }
private val YM_SAVER = Saver<YearMonth, String>(save = { it.toString() }, restore = { YearMonth.parse(it) })

private fun colorOf(s: Shift) = when (s) {
    Shift.DAY -> DAY_COLOR
    Shift.NIGHT, Shift.NIGHT8 -> NIGHT_COLOR
    Shift.MORNING -> Color(0xFFFFE066)
    Shift.EVENING -> Color(0xFF7E57C2)
    Shift.FULL -> Color(0xFFC62828)
    Shift.OFF -> Color.White.copy(alpha = 0.35f)
}

private fun inkOf(s: Shift) = when (s) {
    Shift.DAY, Shift.MORNING -> DAY_INK
    Shift.NIGHT, Shift.NIGHT8 -> NIGHT_INK
    Shift.EVENING, Shift.FULL -> Color.White
    Shift.OFF -> INK.copy(alpha = 0.7f)
}

/** Обводка «сегодня»: свой контрастный цвет для каждого фона ячейки. */
private fun todayRing(s: Shift): Pair<Color, Color> = when (s) {
    Shift.DAY, Shift.MORNING -> Color(0xFFD50000) to Color.White
    Shift.NIGHT, Shift.NIGHT8 -> Color(0xFF00E5FF) to Color.White
    Shift.EVENING -> Color(0xFFC6FF00) to Color.Black
    Shift.FULL -> Color.White to Color.Black
    Shift.OFF -> Color(0xFF6200EA) to Color.White
}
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
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var ym by rememberSaveable(stateSaver = YM_SAVER) { mutableStateOf(YearMonth.now()) }
    var today by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(Unit) { while (true) { today = LocalDate.now(); delay(15_000) } }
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
    BackHandler(enabled = onboarded && showSettings) { showSettings = false }
    var daysOff by remember {
        mutableStateOf(ui.getStringSet("daysOff", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet())
    }
    val toggleDayOff: (LocalDate) -> Unit = { d ->
        val key = d.toEpochDay()
        daysOff = if (key in daysOff) daysOff - key
        else if (s.cellFor(d) != Shift.OFF) daysOff + key
        else daysOff
        ui.edit().putStringSet("daysOff", daysOff.map { it.toString() }.toSet()).apply()
    }
    // для какого графика уже отмечены смены
    var pickedFor by remember {
        mutableStateOf(ui.getString("pickedFor", null)
            ?: signature(s).also { ui.edit().putString("pickedFor", it).apply() })
    }
    val finish: (LocalDate) -> Unit = { start ->
        change(s.copy(startEpochDay = start.toEpochDay(), firstShift = 1))
        pickedFor = signature(s)
        ui.edit().putBoolean("onboarded", true).putString("pickedFor", pickedFor).apply()
        ym = YearMonth.from(start)
        onboarded = true
    }
    CompositionLocalProvider(LocalContentColor provides INK, LocalToday provides today,
        LocalDaysOff provides if (onboarded) daysOff else emptySet()) {
        Box(Modifier.fillMaxSize().background(bg)) {
            if (!onboarded) {
                OnboardingScreen(s, change, ym, { ym = it }, onFinish = finish)
            } else if (showSettings) {
                SettingsScreen(s, change, onBack = { showSettings = false }, onRedo = {
                    ui.edit().putBoolean("onboarded", false).apply()
                    showSettings = false
                    onboarded = false
                })
            } else if (s.scheme != "5/2" && signature(s) != pickedFor) {
                // график сменили — нужно заново отметить смены
                OnboardingScreen(s, change, ym, { ym = it }, pickOnly = true,
                    onCancel = { showSettings = true }, onFinish = finish)
            } else {
                CalendarScreen(s, ym, { ym = it }, toggleDayOff) { showSettings = true }
            }
        }
    }
}

private fun signature(s: Settings) =
    "${s.scheme}|${s.type.name}|${if (s.scheme == "custom") s.custom else ""}"

@Composable
fun GlassButton(text: String, modifier: Modifier = Modifier, fontSize: TextUnit = 16.sp, onClick: () -> Unit) {
    Box(
        modifier.glass().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, fontSize = fontSize, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center) }
}

@Composable
fun CalendarScreen(
    s: Settings,
    ym: YearMonth,
    onYm: (YearMonth) -> Unit,
    onDayOff: (LocalDate) -> Unit,
    onSettings: () -> Unit
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = picking) { picking = false }
    // выходной ставится одним нажатием на смену, повторно так же снимается
    val pick: ((LocalDate) -> Unit)? = if (!picking) null else ({ d: LocalDate ->
        if (s.cellFor(d) != Shift.OFF) {
            onDayOff(d)
            picking = false
        }
    })
    CalendarFrame(
        "Календарь смен", ym, onYm, { s.cellFor(it) }, pick,
        s, s.cycle().filter { it != Shift.OFF }.distinct(),
        blurred = picking,
        onCancel = { picking = false },
        stats = { if (s.scheme == "2/2") HoursStats(s, ym) }
    ) {
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton("Выбрать выходной", Modifier.weight(1f), fontSize = 14.sp) { picking = true }
            GlassButton("Настройки", Modifier.weight(1f), fontSize = 14.sp, onClick = onSettings)
        }
    }
}

/** Длительность смены по строке вида "08:00–20:00". */
fun shiftHours(time: String, fallback: String): Double {
    fun parse(text: String): Double? {
        val marks = Regex("(\\d{1,2}):(\\d{2})").findAll(text).toList()
        if (marks.size != 2) return null
        val (start, end) = marks.map { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
        var minutes = end - start
        if (minutes <= 0) minutes += 1440
        return minutes / 60.0
    }
    return parse(time) ?: parse(fallback) ?: 0.0
}

@Composable
fun HoursStats(s: Settings, ym: YearMonth) {
    val today = LocalToday.current
    val daysOff = LocalDaysOff.current
    // первое число: отработано по сегодня, второе: всего по графику
    fun count(from: LocalDate, to: LocalDate): Pair<Double, Double> {
        var worked = 0.0
        var planned = 0.0
        var d = from
        while (!d.isAfter(to)) {
            val shift = s.cellFor(d)
            if (shift != Shift.OFF && d.toEpochDay() !in daysOff) {
                val hours = shiftHours(s.timeOf(shift), shift.time)
                planned += hours
                if (!d.isAfter(today)) worked += hours
            }
            d = d.plusDays(1)
        }
        return worked to planned
    }
    val month = remember(s, ym, today, daysOff) { count(ym.atDay(1), ym.atEndOfMonth()) }
    val year = remember(s, ym.year, today, daysOff) {
        count(LocalDate.of(ym.year, 1, 1), LocalDate.of(ym.year, 12, 31))
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatBlock("За ${MONTHS[ym.monthValue - 1].lowercase()}", month, Modifier.weight(1f))
        StatBlock("За ${ym.year} год", year, Modifier.weight(1f))
    }
}

@Composable
fun StatBlock(title: String, hours: Pair<Double, Double>, modifier: Modifier = Modifier) {
    fun format(v: Double) =
        if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale("ru"), "%.1f", v)
    Column(modifier.glass().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 13.sp)
        Text("${format(hours.first)} ч", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("отработано из ${format(hours.second)} ч", fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun CalendarFrame(
    title: String,
    ym: YearMonth,
    onYm: (YearMonth) -> Unit,
    cellOf: (LocalDate) -> Shift,
    onDayClick: ((LocalDate) -> Unit)?,
    s: Settings,
    legend: List<Shift>,
    blurred: Boolean = false,
    onCancel: () -> Unit = {},
    stats: @Composable () -> Unit = {},
    bottom: @Composable ColumnScope.() -> Unit
) {
    var showPicker by remember { mutableStateOf(false) }
    // всё, кроме календаря, размывается в режиме выбора выходного
    val soft = if (blurred) Modifier.blur(10.dp).alpha(0.45f) else Modifier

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
            Box(soft.fillMaxWidth().glass().padding(vertical = 12.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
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
            if (legend.isNotEmpty()) {
                Column(soft.fillMaxWidth().padding(top = 8.dp).glass().padding(10.dp)) {
                    legend.forEach {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(colorOf(it)))
                            Text("  ${it.title}: ${s.timeOf(it)}", fontSize = 13.sp)
                        }
                    }
                }
            }
            Box(soft) { stats() }
        }
        Box {
            Column(soft) {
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
            if (blurred) Box(Modifier.matchParentSize().clickable { onCancel() })
        }
    }

    if (showPicker) {
        MonthPicker(ym, onPick = { onYm(it); showPicker = false }, onDismiss = { showPicker = false })
    }
}

@Composable
fun MonthGrid(ym: YearMonth, cellOf: (LocalDate) -> Shift, onDayClick: ((LocalDate) -> Unit)?) {
    val today = LocalToday.current
    val daysOff = LocalDaysOff.current
    val gridStart = ym.atDay(1).minusDays((ym.atDay(1).dayOfWeek.value - 1).toLong())
    Column(Modifier.fillMaxWidth()) {
        // только те недели, в которых есть дни этого месяца
        val rows = (ym.atDay(1).dayOfWeek.value - 1 + ym.lengthOfMonth() + 6) / 7
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0..6) {
                    val date = gridStart.plusDays((r * 7 + c).toLong())
                    val click: (() -> Unit)? = if (onDayClick == null) null else ({ onDayClick(date) })
                    DayCell(date.dayOfMonth, cellOf(date), date == today, date.month == ym.month, click, isHoliday(date), date.toEpochDay() in daysOff)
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
    cell: Shift,
    isToday: Boolean,
    inMonth: Boolean,
    onClick: (() -> Unit)? = null,
    holiday: Boolean = false,
    bed: Boolean = false
) {
    // взятый выходной выглядит как выходной с золотой рамкой
    val cell = if (bed) Shift.OFF else cell
    val emoji = if (bed) "\uD83D\uDECF\uFE0F" else "\uD83C\uDF89"
    val holiday = holiday || bed
    val shape = RoundedCornerShape(10.dp)
    val ink = inkOf(cell)
    Box(
        Modifier.weight(1f).aspectRatio(1f).padding(2.dp)
            .alpha(if (inMonth) 1f else 0.4f)
            .clip(shape).background(colorOf(cell))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
    ) {
        val current = isToday && inMonth
        val both = current && holiday
        if (holiday) {
            Box(
                Modifier.matchParentSize().padding(if (both) 3.dp else 0.dp)
                    .border(if (both) 3.dp else 3.5.dp, GOLD, RoundedCornerShape(if (both) 7.dp else 10.dp))
            )
        }
        if (current) {
            val (outer, inner) = todayRing(cell)
            Box(Modifier.matchParentSize().border(3.dp, outer, shape))
            if (!holiday) Box(Modifier.matchParentSize().padding(3.dp).border(1.dp, inner, RoundedCornerShape(7.dp)))
        }
        val numberPlace = if (holiday) Modifier.align(Alignment.TopCenter).padding(top = if (both) 7.dp else 3.dp)
        else if (cell == Shift.OFF) Modifier.align(Alignment.Center)
        else Modifier.align(Alignment.TopCenter).padding(top = 7.dp)
        Text(
            day.toString(), numberPlace, color = ink, fontWeight = FontWeight.Bold,
            fontSize = if (both) 11.sp else if (holiday) 12.sp else 15.sp,
            lineHeight = if (holiday) 13.sp else 18.sp
        )
        if (holiday) Text(emoji, Modifier.align(Alignment.Center), fontSize = if (both) 11.sp else 15.sp)
        ShiftIcon(
            cell, if (both) 9.dp else if (holiday) 11.dp else 14.dp, ink,
            Modifier.align(Alignment.BottomCenter).padding(bottom = if (both) 8.dp else if (holiday) 4.dp else 7.dp)
        )
    }
}

@Composable
fun ShiftIcon(shift: Shift, size: Dp, color: Color, modifier: Modifier = Modifier) {
    when (shift) {
        Shift.DAY -> SunIcon(size, color, modifier)
        Shift.NIGHT, Shift.NIGHT8 -> MoonIcon(size, color, modifier)
        Shift.MORNING -> Text("У", modifier, color = color, fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold)
        Shift.EVENING -> Text("В", modifier, color = color, fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold)
        Shift.FULL -> Text("24", modifier, color = color, fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold)
        Shift.OFF -> {}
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
        PRESETS_WORK.forEach { p ->
            FilterChip(
                selected = s.scheme == p.id,
                onClick = { onChange(s.copy(scheme = p.id, firstShift = 1)) },
                label = { Text(p.title) }
            )
        }
    }
    if (s.scheme == "custom") {
        val list = parseBlocks(s.custom)
        fun set(new: List<Pair<Shift, Int>>) = onChange(s.copy(custom = formatBlocks(new), firstShift = 1))
        Text("Цикл повторяется по порядку", fontSize = 13.sp, color = HINT)
        list.forEachIndexed { i, (shift, n) ->
            var open by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    GlassButton(shift.title, fontSize = 14.sp) { open = true }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        Shift.values().forEach { option ->
                            DropdownMenuItem(
                                text = { Text("${option.title} ${s.timeOf(option)}") },
                                onClick = { set(list.toMutableList().also { it[i] = option to n }); open = false }
                            )
                        }
                    }
                }
                GlassButton("−") { if (n > 1) set(list.toMutableList().also { it[i] = shift to n - 1 }) }
                Text("$n дн.", Modifier.padding(horizontal = 6.dp))
                GlassButton("+") { if (n < 31) set(list.toMutableList().also { it[i] = shift to n + 1 }) }
                TextButton(onClick = { if (list.size > 1) set(list.filterIndexed { k, _ -> k != i }) }) { Text("✕") }
            }
            Spacer(Modifier.height(4.dp))
        }
        GlassButton("+ Добавить блок", Modifier.fillMaxWidth()) { set(list + (Shift.DAY to 1)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TypePicker(s: Settings, onChange: (Settings) -> Unit) {
    if (s.scheme == "5/2") {
        Text("Пятидневка: только дневные смены, Пн–Пт", fontSize = 13.sp, color = HINT)
        return
    }
    if (!s.usesType) {
        Text("Типы смен уже заданы в выбранном графике", fontSize = 13.sp, color = HINT)
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ShiftType.values().forEach { t ->
            FilterChip(selected = s.type == t, onClick = { onChange(s.copy(type = t, firstShift = 1)) }, label = { Text(t.title) })
        }
    }
    Text(s.type.hint, fontSize = 13.sp, color = HINT, modifier = Modifier.padding(top = 6.dp))
}

@Composable
fun TimeEditor(s: Settings, onChange: (Settings) -> Unit) {
    s.cycle().filter { it != Shift.OFF }.distinct().forEach { shift ->
        OutlinedTextField(
            value = s.timeOf(shift),
            onValueChange = { onChange(s.copy(times = s.times + (shift to it))) },
            label = { Text(shift.title) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPicker(bg: Int, onBg: (Int) -> Unit) {
    fun toHsv(color: Int) = FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }
    var hsv by remember { mutableStateOf(toHsv(bg)) }
    fun move(index: Int, value: Float) {
        val next = hsv.copyOf()
        next[index] = value
        hsv = next
        onBg(android.graphics.Color.HSVToColor(next))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PRESETS.forEach { p ->
            val c = Color(p)
            val selected = bg == c.toArgb()
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(c)
                    .border(if (selected) 3.dp else 1.dp, if (selected) Color.Black else Color.White, CircleShape)
                    .clickable { hsv = toHsv(c.toArgb()); onBg(c.toArgb()) }
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Text("Оттенок", fontSize = 13.sp)
    Slider(value = hsv[0], valueRange = 0f..359f, onValueChange = { move(0, it) })
    Text("Насыщенность", fontSize = 13.sp)
    Slider(value = hsv[1], valueRange = 0f..1f, onValueChange = { move(1, it) })
    Text("Яркость", fontSize = 13.sp)
    Slider(value = hsv[2], valueRange = 0f..1f, onValueChange = { move(2, it) })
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
            listOf(Shift.DAY, Shift.DAY, Shift.OFF, Shift.OFF, Shift.NIGHT, Shift.NIGHT, Shift.OFF)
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
    nextText: String = "Далее",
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
            GlassButton(nextText, Modifier.weight(1f), onClick = onNext)
        }
    }
}

@Composable
fun OnboardingScreen(
    s: Settings,
    onChange: (Settings) -> Unit,
    ym: YearMonth,
    onYm: (YearMonth) -> Unit,
    pickOnly: Boolean = false,
    onCancel: () -> Unit = {},
    onFinish: (LocalDate) -> Unit
) {
    var step by rememberSaveable { mutableStateOf(if (pickOnly) 2 else 0) }
    val picked = rememberSaveable(saver = listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<LocalDate>, Long>(
        save = { list -> list.map { it.toEpochDay() } },
        restore = { saved -> saved.map { LocalDate.ofEpochDay(it) }.toMutableStateList() }
    )) { mutableStateListOf<LocalDate>() }
    val need = s.firstRun()
    BackHandler(enabled = step > 0) {
        if (step == 3) { picked.clear(); step = 2 }
        else if (pickOnly) onCancel()
        else step -= 1
    }

    when (step) {
        0 -> StepScaffold(0, 4, "Выбери цвет темы", null, { step = 1 }, pinned = { ThemePreview() }) {
            GlassSection("Цвет фона") { ColorPicker(s.bg) { onChange(s.copy(bg = it)) } }
        }
        1 -> StepScaffold(1, 4, "Твой график", { step = 0 }, { if (need > 0) step = 2 }) {
            GlassSection("Схема работы") { SchemePicker(s, onChange) }
            Text(
                if (s.scheme == "5/2") "Пн–Пт рабочие, Сб–Вс выходные" else "Дальше нужно отметить рабочие дни подряд: $need",
                fontSize = 13.sp, color = HINT, modifier = Modifier.padding(top = 10.dp, start = 4.dp)
            )
        }
        2 -> StepScaffold(2, 4, "Тип смен", { if (pickOnly) onCancel() else step = 1 }, { if (s.scheme == "5/2") onFinish(LocalDate.now()) else { picked.clear(); step = 3 } }) {
            GlassSection("Как ты работаешь") { TypePicker(s, onChange) }
        }
        else -> {
            val cellOf: (LocalDate) -> Shift = { d ->
                val idx = picked.sorted().indexOf(d)
                if (idx < 0) Shift.OFF else s.workShift(idx)
            }
            CalendarFrame(
                "Отметь первые рабочие смены: ${picked.size} из $need", ym, onYm, cellOf,
                onDayClick = { d ->
                    if (d in picked) picked.remove(d) else if (picked.size < need) picked.add(d)
                }, s = s, legend = emptyList()
            ) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton("Назад", Modifier.weight(1f)) {
                        picked.clear(); step = 2
                    }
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
    val dateText = LocalDate.ofEpochDay(s.startEpochDay)
        .format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru")))

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = 36.dp)) {
        Row(Modifier.fillMaxWidth().glass().padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Настройки", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            GlassButton("Готово", onClick = onBack)
        }

        GlassSection("График") { SchemePicker(s, onChange) }
        GlassSection("Дата старта цикла") { GlassButton(dateText) { showPicker = true } }
        GlassSection("Тип смен") { TypePicker(s, onChange) }
        GlassSection("Время смен") { TimeEditor(s, onChange) }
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
                        onChange(s.copy(startEpochDay = d.toEpochDay(), firstShift = 1))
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
