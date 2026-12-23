package com.example.ui.screens

import android.content.Context
import android.app.Activity
import android.content.ContextWrapper
import androidx.credentials.exceptions.GetCredentialException
import com.google.firebase.auth.FirebaseAuthException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import coil.compose.AsyncImage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import com.google.firebase.auth.UserProfileChangeRequest

private fun Context.cineflixActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.takeIf { it !== this }?.cineflixActivity()
    else -> null
}

/** Same named account app and entry preferences as the existing CineFlix mobile app. */
internal object CineflixEntryAccount {
    @Synchronized fun authOrNull(): FirebaseAuth? = try {
        val default = FirebaseApp.getInstance()
        val named = FirebaseApp.getApps(default.applicationContext).firstOrNull { it.name == "cineflix-account" }
            ?: FirebaseApp.initializeApp(default.applicationContext, default.options, "cineflix-account")
        FirebaseAuth.getInstance(named)
    } catch (_: Exception) { null }

    fun isVerified(user: FirebaseUser?) = user != null && !user.isAnonymous && user.isEmailVerified
    fun onboardingDone(context: Context) = context.getSharedPreferences("cineflix_onboarding", Context.MODE_PRIVATE).getBoolean("completed_v2", false)
    fun finishOnboarding(context: Context) {
        context.getSharedPreferences("cineflix_onboarding", Context.MODE_PRIVATE).edit().putBoolean("completed_v2", true).apply()
    }
    fun entryDone(context: Context) = context.getSharedPreferences("cineflix_account_entry", Context.MODE_PRIVATE).getBoolean("entry_complete", false)
    fun finishEntry(context: Context) {
        context.getSharedPreferences("cineflix_account_entry", Context.MODE_PRIVATE).edit().putBoolean("entry_complete", true).apply()
    }
    fun nextRoute(context: Context): String = when {
        !onboardingDone(context) -> "onboarding"
        authOrNull()?.currentUser?.let { !it.isAnonymous && !it.isEmailVerified } == true -> "account"
        isVerified(authOrNull()?.currentUser) || entryDone(context) -> "home"
        else -> "account"
    }
}

@Composable
internal fun rememberCineflixUser(): FirebaseUser? {
    val auth = remember { CineflixEntryAccount.authOrNull() }
    var user by remember(auth) { mutableStateOf(auth?.currentUser?.takeIf { CineflixEntryAccount.isVerified(it) }) }
    DisposableEffect(auth) {
        // Auth changes and refreshed email verification can mutate the same FirebaseUser object.
        val listener = FirebaseAuth.AuthStateListener { user = it.currentUser?.takeIf { u -> CineflixEntryAccount.isVerified(u) } }
        val tokens = FirebaseAuth.IdTokenListener { user = it.currentUser?.takeIf { u -> CineflixEntryAccount.isVerified(u) } }
        auth?.addAuthStateListener(listener)
        auth?.addIdTokenListener(tokens)
        onDispose {
            auth?.removeAuthStateListener(listener)
            auth?.removeIdTokenListener(tokens)
        }
    }
    return user
}

@Composable
private fun CineflixEntryBrand() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Image(painterResource(R.drawable.cineflix_splash_mark), "CineFlix", Modifier.size(48.dp))
        Text("Cine", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        Text("Flix", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFE50914))
    }
}

