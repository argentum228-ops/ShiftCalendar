package com.example.shiftcalendar

import android.content.Context
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class ShiftType(val title: String, val pattern: List<Boolean>) { // true = день
    DAY("День", listOf(true)),
    NIGHT("Ночь", listOf(false)),
    DAY_NIGHT("День-Ночь", listOf(true, false)),
    NIGHT_NIGHT("Ночь-Ночь", listOf(false, false)),
    DAY_DAY("День-День", listOf(true, true))
}

enum class Cell { DAY, NIGHT, OFF }

data class Settings(
    val scheme: String = "2/2",
    val customWork: Int = 2,
    val customOff: Int = 2,
    val startEpochDay: Long = LocalDate.now().toEpochDay(),
    val firstShift: Int = 1,
    val type: ShiftType = ShiftType.DAY,
    val bg: Int = 0xFFB8C4E0.toInt()
) {
    fun blocks(): List<Int> = when (scheme) {
        "2/2" -> listOf(2, 2)
        "2/3" -> listOf(2, 3)
        "2/2/3" -> listOf(2, 2, 3, 3)
        else -> listOf(customWork.coerceAtLeast(1), customOff.coerceAtLeast(1))
    }

    fun cellFor(date: LocalDate): Cell {
        val b = blocks()
        val total = b.sum().toLong()
        val first = firstShift.coerceIn(1, b[0])
        val diff = ChronoUnit.DAYS.between(LocalDate.ofEpochDay(startEpochDay), date)
        var pos = Math.floorMod(diff + first - 1, total).toInt()
        for ((i, len) in b.withIndex()) {
            if (pos < len) {
                if (i % 2 == 1) return Cell.OFF
                val p = type.pattern
                return if (p[pos % p.size]) Cell.DAY else Cell.NIGHT
            }
            pos -= len
        }
        return Cell.OFF
    }
}

class SettingsStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("shift_settings", Context.MODE_PRIVATE)

    fun load(): Settings {
        val d = Settings()
        return Settings(
            scheme = sp.getString("scheme", d.scheme) ?: d.scheme,
            customWork = sp.getInt("customWork", d.customWork),
            customOff = sp.getInt("customOff", d.customOff),
            startEpochDay = sp.getLong("start", d.startEpochDay),
            firstShift = sp.getInt("first", d.firstShift),
            type = runCatching { ShiftType.valueOf(sp.getString("type", "DAY")!!) }
                .getOrDefault(ShiftType.DAY),
            bg = sp.getInt("bg", d.bg)
        )
    }

    fun save(s: Settings) {
        sp.edit()
            .putString("scheme", s.scheme)
            .putInt("customWork", s.customWork)
            .putInt("customOff", s.customOff)
            .putLong("start", s.startEpochDay)
            .putInt("first", s.firstShift)
            .putString("type", s.type.name)
            .putInt("bg", s.bg)
            .apply()
    }
}
