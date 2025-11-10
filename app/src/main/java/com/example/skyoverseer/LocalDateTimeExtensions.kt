package com.example.skyoverseer

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Calendar

fun LocalDateTime.toDisplayString(): String {
    val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

    return if (currentHour == this.hour) {
        "Now"
    } else {
        this.format(
            DateTimeFormatter.ofPattern(
                "h a",
            )
        )
    }
}