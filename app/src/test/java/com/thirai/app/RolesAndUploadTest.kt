package com.thirai.app

import com.thirai.app.auth.Idle
import com.thirai.app.auth.Pin
import com.thirai.app.auth.PinLock
import com.thirai.app.data.*
import com.thirai.app.safety.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class RolesAndUploadTest {
    private val cat = DrugCatalog.fromJson(File("src/main/assets/drugs.json").readText())

    @Test fun templatesReadTheSameAsTheDemo() {
        for (f in listOf("prescription_template.xlsx", "prescription_template.csv")) {
            val rows = SheetReader.read(f, File("src/main/assets/$f").readBytes())
            assertEquals(f, 4, rows.size)
            val lines = DualRead.merge(rows, rows, cat)
            assertEquals(f, listOf("glimepiride_1", "telmisartan_40", "metoprolol_25", "vitamin_d3_60000"), lines.map { it.drug?.id })
            assertTrue(f, lines.all { it.flags.isEmpty() })
            assertEquals(Freq.WEEKLY, lines[3].freq); assertEquals(7, lines[3].weekday)
        }
    }

    @Test fun patternGivesOneLinePerTimeAndBlankFoodStaysAmber() {
        val rows = SheetReader.toReads(SheetReader.csvRows("Medicine,Dose,Timing,Food,Days\n\"T. Metformin 500\",1,1-0-1,,30\n"))
        assertEquals(listOf(Slot.MORNING, Slot.NIGHT), rows.map { it.slot })
        assertTrue(rows.all { it.freq == Freq.DAILY && it.meal == null })
        val lines = DualRead.merge(rows, rows, cat)
        assertEquals(2, lines.size)
        assertTrue(lines.all { it.flags[Field.MEAL]?.flag == Flag.AMBER })
    }

    @Test fun unreadableCellsAreRedAndUnknownMedicineIsRed() {
        val rows = SheetReader.toReads(SheetReader.csvRows("Medicine;Dose;Timing;Food;Frequency;Days\nT. Xyzabc 10;lots;1-0-1;after;daily;30\nT. Telma 40;1;sometimes;after;daily;30\n"))
        val lines = DualRead.merge(rows, rows, cat)
        assertEquals(Flag.RED, lines.first { it.rxText.startsWith("T. Xyz") }.flags[Field.DRUG]!!.flag)
        assertEquals(Flag.RED, lines.first { it.rxText.startsWith("T. Xyz") }.flags[Field.COUNT]!!.flag)
        assertEquals(Flag.RED, lines.first { it.rxText == "T. Telma 40" }.flags[Field.SLOT]!!.flag)
    }

    @Test fun pinHashAndLockout() {
        val salt = Pin.newSalt()
        val h = Pin.hash("4321", salt)
        assertTrue(Pin.matches("4321", salt, h)); assertFalse(Pin.matches("4322", salt, h))
        assertNotEquals(h, Pin.hash("4321", Pin.newSalt()))
        assertFalse(Pin.isValid("123")); assertFalse(Pin.isValid("1234567")); assertFalse(Pin.isValid("12a4"))
        var lock = PinLock()
        repeat(4) { lock = lock.failed(1000) }
        assertFalse(lock.locked(1000))
        lock = lock.failed(1000)
        assertTrue(lock.locked(1000)); assertTrue(lock.locked(30_999)); assertFalse(lock.locked(31_000))
        assertFalse(Idle.expired(0, 10_000_000)); assertTrue(Idle.expired(1, 1 + Idle.TIMEOUT_MS))
    }

    @Test fun migrationMatchesTheExportedSchema() {
        val v2 = File("schemas/com.thirai.app.data.ThiraiDb/2.json")
        if (!v2.exists()) return
        val json = org.json.JSONObject(v2.readText()).getJSONObject("database").getJSONArray("entities")
        val account = (0 until json.length()).map { json.getJSONObject(it) }.first { it.getString("tableName") == "account" }
        assertEquals(account.getString("createSql").replace("\${TABLE_NAME}", "account"), Migrations.V1_TO_V2[0])
    }

    @Test fun versionThreeAddsLanguageAndVoiceNoteWithDefaults() {
        val v3 = File("schemas/com.thirai.app.data.ThiraiDb/3.json")
        if (!v3.exists()) return
        val json = org.json.JSONObject(v3.readText()).getJSONObject("database").getJSONArray("entities")
        fun column(table: String, name: String) = (0 until json.length()).map { json.getJSONObject(it) }.first { it.getString("tableName") == table }
            .getJSONArray("fields").let { f -> (0 until f.length()).map { f.getJSONObject(it) }.first { it.getString("columnName") == name } }
        assertEquals("'ta'", column("patient", "language").getString("defaultValue"))
        assertEquals("''", column("dose", "voiceNote").getString("defaultValue"))
        assertTrue(Migrations.V2_TO_V3[0].endsWith("DEFAULT 'ta'"))
        assertTrue(Migrations.V2_TO_V3[1].endsWith("DEFAULT ''"))
        assertTrue(Migrations.ALL.size >= 2)
    }
}
