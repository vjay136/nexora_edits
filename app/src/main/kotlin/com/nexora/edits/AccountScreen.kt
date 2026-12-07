package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun WorkspaceCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .45f))) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
internal fun WorkspaceHeading(title: String, icon: Int, detail: String? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = .13f)) {
            Icon(painterResource(icon), null, Modifier.padding(12.dp).size(23.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun AccountBanner() {
    val shape = RoundedCornerShape(22.dp)
    Row(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xff362261), Color(0xff202c43), Color(0xff103d43))), shape)
        .padding(20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.Image(painterResource(R.drawable.ic_launcher),null,Modifier.size(50.dp))
        Text("Nexora Edits", color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    }
}

private enum class AccountMode(val heading: String) {
    SignIn("Sign in"), SignUp("Create account"), Verify("Verify email"),
    Recover("Forgot password"), RecoveryCode("Enter recovery code"), NewPassword("Set new password"),
}

@Composable
internal fun AccountScreen(cloud: Cloud, modifier: Modifier, report: (String) -> Unit) {
    var mode by remember { mutableStateOf(AccountMode.SignIn) }
    var email by rememberSaveable { mutableStateOf(cloud.session?.email.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var reveal by remember(mode) { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var session by remember { mutableStateOf(cloud.session) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val emailOk = android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    val account = session

    fun request(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { action() }
            catch (error: CancellationException) { throw error }
            catch (error: Exception) { report(error.message ?: "Account operation failed") }
            finally { busy = false }
        }
    }

    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (account != null && mode != AccountMode.NewPassword) {
            AccountBanner()
            WorkspaceHeading("Account", R.drawable.studio_account, account.email)
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Free plan", style = MaterialTheme.typography.titleLarge)
                    Text("Local photo and video editing is included.")
                }
            }
            AccountSupport(cloud,account.email)
            AccountManagement(cloud, account.email, report) {
                session = null
                mode = AccountMode.SignIn
            }
            TextButton(enabled = !busy, onClick = { request {
                try { cloud.signOut() } finally {
                    session = null
                    password = ""
                    mode = AccountMode.SignIn
                }
            } }) { Text("Sign out") }
        } else {
            AccountBanner()
            if(mode==AccountMode.SignIn || mode==AccountMode.SignUp) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    val signingIn=mode==AccountMode.SignIn
                    if(signingIn){
                        Surface(Modifier.weight(1f),shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.primaryContainer){
                            Box(Modifier.heightIn(min=48.dp),contentAlignment=Alignment.Center){Text("Sign in")}
                        }
                        OutlinedButton({mode=AccountMode.SignUp},Modifier.weight(1f).heightIn(min=48.dp),enabled=!busy){Text("Create account")}
                    } else {
                        OutlinedButton({mode=AccountMode.SignIn;code="";password=""},Modifier.weight(1f).heightIn(min=48.dp),enabled=!busy){Text("Back to sign in")}
                        Surface(Modifier.weight(1f),shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.primaryContainer){
                            Box(Modifier.heightIn(min=48.dp),contentAlignment=Alignment.Center){Text("Sign up")}
                        }
                    }
                }
            }
            WorkspaceCard {
            Heading(mode.heading, when (mode) {
                AccountMode.Verify -> "Enter the verification code from your email."
                AccountMode.RecoveryCode -> "Enter the recovery code from your email."
                AccountMode.NewPassword -> "Use at least eight characters."
                AccountMode.SignUp -> "Create an account to back up projects and sync your edits."
                else -> "Sign in to sync projects across devices."
            })
            if (mode != AccountMode.NewPassword) {
                OutlinedTextField(email, { email = it.take(254) }, enabled = !busy, label = { Text("Email") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            }
            if (mode in setOf(AccountMode.SignIn, AccountMode.SignUp, AccountMode.NewPassword)) {
                OutlinedTextField(password, { password = it.take(128) }, enabled = !busy, label = { Text("Password") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { TextButton(onClick = { reveal = !reveal }) { Text(if (reveal) "Hide" else "Show") } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            }
            if (mode in setOf(AccountMode.Verify, AccountMode.RecoveryCode)) {
                OutlinedTextField(code, { code = it.filter(Char::isDigit).take(10) }, enabled = !busy,
                    label = { Text("Email code") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            val valid = when (mode) {
                AccountMode.SignIn -> emailOk && password.isNotBlank()
                AccountMode.SignUp -> emailOk && password.length >= 8
                AccountMode.Verify, AccountMode.RecoveryCode -> emailOk && code.length in 6..10
                AccountMode.Recover -> emailOk
                AccountMode.NewPassword -> password.length >= 8
            }
            Button(modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = valid && !busy, onClick = { request {
                when (mode) {
                    AccountMode.SignIn -> session = cloud.signIn(email.trim(), password)
                    AccountMode.SignUp -> { cloud.signup(email.trim(), password); mode = AccountMode.Verify }
                    AccountMode.Verify -> session = cloud.verify(email.trim(), code, false)
                    AccountMode.Recover -> { cloud.recovery(email.trim()); mode = AccountMode.RecoveryCode }
                    AccountMode.RecoveryCode -> {
                        session = cloud.verify(email.trim(), code, true)
                        mode = AccountMode.NewPassword
                    }
                    AccountMode.NewPassword -> {
                        cloud.updatePassword(password)
                        mode = AccountMode.SignIn
                        report("Password updated")
                    }
                }
                password = ""
                code = ""
            } }) { Text(if (busy) "Please wait…" else if (mode == AccountMode.Recover) "Send recovery code" else mode.heading) }
            }
            if (mode == AccountMode.SignIn) {

                TextButton(enabled = !busy, onClick = { mode = AccountMode.Recover }) { Text("Forgot password?") }
                TextButton(enabled = !busy, onClick = { mode = AccountMode.Verify }) { Text("Enter verification code") }
            } else if (mode != AccountMode.NewPassword && mode != AccountMode.SignUp) {
                TextButton(enabled = !busy, onClick = { mode = AccountMode.SignIn; code = ""; password = "" }) {
                    Text("Back to sign in")
                }
            }
            if (mode == AccountMode.Verify || mode == AccountMode.RecoveryCode) {
                TextButton(enabled = emailOk && !busy, onClick = { request {
                    if (mode == AccountMode.Verify) cloud.resend(email.trim()) else cloud.recovery(email.trim())
                    report("Code requested")
                } }) { Text("Resend code") }
            }
        }
    }
}
