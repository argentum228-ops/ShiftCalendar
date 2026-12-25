package com.example.shiftcalendar

import android.content.Context
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class Shift(val title: String, val time: String) {
    DAY("Дневная", "08:00–20:00"),
    NIGHT("Ночная 12 ч", "20:00–08:00"),
    MORNING("Утренняя", "07:00–15:00"),
    EVENING("Вечерняя", "15:00–24:00"),
    NIGHT8("Ночная 8 ч", "00:00–07:00"),
    FULL("Сутки", "08:00–08:00"),
    OFF("Выходной", "")
}

enum class ShiftType(val title: String, val hint: String) {
    DAY("День", "Все смены дневные"),
    NIGHT("Ночь", "Все смены ночные"),
    DAY_NIGHT("День-Ночь", "Внутри блока: день, ночь, день"),
    BLOCKS("Блоками", "Блок дневных, выходные, блок ночных")
}

/** blocks: рабочие/выходные по очереди. fixed: готовый цикл, тип смен не нужен. */
class Preset(val id: String, val title: String, val blocks: List<Int> = emptyList(), val fixed: String = "")

val PRESETS_WORK = listOf(
    Preset("2/2", "2/2", listOf(2, 2)),
    Preset("2/3", "2/3", listOf(2, 3)),
    Preset("2/2/3", "2/2/3 (10 дней)", listOf(2, 2, 3, 3)),
    Preset("223", "2-2-3 (14 дней)", listOf(2, 2, 3, 2, 2, 3)),
    Preset("3/3", "3/3", listOf(3, 3)),
    Preset("4/4", "4/4", listOf(4, 4)),
    Preset("4/2", "4/2", listOf(4, 2)),
    Preset("5/2", "5/2", listOf(5, 2)),
    Preset("6/1", "6/1", listOf(6, 1)),
    Preset("1/1", "1/1", listOf(1, 1)),
    Preset("24/2", "Сутки через двое", fixed = "FULL:1,OFF:2"),
    Preset("24/3", "Сутки через трое", fixed = "FULL:1,OFF:3"),
    Preset("dnoo", "День-ночь-отсыпной-выходной", fixed = "DAY:1,NIGHT:1,OFF:2"),
    Preset("week2", "2 смены по неделям", fixed = "MORNING:5,OFF:2,EVENING:5,OFF:2"),
    Preset("week3", "3 смены по неделям", fixed = "MORNING:5,OFF:2,EVENING:5,OFF:2,NIGHT8:5,OFF:2"),
    Preset("custom", "Своя")
)

/** "MORNING:5,OFF:2" -> список (смена, дней). */
fun parseBlocks(text: String): List<Pair<Shift, Int>> = text.split(",").mapNotNull { part ->
    val p = part.split(":")
    val shift = Shift.values().firstOrNull { it.name == p[0] }
    val n = p.getOrNull(1)?.toIntOrNull()
    if (shift != null && n != null) shift to n else null
}

fun formatBlocks(list: List<Pair<Shift, Int>>) = list.joinToString(",") { "${it.first.name}:${it.second}" }

