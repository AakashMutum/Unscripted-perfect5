package com.thirai.app.counter

import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.thirai.app.auth.Usernames
import com.thirai.app.auth.UsernameField
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.thirai.app.auth.NewPin

/** After Send: the pharmacist hands the phone over and the guardian picks their own PIN. */
@Composable
fun GuardianPinDialog(vm: CounterViewModel, g: GuardianSetup) {
    BackHandler { vm.skipGuardian() }
    Column(Modifier.fillMaxSize().background(Ink.Ivory).clickable(enabled = false) {}.statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        Text(tr("Hand the phone to ${g.name}", "போனை ${g.name}-இடம் கொடுக்கவும்"), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(tr("Guardian: choose your own PIN. With it you can see the plan, the week and any alerts. Only the pharmacist can change the medicines.",
            "பாதுகாவலர்: உங்கள் PIN-ஐத் தேர்ந்தெடுக்கவும். திட்டம், வாரம், எச்சரிக்கைகளைப் பார்க்கலாம். மருந்துகளை மருந்தாளர் மட்டுமே மாற்ற முடியும்."),
            color = Ink.Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        var username by remember(g) { mutableStateOf("") }
        var pinStep by remember(g) { mutableStateOf(false) }
        if (!pinStep) Card(Modifier.widthIn(max = 520.dp)) {
            UsernameField(username, { username = it }, g.problem)
            Primary(tr("Next: choose a PIN", "அடுத்து: PIN தேர்வு"), Modifier.fillMaxWidth(), enabled = Usernames.isValid(username)) { pinStep = true }
        } else NewPin(tr("${g.name}'s PIN", "${g.name}: PIN"), vm.busy != null) { vm.createGuardian(username, it) }
        Secondary(tr("Not now", "இப்போது வேண்டாம்"), Modifier.fillMaxWidth()) { vm.skipGuardian() }
    }
}