@Composable
fun CineflixFirstRun(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(pageCount = { 3 })
    val titles = listOf("Discover your next favorite", "Your cinema. Your way.", "Take entertainment with you")
    val subtitles = listOf(
        "Explore movies, series and anime in one place.",
        "Enjoy full-screen playback with the available video quality and audio languages.",
        "Save available titles for offline viewing and keep your favorites close."
    )
    val artwork = listOf(R.drawable.cineflix_intro_discover, R.drawable.cineflix_intro_watch, R.drawable.cineflix_intro_download)
    fun finish() { CineflixEntryAccount.finishOnboarding(context); onDone() }
    BackHandler(enabled = pager.currentPage > 0) { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }
    Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            CineflixEntryBrand()
            TextButton(onClick = { finish() }) { Text("Skip", color = Color(0xFFBDBDBD)) }
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
            Column(Modifier.fillMaxSize().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF161616))) {
                    Image(painterResource(artwork[page]), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .65f)))))
                }
                Spacer(Modifier.height(24.dp))
                Text(titles[page], fontSize = 28.sp, lineHeight = 33.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Text(subtitles[page], fontSize = 15.sp, lineHeight = 22.sp, color = Color(0xFFBDBDBD), textAlign = TextAlign.Center)
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center) {
            repeat(3) { step ->
                Box(Modifier.padding(horizontal = 3.dp).width(if (step == pager.currentPage) 26.dp else 7.dp).height(5.dp).background(if (step == pager.currentPage) Color.White else Color(0xFF494949), RoundedCornerShape(5.dp)))
            }
        }
        Button(onClick = {
            if (pager.currentPage == 2) finish() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
        }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text(if (pager.currentPage == 2) "Get started" else "Continue", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        TextButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }, enabled = pager.currentPage > 0, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Back", color = if (pager.currentPage > 0) Color.White else Color.Transparent)
        }
    }
}

private val cineflixOtpHttp by lazy {
    OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(50, TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build()
}

private suspend fun cineflixEmailOtp(path: String, token: String, payload: JSONObject): Pair<Int, Boolean> =
    withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://cineflix-auth-test.shafiul1215.workers.dev/v1/email-otp/" + path)
            .header("Authorization", "Bearer " + token)
            .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
        cineflixOtpHttp.newCall(request).execute().use { response ->
            val ok = response.isSuccessful && runCatching {
                val source = response.body?.source() ?: error("Empty OTP response")
                if (source.request(8193L)) error("OTP response too large")
                JSONObject(source.readUtf8()).optBoolean(if (path == "request") "sent" else "verified", false)
            }.getOrDefault(false)
            response.code to ok
        }
    }

