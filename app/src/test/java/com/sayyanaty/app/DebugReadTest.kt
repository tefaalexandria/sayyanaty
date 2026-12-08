package com.sayyanaty.app

import com.sayyanaty.app.data.Xlsx
import org.junit.Test
import java.io.File

class DebugReadTest {
    @Test
    fun dumpDeliveredFile() {
        val f = File("src/test/resources/sunny-v2.xlsx")
        val sheets = f.inputStream().use { Xlsx.readSheets(it) }
        println("SHEETS=" + sheets.map { it.first })
        for ((name, rows) in sheets) {
            println("SHEET $name rows=${rows.size}")
            for (r in rows.take(5)) println("   " + r.joinToString(" | "))
        }
    }
}
