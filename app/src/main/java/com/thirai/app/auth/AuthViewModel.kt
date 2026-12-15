package com.thirai.app.auth

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.thirai.app.data.Account
import com.thirai.app.data.Role
import com.thirai.app.thirai
import kotlinx.coroutines.launch

/** Who is using the counter. The dose card never asks: it lives in its own activity and needs nobody signed in. */
class AuthViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.thirai
    val accounts = app.repo.db.accounts().watch()

    var ready by mutableStateOf(false); private set
    var account by mutableStateOf<Account?>(null); private set
    var working by mutableStateOf(false); private set

    /** Called whenever the counter comes to the front, including the first time. */
    fun resume() = viewModelScope.launch {
        if (Idle.expired(app.prefs.backgroundAt, System.currentTimeMillis())) app.accounts.signOut("15 minutes in the background")
        app.prefs.backgroundAt = 0
        account = app.accounts.current()
        ready = true
    }

    fun pause() { if (account != null) app.prefs.backgroundAt = System.currentTimeMillis() }

    /** A new pharmacist on this phone, signed straight in. [refused] gets the reason when the username cannot be used. */
    fun createPharmacist(name: String, username: String, phone: String, pharmacy: String, area: String, pin: String, refused: (Usernames.Problem) -> Unit) = viewModelScope.launch {
        working = true
        try {
            when (val c = app.accounts.create(Role.PHARMACIST, name, username, phone, pin, pharmacy = pharmacy, area = area)) {
                is Created.Ok -> (app.accounts.signIn(c.account, pin) as? SignIn.Ok)?.let { account = it.account }
                is Created.Refused -> refused(c.problem)
            }
        } finally { working = false }
    }

    fun signIn(role: Role, username: String, pin: String, result: (SignIn) -> Unit) = viewModelScope.launch {
        working = true
        val r = try { app.accounts.signIn(role, username, pin) } finally { working = false }
        if (r is SignIn.Ok) account = r.account
        result(r)
    }

    fun lockWaitMs() = app.prefs.pinLock.waitMs(System.currentTimeMillis())

    fun signOut() = viewModelScope.launch { app.accounts.signOut("signed out"); account = null }
}
