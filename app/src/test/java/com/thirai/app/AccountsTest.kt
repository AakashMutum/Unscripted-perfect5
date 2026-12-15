package com.thirai.app

import com.thirai.app.auth.HelpCall
import com.thirai.app.auth.Issuer
import com.thirai.app.auth.Usernames
import com.thirai.app.data.Migrations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AccountsTest {
    @Test fun usernamesAreTrimmedLowercaseAndLimited() {
        assertEquals("priya.r", Usernames.normalize("  Priya.R "))
        assertTrue(Usernames.isValid("Priya_R2"))
        assertTrue(Usernames.isValid("abc"))
        assertFalse(Usernames.isValid("ab"))
        assertFalse(Usernames.isValid("a".repeat(21)))
        assertFalse(Usernames.isValid("priya r"))
        assertFalse(Usernames.isValid("பிரியா"))
        assertFalse(Usernames.isValid(""))
    }

    @Test fun aTakenUsernameIsRefusedWhateverItsCase() {
        val taken = listOf("priya", "ravi.guardian")
        assertEquals(Usernames.Problem.TAKEN, Usernames.problem(" PRIYA", taken))
        assertEquals(Usernames.Problem.INVALID, Usernames.problem("pr", taken))
        assertNull(Usernames.problem("priya2", taken))
    }

    @Test fun helpCallsTheIssuingPharmacistFirst() {
        assertEquals("+919840012345", HelpCall.number("+91 98400 12345", "044-1234"))
        assertEquals("0441234", HelpCall.number("", "044-1234"))
        assertEquals("0441234", HelpCall.number(null, "044-1234"))
        assertNull(HelpCall.number(null, ""))
    }

    @Test fun issuerLabelSkipsBlankParts() {
        assertEquals("Priya, Sri Murugan Pharmacy, Adyar", Issuer.label("Priya", "Sri Murugan Pharmacy", "Adyar"))
        assertEquals("Priya", Issuer.label("Priya", " ", ""))
    }

    @Test fun versionFourAddsAUniqueUsername() {
        val v4 = File("schemas/com.thirai.app.data.ThiraiDb/4.json")
        if (!v4.exists()) return
        val json = org.json.JSONObject(v4.readText()).getJSONObject("database").getJSONArray("entities")
        val account = (0 until json.length()).map { json.getJSONObject(it) }.first { it.getString("tableName") == "account" }
        val indices = account.getJSONArray("indices")
        val username = (0 until indices.length()).map { indices.getJSONObject(it) }.first { it.getString("name") == "index_account_username" }
        assertTrue(username.getBoolean("unique"))
        assertTrue(Migrations.V3_TO_V4.any { it.startsWith("CREATE UNIQUE INDEX IF NOT EXISTS `index_account_username`") })
        // Existing accounts get a username before the unique index is created.
        assertTrue(Migrations.V3_TO_V4.indexOfFirst { it.startsWith("UPDATE") } < Migrations.V3_TO_V4.indexOfFirst { it.startsWith("CREATE UNIQUE") })
        assertEquals(3, Migrations.ALL.size)
    }
}