data class Settings(
    val scheme: String = "2/2",
    val custom: String = "MORNING:5,OFF:2,EVENING:5,OFF:2",
    val startEpochDay: Long = LocalDate.now().toEpochDay(),
    val firstShift: Int = 1,
    val type: ShiftType = ShiftType.DAY,
    val bg: Int = 0xFFB8C4E0.toInt(),
    val times: Map<Shift, String> = emptyMap()
) {
    private val preset get() = PRESETS_WORK.firstOrNull { it.id == scheme } ?: PRESETS_WORK.first()
    val usesType get() = preset.blocks.isNotEmpty()

    fun timeOf(s: Shift) = times[s] ?: s.time

    fun cycle(): List<Shift> {
        if (!usesType) {
            val text = if (scheme == "custom") custom else preset.fixed
            return parseBlocks(text).flatMap { (s, n) -> List(n) { s } }.ifEmpty { listOf(Shift.OFF) }
        }
        // на пятидневке ночных смен нет
        val type = if (scheme == "5/2") ShiftType.DAY else this.type
        var b = preset.blocks
        // чтобы при чередовании блоками появились ночные
        if (type == ShiftType.BLOCKS && (b.size / 2) % 2 == 1) b = b + b
        return b.flatMapIndexed { i, len ->
            List(len) { j ->
                val night = when (type) {
                    ShiftType.DAY -> false
                    ShiftType.NIGHT -> true
                    ShiftType.DAY_NIGHT -> j % 2 == 1
                    ShiftType.BLOCKS -> (i / 2) % 2 == 1
                }
                if (i % 2 == 1) Shift.OFF else if (night) Shift.NIGHT else Shift.DAY
            }
        }
    }

    fun workCount() = cycle().count { it != Shift.OFF }

    /** Сколько смен подряд в первом рабочем блоке. */
    fun firstRun(): Int = cycle().dropWhile { it == Shift.OFF }.takeWhile { it != Shift.OFF }.size

    /** Позиция в цикле для n-й (с нуля) рабочей смены. */
    private fun indexOfWork(c: List<Shift>, n: Int): Int =
        c.indices.filter { c[it] != Shift.OFF }.getOrElse(n) { 0 }

    fun workShift(n: Int): Shift {
        val c = cycle()
        return c[(indexOfWork(c, 0) + n) % c.size]
    }

    fun cellFor(date: LocalDate): Shift {
        val c = cycle()
        if (scheme == "5/2") {
            // пятидневка всегда начинается с понедельника
            val start = LocalDate.ofEpochDay(startEpochDay)
            val monday = start.minusDays((start.dayOfWeek.value - 1).toLong())
            val days = ChronoUnit.DAYS.between(monday, date)
            return c[Math.floorMod(days, c.size.toLong()).toInt()]
        }
        val anchor = indexOfWork(c, (firstShift - 1).coerceAtLeast(0))
        val diff = ChronoUnit.DAYS.between(LocalDate.ofEpochDay(startEpochDay), date)
        return c[Math.floorMod(diff + anchor, c.size.toLong()).toInt()]
    }
}

class SettingsStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("shift_settings", Context.MODE_PRIVATE)

    fun load(): Settings {
        val d = Settings()
        val oldScheme = sp.getString("scheme", d.scheme) ?: d.scheme
        // перенос старой «своей» схемы и старых типов смен
        val oldType = sp.getString("type", "DAY") ?: "DAY"
        val type = when (oldType) {
            "NIGHT_NIGHT" -> ShiftType.NIGHT
            "DAY_DAY" -> ShiftType.DAY
            else -> ShiftType.values().firstOrNull { it.name == oldType } ?: ShiftType.DAY
        }
        val custom = sp.getString("customCycle", null)
            ?: if (oldScheme == "custom") {
                val s = if (type == ShiftType.NIGHT) "NIGHT" else "DAY"
                "$s:${sp.getInt("customWork", 2)},OFF:${sp.getInt("customOff", 2)}"
            } else d.custom
        val result = Settings(
            scheme = oldScheme,
            custom = custom,
            startEpochDay = sp.getLong("start", d.startEpochDay),
            firstShift = sp.getInt("first", d.firstShift),
            type = type,
            bg = sp.getInt("bg", d.bg),
            times = Shift.values().mapNotNull { s -> sp.getString("time_${s.name}", null)?.let { s to it } }.toMap()
        )
        // дата старта фиксируется сразу, чтобы график не «уезжал»
        if (!sp.contains("start")) save(result)
        return result
    }

    fun save(s: Settings) {
        val e = sp.edit()
            .putString("scheme", s.scheme)
            .putString("customCycle", s.custom)
            .putLong("start", s.startEpochDay)
            .putInt("first", s.firstShift)
            .putString("type", s.type.name)
            .putInt("bg", s.bg)
        s.times.forEach { (k, v) -> e.putString("time_${k.name}", v) }
        e.apply()
    }
}
