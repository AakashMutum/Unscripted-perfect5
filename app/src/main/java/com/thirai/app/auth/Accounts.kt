package com.thirai.app.auth

import android.content.Context
import com.thirai.app.data.Account
import com.thirai.app.data.Actor
import com.thirai.app.data.Role
import com.thirai.app.thirai
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface Created {
    data class Ok(val account: Account) : Created
    data class Refused(val problem: Usernames.Problem) : Created
}

sealed interface SignIn {
    data class Ok(val account: Account) : SignIn
    data class Wrong(val triesLeft: Int) : SignIn
    data class Locked(val waitMs: Long) : SignIn
}

/** Creating accounts and checking PINs. Shared by the login screen and the counter, which creates guardians at Send. */
class Accounts(context: Context) {
    private val app = context.applicationContext
    private val repo get() = app.thirai.repo
    private val prefs get() = app.thirai.prefs
    private val db get() = repo.db.accounts()

    /**
     * A new account. Anyone holding the phone can add a pharmacist: there is no server to approve them, so each
     * sign-up is audited instead. Guardians are added by a signed-in pharmacist at Send.
     */
    suspend fun create(role: Role, name: String, username: String, phone: String, pin: String, patientId: Long? = null, pharmacy: String = "", area: String = ""): Created = withContext(Dispatchers.Default) {
        val user = Usernames.normalize(username)
        if (!Usernames.isValid(user)) return@withContext Created.Refused(Usernames.Problem.INVALID)
        if (db.byUsername(user) != null) return@withContext Created.Refused(Usernames.Problem.TAKEN)
        val salt = Pin.newSalt()
        val a = Account(role = role, name = name.trim(), username = user, phone = phone.trim(), pinHash = Pin.hash(pin, salt), pinSalt = salt, patientId = patientId,
            pharmacy = if (role == Role.PHARMACIST) pharmacy.trim() else "", area = if (role == Role.PHARMACIST) area.trim() else "")
        val id = try { db.insert(a) } catch (e: android.database.sqlite.SQLiteConstraintException) { return@withContext Created.Refused(Usernames.Problem.TAKEN) }
        val saved = a.copy(id = id)
        repo.audit(if (role == Role.GUARDIAN) Actor.PHARMACIST else Actor.SYSTEM, "ACCOUNT_CREATED", "id" to saved.id, "role" to role.name, "username" to user, "patient" to patientId,
            "pharmacy" to saved.pharmacy, "area" to saved.area)
        Created.Ok(saved)
    }

    /**
     * Username and PIN together. An unknown username, a username of the other role and a wrong PIN give the same
     * answer and the same count toward the lockout, so the screen never tells which part was wrong.
     */
    suspend fun signIn(role: Role, username: String, pin: String): SignIn = withContext(Dispatchers.Default) {
        val found = db.byUsername(Usernames.normalize(username))?.takeIf { it.role == role }
        check(found, pin, "username" to Usernames.normalize(username))
    }

    suspend fun signIn(account: Account, pin: String): SignIn = withContext(Dispatchers.Default) { check(account, pin, "account" to account.id) }

    private suspend fun check(account: Account?, pin: String, who: Pair<String, Any?>): SignIn {
        val now = System.currentTimeMillis()
        val lock = prefs.pinLock
        if (lock.locked(now)) return SignIn.Locked(lock.waitMs(now))
        // Hash even when there is no such account, so both answers take the same time.
        val ok = if (account != null) Pin.matches(pin, account.pinSalt, account.pinHash) else { Pin.hash(pin, Pin.newSalt()); false }
        if (ok && account != null) {
            prefs.pinLock = PinLock(); prefs.accountId = account.id; prefs.backgroundAt = 0
            repo.audit(actorOf(account), "SIGNED_IN", "role" to account.role.name)
            return SignIn.Ok(account)
        }
        val next = lock.failed(now)
        prefs.pinLock = next
        repo.audit(Actor.SYSTEM, if (next.locked(now)) "PIN_LOCKED" else "PIN_WRONG", who)
        return if (next.locked(now)) SignIn.Locked(next.waitMs(now)) else SignIn.Wrong(next.triesLeft)
    }

    suspend fun current(): Account? = prefs.accountId.takeIf { it != 0L }?.let { db.get(it) }

    suspend fun signOut(reason: String) {
        val a = current() ?: return
        repo.audit(actorOf(a), "SIGNED_OUT", "reason" to reason)
        prefs.accountId = 0; prefs.backgroundAt = 0
    }

    companion object {
        fun actorOf(a: Account) = if (a.role == Role.GUARDIAN) Actor.GUARDIAN else Actor.PHARMACIST
    }
}
