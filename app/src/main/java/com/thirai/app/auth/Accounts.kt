package com.thirai.app.auth

import android.content.Context
import com.thirai.app.data.Account
import com.thirai.app.data.Actor
import com.thirai.app.data.Role
import com.thirai.app.thirai
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

    suspend fun create(role: Role, name: String, phone: String, pin: String, patientId: Long? = null): Account = withContext(Dispatchers.Default) {
        val salt = Pin.newSalt()
        val a = Account(role = role, name = name.trim(), phone = phone.trim(), pinHash = Pin.hash(pin, salt), pinSalt = salt, patientId = patientId)
        val saved = a.copy(id = db.insert(a))
        repo.audit(if (role == Role.GUARDIAN) Actor.PHARMACIST else Actor.SYSTEM, "ACCOUNT_CREATED", "id" to saved.id, "role" to role.name, "patient" to patientId)
        saved
    }

    suspend fun signIn(account: Account, pin: String): SignIn = withContext(Dispatchers.Default) {
        val now = System.currentTimeMillis()
        val lock = prefs.pinLock
        if (lock.locked(now)) return@withContext SignIn.Locked(lock.waitMs(now))
        if (Pin.matches(pin, account.pinSalt, account.pinHash)) {
            prefs.pinLock = PinLock(); prefs.accountId = account.id; prefs.backgroundAt = 0
            repo.audit(actorOf(account), "SIGNED_IN", "role" to account.role.name)
            return@withContext SignIn.Ok(account)
        }
        val next = lock.failed(now)
        prefs.pinLock = next
        repo.audit(Actor.SYSTEM, if (next.locked(now)) "PIN_LOCKED" else "PIN_WRONG", "account" to account.id)
        if (next.locked(now)) SignIn.Locked(next.waitMs(now)) else SignIn.Wrong(next.triesLeft)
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