@Composable
fun CineflixAccountPage(firstRun: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val auth = remember { CineflixEntryAccount.authOrNull() }
    val account = rememberCineflixUser()
    val scope = rememberCoroutineScope()
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var registering by rememberSaveable { mutableStateOf(false) }
    var displayName by rememberSaveable { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var pendingEmail by remember { mutableStateOf(auth?.currentUser?.takeIf { !it.isAnonymous && !it.isEmailVerified }?.email) }
    var otpCode by remember { mutableStateOf("") }
    var resendUntil by remember { mutableStateOf(0L) }
    var remaining by remember { mutableStateOf(0L) }
    LaunchedEffect(resendUntil) {
        while (true) {
            remaining = ((resendUntil - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L) + 999L) / 1000L
            if (remaining == 0L) break
            kotlinx.coroutines.delay(1000L)
        }
    }
    fun finish() {
        if (firstRun) CineflixEntryAccount.finishEntry(context)
        password = ""
        confirmPassword = ""
        onClose()
    }
    fun completeLogin() {
        busy = false
        if (CineflixEntryAccount.isVerified(auth?.currentUser)) finish()
        else message = "Verify your email before signing in."
    }
    fun refreshVerification(user: FirebaseUser) {
        user.reload().addOnCompleteListener { task ->
            if (auth?.currentUser?.uid != user.uid) { busy = false; return@addOnCompleteListener }
            if (task.isSuccessful && user.isEmailVerified) {
                user.getIdToken(true).addOnCompleteListener { refreshed ->
                    if (refreshed.isSuccessful && auth?.currentUser?.uid == user.uid) {
                        pendingEmail = null
                        completeLogin()
                    } else { busy = false; message = "Session refresh failed. Try again." }
                }
            } else { busy = false; message = "Email is not verified yet." }
        }
    }
    fun otpRequest(path: String) {
        if (busy) return
        val user = auth?.currentUser ?: return
        if (user.isAnonymous || user.isEmailVerified) return
        if (path == "request" && android.os.SystemClock.elapsedRealtime() < resendUntil) return
        if (path == "verify" && !otpCode.matches(Regex("[0-9]{6}"))) return
        busy = true
        message = if (path == "request") "Sending verification code…" else "Verifying…"
        val payload = if (path == "verify") JSONObject().put("code", otpCode) else JSONObject()
        user.getIdToken(true).addOnCompleteListener { task ->
            val token = if (task.isSuccessful) task.result?.token else null
            if (token.isNullOrBlank() || auth?.currentUser?.uid != user.uid) {
                busy = false; message = "Sign in again to verify your email."; return@addOnCompleteListener
            }
            scope.launch {
                try {
                    val (status, ok) = cineflixEmailOtp(path, token, payload)
                    if (auth?.currentUser?.uid != user.uid) { busy = false; return@launch }
                    if (ok && path == "verify") refreshVerification(user)
                    else {
                        busy = false
                        if (ok) {
                            resendUntil = android.os.SystemClock.elapsedRealtime() + 60000L
                            otpCode = ""
                            message = "Code sent. Check your inbox and spam."
                        } else message = when (status) {
                            429 -> "Please wait before requesting another code."
                            400 -> "Incorrect or expired code. Try again."
                            else -> "OTP service unavailable. You can use the email verification link."
                        }
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { busy = false; message = "OTP service unavailable. Try the email link." }
            }
        }
    }
    fun startVerification(user: FirebaseUser) {
        pendingEmail = user.email.orEmpty()
        password = ""
        confirmPassword = ""
        otpCode = ""
        resendUntil = 0L
        busy = false
        otpRequest("request")
    }
    fun leavePage() {
        if (pendingEmail != null) { auth?.signOut(); pendingEmail = null; message = "" }
        finish()
    }
    BackHandler(enabled = !busy) { leavePage() }
    Box(Modifier.fillMaxSize().background(Color(0xFF080808)).systemBarsPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 460.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.cineflix_splash_mark), "CineFlix", Modifier.size(34.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Cine", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Text("Flix", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFE50914))
                }
                TextButton(onClick = { leavePage() }, enabled = !busy) {
                    Text(if (firstRun && account == null && pendingEmail == null) "Guest Login" else "Close", color = Color(0xFFD2D2D2), fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (account != null) {
                CineflixAccountHeading("ACCOUNT", "Your account", "Manage your CineFlix sign-in.")
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().background(Color(0xFF151515), RoundedCornerShape(18.dp)).border(1.dp, Color(0xFF262626), RoundedCornerShape(18.dp)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(56.dp).clip(CircleShape).background(Color(0xFF272727)), contentAlignment = Alignment.Center) {
                        if (account.photoUrl != null) AsyncImage(model = account.photoUrl.toString(), contentDescription = "Profile photo", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Icon(Icons.Filled.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(27.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(account.displayName ?: "CineFlix member", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(account.email.orEmpty(), color = Color(0xFFA5A5A5), fontSize = 13.sp)
                        Text("Email verified", color = Color(0xFFBDBDBD), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
            OutlinedButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    try {
                        CineflixMobileLease.signOut(context, account.uid)
                        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) {}
                    finally { busy = false }
                    message = "Signed out"
                }
            }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF404040))) { Text("Sign out", color = Color.White) }

            } else if (pendingEmail != null) {
                CineflixAccountHeading("ACCOUNT SECURITY", "Check your email", "Enter the six-digit verification code sent to your email.")
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().background(Color(0xFF151515), RoundedCornerShape(14.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Email, contentDescription = null, tint = Color(0xFFBDBDBD), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(pendingEmail.orEmpty(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(12.dp))
                Text("Verification code", color = Color(0xFFE3E3E3), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                BasicTextField(value = otpCode, onValueChange = { otpCode = it.filter { ch -> ch in '0'..'9' }.take(6) },
                    enabled = !busy, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.Transparent, fontSize = 1.sp),
                    cursorBrush = SolidColor(Color.Transparent), modifier = Modifier.fillMaxWidth(),
                    decorationBox = { innerTextField ->
                        Box(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                repeat(6) { index ->
                                    Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(9.dp))
                                        .background(Color(0xFF171717)).border(1.dp, if (index == otpCode.length) Color.White else Color(0xFF303030), RoundedCornerShape(9.dp)),
                                        contentAlignment = Alignment.Center) {
                                        Text(otpCode.getOrNull(index)?.toString() ?: "–", color = if (index < otpCode.length) Color.White else Color(0xFF555555),
                                            fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Box(Modifier.matchParentSize()) { innerTextField() }
                        }
                    })
                Spacer(Modifier.height(16.dp))
                Button(onClick = { otpRequest("verify") }, enabled = !busy && otpCode.length == 6,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(46.dp)) { Text("Verify email", fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Didn't get a code?", color = Color(0xFFA5A5A5), fontSize = 13.sp)
                    TextButton(onClick = { otpRequest("request") }, enabled = !busy && remaining == 0L) {
                        Text(if (remaining > 0) "Resend in ${remaining}s" else "Resend code", color = if (remaining > 0) Color(0xFF898989) else Color.White, fontWeight = FontWeight.Medium)
                    }
                }
                if (busy || message.isNotBlank()) CineflixAccountStatus(busy, message)
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = Color(0xFF262626))
                Spacer(Modifier.height(8.dp))
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            TextButton(onClick = {
                val user = auth?.currentUser ?: return@TextButton
                busy = true
                user.sendEmailVerification().addOnCompleteListener { task ->
                    busy = false
                    message = if (task.isSuccessful) "Verification link sent. Open the email, then tap Check verification." else "Could not send verification link."
                }
            }, enabled = !busy) { Text("Send verification link instead", color = Color(0xFFC9C9C9)) }
            TextButton(onClick = { auth?.currentUser?.let { busy = true; refreshVerification(it) } }, enabled = !busy) {
                Text("I have verified my email", color = Color(0xFFC9C9C9))
            }
            TextButton(onClick = { auth?.signOut(); pendingEmail = null; otpCode = ""; registering = false; message = "" }, enabled = !busy) {
                Text("Use another email", color = Color(0xFFE0E0E0))
            }

                }
            } else {
                CineflixAccountHeading("YOUR CINEMA. YOUR WAY.", if (registering) "Create your account" else "Welcome back", if (registering) "One account for your CineFlix experience." else "Sign in to your CineFlix account.")
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().background(Color(0xFF191919), RoundedCornerShape(14.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CineflixAccountTab("Sign In", !registering, !busy, Modifier.weight(1f)) { registering = false; password = ""; confirmPassword = ""; message = "" }
                    CineflixAccountTab("Sign Up", registering, !busy, Modifier.weight(1f)) { registering = true; password = ""; confirmPassword = ""; message = "" }
                }
                Spacer(Modifier.height(12.dp))
            OutlinedButton(enabled = !busy && auth != null, onClick = {
                val a = auth ?: return@OutlinedButton
                val activity = context.cineflixActivity()
                if (activity == null) { message = "Google sign-in requires an active screen (ACTIVITY_UNAVAILABLE)."; return@OutlinedButton }
                // A direct reference keeps the generated OAuth resource in minified release APKs.
                val clientId = activity.getString(R.string.default_web_client_id).trim()
                if (clientId.isBlank()) { message = "Google login is not configured (EMPTY_WEB_CLIENT_ID)."; return@OutlinedButton }
                busy = true
                message = ""
                scope.launch {
                    try {
                        val option = GetSignInWithGoogleOption.Builder(clientId).build()
                        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                        val credential = CredentialManager.create(activity).getCredential(activity, request).credential
                        if (credential !is CustomCredential ||
                            (credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL &&
                                credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL)) {
                            busy = false; message = "Unsupported Google credential"; return@launch
                        }
                        val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                        a.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).addOnCompleteListener { result ->
                            if (result.isSuccessful) {
                                if (CineflixEntryAccount.isVerified(a.currentUser)) completeLogin()
                                else {
                                    a.signOut()
                                    busy = false
                                    message = "Google account email verification is required (EMAIL_NOT_VERIFIED)."
                                }
                            } else {
                                busy = false
                                val error = result.exception
                                val code = (error as? FirebaseAuthException)?.errorCode ?: error?.javaClass?.simpleName ?: "UNKNOWN"
                                message = "Google sign-in failed ($code). Try again."
                            }
                        }
                    } catch (e: CancellationException) { throw e }
                    catch (_: GetCredentialCancellationException) { busy = false; message = "Google sign-in cancelled." }
                    catch (e: GetCredentialException) { busy = false; message = "Google account selection failed (${e.type}). Check Google Play services and retry." }
                    catch (e: Exception) { busy = false; message = "Google sign-in unavailable (${e.javaClass.simpleName}). Try again." }
                }
            }, colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFF171717), contentColor = Color.White), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF353535)),
                shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(46.dp)) {
                Image(painterResource(R.drawable.cineflix_google_mark), contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text("Continue with Google", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }

                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HorizontalDivider(Modifier.weight(1f), color = Color(0xFF2D2D2D))
                    Text("OR USE EMAIL", color = Color(0xFF999999), fontSize = 10.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp)
                    HorizontalDivider(Modifier.weight(1f), color = Color(0xFF2D2D2D))
                }
                if (registering) {
                    CineflixLoginField("Full name", displayName, { displayName = it }, "Your name", !busy, KeyboardOptions(imeAction = ImeAction.Next))
                    Spacer(Modifier.height(8.dp))
                }
                CineflixLoginField("Email address", email, { email = it }, "name@example.com", !busy, KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next))
                Spacer(Modifier.height(8.dp))
                CineflixLoginField("Password", password, { password = it }, if (registering) "At least 6 characters" else "Enter your password", !busy,
                    KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (registering) ImeAction.Next else ImeAction.Done),
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailing = { IconButton(onClick = { passwordVisible = !passwordVisible }) { Icon(if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = if (passwordVisible) "Hide password" else "Show password", tint = Color(0xFFA5A5A5)) } })
                if (registering) {
                    val score = listOf(password.length >= 6, password.length >= 10, password.any { it.isDigit() }, password.any { !it.isLetterOrDigit() }).count { it }
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(4) { index ->
                            Box(Modifier.weight(1f).height(3.dp).background(if (index < score) Color(0xFFB5B5B5) else Color(0xFF303030), RoundedCornerShape(3.dp)))
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Password strength", color = Color(0xFF999999), fontSize = 10.sp)
                        Text(when { password.isEmpty() -> "Enter password"; score <= 1 -> "Weak"; score <= 2 -> "Medium"; else -> "Strong" }, color = Color(0xFFAAAAAA), fontSize = 10.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    CineflixLoginField("Confirm password", confirmPassword, { confirmPassword = it }, "Re-enter your password", !busy, KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation())
                    if (password.isNotEmpty() && (password.length < 6 || confirmPassword.isNotEmpty() && password != confirmPassword)) {
                        Text("Use at least 6 characters and matching passwords.", color = Color(0xFFBDBDBD), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                }
            if (!registering) TextButton(enabled = !busy && auth != null && email.contains("@"), onClick = {
                busy = true
                auth?.sendPasswordResetEmail(email.trim())?.addOnCompleteListener { task ->
                    busy = false
                    message = if (task.isSuccessful) "Check your email for a reset link." else "Could not send reset link."
                }
            }, modifier = Modifier.align(Alignment.End)) { Text("Forgot password?", color = Color(0xFFD0D0D0), fontSize = 13.sp) }

            Button(enabled = !busy && auth != null && email.isNotBlank() && password.isNotBlank() && (!registering || (displayName.isNotBlank() && password.length >= 6 && password == confirmPassword)), onClick = {
                val a = auth ?: return@Button
                busy = true
                message = ""
                val creating = registering
                val task = if (creating) a.createUserWithEmailAndPassword(email.trim(), password) else a.signInWithEmailAndPassword(email.trim(), password)
                task.addOnCompleteListener { result ->
                    val user = if (result.isSuccessful) result.result?.user else null
                    if (user != null) {
                        if (CineflixEntryAccount.isVerified(user)) completeLogin()
                        else if (creating) {
                            user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(displayName.trim()).build()).addOnCompleteListener {
                                if (a.currentUser?.uid == user.uid) startVerification(user)
                                else { busy = false; message = "Sign in again to verify your account." }
                            }
                        } else startVerification(user)
                    } else {
                        busy = false
                        message = when ((result.exception as? FirebaseAuthException)?.errorCode) {
                            "ERROR_EMAIL_ALREADY_IN_USE" -> "Account already exists. Sign in or reset your password."
                            "ERROR_WEAK_PASSWORD" -> "Choose a stronger password."
                            "ERROR_INVALID_EMAIL" -> "Enter a valid email address."
                            else -> if (creating) "Could not create account. Try again." else "Email sign-in failed. Check your credentials."
                        }
                    }
                }
            }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) { Text(if (registering) "Continue & Verify Email" else "Sign In", fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }

                if (auth == null) Text("Account service is not configured. You can continue as a guest.", color = Color(0xFFAAAAAA), fontSize = 13.sp)
            }
            if (pendingEmail == null || account != null) {
                if (busy || message.isNotBlank()) CineflixAccountStatus(busy, message)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun CineflixAccountHeading(eyebrow: String, heading: String, description: String) {
    Text(eyebrow, color = Color(0xFF999999), fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(9.dp))
    Text(heading, color = Color.White, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp)
    Spacer(Modifier.height(8.dp))
    Text(description, color = Color(0xFFA5A5A5), fontSize = 12.sp, lineHeight = 17.sp)
}

@Composable
private fun CineflixAccountTab(label: String, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.height(38.dp), shape = RoundedCornerShape(11.dp),
        contentPadding = PaddingValues(horizontal = 6.dp),
        colors = ButtonDefaults.buttonColors(containerColor = if (selected) Color(0xFF383838) else Color(0xFF191919), contentColor = if (selected) Color.White else Color(0xFFA5A5A5))) {
        Text(label, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
    }
}

@Composable
private fun cineflixLoginFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
    focusedContainerColor = Color(0xFF171717), unfocusedContainerColor = Color(0xFF141414),
    focusedBorderColor = Color(0xFFD0D0D0), unfocusedBorderColor = Color(0xFF2D2D2D),
    focusedPlaceholderColor = Color(0xFF777777), unfocusedPlaceholderColor = Color(0xFF777777), cursorColor = Color.White
)

@Composable
private fun CineflixLoginField(label: String, value: String, onChange: (String) -> Unit, hint: String, enabled: Boolean,
    keyboardOptions: KeyboardOptions, visualTransformation: VisualTransformation = VisualTransformation.None, trailing: (@Composable () -> Unit)? = null) {
    Text(label, color = Color(0xFFE0E0E0), fontSize = 13.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(4.dp))
    OutlinedTextField(value = value, onValueChange = onChange, placeholder = { Text(hint, fontSize = 14.sp) },
        enabled = enabled, singleLine = true, shape = RoundedCornerShape(14.dp),
        colors = cineflixLoginFieldColors(), textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp), keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation, trailingIcon = trailing,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp))
}

@Composable
private fun CineflixAccountStatus(busy: Boolean, message: String) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).background(Color(0xFF171717), RoundedCornerShape(12.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (busy) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        else Icon(Icons.Filled.Info, contentDescription = null, tint = Color(0xFFBDBDBD), modifier = Modifier.size(18.dp))
        Text(message.ifBlank { "Please wait…" }, color = Color(0xFFD0D0D0), fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
    }
}
