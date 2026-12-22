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
        isVerified(authOrNull()?.currentUser) || entryDone(context) -> "home"
        else -> "account"
    }
}

@Composable
internal fun rememberCineflixUser(): FirebaseUser? {
    val auth = remember { CineflixEntryAccount.authOrNull() }
    var user by remember(auth) { mutableStateOf(auth?.currentUser) }
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { user = it.currentUser }
        auth?.addAuthStateListener(listener)
        onDispose { auth?.removeAuthStateListener(listener) }
    }
    return user?.takeIf { CineflixEntryAccount.isVerified(it) }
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
    var showEmail by rememberSaveable { mutableStateOf(!firstRun) }
    var passwordVisible by remember { mutableStateOf(false) }
    fun finish() {
        if (firstRun) CineflixEntryAccount.finishEntry(context)
        password = ""
        onClose()
    }
    fun completeLogin() {
        busy = false
        if (CineflixEntryAccount.isVerified(auth?.currentUser)) finish()
        else message = "Verify your email before signing in."
    }
    BackHandler(enabled = !busy) { finish() }
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF151515), Color.Black, Color.Black))).systemBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { finish() }, enabled = !busy) { Text(if (firstRun) "Skip for now" else "Close", color = Color.White) }
        }
        Box(Modifier.size(104.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF1A1A1A)).border(1.dp, Color(0xFF303030), RoundedCornerShape(28.dp)), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.cineflix_splash_mark), "CineFlix", Modifier.size(88.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(if (account != null) "Your CineFlix account" else "Welcome to CineFlix", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        if (account != null) {
            account.photoUrl?.let { photo -> AsyncImage(model = photo.toString(), contentDescription = "Profile photo", modifier = Modifier.padding(12.dp).size(64.dp).clip(CircleShape), contentScale = ContentScale.Crop) }
            Text(account.displayName ?: account.email.orEmpty(), color = Color.White, fontSize = 17.sp)
            Text(account.email.orEmpty(), color = Color(0xFFAAAAAA), fontSize = 13.sp)
            Spacer(Modifier.height(28.dp))
            OutlinedButton(onClick = {
                auth?.signOut()
                scope.launch {
                    try { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) {}
                }
                message = "Signed out"
            }, modifier = Modifier.fillMaxWidth()) { Text("Sign out", color = Color.White) }
        } else {
            Text("Your entertainment, your account.", color = Color(0xFFAAAAAA), textAlign = TextAlign.Center, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            Text("Sign in to your existing account or continue as a guest.", color = Color(0xFF909090), textAlign = TextAlign.Center, fontSize = 13.sp)
            Spacer(Modifier.height(24.dp))
            Button(enabled = !busy && auth != null, onClick = {
                val a = auth ?: return@Button
                val activity = context.cineflixActivity()
                if (activity == null) { message = "Google sign-in requires an active screen (ACTIVITY_UNAVAILABLE)."; return@Button }
                // A direct reference keeps the generated OAuth resource in minified release APKs.
                val clientId = activity.getString(R.string.default_web_client_id).trim()
                if (clientId.isBlank()) { message = "Google login is not configured (EMPTY_WEB_CLIENT_ID)."; return@Button }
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
            }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(54.dp)) {
                Text("G", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF4285F4))
                Spacer(Modifier.width(12.dp))
                Text("Continue with Google", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { showEmail = !showEmail }, enabled = !busy, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Filled.Email, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(if (showEmail) "Hide email sign-in" else "Continue with email", color = Color.White)
            }
            if (showEmail) {
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email address") }, singleLine = true, enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, singleLine = true, enabled = !busy,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), shape = RoundedCornerShape(12.dp), trailingIcon = { IconButton(onClick = { passwordVisible = !passwordVisible }) { Icon(if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = if (passwordVisible) "Hide password" else "Show password") } }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Button(enabled = !busy && auth != null && email.isNotBlank() && password.isNotBlank(), onClick = {
                val a = auth ?: return@Button
                busy = true
                message = ""
                a.signInWithEmailAndPassword(email.trim(), password).addOnCompleteListener { result ->
                    if (result.isSuccessful) {
                        if (!CineflixEntryAccount.isVerified(a.currentUser)) {
                            a.signOut()
                            busy = false
                            message = "Verify your email using your original CineFlix account before signing in."
                        } else completeLogin()
                    } else { busy = false; message = "Email sign-in failed. Check your credentials." }
                }
            }, modifier = Modifier.fillMaxWidth().height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF242424), contentColor = Color.White)) { Text("Sign in") }
            TextButton(enabled = !busy && auth != null && email.contains("@"), onClick = {
                busy = true
                auth?.sendPasswordResetEmail(email.trim())?.addOnCompleteListener { task ->
                    busy = false
                    message = if (task.isSuccessful) "Check your email for a reset link." else "Could not send reset link."
                }
            }) { Text("Forgot password?", color = Color.White) }
            }
            if (firstRun) {
                Spacer(Modifier.height(18.dp))
                TextButton(onClick = { finish() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Continue as guest", color = Color(0xFFBDBDBD)) }
            }
            if (auth == null) Text("Account service is not configured. You can continue as a guest.", color = Color(0xFFAAAAAA), textAlign = TextAlign.Center)
        }
        if (busy) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
        if (message.isNotBlank()) Text(message, color = Color(0xFFCCCCCC), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
    }
}
